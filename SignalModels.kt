package com.mike.senalguard

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

enum class AppTab(val label: String) {
    RESUMEN("Resumen"),
    MOVIL("Móvil"),
    WIFI("Wi-Fi"),
    BITACORA("Bitácora"),
    LIMITES("Límites")
}

enum class SignalQuality(val label: String, val score: Int) {
    EXCELLENT("Excelente", 4),
    GOOD("Buena", 3),
    MID_CELL("Media", 2),
    CELL_EDGE("Borde / Débil", 1),
    NO_SERVICE("Sin servicio", 0)
}

enum class LinkStatus(val label: String) {
    HEALTHY("Saludable"),
    UNSTABLE("Inestable"),
    STALLED_DATA("Sin tráfico real"),
    CAPTIVE_PORTAL("Portal cautivo"),
    OFFLINE("Sin conexión")
}

enum class LogOrigin(val tag: String) {
    MOVIL("MOVIL"),
    WIFI("WIFI")
}

enum class OperationMode(val label: String) {
    STANDARD("Estándar"),
    SHIZUKU("Shizuku")
}

data class ConsoleLine(
    val timeLabel: String,
    val message: String,
    val level: String = "INFO" // INFO, OK, WARN, ERR
)

data class MobileSnapshot(
    val timestampMs: Long = 0L,
    val operatorName: String = "Sin operador",
    val networkType: String = "NONE", // LTE, 3G, 2G, 5G, NONE
    val rsrpDbm: Int? = null,
    val rsrqDb: Int? = null,
    val sinrDb: Int? = null,
    val rscpDbm: Int? = null,
    val ecNoDb: Int? = null,
    val pci: Int? = null,
    val tac: Int? = null,
    val earfcnOrUarfcn: Int? = null,
    val bandLabel: String = "—",
    val isCellularActive: Boolean = false,
    val isValidated: Boolean = false,
    val probeOk: Boolean = false,
    val latencyMs: Int? = null,
    val jitterMs: Int? = null,
    val packetLossPct: Int = 0,
    val pingPongCount: Int = 0,
    val fellBackTo3G: Boolean = false,
    val quality: SignalQuality = SignalQuality.NO_SERVICE,
    val status: LinkStatus = LinkStatus.OFFLINE,
    val primaryMetricDbm: Int? = null
)

data class WifiApInfo(
    val ssid: String,
    val bssid: String,
    val frequencyMhz: Int,
    val channel: Int,
    val widthMhz: Int,
    val rssiDbm: Int,
    val is5Ghz: Boolean,
    val isConnected: Boolean = false
)

data class ChannelScore(
    val channel: Int,
    val congestionScore: Int, // 0 libre - 100 saturado
    val overlappingAps: Int
)

data class ChannelRecommendation(
    val currentChannel: Int?,
    val recommendedChannel: Int,
    val bandLabel: String,
    val reason: String,
    val suggest5Ghz: Boolean,
    val scores: List<ChannelScore>
)

data class WifiSnapshot(
    val timestampMs: Long = 0L,
    val isConnected: Boolean = false,
    val ssid: String = "Desconectado",
    val bssid: String = "—",
    val frequencyMhz: Int = 0,
    val channel: Int = 0,
    val bandLabel: String = "—",
    val standardLabel: String = "—",
    val rssiDbm: Int? = null,
    val txLinkMbps: Int = 0,
    val rxLinkMbps: Int = 0,
    val localIp: String = "—",
    val gatewayIp: String = "—",
    val routerDnsIp: String = "—",
    val isValidated: Boolean = false,
    val isCaptivePortal: Boolean = false,
    val probeOk: Boolean = false,
    val internetLatencyMs: Int? = null,
    val quality: SignalQuality = SignalQuality.NO_SERVICE,
    val status: LinkStatus = LinkStatus.OFFLINE,
    val nearbyAps: List<WifiApInfo> = emptyList(),
    val sameSsidOn5Ghz: WifiApInfo? = null,
    val scansRemainingInWindow: Int = 4,
    val nextScanResetSec: Int = 0
)

