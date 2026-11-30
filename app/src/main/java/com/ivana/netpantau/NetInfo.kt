package com.ivana.netpantau

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.URL

data class NetStatus(
    val connected: Boolean = false,
    val type: String = "Tidak terhubung",
    val internetOk: Boolean = false,
    val isWifi: Boolean = false,
    val ssid: String = "-",
    val bssid: String = "-",
    val rssi: Int? = null,
    val linkSpeedMbps: Int? = null,
    val frequencyMhz: Int? = null,
    val localIp: String = "-",
    val prefix: Int = 24,
    val gateway: String = "-",
    val dns: List<String> = emptyList(),
    val publicIp: String = "-",
) {
    /** Kualitas sinyal 0..100 dari RSSI (dBm). */
    val signalPercent: Int? get() = rssi?.let { ((it + 100) * 2).coerceIn(0, 100) }

    val band: String
        get() = when (val f = frequencyMhz) {
            null -> "-"
            in 2400..2500 -> "2.4 GHz"
            in 4900..5900 -> "5 GHz"
            in 5925..7125 -> "6 GHz"
            else -> "$f MHz"
        }

    val channel: Int?
        get() = when (val f = frequencyMhz) {
            null -> null
            2484 -> 14
            in 2412..2472 -> (f - 2407) / 5
            in 4900..5900 -> (f - 5000) / 5
            in 5925..7125 -> (f - 5950) / 5
            else -> null
        }
}

object NetInfo {

    fun read(ctx: Context): NetStatus {
        val cm = ctx.getSystemService(ConnectivityManager::class.java)
        val net = cm.activeNetwork ?: return NetStatus()
        val caps = cm.getNetworkCapabilities(net) ?: return NetStatus()
        val lp = cm.getLinkProperties(net)

        val type = when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "WiFi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Data Seluler"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "VPN"
            else -> "Lainnya"
        }
        val isWifi = type == "WiFi"

        val v4 = lp?.linkAddresses?.firstOrNull { it.address is Inet4Address }
        val gw = lp?.routes
            ?.firstOrNull { it.isDefaultRoute && it.gateway is Inet4Address }
            ?.gateway?.hostAddress
        val dns = lp?.dnsServers?.mapNotNull { it.hostAddress } ?: emptyList()

        var status = NetStatus(
            connected = true,
            type = type,
            internetOk = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED),
            isWifi = isWifi,
            localIp = v4?.address?.hostAddress ?: "-",
            prefix = v4?.prefixLength ?: 24,
            gateway = gw ?: "-",
            dns = dns,
        )

        if (isWifi) {
            val wm = ctx.applicationContext.getSystemService(WifiManager::class.java)
            @Suppress("DEPRECATION")
            val wi = wm?.connectionInfo
            if (wi != null) {
                val rawSsid = wi.ssid?.trim('"') ?: ""
                val ssid = if (rawSsid.isBlank() || rawSsid == "<unknown ssid>")
                    "(izinkan Lokasi & aktifkan GPS)" else rawSsid
                val bssid = wi.bssid?.takeIf { it != "02:00:00:00:00:00" } ?: "-"
                status = status.copy(
                    ssid = ssid,
                    bssid = bssid,
                    rssi = wi.rssi.takeIf { it > -127 && it < 0 },
                    linkSpeedMbps = wi.linkSpeed.takeIf { it > 0 },
                    frequencyMhz = wi.frequency.takeIf { it > 0 },
                )
            }
        }
        return status
    }

    /** IP publik (IP yang terlihat dari internet). Dipanggil dari thread IO. */
    fun publicIp(): String = try {
        val c = URL("https://api.ipify.org").openConnection() as HttpURLConnection
        c.connectTimeout = 5000
        c.readTimeout = 5000
        val ip = c.inputStream.bufferedReader().use { it.readText().trim() }
        c.disconnect()
        ip
    } catch (e: Exception) {
        "-"
    }
}

fun formatRate(bytesPerSec: Long): String {
    val bits = bytesPerSec * 8.0
    return when {
        bits >= 1_000_000 -> String.format("%.2f Mbps", bits / 1_000_000)
        bits >= 1_000 -> String.format("%.0f Kbps", bits / 1_000)
        else -> String.format("%.0f bps", bits)
    }
}
