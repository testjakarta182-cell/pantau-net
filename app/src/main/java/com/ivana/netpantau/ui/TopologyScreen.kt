package com.ivana.netpantau.ui

import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ivana.netpantau.Device
import com.ivana.netpantau.NetStatus
import com.ivana.netpantau.NetViewModel
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

private data class TopoNode(
    val id: String,
    val icon: String,
    val label: String,
    val sub: String,
    val pos: Offset,
    val color: Color,
    val parentId: String?,
    val device: Device?,
)

private val C_INTERNET = Color(0xFF1E88E5)
private val C_ROUTER = Color(0xFFFB8C00)
private val C_SELF = Color(0xFF43A047)
private val C_DEVICE = Color(0xFF8E7CC3)

private fun shorten(s: String, n: Int = 16) = if (s.length > n) s.take(n - 1) + "…" else s

private fun buildLayout(devices: List<Device>, st: NetStatus, w: Float, h: Float): List<TopoNode> {
    val cx = w / 2f
    val routerPos = Offset(cx, h * 0.40f)
    val internetPos = Offset(cx, max(80f, routerPos.y - 230f))
    val gwIp = if (st.gateway != "-") st.gateway else "?"
    val gwDevice = devices.firstOrNull { it.isGateway }

    val nodes = mutableListOf(
        TopoNode("internet", "🌐", "Internet", st.publicIp, internetPos, C_INTERNET, null, null),
        TopoNode(
            "router", "📡",
            if (st.isWifi) shorten(st.ssid) else "Router",
            gwIp, routerPos, C_ROUTER, "internet", gwDevice,
        ),
    )

    val others = devices.filter { !it.isGateway }
    val n = others.size
    val baseR = min(w, h) * 0.36f
    others.forEachIndexed { i, d ->
        // sebar perangkat melingkari router, sisakan celah di atas untuk jalur internet
        val deg = if (n == 1) 180.0 else 35.0 + i * (290.0 / (n - 1))
        val rad = deg * PI / 180.0
        val r = if (n > 18 && i % 2 == 1) baseR * 1.45f else baseR
        val pos = Offset(
            routerPos.x + (r * sin(rad)).toFloat(),
            routerPos.y - (r * cos(rad)).toFloat(),
        )
        nodes += TopoNode(
            d.ip, d.icon, shorten(d.title), d.ip, pos,
            if (d.isSelf) C_SELF else C_DEVICE, "router", d,
        )
    }
    return nodes
}

