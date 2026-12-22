package com.mike.senalguard

import android.net.Network
import android.os.SystemClock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Dns
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.ConnectException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLException
import kotlin.math.abs
import kotlin.random.Random

class NetDiagnostics {
    private val baseClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(3800, TimeUnit.MILLISECONDS)
        .readTimeout(3800, TimeUnit.MILLISECONDS)
        .callTimeout(5000, TimeUnit.MILLISECONDS)
        .retryOnConnectionFailure(false)
        .followRedirects(false)
        .build()

    private val probeUrls = listOf(
        "https://connectivitycheck.gstatic.com/generate_204",
        "https://cp.cloudflare.com/generate_204"
    )

    data class HttpProbeResult(
        val ok: Boolean,
        val latencyMs: Int?,
        val httpCode: Int?,
        val captiveSuspected: Boolean,
        val detail: String
    )

    private fun clientForNetwork(boundNetwork: Network?): OkHttpClient {
        if (boundNetwork == null) return baseClient
        return try {
            baseClient.newBuilder()
                .socketFactory(boundNetwork.socketFactory)
                .dns(object : Dns {
                    override fun lookup(hostname: String): List<InetAddress> {
                        return boundNetwork.getAllByName(hostname).toList()
                    }
                })
                .build()
        } catch (_: Throwable) {
            baseClient
        }
    }

    private fun formatError(e: Throwable): String {
        val raw = e.message?.trim().orEmpty()
        return when (e) {
            is UnknownHostException -> "DNS fallo"
            is SocketTimeoutException -> "Timeout"
            is ConnectException -> "Conexión rechazada"
            is SSLException -> "Error TLS/SSL"
            else -> if (raw.isNotEmpty()) "${e.javaClass.simpleName}: ${raw.take(48)}" else e.javaClass.simpleName
        }
    }

    suspend fun runHttpProbe(boundNetwork: Network? = null): HttpProbeResult = withContext(Dispatchers.IO) {
        val client = clientForNetwork(boundNetwork)
        val errors = mutableListOf<String>()
        for (url in probeUrls) {
            val hostTag = if (url.contains("gstatic")) "gstatic" else "cloudflare"
            val startNs = SystemClock.elapsedRealtimeNanos()
            try {
                val req = Request.Builder()
                    .url(url)
                    .header("Cache-Control", "no-cache")
                    .get()
                    .build()
                client.newCall(req).execute().use { resp ->
                    val rttMs = ((SystemClock.elapsedRealtimeNanos() - startNs) / 1_000_000L).toInt().coerceAtLeast(1)
                    val code = resp.code
                    if (code == 204 || code in 200..299) {
                        return@withContext HttpProbeResult(
                            ok = true,
                            latencyMs = rttMs,
                            httpCode = code,
                            captiveSuspected = false,
                            detail = "HTTP $code en ${rttMs} ms ($hostTag)"
                        )
                    }
                    if (code in 301..308) {
                        return@withContext HttpProbeResult(
                            ok = false,
                            latencyMs = rttMs,
                            httpCode = code,
                            captiveSuspected = true,
                            detail = "Redirección HTTP $code en $hostTag (posible portal cautivo)"
                        )
                    }
                    errors.add("$hostTag: HTTP $code")
                }
            } catch (e: Throwable) {
                errors.add("$hostTag: ${formatError(e)}")
            }
        }
        val joined = if (errors.isNotEmpty()) errors.joinToString(" | ") else "Sin respuesta HTTP"
        HttpProbeResult(
            ok = false,
            latencyMs = null,
            httpCode = null,
            captiveSuspected = false,
            detail = joined
        )
    }

