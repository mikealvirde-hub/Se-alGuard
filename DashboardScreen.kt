package com.mike.senalguard

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SignalCellularAlt
import androidx.compose.material.icons.rounded.SimCard
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class DashboardUiState(
    val selectedTab: AppTab = AppTab.RESUMEN,
    val settings: AppSettings = AppSettings(),
    val shizukuStatus: String = "Shizuku no iniciado",
    val permissionsGranted: Boolean = false,
    val mobile: MobileSnapshot = MobileSnapshot(),
    val wifi: WifiSnapshot = WifiSnapshot(),
    val mobileHistory: List<Int> = emptyList(),
    val wifiHistory: List<Int> = emptyList(),
    val mobileConsole: List<ConsoleLine> = emptyList(),
    val wifiConsole: List<ConsoleLine> = emptyList(),
    val isOptimizingMobile: Boolean = false,
    val isOptimizingWifi: Boolean = false,
    val dnsResult: DnsBenchmarkResult? = null,
    val isTestingDns: Boolean = false,
    val pingResult: RouterPingResult? = null,
    val isPingingRouter: Boolean = false,
    val mobileStabilityMsg: String? = null,
    val logs: List<SignalLogEntry> = emptyList(),
    val channelRec24: ChannelRecommendation? = null,
    val channelRec5: ChannelRecommendation? = null,
    val mobileFailures: Int = 0,
    val mobileCooldownSec: Int = 0,
    val wifiFailures: Int = 0,
    val wifiCooldownSec: Int = 0,
    val toastMsg: String? = null
)

@Composable
fun SignalGuardDashboard(
    state: DashboardUiState,
    onSelectTab: (AppTab) -> Unit,
    onToggleMode: () -> Unit,
    onToggleAutoOptimize: (Boolean) -> Unit,
    onRequestPermissions: () -> Unit,
    onOptimizeMobile: () -> Unit,
    onMobileStabilityTest: () -> Unit,
    onOpenMobileSettings: () -> Unit,
    onOpenRadioMenu: () -> Unit,
    onOptimizeWifi: () -> Unit,
    onScanWifi: () -> Unit,
    onTestDns: () -> Unit,
    onPingRouter: () -> Unit,
    onOpenWifiPanel: () -> Unit,
    onOpenInternetPanel: () -> Unit,
    onOpenRouterWeb: () -> Unit,
    onExportCsv: () -> Unit,
    onShareCsv: () -> Unit,
    onCopyCsv: () -> Unit,
    onClearLogs: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SgColors.Bg)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        TopBrandHeader(
            state = state,
            onToggleMode = onToggleMode
        )

        if (!state.permissionsGranted) {
            PermissionBanner(onRequestPermissions = onRequestPermissions)
        }

        Box(modifier = Modifier.weight(1f)) {
            when (state.selectedTab) {
                AppTab.RESUMEN -> ResumenTab(
                    state = state,
                    onSelectTab = onSelectTab,
                    onToggleAutoOptimize = onToggleAutoOptimize,
                    onOptimizeMobile = onOptimizeMobile,
                    onOptimizeWifi = onOptimizeWifi
                )
                AppTab.MOVIL -> MobileTab(
                    state = state,
                    onOptimizeMobile = onOptimizeMobile,
                    onStabilityTest = onMobileStabilityTest,
                    onOpenMobileSettings = onOpenMobileSettings,
                    onOpenRadioMenu = onOpenRadioMenu
                )
                AppTab.WIFI -> WifiTab(
                    state = state,
                    onOptimizeWifi = onOptimizeWifi,
                    onScanWifi = onScanWifi,
                    onTestDns = onTestDns,
                    onPingRouter = onPingRouter,
                    onOpenWifiPanel = onOpenWifiPanel,
                    onOpenInternetPanel = onOpenInternetPanel,
                    onOpenRouterWeb = onOpenRouterWeb
                )
                AppTab.BITACORA -> LogsTab(
                    logs = state.logs,
                    onExportCsv = onExportCsv,
                    onShareCsv = onShareCsv,
                    onCopyCsv = onCopyCsv,
                    onClearLogs = onClearLogs
                )
                AppTab.LIMITES -> LimitsTab()
            }
        }

        if (!state.toastMsg.isNullOrBlank()) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                shape = RoundedCornerShape(12.dp),
                color = SgColors.CardAlt,
                border = BorderStroke(1.dp, SgColors.Mint.copy(alpha = 0.4f))
            ) {
                Text(
                    text = state.toastMsg,
                    color = SgColors.TextPrimary,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
        }

        RoundedBottomNav(
            selected = state.selectedTab,
            onSelect = onSelectTab
        )
    }
}

