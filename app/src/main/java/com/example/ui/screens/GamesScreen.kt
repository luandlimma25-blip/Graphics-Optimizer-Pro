package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import com.example.data.local.GameProjectEntity
import com.example.engine.PackageScanReport
import com.example.engine.ScannedAppInfo
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.EvidenceBadge
import com.example.ui.components.GlassCard
import com.example.ui.components.KeyValueRow
import com.example.ui.components.OriginBadge
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusTag
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalGameForgeColors

@Composable
fun GamesScreen(
    projects: List<GameProjectEntity>,
    selectedProjectId: Long?,
    scannedApps: List<ScannedAppInfo>,
    scanReport: PackageScanReport?,
    isScanning: Boolean,
    scannerStatus: String,
    isBusy: Boolean,
    onScan: (Boolean) -> Unit,
    onImportArchiveOrConfig: () -> Unit,
    onAnalyzeScannedApp: (ScannedAppInfo) -> Unit,
    onOpenProjectDetail: (Long) -> Unit,
    onDeleteProject: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    var tab by remember { mutableStateOf(1) } // Start on Biblioteca instalada so auto-scan shows right away!
    var filterMode by remember { mutableStateOf(0) } // 0 Todos visíveis, 1 Apenas jogos, 2 APK legível
    var searchQuery by remember { mutableStateOf("") }

    val filteredScanned = remember(scannedApps, filterMode, searchQuery) {
        scannedApps.filter { app ->
            val matchesFilter = when (filterMode) {
                1 -> app.isCategoryGame
                2 -> app.isApkReadable
                else -> true
            }
            val q = searchQuery.trim().lowercase()
            val matchesSearch = q.isEmpty() ||
                app.displayName.lowercase().contains(q) ||
                app.packageName.lowercase().contains(q)
            matchesFilter && matchesSearch
        }
    }

    val filteredProjects = remember(projects, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) projects else projects.filter {
            it.displayName.lowercase().contains(q) || it.packageName.lowercase().contains(q)
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionHeader(
                title = "Biblioteca de Jogos",
                subtitle = "Detecção automática via PackageManager + SAF"
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = tab == 1,
                    onClick = { tab = 1 },
                    label = { Text("Instalados (${scannedApps.size})") },
                    modifier = Modifier.testTag("games_tab_scanner")
                )
                FilterChip(
                    selected = tab == 0,
                    onClick = { tab = 0 },
                    label = { Text("Projetos (${projects.size})") },
                    modifier = Modifier.testTag("games_tab_projects")
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Buscar por nome ou pacote...") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("games_search_input")
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = { onScan(filterMode == 1) },
                    enabled = !isScanning,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("games_scan_now_button")
                ) {
                    if (isScanning) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    } else {
                        Icon(Icons.Filled.Radar, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Atualizar")
                }
                OutlinedButton(
                    onClick = onImportArchiveOrConfig,
                    enabled = !isBusy,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("games_import_saf_button")
                ) {
                    Icon(Icons.Filled.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Importar SAF")
                }
            }
        }

        if (tab == 0) {
            if (filteredProjects.isEmpty()) {
                item {
                    EmptyStatePanel(
                        icon = Icons.Filled.SportsEsports,
                        title = "Nenhum projeto salvo",
                        description = "Selecione qualquer jogo ou pacote detectado na aba 'Instalados' para iniciar uma investigação real e salvar no Room, ou importe um APK via SAF."
                    )
                }
            } else {
                items(filteredProjects, key = { it.id }) { proj ->
                    val isSelected = proj.id == selectedProjectId
                    val level = runCatching { EvidenceLevel.valueOf(proj.engineConfidence) }
                        .getOrDefault(EvidenceLevel.UNCONFIRMED)
                    GlassCard(
                        onClick = { onOpenProjectDetail(proj.id) },
                        containerColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)
                        else MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.testTag("project_card_${proj.id}")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (isSelected) {
                                        Icon(Icons.Filled.CheckCircle, contentDescription = "Selecionado", tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(16.dp))
                                    }
                                    Text(proj.displayName, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Text(proj.packageName, style = MaterialTheme.typography.labelSmall, fontFamily = JetBrainsMonoFamily, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            IconButton(onClick = { onDeleteProject(proj.id) }) {
                                Icon(Icons.Filled.Delete, contentDescription = "Remover projeto", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            EvidenceBadge(level = level)
                            OriginBadge(origin = if (proj.isApkReadable) DataOrigin.REAL else DataOrigin.UNAVAILABLE)
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        KeyValueRow("Engine", proj.detectedEngine)
                        KeyValueRow("Versão / ABI", "${proj.versionName} · ${proj.primaryAbi}")
                        KeyValueRow("Splits / OBB", "${proj.splitApkCount} split(s) · OBB ${if (proj.obbAccessible) "acessível" else "restrito"}")
                        KeyValueRow("SHA-256", HashUtils.shortHash(proj.lastSha256), monoValue = true)
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            OutlinedButton(onClick = { onOpenProjectDetail(proj.id) }) {
                                Icon(Icons.Filled.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Página do jogo")
                            }
                        }
                    }
                }
            }
        } else {
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        FilterChip(
                            selected = filterMode == 0,
                            onClick = {
                                filterMode = 0
                                if (scannedApps.isEmpty()) onScan(false)
                            },
                            label = { Text("Todos visíveis") }
                        )
                    }
                    item {
                        FilterChip(
                            selected = filterMode == 1,
                            onClick = { filterMode = 1 },
                            label = { Text("Apenas jogos (${scanReport?.gamesDetectedCount ?: 0})") }
                        )
                    }
                    item {
                        FilterChip(
                            selected = filterMode == 2,
                            onClick = { filterMode = 2 },
                            label = { Text("APK legível") }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                GlassCard {
                    Text(scannerStatus, style = MaterialTheme.typography.titleSmall)
                    scanReport?.visibilityNotice?.let { notice ->
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(notice, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            if (filteredScanned.isEmpty() && !isScanning) {
                item {
                    EmptyStatePanel(
                        icon = Icons.Filled.Radar,
                        title = "Nenhum pacote nesse filtro",
                        description = "Se nenhum jogo estiver marcado com CATEGORY_GAME, alterne para 'Todos visíveis' ou importe um APK via SAF. O aplicativo nunca exibe jogos simulados."
                    )
                }
            } else {
                items(filteredScanned, key = { it.packageName }) { app ->
                    val sem = LocalGameForgeColors.current
                    GlassCard(onClick = { onAnalyzeScannedApp(app) }) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            if (app.iconBitmap != null) {
                                Image(
                                    bitmap = app.iconBitmap.asImageBitmap(),
                                    contentDescription = app.displayName,
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Filled.SportsEsports, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(app.displayName, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(app.packageName, style = MaterialTheme.typography.labelSmall, fontFamily = JetBrainsMonoFamily, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            if (app.isCategoryGame) {
                                StatusTag(text = "JOGO", fg = sem.confirmed, bg = sem.confirmedBg)
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        KeyValueRow("Versão / SDK", "${app.versionName} (${app.versionCode}) · API ${app.minSdk ?: "?"}→${app.targetSdk ?: "?"}")
                        KeyValueRow("Splits / ABI", "${app.accessibleSplitCount}/${app.splitApkPaths.size} split(s) · ${app.primaryAbi}")
                        KeyValueRow("Assinatura", HashUtils.shortHash(app.signatureSha256), monoValue = true)
                        Text(
                            text = app.accessNote,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (app.isApkReadable) sem.confirmed else sem.estimated
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Button(
                            onClick = { onAnalyzeScannedApp(app) },
                            enabled = !isBusy,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(if (app.isApkReadable) "Analisar base + splits e abrir página" else "Abrir diagnóstico (APK restrito)")
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(12.dp)) }
    }
}