    suspend fun runStabilityBurst(samples: Int = 4, boundNetwork: Network? = null): Triple<Int?, Int?, Int> = withContext(Dispatchers.IO) {
        val rtts = mutableListOf<Int>()
        var fails = 0
        repeat(samples) {
            val r = runHttpProbe(boundNetwork)
            if (r.ok && r.latencyMs != null) {
                rtts.add(r.latencyMs)
            } else {
                fails++
            }
        }
        val lossPct = if (samples > 0) (fails * 100) / samples else 100
        if (rtts.isEmpty()) {
            return@withContext Triple(null, null, lossPct)
        }
        val avg = rtts.average().toInt()
        val jitter = computeJitter(rtts)
        Triple(avg, jitter, lossPct)
    }

    suspend fun benchmarkDns(routerDnsIp: String, boundNetwork: Network? = null): DnsBenchmarkResult = withContext(Dispatchers.IO) {
        val servers = buildList {
            if (isValidIpv4(routerDnsIp)) {
                add("DNS Router" to routerDnsIp)
            }
            add("Cloudflare" to "1.1.1.1")
            add("Google DNS" to "8.8.8.8")
        }
        val results = servers.map { (label, ip) ->
            queryDnsUdp(label, ip, "connectivitycheck.gstatic.com", boundNetwork)
        }
        val fastest = results.filter { it.ok && it.latencyMs != null }.minByOrNull { it.latencyMs ?: Int.MAX_VALUE }?.label
        DnsBenchmarkResult(
            timestampMs = System.currentTimeMillis(),
            results = results,
            fastestLabel = fastest
        )
    }

    private fun queryDnsUdp(label: String, serverIp: String, domain: String, boundNetwork: Network?): DnsServerResult {
        var socket: DatagramSocket? = null
        return try {
            val txId = Random.nextInt(1, 65000)
            val query = buildDnsQuery(domain, txId)
            val addr = InetAddress.getByName(serverIp)
            socket = DatagramSocket()
            if (boundNetwork != null) {
                try {
                    boundNetwork.bindSocket(socket)
                } catch (_: Throwable) {
                }
            }
            socket.soTimeout = 2200
            val outPacket = DatagramPacket(query, query.size, addr, 53)
            val buf = ByteArray(512)
            val inPacket = DatagramPacket(buf, buf.size)

            val startNs = SystemClock.elapsedRealtimeNanos()
            socket.send(outPacket)
            socket.receive(inPacket)
            val rttMs = ((SystemClock.elapsedRealtimeNanos() - startNs) / 1_000_000L).toInt().coerceAtLeast(1)

            if (inPacket.length >= 12) {
                val respId = ((buf[0].toInt() and 0xFF) shl 8) or (buf[1].toInt() and 0xFF)
                val rcode = buf[3].toInt() and 0x0F
                val anCount = ((buf[6].toInt() and 0xFF) shl 8) or (buf[7].toInt() and 0xFF)
                if (respId == txId && rcode == 0 && anCount > 0) {
                    DnsServerResult(label, serverIp, rttMs, true, "OK ($anCount reg.)")
                } else {
                    DnsServerResult(label, serverIp, rttMs, false, "RCODE $rcode")
                }
            } else {
                DnsServerResult(label, serverIp, rttMs, false, "Respuesta corta")
            }
        } catch (e: Throwable) {
            DnsServerResult(label, serverIp, null, false, formatError(e))
        } finally {
            try {
                socket?.close()
            } catch (_: Throwable) {
            }
        }
    }

    private fun buildDnsQuery(domain: String, txId: Int): ByteArray {
        val bytes = ArrayList<Byte>(64)
        bytes.add(((txId shr 8) and 0xFF).toByte())
        bytes.add((txId and 0xFF).toByte())
        bytes.add(0x01)
        bytes.add(0x00)
        bytes.add(0x00); bytes.add(0x01)
        bytes.add(0x00); bytes.add(0x00)
        bytes.add(0x00); bytes.add(0x00)
        bytes.add(0x00); bytes.add(0x00)
        for (part in domain.split(".")) {
            val encoded = part.toByteArray(Charsets.US_ASCII)
            bytes.add(encoded.size.toByte())
            for (b in encoded) bytes.add(b)
        }
        bytes.add(0x00)
        bytes.add(0x00); bytes.add(0x01)
        bytes.add(0x00); bytes.add(0x01)
        return bytes.toByteArray()
    }

