package com.example.ui.screens.lab

import android.view.Choreographer
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.example.core.DataOrigin
import com.example.engine.HardwareTelemetrySnapshot
import com.example.ui.components.GlassCard
import com.example.ui.components.KeyValueRow
import com.example.ui.components.OriginBadge
import com.example.ui.theme.JetBrainsMonoFamily
import java.util.Locale

@Composable
fun PerformanceLabTool(
    telemetry: HardwareTelemetrySnapshot,
    baseline: HardwareTelemetrySnapshot?,
    onRefresh: () -> Unit,
    onSaveBaseline: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    var samplingActive by remember { mutableStateOf(false) }
    val frameTimesMs = remember { mutableStateListOf<Float>() }

    DisposableEffect(samplingActive) {
        if (!samplingActive) return@DisposableEffect onDispose {}
        val choreo = Choreographer.getInstance()
        var lastNs = 0L
        val callback = object : Choreographer.FrameCallback {
            override fun doFrame(frameTimeNanos: Long) {
                if (lastNs != 0L) {
                    val dtMs = (frameTimeNanos - lastNs) / 1_000_000f
                    if (dtMs in 0.5f..250f) {
                        frameTimesMs.add(dtMs)
                        if (frameTimesMs.size > 60) frameTimesMs.removeAt(0)
                    }
                }
                lastNs = frameTimeNanos
                if (samplingActive) choreo.postFrameCallback(this)
            }
        }
        choreo.postFrameCallback(callback)
        onDispose { choreo.removeFrameCallback(callback) }
    }

    val avgFrameMs = if (frameTimesMs.isNotEmpty()) frameTimesMs.average().toFloat() else 0f
    val localFps = if (avgFrameMs > 0f) (1000f / avgFrameMs) else 0f
    val lineColor = MaterialTheme.colorScheme.secondary
    val refLineColor = MaterialTheme.colorScheme.outline

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Voltar ao Laboratório")
            }
            Column(modifier = Modifier.weight(1f)) {
                Text("Performance Lab", style = MaterialTheme.typography.titleLarge)
                Text("Somente sensores e métricas reais do Android", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                GlassCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Telemetria real do sistema", style = MaterialTheme.typography.titleMedium)
                        OriginBadge(origin = DataOrigin.REAL)
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    KeyValueRow("SoC / Board", "${telemetry.socLabel} (${telemetry.cpuCores} núcleos)")
                    KeyValueRow("GPU", telemetry.gpuLabel)
                    KeyValueRow("RAM livre / total", "${telemetry.availRamMb} / ${telemetry.totalRamMb} MB", monoValue = true)
                    KeyValueRow("LowMemory flag", telemetry.isLowMemory.toString())
                    KeyValueRow("Resolução", "${telemetry.resolutionPx} @ ${telemetry.activeRefreshHz.toInt()}Hz", monoValue = true)
                    KeyValueRow("Bateria", telemetry.batteryPercent?.let { "$it%" } ?: "Indisponível")
                    KeyValueRow("Temp. bateria", telemetry.batteryTempC?.let { "%.1f °C".format(Locale.US, it) } ?: "Indisponível", monoValue = true)
                    KeyValueRow("Tensão bateria", telemetry.batteryVoltageMv?.let { "$it mV" } ?: "Indisponível", monoValue = true)
                    KeyValueRow("Status térmico", telemetry.thermalStatusLabel)
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = onRefresh, modifier = Modifier.weight(1f)) { Text("Atualizar") }
                        OutlinedButton(onClick = onSaveBaseline, modifier = Modifier.weight(1f)) { Text("Salvar Baseline") }
                    }
                }
            }

            if (baseline != null) {
                item {
                    val ramDelta = telemetry.availRamMb - baseline.availRamMb
                    GlassCard {
                        Text("Comparativo Antes × Agora", style = MaterialTheme.typography.titleMedium)
                        KeyValueRow("RAM livre (Δ)", "${if (ramDelta >= 0) "+" else ""}$ramDelta MB", monoValue = true)
                        KeyValueRow("Temp. bateria", "${baseline.batteryTempC ?: "N/D"}°C → ${telemetry.batteryTempC ?: "N/D"}°C", monoValue = true)
                        KeyValueRow("Térmico", "${baseline.thermalStatusLabel} → ${telemetry.thermalStatusLabel}")
                    }
                }
            }

            item {
                GlassCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Frame pacing local (Choreographer)", style = MaterialTheme.typography.titleMedium)
                            Text("Mede quadros desta interface, não de jogos em 2º plano.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        OriginBadge(origin = DataOrigin.REAL)
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        Column {
                            Text("Frame time médio", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                if (avgFrameMs > 0f) String.format(Locale.US, "%.1f ms", avgFrameMs) else "—",
                                style = MaterialTheme.typography.titleLarge,
                                fontFamily = JetBrainsMonoFamily
                            )
                        }
                        Column {
                            Text("Taxa da UI local", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                if (localFps > 0f) String.format(Locale.US, "%.0f FPS", localFps) else "—",
                                style = MaterialTheme.typography.titleLarge,
                                fontFamily = JetBrainsMonoFamily
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(108.dp)
                    ) {
                        val h = size.height
                        val w = size.width
                        // 16.6ms (60 FPS) reference line
                        val y60 = (h - (16.6f / 50f) * h).coerceIn(4f, h - 4f)
                        drawLine(
                            color = refLineColor,
                            start = Offset(0f, y60),
                            end = Offset(w, y60),
                            strokeWidth = 1.5f
                        )
                        if (frameTimesMs.size > 1) {
                            val path = Path()
                            val stepX = w / (frameTimesMs.size - 1).coerceAtLeast(1)
                            frameTimesMs.forEachIndexed { idx, ms ->
                                val x = idx * stepX
                                val y = (h - (ms.coerceAtMost(50f) / 50f) * h).coerceIn(4f, h - 4f)
                                if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                            }
                            drawPath(
                                path = path,
                                color = lineColor,
                                style = Stroke(width = 3.5f, cap = StrokeCap.Round)
                            )
                        } else {
                            drawLine(
                                color = Color.Gray.copy(alpha = 0.25f),
                                start = Offset(0f, h / 2f),
                                end = Offset(w, h / 2f),
                                strokeWidth = 2f
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Button(
                        onClick = {
                            if (!samplingActive) frameTimesMs.clear()
                            samplingActive = !samplingActive
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(if (samplingActive) "Parar amostragem local" else "Iniciar amostragem real (Choreographer)")
                    }
                }
            }

            item {
                GlassCard {
                    Text("Limitações de medição registradas", style = MaterialTheme.typography.titleSmall)
                    Spacer(modifier = Modifier.height(4.dp))
                    telemetry.limitations.forEach { lim ->
                        Text("• $lim", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}
