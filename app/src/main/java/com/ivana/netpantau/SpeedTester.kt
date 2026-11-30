package com.ivana.netpantau

import android.os.SystemClock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import kotlin.random.Random

/**
 * Tes kecepatan memakai server speed.cloudflare.com
 * (server terdekat dipilih otomatis oleh Cloudflare).
 */
object SpeedTester {
    private const val BASE = "https://speed.cloudflare.com"
    private const val MAX_MS = 10_000L

    private fun open(url: String): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 8000
            readTimeout = 8000
            useCaches = false
        }

    fun mbps(bytes: Long, ms: Long): Double =
        if (ms <= 0) 0.0 else bytes * 8.0 / (ms / 1000.0) / 1_000_000.0

    /** Ping (latensi) dalam milidetik, diambil nilai terbaik dari beberapa percobaan. */
    suspend fun ping(): Long = withContext(Dispatchers.IO) {
        var best = Long.MAX_VALUE
        repeat(5) { i ->
            ensureActive()
            val t = SystemClock.elapsedRealtime()
            val c = open("$BASE/__down?bytes=0")
            c.inputStream.use { it.readBytes() }
            val d = SystemClock.elapsedRealtime() - t
            // percobaan pertama termasuk jabat tangan TLS, jadi diabaikan
            if (i > 0 && d < best) best = d
        }
        best
    }

    suspend fun download(onProgress: (Double) -> Unit): Double = withContext(Dispatchers.IO) {
        val buf = ByteArray(64 * 1024)
        var bytes = 0L
        val start = SystemClock.elapsedRealtime()
        var lastReport = start
        // Unduh berulang potongan 25 MB sampai 10 detik
        while (SystemClock.elapsedRealtime() - start < MAX_MS) {
            val c = open("$BASE/__down?bytes=25000000")
            c.inputStream.use { ins ->
                while (true) {
                    ensureActive()
                    val n = ins.read(buf)
                    if (n < 0) break
                    bytes += n
                    val now = SystemClock.elapsedRealtime()
                    if (now - lastReport > 250) {
                        onProgress(mbps(bytes, now - start)); lastReport = now
                    }
                    if (now - start >= MAX_MS) break
                }
            }
            c.disconnect()
        }
        mbps(bytes, SystemClock.elapsedRealtime() - start)
    }

    suspend fun upload(onProgress: (Double) -> Unit): Double = withContext(Dispatchers.IO) {
        val chunkSize = 2_000_000
        val block = ByteArray(64 * 1024).also { Random.nextBytes(it) }
        var bytes = 0L
        val start = SystemClock.elapsedRealtime()
        var lastReport = start
        // Kirim berulang potongan 2 MB sampai 10 detik
        while (SystemClock.elapsedRealtime() - start < MAX_MS) {
            ensureActive()
            val c = open("$BASE/__up").apply {
                requestMethod = "POST"
                doOutput = true
                setFixedLengthStreamingMode(chunkSize)
                setRequestProperty("Content-Type", "application/octet-stream")
            }
            c.outputStream.use { out ->
                var sent = 0
                while (sent < chunkSize) {
                    ensureActive()
                    val n = minOf(block.size, chunkSize - sent)
                    out.write(block, 0, n)
                    sent += n
                    bytes += n
                    val now = SystemClock.elapsedRealtime()
                    if (now - lastReport > 250) {
                        onProgress(mbps(bytes, now - start)); lastReport = now
                    }
                }
            }
            c.responseCode // tunggu server selesai menerima
            c.disconnect()
        }
        mbps(bytes, SystemClock.elapsedRealtime() - start)
    }
}
