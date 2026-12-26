package com.example.ui.screens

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
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Verified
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.ai.AiChatMessage
import com.example.ai.AiProviderId
import com.example.ai.AiProviderStatus
import com.example.ai.ConsensusReport
import com.example.core.DataOrigin
import com.example.core.EvidenceLevel
import com.example.data.local.AiQueryHistoryEntity
import com.example.data.local.ProviderConfigPref
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.EvidenceBadge
import com.example.ui.components.GlassCard
import com.example.ui.components.OriginBadge
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusTag
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalGameForgeColors

@Composable
fun AiScreen(
    messages: List<AiChatMessage>,
    isBusy: Boolean,
    progressNote: String?,
    selectedProvider: AiProviderId,
    providerStatuses: Map<AiProviderId, AiProviderStatus>,
    providerConfigs: Map<String, ProviderConfigPref>,
    consensusReport: ConsensusReport?,
    history: List<AiQueryHistoryEntity>,
    onSelectProvider: (AiProviderId) -> Unit,
    onSendMessage: (String) -> Unit,
    onCancelTask: () -> Unit,
    onRunConsensus: (String) -> Unit,
    onSaveProviderConfig: (AiProviderId, String, String, String) -> Unit,
    onTestProvider: (AiProviderId) -> Unit,
    onListModels: (AiProviderId) -> Unit,
    onClearHistory: () -> Unit,
    modifier: Modifier = Modifier
) {
    var activeTab by remember { mutableStateOf(0) } // 0 Assistente, 1 Consenso, 2 Provedores, 3 Histórico
    var promptInput by remember { mutableStateOf("") }
    var consensusInput by remember { mutableStateOf("") }

    Column(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            SectionHeader(
                title = "GAMEFORGE AI CORE",
                subtitle = "Coordenação multimodelo com validação de evidência"
            )
            Spacer(modifier = Modifier.height(6.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item { FilterChip(selected = activeTab == 0, onClick = { activeTab = 0 }, label = { Text("Assistente") }, modifier = Modifier.testTag("ai_tab_chat")) }
                item { FilterChip(selected = activeTab == 1, onClick = { activeTab = 1 }, label = { Text("Consenso") }, modifier = Modifier.testTag("ai_tab_consensus")) }
                item { FilterChip(selected = activeTab == 2, onClick = { activeTab = 2 }, label = { Text("Provedores") }, modifier = Modifier.testTag("ai_tab_providers")) }
                item { FilterChip(selected = activeTab == 3, onClick = { activeTab = 3 }, label = { Text("Histórico (${history.size})") }, modifier = Modifier.testTag("ai_tab_history")) }
            }
        }

        when (activeTab) {
            0 -> {
                // Provider selector bar
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(AiProviderId.entries) { pid ->
                        val st = providerStatuses[pid]
                        FilterChip(
                            selected = selectedProvider == pid,
                            onClick = { onSelectProvider(pid) },
                            label = {
                                Text(
                                    pid.displayName + if (st?.isConfigured == false && pid.requiresUserApiKey) " (sem chave)" else ""
                                )
                            }
                        )
                    }
                }

                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (messages.isEmpty()) {
                        item {
                            EmptyStatePanel(
                                icon = Icons.Filled.AutoAwesome,
                                title = "Pronto para investigação técnica",
                                description = "O Gemini via Firebase AI Logic está conectado sem chave no APK. As análises usam apenas o contexto real carregado no Laboratório e diferenciam fatos de hipóteses."
                            )
                        }
                    } else {
                        items(messages, key = { it.id }) { msg ->
                            val isUser = msg.role == "user"
                            val sem = LocalGameForgeColors.current
                            GlassCard(
                                containerColor = when {
                                    msg.isError -> sem.errorBg
                                    isUser -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                                    else -> MaterialTheme.colorScheme.surfaceContainer
                                }
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (isUser) "Você" else "${msg.providerLabel}${msg.modelUsed.takeIf { it.isNotBlank() }?.let { " · $it" } ?: ""}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (msg.isError) sem.error else MaterialTheme.colorScheme.secondary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    if (!isUser && !msg.isError) {
                                        OriginBadge(origin = DataOrigin.AI_HYPOTHESIS)
                                    }
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                if (msg.text.isBlank() && isBusy) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                        Text("Gerando resposta em streaming...", style = MaterialTheme.typography.bodySmall)
                                    }
                                } else {
                                    Text(
                                        text = msg.text,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                }

                // Composer
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = promptInput,
                        onValueChange = { promptInput = it },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("ai_prompt_input"),
                        placeholder = { Text("Pergunte sobre engine, INI, ELF ou FPS...") },
                        maxLines = 3
                    )
                    if (isBusy) {
                        IconButton(onClick = onCancelTask, modifier = Modifier.testTag("ai_cancel_button")) {
                            Icon(Icons.Filled.Cancel, contentDescription = "Cancelar tarefa", tint = MaterialTheme.colorScheme.error)
                        }
                    } else {
                        IconButton(
                            onClick = {
                                onSendMessage(promptInput)
                                promptInput = ""
                            },
                            enabled = promptInput.isNotBlank(),
                            modifier = Modifier.testTag("ai_send_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Enviar", tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }

            1 -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        GlassCard {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Filled.Hub, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                                Text("Revisão independente multi-IA", style = MaterialTheme.typography.titleMedium)
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                "1) Gemini investiga com as evidências locais.\n2) Se houver um segundo provedor externo configurado (DeepSeek, Groq, OpenRouter, Qwen, Llama ou servidor local), ele revisa de forma independente.\n3) O sistema classifica sem usar votação cega.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            OutlinedTextField(
                                value = consensusInput,
                                onValueChange = { consensusInput = it },
                                label = { Text("Pergunta técnica para consenso") },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("consensus_input"),
                                minLines = 2
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = { onRunConsensus(consensusInput) },
                                    enabled = !isBusy && consensusInput.isNotBlank(),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("run_consensus_button")
                                ) {
                                    Text("Executar consenso")
                                }
                                if (isBusy) {
                                    OutlinedButton(onClick = onCancelTask) { Text("Cancelar") }
                                }
                            }
                            if (!progressNote.isNullOrBlank()) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(progressNote, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                            }
                        }
                    }

                    if (consensusReport != null) {
                        item {
                            GlassCard {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Resultado do consenso", style = MaterialTheme.typography.titleMedium)
                                    EvidenceBadge(level = consensusReport.classification)
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    consensusReport.technicalVerificationNote,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                Text("Investigação (${consensusReport.primaryProvider} · ${consensusReport.primaryModel})", style = MaterialTheme.typography.titleSmall)
                                Text(consensusReport.primaryAnalysis, style = MaterialTheme.typography.bodySmall)
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    "Revisão (${consensusReport.secondaryProvider ?: "Sem segundo provedor"})",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(consensusReport.secondaryReview, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    "Latência total: ${consensusReport.totalLatencyMs} ms",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = JetBrainsMonoFamily,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            2 -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(AiProviderId.entries, key = { it.name }) { pid ->
                        ProviderConfigCard(
                            provider = pid,
                            status = providerStatuses[pid],
                            savedPref = providerConfigs[pid.name] ?: ProviderConfigPref(),
                            onSave = { k, m, u -> onSaveProviderConfig(pid, k, m, u) },
                            onTest = { onTestProvider(pid) },
                            onListModels = { onListModels(pid) }
                        )
                    }
                    item { Spacer(modifier = Modifier.height(12.dp)) }
                }
            }

            else -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (history.isNotEmpty()) {
                        item {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                OutlinedButton(onClick = onClearHistory) {
                                    Icon(Icons.Filled.DeleteSweep, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Limpar histórico")
                                }
                            }
                        }
                    }
                    if (history.isEmpty()) {
                        item {
                            EmptyStatePanel(
                                icon = Icons.Filled.History,
                                title = "Sem consultas registradas",
                                description = "Todas as chamadas reais de IA e seus erros/latências ficam gravadas localmente no Room."
                            )
                        }
                    } else {
                        items(history, key = { it.id }) { h ->
                            val lvl = runCatching { EvidenceLevel.valueOf(h.evidenceLevel) }.getOrDefault(EvidenceLevel.UNCONFIRMED)
                            val sem = LocalGameForgeColors.current
                            GlassCard {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("${h.providerName} · ${h.modelName}", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                                    EvidenceBadge(level = lvl)
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(h.promptSummary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                if (!h.errorMessage.isNullOrBlank()) {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text("Erro: ${h.errorMessage}", style = MaterialTheme.typography.labelSmall, color = sem.error)
                                } else {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(h.responseText.take(260), style = MaterialTheme.typography.bodySmall)
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text("${h.latencyMs} ms", style = MaterialTheme.typography.labelSmall, fontFamily = JetBrainsMonoFamily, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProviderConfigCard(
    provider: AiProviderId,
    status: AiProviderStatus?,
    savedPref: ProviderConfigPref,
    onSave: (String, String, String) -> Unit,
    onTest: () -> Unit,
    onListModels: () -> Unit
) {
    val sem = LocalGameForgeColors.current
    var apiKey by remember(savedPref.apiKey) { mutableStateOf(savedPref.apiKey) }
    var model by remember(savedPref.model) { mutableStateOf(savedPref.model.ifBlank { provider.defaultModel }) }
    var baseUrl by remember(savedPref.baseUrl) { mutableStateOf(savedPref.baseUrl.ifBlank { provider.defaultBaseUrl }) }

    GlassCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(provider.displayName, style = MaterialTheme.typography.titleMedium)
                Text(provider.defaultRole, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            val (fg, bg, lbl) = when {
                status?.lastTestOk == true -> Triple(sem.confirmed, sem.confirmedBg, "Conectado")
                status?.lastTestOk == false -> Triple(sem.error, sem.errorBg, "Erro")
                status?.isConfigured == true -> Triple(sem.hypothesis, sem.hypothesisBg, "Configurado")
                else -> Triple(sem.unavailable, sem.unavailableBg, "Sem chave")
            }
            StatusTag(text = lbl, fg = fg, bg = bg)
        }

        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = status?.lastTestMessage ?: "Não testado",
            style = MaterialTheme.typography.labelSmall,
            color = if (status?.lastTestOk == false) sem.error else MaterialTheme.colorScheme.onSurfaceVariant
        )

        if (provider != AiProviderId.GEMINI) {
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = baseUrl,
                onValueChange = { baseUrl = it },
                label = { Text("Endpoint Base URL") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(6.dp))
            OutlinedTextField(
                value = model,
                onValueChange = { model = it },
                label = { Text("Modelo") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            if (provider.requiresUserApiKey || provider == AiProviderId.LOCAL_OPENAI) {
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(
                    value = apiKey,
                    onValueChange = { apiKey = it },
                    label = { Text(if (provider.requiresUserApiKey) "Chave de API (armazenada localmente)" else "Token opcional") },
                    visualTransformation = PasswordVisualTransformation(),
                    leadingIcon = { Icon(Icons.Filled.Key, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { onSave(apiKey, model, baseUrl) }, modifier = Modifier.weight(1f)) {
                    Text("Salvar")
                }
                if (provider.supportsModelListing) {
                    OutlinedButton(onClick = onListModels, modifier = Modifier.weight(1f)) {
                        Text("Listar modelos")
                    }
                }
            }
            if (!status?.discoveredModels.isNullOrEmpty()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Modelos encontrados (${status!!.discoveredModels.size}): ${status.discoveredModels.take(6).joinToString(", ")}",
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = JetBrainsMonoFamily,
                    color = MaterialTheme.colorScheme.secondary
                )
            }
        } else {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Autenticado via Firebase App Check (sem API key embutida no APK). Failover automático: gemini-4-hydrogen → gemini-3.5-flash-lite.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Spacer(modifier = Modifier.height(8.dp))
        OutlinedButton(
            onClick = onTest,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("test_provider_${provider.name}")
        ) {
            Icon(Icons.Filled.Verified, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Testar conexão real${status?.lastLatencyMs?.let { " (${it} ms)" } ?: ""}")
        }
    }
}
