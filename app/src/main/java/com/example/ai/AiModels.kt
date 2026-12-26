package com.example.ai

import com.example.core.EvidenceLevel

enum class AiProviderId(
    val displayName: String,
    val defaultRole: String,
    val defaultBaseUrl: String,
    val defaultModel: String,
    val requiresUserApiKey: Boolean,
    val supportsModelListing: Boolean
) {
    GEMINI(
        displayName = "Google Gemini",
        defaultRole = "GAMEFORGE CORE · Coordenação e investigação",
        defaultBaseUrl = "Firebase AI Logic (App Check)",
        defaultModel = "gemini-4-hydrogen",
        requiresUserApiKey = false,
        supportsModelListing = false
    ),
    GROQ(
        displayName = "Groq",
        defaultRole = "Inferência rápida",
        defaultBaseUrl = "https://api.groq.com/openai/v1",
        defaultModel = "llama-3.3-70b-versatile",
        requiresUserApiKey = true,
        supportsModelListing = true
    ),
    OPENROUTER(
        displayName = "OpenRouter",
        defaultRole = "Roteamento multimodelo",
        defaultBaseUrl = "https://openrouter.ai/api/v1",
        defaultModel = "meta-llama/llama-3.3-70b-instruct",
        requiresUserApiKey = true,
        supportsModelListing = true
    ),
    DEEPSEEK(
        displayName = "DeepSeek",
        defaultRole = "Revisão de código e raciocínio",
        defaultBaseUrl = "https://api.deepseek.com/v1",
        defaultModel = "deepseek-chat",
        requiresUserApiKey = true,
        supportsModelListing = true
    ),
    QWEN(
        displayName = "Qwen (DashScope)",
        defaultRole = "Análise de configurações e estruturas",
        defaultBaseUrl = "https://dashscope-intl.aliyuncs.com/compatible-mode/v1",
        defaultModel = "qwen-plus",
        requiresUserApiKey = true,
        supportsModelListing = true
    ),
    LLAMA(
        displayName = "Meta Llama (Endpoint)",
        defaultRole = "Auditoria independente",
        defaultBaseUrl = "https://api.groq.com/openai/v1",
        defaultModel = "llama-3.3-70b-versatile",
        requiresUserApiKey = true,
        supportsModelListing = true
    ),
    LOCAL_OPENAI(
        displayName = "Servidor Local (Ollama/LM)",
        defaultRole = "Análise offline local",
        defaultBaseUrl = "http://127.0.0.1:11434/v1",
        defaultModel = "",
        requiresUserApiKey = false,
        supportsModelListing = true
    )
}

data class AiProviderStatus(
    val provider: AiProviderId,
    val isConfigured: Boolean,
    val activeModel: String,
    val activeBaseUrl: String,
    val lastTestOk: Boolean? = null,
    val lastTestMessage: String = "Não testado",
    val lastLatencyMs: Long? = null,
    val discoveredModels: List<String> = emptyList()
)

data class AiChatMessage(
    val id: String,
    val role: String, // "user" or "model"
    val text: String,
    val providerLabel: String = "",
    val modelUsed: String = "",
    val evidenceLevel: EvidenceLevel? = null,
    val isError: Boolean = false,
    val timestampMs: Long = System.currentTimeMillis()
)

data class ConsensusReport(
    val query: String,
    val primaryProvider: String,
    val primaryModel: String,
    val primaryAnalysis: String,
    val secondaryProvider: String?,
    val secondaryModel: String?,
    val secondaryReview: String,
    val technicalVerificationNote: String,
    val classification: EvidenceLevel,
    val totalLatencyMs: Long
)

sealed interface AiRunResult {
    data class Success(
        val text: String,
        val provider: AiProviderId,
        val modelUsed: String,
        val latencyMs: Long,
        val usedFallback: Boolean
    ) : AiRunResult

    data class Failure(
        val message: String,
        val provider: AiProviderId,
        val httpCode: Int? = null
    ) : AiRunResult
}
