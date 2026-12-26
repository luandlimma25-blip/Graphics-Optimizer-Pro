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
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.engine.ShizukuState
import com.example.engine.ShizukuStatusSnapshot
import com.example.ui.components.GlassCard
import com.example.ui.components.KeyValueRow
import com.example.ui.components.MonoCodeBlock
import com.example.ui.components.StatusTag
import com.example.ui.theme.LocalGameForgeColors

@Composable
fun ShizukuTool(
    status: ShizukuStatusSnapshot,
    onRefresh: () -> Unit,
    onRequestPermission: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val sem = LocalGameForgeColors.current
    val isConnected = status.state == ShizukuState.CONNECTED_SHELL ||
        status.state == ShizukuState.CONNECTED_ROOT ||
        status.state == ShizukuState.CONNECTED_OTHER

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
                Text("Shizuku Engine", style = MaterialTheme.typography.titleLarge)
                Text("API oficial rikka.shizuku (UID 2000 ≠ root)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                            Icon(
                                Icons.Filled.Security,
                                contentDescription = null,
                                tint = if (isConnected) sem.confirmed else sem.unavailable
                            )
                            Text("Estado do serviço", style = MaterialTheme.typography.titleMedium)
                        }
                        StatusTag(
                            text = status.state.labelPt,
                            fg = if (isConnected) sem.confirmed else sem.unavailable,
                            bg = if (isConnected) sem.confirmedBg else sem.unavailableBg
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(status.statusText, style = MaterialTheme.typography.bodySmall)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        "Orientação: ${status.recoveryHint}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    status.lastError?.let { err ->
                        Spacer(modifier = Modifier.height(6.dp))
                        Text("Último erro: $err", style = MaterialTheme.typography.labelSmall, color = sem.error)
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    KeyValueRow("App Shizuku instalado", if (status.isPackageInstalled) "Sim" else "Não")
                    KeyValueRow("Binder ativo", if (status.isBinderRunning) "Sim" else "Não")
                    KeyValueRow("Permissão concedida", if (status.hasPermission) "Sim" else "Não")
                    KeyValueRow("Modo / UID", status.modeLabel, monoValue = true)
                    status.shizukuVersion?.let { KeyValueRow("Versão API Shizuku", "v$it") }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = onRequestPermission,
                            enabled = status.state == ShizukuState.PERMISSION_REQUIRED || status.state == ShizukuState.PERMISSION_DENIED,
                            modifier = Modifier.weight(1f).testTag("shizuku_request_permission")
                        ) {
                            Text("Solicitar permissão")
                        }
                        OutlinedButton(
                            onClick = onRefresh,
                            modifier = Modifier.weight(1f).testTag("shizuku_refresh")
                        ) {
                            Text("Verificar novamente")
                        }
                    }
                }
            }

            item { Text("Matriz real de capacidades", style = MaterialTheme.typography.titleMedium) }
            items(status.capabilities) { cap ->
                GlassCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(cap.name, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                        StatusTag(
                            text = if (cap.available) "Disponível" else "Limitado",
                            fg = if (cap.available) sem.confirmed else sem.unavailable,
                            bg = if (cap.available) sem.confirmedBg else sem.unavailableBg
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(cap.reason, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            if (status.logs.isNotEmpty()) {
                item {
                    Text("Log de operações", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(6.dp))
                    MonoCodeBlock(text = status.logs.joinToString("\n"))
                }
            }
        }
    }
}
