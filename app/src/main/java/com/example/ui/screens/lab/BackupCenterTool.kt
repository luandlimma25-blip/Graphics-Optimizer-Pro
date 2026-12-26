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
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.core.HashUtils
import com.example.data.local.BackupRecordEntity
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.GlassCard
import com.example.ui.components.KeyValueRow
import com.example.ui.components.StatusTag
import com.example.ui.theme.LocalGameForgeColors

@Composable
fun BackupCenterTool(
    backups: List<BackupRecordEntity>,
    integrityMap: Map<Long, Boolean>,
    onVerify: (BackupRecordEntity) -> Unit,
    onRestore: (BackupRecordEntity) -> Unit,
    onDelete: (BackupRecordEntity) -> Unit,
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
                Text("Backup & Restauração", style = MaterialTheme.typography.titleLarge)
                Text("Cópias automáticas verificáveis com SHA-256", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (backups.isEmpty()) {
                item {
                    EmptyStatePanel(
                        icon = Icons.Filled.Backup,
                        title = "Nenhum backup registrado",
                        description = "Sempre que você importar uma configuração ou assinar um APK, uma cópia de segurança SHA-256 será armazenada automaticamente aqui."
                    )
                }
            } else {
                items(backups, key = { it.id }) { rec ->
                    val status = integrityMap[rec.id]
                    GlassCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(rec.originalFileName, style = MaterialTheme.typography.titleMedium)
                                Text(rec.operationType, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                            }
                            if (status != null) {
                                StatusTag(
                                    text = if (status) "SHA OK" else "Corrompido",
                                    fg = if (status) sem.confirmed else sem.error,
                                    bg = if (status) sem.confirmedBg else sem.errorBg
                                )
                            }
                            IconButton(onClick = { onDelete(rec) }) {
                                Icon(Icons.Filled.Delete, contentDescription = "Excluir backup")
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        KeyValueRow("Tamanho", HashUtils.formatBytes(rec.sizeBytes))
                        KeyValueRow("SHA-256 original", HashUtils.shortHash(rec.sha256Original), monoValue = true)
                        rec.sha256Modified?.let {
                            KeyValueRow("SHA-256 patch", HashUtils.shortHash(it), monoValue = true)
                        }
                        Text(rec.notes, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { onVerify(rec) }, modifier = Modifier.weight(1f)) {
                                Text("Verificar SHA")
                            }
                            if (!rec.originalFileName.lowercase().endsWith(".apk")) {
                                OutlinedButton(onClick = { onRestore(rec) }, modifier = Modifier.weight(1f)) {
                                    Text("Restaurar no Opt.")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
