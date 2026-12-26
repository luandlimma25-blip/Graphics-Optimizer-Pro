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
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.data.local.AutomationStepEntity
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.GlassCard
import com.example.ui.components.StatusTag
import com.example.ui.theme.LocalGameForgeColors

@Composable
fun AutomationPipelineTool(
    steps: List<AutomationStepEntity>,
    isRunning: Boolean,
    progressNote: String?,
    onStart: () -> Unit,
    onCancel: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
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
                Text("Pipeline de Automação", style = MaterialTheme.typography.titleLarge)
                Text("Execução sequencial real com persistência no Room", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onStart, enabled = !isRunning, modifier = Modifier.weight(1f)) {
                        Text(if (isRunning) "Executando..." else "Iniciar investigação")
                    }
                    if (isRunning) {
                        OutlinedButton(onClick = onCancel, modifier = Modifier.weight(1f)) {
                            Text("Cancelar")
                        }
                    }
                }
                if (!progressNote.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(progressNote, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                }
            }

            if (steps.isEmpty()) {
                item {
                    EmptyStatePanel(
                        icon = Icons.Filled.PlayArrow,
                        title = "Nenhuma execução ativa",
                        description = "Inicie o pipeline para executar verificações reais em sequência: projeto, permissões/Shizuku, estrutura ZIP, engine, configs, telemetria e consenso Multi-IA."
                    )
                }
            } else {
                items(steps, key = { it.stepOrder }) { st ->
                    val (fg, bg) = when (st.status) {
                        "DONE" -> sem.confirmed to sem.confirmedBg
                        "RUNNING" -> sem.hypothesis to sem.hypothesisBg
                        "BLOCKED" -> sem.estimated to sem.estimatedBg
                        "FAILED" -> sem.error to sem.errorBg
                        else -> sem.unavailable to sem.unavailableBg
                    }
                    GlassCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("${st.stepOrder}. ${st.title}", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                            StatusTag(text = st.status, fg = fg, bg = bg)
                        }
                        if (st.detail.isNotBlank()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(st.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text("Origem: ${st.evidenceOrigin}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}
