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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ai.AiProviderStatus
import com.example.core.DataOrigin
import com.example.core.EvidenceLevel
import com.example.core.HashUtils
import com.example.data.local.AnalysisReportEntity
import com.example.data.local.GameProjectEntity
import com.example.engine.HardwareTelemetrySnapshot
import com.example.engine.ShizukuStatusSnapshot
import com.example.ui.components.EvidenceBadge
import com.example.ui.components.GlassCard
import com.example.ui.components.OriginBadge
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusTag
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalGameForgeColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HomeScreen(
    selectedProject: GameProjectEntity?,
    lastReport: AnalysisReportEntity?,
    shizukuStatus: ShizukuStatusSnapshot,
    providerStatuses: List<AiProviderStatus>,
    telemetry: HardwareTelemetrySnapshot,
    onOpenScanner: () -> Unit,
    onQuickImportFile: () -> Unit,
    onOpenLab: () -> Unit,
    onOpenAi: () -> Unit,
    onOpenShizuku: () -> Unit,
    modifier: Modifier = Modifier
) {
    val sem = LocalGameForgeColors.current
    val configuredAiCount = providerStatuses.count { it.isConfigured }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Hero Banner
        item {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(178.dp),
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainerLowest
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    Image(
                        painter = painterResource(id = R.drawable.gameforge_hero_bg_1798256979193),
                        contentDescription = "Fundo abstrato do laboratório GameForge AI",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(
                                        Color(0xE6090D14),
                                        Color(0xB3090D14),
                                        Color(0x33090D14)
                                    )
                                )
                            )
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(20.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            StatusTag(
                                text = "GAMEFORGE AI 2027",
                                fg = Color(0xFF22D3EE),
                                bg = Color(0x3322D3EE),
                                showDot = true
                            )
                            Text(
                                text = "EVIDÊNCIA REAL",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF94A3B8)
                            )
                        }
                        Column {
                            Text(
                                text = "Laboratório de Jogos",
                                style = MaterialTheme.typography.headlineMedium,
                                color = Color(0xFFF1F5F9)
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Engenharia, detecção de engines e otimização verificável.",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFFCBD5E1),
                                maxLines = 2
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = onOpenScanner,
                                modifier = Modifier.testTag("home_scan_button"),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = Color.White
                                )
                            ) {
                                Icon(Icons.Filled.Radar, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Escanear jogos")
                            }
                            FilledTonalButton(
                                onClick = onQuickImportFile,
                                modifier = Modifier.testTag("home_import_button"),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = Color(0x33FFFFFF),
                                    contentColor = Color.White
                                )
                            ) {
                                Icon(Icons.Filled.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Importar")
                            }
                        }
                    }
                }
            }
        }

        // Selected Game
        item {
            SectionHeader(title = "Jogo selecionado")
            GlassCard(
                onClick = if (selectedProject != null) onOpenLab else onOpenScanner,
                modifier = Modifier.testTag("home_selected_game_card")
            ) {
                if (selectedProject == null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Filled.SportsEsports,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Nenhum projeto ativo", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Escaneie jogos instalados ou importe um APK/INI real.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "Abrir scanner")
                    }
                } else {
                    val level = runCatching { EvidenceLevel.valueOf(selectedProject.engineConfidence) }
                        .getOrDefault(EvidenceLevel.UNCONFIRMED)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = selectedProject.displayName,
                                style = MaterialTheme.typography.titleLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${selectedProject.packageName} · v${selectedProject.versionName}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        EvidenceBadge(level = level)
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OriginBadge(origin = if (selectedProject.isApkReadable) DataOrigin.REAL else DataOrigin.UNAVAILABLE)
                        Text(
                            text = "Engine: ${selectedProject.detectedEngine}",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.secondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = selectedProject.engineEvidenceSummary,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // Real Status Row: Shizuku & Multi-AI
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                GlassCard(
                    onClick = onOpenShizuku,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("home_shizuku_card")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Filled.Security,
                            contentDescription = "Estado do Shizuku",
                            tint = if (shizukuStatus.isBinderRunning && shizukuStatus.hasPermission) sem.confirmed else sem.unavailable,
                            modifier = Modifier.size(20.dp)
                        )
                        Text("Shizuku", style = MaterialTheme.typography.titleMedium)
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    StatusTag(
                        text = when {
                            shizukuStatus.isBinderRunning && shizukuStatus.hasPermission -> "Autorizado"
                            shizukuStatus.isBinderRunning -> "Aguardando perm."
                            shizukuStatus.isPackageInstalled -> "Inativo"
                            else -> "Não instalado"
                        },
                        fg = if (shizukuStatus.isBinderRunning && shizukuStatus.hasPermission) sem.confirmed else sem.unavailable,
                        bg = if (shizukuStatus.isBinderRunning && shizukuStatus.hasPermission) sem.confirmedBg else sem.unavailableBg
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = shizukuStatus.modeLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                GlassCard(
                    onClick = onOpenAi,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("home_ai_card")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Filled.AutoAwesome,
                            contentDescription = "Estado das IAs",
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(20.dp)
                        )
                        Text("Multi-IA", style = MaterialTheme.typography.titleMedium)
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    StatusTag(
                        text = "$configuredAiCount/${providerStatuses.size.coerceAtLeast(1)} prontos",
                        fg = sem.hypothesis,
                        bg = sem.hypothesisBg
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Gemini Core ativo",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // Real Hardware Snapshot Summary
        item {
            SectionHeader(
                title = "Hardware detectado",
                subtitle = "Leitura direta da API Android"
            )
            GlassCard(onClick = onOpenLab) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            Icons.Filled.Memory,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "${telemetry.manufacturer} ${telemetry.model}",
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    OriginBadge(origin = DataOrigin.REAL)
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    CompactTelemetryMetric("RAM livre", "${telemetry.availRamMb} MB")
                    CompactTelemetryMetric("Tela", "${telemetry.activeRefreshHz.toInt()} Hz")
                    CompactTelemetryMetric(
                        "Bateria",
                        telemetry.batteryTempC?.let { "%.1f °C".format(Locale.US, it) } ?: "N/D"
                    )
                }
            }
        }

        // Last Analysis Provenance
        if (lastReport != null) {
            item {
                SectionHeader(title = "Última análise")
                GlassCard(onClick = onOpenLab) {
                    val lvl = runCatching { EvidenceLevel.valueOf(lastReport.classification) }
                        .getOrDefault(EvidenceLevel.UNCONFIRMED)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                Icons.Filled.Science,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = lastReport.fileName,
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        EvidenceBadge(level = lvl)
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = lastReport.outcome,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "SHA-256: ${HashUtils.shortHash(lastReport.sha256)} · ${formatTime(lastReport.timestampMs)}",
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = JetBrainsMonoFamily,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        item { Spacer(modifier = Modifier.height(12.dp)) }
    }
}

@Composable
private fun CompactTelemetryMetric(label: String, value: String) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            fontFamily = JetBrainsMonoFamily,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

private fun formatTime(ms: Long): String =
    SimpleDateFormat("dd/MM HH:mm", Locale.US).format(Date(ms))
