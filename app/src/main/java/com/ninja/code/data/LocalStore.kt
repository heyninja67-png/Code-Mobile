package com.ninja.code.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

class LocalStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("code_mobile_local", Context.MODE_PRIVATE)

    fun loadSettings(): ProviderSettings {
        val raw = prefs.getString("settings", null) ?: return ProviderCatalog.settingsFor("openrouter")
        return try {
            val json = JSONObject(raw)
            val providerId = json.optString("providerId", "openrouter")
            val defaults = ProviderCatalog.settingsFor(providerId)
            ProviderSettings(
                providerId = providerId,
                displayName = json.optString("displayName", defaults.displayName),
                baseUrl = json.optString("baseUrl", defaults.baseUrl),
                model = json.optString("model", defaults.model),
                format = runCatching { ApiFormat.valueOf(json.optString("format", defaults.format.name)) }
                    .getOrDefault(defaults.format),
                enableWorkspaceTools = json.optBoolean("enableWorkspaceTools", defaults.enableWorkspaceTools)
            )
        } catch (_: Exception) {
            ProviderCatalog.settingsFor("openrouter")
        }
    }

    fun saveSettings(settings: ProviderSettings) {
        val json = JSONObject()
            .put("providerId", settings.providerId)
            .put("displayName", settings.displayName)
            .put("baseUrl", settings.baseUrl)
            .put("model", settings.model)
            .put("format", settings.format.name)
            .put("enableWorkspaceTools", settings.enableWorkspaceTools)
        prefs.edit().putString("settings", json.toString()).apply()
    }

    fun loadWorkspaceUri(): String? = prefs.getString("workspace_uri", null)

    fun saveWorkspaceUri(uri: String?) {
        prefs.edit().putString("workspace_uri", uri).apply()
    }

    fun loadSessions(): List<CodeSession> {
        val raw = prefs.getString("sessions", null) ?: return emptyList()
        return try {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val item = array.optJSONObject(i) ?: continue
                    val messagesJson = item.optJSONArray("messages") ?: JSONArray()
                    val messages = buildList {
                        for (j in 0 until messagesJson.length()) {
                            val message = messagesJson.optJSONObject(j) ?: continue
                            add(
                                StoredMessage(
                                    id = message.optString("id"),
                                    role = message.optString("role"),
                                    content = message.optString("content"),
                                    timestamp = message.optLong("timestamp", System.currentTimeMillis()),
                                    toolCallId = message.optString("toolCallId").takeIf { it.isNotBlank() },
                                    toolCallsJson = message.optString("toolCallsJson").takeIf { it.isNotBlank() }
                                )
                            )
                        }
                    }
                    add(
                        CodeSession(
                            id = item.optString("id"),
                            title = item.optString("title", "New session"),
                            providerName = item.optString("providerName", "Provider"),
                            model = item.optString("model", ""),
                            createdAt = item.optLong("createdAt", System.currentTimeMillis()),
                            updatedAt = item.optLong("updatedAt", System.currentTimeMillis()),
                            messages = messages
                        )
                    )
                }
            }.sortedByDescending { it.updatedAt }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveSessions(sessions: List<CodeSession>) {
        val array = JSONArray()
        sessions.sortedByDescending { it.updatedAt }.take(100).forEach { session ->
            val messages = JSONArray()
            session.messages.forEach { message ->
                messages.put(
                    JSONObject()
                        .put("id", message.id)
                        .put("role", message.role)
                        .put("content", message.content)
                        .put("timestamp", message.timestamp)
                        .put("toolCallId", message.toolCallId)
                        .put("toolCallsJson", message.toolCallsJson)
                )
            }
            array.put(
                JSONObject()
                    .put("id", session.id)
                    .put("title", session.title)
                    .put("providerName", session.providerName)
                    .put("model", session.model)
                    .put("createdAt", session.createdAt)
                    .put("updatedAt", session.updatedAt)
                    .put("messages", messages)
            )
        }
        prefs.edit().putString("sessions", array.toString()).apply()
    }
}