@Composable
fun TopologyScreen(vm: NetViewModel, onGoScan: () -> Unit) {
    val devices = vm.scan.devices
    val st = vm.status

    if (devices.isEmpty()) {
        Column(
            Modifier.fillMaxSize().padding(32.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("Belum ada data perangkat", style = MaterialTheme.typography.titleMedium)
            Text(
                "Pindai jaringan dulu supaya topologi bisa digambar.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 12.dp),
            )
            Button(onClick = { onGoScan(); vm.startScan() }) { Text("Pindai Sekarang") }
        }
        return
    }

    var zoomLevel by remember { mutableFloatStateOf(1f) }
    var panOffset by remember { mutableStateOf(Offset.Zero) }
    var selected by remember { mutableStateOf<TopoNode?>(null) }
    val textColor = MaterialTheme.colorScheme.onSurface.toArgb()
    val subColor = MaterialTheme.colorScheme.onSurfaceVariant.toArgb()
    val lineColor = MaterialTheme.colorScheme.outline

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val w = constraints.maxWidth.toFloat()
        val h = constraints.maxHeight.toFloat()
        val nodes = remember(devices, st.gateway, st.ssid, st.publicIp, w, h) { buildLayout(devices, st, w, h) }
        val byId = remember(nodes) { nodes.associateBy { it.id } }

        val labelPaint = remember { Paint().apply { isAntiAlias = true; textAlign = Paint.Align.CENTER } }
        val iconPaint = remember { Paint().apply { isAntiAlias = true; textAlign = Paint.Align.CENTER } }

        Canvas(
            Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        zoomLevel = (zoomLevel * zoom).coerceIn(0.4f, 4f)
                        panOffset += pan
                    }
                }
                .pointerInput(nodes) {
                    detectTapGestures { p ->
                        val world = (p - panOffset) / zoomLevel
                        selected = nodes
                            .minByOrNull { (it.pos - world).getDistance() }
                            ?.takeIf { (it.pos - world).getDistance() < 70f }
                    }
                }
        ) {
            val nodeR = 38f
            withTransform({
                translate(panOffset.x, panOffset.y)
                scale(zoomLevel, zoomLevel, pivot = Offset.Zero)
            }) {
                // garis penghubung
                nodes.forEach { node ->
                    val parent = node.parentId?.let { byId[it] } ?: return@forEach
                    val isUplink = node.id == "router"
                    drawLine(
                        color = when {
                            isUplink -> C_INTERNET
                            node.device?.isSelf == true -> C_SELF
                            else -> lineColor
                        },
                        start = parent.pos, end = node.pos,
                        strokeWidth = if (isUplink) 7f else 3.5f,
                        pathEffect = if (isUplink) PathEffect.dashPathEffect(floatArrayOf(18f, 12f)) else null,
                    )
                }
                // node
                nodes.forEach { node ->
                    val isSel = selected?.id == node.id
                    drawCircle(node.color.copy(alpha = 0.18f), radius = nodeR + 10f, center = node.pos)
                    drawCircle(node.color, radius = nodeR, center = node.pos)
                    if (isSel) drawCircle(Color.White, radius = nodeR + 4f, center = node.pos, style = Stroke(4f))

                    val nc = drawContext.canvas.nativeCanvas
                    iconPaint.textSize = 36f
                    nc.drawText(node.icon, node.pos.x, node.pos.y + 13f, iconPaint)
                    labelPaint.textSize = 28f
                    labelPaint.color = textColor
                    labelPaint.isFakeBoldText = true
                    nc.drawText(node.label, node.pos.x, node.pos.y + nodeR + 36f, labelPaint)
                    labelPaint.textSize = 23f
                    labelPaint.color = subColor
                    labelPaint.isFakeBoldText = false
                    nc.drawText(node.sub, node.pos.x, node.pos.y + nodeR + 64f, labelPaint)
                }
            }
        }

        // Keterangan & tombol reset
        Row(
            Modifier.fillMaxWidth().padding(8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "${devices.size} perangkat • cubit untuk zoom, ketuk node untuk detail",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = { zoomLevel = 1f; panOffset = Offset.Zero }) { Text("Reset") }
        }

        selected?.let { node ->
            Card(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(12.dp)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("${node.icon}  ${node.label}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    when (node.id) {
                        "internet" -> {
                            InfoRow("IP publik", st.publicIp)
                            InfoRow("Jenis koneksi", st.type)
                        }
                        "router" -> {
                            InfoRow("IP gateway", st.gateway)
                            if (st.isWifi) {
                                InfoRow("SSID", st.ssid)
                                InfoRow("BSSID", st.bssid)
                                InfoRow("Frekuensi", st.band)
                            }
                            node.device?.openPorts?.takeIf { it.isNotEmpty() }?.let {
                                InfoRow("Port terbuka", it.joinToString(", "))
                            }
                        }
                        else -> node.device?.let { d ->
                            InfoRow("IP", d.ip)
                            InfoRow("Jenis", d.kind)
                            d.hostname?.let { InfoRow("Hostname", it) }
                            InfoRow("MAC", d.mac ?: "tidak tersedia")
                            InfoRow("Latensi", d.latencyMs?.let { "$it ms" } ?: "-")
                            if (d.openPorts.isNotEmpty()) InfoRow("Port terbuka", d.openPorts.joinToString(", "))
                        }
                    }
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                        TextButton(onClick = { selected = null }) { Text("Tutup") }
                    }
                }
            }
        }
    }
}
