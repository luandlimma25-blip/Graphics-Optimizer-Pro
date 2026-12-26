package com.example.ui.screens.lab

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.DataOrigin
import com.example.core.HonestMessages
import com.example.engine.HardwareTelemetrySnapshot
import com.example.engine.ParsedConfigDocument
import com.example.engine.UiChoreographerMonitor
import com.example.engine.UiFrameStats
import com.example.ui.components.GlassCard
import com.example.ui.components.KeyValueRow
import com.example.ui.components.OriginBadge
import com.example.ui.components.StatusTag
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalGameForgeColors
import java.util.Locale

@Composable
fun FpsLabTool(
    telemetry: HardwareTelemetrySnapshot,
    configDoc: ParsedConfigDocument?,
    onRefreshTelemetry: () -> Unit,
    onOpenOptimizer: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val targets = listOf(30, 45, 60, 90, 120)
    val maxHwHz = telemetry.supportedRefreshHz.maxOrNull() ?: telemetry.activeRefreshHz.toInt()
    val sem = LocalGameForgeColors.current

    var uiFrameStats by remember { mutableStateOf(UiFrameStats()) }
    val monitor = remember {
        UiChoreographerMonitor { stats -> uiFrameStats = stats }
    }
    DisposableEffect(Unit) {
        onDispose { monitor.stop() }
    }

    val configuredFpsSummary = configDoc?.detectedFpsKeys
        ?.firstOrNull()
        ?.let { "${it.key} = ${it.originalValue} (${configDoc.fileName})" }
        ?: "Não identificado (importe a config real)"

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
                Text("FPS Lab", style = MaterialTheme.typography.titleLarge)
                Text("Separação rigorosa: tela, config, UI e jogo", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Strict 6-metric separation card
            item {
                GlassCard {
                    Text("Quadro comparativo de FPS (sem misturar fontes)", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(8.dp))
                    KeyValueRow("1. FPS configurado no jogo", configuredFpsSummary)
                    KeyValueRow("2. FPS máx. anunciado pelo jogo", "Indisponível (sem fonte oficial verificada)")
                    KeyValueRow("3. Tela suportada (DisplayManager)", telemetry.supportedRefreshHz.joinToString(" · ") { "${it}Hz" }.ifBlank { "Indisponível" }, monoValue = true)
                    KeyValueRow("4. Taxa ativa agora (DisplayManager)", "${telemetry.activeRefreshHz.toInt()} Hz", monoValue = true)
                    KeyValueRow("5. FPS medido em jogo externo", "Indisponível sem root/telemetria autorizada")
                    KeyValueRow(
                        "6. FPS da UI deste app (Choreographer)",
                        uiFrameStats.uiFps?.let { String.format(Locale.US, "%.1f FPS (somente UI)", it) }
                            ?: if (uiFrameStats.isRunning) "Amostrando..." else "Parado",
                        monoValue = true
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(onClick = onRefreshTelemetry, modifier = Modifier.fillMaxWidth().testTag("fps_lab_refresh_display")) {
                        Text("Atualizar DisplayManager e térmica")
                    }
                }
            }

            // Live Choreographer monitor strictly labeled as UI-only
            item {
                GlassCard(containerColor = sem.hypothesisBg) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Speed, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                            Text("Monitor Choreographer (APENAS UI)", style = MaterialTheme.typography.titleMedium)
                        }
                        OriginBadge(origin = DataOrigin.INTERNAL_TEST)
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        uiFrameStats.scopeNote,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    KeyValueRow("FPS da interface", uiFrameStats.uiFps?.let { String.format(Locale.US, "%.1f", it) } ?: "—", monoValue = true)
                    KeyValueRow("Frame time médio", uiFrameStats.avgFrameTimeMs?.let { String.format(Locale.US, "%.2f ms", it) } ?: "—", monoValue = true)
                    KeyValueRow("Pico de frame", uiFrameStats.maxFrameTimeMs?.let { String.format(Locale.US, "%.2f ms", it) } ?: "—", monoValue = true)
                    KeyValueRow("Frames atrasados (>33,4 ms)", "${uiFrameStats.droppedFrames} / ${uiFrameStats.sampleCount}", monoValue = true)
                    Spacer(modifier = Modifier.height(8.dp))
                    Button(
                        onClick = {
                            if (uiFrameStats.isRunning) monitor.stop() else monitor.start()
                        },
                        modifier = Modifier.fillMaxWidth().testTag("fps_lab_toggle_choreographer")
                    ) {
                        Icon(
                            imageVector = if (uiFrameStats.isRunning) Icons.Filled.Stop else Icons.Filled.PlayArrow,
                            contentDescription = null
                        )
                        Text(if (uiFrameStats.isRunning) " Parar monitor de UI" else " Iniciar monitor de UI (Choreographer)")
                    }
                }
            }

            // Thermal & Hardware limitations card
            item {
                GlassCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Telemetria térmica e hardware", style = MaterialTheme.typography.titleMedium)
                        OriginBadge(origin = DataOrigin.REAL)
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    KeyValueRow("Status térmico Android", telemetry.thermalStatusLabel)
                    KeyValueRow("Temperatura da bateria", telemetry.batteryTempC?.let { "${it} °C (não é SoC/GPU)" } ?: "Indisponível", monoValue = true)
                    KeyValueRow("GPU reportada", telemetry.gpuLabel)
                    Spacer(modifier = Modifier.height(6.dp))
                    telemetry.limitations.forEach { lim ->
                        Text("• $lim", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            item {
                Text("Compatibilidade física da tela (não garante FPS do jogo)", style = MaterialTheme.typography.titleMedium)
            }
            items(targets) { fps ->
                val displaySupports = maxHwHz >= fps
                GlassCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("$fps FPS", style = MaterialTheme.typography.titleMedium, fontFamily = JetBrainsMonoFamily)
                        StatusTag(
                            text = if (displaySupports) "Tela suporta (${maxHwHz}Hz)" else "Acima da tela (${maxHwHz}Hz)",
                            fg = if (displaySupports) sem.confirmed else sem.unavailable,
                            bg = if (displaySupports) sem.confirmedBg else sem.unavailableBg
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = if (displaySupports) {
                            "O painel suporta até ${maxHwHz} Hz, mas isso NÃO confirma que o jogo libera $fps FPS."
                        } else {
                            "A taxa física máxima reportada pelo DisplayManager (${maxHwHz} Hz) está abaixo de $fps FPS."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            item {
                GlassCard {
                    Text("Chaves de FPS/VSync detectadas na config", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(6.dp))
                    if (configDoc == null || configDoc.detectedFpsKeys.isEmpty()) {
                        Text(
                            text = "${HonestMessages.PARAM_NOT_FOUND} Importe um INI/JSON/XML no Graphics Optimizer.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(onClick = onOpenOptimizer, modifier = Modifier.fillMaxWidth()) {
                            Text("Abrir Graphics Optimizer")
                        }
                    } else {
                        configDoc.detectedFpsKeys.forEach { k ->
                            KeyValueRow("${k.section}.${k.key}", "${k.originalValue} → ${k.proposedValue} (${k.confidence.labelPt})", monoValue = true)
                        }
                    }
                }
            }
        }
    }
}
