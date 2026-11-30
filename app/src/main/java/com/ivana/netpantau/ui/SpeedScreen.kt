package com.ivana.netpantau.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ivana.netpantau.NetViewModel
import kotlin.math.ln

private fun fmt(v: Double?) = v?.let { String.format("%.2f", it) } ?: "-"

@Composable
fun SpeedScreen(vm: NetViewModel) {
    val sp = vm.speed
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val shown = when {
            sp.running -> sp.liveMbps
            sp.downMbps != null -> sp.downMbps
            else -> 0.0
        }
        Gauge(shown, if (sp.running) sp.phase else "Mbps")

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
            Metric("Ping", sp.pingMs?.let { "$it ms" } ?: "-")
            Metric("Download", "${fmt(sp.downMbps)} Mbps")
            Metric("Upload", "${fmt(sp.upMbps)} Mbps")
        }

        if (sp.running) {
            OutlinedButton(onClick = { vm.stopSpeedTest() }, modifier = Modifier.fillMaxWidth()) {
                Text("Batalkan")
            }
        } else {
            Button(onClick = { vm.runSpeedTest() }, modifier = Modifier.fillMaxWidth()) {
                Text(if (sp.history.isEmpty()) "Mulai Tes" else "Tes Lagi")
            }
        }
        sp.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Text(
            "Server: Cloudflare (terdekat otomatis). Satu kali tes memakai kuota ±50–200 MB.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        if (sp.history.isNotEmpty()) {
            SectionCard("Riwayat tes") {
                sp.history.forEach { r ->
                    InfoRow(r.time, "↓ ${fmt(r.downMbps)}  ↑ ${fmt(r.upMbps)}  •  ${r.pingMs} ms")
                }
            }
        }
    }
}

@Composable
private fun Metric(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun Gauge(value: Double, caption: String) {
    val track = MaterialTheme.colorScheme.surfaceVariant
    val fill = MaterialTheme.colorScheme.primary
    Box(Modifier.size(230.dp).padding(8.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = 22.dp.toPx()
            val tl = Offset(stroke / 2, stroke / 2)
            val sz = Size(size.width - stroke, size.height - stroke)
            drawArc(track, 135f, 270f, false, tl, sz, style = Stroke(stroke, cap = StrokeCap.Round))
            // skala logaritmik 0–1000 Mbps
            val frac = (ln(1 + value) / ln(1001.0)).toFloat().coerceIn(0f, 1f)
            if (frac > 0f) drawArc(fill, 135f, 270f * frac, false, tl, sz, style = Stroke(stroke, cap = StrokeCap.Round))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(String.format("%.1f", value), style = MaterialTheme.typography.displayMedium, fontWeight = FontWeight.Bold)
            Text(caption, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
