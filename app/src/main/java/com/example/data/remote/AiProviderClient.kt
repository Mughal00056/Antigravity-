package com.example.data.remote

import com.example.domain.model.AiProviderType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton

data class AiChatTurn(
    val role: String, // "user" or "assistant"
    val content: String
)

sealed class AiCallResult {
    data class Success(val rawText: String, val provider: AiProviderType, val model: String) : AiCallResult()
    data class Failure(val message: String, val statusCode: Int? = null) : AiCallResult()
}

@Singleton
class AiProviderClient @Inject constructor(
    private val okHttpClient: OkHttpClient
) {
    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    suspend fun complete(
        provider: AiProviderType,
        model: String,
        apiKey: String,
        customBaseUrl: String,
        systemPrompt: String,
        turns: List<AiChatTurn>
    ): AiCallResult = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) {
            return@withContext AiCallResult.Failure(
                "No API key configured for ${provider.displayName}. Open Settings -> AI Provider & API Keys to add your key."
            )
        }

        try {
            when (provider) {
                AiProviderType.GEMINI -> callGemini(model, apiKey, systemPrompt, turns)
                AiProviderType.OPENAI -> callOpenAiCompatible(
                    baseUrl = provider.defaultBaseUrl,
                    model = model,
                    apiKey = apiKey,
                    systemPrompt = systemPrompt,
                    turns = turns,
                    provider = provider
                )
                AiProviderType.CUSTOM_OPENAI -> callOpenAiCompatible(
                    baseUrl = customBaseUrl.ifBlank { provider.defaultBaseUrl },
                    model = model,
                    apiKey = apiKey,
                    systemPrompt = systemPrompt,
                    turns = turns,
                    provider = provider
                )
                AiProviderType.ANTHROPIC -> callAnthropic(model, apiKey, systemPrompt, turns)
            }
        } catch (e: Exception) {
            AiCallResult.Failure("Network error (${provider.displayName}): ${e.localizedMessage ?: e::class.java.simpleName}")
        }
    }

    private fun callGemini(
        model: String,
        apiKey: String,
        systemPrompt: String,
        turns: List<AiChatTurn>
    ): AiCallResult {
        val cleanModel = model.ifBlank { AiProviderType.GEMINI.defaultModel }
        val url = "https://generativelanguage.googleapis.com/v1beta/models/$cleanModel:generateContent?key=$apiKey"

        val contentsArray = JSONArray()
        for (turn in turns) {
            contentsArray.put(
                JSONObject().apply {
                    put("role", if (turn.role == "assistant") "model" else "user")
                    put(
                        "parts",
                        JSONArray().put(JSONObject().put("text", turn.content))
                    )
                }
            )
        }

        val payload = JSONObject().apply {
            put(
                "systemInstruction",
                JSONObject().put(
                    "parts",
                    JSONArray().put(JSONObject().put("text", systemPrompt))
                )
            )
            put("contents", contentsArray)
            put(
                "generationConfig",
                JSONObject().apply {
                    put("temperature", 0.2)
                    put("responseMimeType", "application/json")
                }
            )
        }

        val req = Request.Builder()
            .url(url)
            .post(payload.toString().toRequestBody(jsonMedia))
            .build()

        okHttpClient.newCall(req).execute().use { resp ->
            val bodyStr = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                val errMsg = runCatching {
                    JSONObject(bodyStr).getJSONObject("error").getString("message")
                }.getOrDefault("HTTP ${resp.code}: ${bodyStr.take(240)}")
                return AiCallResult.Failure(errMsg, resp.code)
            }
            val root = JSONObject(bodyStr)
            val candidates = root.optJSONArray("candidates")
            val text = candidates?.optJSONObject(0)
                ?.optJSONObject("content")
                ?.optJSONArray("parts")
                ?.optJSONObject(0)
                ?.optString("text")
                .orEmpty()
            if (text.isBlank()) {
                return AiCallResult.Failure("Gemini returned an empty response.")
            }
            return AiCallResult.Success(text, AiProviderType.GEMINI, cleanModel)
        }
    }

    private fun callOpenAiCompatible(
        baseUrl: String,
        model: String,
        apiKey: String,
        systemPrompt: String,
        turns: List<AiChatTurn>,
        provider: AiProviderType
    ): AiCallResult {
        val cleanBase = baseUrl.trimEnd('/')
        val url = if (cleanBase.endsWith("/chat/completions")) cleanBase else "$cleanBase/chat/completions"

        val messages = JSONArray().apply {
            put(JSONObject().put("role", "system").put("content", systemPrompt))
            for (t in turns) {
                put(JSONObject().put("role", t.role).put("content", t.content))
            }
        }

        val payload = JSONObject().apply {
            put("model", model.ifBlank { provider.defaultModel })
            put("messages", messages)
            put("temperature", 0.2)
            put("response_format", JSONObject().put("type", "json_object"))
        }

        val req = Request.Builder()
            .url(url)
            .addHeader("Authorization", "Bearer $apiKey")
            .post(payload.toString().toRequestBody(jsonMedia))
            .build()

        okHttpClient.newCall(req).execute().use { resp ->
            val bodyStr = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                val errMsg = runCatching {
                    JSONObject(bodyStr).getJSONObject("error").getString("message")
                }.getOrDefault("HTTP ${resp.code}: ${bodyStr.take(240)}")
                return AiCallResult.Failure(errMsg, resp.code)
            }
            val root = JSONObject(bodyStr)
            val content = root.optJSONArray("choices")
                ?.optJSONObject(0)
                ?.optJSONObject("message")
                ?.optString("content")
                .orEmpty()
            if (content.isBlank()) {
                return AiCallResult.Failure("${provider.displayName} returned an empty response.")
            }
            return AiCallResult.Success(content, provider, model)
        }
    }

    private fun callAnthropic(
        model: String,
        apiKey: String,
        systemPrompt: String,
        turns: List<AiChatTurn>
    ): AiCallResult {
        val url = "https://api.anthropic.com/v1/messages"
        val messages = JSONArray().apply {
            for (t in turns) {
                put(JSONObject().put("role", t.role).put("content", t.content))
            }
        }
        val payload = JSONObject().apply {
            put("model", model.ifBlank { AiProviderType.ANTHROPIC.defaultModel })
            put("max_tokens", 4096)
            put("system", systemPrompt)
            put("messages", messages)
        }

        val req = Request.Builder()
            .url(url)
            .addHeader("x-api-key", apiKey)
            .addHeader("anthropic-version", "2023-06-01")
            .post(payload.toString().toRequestBody(jsonMedia))
            .build()

        okHttpClient.newCall(req).execute().use { resp ->
            val bodyStr = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                val errMsg = runCatching {
                    JSONObject(bodyStr).getJSONObject("error").getString("message")
                }.getOrDefault("HTTP ${resp.code}: ${bodyStr.take(240)}")
                return AiCallResult.Failure(errMsg, resp.code)
            }
            val root = JSONObject(bodyStr)
            val content = root.optJSONArray("content")
                ?.optJSONObject(0)
                ?.optString("text")
                .orEmpty()
            if (content.isBlank()) {
                return AiCallResult.Failure("Anthropic returned an empty response.")
            }
            return AiCallResult.Success(content, AiProviderType.ANTHROPIC, model)
        }
    }
}
