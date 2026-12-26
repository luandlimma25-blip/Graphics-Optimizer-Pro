package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.DataObject
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.DataOrigin
import com.example.core.EvidenceLevel
import com.example.core.HashUtils
import com.example.core.HonestMessages
import com.example.data.local.AiQueryHistoryEntity
import com.example.data.local.AnalysisReportEntity
import com.example.data.local.BackupRecordEntity
import com.example.data.local.GameProjectEntity
import com.example.engine.ScannedAppInfo
import com.example.ui.components.EvidenceBadge
import com.example.ui.components.GlassCard
import com.example.ui.components.KeyValueRow
import com.example.ui.components.OriginBadge
import com.example.ui.components.StatusTag
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalGameForgeColors

@Composable
fun GameDetailScreen(
    project: GameProjectEntity,
    scannedInfo: ScannedAppInfo?,
    reports: List<AnalysisReportEntity>,
    backups: List<BackupRecordEntity>,
    aiSuggestions: List<AiQueryHistoryEntity>,
    isBusy: Boolean,
    onReanalyze: () -> Unit,
    onOpenExplorer: () -> Unit,
    onOpenConfigCandidate: (String) -> Unit,
    onAskAi: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    val sem = LocalGameForgeColors.current
    val engineLevel = runCatching { EvidenceLevel.valueOf(project.engineConfidence) }
        .getOrDefault(EvidenceLevel.UNCONFIRMED)
    val candidates = project.configCandidatesJoined.lines().filter { it.isNotBlank() }
    val graphicsHints = project.graphicsIndicatorsSummary.lines().filter { it.isNotBlank() }

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("game_detail_back")) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Voltar para Jogos")
            }
            Text(
                text = project.displayName,
                style = MaterialTheme.typography.titleLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = onReanalyze,
                enabled = !isBusy,
                modifier = Modifier.testTag("game_detail_reanalyze")
            ) {
                if (isBusy) CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                else Icon(Icons.Filled.Refresh, contentDescription = "Reanalisar jogo")
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Identity Header
            item {
                GlassCard {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (scannedInfo?.iconBitmap != null) {
                            Image(
                                bitmap = scannedInfo.iconBitmap.asImageBitmap(),
                                contentDescription = project.displayName,
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(RoundedCornerShape(14.dp))
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Filled.SportsEsports, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(28.dp))
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(project.displayName, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(project.packageName, style = MaterialTheme.typography.labelSmall, fontFamily = JetBrainsMonoFamily, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Spacer(modifier = Modifier.height(4.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                EvidenceBadge(level = engineLevel)
                                OriginBadge(origin = if (project.isApkReadable) DataOrigin.REAL else DataOrigin.UNAVAILABLE)
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = onAskAi,
                            modifier = Modifier.weight(1f).testTag("game_detail_ask_ai")
                        ) {
                            Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Analisar com IA")
                        }
                        OutlinedButton(
                            onClick = onOpenExplorer,
                            modifier = Modifier.weight(1f).testTag("game_detail_open_explorer")
                        ) {
                            Icon(Icons.Filled.DataObject, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Explorer")
                        }
                    }
                }
            }

            // Expandable: Engine & Evidence
            item {
                ExpandableTechSection(
                    title = "Engine detectada: ${project.detectedEngine}",
                    subtitle = engineLevel.labelPt,
                    initiallyExpanded = true
                ) {
                    Text(project.engineEvidenceSummary, style = MaterialTheme.typography.bodySmall)
                    Spacer(modifier = Modifier.height(6.dp))
                    KeyValueRow("Origem", if (project.sourceType == "INSTALLED") "Instalado no dispositivo" else "Importado via SAF")
                    KeyValueRow("ABI principal", project.primaryAbi, monoValue = true)
                    KeyValueRow("SHA-256 APK base", HashUtils.shortHash(project.lastSha256), monoValue = true)
                }
            }

            // Expandable: Technical info & signature
            item {
                ExpandableTechSection(
                    title = "Informações técnicas e assinatura",
                    subtitle = "v${project.versionName} (${project.versionCode}) · API ${project.minSdk ?: "?"}→${project.targetSdk ?: "?"}"
                ) {
                    KeyValueRow("Versão", "${project.versionName} (${project.versionCode})")
                    KeyValueRow("Android min / target", "${project.minSdk ?: "N/D"} / ${project.targetSdk ?: "N/D"}")
                    KeyValueRow("Split APKs", "${project.splitApkCount} arquivo(s)")
                    KeyValueRow("Certificado SHA-256", HashUtils.shortHash(project.signatureSha256), monoValue = true)
                    if (project.signatureSubject.isNotBlank()) {
                        KeyValueRow("Assinante", project.signatureSubject)
                    }
                    KeyValueRow("APK base", project.baseApkPath.ifBlank { "Indisponível" }, monoValue = true)
                }
            }

            // Expandable: Accessible files & restrictions
            item {
                ExpandableTechSection(
                    title = "Arquivos acessíveis e restrições",
                    subtitle = if (scannedInfo != null) "${scannedInfo.accessChecks.count { it.accessible }}/${scannedInfo.accessChecks.size} áreas acessíveis" else "Diagnóstico salvo"
                ) {
                    if (scannedInfo != null) {
                        scannedInfo.accessChecks.forEach { chk ->
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(chk.label, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                                StatusTag(
                                    text = if (chk.accessible) "Acessível" else "Restrito",
                                    fg = if (chk.accessible) sem.confirmed else sem.unavailable,
                                    bg = if (chk.accessible) sem.confirmedBg else sem.unavailableBg
                                )
                            }
                            Text(chk.path, style = MaterialTheme.typography.labelSmall, fontFamily = JetBrainsMonoFamily, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("Motivo: ${chk.restrictionReason}", style = MaterialTheme.typography.bodySmall)
                            if (!chk.accessible) {
                                Text("Alternativa: ${chk.alternative}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                        }
                    } else {
                        Text(
                            "APK base legível: ${project.isApkReadable} · OBB acessível: ${project.obbAccessible}. Reanalise o pacote para atualizar a matriz de permissões.",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }

            // Expandable: Graphics configs & candidates
            item {
                ExpandableTechSection(
                    title = "Configurações gráficas identificadas (${candidates.size})",
                    subtitle = "${graphicsHints.size} indicador(es) gráfico(s) encontrado(s)"
                ) {
                    if (candidates.isEmpty()) {
                        Text(
                            "${HonestMessages.PARAM_NOT_FOUND} Nenhum arquivo .ini/.json/.xml acessível foi localizado dentro dos APKs analisados. Configurações podem estar em Android/data (bloqueado) ou compiladas/remotas.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        candidates.take(15).forEach { cand ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Filled.FolderOpen, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(cand, style = MaterialTheme.typography.labelSmall, fontFamily = JetBrainsMonoFamily, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                OutlinedButton(onClick = { onOpenConfigCandidate(cand) }) {
                                    Icon(Icons.Filled.Tune, contentDescription = "Abrir no Optimizer", modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Abrir")
                                }
                            }
                        }
                    }
                    if (graphicsHints.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("Indicadores técnicos detectados:", style = MaterialTheme.typography.titleSmall)
                        graphicsHints.take(12).forEach { hint ->
                            Text("• $hint", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }

            // Expandable: Analysis history
            item {
                ExpandableTechSection(
                    title = "Histórico de análises (${reports.size})",
                    subtitle = "Evidências persistidas no Room"
                ) {
                    if (reports.isEmpty()) {
                        Text("Nenhuma análise vinculada ainda.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        reports.take(10).forEach { r ->
                            Text("${r.toolName} · ${r.fileName}", style = MaterialTheme.typography.titleSmall)
                            Text(r.outcome, style = MaterialTheme.typography.bodySmall)
                            Text("SHA-256: ${HashUtils.shortHash(r.sha256)}", style = MaterialTheme.typography.labelSmall, fontFamily = JetBrainsMonoFamily, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(modifier = Modifier.height(6.dp))
                        }
                    }
                }
            }

            // Expandable: Modifications & backups
            item {
                ExpandableTechSection(
                    title = "Modificações e backups (${backups.size})",
                    subtitle = "Cópias verificáveis com SHA-256"
                ) {
                    if (backups.isEmpty()) {
                        Text("Nenhuma modificação ou backup registrado para este jogo.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        backups.take(10).forEach { b ->
                            Text("${b.originalFileName} · ${b.operationType}", style = MaterialTheme.typography.titleSmall)
                            Text(b.notes, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("Orig: ${HashUtils.shortHash(b.sha256Original)}", style = MaterialTheme.typography.labelSmall, fontFamily = JetBrainsMonoFamily)
                            Spacer(modifier = Modifier.height(6.dp))
                        }
                    }
                }
            }

            // Expandable: AI Suggestions
            item {
                ExpandableTechSection(
                    title = "Sugestões e consultas da IA (${aiSuggestions.size})",
                    subtitle = "Classificadas como hipóteses até validação"
                ) {
                    if (aiSuggestions.isEmpty()) {
                        Text("Nenhuma consulta de IA vinculada a este jogo ainda.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        aiSuggestions.take(8).forEach { h ->
                            Text("${h.providerName} · ${h.modelName}", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.secondary)
                            Text(
                                h.errorMessage?.let { "Erro: $it" } ?: h.responseText.take(280),
                                style = MaterialTheme.typography.bodySmall
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun ExpandableTechSection(
    title: String,
    subtitle: String,
    initiallyExpanded: Boolean = false,
    content: @Composable () -> Unit
) {
    var expanded by remember { mutableStateOf(initiallyExpanded) }
    GlassCard {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { expanded = !expanded }
                .padding(vertical = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(
                imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                contentDescription = if (expanded) "Recolher" else "Expandir"
            )
        }
        AnimatedVisibility(visible = expanded) {
            Column(modifier = Modifier.padding(top = 10.dp)) {
                content()
            }
        }
    }
}
