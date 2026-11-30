package com.ivana.netpantau

import android.app.Application
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.TrafficStats
import android.os.Build
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

data class SpeedResult(val time: String, val pingMs: Long, val downMbps: Double, val upMbps: Double)

data class SpeedState(
    val running: Boolean = false,
    val phase: String = "",
    val pingMs: Long? = null,
    val downMbps: Double? = null,
    val upMbps: Double? = null,
    val liveMbps: Double = 0.0,
    val error: String? = null,
    val history: List<SpeedResult> = emptyList(),
)

data class ScanState(
    val running: Boolean = false,
    val progress: Float = 0f,
    val scanned: Int = 0,
    val total: Int = 0,
    val subnet: String = "",
    val devices: List<Device> = emptyList(),
    val error: String? = null,
    val lastScan: String? = null,
)

class NetViewModel(app: Application) : AndroidViewModel(app) {

    var status by mutableStateOf(NetStatus()); private set
    var rxRate by mutableLongStateOf(0L); private set   // byte/detik
    var txRate by mutableLongStateOf(0L); private set
    val rxHistory = mutableStateListOf<Float>()          // Mbps, 60 detik terakhir
    val txHistory = mutableStateListOf<Float>()

    var speed by mutableStateOf(SpeedState()); private set
    var scan by mutableStateOf(ScanState()); private set

    private var speedJob: Job? = null
    private var scanJob: Job? = null
    private val timeFmt = SimpleDateFormat("dd/MM HH:mm", Locale("id", "ID"))

