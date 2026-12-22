package com.mike.senalguard

import android.content.pm.PackageManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku
import java.io.BufferedReader
import java.io.InputStreamReader

data class ShellExecResult(
    val ok: Boolean,
    val output: String,
    val exitCode: Int
)

object ShizukuBridge {
    private const val REQUEST_CODE_SHIZUKU = 4102

    fun isBinderAlive(): Boolean {
        return try {
            Shizuku.pingBinder()
        } catch (_: Throwable) {
            false
        }
    }

    fun hasPermission(): Boolean {
        return try {
            if (!isBinderAlive() || Shizuku.isPreV11()) return false
            Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        } catch (_: Throwable) {
            false
        }
    }

    fun requestPermissionIfNeeded(): Boolean {
        return try {
            if (!isBinderAlive() || Shizuku.isPreV11()) return false
            if (hasPermission()) return true
            if (Shizuku.shouldShowRequestPermissionRationale()) {
                false
            } else {
                Shizuku.requestPermission(REQUEST_CODE_SHIZUKU)
                false
            }
        } catch (_: Throwable) {
            false
        }
    }

    fun statusLabel(): String {
        return when {
            !isBinderAlive() -> "Shizuku no iniciado"
            !hasPermission() -> "Shizuku sin permiso"
            else -> "Shizuku activo"
        }
    }

    private fun execShell(command: String): ShellExecResult {
        return try {
            val method = Shizuku::class.java.getDeclaredMethod(
                "newProcess",
                Array<String>::class.java,
                Array<String>::class.java,
                String::class.java
            )
            method.isAccessible = true
            val process = method.invoke(
                null,
                arrayOf("sh", "-c", command),
                null,
                null
            ) as Process

            val outBuilder = StringBuilder()
            BufferedReader(InputStreamReader(process.inputStream)).use { reader ->
                var line = reader.readLine()
                while (line != null) {
                    if (outBuilder.length < 400) outBuilder.append(line).append('\n')
                    line = reader.readLine()
                }
            }
            val code = process.waitFor()
            ShellExecResult(ok = code == 0, output = outBuilder.toString().trim(), exitCode = code)
        } catch (e: Throwable) {
            ShellExecResult(ok = false, output = e.message ?: "Error Shizuku", exitCode = -1)
        }
    }

    suspend fun refreshMobileData(): ShellExecResult = withContext(Dispatchers.IO) {
        if (!hasPermission()) {
            return@withContext ShellExecResult(false, "Shizuku sin permiso activo", -1)
        }
        val off = execShell("svc data disable")
        if (!off.ok) {
            return@withContext ShellExecResult(false, "ROM bloqueó 'svc data disable' (${off.exitCode})", off.exitCode)
        }
        delay(1800)
        val on = execShell("svc data enable")
        if (!on.ok) {
            ShellExecResult(false, "Falló reactivación: verifica datos móviles", on.exitCode)
        } else {
            ShellExecResult(true, "Renegociación de datos completada vía Shizuku", 0)
        }
    }

    suspend fun refreshWifiRadio(): ShellExecResult = withContext(Dispatchers.IO) {
        if (!hasPermission()) {
            return@withContext ShellExecResult(false, "Shizuku sin permiso activo", -1)
        }
        val off = execShell("cmd wifi set-wifi-enabled disabled")
        if (!off.ok) {
            return@withContext ShellExecResult(false, "ROM bloqueó 'cmd wifi set-wifi-enabled' (${off.exitCode})", off.exitCode)
        }
        delay(1800)
        val on = execShell("cmd wifi set-wifi-enabled enabled")
        if (!on.ok) {
            ShellExecResult(false, "Falló reactivación de Wi-Fi: enciéndelo manualmente", on.exitCode)
        } else {
            ShellExecResult(true, "Interfaz Wi-Fi reiniciada vía Shizuku", 0)
        }
    }
}
