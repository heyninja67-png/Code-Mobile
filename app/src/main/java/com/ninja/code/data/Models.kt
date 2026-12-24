package com.ninja.code.data

import kotlinx.coroutines.CompletableDeferred
import java.util.UUID

enum class ApiFormat { OPENAI_CHAT, ANTHROPIC_MESSAGES }
enum class AppScreen { SESSIONS, NEW_SESSION, CHAT }

data class ProviderSettings(
    val providerId: String = "openrouter",
    val displayName: String = "OpenRouter",
    val baseUrl: String = "https://openrouter.ai/api/v1",
    val model: String = "openrouter/free",
    val format: ApiFormat = ApiFormat.OPENAI_CHAT,
    val enableWorkspaceTools: Boolean = true
)

data class ProviderPreset(
    val id: String,
    val name: String,
    val baseUrl: String,
    val model: String,
    val format: ApiFormat = ApiFormat.OPENAI_CHAT,
    val hint: String
)

data class StoredMessage(
    val id: String = UUID.randomUUID().toString(),
    val role: String,
    val content: String,
    val timestamp: Long = System.currentTimeMillis(),
    val toolCallId: String? = null,
    val toolCallsJson: String? = null
)

data class CodeSession(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val providerName: String,
    val model: String,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val messages: List<StoredMessage> = emptyList()
)

data class ToolCall(
    val id: String,
    val name: String,
    val arguments: String
)

data class AgentCompletion(
    val text: String,
    val toolCalls: List<ToolCall>,
    val rawToolCalls: String?
)

data class PendingFileChange(
    val path: String,
    val oldPreview: String,
    val newPreview: String,
    val deferred: CompletableDeferred<Boolean>
)

data class CodeUiState(
    val screen: AppScreen = AppScreen.SESSIONS,
    val activeSessionId: String? = null,
    val sessions: List<CodeSession> = emptyList(),
    val draft: String = "",
    val settings: ProviderSettings = ProviderSettings(),
    val hasApiKey: Boolean = false,
    val isGenerating: Boolean = false,
    val statusMessage: String? = null,
    val connectionMessage: String? = null,
    val availableModels: List<String> = emptyList(),
    val workspaceUri: String? = null,
    val workspaceName: String? = null,
    val attachedFileName: String? = null,
    val attachedFileContent: String? = null,
    val pendingChange: PendingFileChange? = null
) {
    val activeSession: CodeSession?
        get() = sessions.firstOrNull { it.id == activeSessionId }
}