@Composable
private fun TopBrandHeader(
    state: DashboardUiState,
    onToggleMode: () -> Unit
) {
    val activeStatus = if (state.wifi.isConnected) state.wifi.status else state.mobile.status
    val statusColor = statusTint(activeStatus)
    val isShizuku = state.settings.mode == OperationMode.SHIZUKU

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        shape = RoundedCornerShape(20.dp),
        color = SgColors.Surface,
        border = BorderStroke(1.dp, SgColors.Border)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(Color(0xFF151E2E), Color(0xFF161326))
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_launcher_foreground),
                    contentDescription = "Icono SeñalGuard",
                    modifier = Modifier.size(48.dp)
                )
            }

            Spacer(modifier = Modifier.width(10.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "SeñalGuard",
                        color = SgColors.TextPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp
                    )
                    Spacer(modifier = Modifier.width(7.dp))
                    StatusPill(text = activeStatus.label, color = statusColor)
                }
                Text(
                    text = "Creador: Mike 🐻 · ${state.shizukuStatus}",
                    color = SgColors.TextSecondary,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Surface(
                shape = RoundedCornerShape(50),
                color = if (isShizuku) SgColors.PurpleSoft else SgColors.MintSoft,
                border = BorderStroke(1.dp, if (isShizuku) SgColors.Purple else SgColors.Mint),
                modifier = Modifier.clickable { onToggleMode() }
            ) {
                Text(
                    text = if (isShizuku) "Shizuku" else "Estándar",
                    color = if (isShizuku) SgColors.Purple else SgColors.Mint,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }
    }
}

@Composable
private fun PermissionBanner(onRequestPermissions: () -> Unit) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 4.dp)
            .clickable { onRequestPermissions() },
        shape = RoundedCornerShape(14.dp),
        color = SgColors.AmberSoft,
        border = BorderStroke(1.dp, SgColors.Amber.copy(alpha = 0.5f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Rounded.Warning, contentDescription = null, tint = SgColors.Amber, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "Toca aquí para otorgar permisos de ubicación/teléfono y leer celdas 4G/3G y canales Wi-Fi.",
                color = SgColors.TextPrimary,
                fontSize = 11.5.sp,
                lineHeight = 15.sp,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun ResumenTab(
    state: DashboardUiState,
    onSelectTab: (AppTab) -> Unit,
    onToggleAutoOptimize: (Boolean) -> Unit,
    onOptimizeMobile: () -> Unit,
    onOptimizeWifi: () -> Unit
) {
    val activeIsWifi = state.wifi.isConnected
    val heroTitle = if (activeIsWifi) "Wi-Fi Activo · ${state.wifi.ssid}" else "Red Móvil · ${state.mobile.networkType}"
    val heroDbm = if (activeIsWifi) state.wifi.rssiDbm else state.mobile.primaryMetricDbm
    val heroQuality = if (activeIsWifi) state.wifi.quality else state.mobile.quality
    val heroStatus = if (activeIsWifi) state.wifi.status else state.mobile.status
    val heroLatency = if (activeIsWifi) state.wifi.internetLatencyMs else state.mobile.latencyMs

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SgCard(accentBorder = statusTint(heroStatus).copy(alpha = 0.45f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = if (activeIsWifi) Icons.Rounded.Wifi else Icons.Rounded.SignalCellularAlt,
                        contentDescription = null,
                        tint = if (activeIsWifi) SgColors.Purple else SgColors.Mint,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = heroTitle,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = SgColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    StatusPill(heroStatus.label, statusTint(heroStatus))
                }
                Spacer(modifier = Modifier.height(12.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MiniMetricTile("Potencia", "${heroDbm ?: "—"} dBm", qualityTint(heroQuality), Modifier.weight(1f))
                    MiniMetricTile("Calidad", heroQuality.label, qualityTint(heroQuality), Modifier.weight(1f))
                    MiniMetricTile("Latencia", if (heroLatency != null) "${heroLatency} ms" else "—", SgColors.TextPrimary, Modifier.weight(1f))
                }
            }
        }

        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SgCard(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onSelectTab(AppTab.MOVIL) },
                    accentBorder = SgColors.Mint.copy(alpha = 0.35f)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.SignalCellularAlt, null, tint = SgColors.Mint, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Red Móvil", fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = SgColors.TextPrimary)
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "${state.mobile.primaryMetricDbm ?: "—"} dBm",
                        fontWeight = FontWeight.Bold,
                        fontSize = 20.sp,
                        color = SgColors.Mint,
                        fontFamily = FontFamily.Monospace
                    )
                    Text(
                        text = "${state.mobile.networkType} · ${state.mobile.bandLabel}",
                        fontSize = 11.sp,
                        color = SgColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Fallas: ${state.mobileFailures}/${state.settings.failuresThreshold}",
                        fontSize = 10.5.sp,
                        color = SgColors.TextMuted
                    )
                }

                SgCard(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onSelectTab(AppTab.WIFI) },
                    accentBorder = SgColors.Purple.copy(alpha = 0.35f)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Wifi, null, tint = SgColors.Purple, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Wi-Fi", fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = SgColors.TextPrimary)
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "${state.wifi.rssiDbm ?: "—"} dBm",
                        fontWeight = FontWeight.Bold,
                        fontSize = 20.sp,
                        color = SgColors.Purple,
                        fontFamily = FontFamily.Monospace
                    )
                    Text(
                        text = if (state.wifi.isConnected) "${state.wifi.bandLabel} · Canal ${state.wifi.channel}" else "Sin conexión",
                        fontSize = 11.sp,
                        color = SgColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "TX/RX: ${state.wifi.txLinkMbps}/${state.wifi.rxLinkMbps} Mbps",
                        fontSize = 10.5.sp,
                        color = SgColors.TextMuted
                    )
                }
            }
        }

        item {
            SgCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Tendencia en vivo (dBm)", fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = SgColors.TextPrimary)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        LegendDot("Móvil", SgColors.Mint)
                        LegendDot("Wi-Fi", SgColors.Purple)
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                DualMiniTrendChart(
                    mobileDbmHistory = state.mobileHistory,
                    wifiDbmHistory = state.wifiHistory
                )
            }
        }

        item {
            SgCard {
                Text("Acciones rápidas", fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = SgColors.TextPrimary)
                Spacer(modifier = Modifier.height(10.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = onOptimizeMobile,
                        enabled = !state.isOptimizingMobile,
                        colors = ButtonDefaults.buttonColors(containerColor = SgColors.Mint, contentColor = Color(0xFF052E16)),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.Bolt, null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Optimizar Móvil", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    Button(
                        onClick = onOptimizeWifi,
                        enabled = !state.isOptimizingWifi,
                        colors = ButtonDefaults.buttonColors(containerColor = SgColors.Purple, contentColor = Color(0xFF1E1B4B)),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.Bolt, null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Optimizar Wi-Fi", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                HorizontalDivider(color = SgColors.Border)
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Auto-diagnóstico con histéresis", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = SgColors.TextPrimary)
                        Text(
                            "Actúa solo tras ${state.settings.failuresThreshold} fallas seguidas (cooldown ${state.settings.cooldownSeconds}s).",
                            fontSize = 11.sp,
                            color = SgColors.TextSecondary
                        )
                    }
                    Switch(
                        checked = state.settings.autoOptimize,
                        onCheckedChange = onToggleAutoOptimize,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = SgColors.Bg,
                            checkedTrackColor = SgColors.Mint
                        )
                    )
                }
            }
        }
    }
}

