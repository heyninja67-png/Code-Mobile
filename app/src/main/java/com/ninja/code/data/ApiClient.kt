package com.ninja.code.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okio.BufferedSource
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

class ApiClient {
    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(240, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .callTimeout(300, TimeUnit.SECONDS)
        .build()

    suspend fun fetchModels(settings: ProviderSettings, apiKey: String): List<String> = withContext(Dispatchers.IO) {
        val url = modelsUrl(settings)
        val builder = requestBuilder(settings, apiKey, url)
        if (settings.format == ApiFormat.ANTHROPIC_MESSAGES) {
            builder.header("anthropic-version", "2023-06-01")
        }
        val request = builder.get().build()
        client.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) throw ApiException(response.code, errorMessage(body, response.code))
            val data = JSONObject(body).optJSONArray("data") ?: JSONArray()
            buildList {
                for (index in 0 until data.length()) {
                    val item = data.optJSONObject(index) ?: continue
                    val id = item.optString("id").trim()
                    if (id.isNotEmpty()) add(id)
                }
            }.distinct().sorted()
        }
    }

    suspend fun streamChat(
        settings: ProviderSettings,
        apiKey: String,
        apiMessages: List<JSONObject>,
        onDelta: (String) -> Unit
    ): String = withContext(Dispatchers.IO) {
        if (settings.format == ApiFormat.ANTHROPIC_MESSAGES) {
            streamAnthropic(settings, apiKey, apiMessages, onDelta)
        } else {
            streamOpenAi(settings, apiKey, apiMessages, onDelta)
        }
    }

    suspend fun completeWithTools(
        settings: ProviderSettings,
        apiKey: String,
        apiMessages: List<JSONObject>,
        tools: JSONArray
    ): AgentCompletion = withContext(Dispatchers.IO) {
        require(settings.format == ApiFormat.OPENAI_CHAT) { "Workspace tools require an OpenAI-compatible provider." }
        val payload = JSONObject()
            .put("model", settings.model)
            .put("messages", JSONArray(apiMessages))
            .put("tools", tools)
            .put("tool_choice", "auto")
            .put("temperature", 0.2)
            .put("max_tokens", 4096)
            .put("stream", false)
        val request = requestBuilder(settings, apiKey, chatUrl(settings))
            .post(payload.toString().toRequestBody(JSON_MEDIA))
            .build()
        client.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) throw ApiException(response.code, errorMessage(raw, response.code))
            val root = JSONObject(raw)
            val choice = root.optJSONArray("choices")?.optJSONObject(0)
                ?: throw IOException("The provider returned no choices.")
            val message = choice.optJSONObject("message") ?: JSONObject()
            val text = contentAsText(message.opt("content"))
            val rawCalls = message.optJSONArray("tool_calls")
            val calls = buildList {
                if (rawCalls != null) {
                    for (index in 0 until rawCalls.length()) {
                        val item = rawCalls.optJSONObject(index) ?: continue
                        val function = item.optJSONObject("function") ?: continue
                        val name = function.optString("name")
                        if (name.isBlank()) continue
                        add(
                            ToolCall(
                                id = item.optString("id").ifBlank { "call_$index" },
                                name = name,
                                arguments = function.optString("arguments", "{}")
                            )
                        )
                    }
                }
            }
            AgentCompletion(text, calls, rawCalls?.toString())
        }
    }

    private fun streamOpenAi(
        settings: ProviderSettings,
        apiKey: String,
        apiMessages: List<JSONObject>,
        onDelta: (String) -> Unit
    ): String {
        val payload = JSONObject()
            .put("model", settings.model)
            .put("messages", JSONArray(apiMessages))
            .put("temperature", 0.25)
            .put("max_tokens", 4096)
            .put("stream", true)
        val request = requestBuilder(settings, apiKey, chatUrl(settings))
            .addHeader("Accept", "text/event-stream")
            .post(payload.toString().toRequestBody(JSON_MEDIA))
            .build()

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                val raw = response.body?.string().orEmpty()
                throw ApiException(response.code, errorMessage(raw, response.code))
            }
            val source = response.body?.source() ?: throw IOException("Empty response body.")
            val fullText = StringBuilder()
            readSse(source) { data ->
                if (data == "[DONE]") return@readSse
                val json = runCatching { JSONObject(data) }.getOrNull() ?: return@readSse
                val delta = json.optJSONArray("choices")?.optJSONObject(0)?.optJSONObject("delta")
                    ?: return@readSse
                val text = contentAsText(delta.opt("content"))
                if (text.isNotEmpty()) {
                    fullText.append(text)
                    onDelta(text)
                }
            }
            return fullText.toString()
        }
    }

    private fun streamAnthropic(
        settings: ProviderSettings,
        apiKey: String,
        apiMessages: List<JSONObject>,
        onDelta: (String) -> Unit
    ): String {
        val messages = JSONArray()
        apiMessages.filter { it.optString("role") == "user" || it.optString("role") == "assistant" }
            .forEach { original ->
                messages.put(
                    JSONObject()
                        .put("role", original.optString("role"))
                        .put("content", original.optString("content"))
                )
            }
        val system = apiMessages.firstOrNull { it.optString("role") == "system" }?.optString("content")
        val payload = JSONObject()
            .put("model", settings.model)
            .put("max_tokens", 4096)
            .put("messages", messages)
            .put("stream", true)
            .put("temperature", 0.25)
        if (!system.isNullOrBlank()) payload.put("system", system)
        val request = requestBuilder(settings, apiKey, messagesUrl(settings))
            .addHeader("anthropic-version", "2023-06-01")
            .addHeader("Accept", "text/event-stream")
            .post(payload.toString().toRequestBody(JSON_MEDIA))
            .build()

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                val raw = response.body?.string().orEmpty()
                throw ApiException(response.code, errorMessage(raw, response.code))
            }
            val source = response.body?.source() ?: throw IOException("Empty response body.")
            val fullText = StringBuilder()
            readSse(source) { data ->
                val json = runCatching { JSONObject(data) }.getOrNull() ?: return@readSse
                val delta = json.optJSONObject("delta") ?: return@readSse
                if (delta.optString("type") == "text_delta") {
                    val text = delta.optString("text")
                    if (text.isNotEmpty()) {
                        fullText.append(text)
                        onDelta(text)
                    }
                }
            }
            return fullText.toString()
        }
    }

    private fun readSse(source: BufferedSource, onData: (String) -> Unit) {
        while (!source.exhausted()) {
            val line = source.readUtf8Line() ?: break
            if (!line.startsWith("data:")) continue
            val data = line.removePrefix("data:").trim()
            if (data.isEmpty()) continue
            if (data == "[DONE]") break
            onData(data)
        }
    }

    private fun requestBuilder(settings: ProviderSettings, apiKey: String, url: String): Request.Builder {
        val builder = Request.Builder()
            .url(url)
            .header("Content-Type", "application/json")
        if (settings.format == ApiFormat.ANTHROPIC_MESSAGES) {
            builder.header("x-api-key", apiKey)
        } else {
            builder.header("Authorization", "Bearer $apiKey")
            if (settings.providerId == "openrouter") {
                builder.header("X-Title", "Code Mobile")
            }
        }
        return builder
    }

    private fun chatUrl(settings: ProviderSettings): String = settings.baseUrl.trimEnd('/') + "/chat/completions"

    private fun messagesUrl(settings: ProviderSettings): String {
        val base = settings.baseUrl.trimEnd('/')
        return if (base.endsWith("/v1")) "$base/messages" else "$base/v1/messages"
    }

    private fun modelsUrl(settings: ProviderSettings): String {
        val base = settings.baseUrl.trimEnd('/')
        return if (base.endsWith("/v1")) "$base/models" else "$base/v1/models"
    }

    private fun contentAsText(value: Any?): String = when (value) {
        is String -> value
        is JSONArray -> buildString {
            for (index in 0 until value.length()) {
                val part = value.optJSONObject(index) ?: continue
                append(part.optString("text"))
            }
        }
        else -> ""
    }

    private fun errorMessage(raw: String, status: Int): String {
        val parsed = runCatching { JSONObject(raw) }.getOrNull()
        val error = parsed?.opt("error")
        val message = when (error) {
            is JSONObject -> error.optString("message")
            is String -> error
            else -> parsed?.optString("message").orEmpty()
        }
        return message.ifBlank { raw.take(700).ifBlank { "HTTP $status" } }
    }

    companion object {
        private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
    }
}

class ApiException(val statusCode: Int, message: String) : IOException(message)
