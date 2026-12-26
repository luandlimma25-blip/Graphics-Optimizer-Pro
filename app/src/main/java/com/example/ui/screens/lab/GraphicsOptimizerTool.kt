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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.HashUtils
import com.example.core.HonestMessages
import com.example.engine.ConfigParserAndOptimizer
import com.example.engine.GraphicsProfile
import com.example.engine.ParsedConfigDocument
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.EvidenceBadge
import com.example.ui.components.GlassCard
import com.example.ui.components.KeyValueRow
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalGameForgeColors

@Composable
fun GraphicsOptimizerTool(
    doc: ParsedConfigDocument?,
    selectedProfile: GraphicsProfile,
    hasPatchedOutput: Boolean,
    onImportConfig: () -> Unit,
    onSelectProfile: (GraphicsProfile) -> Unit,
    onUpdateParam: (String, String) -> Unit,
    onApplyWithBackup: () -> Unit,
    onExportConfig: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val diffs = doc?.let { ConfigParserAndOptimizer.computeDiff(it) }.orEmpty()
    var showApplyApproval by remember { mutableStateOf(false) }

    if (showApplyApproval && doc != null) {
        AlertDialog(
            onDismissRequest = { showApplyApproval = false },
            title = { Text("Confirmar backup e patch") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        "Será criado um backup verificado com SHA-256 de \"${doc.fileName}\" antes de gerar a versão modificada com ${diffs.size} alteração(ões).",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        "O arquivo original do jogo não será sobrescrito automaticamente; a exportação é feita manualmente via SAF.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    diffs.take(6).forEach { d ->
                        Text(
                            text = "L${d.lineNumber} ${d.key}: ${d.before} → ${d.after}",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = JetBrainsMonoFamily
                        )
                    }
                    if (diffs.size > 6) {
                        Text(
                            text = "... e mais ${diffs.size - 6} alteração(ões).",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showApplyApproval = false
                        onApplyWithBackup()
                    },
                    modifier = Modifier.testTag("optimizer_confirm_patch_button")
                ) {
                    Text("Aprovar e gerar")
                }
            },
            dismissButton = {
                TextButton(onClick = { showApplyApproval = false }) {
                    Text("Cancelar")
                }
            }
        )
    }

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
                Text("Graphics Optimizer", style = MaterialTheme.typography.titleLarge)
                Text("Somente parâmetros reais detectados no arquivo", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Button(
                    onClick = onImportConfig,
                    modifier = Modifier.fillMaxWidth().testTag("optimizer_import_config")
                ) {
                    Icon(Icons.Filled.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Importar INI / JSON / XML real")
                }
            }

            if (doc == null) {
                item {
                    EmptyStatePanel(
                        icon = Icons.Filled.Tune,
                        title = "Nenhum arquivo de configuração",
                        description = "Importe GameUserSettings.ini, Engine.ini, Scalability.ini ou um JSON/XML real. O otimizador nunca inventa chaves nem promete ganhos de FPS não medidos."
                    )
                }
            } else {
                item {
                    val sem = LocalGameForgeColors.current
                    val patchedPreview = if (diffs.isNotEmpty()) ConfigParserAndOptimizer.renderPatchedContent(doc) else doc.rawContent
                    val patchedValidation = ConfigParserAndOptimizer.validateSyntax(doc.format, patchedPreview)
                    GlassCard {
                        Text(doc.fileName, style = MaterialTheme.typography.titleMedium)
                        KeyValueRow("Formato", doc.format)
                        KeyValueRow("Engine detectada", doc.engineHint.labelPt)
                        Text(doc.engineEvidence, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(modifier = Modifier.height(4.dp))
                        KeyValueRow("Chaves reais", "${doc.parameters.size} detectada(s)")
                        KeyValueRow("Sintaxe original", doc.syntaxValidation.summary)
                        if (diffs.isNotEmpty()) {
                            KeyValueRow("Sintaxe pós-patch", patchedValidation.summary)
                        }
                        KeyValueRow("SHA-256 original", HashUtils.shortHash(doc.sha256), monoValue = true)
                        if (!patchedValidation.isValid) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                "Patch bloqueado: ${patchedValidation.errors.joinToString("; ")}",
                                style = MaterialTheme.typography.labelSmall,
                                color = sem.error
                            )
                        }
                        doc.parseWarnings.forEach { w ->
                            Spacer(modifier = Modifier.height(2.dp))
                            Text("Aviso: $w", style = MaterialTheme.typography.labelSmall, color = sem.estimated)
                        }
                    }
                }

                item {
                    Text("Perfis de ajuste conservador", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(6.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(GraphicsProfile.entries) { profile ->
                            FilterChip(
                                selected = selectedProfile == profile,
                                onClick = { onSelectProfile(profile) },
                                label = { Text(profile.labelPt) }
                            )
                        }
                    }
                }

                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val canPatch = diffs.isNotEmpty() &&
                            ConfigParserAndOptimizer.validateSyntax(
                                doc.format,
                                ConfigParserAndOptimizer.renderPatchedContent(doc)
                            ).isValid
                        Button(
                            onClick = { showApplyApproval = true },
                            enabled = canPatch,
                            modifier = Modifier.weight(1f).testTag("optimizer_apply_backup")
                        ) {
                            Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Backup + Patch (${diffs.size})")
                        }
                        OutlinedButton(
                            onClick = onExportConfig,
                            enabled = hasPatchedOutput || diffs.isEmpty(),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Exportar SAF")
                        }
                    }
                }

                if (diffs.isNotEmpty()) {
                    item {
                        GlassCard(containerColor = LocalGameForgeColors.current.hypothesisBg) {
                            Text("Alterações propostas (${diffs.size})", style = MaterialTheme.typography.titleSmall)
                            diffs.take(12).forEach { d ->
                                Text(
                                    text = "L${d.lineNumber} ${d.key}: ${d.before} → ${d.after}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = JetBrainsMonoFamily
                                )
                            }
                        }
                    }
                }

                item { Text("Parâmetros encontrados no arquivo", style = MaterialTheme.typography.titleMedium) }
                items(doc.parameters, key = { it.id }) { p ->
                    GlassCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(p.key, style = MaterialTheme.typography.titleSmall, fontFamily = JetBrainsMonoFamily)
                                Text("[${p.section}] · ${p.category.labelPt}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            EvidenceBadge(level = p.evidenceLevel)
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Original: ${p.originalValue}", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(0.42f))
                            OutlinedTextField(
                                value = p.proposedValue,
                                onValueChange = { onUpdateParam(p.id, it) },
                                label = { Text("Proposto") },
                                singleLine = true,
                                modifier = Modifier.weight(0.58f)
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text("Confiança: ${p.confidence.labelPt}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                        Text("Risco: ${p.riskLevel} · ${p.reason}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }

                if (doc.missingStandardCategories.isNotEmpty()) {
                    item {
                        GlassCard {
                            Text("Categorias não presentes neste arquivo", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "${HonestMessages.PARAM_NOT_FOUND}\n" + doc.missingStandardCategories.joinToString(", ") { it.labelPt },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}
