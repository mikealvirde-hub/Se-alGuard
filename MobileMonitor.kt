package com.mike.senalguard

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.telephony.CellIdentityLte
import android.telephony.CellIdentityWcdma
import android.telephony.CellInfoLte
import android.telephony.CellInfoWcdma
import android.telephony.CellSignalStrengthLte
import android.telephony.CellSignalStrengthWcdma
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat
import kotlin.math.abs

class MobileMonitor(
    private val context: Context,
    private val evaluator: SignalHealthEvaluator
) {
    private val telephony = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
    private val connectivity = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

    private val pciHistory = ArrayDeque<Int>()
    private var lastNetworkType: String = "NONE"

    @Volatile
    var lastAutoRecoverReady: Boolean = false
        private set

    fun hasPhoneAndLocationPermission(): Boolean {
        val phone = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED
        val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        return phone && fine
    }

    @SuppressLint("MissingPermission")
    fun readSnapshot(
        probeOk: Boolean,
        latencyMs: Int?,
        jitterMs: Int?,
        lossPct: Int,
        countFailure: Boolean = false
    ): MobileSnapshot {
        val now = System.currentTimeMillis()
        val tm = telephony ?: return MobileSnapshot(timestampMs = now)

        val operator = try {
            val name = tm.networkOperatorName
            if (name.isNullOrBlank()) "Sin operador" else name
        } catch (_: Throwable) {
            "Sin operador"
        }

        val (cellActive, cellValidated) = readCellularNetworkState()
        val networkType = readNetworkType(tm)

        var rsrp: Int? = null
        var rsrq: Int? = null
        var sinr: Int? = null
        var rscp: Int? = null
        var ecNo: Int? = null
        var pci: Int? = null
        var tac: Int? = null
        var arfcn: Int? = null

        val hasFine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (hasFine) {
            val cells = try {
                tm.allCellInfo ?: emptyList()
            } catch (_: SecurityException) {
                emptyList()
            } catch (_: Throwable) {
                emptyList()
            }

            val registeredLte = cells.filterIsInstance<CellInfoLte>().firstOrNull { it.isRegistered }
            val registeredWcdma = cells.filterIsInstance<CellInfoWcdma>().firstOrNull { it.isRegistered }

            if (registeredLte != null) {
                val ss: CellSignalStrengthLte = registeredLte.cellSignalStrength
                val id: CellIdentityLte = registeredLte.cellIdentity
                // Filtrar -44 dBm (limite superior 3GPP que muchos modems reportan en cache/roaming)
                rsrp = cleanLteRsrp(ss.rsrp) ?: cleanLteRsrp(ss.dbm)
                rsrq = cleanSmallDb(ss.rsrq, -34, 0)
                sinr = normalizeSinr(ss.rssnr)
                pci = cleanId(id.pci)
                tac = cleanId(id.tac)
                arfcn = cleanId(id.earfcn)
            } else if (registeredWcdma != null) {
                val ss: CellSignalStrengthWcdma = registeredWcdma.cellSignalStrength
                val id: CellIdentityWcdma = registeredWcdma.cellIdentity
                rscp = clean3gDbm(ss.dbm)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    ecNo = cleanSmallDb(ss.ecNo, -24, 0)
                }
                pci = cleanId(id.psc)
                tac = cleanId(id.lac)
                arfcn = cleanId(id.uarfcn)
            }
        }

        // Respaldo mediante SignalStrength si allCellInfo devolvio null o valor sentinela -44
        if ((rsrp == null && networkType != "3G") || (rscp == null && networkType == "3G")) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                try {
                    val strengths = tm.signalStrength?.cellSignalStrengths.orEmpty()
                    val lte = strengths.filterIsInstance<CellSignalStrengthLte>().firstOrNull()
                    val wcdma = strengths.filterIsInstance<CellSignalStrengthWcdma>().firstOrNull()
                    if (lte != null && rsrp == null) {
                        rsrp = cleanLteRsrp(lte.rsrp) ?: cleanLteRsrp(lte.dbm)
                        if (rsrq == null) rsrq = cleanSmallDb(lte.rsrq, -34, 0)
                        if (sinr == null) sinr = normalizeSinr(lte.rssnr)
                    }
                    if (wcdma != null && rscp == null) {
                        rscp = clean3gDbm(wcdma.dbm)
                    }
                } catch (_: Throwable) {
                }
            }
        }

        if (pci != null) {
            if (pciHistory.isEmpty() || pciHistory.last() != pci) {
                pciHistory.addLast(pci)
                while (pciHistory.size > 6) pciHistory.removeFirst()
            }
        }
        val pingPongSwitches = if (pciHistory.size >= 4 && pciHistory.distinct().size == 2) {
            pciHistory.size - 1
        } else {
            0
        }
        val fellTo3G = (lastNetworkType == "LTE" || lastNetworkType == "5G") && networkType == "3G"
        if (networkType != "NONE") lastNetworkType = networkType

        val primaryDbm = when {
            networkType == "3G" -> rscp ?: rsrp
            else -> rsrp ?: rscp
        }
        val quality = when {
            networkType == "NONE" -> SignalQuality.NO_SERVICE
            networkType == "3G" -> evaluator.classify3G(rscp, ecNo)
            else -> evaluator.classifyLte(rsrp, rsrq, sinr)
        }
        val effectiveValidated = if (cellActive) cellValidated else false
        val effectiveProbe = if (cellActive) probeOk else false
        val shouldCount = countFailure && cellActive
        val (status, autoReady) = if (cellActive) {
            evaluator.evaluateMobileLink(
                networkType = networkType,
                primaryDbm = primaryDbm,
                quality = quality,
                isCellularActive = true,
                isValidated = effectiveValidated,
                probeOk = effectiveProbe,
                nowMs = now,
                countFailure = shouldCount
            )
        } else {
            evaluator.resetMobileFailures()
            val idleStatus = if (networkType == "NONE") {
                LinkStatus.OFFLINE
            } else if (quality == SignalQuality.CELL_EDGE) {
                LinkStatus.UNSTABLE
            } else {
                LinkStatus.HEALTHY
            }
            idleStatus to false
        }
        lastAutoRecoverReady = autoReady

        val bandLabel = if (networkType == "3G") {
            if (arfcn != null) "UARFCN $arfcn" else "3G WCDMA"
        } else {
            evaluator.earfcnToBand(arfcn)
        }

        return MobileSnapshot(
            timestampMs = now,
            operatorName = operator,
            networkType = networkType,
            rsrpDbm = rsrp,
            rsrqDb = rsrq,
            sinrDb = sinr,
            rscpDbm = rscp,
            ecNoDb = ecNo,
            pci = pci,
            tac = tac,
            earfcnOrUarfcn = arfcn,
            bandLabel = bandLabel,
            isCellularActive = cellActive,
            isValidated = effectiveValidated,
            probeOk = effectiveProbe,
            latencyMs = if (cellActive) latencyMs else null,
            jitterMs = if (cellActive) jitterMs else null,
            packetLossPct = if (cellActive) lossPct else 0,
            pingPongCount = pingPongSwitches,
            fellBackTo3G = fellTo3G,
            quality = quality,
            status = status,
            primaryMetricDbm = primaryDbm
        )
    }

    private fun readCellularNetworkState(): Pair<Boolean, Boolean> {
        val cm = connectivity ?: return false to false
        return try {
            val active = cm.activeNetwork
            val caps = active?.let { cm.getNetworkCapabilities(it) }
            val activeIsCell = caps?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true
            val activeValid = activeIsCell && caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
            activeIsCell to activeValid
        } catch (_: Throwable) {
            false to false
        }
    }

    @SuppressLint("MissingPermission")
    private fun readNetworkType(tm: TelephonyManager): String {
        val hasPhone = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED
        if (!hasPhone) {
            return if (readCellularNetworkState().first) "LTE" else "NONE"
        }
        return try {
            when (tm.dataNetworkType) {
                TelephonyManager.NETWORK_TYPE_NR -> "5G"
                TelephonyManager.NETWORK_TYPE_LTE -> "LTE"
                TelephonyManager.NETWORK_TYPE_UMTS,
                TelephonyManager.NETWORK_TYPE_HSDPA,
                TelephonyManager.NETWORK_TYPE_HSUPA,
                TelephonyManager.NETWORK_TYPE_HSPA,
                TelephonyManager.NETWORK_TYPE_HSPAP,
                TelephonyManager.NETWORK_TYPE_EVDO_0,
                TelephonyManager.NETWORK_TYPE_EVDO_A,
                TelephonyManager.NETWORK_TYPE_EVDO_B -> "3G"
                TelephonyManager.NETWORK_TYPE_GPRS,
                TelephonyManager.NETWORK_TYPE_EDGE,
                TelephonyManager.NETWORK_TYPE_CDMA,
                TelephonyManager.NETWORK_TYPE_1xRTT -> "2G"
                else -> "NONE"
            }
        } catch (_: SecurityException) {
            if (readCellularNetworkState().first) "LTE" else "NONE"
        } catch (_: Throwable) {
            "NONE"
        }
    }

    private fun cleanLteRsrp(raw: Int): Int? {
        if (raw == Int.MAX_VALUE || raw == Int.MIN_VALUE) return null
        // -44 dBm es el tope 3GPP que varios modems entregan como lectura en cache/saturada
        if (raw >= -45 || raw < -145) return null
        return raw
    }

    private fun clean3gDbm(raw: Int): Int? {
        if (raw == Int.MAX_VALUE || raw == Int.MIN_VALUE) return null
        if (raw > -30 || raw < -145) return null
        return raw
    }

    private fun cleanSmallDb(raw: Int, minValid: Int, maxValid: Int): Int? {
        if (raw == Int.MAX_VALUE || raw == Int.MIN_VALUE) return null
        if (raw < minValid || raw > maxValid) return null
        return raw
    }

    private fun normalizeSinr(raw: Int): Int? {
        if (raw == Int.MAX_VALUE || raw == Int.MIN_VALUE) return null
        if (raw < -200 || raw > 400) return null
        return if (abs(raw) > 40) raw / 10 else raw
    }

    private fun cleanId(raw: Int): Int? {
        if (raw == Int.MAX_VALUE || raw == Int.MIN_VALUE || raw < 0) return null
        return raw
    }
}