    suspend fun pingRouterVsInternet(gatewayIp: String, boundNetwork: Network? = null): RouterPingResult = withContext(Dispatchers.IO) {
        val routerRtts = mutableListOf<Int>()
        var routerFails = 0
        val validGw = isValidIpv4(gatewayIp)

        if (validGw) {
            repeat(4) {
                val rtt = probeHostTcp(gatewayIp, boundNetwork)
                if (rtt != null) routerRtts.add(rtt) else routerFails++
            }
        } else {
            routerFails = 4
        }
        val routerLoss = (routerFails * 100) / 4
        val routerAvg = if (routerRtts.isNotEmpty()) routerRtts.average().toInt() else null
        val routerJitter = computeJitter(routerRtts)

        val (inetAvg, inetJitter, inetLoss) = runStabilityBurst(4, boundNetwork)

        val diagnosis = when {
            !validGw -> "No se detectó puerta de enlace IPv4 activa en Wi-Fi."
            routerLoss >= 75 -> "Pérdida alta hacia tu router local: acércate o revisa interferencias / saturación Wi-Fi."
            routerAvg != null && routerAvg > 60 -> "Latencia local alta hacia el router (${routerAvg} ms): posible canal saturado o distancia."
            inetLoss >= 50 -> "Tu router responde bien (${routerAvg ?: 0} ms), pero el ISP externo está fallando o sin salida."
            inetAvg != null && routerAvg != null && (inetAvg - routerAvg) > 120 -> "El tramo lento está fuera de tu casa (proveedor de internet / ruta WAN)."
            else -> "Tramo local (${routerAvg ?: 0} ms) e internet (${inetAvg ?: 0} ms) estables."
        }

        RouterPingResult(
            timestampMs = System.currentTimeMillis(),
            routerIp = if (validGw) gatewayIp else "—",
            routerAvgMs = routerAvg,
            routerJitterMs = routerJitter,
            routerLossPct = routerLoss,
            internetAvgMs = inetAvg,
            internetJitterMs = inetJitter,
            internetLossPct = inetLoss,
            diagnosis = diagnosis
        )
    }

    private fun probeHostTcp(host: String, boundNetwork: Network?): Int? {
        val ports = listOf(80, 443, 53)
        for (port in ports) {
            var socket: Socket? = null
            val startNs = SystemClock.elapsedRealtimeNanos()
            try {
                socket = boundNetwork?.socketFactory?.createSocket() ?: Socket()
                socket.connect(InetSocketAddress(host, port), 900)
                return ((SystemClock.elapsedRealtimeNanos() - startNs) / 1_000_000L).toInt().coerceAtLeast(1)
            } catch (_: ConnectException) {
                return ((SystemClock.elapsedRealtimeNanos() - startNs) / 1_000_000L).toInt().coerceAtLeast(1)
            } catch (_: Throwable) {
            } finally {
                try {
                    socket?.close()
                } catch (_: Throwable) {
                }
            }
        }
        return try {
            val startNs = SystemClock.elapsedRealtimeNanos()
            if (InetAddress.getByName(host).isReachable(900)) {
                ((SystemClock.elapsedRealtimeNanos() - startNs) / 1_000_000L).toInt().coerceAtLeast(1)
            } else {
                null
            }
        } catch (_: Throwable) {
            null
        }
    }

    private fun computeJitter(values: List<Int>): Int? {
        if (values.size < 2) return if (values.size == 1) 0 else null
        var sumDiff = 0
        for (i in 1 until values.size) {
            sumDiff += abs(values[i] - values[i - 1])
        }
        return sumDiff / (values.size - 1)
    }

    private fun isValidIpv4(ip: String): Boolean {
        val parts = ip.split(".")
        if (parts.size != 4) return false
        return parts.all { p ->
            val n = p.toIntOrNull()
            n != null && n in 0..255
        }
    }
}
