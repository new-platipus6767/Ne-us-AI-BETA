package com.example.data.integrations

import com.example.data.model.CitationSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class ExternalAiResult(
    val text: String,
    val citations: List<CitationSource>,
    val modelUsed: String
)

class ExternalApisRepository {
    private val client = OkHttpClient.Builder()
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    suspend fun callPerplexitySonar(
        apiKey: String,
        modelId: String,
        systemPrompt: String,
        userPrompt: String
    ): ExternalAiResult = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        require(cleanKey.isNotBlank()) {
            "Configura tu API Key de Perplexity en Ajustes -> APIs Externas."
        }
        val payload = JSONObject().apply {
            put("model", modelId.ifBlank { "sonar-pro" })
            put("messages", JSONArray().apply {
                if (systemPrompt.isNotBlank()) {
                    put(JSONObject().apply {
                        put("role", "system")
                        put("content", systemPrompt)
                    })
                }
                put(JSONObject().apply {
                    put("role", "user")
                    put("content", userPrompt)
                })
            })
            put("return_citations", true)
        }.toString()

        val req = Request.Builder()
            .url("https://api.perplexity.ai/chat/completions")
            .header("Authorization", "Bearer $cleanKey")
            .header("Content-Type", "application/json")
            .post(payload.toRequestBody(jsonMedia))
            .build()

        client.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException("Perplexity API HTTP ${resp.code}: ${extractApiError(raw)}")
            }
            val root = JSONObject(raw)
            val content = root.optJSONArray("choices")
                ?.optJSONObject(0)
                ?.optJSONObject("message")
                ?.optString("content")
                .orEmpty()
            val citationsArr = root.optJSONArray("citations")
            val citations = mutableListOf<CitationSource>()
            if (citationsArr != null) {
                for (i in 0 until citationsArr.length()) {
                    val url = citationsArr.optString(i).trim()
                    if (url.startsWith("http")) {
                        val domain = runCatching { java.net.URI(url).host?.removePrefix("www.") }.getOrNull()
                            ?: "Fuente ${i + 1}"
                        citations.add(CitationSource(index = i + 1, title = domain, url = url))
                    }
                }
            }
            ExternalAiResult(
                text = content.ifBlank { throw IllegalStateException("Perplexity devolvió una respuesta vacía.") },
                citations = citations,
                modelUsed = "perplexity/$modelId"
            )
        }
    }

    suspend fun callOpenAi(
        apiKey: String,
        modelId: String,
        systemPrompt: String,
        userPrompt: String
    ): ExternalAiResult = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        require(cleanKey.isNotBlank()) {
            "Configura tu API Key de OpenAI (GPT) en Ajustes -> APIs Externas."
        }
        val payload = JSONObject().apply {
            put("model", modelId.ifBlank { "gpt-4.1" })
            put("messages", JSONArray().apply {
                if (systemPrompt.isNotBlank()) {
                    put(JSONObject().apply {
                        put("role", "system")
                        put("content", systemPrompt)
                    })
                }
                put(JSONObject().apply {
                    put("role", "user")
                    put("content", userPrompt)
                })
            })
        }.toString()

        val req = Request.Builder()
            .url("https://api.openai.com/v1/chat/completions")
            .header("Authorization", "Bearer $cleanKey")
            .header("Content-Type", "application/json")
            .post(payload.toRequestBody(jsonMedia))
            .build()

        client.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException("OpenAI API HTTP ${resp.code}: ${extractApiError(raw)}")
            }
            val root = JSONObject(raw)
            val content = root.optJSONArray("choices")
                ?.optJSONObject(0)
                ?.optJSONObject("message")
                ?.optString("content")
                .orEmpty()
            ExternalAiResult(
                text = content.ifBlank { throw IllegalStateException("OpenAI devolvió una respuesta vacía.") },
                citations = emptyList(),
                modelUsed = "openai/$modelId"
            )
        }
    }

    suspend fun callAnthropicClaude(
        apiKey: String,
        modelId: String,
        systemPrompt: String,
        userPrompt: String
    ): ExternalAiResult = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        require(cleanKey.isNotBlank()) {
            "Configura tu API Key de Anthropic (Claude) en Ajustes -> APIs Externas."
        }
        val payload = JSONObject().apply {
            put("model", modelId.ifBlank { "claude-sonnet-4-20250514" })
            put("max_tokens", 8192)
            if (systemPrompt.isNotBlank()) put("system", systemPrompt)
            put("messages", JSONArray().apply {
                put(JSONObject().apply {
                    put("role", "user")
                    put("content", userPrompt)
                })
            })
        }.toString()

        val req = Request.Builder()
            .url("https://api.anthropic.com/v1/messages")
            .header("x-api-key", cleanKey)
            .header("anthropic-version", "2023-06-01")
            .header("Content-Type", "application/json")
            .post(payload.toRequestBody(jsonMedia))
            .build()

        client.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException("Anthropic API HTTP ${resp.code}: ${extractApiError(raw)}")
            }
            val root = JSONObject(raw)
            val arr = root.optJSONArray("content")
            val text = buildString {
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val block = arr.optJSONObject(i)
                        if (block?.optString("type") == "text") {
                            append(block.optString("text"))
                        }
                    }
                }
            }
            ExternalAiResult(
                text = text.ifBlank { throw IllegalStateException("Claude devolvió una respuesta vacía.") },
                citations = emptyList(),
                modelUsed = "anthropic/$modelId"
            )
        }
    }

    suspend fun testSupabaseConnection(url: String, anonKey: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanUrl = url.trim().trimEnd('/')
            val cleanKey = anonKey.trim()
            require(cleanUrl.startsWith("https://")) { "La URL de Supabase debe empezar por https://" }
            require(cleanKey.isNotBlank()) { "Introduce la Anon/Publishable Key de Supabase." }
            val req = Request.Builder()
                .url("$cleanUrl/rest/v1/")
                .header("apikey", cleanKey)
                .header("Authorization", "Bearer $cleanKey")
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                if (resp.isSuccessful || resp.code == 200 || resp.code == 404) {
                    "Supabase conectado (HTTP ${resp.code})"
                } else {
                    throw IllegalStateException("Supabase respondió HTTP ${resp.code}")
                }
            }
        }
    }

    suspend fun testStripeKey(secretOrPublishableKey: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val clean = secretOrPublishableKey.trim()
            require(clean.isNotBlank()) { "Introduce tu clave de Stripe (pk_... o sk_...)." }
            if (clean.startsWith("pk_")) {
                return@runCatching "Clave pública Stripe guardada (${clean.take(12)}...)"
            }
            val req = Request.Builder()
                .url("https://api.stripe.com/v1/balance")
                .header("Authorization", "Bearer $clean")
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    "Stripe API verificada correctamente (HTTP 200)"
                } else {
                    throw IllegalStateException("Stripe respondió HTTP ${resp.code}")
                }
            }
        }
    }

    private fun extractApiError(raw: String): String {
        return runCatching {
            val obj = JSONObject(raw)
            obj.optJSONObject("error")?.optString("message")
                ?: obj.optString("message")
                ?: raw.take(200)
        }.getOrDefault(raw.take(200))
    }
}
