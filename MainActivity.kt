package com.mike.senalguard

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.mutableStateOf
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import rikka.shizuku.Shizuku
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {

    private lateinit var logStore: SignalLogStore
    private lateinit var evaluator: SignalHealthEvaluator
    private lateinit var diagnostics: NetDiagnostics
    private lateinit var mobileMonitor: MobileMonitor
    private lateinit var wifiMonitor: WifiMonitor
    private lateinit var optimizer: OptimizationEngine

    private val uiState = mutableStateOf(DashboardUiState())
    private var lastLoggedMobileStatus: LinkStatus? = null
    private var lastLoggedWifiStatus: LinkStatus? = null
    private var lastProbeTimeMs: Long = 0L
    private var lastProbeOk: Boolean = false
    private var lastProbeLatencyMs: Int? = null
    private var lastNotifKey: String = ""

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        updatePermissionFlag()
        refreshNow(isNewProbe = false)
        maybeStartService()
    }

    private val createCsvLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            try {
                val csv = logStore.exportCsv(uiState.value.logs)
                contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(csv.toByteArray(Charsets.UTF_8))
                }
                showToast("CSV exportado correctamente")
            } catch (e: Throwable) {
                showToast("Error al guardar CSV: ${e.message ?: "desconocido"}")
            }
        }
    }

    private val shizukuBinderReceived = Shizuku.OnBinderReceivedListener {
        refreshShizukuStatus()
    }

    private val shizukuBinderDead = Shizuku.OnBinderDeadListener {
        refreshShizukuStatus()
    }

    private val shizukuPermissionListener = Shizuku.OnRequestPermissionResultListener { _, grantResult ->
        val granted = grantResult == PackageManager.PERMISSION_GRANTED
        refreshShizukuStatus()
        if (granted) {
            val updated = uiState.value.settings.copy(mode = OperationMode.SHIZUKU)
            logStore.saveSettings(updated)
            uiState.value = uiState.value.copy(settings = updated)
            showToast("Modo Shizuku activado")
        } else {
            showToast("Permiso Shizuku denegado; usando Modo Estándar")
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        logStore = SignalLogStore(this)
        val savedSettings = logStore.loadSettings()
        evaluator = SignalHealthEvaluator(
            failuresBeforeAlert = savedSettings.failuresThreshold,
            recoveryCooldownMs = savedSettings.cooldownSeconds * 1000L
        )
        diagnostics = NetDiagnostics()
        mobileMonitor = MobileMonitor(this, evaluator)
        wifiMonitor = WifiMonitor(this, evaluator)
        optimizer = OptimizationEngine(this, diagnostics, evaluator, logStore)

        uiState.value = uiState.value.copy(
            settings = savedSettings,
            logs = logStore.getLogs(),
            shizukuStatus = ShizukuBridge.statusLabel()
        )

        wifiMonitor.start()
        registerShizukuListeners()
        updatePermissionFlag()
        if (!uiState.value.permissionsGranted) {
            requestRuntimePermissions()
        } else {
            maybeStartService()
        }

        startTelemetryLoop()

        setContent {
            SignalGuardTheme {
                SignalGuardDashboard(
                    state = uiState.value,
                    onSelectTab = { tab ->
                        uiState.value = uiState.value.copy(selectedTab = tab)
                    },
                    onToggleMode = { toggleOperationMode() },
                    onToggleAutoOptimize = { enabled ->
                        val updated = uiState.value.settings.copy(autoOptimize = enabled)
                        logStore.saveSettings(updated)
                        uiState.value = uiState.value.copy(settings = updated)
                        showToast(if (enabled) "Auto-diagnóstico activado" else "Auto-diagnóstico pausado")
                    },
                    onRequestPermissions = { requestRuntimePermissions() },
                    onOptimizeMobile = { runMobileOptimization() },
                    onMobileStabilityTest = { runMobileStabilityBurst() },
                    onOpenMobileSettings = { optimizer.openMobileNetworkSettings() },
                    onOpenRadioMenu = {
                        if (!optimizer.openRadioTestMenu()) {
                            showToast("Tu fabricante bloquea el marcador *#*#4636#*#*")
                        }
                    },
                    onOptimizeWifi = { runWifiOptimization() },
                    onScanWifi = { triggerWifiScan() },
                    onTestDns = { runDnsBenchmark() },
                    onPingRouter = { runRouterPing() },
                    onOpenWifiPanel = { optimizer.openWifiPanel() },
                    onOpenInternetPanel = { optimizer.openInternetPanel() },
                    onOpenRouterWeb = {
                        if (!optimizer.openRouterWebPanel(uiState.value.wifi.gatewayIp)) {
                            showToast("No hay puerta de enlace IPv4 disponible")
                        }
                    },
                    onExportCsv = {
                        val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                        createCsvLauncher.launch("SenalGuard_$stamp.csv")
                    },
                    onShareCsv = { shareCsvFile() },
                    onCopyCsv = { copyCsvToClipboard() },
                    onClearLogs = {
                        logStore.clearLogs()
                        uiState.value = uiState.value.copy(logs = emptyList())
                        showToast("Bitácora limpiada")
                    }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        updatePermissionFlag()
        refreshShizukuStatus()
        refreshNow(isNewProbe = false)
    }

    override fun onDestroy() {
        super.onDestroy()
        wifiMonitor.stop()
        unregisterShizukuListeners()
    }

    private fun registerShizukuListeners() {
        try {
            Shizuku.addBinderReceivedListenerSticky(shizukuBinderReceived)
            Shizuku.addBinderDeadListener(shizukuBinderDead)
            Shizuku.addRequestPermissionResultListener(shizukuPermissionListener)
        } catch (_: Throwable) {
        }
    }

    private fun unregisterShizukuListeners() {
        try {
            Shizuku.removeBinderReceivedListener(shizukuBinderReceived)
            Shizuku.removeBinderDeadListener(shizukuBinderDead)
            Shizuku.removeRequestPermissionResultListener(shizukuPermissionListener)
        } catch (_: Throwable) {
        }
    }

    private fun refreshShizukuStatus() {
        uiState.value = uiState.value.copy(shizukuStatus = ShizukuBridge.statusLabel())
    }

    private fun toggleOperationMode() {
        val current = uiState.value.settings
        if (current.mode == OperationMode.SHIZUKU) {
            val updated = current.copy(mode = OperationMode.STANDARD)
            logStore.saveSettings(updated)
            uiState.value = uiState.value.copy(settings = updated)
            showToast("Cambiado a Modo Estándar")
        } else {
            if (!ShizukuBridge.isBinderAlive()) {
                showToast("Shizuku no está activo en el dispositivo; siguiendo en Estándar")
                return
            }
            if (ShizukuBridge.hasPermission()) {
                val updated = current.copy(mode = OperationMode.SHIZUKU)
                logStore.saveSettings(updated)
                uiState.value = uiState.value.copy(settings = updated)
                showToast("Modo Shizuku activado")
            } else {
                ShizukuBridge.requestPermissionIfNeeded()
                showToast("Solicitando permiso en Shizuku...")
            }
        }
    }

    private fun requestRuntimePermissions() {
        val perms = buildList {
            add(Manifest.permission.ACCESS_FINE_LOCATION)
            add(Manifest.permission.ACCESS_COARSE_LOCATION)
            add(Manifest.permission.READ_PHONE_STATE)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
                add(Manifest.permission.NEARBY_WIFI_DEVICES)
            }
        }
        permissionLauncher.launch(perms.toTypedArray())
    }

    private fun updatePermissionFlag() {
        val fine = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val phone = ContextCompat.checkSelfPermission(this, Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED
        uiState.value = uiState.value.copy(permissionsGranted = fine && phone)
    }

    private fun maybeStartService() {
        if (uiState.value.settings.keepServiceRunning) {
            SignalMonitorService.startOrUpdate(this, "SeñalGuard activo", "Monitoreando Red Móvil y Wi-Fi")
        }
    }

    private fun startTelemetryLoop() {
        lifecycleScope.launch {
            while (isActive) {
                val now = System.currentTimeMillis()
                val probeInterval = if (lastProbeOk) 15_000L else 6_000L
                val isNewProbe = (now - lastProbeTimeMs >= probeInterval)
                if (isNewProbe) {
                    val probe = diagnostics.runHttpProbe()
                    lastProbeOk = probe.ok
                    lastProbeLatencyMs = probe.latencyMs
                    lastProbeTimeMs = System.currentTimeMillis()
                }
                refreshNow(isNewProbe = isNewProbe)
                delay(2_500L)
            }
        }
    }

    private fun refreshNow(isNewProbe: Boolean) {
        val now = System.currentTimeMillis()
        val mobileSnap = mobileMonitor.readSnapshot(
            probeOk = lastProbeOk,
            latencyMs = lastProbeLatencyMs,
            jitterMs = null,
            lossPct = if (lastProbeOk) 0 else 100,
            countFailure = isNewProbe
        )
        val wifiSnap = wifiMonitor.readSnapshot(
            probeOk = lastProbeOk,
            internetLatencyMs = lastProbeLatencyMs,
            countFailure = isNewProbe
        )

        val newMobHistory = uiState.value.mobileHistory.toMutableList()
        mobileSnap.primaryMetricDbm?.let {
            newMobHistory.add(it)
            while (newMobHistory.size > 30) newMobHistory.removeAt(0)
        }
        val newWifiHistory = uiState.value.wifiHistory.toMutableList()
        wifiSnap.rssiDbm?.let {
            newWifiHistory.add(it)
            while (newWifiHistory.size > 30) newWifiHistory.removeAt(0)
        }

        val rec24 = evaluator.recommendWifiChannel(
            currentChannel = wifiSnap.channel.takeIf { it > 0 && wifiSnap.frequencyMhz < 4900 },
            aps = wifiSnap.nearbyAps,
            prefer5Ghz = false,
            sameSsid5Ghz = wifiSnap.sameSsidOn5Ghz
        )
        val rec5 = evaluator.recommendWifiChannel(
            currentChannel = wifiSnap.channel.takeIf { it > 0 && wifiSnap.frequencyMhz >= 4900 },
            aps = wifiSnap.nearbyAps,
            prefer5Ghz = true,
            sameSsid5Ghz = null
        )

        var reloadLogs = false
        if (lastLoggedMobileStatus != null && lastLoggedMobileStatus != mobileSnap.status && mobileSnap.isCellularActive) {
            logStore.insertLog(
                SignalLogEntry(
                    timestampMs = now,
                    origin = LogOrigin.MOVIL,
                    networkLabel = "${mobileSnap.networkType} ${mobileSnap.bandLabel}",
                    dbm = mobileSnap.primaryMetricDbm,
                    quality = mobileSnap.quality.label,
                    status = mobileSnap.status.label,
                    latencyMs = mobileSnap.latencyMs,
                    note = "Cambio de estado en Red Móvil"
                )
            )
            reloadLogs = true
        }
        if (lastLoggedWifiStatus != null && lastLoggedWifiStatus != wifiSnap.status && wifiSnap.isConnected) {
            logStore.insertLog(
                SignalLogEntry(
                    timestampMs = now,
                    origin = LogOrigin.WIFI,
                    networkLabel = "${wifiSnap.ssid} (${wifiSnap.bandLabel})",
                    dbm = wifiSnap.rssiDbm,
                    quality = wifiSnap.quality.label,
                    status = wifiSnap.status.label,
                    latencyMs = wifiSnap.internetLatencyMs,
                    note = "Cambio de estado en Wi-Fi"
                )
            )
            reloadLogs = true
        }
        lastLoggedMobileStatus = mobileSnap.status
        lastLoggedWifiStatus = wifiSnap.status

        uiState.value = uiState.value.copy(
            mobile = mobileSnap,
            wifi = wifiSnap,
            mobileHistory = newMobHistory,
            wifiHistory = newWifiHistory,
            channelRec24 = rec24,
            channelRec5 = rec5,
            mobileFailures = evaluator.consecutiveMobileFailures,
            mobileCooldownSec = evaluator.mobileCooldownRemainingSec(now),
            wifiFailures = evaluator.consecutiveWifiFailures,
            wifiCooldownSec = evaluator.wifiCooldownRemainingSec(now),
            logs = if (reloadLogs) logStore.getLogs() else uiState.value.logs,
            shizukuStatus = ShizukuBridge.statusLabel()
        )

        // Disparador real del interruptor "Auto-diagnostico con histeresis"
        if (isNewProbe && uiState.value.settings.autoOptimize && uiState.value.permissionsGranted) {
            if (mobileMonitor.lastAutoRecoverReady && mobileSnap.isCellularActive && !uiState.value.isOptimizingMobile) {
                runMobileOptimization()
            } else if (wifiMonitor.lastAutoRecoverReady && wifiSnap.isConnected && !uiState.value.isOptimizingWifi) {
                runWifiOptimization()
            }
        }

        if (uiState.value.settings.keepServiceRunning) {
            val title = if (wifiSnap.isConnected) {
                "Wi-Fi · ${wifiSnap.rssiDbm ?: "—"} dBm · ${wifiSnap.bandLabel}"
            } else {
                "${mobileSnap.networkType} · ${mobileSnap.primaryMetricDbm ?: "—"} dBm · ${mobileSnap.quality.label}"
            }
            val text = if (wifiSnap.isConnected) {
                "${wifiSnap.ssid} · ${wifiSnap.status.label}"
            } else {
                "${mobileSnap.operatorName} · ${mobileSnap.status.label}"
            }
            val key = "$title|$text"
            if (key != lastNotifKey) {
                lastNotifKey = key
                SignalMonitorService.startOrUpdate(this, title, text)
            }
        }
    }

    private fun runMobileOptimization() {
        if (uiState.value.isOptimizingMobile) return
        uiState.value = uiState.value.copy(isOptimizingMobile = true, mobileConsole = emptyList())
        lifecycleScope.launch {
            optimizer.optimizeMobile(uiState.value.mobile, uiState.value.settings.mode) { ln ->
                val list = uiState.value.mobileConsole + ln
                uiState.value = uiState.value.copy(mobileConsole = list)
            }
            uiState.value = uiState.value.copy(
                isOptimizingMobile = false,
                logs = logStore.getLogs(),
                mobileCooldownSec = evaluator.mobileCooldownRemainingSec(System.currentTimeMillis())
            )
            refreshNow(isNewProbe = false)
        }
    }

    private fun runWifiOptimization() {
        if (uiState.value.isOptimizingWifi) return
        uiState.value = uiState.value.copy(isOptimizingWifi = true, wifiConsole = emptyList())
        lifecycleScope.launch {
            val net = wifiMonitor.currentWifiNetwork
            optimizer.optimizeWifi(uiState.value.wifi, uiState.value.settings.mode, net) { ln ->
                val list = uiState.value.wifiConsole + ln
                uiState.value = uiState.value.copy(wifiConsole = list)
            }
            uiState.value = uiState.value.copy(
                isOptimizingWifi = false,
                logs = logStore.getLogs(),
                wifiCooldownSec = evaluator.wifiCooldownRemainingSec(System.currentTimeMillis())
            )
            refreshNow(isNewProbe = false)
        }
    }

    private fun runMobileStabilityBurst() {
        uiState.value = uiState.value.copy(mobileStabilityMsg = "Ejecutando 4 sondas...")
        lifecycleScope.launch {
            val (avg, jitter, loss) = diagnostics.runStabilityBurst(4)
            val msg = "RTT prom: ${avg ?: "—"} ms | Jitter: ${jitter ?: "—"} ms | Pérdida: $loss%"
            uiState.value = uiState.value.copy(mobileStabilityMsg = msg)
        }
    }

    private fun triggerWifiScan() {
        val ok = wifiMonitor.triggerScan()
        if (ok) {
            showToast("Escaneo Wi-Fi iniciado")
            lifecycleScope.launch {
                delay(1800)
                refreshNow(isNewProbe = false)
            }
        } else {
            showToast("Límite de escaneo alcanzado o permiso pendiente")
            refreshNow(isNewProbe = false)
        }
    }

    private fun runDnsBenchmark() {
        if (uiState.value.isTestingDns) return
        uiState.value = uiState.value.copy(isTestingDns = true)
        lifecycleScope.launch {
            val res = diagnostics.benchmarkDns(uiState.value.wifi.routerDnsIp, wifiMonitor.currentWifiNetwork)
            uiState.value = uiState.value.copy(dnsResult = res, isTestingDns = false)
        }
    }

    private fun runRouterPing() {
        if (uiState.value.isPingingRouter) return
        uiState.value = uiState.value.copy(isPingingRouter = true)
        lifecycleScope.launch {
            val res = diagnostics.pingRouterVsInternet(uiState.value.wifi.gatewayIp, wifiMonitor.currentWifiNetwork)
            uiState.value = uiState.value.copy(pingResult = res, isPingingRouter = false)
        }
    }

    private fun shareCsvFile() {
        try {
            val dir = File(cacheDir, "exports").apply { mkdirs() }
            val file = File(dir, "SenalGuard_bitacora.csv")
            file.writeText(logStore.exportCsv(uiState.value.logs), Charsets.UTF_8)
            val uri = FileProvider.getUriForFile(this, "${packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/csv"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(Intent.createChooser(intent, "Compartir bitácora CSV"))
        } catch (e: Throwable) {
            showToast("Error al compartir: ${e.message ?: "desconocido"}")
        }
    }

    private fun copyCsvToClipboard() {
        try {
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            val csv = logStore.exportCsv(uiState.value.logs)
            cm?.setPrimaryClip(ClipData.newPlainText("SeñalGuard CSV", csv))
            showToast("CSV copiado al portapapeles")
        } catch (_: Throwable) {
            showToast("No se pudo copiar el CSV")
        }
    }

    private fun showToast(msg: String) {
        uiState.value = uiState.value.copy(toastMsg = msg)
        lifecycleScope.launch {
            delay(2800)
            if (uiState.value.toastMsg == msg) {
                uiState.value = uiState.value.copy(toastMsg = null)
            }
        }
    }
}
