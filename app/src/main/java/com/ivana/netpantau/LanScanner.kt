package com.ivana.netpantau

import android.os.SystemClock
import java.io.File
import java.net.ConnectException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket

data class Device(
    val ip: String,
    val hostname: String? = null,
    val mac: String? = null,
    val isGateway: Boolean = false,
    val isSelf: Boolean = false,
    val openPorts: List<Int> = emptyList(),
    val latencyMs: Long? = null,
) {
    val ipNum: Long get() = LanScanner.ipToLong(ip)

    /** Tebakan jenis perangkat berdasarkan port yang terbuka. */
    val kind: String
        get() = when {
            isSelf -> "HP ini"
            isGateway -> "Router / Gateway"
            62078 in openPorts -> "Perangkat Apple (iPhone/iPad)"
            554 in openPorts -> "Kamera CCTV / NVR"
            9100 in openPorts -> "Printer"
            8008 in openPorts -> "Smart TV / Chromecast"
            445 in openPorts || 139 in openPorts -> "Komputer Windows / NAS"
            22 in openPorts -> "Linux / Server"
            80 in openPorts || 443 in openPorts || 8080 in openPorts -> "Access Point / perangkat IoT"
            else -> "Perangkat (HP/laptop)"
        }

    val icon: String
        get() = when {
            isSelf -> "📱"
            isGateway -> "📡"
            62078 in openPorts -> "📱"
            554 in openPorts -> "📷"
            9100 in openPorts -> "🖨"
            8008 in openPorts -> "📺"
            445 in openPorts || 139 in openPorts -> "💻"
            22 in openPorts -> "🖥"
            80 in openPorts || 443 in openPorts || 8080 in openPorts -> "📶"
            else -> "🔌"
        }

    val title: String get() = hostname ?: kind
}

object LanScanner {
    val PORTS = intArrayOf(80, 443, 22, 53, 139, 445, 554, 8080, 8008, 9100, 62078)

    fun ipToLong(ip: String): Long =
        ip.split('.').fold(0L) { acc, s -> (acc shl 8) or (s.toLongOrNull() ?: 0L) }

    fun longToIp(v: Long): String =
        "${(v shr 24) and 255}.${(v shr 16) and 255}.${(v shr 8) and 255}.${v and 255}"

    /**
     * Daftar semua IP host di subnet. Subnet yang lebih besar dari /24
     * dibatasi ke /24 di sekitar IP HP agar pemindaian tetap cepat.
     */
    fun hosts(ip: String, prefix: Int): List<String> {
        val p = prefix.coerceIn(24, 30)
        val mask = (0xFFFFFFFFL shl (32 - p)) and 0xFFFFFFFFL
        val net = ipToLong(ip) and mask
        val count = 1L shl (32 - p)
        return (1 until count - 1).map { longToIp(net + it) }
    }

    /** Tabel ARP (IP -> MAC). Di Android 10+ biasanya dibatasi sistem sehingga kosong. */
    fun readArp(): Map<String, String> = try {
        File("/proc/net/arp").readLines().drop(1).mapNotNull { line ->
            val parts = line.trim().split(Regex("\\s+"))
            if (parts.size >= 4 && parts[3] != "00:00:00:00:00:00") parts[0] to parts[3].uppercase()
            else null
        }.toMap()
    } catch (e: Exception) {
        emptyMap()
    }

    /** Cek apakah sebuah IP aktif. Mengembalikan null bila tidak ada perangkat. */
    fun probe(ip: String): Device? {
        val addr = try { InetAddress.getByName(ip) } catch (e: Exception) { return null }
        val t0 = SystemClock.elapsedRealtime()
        var alive = try { addr.isReachable(500) } catch (e: Exception) { false }
        var latency: Long? = if (alive) SystemClock.elapsedRealtime() - t0 else null

        val open = mutableListOf<Int>()
        for (port in PORTS) {
            val t = SystemClock.elapsedRealtime()
            try {
                Socket().use { it.connect(InetSocketAddress(addr, port), 250) }
                open += port
                alive = true
                if (latency == null) latency = SystemClock.elapsedRealtime() - t
            } catch (e: ConnectException) {
                // "Connection refused" = perangkat ada, hanya port-nya tertutup
                if (e.message?.contains("ECONNREFUSED") == true) {
                    alive = true
                    if (latency == null) latency = SystemClock.elapsedRealtime() - t
                }
            } catch (e: Exception) {
                // timeout -> abaikan
            }
        }
        if (!alive) return null

        val host = try {
            addr.canonicalHostName.takeIf { it != ip && it.isNotBlank() }
        } catch (e: Exception) { null }

        return Device(ip = ip, hostname = host, openPorts = open, latencyMs = latency)
    }
}