@Composable
private fun MobileTab(
    state: DashboardUiState,
    onOptimizeMobile: () -> Unit,
    onStabilityTest: () -> Unit,
    onOpenMobileSettings: () -> Unit,
    onOpenRadioMenu: () -> Unit
) {
    val m = state.mobile
    val is3G = m.networkType == "3G"

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SgCard(accentBorder = SgColors.Mint.copy(alpha = 0.4f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.SignalCellularAlt, null, tint = SgColors.Mint, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("${m.operatorName} · ${m.networkType}", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = SgColors.TextPrimary)
                        Text("Banda: ${m.bandLabel} · PCI ${m.pci ?: "—"} · TAC ${m.tac ?: "—"}", fontSize = 11.sp, color = SgColors.TextSecondary)
                    }
                    StatusPill(m.quality.label, qualityTint(m.quality))
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (is3G) {
                        MiniMetricTile("RSCP (3G)", "${m.rscpDbm ?: "—"} dBm", qualityTint(m.quality), Modifier.weight(1f))
                        MiniMetricTile("Ec/No", "${m.ecNoDb ?: "—"} dB", SgColors.TextPrimary, Modifier.weight(1f))
                        MiniMetricTile("Sonda HTTP", if (m.probeOk) "OK" else "Sin datos", if (m.probeOk) SgColors.Mint else SgColors.Red, Modifier.weight(1f))
                    } else {
                        MiniMetricTile("RSRP", "${m.rsrpDbm ?: "—"} dBm", qualityTint(m.quality), Modifier.weight(1f))
                        MiniMetricTile("RSRQ", "${m.rsrqDb ?: "—"} dB", SgColors.TextPrimary, Modifier.weight(1f))
                        MiniMetricTile("SINR", "${m.sinrDb ?: "—"} dB", SgColors.TextPrimary, Modifier.weight(1f))
                    }
                }
                if (m.pingPongCount >= 3 || m.fellBackTo3G) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = SgColors.AmberSoft,
                        border = BorderStroke(1.dp, SgColors.Amber.copy(alpha = 0.45f))
                    ) {
                        Text(
                            text = buildString {
                                if (m.pingPongCount >= 3) append("Alerta ping-pong: ${m.pingPongCount} cambios entre torres. ")
                                if (m.fellBackTo3G) append("Se degradó de 4G LTE a 3G.")
                            },
                            color = SgColors.Amber,
                            fontSize = 11.5.sp,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }

        item {
            SgCard {
                Text(
                    if (is3G) "Historial RSCP (3G) en tiempo real" else "Historial RSRP (4G LTE) con umbrales",
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.5.sp,
                    color = SgColors.TextPrimary
                )
                Spacer(modifier = Modifier.height(8.dp))
                MobileSignalTimelineChart(dbmHistory = state.mobileHistory)
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    "Excelente ≥ -80 · Buena -80 a -90 · Media -90 a -100 · Borde < -100 dBm",
                    fontSize = 10.5.sp,
                    color = SgColors.TextMuted
                )
            }
        }

        item {
            SgCard {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Optimizador Red Móvil", fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = SgColors.TextPrimary)
                    Text(
                        "Cooldown: ${state.mobileCooldownSec}s",
                        fontSize = 11.sp,
                        color = if (state.mobileCooldownSec > 0) SgColors.Amber else SgColors.Mint
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Button(
                    onClick = onOptimizeMobile,
                    enabled = !state.isOptimizingMobile,
                    colors = ButtonDefaults.buttonColors(containerColor = SgColors.Mint, contentColor = Color(0xFF052E16)),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.Bolt, null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        if (state.isOptimizingMobile) "Diagnosticando..." else "Optimizar Red Móvil ahora",
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                ConsoleBox(lines = state.mobileConsole, emptyMsg = "Pulsa 'Optimizar Red Móvil ahora' para ejecutar sonda HTTP, verificar ping-pong y aplicar recuperación segura.")
            }
        }

        item {
            SgCard {
                Text("Herramientas celulares", fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = SgColors.TextPrimary)
                Spacer(modifier = Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = onStabilityTest,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, SgColors.Border),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.Speed, null, tint = SgColors.Mint, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Jitter / Pérdida", color = SgColors.TextPrimary, fontSize = 11.5.sp)
                    }
                    OutlinedButton(
                        onClick = onOpenMobileSettings,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, SgColors.Border),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.Settings, null, tint = SgColors.TextSecondary, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Ajustes red", color = SgColors.TextPrimary, fontSize = 11.5.sp)
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onOpenRadioMenu,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, SgColors.Border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.NetworkCheck, null, tint = SgColors.Purple, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Abrir menú de radio (*#*#4636#*#*)", color = SgColors.TextPrimary, fontSize = 12.sp)
                }
                if (!state.mobileStabilityMsg.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(state.mobileStabilityMsg, fontSize = 12.sp, color = SgColors.Mint, fontFamily = FontFamily.Monospace)
                }
            }
        }
    }
}

