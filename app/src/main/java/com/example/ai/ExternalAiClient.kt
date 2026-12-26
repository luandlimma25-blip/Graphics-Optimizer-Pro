package com.example.ai

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class ExternalAiClient {

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(35, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .build()

    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    suspend fun listModels(
        provider: AiProviderId,
        baseUrl: String,
        apiKey: String
    ): Result<List<String>> = withContext(Dispatchers.IO) {
        try {
            val url = normalizeBaseUrl(baseUrl.ifBlank { provider.defaultBaseUrl }) + "/models"
            if (provider.requiresUserApiKey && apiKey.isBlank()) {
                return@withContext Result.failure(IllegalStateException("Chave de API não configurada para ${provider.displayName}."))
            }
            val reqBuilder = Request.Builder().url(url).get()
            if (apiKey.isNotBlank()) {
                reqBuilder.addHeader("Authorization", "Bearer $apiKey")
            }
            if (provider == AiProviderId.OPENROUTER) {
                reqBuilder.addHeader("X-Title", "GameForge AI 2027")
            }

            client.newCall(reqBuilder.build()).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(
                        IllegalStateException("HTTP ${resp.code}: ${extractErrorMessage(body)}")
                    )
                }
                val root = JSONObject(body)
                val data = root.optJSONArray("data") ?: JSONArray()
                val models = mutableListOf<String>()
                for (i in 0 until data.length().coerceAtMost(80)) {
                    val id = data.optJSONObject(i)?.optString("id").orEmpty()
                    if (id.isNotBlank()) models.add(id)
                }
                Result.success(models.sorted())
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun chatCompletion(
        provider: AiProviderId,
        baseUrl: String,
        apiKey: String,
        model: String,
        systemPrompt: String,
        userPrompt: String
    ): AiRunResult = withContext(Dispatchers.IO) {
        val start = System.currentTimeMillis()
        try {
            if (provider.requiresUserApiKey && apiKey.isBlank()) {
                return@withContext AiRunResult.Failure(
                    "Chave de API não configurada para ${provider.displayName}.",
                    provider
                )
            }
            val resolvedModel = model.ifBlank { provider.defaultModel }
            if (resolvedModel.isBlank()) {
                return@withContext AiRunResult.Failure(
                    "Informe um modelo válido para ${provider.displayName}.",
                    provider
                )
            }

            val url = normalizeBaseUrl(baseUrl.ifBlank { provider.defaultBaseUrl }) + "/chat/completions"
            val payload = JSONObject().apply {
                put("model", resolvedModel)
                put("temperature", 0.2)
                put("max_tokens", 1200)
                put(
                    "messages",
                    JSONArray()
                        .put(JSONObject().put("role", "system").put("content", systemPrompt))
                        .put(JSONObject().put("role", "user").put("content", userPrompt))
                )
            }

            val reqBuilder = Request.Builder()
                .url(url)
                .post(payload.toString().toRequestBody(jsonMedia))
                .addHeader("Content-Type", "application/json")
            if (apiKey.isNotBlank()) {
                reqBuilder.addHeader("Authorization", "Bearer $apiKey")
            }
            if (provider == AiProviderId.OPENROUTER) {
                reqBuilder.addHeader("X-Title", "GameForge AI 2027")
            }

            client.newCall(reqBuilder.build()).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                val latency = System.currentTimeMillis() - start
                if (!resp.isSuccessful) {
                    return@withContext AiRunResult.Failure(
                        message = "HTTP ${resp.code}: ${extractErrorMessage(body)}",
                        provider = provider,
                        httpCode = resp.code
                    )
                }
                val root = JSONObject(body)
                val text = root.optJSONArray("choices")
                    ?.optJSONObject(0)
                    ?.optJSONObject("message")
                    ?.optString("content")
                    .orEmpty()
                if (text.isBlank()) {
                    return@withContext AiRunResult.Failure(
                        "Resposta vazia recebida de ${provider.displayName}.",
                        provider,
                        resp.code
                    )
                }
                AiRunResult.Success(
                    text = text,
                    provider = provider,
                    modelUsed = resolvedModel,
                    latencyMs = latency,
                    usedFallback = false
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AiRunResult.Failure(
                message = e.localizedMessage ?: "Erro de rede ao conectar em ${provider.displayName}.",
                provider = provider
            )
        }
    }

    private fun normalizeBaseUrl(raw: String): String = raw.trim().trimEnd('/')

    private fun extractErrorMessage(body: String): String {
        if (body.isBlank()) return "Sem detalhes do servidor."
        return runCatching {
            val root = JSONObject(body)
            val errObj = root.optJSONObject("error")
            errObj?.optString("message")?.takeIf { it.isNotBlank() }
                ?: root.optString("message").takeIf { it.isNotBlank() }
                ?: body.take(180)
        }.getOrDefault(body.take(180))
    }
}
