package com.example.ui.screens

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.DataObject
import androidx.compose.material.icons.filled.MonitorHeart
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.ui.components.GlassCard
import com.example.ui.components.SectionHeader

enum class LabToolRoute(
    val title: String,
    val subtitle: String,
    val icon: ImageVector
) {
    EXPLORER("Engine Explorer & Hex", "ZIP, AXML, DEX, ELF, magic bytes e diff SHA-256", Icons.Filled.DataObject),
    OPTIMIZER("Graphics Optimizer", "INI/JSON/XML reais com backup antes de editar", Icons.Filled.Tune),
    FPS_LAB("FPS Lab", "Modos Hz da tela vs chaves de FPS configuradas", Icons.Filled.Speed),
    APK_STUDIO("APK Modification Studio", "Verificação e assinatura Android apksig v1/v2/v3", Icons.Filled.Build),
    PERFORMANCE("Performance Lab", "Telemetria real e gráfico Choreographer local", Icons.Filled.MonitorHeart),
    SHIZUKU("Shizuku Engine", "Binder API oficial, permissões e limitações", Icons.Filled.Security),
    BACKUPS("Backup & Restauração", "Histórico local com verificação SHA-256", Icons.Filled.Backup),
    AUTOMATION("Pipeline de Automação", "Investigação sequencial com cancelamento", Icons.Filled.PlayArrow)
}

@Composable
fun LabHubScreen(
    onOpenTool: (LabToolRoute) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            SectionHeader(
                title = "Laboratório Técnico",
                subtitle = "Ferramentas reais e organizadas por módulo"
            )
            Spacer(modifier = Modifier.height(6.dp))
        }

        items(LabToolRoute.entries) { tool ->
            GlassCard(
                onClick = { onOpenTool(tool) },
                modifier = Modifier.testTag("lab_tool_${tool.name}")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = tool.icon,
                            contentDescription = tool.title,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(tool.title, style = MaterialTheme.typography.titleMedium)
                        Text(
                            tool.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = "Abrir ${tool.title}",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        item { Spacer(modifier = Modifier.height(12.dp)) }
    }
}
