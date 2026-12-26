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
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material.icons.filled.DataObject
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.DataOrigin
import com.example.core.HashUtils
import com.example.engine.ApkInspectionReport
import com.example.ui.CompareFileState
import com.example.ui.HexPreviewState
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.EvidenceBadge
import com.example.ui.components.GlassCard
import com.example.ui.components.KeyValueRow
import com.example.ui.components.MonoCodeBlock
import com.example.ui.components.OriginBadge
import com.example.ui.theme.LocalGameForgeColors

@Composable
fun EngineExplorerTool(
    report: ApkInspectionReport?,
    hexPreview: HexPreviewState?,
    compareState: CompareFileState,
    onImportApk: () -> Unit,
    onImportHexFile: () -> Unit,
    onPreviewEntry: (String) -> Unit,
    onPickCompareA: () -> Unit,
    onPickCompareB: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    var subTab by remember { mutableStateOf(0) } // 0 Engine/Resumo, 1 Entradas, 2 DEX/ELF, 3 Hex, 4 Comparar

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("lab_back_button")) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Voltar ao Laboratório")
            }
            Column(modifier = Modifier.weight(1f)) {
                Text("Engine Explorer & Hex", style = MaterialTheme.typography.titleLarge)
                Text("Inspeção ZIP, AXML, DEX, ELF e magic bytes", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(onClick = onImportApk, modifier = Modifier.weight(1f).testTag("explorer_import_apk")) {
                Icon(Icons.Filled.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("APK/ZIP/OBB")
            }
            OutlinedButton(onClick = onImportHexFile, modifier = Modifier.weight(1f)) {
                Text("Arquivo Hex")
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FilterChip(selected = subTab == 0, onClick = { subTab = 0 }, label = { Text("Engine") })
            FilterChip(selected = subTab == 1, onClick = { subTab = 1 }, label = { Text("ZIP") })
            FilterChip(selected = subTab == 2, onClick = { subTab = 2 }, label = { Text("ELF/DEX") })
            FilterChip(selected = subTab == 3, onClick = { subTab = 3 }, label = { Text("Hex") })
            FilterChip(selected = subTab == 4, onClick = { subTab = 4 }, label = { Text("Diff") })
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            when (subTab) {
                0 -> {
                    if (report == null) {
                        item {
                            EmptyStatePanel(
                                icon = Icons.Filled.DataObject,
                                title = "Nenhum arquivo inspecionado",
                                description = "Importe um APK, ZIP ou OBB real para detectar a engine (Unreal 4/5, Unity IL2CPP/Mono, Godot, Cocos) com evidências verificáveis."
                            )
                        }
                    } else {
                        item {
                            GlassCard {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(report.engineResult.engineName, style = MaterialTheme.typography.titleLarge)
                                    EvidenceBadge(level = report.engineResult.confidence)
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(report.engineResult.summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Spacer(modifier = Modifier.height(8.dp))
                                KeyValueRow("Arquivo", report.fileName)
                                KeyValueRow("Tamanho", HashUtils.formatBytes(report.fileSizeBytes))
                                KeyValueRow("SHA-256", report.sha256, monoValue = true)
                                KeyValueRow("Entradas ZIP", report.totalEntries.toString())
                                report.engineResult.renderPipelineOrBackend?.let { KeyValueRow("Backend", it) }
                                report.engineResult.detectedVersion?.let { KeyValueRow("Versão detectada", it) }
                            }
                        }
                        report.manifest?.let { m ->
                            item {
                                GlassCard {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("AndroidManifest (AXML)", style = MaterialTheme.typography.titleMedium)
                                        OriginBadge(origin = DataOrigin.REAL)
                                    }
                                    Spacer(modifier = Modifier.height(6.dp))
                                    KeyValueRow("Package", m.packageName ?: "Não identificado")
                                    KeyValueRow("Versão", "${m.versionName ?: "N/D"} (${m.versionCode ?: "N/D"})")
                                    KeyValueRow("SDK min / target", "${m.minSdk ?: "N/D"} / ${m.targetSdk ?: "N/D"}")
                                    KeyValueRow("Debuggable", m.debuggable?.toString() ?: "Não declarado")
                                    KeyValueRow("Permissões", "${m.permissions.size} declarada(s)")
                                }
                            }
                        }
                        if (report.engineResult.evidence.isNotEmpty()) {
                            item { Text("Evidências encontradas", style = MaterialTheme.typography.titleMedium) }
                            items(report.engineResult.evidence) { ev ->
                                GlassCard {
                                    Text(ev.indicator, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.secondary)
                                    Text(ev.sourcePath, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(ev.detail, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                        if (report.securityWarnings.isNotEmpty()) {
                            item {
                                val sem = LocalGameForgeColors.current
                                GlassCard(containerColor = sem.errorBg) {
                                    Text("Alertas de segurança", style = MaterialTheme.typography.titleSmall, color = sem.error)
                                    report.securityWarnings.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
                                }
                            }
                        }
                    }
                }
                1 -> {
                    if (report == null) {
                        item { Text("Importe um arquivo ZIP/APK primeiro.", style = MaterialTheme.typography.bodySmall) }
                    } else {
                        items(report.entries.take(150)) { entry ->
                            GlassCard(onClick = {
                                onPreviewEntry(entry.name)
                                subTab = 3
                            }) {
                                Text(entry.name, style = MaterialTheme.typography.labelSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    "${entry.formatLabel} · ${HashUtils.formatBytes(entry.uncompressedSize)} (comp: ${HashUtils.formatBytes(entry.compressedSize)})",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
                2 -> {
                    if (report == null) {
                        item { Text("Importe um APK para listar cabeçalhos DEX e ELF.", style = MaterialTheme.typography.bodySmall) }
                    } else {
                        item { Text("DEX (${report.dexFiles.size})", style = MaterialTheme.typography.titleMedium) }
                        items(report.dexFiles) { (name, dex) ->
                            GlassCard {
                                Text(name, style = MaterialTheme.typography.titleSmall)
                                KeyValueRow("Versão / Checksum", "${dex.version} / ${dex.checksum}", monoValue = true)
                                KeyValueRow("Classes / Métodos", "${dex.classDefsSize} / ${dex.methodIdsSize}")
                                KeyValueRow("Strings / Fields", "${dex.stringIdsSize} / ${dex.fieldIdsSize}")
                            }
                        }
                        item { Text("Bibliotecas ELF (.so) (${report.elfLibraries.size})", style = MaterialTheme.typography.titleMedium) }
                        items(report.elfLibraries) { (name, elf) ->
                            GlassCard {
                                Text(name, style = MaterialTheme.typography.titleSmall, maxLines = 2)
                                KeyValueRow("Arquitetura", "${elf.machine} (${elf.bits}-bit)")
                                KeyValueRow("ABI / Endianness", "${elf.abiHint} · ${elf.endianness}")
                                KeyValueRow("Tipo", elf.fileType)
                            }
                        }
                    }
                }
                3 -> {
                    if (hexPreview == null) {
                        item {
                            EmptyStatePanel(
                                icon = Icons.Filled.DataObject,
                                title = "Visualizador Hexadecimal",
                                description = "Toque em qualquer entrada na aba ZIP ou importe um arquivo avulso para ver magic bytes, SHA-256 e dump hexadecimal (512 B)."
                            )
                        }
                    } else {
                        item {
                            GlassCard {
                                Text(hexPreview.title, style = MaterialTheme.typography.titleMedium)
                                KeyValueRow("Formato", hexPreview.format)
                                KeyValueRow("Tamanho", HashUtils.formatBytes(hexPreview.sizeBytes))
                                KeyValueRow("SHA-256", hexPreview.sha256, monoValue = true)
                            }
                        }
                        item { MonoCodeBlock(text = hexPreview.hexDump) }
                    }
                }
                else -> {
                    item {
                        GlassCard {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Filled.CompareArrows, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                                Text("Comparador Binário (SHA-256)", style = MaterialTheme.typography.titleMedium)
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = onPickCompareA, modifier = Modifier.weight(1f)) { Text("Arquivo A") }
                                OutlinedButton(onClick = onPickCompareB, modifier = Modifier.weight(1f)) { Text("Arquivo B") }
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            KeyValueRow("A", compareState.nameA.ifBlank { "Não selecionado" })
                            if (compareState.hashA.isNotBlank()) KeyValueRow("SHA-A", HashUtils.shortHash(compareState.hashA), monoValue = true)
                            KeyValueRow("B", compareState.nameB.ifBlank { "Não selecionado" })
                            if (compareState.hashB.isNotBlank()) KeyValueRow("SHA-B", HashUtils.shortHash(compareState.hashB), monoValue = true)
                            if (compareState.diffSummary.isNotBlank()) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    compareState.diffSummary,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (compareState.identical == true) LocalGameForgeColors.current.confirmed else LocalGameForgeColors.current.estimated
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
