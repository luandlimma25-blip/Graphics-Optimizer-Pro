package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.DataOrigin
import com.example.data.local.AppPreferences
import com.example.engine.HardwareTelemetrySnapshot
import com.example.ui.components.GlassCard
import com.example.ui.components.KeyValueRow
import com.example.ui.components.OriginBadge
import com.example.ui.components.SectionHeader
import java.util.Locale

@Composable
fun ProfileScreen(
    preferences: AppPreferences,
    telemetry: HardwareTelemetrySnapshot,
    onToggleDarkTheme: (Boolean) -> Unit,
    onToggleHaptics: (Boolean) -> Unit,
    onFontScaleChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionHeader(
                title = "Perfil & Sistema",
                subtitle = "Preferências, compatibilidade de hardware e integridade"
            )
        }

        item {
            GlassCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Filled.Memory, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                        Text("Hardware de referência", style = MaterialTheme.typography.titleMedium)
                    }
                    OriginBadge(origin = DataOrigin.REAL)
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = telemetry.referenceProfileNote,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(8.dp))
                KeyValueRow("Fabricante / Modelo", "${telemetry.manufacturer} ${telemetry.model}")
                KeyValueRow("SoC / Board", "${telemetry.socLabel} (${telemetry.hardwareBoard})")
                KeyValueRow("ABIs suportadas", telemetry.supportedAbis.joinToString(", "))
                KeyValueRow("Android API", "${telemetry.apiLevel} (Android ${telemetry.androidRelease})")
                KeyValueRow("Memória RAM", "${telemetry.totalRamMb} MB total · ${telemetry.availRamMb} MB livre")
                KeyValueRow("Taxas de tela", telemetry.supportedRefreshHz.joinToString(" / ") { "${it}Hz" }.ifBlank { "Indisponível" })
            }
        }

        item {
            GlassCard {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.DarkMode, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text("Interface & Acessibilidade", style = MaterialTheme.typography.titleMedium)
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Tema escuro (Grafite 2027)", style = MaterialTheme.typography.bodyMedium)
                        Text("Desative para usar o tema claro", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(
                        checked = preferences.darkTheme,
                        onCheckedChange = onToggleDarkTheme,
                        modifier = Modifier.testTag("profile_dark_theme_switch")
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Feedback tátil", style = MaterialTheme.typography.bodyMedium)
                        Text("Vibração sutil em confirmações", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(
                        checked = preferences.hapticsEnabled,
                        onCheckedChange = onToggleHaptics,
                        modifier = Modifier.testTag("profile_haptics_switch")
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "Escala de fonte local: ${String.format(Locale.US, "%.2f", preferences.fontScaleMultiplier)}x",
                    style = MaterialTheme.typography.bodyMedium
                )
                Slider(
                    value = preferences.fontScaleMultiplier,
                    onValueChange = onFontScaleChange,
                    valueRange = 0.85f..1.25f,
                    steps = 7,
                    modifier = Modifier.testTag("profile_font_scale_slider")
                )
            }
        }

        item {
            GlassCard {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.Security, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                    Text("Segurança & Integridade", style = MaterialTheme.typography.titleMedium)
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "• Arquivos de jogos e configurações importados são tratados como dados não confiáveis em prompts de IA (<UNTRUSTED_FILE_DATA>).\n" +
                        "• Proteção ativa contra Zip-Slip e limites contra ZIP bombs.\n" +
                        "• Nenhuma chave de API fica embutida no código ou APK (Gemini usa Firebase AI Logic + App Check; provedores externos usam chaves fornecidas pelo usuário no DataStore).\n" +
                        "• Sem bypass de DRM, anticheat ou verificações de integridade.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        item {
            GlassCard {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.VerifiedUser, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text("Limitações honestas (Android sem root)", style = MaterialTheme.typography.titleMedium)
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "• Scoped Storage bloqueia Android/data e /data/data de outros jogos.\n" +
                        "• Shizuku via depuração sem fio opera como Shell (UID 2000), não como root.\n" +
                        "• JADX, Apktool e Ghidra completos exigem toolchain desktop/ARM externa; o app executa nativamente análise ZIP/AXML/DEX/ELF, Hex Dump, parser INI/JSON/XML, backup SHA-256 e assinatura apksig v1/v2/v3.\n" +
                        "• Jogos prioritários (Monster Hunter Outlanders, Silver Palace, Wuthering Waves, Genshin Impact, Tower of Fantasy) nunca possuem presets inventados — são analisados apenas a partir de seus arquivos reais.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        item { Spacer(modifier = Modifier.height(12.dp)) }
    }
}
