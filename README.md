# SeñalGuard v1.0.1 — Creador: Mike 🐻

App nativa Android en Kotlin + Jetpack Compose para monitoreo, diagnóstico y optimización realista en tiempo real de **Red Móvil (4G LTE / 3G)** y **Wi-Fi (2.4 / 5 GHz)**, en archivos planos listos para compilar en GitHub Actions.

## Cambios en v1.0.1

- **Detección Wi-Fi corregida (`WifiMonitor.kt` + `AndroidManifest.xml`):** ya no depende de `networkId != -1`, registra `NetworkRequest(TRANSPORT_WIFI)` y `cm.allNetworks` (detecta Wi-Fi incluso sin internet o bajo VPN), evita mostrar un gateway viejo `192.168.0.1` al estar desconectado y quita `neverForLocation` de `NEARBY_WIFI_DEVICES`.
- **Red Móvil y precisión de estado (`MobileMonitor.kt` + `SignalModels.kt`):** filtra lecturas sentinela `RSRP -44 dBm`, usa respaldo de `SignalStrength`, clasifica LTE aunque falte `RSRP` si hay `RSRQ`/`SINR`, y evita falsos `Sin tráfico real` cuando la sonda HTTP real sí responde (`probeOk == true`) aunque Android no marque `VALIDATED` (común en roaming `R` o DNS privado).
- **Conteo exacto de fallas y Auto-diagnóstico real (`MainActivity.kt`):** incrementa fallas únicamente al ejecutar una sonda HTTP real (no cada 2.5 s) y conecta el interruptor **Auto-diagnóstico con histéresis** + refresco inmediato en `onResume()`.
- **Diagnóstico real y espera tras Shizuku (`NetDiagnostics.kt` + `OptimizationEngine.kt`):** muestra el error exacto de OkHttp (DNS, Timeout, TLS, HTTP), permite enlazar sondas DNS/ping/HTTP al objeto `Network` de Wi-Fi y realiza reintentos progresivos (4 s + 3 s + 3 s) tras `svc data enable`.
- **Workflow con verificación (`build.yml`):** detecta archivos vacíos (0 bytes) o `.kt` faltantes antes de lanzar Gradle.

## Cómo subirlo a GitHub (repositorio plano)

1. Sube todos los archivos (excepto `build.yml`) directamente en la **raíz** de tu repositorio (sin carpetas ni subcarpetas).
2. En GitHub edita o crea `.github/workflows/build.yml` y pega el contenido de `build.yml`.
3. Al hacer *Commit*, GitHub Actions generará `SenalGuard-v1.0.1-debug.apk` en **Actions → Artifacts**.