@Composable
private fun WifiTab(
    state: DashboardUiState,
    onOptimizeWifi: () -> Unit,
    onScanWifi: () -> Unit,
    onTestDns: () -> Unit,
    onPingRouter: () -> Unit,
    onOpenWifiPanel: () -> Unit,
    onOpenInternetPanel: () -> Unit,
    onOpenRouterWeb: () -> Unit
) {
    val w = state.wifi
    var viewBand5G by remember { mutableStateOf(w.frequencyMhz >= 4900) }
    val rec = if (viewBand5G) state.channelRec5 else state.channelRec24

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SgCard(accentBorder = SgColors.Purple.copy(alpha = 0.45f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Wifi, null, tint = SgColors.Purple, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(w.ssid, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = SgColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${w.standardLabel} · ${w.bandLabel} · Canal ${if (w.channel > 0) w.channel else "—"} (${w.frequencyMhz} MHz)", fontSize = 11.sp, color = SgColors.TextSecondary)
                    }
                    StatusPill(w.status.label, statusTint(w.status))
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MiniMetricTile("RSSI", "${w.rssiDbm ?: "—"} dBm", qualityTint(w.quality), Modifier.weight(1f))
                    MiniMetricTile("TX / RX", "${w.txLinkMbps}/${w.rxLinkMbps}", SgColors.TextPrimary, Modifier.weight(1f))
                    MiniMetricTile("Gateway", w.gatewayIp, SgColors.Purple, Modifier.weight(1f))
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    "IP local: ${w.localIp} · DNS router: ${w.routerDnsIp} · BSSID: ${w.bssid}",
                    fontSize = 10.5.sp,
                    color = SgColors.TextMuted,
                    fontFamily = FontFamily.Monospace
                )
            }
        }

        if (w.sameSsidOn5Ghz != null && w.frequencyMhz < 4900) {
            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = SgColors.PurpleSoft,
                    border = BorderStroke(1.dp, SgColors.Purple.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Comparador 2.4 vs 5 GHz: se detectó la misma red '${w.ssid}' en 5 GHz (canal ${w.sameSsidOn5Ghz.channel}, ${w.sameSsidOn5Ghz.rssiDbm} dBm). Suele ofrecer menos interferencia.",
                        color = SgColors.TextPrimary,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        }

        item {
            SgCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Canales Wi-Fi cercanos", fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = SgColors.TextPrimary)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = !viewBand5G,
                            onClick = { viewBand5G = false },
                            label = { Text("2.4 GHz", fontSize = 11.sp) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = SgColors.PurpleSoft, selectedLabelColor = SgColors.Purple)
                        )
                        FilterChip(
                            selected = viewBand5G,
                            onClick = { viewBand5G = true },
                            label = { Text("5 GHz", fontSize = 11.sp) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = SgColors.PurpleSoft, selectedLabelColor = SgColors.Purple)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                WifiChannelOverlapChart(
                    aps = w.nearbyAps,
                    is5Ghz = viewBand5G,
                    connectedChannel = w.channel.takeIf { it > 0 },
                    recommendedChannel = rec?.recommendedChannel
                )
                Spacer(modifier = Modifier.height(8.dp))
                if (rec != null) {
                    Text(rec.reason, fontSize = 11.5.sp, color = SgColors.Mint)
                }
                Spacer(modifier = Modifier.height(6.dp))
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        "Límite Android 9+: ${w.scansRemainingInWindow}/4 escaneos disp.${if (w.nextScanResetSec > 0) " (reset ${w.nextScanResetSec}s)" else ""}",
                        fontSize = 10.5.sp,
                        color = SgColors.TextMuted
                    )
                    OutlinedButton(
                        onClick = onScanWifi,
                        enabled = w.scansRemainingInWindow > 0,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, SgColors.Border),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(14.dp), tint = SgColors.Purple)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Escanear", fontSize = 11.sp, color = SgColors.TextPrimary)
                    }
                }
            }
        }

        item {
            SgCard {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Optimizador Wi-Fi", fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = SgColors.TextPrimary)
                    Text(
                        "Cooldown: ${state.wifiCooldownSec}s",
                        fontSize = 11.sp,
                        color = if (state.wifiCooldownSec > 0) SgColors.Amber else SgColors.Mint
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Button(
                    onClick = onOptimizeWifi,
                    enabled = !state.isOptimizingWifi,
                    colors = ButtonDefaults.buttonColors(containerColor = SgColors.Purple, contentColor = Color(0xFF1E1B4B)),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.Bolt, null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        if (state.isOptimizingWifi) "Optimizando Wi-Fi..." else "Optimizar Wi-Fi ahora",
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                ConsoleBox(lines = state.wifiConsole, emptyMsg = "Pulsa 'Optimizar Wi-Fi ahora' para evaluar canales, detectar portales cautivos, probar DNS y refrescar radio.")
            }
        }

        item {
            SgCard {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Dns, null, tint = SgColors.Mint, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Test DNS en tiempo real", fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = SgColors.TextPrimary)
                    }
                    OutlinedButton(
                        onClick = onTestDns,
                        enabled = !state.isTestingDns,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, SgColors.Border),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(if (state.isTestingDns) "Probando..." else "Ejecutar", fontSize = 11.5.sp, color = SgColors.Mint)
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                if (state.dnsResult == null) {
                    Text("Compara la velocidad real de resolución UDP del DNS de tu router contra 1.1.1.1 y 8.8.8.8.", fontSize = 11.5.sp, color = SgColors.TextSecondary)
                } else {
                    state.dnsResult.results.forEach { res ->
                        val frac = ((res.latencyMs ?: 200).coerceIn(1, 220) / 220f)
                        val isBest = res.label == state.dnsResult.fastestLabel && res.ok
                        Column(modifier = Modifier.padding(vertical = 4.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("${res.label} (${res.serverIp})", fontSize = 12.sp, color = if (isBest) SgColors.Mint else SgColors.TextPrimary, fontWeight = if (isBest) FontWeight.Bold else FontWeight.Normal)
                                Text(if (res.ok && res.latencyMs != null) "${res.latencyMs} ms" else res.detail, fontSize = 12.sp, color = if (res.ok) SgColors.TextPrimary else SgColors.Red, fontFamily = FontFamily.Monospace)
                            }
                            Spacer(modifier = Modifier.height(3.dp))
                            LinearProgressIndicator(
                                progress = { if (res.ok) frac else 1f },
                                color = if (isBest) SgColors.Mint else if (res.ok) SgColors.Purple else SgColors.Red,
                                trackColor = SgColors.ConsoleBg,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(4.dp))
                            )
                        }
                    }
                    if (state.dnsResult.fastestLabel != null) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text("Más rápido: ${state.dnsResult.fastestLabel}", fontSize = 11.5.sp, color = SgColors.Mint)
                    }
                }
            }
        }

        item {
            SgCard {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Router, null, tint = SgColors.Purple, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Ping al Router vs Internet", fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = SgColors.TextPrimary)
                    }
                    OutlinedButton(
                        onClick = onPingRouter,
                        enabled = !state.isPingingRouter,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, SgColors.Border),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(if (state.isPingingRouter) "Midiendo..." else "Probar", fontSize = 11.5.sp, color = SgColors.Purple)
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                val pr = state.pingResult
                if (pr == null) {
                    Text("Separa fallas locales dentro de tu casa (router/interferencia) de fallas externas del proveedor (ISP).", fontSize = 11.5.sp, color = SgColors.TextSecondary)
                } else {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MiniMetricTile("Router (${pr.routerIp})", "${pr.routerAvgMs ?: "—"} ms · ${pr.routerLossPct}%", SgColors.Purple, Modifier.weight(1f))
                        MiniMetricTile("Internet", "${pr.internetAvgMs ?: "—"} ms · ${pr.internetLossPct}%", SgColors.Mint, Modifier.weight(1f))
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(pr.diagnosis, fontSize = 12.sp, color = SgColors.TextPrimary)
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = onOpenWifiPanel,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, SgColors.Border),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.Tune, null, tint = SgColors.Purple, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Panel Wi-Fi", color = SgColors.TextPrimary, fontSize = 11.5.sp)
                    }
                    OutlinedButton(
                        onClick = onOpenInternetPanel,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, SgColors.Border),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.Settings, null, tint = SgColors.TextSecondary, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Conectividad", color = SgColors.TextPrimary, fontSize = 11.5.sp)
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onOpenRouterWeb,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, SgColors.Border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.OpenInBrowser, null, tint = SgColors.Mint, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Abrir panel web del router (${w.gatewayIp})", color = SgColors.TextPrimary, fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
private fun LogsTab(
    logs: List<SignalLogEntry>,
    onExportCsv: () -> Unit,
    onShareCsv: () -> Unit,
    onCopyCsv: () -> Unit,
    onClearLogs: () -> Unit
) {
    var filter by remember { mutableStateOf("TODAS") }
    val filtered = remember(logs, filter) {
        when (filter) {
            "MOVIL" -> logs.filter { it.origin == LogOrigin.MOVIL }
            "WIFI" -> logs.filter { it.origin == LogOrigin.WIFI }
            "ALERTAS" -> logs.filter {
                it.status.contains("Sin", true) || it.status.contains("Inestable", true) ||
                    it.status.contains("Optimiz", true) || it.status.contains("Shizuku", true)
            }
            else -> logs
        }
    }
    val fmt = remember { SimpleDateFormat("dd/MM HH:mm:ss", Locale.getDefault()) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            SgCard {
                Text("Bitácora unificada (Offline SQLite → CSV)", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = SgColors.TextPrimary)
                Spacer(modifier = Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MiniMetricTile("Total", "${logs.size}", SgColors.TextPrimary, Modifier.weight(1f))
                    MiniMetricTile("Móvil", "${logs.count { it.origin == LogOrigin.MOVIL }}", SgColors.Mint, Modifier.weight(1f))
                    MiniMetricTile("Wi-Fi", "${logs.count { it.origin == LogOrigin.WIFI }}", SgColors.Purple, Modifier.weight(1f))
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("TODAS", "MOVIL", "WIFI", "ALERTAS").forEach { tag ->
                        FilterChip(
                            selected = filter == tag,
                            onClick = { filter = tag },
                            label = { Text(tag, fontSize = 10.5.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = SgColors.MintSoft,
                                selectedLabelColor = SgColors.Mint
                            )
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button(
                        onClick = onExportCsv,
                        colors = ButtonDefaults.buttonColors(containerColor = SgColors.Mint, contentColor = Color(0xFF052E16)),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.Download, null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("CSV", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = onShareCsv,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, SgColors.Border),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.Share, null, tint = SgColors.Purple, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Enviar", color = SgColors.TextPrimary, fontSize = 11.5.sp)
                    }
                    OutlinedButton(
                        onClick = onCopyCsv,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, SgColors.Border),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.ContentCopy, null, tint = SgColors.TextPrimary, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Copiar", color = SgColors.TextPrimary, fontSize = 11.5.sp)
                    }
                    OutlinedButton(
                        onClick = onClearLogs,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, SgColors.Red.copy(alpha = 0.5f)),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        Icon(Icons.Rounded.DeleteOutline, null, tint = SgColors.Red, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                SgCard {
                    Text(
                        "Sin eventos todavía para este filtro. SeñalGuard registra automáticamente cambios de calidad, caídas y optimizaciones.",
                        color = SgColors.TextSecondary,
                        fontSize = 12.sp
                    )
                }
            }
        } else {
            items(filtered, key = { it.id }) { entry ->
                val badgeColor = if (entry.origin == LogOrigin.WIFI) SgColors.Purple else SgColors.Mint
                SgCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        StatusPill(entry.origin.tag, badgeColor)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(entry.networkLabel, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = SgColors.TextPrimary, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(fmt.format(Date(entry.timestampMs)), fontSize = 10.5.sp, color = SgColors.TextMuted, fontFamily = FontFamily.Monospace)
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        "${entry.dbm ?: "—"} dBm · ${entry.quality} · ${entry.status}${if (entry.latencyMs != null) " · ${entry.latencyMs} ms" else ""}",
                        fontSize = 12.sp,
                        color = SgColors.TextPrimary
                    )
                    if (entry.note.isNotBlank()) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(entry.note, fontSize = 11.sp, color = SgColors.TextSecondary)
                    }
                }
            }
        }
    }
}

@Composable
private fun LimitsTab() {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SgCard(accentBorder = SgColors.Amber.copy(alpha = 0.45f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Warning, null, tint = SgColors.Amber, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Límites técnicos reales", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = SgColors.TextPrimary)
                }
                Spacer(modifier = Modifier.height(8.dp))
                LimitItem("Zonas muertas físicas", "Ninguna app crea cobertura donde no existen antenas celulares cercanas ni supera obstáculos sólidos.")
                LimitItem("Módem (baseband) cerrado", "El traspaso entre torres (handover 4G/3G) lo deciden el firmware del módem y la red del operador.")
                LimitItem("Restricciones de Android", "Desde Android 10 las apps no pueden encender/apagar Wi-Fi directamente ni cambiar modo celular sin Shizuku/root.")
                LimitItem("Limitación de escaneo Wi-Fi", "Android 9+ limita WifiManager.startScan() a 4 escaneos cada 2 min en primer plano.")
            }
        }

        item {
            SgCard(accentBorder = SgColors.Mint.copy(alpha = 0.4f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Shield, null, tint = SgColors.Mint, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Privacidad y seguridad", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = SgColors.TextPrimary)
                }
                Spacer(modifier = Modifier.height(6.dp))
                LimitItem("Cero intrusión bancaria", "No usa servicios de accesibilidad, no intercepta notificaciones y no hiberna apps bancarias ni mensajería.")
                LimitItem("100% local", "La bitácora SQLite vive solo en tu dispositivo; las sondas HTTP únicamente verifican conectividad básica.")
            }
        }

        item {
            SgCard(accentBorder = SgColors.Purple.copy(alpha = 0.4f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Security, null, tint = SgColors.Purple, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Alternativas reales de hardware y red", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = SgColors.TextPrimary)
                }
                Spacer(modifier = Modifier.height(8.dp))
                AlternativeRow(Icons.Rounded.SimCard, "Dual SIM / eSIM multi-operador", "Permite alternar entre dos compañías con cobertura distinta en tu ruta.")
                AlternativeRow(Icons.Rounded.DirectionsCar, "Amplificador vehicular o antena externa", "Captura señal débil del exterior en tramos carreteros con cobertura marginal.")
                AlternativeRow(Icons.Rounded.Public, "Channel Bonding (ej. Speedify)", "Combina dos enlaces distintos en paralelo (Wi-Fi + datos o dos teléfonos).")
                AlternativeRow(Icons.Rounded.CheckCircle, "Satélite Direct to Cell", "En México se encuentra en fase experimental (permiso de pruebas vigente hasta noviembre de 2028).")
            }
        }

        item {
            Text(
                text = "SeñalGuard v1.0.1 · Creador: Mike 🐻",
                color = SgColors.TextMuted,
                fontSize = 12.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
        }
    }
}

