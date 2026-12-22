package com.mike.senalguard

import android.content.Context
import android.content.Intent
import android.net.Network
import android.net.Uri
import android.os.Build
import android.provider.Settings
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class OptimizationEngine(
    private val context: Context,
    private val diagnostics: NetDiagnostics,
    private val evaluator: SignalHealthEvaluator,
    private val logStore: SignalLogStore
) {
    private val timeFmt = SimpleDateFormat("HH:mm:ss", Locale.getDefault())

    private fun line(msg: String, level: String = "INFO"): ConsoleLine {
        return ConsoleLine(timeFmt.format(Date()), msg, level)
    }

    suspend fun optimizeMobile(
        snapshot: MobileSnapshot,
        mode: OperationMode,
        onLine: (ConsoleLine) -> Unit
    ) {
        val now = System.currentTimeMillis()
        onLine(line("Iniciando diagnóstico Red Móvil (${snapshot.networkType} · ${snapshot.bandLabel})..."))
        delay(200)

        onLine(line("Leyendo métricas: ${snapshot.primaryMetricDbm ?: "—"} dBm | RSRQ ${snapshot.rsrqDb ?: "—"} dB | SINR ${snapshot.sinrDb ?: "—"} dB"))
        if (snapshot.pingPongCount >= 3) {
            onLine(line("Alerta: salto frecuente entre torres (${snapshot.pingPongCount} cambios PCI recientes).", "WARN"))
        }
        if (snapshot.fellBackTo3G) {
            onLine(line("Degradación detectada: bajó de 4G LTE a 3G en este tramo.", "WARN"))
        }

        onLine(line("Ejecutando sonda HTTP real anti-'4G fantasma'..."))
        val probe = diagnostics.runHttpProbe()
        if (probe.ok) {
            onLine(line("Sonda exitosa: ${probe.detail}.", "OK"))
            if (!snapshot.isValidated) {
                onLine(line("Nota: Android no marcó VALIDATED (típico en roaming o DNS privado), pero el tráfico sí responde.", "INFO"))
            }
        } else {
            onLine(line("Fallo de tráfico: ${probe.detail}", "ERR"))
        }

        val cooldownLeft = evaluator.mobileCooldownRemainingSec(now)
        if (probe.ok && snapshot.quality != SignalQuality.CELL_EDGE) {
            evaluator.resetMobileFailures()
            onLine(line("Enlace saludable. No conviene reiniciar datos para evitar microcortes innecesarios.", "OK"))
            logStore.insertLog(
                SignalLogEntry(
                    timestampMs = now,
                    origin = LogOrigin.MOVIL,
                    networkLabel = "${snapshot.networkType} ${snapshot.bandLabel}",
                    dbm = snapshot.primaryMetricDbm,
                    quality = snapshot.quality.label,
                    status = "Optimización",
                    latencyMs = probe.latencyMs,
                    note = "Verificado saludable (${probe.detail})"
                )
            )
            return
        }

        if (cooldownLeft > 0) {
            onLine(line("Enfriamiento activo (${cooldownLeft}s) para proteger llamadas y estabilidad.", "WARN"))
            return
        }

        if (mode == OperationMode.SHIZUKU && ShizukuBridge.hasPermission()) {
            onLine(line("Intentando renegociar datos móviles vía Shizuku...", "INFO"))
            val res = ShizukuBridge.refreshMobileData()
            evaluator.markMobileRecoveryTriggered(now)
            if (res.ok) {
                onLine(line(res.output, "OK"))
                onLine(line("Esperando renegociación IP/DNS en la torre (hasta ~10s)...", "INFO"))
                val delaysMs = listOf(4000L, 3000L, 3000L)
                var recheck: NetDiagnostics.HttpProbeResult? = null
                for ((idx, waitMs) in delaysMs.withIndex()) {
                    delay(waitMs)
                    val attempt = diagnostics.runHttpProbe()
                    recheck = attempt
                    if (attempt.ok) {
                        evaluator.resetMobileFailures()
                        onLine(line("Recuperado (intento ${idx + 1}): ${attempt.detail}", "OK"))
                        break
                    } else {
                        onLine(line("Reintento ${idx + 1}/3: ${attempt.detail}", "WARN"))
                    }
                }
                val finalRecheck = recheck ?: probe
                logStore.insertLog(
                    SignalLogEntry(
                        timestampMs = System.currentTimeMillis(),
                        origin = LogOrigin.MOVIL,
                        networkLabel = "${snapshot.networkType} ${snapshot.bandLabel}",
                        dbm = snapshot.primaryMetricDbm,
                        quality = snapshot.quality.label,
                        status = if (finalRecheck.ok) "Recuperación Shizuku" else "Shizuku sin tráfico",
                        latencyMs = finalRecheck.latencyMs,
                        note = finalRecheck.detail
                    )
                )
            } else {
                onLine(line("${res.output}. Abriendo alternativa en Ajustes.", "WARN"))
                openMobileNetworkSettings()
            }
        } else {
            evaluator.markMobileRecoveryTriggered(now)
            onLine(line("Modo Estándar: Android bloquea el reinicio directo de radio sin Shizuku/root.", "WARN"))
            onLine(line("Usa 'Ajustes red' o '*#*#4636#*#*' para refrescar la sesión de torre.", "INFO"))
            logStore.insertLog(
                SignalLogEntry(
                    timestampMs = now,
                    origin = LogOrigin.MOVIL,
                    networkLabel = "${snapshot.networkType} ${snapshot.bandLabel}",
                    dbm = snapshot.primaryMetricDbm,
                    quality = snapshot.quality.label,
                    status = "Diagnóstico Móvil",
                    latencyMs = probe.latencyMs,
                    note = "Sugerido refresco manual (${probe.detail})"
                )
            )
        }
    }

    suspend fun optimizeWifi(
        snapshot: WifiSnapshot,
        mode: OperationMode,
        boundNetwork: Network? = null,
        onLine: (ConsoleLine) -> Unit
    ) {
        val now = System.currentTimeMillis()
        onLine(line("Iniciando diagnóstico Wi-Fi (${snapshot.ssid} · ${snapshot.bandLabel})..."))
        delay(200)

        if (!snapshot.isConnected) {
            if (snapshot.nearbyAps.isNotEmpty()) {
                onLine(line("Se detectan ${snapshot.nearbyAps.size} redes vecinas, pero Android no reporta asociación Wi-Fi activa.", "WARN"))
            } else {
                onLine(line("No hay red Wi-Fi conectada. Abre el panel Wi-Fi para elegir una red.", "WARN"))
            }
            return
        }

        val is5g = snapshot.frequencyMhz >= 4900
        val rec = evaluator.recommendWifiChannel(
            currentChannel = snapshot.channel.takeIf { it > 0 },
            aps = snapshot.nearbyAps,
            prefer5Ghz = is5g,
            sameSsid5Ghz = snapshot.sameSsidOn5Ghz
        )
        onLine(line("Canal actual: ${if (snapshot.channel > 0) snapshot.channel else "—"} (${snapshot.rssiDbm ?: "—"} dBm · TX ${snapshot.txLinkMbps} / RX ${snapshot.rxLinkMbps} Mbps)"))
        onLine(line("Análisis de canales: ${rec.reason}", if (rec.suggest5Ghz || (snapshot.channel > 0 && rec.recommendedChannel != snapshot.channel)) "WARN" else "OK"))

        onLine(line("Ejecutando sonda HTTP anti-portal cautivo..."))
        val probe = diagnostics.runHttpProbe(boundNetwork)
        if (probe.captiveSuspected || snapshot.isCaptivePortal) {
            onLine(line("Portal cautivo detectado: requiere iniciar sesión en la red.", "WARN"))
        } else if (probe.ok) {
            onLine(line("Salida a internet verificada (${probe.detail}).", "OK"))
        } else {
            onLine(line("Wi-Fi sin salida real: ${probe.detail}", "ERR"))
        }

        onLine(line("Probando latencia DNS (${snapshot.routerDnsIp} vs 1.1.1.1 / 8.8.8.8)..."))
        val dns = diagnostics.benchmarkDns(snapshot.routerDnsIp, boundNetwork)
        val dnsText = dns.results.joinToString(" · ") { r ->
            "${r.label}: ${if (r.ok && r.latencyMs != null) "${r.latencyMs}ms" else r.detail}"
        }
        onLine(line(dnsText, if (dns.fastestLabel != null) "OK" else "WARN"))

        val cooldownLeft = evaluator.wifiCooldownRemainingSec(now)
        if (probe.ok && !snapshot.isCaptivePortal && snapshot.quality != SignalQuality.CELL_EDGE) {
            evaluator.resetWifiFailures()
            onLine(line("Wi-Fi operativo. Si el canal está saturado, cámbialo en el panel del router.", "OK"))
            logStore.insertLog(
                SignalLogEntry(
                    timestampMs = now,
                    origin = LogOrigin.WIFI,
                    networkLabel = "${snapshot.ssid} (${snapshot.bandLabel})",
                    dbm = snapshot.rssiDbm,
                    quality = snapshot.quality.label,
                    status = "Optimización",
                    latencyMs = probe.latencyMs,
                    note = "Mejor DNS: ${dns.fastestLabel ?: "N/A"} | Canal rec: ${rec.recommendedChannel}"
                )
            )
            return
        }

        if (cooldownLeft > 0) {
            onLine(line("Enfriamiento Wi-Fi activo (${cooldownLeft}s).", "WARN"))
            return
        }

        if (mode == OperationMode.SHIZUKU && ShizukuBridge.hasPermission()) {
            onLine(line("Refrescando interfaz Wi-Fi vía Shizuku ('cmd wifi')..."))
            val res = ShizukuBridge.refreshWifiRadio()
            evaluator.markWifiRecoveryTriggered(now)
            if (res.ok) {
                onLine(line(res.output, "OK"))
                delay(3500)
                val recheck = diagnostics.runHttpProbe()
                onLine(line("Verificación posterior: ${recheck.detail}", if (recheck.ok) "OK" else "WARN"))
                logStore.insertLog(
                    SignalLogEntry(
                        timestampMs = System.currentTimeMillis(),
                        origin = LogOrigin.WIFI,
                        networkLabel = "${snapshot.ssid} (${snapshot.bandLabel})",
                        dbm = snapshot.rssiDbm,
                        quality = snapshot.quality.label,
                        status = if (recheck.ok) "Recuperación Shizuku" else "Wi-Fi sin salida",
                        latencyMs = recheck.latencyMs,
                        note = recheck.detail
                    )
                )
            } else {
                onLine(line(res.output, "WARN"))
            }
        } else {
            evaluator.markWifiRecoveryTriggered(now)
            onLine(line("Modo Estándar: desde Android 10 las apps no pueden apagar Wi-Fi directamente.", "WARN"))
            onLine(line("Usa 'Panel Wi-Fi' para reconectar o 'Panel Router' para cambiar canal/DNS.", "INFO"))
            logStore.insertLog(
                SignalLogEntry(
                    timestampMs = now,
                    origin = LogOrigin.WIFI,
                    networkLabel = "${snapshot.ssid} (${snapshot.bandLabel})",
                    dbm = snapshot.rssiDbm,
                    quality = snapshot.quality.label,
                    status = "Diagnóstico Wi-Fi",
                    latencyMs = probe.latencyMs,
                    note = "Canal rec: ${rec.recommendedChannel} | ${probe.detail}"
                )
            )
        }
    }

    fun openMobileNetworkSettings() {
        try {
            val intent = Intent(Settings.ACTION_DATA_ROAMING_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        } catch (_: Throwable) {
            try {
                context.startActivity(Intent(Settings.ACTION_WIRELESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (_: Throwable) {
            }
        }
    }

    fun openRadioTestMenu(): Boolean {
        return try {
            val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:*%23*%234636%23*%23*"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            true
        } catch (_: Throwable) {
            false
        }
    }

    fun openWifiPanel() {
        try {
            val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                Intent(Settings.Panel.ACTION_WIFI)
            } else {
                Intent(Settings.ACTION_WIFI_SETTINGS)
            }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        } catch (_: Throwable) {
            try {
                context.startActivity(Intent(Settings.ACTION_WIFI_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (_: Throwable) {
            }
        }
    }

    fun openInternetPanel() {
        try {
            val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY)
            } else {
                Intent(Settings.ACTION_WIRELESS_SETTINGS)
            }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        } catch (_: Throwable) {
        }
    }

    fun openRouterWebPanel(gatewayIp: String): Boolean {
        if (gatewayIp.isBlank() || gatewayIp == "—") return false
        return try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse("http://$gatewayIp"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            true
        } catch (_: Throwable) {
            false
        }
    }
}