data class DnsServerResult(
    val label: String,
    val serverIp: String,
    val latencyMs: Int?,
    val ok: Boolean,
    val detail: String
)

data class DnsBenchmarkResult(
    val timestampMs: Long,
    val results: List<DnsServerResult>,
    val fastestLabel: String?
)

data class RouterPingResult(
    val timestampMs: Long,
    val routerIp: String,
    val routerAvgMs: Int?,
    val routerJitterMs: Int?,
    val routerLossPct: Int,
    val internetAvgMs: Int?,
    val internetJitterMs: Int?,
    val internetLossPct: Int,
    val diagnosis: String
)

data class SignalLogEntry(
    val id: Long = 0L,
    val timestampMs: Long,
    val origin: LogOrigin,
    val networkLabel: String,
    val dbm: Int?,
    val quality: String,
    val status: String,
    val latencyMs: Int?,
    val note: String
)

data class AppSettings(
    val mode: OperationMode = OperationMode.STANDARD,
    val autoOptimize: Boolean = true,
    val failuresThreshold: Int = 3,
    val cooldownSeconds: Int = 120,
    val keepServiceRunning: Boolean = true
)

class SignalHealthEvaluator(
    var failuresBeforeAlert: Int = 3,
    var recoveryCooldownMs: Long = 120_000L
) {
    var consecutiveMobileFailures: Int = 0
        private set
    var consecutiveWifiFailures: Int = 0
        private set
    private var lastMobileRecoveryMs: Long = 0L
    private var lastWifiRecoveryMs: Long = 0L

    fun mobileCooldownRemainingSec(nowMs: Long): Int {
        val elapsed = nowMs - lastMobileRecoveryMs
        if (lastMobileRecoveryMs == 0L || elapsed >= recoveryCooldownMs) return 0
        return ((recoveryCooldownMs - elapsed) / 1000L).toInt()
    }

    fun wifiCooldownRemainingSec(nowMs: Long): Int {
        val elapsed = nowMs - lastWifiRecoveryMs
        if (lastWifiRecoveryMs == 0L || elapsed >= recoveryCooldownMs) return 0
        return ((recoveryCooldownMs - elapsed) / 1000L).toInt()
    }

    fun markMobileRecoveryTriggered(nowMs: Long) {
        lastMobileRecoveryMs = nowMs
    }

    fun markWifiRecoveryTriggered(nowMs: Long) {
        lastWifiRecoveryMs = nowMs
    }

    fun classifyLte(rsrp: Int?, rsrq: Int?, sinr: Int?): SignalQuality {
        if (rsrp == null && rsrq == null && sinr == null) return SignalQuality.NO_SERVICE
        val qualityRank = rsrq?.let {
            when {
                it >= -10 -> 3
                it >= -15 -> 2
                it >= -20 -> 1
                else -> 0
            }
        }
        val sinrRank = sinr?.let {
            when {
                it >= 20 -> 3
                it >= 13 -> 2
                it >= 0 -> 1
                else -> 0
            }
        }
        val powerRank = rsrp?.let {
            when {
                it >= -80 -> 3
                it >= -90 -> 2
                it >= -100 -> 1
                else -> 0
            }
        }
        val ranks = listOfNotNull(powerRank, qualityRank, sinrRank)
        return when (ranks.minOrNull() ?: 0) {
            3 -> SignalQuality.EXCELLENT
            2 -> SignalQuality.GOOD
            1 -> SignalQuality.MID_CELL
            else -> SignalQuality.CELL_EDGE
        }
    }

    fun classify3G(rscp: Int?, ecNo: Int?): SignalQuality {
        if (rscp == null) return SignalQuality.NO_SERVICE
        val powerRank = when {
            rscp >= -75 -> 3
            rscp >= -88 -> 2
            rscp >= -100 -> 1
            else -> 0
        }
        val ecRank = if (ecNo != null) {
            when {
                ecNo >= -8 -> 3
                ecNo >= -12 -> 2
                ecNo >= -16 -> 1
                else -> 0
            }
        } else {
            powerRank
        }
        return when (min(powerRank, ecRank)) {
            3 -> SignalQuality.EXCELLENT
            2 -> SignalQuality.GOOD
            1 -> SignalQuality.MID_CELL
            else -> SignalQuality.CELL_EDGE
        }
    }

    fun classifyWifi(rssi: Int?): SignalQuality {
        if (rssi == null) return SignalQuality.NO_SERVICE
        return when {
            rssi >= -55 -> SignalQuality.EXCELLENT
            rssi >= -67 -> SignalQuality.GOOD
            rssi >= -77 -> SignalQuality.MID_CELL
            else -> SignalQuality.CELL_EDGE
        }
    }

    fun resetMobileFailures() {
        consecutiveMobileFailures = 0
    }

    fun resetWifiFailures() {
        consecutiveWifiFailures = 0
    }

    fun evaluateMobileLink(
        networkType: String,
        primaryDbm: Int?,
        quality: SignalQuality,
        isCellularActive: Boolean,
        isValidated: Boolean,
        probeOk: Boolean,
        nowMs: Long,
        countFailure: Boolean = true
    ): Pair<LinkStatus, Boolean> {
        val hasRadio = networkType != "NONE" && (primaryDbm != null || quality != SignalQuality.NO_SERVICE || isCellularActive)
        if (!hasRadio) {
            if (countFailure) consecutiveMobileFailures++
            return LinkStatus.OFFLINE to false
        }
        // Si la sonda HTTP real paso (aunque Android no marque VALIDATED en roaming o DNS privado), hay trafico real
        if (probeOk) {
            consecutiveMobileFailures = 0
            val status = if (quality == SignalQuality.CELL_EDGE) LinkStatus.UNSTABLE else LinkStatus.HEALTHY
            return status to false
        }
        // Si Android valida red pero la ultima sonda fallo puntualmente, exigir umbral antes de marcar Sin trafico real
        if (countFailure) consecutiveMobileFailures++
        val status = if (isValidated && consecutiveMobileFailures < failuresBeforeAlert) {
            LinkStatus.UNSTABLE
        } else {
            LinkStatus.STALLED_DATA
        }
        val ready = countFailure &&
            consecutiveMobileFailures >= failuresBeforeAlert &&
            mobileCooldownRemainingSec(nowMs) == 0
        return status to ready
    }

    fun evaluateWifiLink(
        isConnected: Boolean,
        isCaptivePortal: Boolean,
        quality: SignalQuality,
        isValidated: Boolean,
        probeOk: Boolean,
        nowMs: Long,
        countFailure: Boolean = true
    ): Pair<LinkStatus, Boolean> {
        if (!isConnected) {
            consecutiveWifiFailures = 0
            return LinkStatus.OFFLINE to false
        }
        if (isCaptivePortal) {
            if (countFailure) consecutiveWifiFailures++
            val ready = countFailure &&
                consecutiveWifiFailures >= failuresBeforeAlert &&
                wifiCooldownRemainingSec(nowMs) == 0
            return LinkStatus.CAPTIVE_PORTAL to ready
        }
        if (probeOk) {
            consecutiveWifiFailures = 0
            val status = if (quality == SignalQuality.CELL_EDGE) LinkStatus.UNSTABLE else LinkStatus.HEALTHY
            return status to false
        }
        if (countFailure) consecutiveWifiFailures++
        val status = if (isValidated && consecutiveWifiFailures < failuresBeforeAlert) {
            LinkStatus.UNSTABLE
        } else {
            LinkStatus.STALLED_DATA
        }
        val ready = countFailure &&
            consecutiveWifiFailures >= failuresBeforeAlert &&
            wifiCooldownRemainingSec(nowMs) == 0
        return status to ready
    }

    fun frequencyToChannel(freqMhz: Int): Int {
        return when {
            freqMhz == 2484 -> 14
            freqMhz in 2412..2472 -> (freqMhz - 2407) / 5
            freqMhz in 5170..5825 -> (freqMhz - 5000) / 5
            freqMhz in 5955..7115 -> (freqMhz - 5950) / 5
            else -> 0
        }
    }

    fun recommendWifiChannel(
        currentChannel: Int?,
        aps: List<WifiApInfo>,
        prefer5Ghz: Boolean,
        sameSsid5Ghz: WifiApInfo?
    ): ChannelRecommendation {
        val candidates = if (prefer5Ghz) {
            listOf(36, 40, 44, 48, 149, 153, 157, 161)
        } else {
            listOf(1, 6, 11)
        }
        val filtered = aps.filter { it.is5Ghz == prefer5Ghz && !it.isConnected }
        val scored = candidates.map { ch ->
            var load = 0.0
            var overlapCount = 0
            for (ap in filtered) {
                val dist = abs(ap.channel - ch)
                val maxDist = if (prefer5Ghz) {
                    if (ap.widthMhz >= 80) 12 else if (ap.widthMhz >= 40) 4 else 2
                } else {
                    4
                }
                if (dist <= maxDist) {
                    overlapCount++
                    val rssiWeight = max(0.05, (ap.rssiDbm + 100).toDouble() / 55.0)
                    val overlapFactor = if (prefer5Ghz) {
                        if (dist == 0) 1.0 else 0.55
                    } else {
                        max(0.15, 1.0 - (dist * 0.2))
                    }
                    load += rssiWeight * overlapFactor * 36.0
                }
            }
            val pct = min(100, load.toInt())
            ChannelScore(ch, pct, overlapCount)
        }
        val best = scored.minByOrNull { it.congestionScore } ?: ChannelScore(if (prefer5Ghz) 36 else 1, 0, 0)
        val suggest5 = !prefer5Ghz && sameSsid5Ghz != null && sameSsid5Ghz.rssiDbm >= -75
        val reason = when {
            suggest5 -> "Tu misma red existe en 5 GHz (${sameSsid5Ghz!!.rssiDbm} dBm, canal ${sameSsid5Ghz.channel}) con menos interferencia."
            currentChannel != null && currentChannel == best.channel -> "El canal $currentChannel ya es el menos congestionado en esta banda."
            else -> "Canal ${best.channel} presenta la menor saturación (${best.congestionScore}% estimado, ${best.overlappingAps} redes vecinas)."
        }
        return ChannelRecommendation(
            currentChannel = currentChannel,
            recommendedChannel = best.channel,
            bandLabel = if (prefer5Ghz) "5 GHz" else "2.4 GHz",
            reason = reason,
            suggest5Ghz = suggest5,
            scores = scored
        )
    }

    fun earfcnToBand(earfcn: Int?): String {
        if (earfcn == null || earfcn < 0) return "—"
        return when (earfcn) {
            in 0..599 -> "B1 (2100)"
            in 600..1199 -> "B2 (1900)"
            in 1200..1949 -> "B3 (1800)"
            in 1950..2399 -> "B4 (AWS)"
            in 2400..2649 -> "B5 (850)"
            in 2750..3449 -> "B7 (2600)"
            in 5010..5179 -> "B12 (700)"
            in 5180..5279 -> "B13 (700)"
            in 66436..67335 -> "B66 (AWS-3)"
            in 9210..9659 -> "B28 (700 APT)"
            in 38650..39649 -> "B40 (2300)"
            in 39650..41589 -> "B41 (2500)"
            else -> "EARFCN $earfcn"
        }
    }
}