    private val cm = app.getSystemService(ConnectivityManager::class.java)
    private val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) = refreshStatus()
        override fun onLost(network: Network) = refreshStatus()
        override fun onLinkPropertiesChanged(network: Network, lp: LinkProperties) = refreshStatus()
        override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) =
            refreshStatus(fetchPublicIp = false)
    }

    init {
        try { cm.registerDefaultNetworkCallback(callback) } catch (e: Exception) { }
        refreshStatus()
        startTrafficMonitor()
        // perbarui sinyal WiFi tiap 3 detik
        viewModelScope.launch {
            while (isActive) {
                delay(3000)
                refreshStatus(fetchPublicIp = false)
            }
        }
    }

    fun refreshStatus(fetchPublicIp: Boolean = true) {
        viewModelScope.launch {
            val s = withContext(Dispatchers.IO) { NetInfo.read(getApplication()) }
            status = s.copy(publicIp = if (s.connected) status.publicIp else "-")
            if (fetchPublicIp && s.connected) {
                val ip = withContext(Dispatchers.IO) { NetInfo.publicIp() }
                status = status.copy(publicIp = ip)
            }
        }
    }

    private fun startTrafficMonitor() {
        viewModelScope.launch {
            var lastRx = TrafficStats.getTotalRxBytes()
            var lastTx = TrafficStats.getTotalTxBytes()
            var lastT = SystemClock.elapsedRealtime()
            while (isActive) {
                delay(1000)
                val rx = TrafficStats.getTotalRxBytes()
                val tx = TrafficStats.getTotalTxBytes()
                val t = SystemClock.elapsedRealtime()
                val dt = (t - lastT).coerceAtLeast(1) / 1000.0
                if (rx >= 0 && lastRx >= 0) rxRate = ((rx - lastRx) / dt).toLong().coerceAtLeast(0)
                if (tx >= 0 && lastTx >= 0) txRate = ((tx - lastTx) / dt).toLong().coerceAtLeast(0)
                lastRx = rx; lastTx = tx; lastT = t
                rxHistory.add((rxRate * 8 / 1_000_000.0).toFloat())
                txHistory.add((txRate * 8 / 1_000_000.0).toFloat())
                if (rxHistory.size > 60) rxHistory.removeAt(0)
                if (txHistory.size > 60) txHistory.removeAt(0)
            }
        }
    }

    // ---------------- Tes kecepatan ----------------

    fun runSpeedTest() {
        if (speed.running) return
        speedJob = viewModelScope.launch {
            speed = SpeedState(running = true, phase = "Mengukur ping…", history = speed.history)
            try {
                val ping = SpeedTester.ping()
                speed = speed.copy(pingMs = ping, phase = "Mengukur download…")
                val down = SpeedTester.download { v -> postSpeed { it.copy(liveMbps = v) } }
                speed = speed.copy(downMbps = down, liveMbps = 0.0, phase = "Mengukur upload…")
                val up = SpeedTester.upload { v -> postSpeed { it.copy(liveMbps = v) } }
                val result = SpeedResult(timeFmt.format(Date()), ping, down, up)
                speed = speed.copy(
                    upMbps = up, liveMbps = 0.0, running = false, phase = "Selesai",
                    history = (listOf(result) + speed.history).take(20),
                )
            } catch (e: kotlinx.coroutines.CancellationException) {
                speed = speed.copy(running = false, phase = "Dibatalkan", liveMbps = 0.0)
                throw e
            } catch (e: Exception) {
                speed = speed.copy(
                    running = false, phase = "", liveMbps = 0.0,
                    error = "Tes gagal: ${e.message ?: "periksa koneksi internet"}",
                )
            }
        }
    }

    fun stopSpeedTest() { speedJob?.cancel() }

    private fun postSpeed(change: (SpeedState) -> SpeedState) {
        viewModelScope.launch { if (speed.running) speed = change(speed) }
    }

    // ---------------- Pindai perangkat ----------------

    fun startScan() {
        if (scan.running) return
        val s = status
        if (s.localIp == "-") {
            scan = scan.copy(error = "Belum ada alamat IP lokal. Sambungkan HP ke WiFi dulu ya, Kak.")
            return
        }
        scanJob = viewModelScope.launch {
            val hosts = LanScanner.hosts(s.localIp, s.prefix)
            scan = ScanState(
                running = true, total = hosts.size,
                subnet = "${hosts.first()} – ${hosts.last()}",
            )
            val found = ConcurrentHashMap<String, Device>()
            val done = AtomicInteger(0)
            val sem = Semaphore(80)
            val selfName = "${Build.MANUFACTURER} ${Build.MODEL}"

            coroutineScope {
                hosts.forEach { ip ->
                    launch(Dispatchers.IO) {
                        sem.withPermit {
                            val d = if (ip == s.localIp) Device(ip, hostname = selfName, isSelf = true)
                            else LanScanner.probe(ip)
                            if (d != null) found[ip] = d
                            val n = done.incrementAndGet()
                            withContext(Dispatchers.Main) {
                                scan = scan.copy(
                                    scanned = n,
                                    progress = n.toFloat() / hosts.size,
                                    devices = finalize(found.values, s),
                                )
                            }
                        }
                    }
                }
            }

            // Lengkapi dengan tabel ARP (MAC) jika sistem mengizinkan
            val hostSet = hosts.toHashSet()
            val arp = withContext(Dispatchers.IO) { LanScanner.readArp() }
            arp.forEach { (ip, mac) ->
                if (ip in hostSet) found[ip] = (found[ip] ?: Device(ip)).copy(mac = mac)
            }
            if (s.gateway != "-" && s.gateway !in found) found[s.gateway] = Device(s.gateway)

            scan = scan.copy(
                running = false, progress = 1f,
                devices = finalize(found.values, s),
                lastScan = timeFmt.format(Date()),
            )
        }
    }

    fun stopScan() {
        scanJob?.cancel()
        scan = scan.copy(running = false)
    }

    private fun finalize(list: Collection<Device>, s: NetStatus): List<Device> =
        list.map { it.copy(isGateway = it.ip == s.gateway, isSelf = it.ip == s.localIp) }
            .sortedWith(compareByDescending<Device> { it.isGateway }.thenBy { it.ipNum })

    override fun onCleared() {
        try { cm.unregisterNetworkCallback(callback) } catch (e: Exception) { }
        super.onCleared()
    }
}
