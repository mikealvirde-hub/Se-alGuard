package com.mike.senalguard

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.ScanResult
import android.net.wifi.SupplicantState
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.os.Build
import androidx.core.content.ContextCompat
import java.net.Inet4Address
import java.util.concurrent.CopyOnWriteArrayList

class WifiMonitor(
    private val context: Context,
    private val evaluator: SignalHealthEvaluator
) {
    private val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
    private val connectivity = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

    private val scanAttemptTimestamps = CopyOnWriteArrayList<Long>()

    @Volatile
    private var cachedWifiInfo: WifiInfo? = null
    @Volatile
    private var cachedWifiNetwork: Network? = null
    @Volatile
    private var cachedLinkProps: LinkProperties? = null
    @Volatile
    private var cachedWifiCaps: NetworkCapabilities? = null
    private var callbackRegistered = false

    @Volatile
    var currentWifiNetwork: Network? = null
        private set

    @Volatile
    var lastAutoRecoverReady: Boolean = false
        private set

    private val networkCallback: ConnectivityManager.NetworkCallback = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        object : ConnectivityManager.NetworkCallback(FLAG_INCLUDE_LOCATION_INFO) {
            override fun onAvailable(network: Network) {
                cachedWifiNetwork = network
            }

            override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                if (networkCapabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
                    cachedWifiNetwork = network
                    cachedWifiCaps = networkCapabilities
                    val ti = networkCapabilities.transportInfo as? WifiInfo
                    if (ti != null) cachedWifiInfo = ti
                }
            }

            override fun onLinkPropertiesChanged(network: Network, linkProperties: LinkProperties) {
                if (network == cachedWifiNetwork) {
                    cachedLinkProps = linkProperties
                }
            }

            override fun onLost(network: Network) {
                if (network == cachedWifiNetwork) {
                    cachedWifiNetwork = null
                    cachedWifiInfo = null
                    cachedLinkProps = null
                    cachedWifiCaps = null
                }
            }
        }
    } else {
        object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                cachedWifiNetwork = network
            }

            override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                if (networkCapabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
                    cachedWifiNetwork = network
                    cachedWifiCaps = networkCapabilities
                }
            }

            override fun onLinkPropertiesChanged(network: Network, linkProperties: LinkProperties) {
                if (network == cachedWifiNetwork) {
                    cachedLinkProps = linkProperties
                }
            }

            override fun onLost(network: Network) {
                if (network == cachedWifiNetwork) {
                    cachedWifiNetwork = null
                    cachedLinkProps = null
                    cachedWifiCaps = null
                }
            }
        }
    }

    fun start() {
        if (callbackRegistered) return
        val cm = connectivity ?: return
        try {
            val request = NetworkRequest.Builder()
                .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                .build()
            cm.registerNetworkCallback(request, networkCallback)
            callbackRegistered = true
        } catch (_: Throwable) {
            try {
                cm.registerDefaultNetworkCallback(networkCallback)
                callbackRegistered = true
            } catch (_: Throwable) {
            }
        }
    }

    fun stop() {
        if (!callbackRegistered) return
        try {
            connectivity?.unregisterNetworkCallback(networkCallback)
        } catch (_: Throwable) {
        }
        callbackRegistered = false
    }

    fun triggerScan(): Boolean {
        val wm = wifiManager ?: return false
        val now = System.currentTimeMillis()
        pruneOldScans(now)
        if (scanAttemptTimestamps.size >= 4) {
            return false
        }
        return try {
            @Suppress("DEPRECATION")
            val started = wm.startScan()
            scanAttemptTimestamps.add(now)
            started
        } catch (_: Throwable) {
            false
        }
    }

    private fun pruneOldScans(nowMs: Long) {
        val windowMs = 120_000L
        val old = scanAttemptTimestamps.filter { (nowMs - it) >= windowMs }
        scanAttemptTimestamps.removeAll(old.toSet())
    }

    @SuppressLint("MissingPermission")
    fun readSnapshot(
        probeOk: Boolean,
        internetLatencyMs: Int?,
        countFailure: Boolean = false
    ): WifiSnapshot {
        val now = System.currentTimeMillis()
        pruneOldScans(now)
        val remaining = (4 - scanAttemptTimestamps.size).coerceIn(0, 4)
        val resetSec = if (scanAttemptTimestamps.isNotEmpty() && remaining < 4) {
            val oldest = scanAttemptTimestamps.minOrNull() ?: now
            ((120_000L - (now - oldest)).coerceAtLeast(0L) / 1000L).toInt()
        } else {
            0
        }

        val cm = connectivity
        val wm = wifiManager

        val (wifiNet, wifiCaps) = findWifiNetwork(cm)
        currentWifiNetwork = wifiNet
        val hasWifiTransport = wifiNet != null && wifiCaps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true

        val transportWifiInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (wifiCaps?.transportInfo as? WifiInfo) ?: cachedWifiInfo
        } else {
            null
        }
        val legacyInfo = readLegacyWifiInfo(wm)
        val info = pickBestWifiInfo(transportWifiInfo, legacyInfo)

        val wifiEnabled = try {
            wm?.isWifiEnabled == true
        } catch (_: Throwable) {
            false
        }

        val supplicantState = info?.supplicantState ?: legacyInfo?.supplicantState
        val isExplicitlyDisconnected = supplicantState == SupplicantState.DISCONNECTED ||
            supplicantState == SupplicantState.INACTIVE ||
            supplicantState == SupplicantState.INTERFACE_DISABLED ||
            supplicantState == SupplicantState.UNINITIALIZED ||
            supplicantState == SupplicantState.INVALID

        val supplicantCompleted = supplicantState == SupplicantState.COMPLETED ||
            legacyInfo?.supplicantState == SupplicantState.COMPLETED

        val rssiCandidate = resolveRssi(transportWifiInfo, legacyInfo)
        val freqCandidate = resolveFrequency(transportWifiInfo, legacyInfo)
        val hasValidAssociation = !isExplicitlyDisconnected && (rssiCandidate != null || freqCandidate >= 2400)

        // Android 12+ suele reportar networkId == -1 incluso conectado: no depender de ese campo
        val isConnected = hasWifiTransport || (wifiEnabled && (supplicantCompleted || hasValidAssociation))

        val validated = isConnected && wifiCaps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
        val captive = isConnected && wifiCaps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL) == true

        val ssid = if (isConnected) resolveSsid(transportWifiInfo, legacyInfo) else "Desconectado"
        val bssid = if (isConnected) resolveBssid(transportWifiInfo, legacyInfo) else "—"
        val freq = if (isConnected) freqCandidate else 0
        val channel = evaluator.frequencyToChannel(freq)
        val rssi = if (isConnected) rssiCandidate else null
        val txSpeed = if (isConnected) resolveTxSpeed(transportWifiInfo, legacyInfo) else 0
        val rxSpeed = if (isConnected) resolveRxSpeed(transportWifiInfo, legacyInfo) else 0

        val bandLabel = when {
            freq >= 5900 -> "6 GHz"
            freq >= 4900 -> "5 GHz"
            freq >= 2400 -> "2.4 GHz"
            else -> "—"
        }

        val stdLabel = if (isConnected && info != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            when (info.wifiStandard) {
                ScanResult.WIFI_STANDARD_LEGACY -> "Wi-Fi 1/2/3"
                ScanResult.WIFI_STANDARD_11N -> "Wi-Fi 4 (802.11n)"
                ScanResult.WIFI_STANDARD_11AC -> "Wi-Fi 5 (802.11ac)"
                ScanResult.WIFI_STANDARD_11AX -> "Wi-Fi 6 (802.11ax)"
                8 -> "Wi-Fi 7 (802.11be)"
                else -> "Wi-Fi"
            }
        } else if (isConnected) {
            "Wi-Fi"
        } else {
            "—"
        }

        val linkProps = if (isConnected) {
            (wifiNet?.let { cm?.getLinkProperties(it) }) ?: cachedLinkProps
        } else {
            null
        }
        // Solo usar dhcpInfo heredado cuando realmente esta conectado (evita mostrar un gateway viejo 192.168.0.1 desconectado)
        val localIp = if (isConnected) {
            linkProps?.linkAddresses
                ?.map { it.address }
                ?.firstOrNull { it is Inet4Address }
                ?.hostAddress
                ?: readLegacyLocalIp(wm)
        } else {
            "—"
        }
        val gatewayIp = if (isConnected) {
            linkProps?.routes
                ?.firstOrNull { it.isDefaultRoute && it.gateway is Inet4Address }
                ?.gateway
                ?.hostAddress
                ?: readLegacyGateway(wm)
        } else {
            "—"
        }
        val routerDnsIp = if (isConnected) {
            linkProps?.dnsServers
                ?.firstOrNull { it is Inet4Address }
                ?.hostAddress
                ?: gatewayIp
        } else {
            "—"
        }

        val nearby = readScanResults(wm, bssid)
        val same5g = if (isConnected && freq in 2400..2500 && ssid != "Desconectado" && !ssid.startsWith("Wi-Fi conect")) {
            nearby.filter { it.is5Ghz && it.ssid.equals(ssid, ignoreCase = true) }
                .maxByOrNull { it.rssiDbm }
        } else {
            null
        }

        val isDefaultWifi = isWifiDefaultNetwork(cm)
        val effectiveProbeOk = if (isConnected && isDefaultWifi) probeOk else (probeOk && validated)
        val quality = evaluator.classifyWifi(rssi)
        val (status, autoReady) = evaluator.evaluateWifiLink(
            isConnected = isConnected,
            isCaptivePortal = captive,
            quality = quality,
            isValidated = validated,
            probeOk = effectiveProbeOk,
            nowMs = now,
            countFailure = countFailure && isConnected && isDefaultWifi
        )
        lastAutoRecoverReady = autoReady

        return WifiSnapshot(
            timestampMs = now,
            isConnected = isConnected,
            ssid = ssid,
            bssid = bssid,
            frequencyMhz = freq,
            channel = channel,
            bandLabel = bandLabel,
            standardLabel = stdLabel,
            rssiDbm = rssi,
            txLinkMbps = txSpeed.coerceAtLeast(0),
            rxLinkMbps = rxSpeed.coerceAtLeast(0),
            localIp = localIp,
            gatewayIp = gatewayIp,
            routerDnsIp = routerDnsIp,
            isValidated = validated,
            isCaptivePortal = captive,
            probeOk = effectiveProbeOk,
            internetLatencyMs = if (isConnected) internetLatencyMs else null,
            quality = quality,
            status = status,
            nearbyAps = nearby,
            sameSsidOn5Ghz = same5g,
            scansRemainingInWindow = remaining,
            nextScanResetSec = resetSec
        )
    }

    @Suppress("DEPRECATION")
    private fun findWifiNetwork(cm: ConnectivityManager?): Pair<Network?, NetworkCapabilities?> {
        if (cm == null) return null to null
        try {
            val active = cm.activeNetwork
            val activeCaps = active?.let { cm.getNetworkCapabilities(it) }
            if (active != null && activeCaps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true) {
                return active to activeCaps
            }
        } catch (_: Throwable) {
        }
        val cNet = cachedWifiNetwork
        if (cNet != null) {
            try {
                val cCaps = cm.getNetworkCapabilities(cNet) ?: cachedWifiCaps
                if (cCaps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true) {
                    return cNet to cCaps
                }
            } catch (_: Throwable) {
            }
        }
        try {
            for (net in cm.allNetworks) {
                val caps = cm.getNetworkCapabilities(net)
                if (caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true) {
                    return net to caps
                }
            }
        } catch (_: Throwable) {
        }
        return null to null
    }

    fun isWifiDefaultNetwork(): Boolean = isWifiDefaultNetwork(connectivity)

    private fun isWifiDefaultNetwork(cm: ConnectivityManager?): Boolean {
        return try {
            val caps = cm?.activeNetwork?.let { cm.getNetworkCapabilities(it) }
            caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        } catch (_: Throwable) {
            false
        }
    }

    private fun pickBestWifiInfo(primary: WifiInfo?, fallback: WifiInfo?): WifiInfo? {
        if (primary == null) return fallback
        if (fallback == null) return primary
        val primaryValid = primary.rssi in -120..-10 || primary.frequency >= 2400
        return if (primaryValid) primary else fallback
    }

    private fun resolveSsid(primary: WifiInfo?, fallback: WifiInfo?): String {
        val raw1 = cleanSsidRaw(primary?.ssid)
        if (raw1 != null) return raw1
        val raw2 = cleanSsidRaw(fallback?.ssid)
        if (raw2 != null) return raw2
        return "Wi-Fi conectado (activa Ubicación)"
    }

    private fun resolveBssid(primary: WifiInfo?, fallback: WifiInfo?): String {
        val b1 = primary?.bssid
        if (!b1.isNullOrBlank() && b1 != "02:00:00:00:00:00") return b1
        val b2 = fallback?.bssid
        if (!b2.isNullOrBlank() && b2 != "02:00:00:00:00:00") return b2
        return "—"
    }

    private fun resolveFrequency(primary: WifiInfo?, fallback: WifiInfo?): Int {
        val f1 = primary?.frequency ?: 0
        if (f1 >= 2400) return f1
        val f2 = fallback?.frequency ?: 0
        return if (f2 >= 2400) f2 else 0
    }

    private fun resolveRssi(primary: WifiInfo?, fallback: WifiInfo?): Int? {
        val r1 = primary?.rssi
        if (r1 != null && r1 in -120..-10) return r1
        val r2 = fallback?.rssi
        if (r2 != null && r2 in -120..-10) return r2
        return null
    }

    private fun resolveTxSpeed(primary: WifiInfo?, fallback: WifiInfo?): Int {
        val s1 = primary?.let { if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) it.txLinkSpeedMbps else it.linkSpeed } ?: 0
        if (s1 > 0) return s1
        return fallback?.let { if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) it.txLinkSpeedMbps else it.linkSpeed } ?: 0
    }

    private fun resolveRxSpeed(primary: WifiInfo?, fallback: WifiInfo?): Int {
        val s1 = primary?.let { if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) it.rxLinkSpeedMbps else it.linkSpeed } ?: 0
        if (s1 > 0) return s1
        return fallback?.let { if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) it.rxLinkSpeedMbps else it.linkSpeed } ?: 0
    }

    @Suppress("DEPRECATION")
    private fun readLegacyWifiInfo(wm: WifiManager?): WifiInfo? {
        return try {
            wm?.connectionInfo
        } catch (_: Throwable) {
            null
        }
    }

    @Suppress("DEPRECATION")
    private fun readLegacyLocalIp(wm: WifiManager?): String {
        return try {
            val ip = wm?.dhcpInfo?.ipAddress ?: 0
            if (ip == 0) "—" else formatIntIpv4(ip)
        } catch (_: Throwable) {
            "—"
        }
    }

    @Suppress("DEPRECATION")
    private fun readLegacyGateway(wm: WifiManager?): String {
        return try {
            val gw = wm?.dhcpInfo?.gateway ?: 0
            if (gw == 0) "—" else formatIntIpv4(gw)
        } catch (_: Throwable) {
            "—"
        }
    }

    private fun formatIntIpv4(ip: Int): String {
        return String.format(
            "%d.%d.%d.%d",
            ip and 0xFF,
            (ip shr 8) and 0xFF,
            (ip shr 16) and 0xFF,
            (ip shr 24) and 0xFF
        )
    }

    @SuppressLint("MissingPermission")
    private fun readScanResults(wm: WifiManager?, connectedBssid: String): List<WifiApInfo> {
        val manager = wm ?: return emptyList()
        val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val nearbyPerm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.NEARBY_WIFI_DEVICES) == PackageManager.PERMISSION_GRANTED
        } else {
            false
        }
        if (!fine && !nearbyPerm) return emptyList()

        return try {
            manager.scanResults.orEmpty().mapNotNull { sr ->
                val freq = sr.frequency
                val ch = evaluator.frequencyToChannel(freq)
                if (ch == 0) {
                    null
                } else {
                    val rawSsid = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        sr.wifiSsid?.toString() ?: ""
                    } else {
                        @Suppress("DEPRECATION")
                        sr.SSID ?: ""
                    }
                    val cleanName = cleanSsidRaw(rawSsid) ?: "(Oculta)"
                    val width = when (sr.channelWidth) {
                        ScanResult.CHANNEL_WIDTH_40MHZ -> 40
                        ScanResult.CHANNEL_WIDTH_80MHZ -> 80
                        ScanResult.CHANNEL_WIDTH_160MHZ -> 160
                        else -> 20
                    }
                    WifiApInfo(
                        ssid = cleanName,
                        bssid = sr.BSSID ?: "",
                        frequencyMhz = freq,
                        channel = ch,
                        widthMhz = width,
                        rssiDbm = sr.level,
                        is5Ghz = freq >= 4900,
                        isConnected = connectedBssid != "—" && connectedBssid.equals(sr.BSSID, ignoreCase = true)
                    )
                }
            }.sortedByDescending { it.rssiDbm }
        } catch (_: SecurityException) {
            emptyList()
        } catch (_: Throwable) {
            emptyList()
        }
    }

    private fun cleanSsidRaw(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val trimmed = raw.trim().removePrefix("\"").removeSuffix("\"")
        if (trimmed.isBlank() || trimmed.equals("<unknown ssid>", ignoreCase = true)) return null
        return trimmed
    }
}
