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
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.core.DataOrigin
import com.example.core.HonestMessages
import com.example.engine.HardwareTelemetrySnapshot
import com.example.engine.ParsedConfigDocument
import com.example.ui.components.GlassCard
import com.example.ui.components.KeyValueRow
import com.example.ui.components.OriginBadge
import com.example.ui.components.StatusTag
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalGameForgeColors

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
                Text("Configurado vs suportado pela tela vs medido", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Speed, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                            Text("Taxas de atualização do display", style = MaterialTheme.typography.titleMedium)
                        }
                        OriginBadge(origin = DataOrigin.REAL)
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    KeyValueRow("Taxa ativa agora", "${telemetry.activeRefreshHz.toInt()} Hz", monoValue = true)
                    KeyValueRow("Modos suportados", telemetry.supportedRefreshHz.joinToString(" · ") { "${it}Hz" }.ifBlank { "Indisponível" }, monoValue = true)
                    KeyValueRow("Status térmico Android", telemetry.thermalStatusLabel)
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(onClick = onRefreshTelemetry, modifier = Modifier.fillMaxWidth()) {
                        Text("Atualizar leitura do display")
                    }
                }
            }

            item {
                Text("Compatibilidade de metas (hardware de tela)", style = MaterialTheme.typography.titleMedium)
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
                        text = "FPS medido em jogo: indisponível sem telemetria autorizada em execução. Não declaramos desbloqueio apenas por editar texto.",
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
                            KeyValueRow("${k.section}.${k.key}", "${k.originalValue} → ${k.proposedValue}", monoValue = true)
                        }
                    }
                }
            }
        }
    }
}