@Composable
private fun ConsoleBox(lines: List<ConsoleLine>, emptyMsg: String) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = SgColors.ConsoleBg,
        border = BorderStroke(1.dp, SgColors.Border)
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Terminal, null, tint = SgColors.TextMuted, modifier = Modifier.size(14.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Consola de diagnóstico", fontSize = 10.5.sp, color = SgColors.TextMuted, fontFamily = FontFamily.Monospace)
            }
            if (lines.isEmpty()) {
                Text(emptyMsg, fontSize = 11.5.sp, color = SgColors.TextSecondary, fontFamily = FontFamily.Monospace)
            } else {
                lines.takeLast(12).forEach { ln ->
                    val col = when (ln.level) {
                        "OK" -> SgColors.Mint
                        "WARN" -> SgColors.Amber
                        "ERR" -> SgColors.Red
                        else -> SgColors.TextSecondary
                    }
                    Text(
                        text = "[${ln.timeLabel}] ${ln.message}",
                        color = col,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        lineHeight = 15.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun RoundedBottomNav(selected: AppTab, onSelect: (AppTab) -> Unit) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 10.dp),
        shape = RoundedCornerShape(22.dp),
        color = SgColors.Surface,
        border = BorderStroke(1.dp, SgColors.Border)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            AppTab.entries.forEach { tab ->
                val isSelected = tab == selected
                val icon = when (tab) {
                    AppTab.RESUMEN -> Icons.Rounded.Dashboard
                    AppTab.MOVIL -> Icons.Rounded.SignalCellularAlt
                    AppTab.WIFI -> Icons.Rounded.Wifi
                    AppTab.BITACORA -> Icons.Rounded.ReceiptLong
                    AppTab.LIMITES -> Icons.Rounded.Info
                }
                val accent = if (tab == AppTab.WIFI) SgColors.Purple else SgColors.Mint
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (isSelected) accent.copy(alpha = 0.16f) else Color.Transparent)
                        .clickable { onSelect(tab) }
                        .padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = tab.label,
                        tint = if (isSelected) accent else SgColors.TextMuted,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = tab.label,
                        fontSize = 10.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = if (isSelected) accent else SgColors.TextMuted,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun SgCard(
    modifier: Modifier = Modifier,
    accentBorder: Color = SgColors.Border,
    content: @Composable () -> Unit
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = SgColors.Card,
        border = BorderStroke(1.dp, accentBorder)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            content()
        }
    }
}

