package com.ninja.code.data

import org.json.JSONArray
import org.json.JSONObject

object ApiMessageMapper {
    fun toJson(message: StoredMessage): JSONObject {
        val content: Any = if (message.role == "assistant" && message.toolCallsJson != null && message.content.isBlank()) {
            JSONObject.NULL
        } else {
            message.content
        }
        val json = JSONObject()
            .put("role", message.role)
            .put("content", content)
        message.toolCallId?.let { json.put("tool_call_id", it) }
        message.toolCallsJson?.let { raw ->
            runCatching { JSONArray(raw) }.getOrNull()?.let { json.put("tool_calls", it) }
        }
        return json
    }

    fun fromSession(session: CodeSession, systemPrompt: String): List<JSONObject> {
        val result = mutableListOf(JSONObject().put("role", "system").put("content", systemPrompt))
        session.messages.takeLast(36).forEach { result += toJson(it) }
        return result
    }
}
