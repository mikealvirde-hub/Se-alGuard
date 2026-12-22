package com.mike.senalguard

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class SignalLogStore(context: Context) : SQLiteOpenHelper(context, "senalguard_logs.db", null, 1) {

    private val prefs = context.getSharedPreferences("senalguard_prefs", Context.MODE_PRIVATE)

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE logs (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                ts INTEGER NOT NULL,
                origin TEXT NOT NULL,
                network_label TEXT NOT NULL,
                dbm INTEGER,
                quality TEXT NOT NULL,
                status TEXT NOT NULL,
                latency_ms INTEGER,
                note TEXT NOT NULL
            )
            """.trimIndent()
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        db.execSQL("DROP TABLE IF EXISTS logs")
        onCreate(db)
    }

    @Synchronized
    fun insertLog(entry: SignalLogEntry): Long {
        val cv = ContentValues().apply {
            put("ts", entry.timestampMs)
            put("origin", entry.origin.tag)
            put("network_label", entry.networkLabel)
            if (entry.dbm != null) put("dbm", entry.dbm) else putNull("dbm")
            put("quality", entry.quality)
            put("status", entry.status)
            if (entry.latencyMs != null) put("latency_ms", entry.latencyMs) else putNull("latency_ms")
            put("note", entry.note)
        }
        val id = writableDatabase.insert("logs", null, cv)
        // Mantener ultimos 500 registros para evitar crecimiento innecesario
        writableDatabase.execSQL(
            "DELETE FROM logs WHERE id NOT IN (SELECT id FROM logs ORDER BY id DESC LIMIT 500)"
        )
        return id
    }

    @Synchronized
    fun getLogs(limit: Int = 250): List<SignalLogEntry> {
        val list = mutableListOf<SignalLogEntry>()
        readableDatabase.rawQuery(
            "SELECT id, ts, origin, network_label, dbm, quality, status, latency_ms, note FROM logs ORDER BY id DESC LIMIT ?",
            arrayOf(limit.toString())
        ).use { c ->
            while (c.moveToNext()) {
                val originStr = c.getString(2)
                val origin = if (originStr == "WIFI") LogOrigin.WIFI else LogOrigin.MOVIL
                val dbm = if (c.isNull(4)) null else c.getInt(4)
                val lat = if (c.isNull(7)) null else c.getInt(7)
                list.add(
                    SignalLogEntry(
                        id = c.getLong(0),
                        timestampMs = c.getLong(1),
                        origin = origin,
                        networkLabel = c.getString(3),
                        dbm = dbm,
                        quality = c.getString(5),
                        status = c.getString(6),
                        latencyMs = lat,
                        note = c.getString(8)
                    )
                )
            }
        }
        return list
    }

    @Synchronized
    fun clearLogs() {
        writableDatabase.delete("logs", null, null)
    }

    fun exportCsv(entries: List<SignalLogEntry>): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
        val sb = StringBuilder()
        sb.append('\uFEFF') // BOM UTF-8 para abrir acentos correctamente en Excel
        sb.append("FechaHora,Origen,Red,Potencia_dBm,Calidad,Estado,Latencia_ms,Nota\n")
        for (e in entries) {
            sb.append(csvEscape(fmt.format(Date(e.timestampMs)))).append(',')
            sb.append(csvEscape(e.origin.tag)).append(',')
            sb.append(csvEscape(e.networkLabel)).append(',')
            sb.append(e.dbm?.toString() ?: "").append(',')
            sb.append(csvEscape(e.quality)).append(',')
            sb.append(csvEscape(e.status)).append(',')
            sb.append(e.latencyMs?.toString() ?: "").append(',')
            sb.append(csvEscape(e.note)).append('\n')
        }
        return sb.toString()
    }

    private fun csvEscape(value: String): String {
        val escaped = value.replace("\"", "\"\"")
        return "\"$escaped\""
    }

    fun loadSettings(): AppSettings {
        val modeName = prefs.getString("mode", OperationMode.STANDARD.name)
        val mode = if (modeName == OperationMode.SHIZUKU.name) OperationMode.SHIZUKU else OperationMode.STANDARD
        return AppSettings(
            mode = mode,
            autoOptimize = prefs.getBoolean("auto_opt", true),
            failuresThreshold = prefs.getInt("failures_threshold", 3),
            cooldownSeconds = prefs.getInt("cooldown_sec", 120),
            keepServiceRunning = prefs.getBoolean("keep_service", true)
        )
    }

    fun saveSettings(settings: AppSettings) {
        prefs.edit()
            .putString("mode", settings.mode.name)
            .putBoolean("auto_opt", settings.autoOptimize)
            .putInt("failures_threshold", settings.failuresThreshold)
            .putInt("cooldown_sec", settings.cooldownSeconds)
            .putBoolean("keep_service", settings.keepServiceRunning)
            .apply()
    }
}