@Composable
private fun MiniMetricTile(label: String, value: String, valueColor: Color, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = SgColors.ConsoleBg,
        border = BorderStroke(1.dp, SgColors.Border.copy(alpha = 0.7f))
    ) {
        Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp)) {
            Text(label, fontSize = 10.sp, color = SgColors.TextMuted, maxLines = 1)
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                value,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Bold,
                color = valueColor,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun StatusPill(text: String, color: Color) {
    Surface(
        shape = RoundedCornerShape(50),
        color = color.copy(alpha = 0.16f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.55f))
    ) {
        Text(
            text = text,
            color = color,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

@Composable
private fun LegendDot(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(color))
        Spacer(modifier = Modifier.width(4.dp))
        Text(label, fontSize = 10.5.sp, color = SgColors.TextSecondary)
    }
}

@Composable
private fun LimitItem(title: String, detail: String) {
    Column(modifier = Modifier.padding(vertical = 5.dp)) {
        Text("• $title", fontWeight = FontWeight.SemiBold, fontSize = 12.5.sp, color = SgColors.TextPrimary)
        Text(detail, fontSize = 11.5.sp, color = SgColors.TextSecondary, lineHeight = 16.sp)
    }
}

@Composable
private fun AlternativeRow(icon: ImageVector, title: String, detail: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.Top
    ) {
        Icon(icon, null, tint = SgColors.Purple, modifier = Modifier.size(18.dp).padding(top = 2.dp))
        Spacer(modifier = Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.SemiBold, fontSize = 12.5.sp, color = SgColors.TextPrimary)
            Text(detail, fontSize = 11.5.sp, color = SgColors.TextSecondary, lineHeight = 16.sp)
        }
    }
}

private fun statusTint(status: LinkStatus): Color {
    return when (status) {
        LinkStatus.HEALTHY -> SgColors.Mint
        LinkStatus.UNSTABLE -> SgColors.Amber
        LinkStatus.CAPTIVE_PORTAL -> SgColors.Amber
        LinkStatus.STALLED_DATA -> SgColors.Red
        LinkStatus.OFFLINE -> SgColors.Red
    }
}

private fun qualityTint(quality: SignalQuality): Color {
    return when (quality) {
        SignalQuality.EXCELLENT, SignalQuality.GOOD -> SgColors.Mint
        SignalQuality.MID_CELL -> SgColors.Amber
        SignalQuality.CELL_EDGE, SignalQuality.NO_SERVICE -> SgColors.Red
    }
}
