package com.ivana.netpantau.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ivana.netpantau.NetViewModel
import com.ivana.netpantau.formatRate
import kotlin.math.max

@Composable
fun DashboardScreen(vm: NetViewModel) {
    val s = vm.status
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Status utama
        val ok = s.connected && s.internetOk
        val color = when {
            ok -> Color(0xFF2E7D32)
            s.connected -> Color(0xFFF9A825)
            else -> Color(0xFFC62828)
        }
        SectionCard("Koneksi") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(Modifier.size(14.dp), shape = CircleShape, color = color) {}
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(
                        if (s.connected) "Terhubung via ${s.type}" else "Tidak terhubung",
                        style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
                    )
                    Text(
                        when {
                            ok -> "Internet berjalan normal"
                            s.connected -> "Terhubung, tapi internet belum tervalidasi"
                            else -> "Periksa WiFi atau data seluler"
                        },
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        // Lalu lintas real-time
        SectionCard("Bandwidth saat ini") {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
                RateBox("↓ Download", formatRate(vm.rxRate), MaterialTheme.colorScheme.primary)
                RateBox("↑ Upload", formatRate(vm.txRate), MaterialTheme.colorScheme.tertiary)
            }
            TrafficChart(
                vm.rxHistory.toList(), vm.txHistory.toList(),
                Modifier.fillMaxWidth().height(120.dp).padding(top = 8.dp),
            )
            Text(
                "Grafik 60 detik terakhir (seluruh lalu lintas HP)",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        if (s.isWifi) {
            SectionCard("WiFi") {
                InfoRow("Nama (SSID)", s.ssid)
                InfoRow("BSSID router", s.bssid)
                InfoRow("Sinyal", s.rssi?.let { "$it dBm (${s.signalPercent}%)" } ?: "-")
                s.signalPercent?.let { p ->
                    LinearProgressIndicator(
                        progress = { p / 100f },
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    )
                }
                InfoRow("Kecepatan link", s.linkSpeedMbps?.let { "$it Mbps" } ?: "-")
                InfoRow("Frekuensi", s.band + (s.channel?.let { " • Channel $it" } ?: ""))
            }
        }

        SectionCard("Alamat IP") {
            InfoRow("IP lokal", if (s.localIp == "-") "-" else "${s.localIp}/${s.prefix}")
            InfoRow("Gateway (router)", s.gateway)
            InfoRow("DNS", s.dns.joinToString("\n").ifEmpty { "-" })
            InfoRow("IP publik", s.publicIp)
        }

        Button(onClick = { vm.refreshStatus() }, modifier = Modifier.fillMaxWidth()) {
            Text("Muat ulang")
        }
    }
}

@Composable
private fun RateBox(label: String, value: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, color = color, style = MaterialTheme.typography.labelLarge)
        Text(value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun TrafficChart(rx: List<Float>, tx: List<Float>, modifier: Modifier = Modifier) {
    val c1 = MaterialTheme.colorScheme.primary
    val c2 = MaterialTheme.colorScheme.tertiary
    val grid = MaterialTheme.colorScheme.outlineVariant
    Canvas(modifier) {
        val maxV = max((rx + tx).maxOrNull() ?: 0f, 0.1f) * 1.15f
        for (i in 0..3) {
            val y = size.height * i / 3f
            drawLine(grid, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
        }
        fun line(data: List<Float>): Path {
            val p = Path()
            data.forEachIndexed { i, v ->
                val x = size.width * i / 59f
                val y = size.height - (v / maxV) * size.height
                if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
            }
            return p
        }
        if (rx.size > 1) drawPath(line(rx), c1, style = Stroke(width = 4f))
        if (tx.size > 1) drawPath(line(tx), c2, style = Stroke(width = 4f))
    }
}
