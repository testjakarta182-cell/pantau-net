package com.ivana.netpantau.ui

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ivana.netpantau.Device
import com.ivana.netpantau.NetViewModel

@Composable
fun DevicesScreen(vm: NetViewModel) {
    val sc = vm.scan
    val ctx = LocalContext.current
    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Column(Modifier.padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionCard("Jaringan ${vm.status.ssid.takeIf { vm.status.isWifi } ?: vm.status.type}") {
                    InfoRow("Rentang IP", sc.subnet.ifEmpty { "-" })
                    InfoRow("Perangkat ditemukan", "${sc.devices.size}")
                    InfoRow("Pindai terakhir", sc.lastScan ?: "-")
                    if (sc.running) {
                        LinearProgressIndicator(
                            progress = { sc.progress },
                            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                        )
                        Text("Memeriksa ${sc.scanned}/${sc.total} alamat…", style = MaterialTheme.typography.bodySmall)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (sc.running) {
                        OutlinedButton(onClick = { vm.stopScan() }, modifier = Modifier.weight(1f)) { Text("Berhenti") }
                    } else {
                        Button(onClick = { vm.startScan() }, modifier = Modifier.weight(1f)) {
                            Text(if (sc.devices.isEmpty()) "Pindai Jaringan" else "Pindai Ulang")
                        }
                    }
                    if (sc.devices.isNotEmpty()) {
                        OutlinedButton(onClick = {
                            val text = buildString {
                                appendLine("Perangkat di jaringan ${vm.status.ssid} (${sc.lastScan ?: ""})")
                                sc.devices.forEach {
                                    appendLine("${it.ip}  ${it.title}  ${it.mac ?: ""}  [${it.kind}]")
                                }
                            }
                            val send = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, text)
                            }
                            ctx.startActivity(Intent.createChooser(send, "Bagikan daftar perangkat"))
                        }) { Text("Bagikan") }
                    }
                }
                sc.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        }
        items(sc.devices, key = { it.ip }) { d -> DeviceCard(d) }
        item {
            Text(
                "Catatan: Android 10 ke atas membatasi pembacaan alamat MAC, jadi kolom MAC bisa kosong. " +
                    "Jenis perangkat ditebak dari port yang terbuka.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 16.dp),
            )
        }
    }
}

@Composable
private fun DeviceCard(d: Device) {
    val highlight = d.isSelf || d.isGateway
    Card(
        Modifier.fillMaxWidth(),
        colors = if (highlight) CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
        else CardDefaults.cardColors(),
    ) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(d.icon, fontSize = 30.sp)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(d.ip, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(d.title, style = MaterialTheme.typography.bodyMedium)
                if (d.hostname != null) {
                    Text(d.kind, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                d.mac?.let { Text("MAC: $it", style = MaterialTheme.typography.bodySmall) }
                if (d.openPorts.isNotEmpty()) {
                    Text(
                        "Port terbuka: ${d.openPorts.joinToString(", ")}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            d.latencyMs?.let { Text("$it ms", style = MaterialTheme.typography.labelLarge) }
        }
    }
}
