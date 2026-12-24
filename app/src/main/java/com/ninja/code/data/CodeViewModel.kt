package com.ninja.code.data

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ninja.code.workspace.WorkspaceRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.util.UUID

class CodeViewModel(application: Application) : AndroidViewModel(application) {
    private val store = LocalStore(application)
    private val vault = SecureKeyVault(application)
    private val api = ApiClient()
    private val workspace = WorkspaceRepository(application)

    private val initialSettings = store.loadSettings()
    private val savedSessions = store.loadSessions()
    private val savedWorkspace = store.loadWorkspaceUri()
    private val _state = MutableStateFlow(
        CodeUiState(
            screen = if (savedSessions.isEmpty()) AppScreen.NEW_SESSION else AppScreen.SESSIONS,
            sessions = savedSessions,
            settings = initialSettings,
            hasApiKey = vault.hasKey(initialSettings.providerId),
            workspaceUri = savedWorkspace,
            workspaceName = savedWorkspace?.let { uri ->
                runCatching { workspace.displayName(Uri.parse(uri)) }.getOrNull()
            }
        )
    )
    val state: StateFlow<CodeUiState> = _state.asStateFlow()

    fun setScreen(screen: AppScreen) {
        _state.update { it.copy(screen = screen, statusMessage = null) }
    }

    fun startNewSession() {
        _state.update {
            it.copy(
                screen = AppScreen.NEW_SESSION,
                activeSessionId = null,
                draft = "",
                attachedFileName = null,
                attachedFileContent = null,
                statusMessage = null
            )
        }
    }

    fun openSession(id: String) {
        _state.update { it.copy(screen = AppScreen.CHAT, activeSessionId = id, statusMessage = null) }
    }

    fun returnToSessions() {
        _state.update {
            it.copy(
                screen = AppScreen.SESSIONS,
                activeSessionId = null,
                statusMessage = null,
                attachedFileName = null,
                attachedFileContent = null
            )
        }
    }

    fun updateDraft(value: String) {
        _state.update { it.copy(draft = value) }
    }

    fun selectProvider(providerId: String): ProviderSettings {
        return ProviderCatalog.settingsFor(providerId)
    }

    fun saveSettings(settings: ProviderSettings, apiKey: String) {
        val normalized = settings.copy(
            displayName = ProviderCatalog.find(settings.providerId)?.name ?: settings.displayName.ifBlank { "Custom provider" },
            baseUrl = settings.baseUrl.trim().trimEnd('/'),
            model = settings.model.trim()
        )
        if (apiKey.isNotBlank()) vault.save(normalized.providerId, apiKey.trim())
        store.saveSettings(normalized)
        _state.update {
            it.copy(
                settings = normalized,
                hasApiKey = vault.hasKey(normalized.providerId),
                connectionMessage = if (apiKey.isNotBlank()) "API key saved securely on this device." else it.connectionMessage,
                availableModels = emptyList()
            )
        }
    }

    fun removeCurrentKey() {
        val id = _state.value.settings.providerId
        vault.remove(id)
        _state.update { it.copy(hasApiKey = false, connectionMessage = "API key removed from this device.") }
    }

    fun testConnection(settings: ProviderSettings, apiKeyInput: String) {
        val key = apiKeyInput.trim().ifBlank { vault.read(settings.providerId).orEmpty() }
        if (key.isBlank()) {
            _state.update { it.copy(connectionMessage = "Add an API key before testing the connection.") }
            return
        }
        if (settings.baseUrl.isBlank()) {
            _state.update { it.copy(connectionMessage = "Enter the API endpoint first.") }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(connectionMessage = "Checking provider…", availableModels = emptyList()) }
            try {
                val models = api.fetchModels(settings, key)
                _state.update {
                    it.copy(
                        availableModels = models,
                        connectionMessage = if (models.isNotEmpty()) "Connected. ${models.size} models available." else "Connected, but this provider did not return a model list."
                    )
                }
            } catch (error: Exception) {
                _state.update { it.copy(connectionMessage = "Connection failed: ${error.message ?: "unknown error"}") }
            }
        }
    }

    fun setWorkspace(uri: Uri) {
        val context = getApplication<Application>()
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                uri,
                android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
        }
        val name = runCatching { workspace.displayName(uri) }.getOrDefault("Workspace")
        store.saveWorkspaceUri(uri.toString())
        _state.update { it.copy(workspaceUri = uri.toString(), workspaceName = name, statusMessage = "Workspace connected: $name") }
    }

    fun attachFile(uri: Uri) {
        viewModelScope.launch {
            try {
                val resolver = getApplication<Application>().contentResolver
                val name = resolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                } ?: "attached-file.txt"
                val content = withContext(Dispatchers.IO) {
                    resolver.openInputStream(uri)?.use { input ->
                        val output = java.io.ByteArrayOutputStream()
                        val buffer = ByteArray(4096)
                        var total = 0
                        while (true) {
                            val count = input.read(buffer)
                            if (count < 0) break
                            total += count
                            if (total > 96 * 1024) throw IllegalArgumentException("Keep attachments under 96 KB.")
                            output.write(buffer, 0, count)
                        }
                        String(output.toByteArray(), Charsets.UTF_8)
                    } ?: throw IllegalArgumentException("Could not read this file.")
                }
                _state.update { it.copy(attachedFileName = name, attachedFileContent = content, statusMessage = "Attached $name") }
            } catch (error: Exception) {
                _state.update { it.copy(statusMessage = "Could not attach file: ${error.message}") }
            }
        }
    }

    fun removeAttachment() {
        _state.update { it.copy(attachedFileName = null, attachedFileContent = null) }
    }

    fun sendPrompt() {
        val current = _state.value
        if (current.isGenerating) return
        val typed = current.draft.trim()
        if (typed.isEmpty() && current.attachedFileContent.isNullOrBlank()) return

        val key = vault.read(current.settings.providerId)
        if (key.isNullOrBlank()) {
            _state.update { it.copy(statusMessage = "Add your provider API key in Settings to start a session.") }
            return
        }
        if (current.settings.baseUrl.isBlank() || current.settings.model.isBlank()) {
            _state.update { it.copy(statusMessage = "Complete the API endpoint and model in Settings.") }
            return
        }

        val visibleText = typed.ifBlank { "Please inspect the attached file." }
        val promptForApi = buildString {
            append(visibleText)
            val fileName = current.attachedFileName
            val fileContent = current.attachedFileContent
            if (fileName != null && fileContent != null) {
                append("\n\nAttached file: ").append(fileName).append("\n")
                append("```text\n").append(fileContent).append("\n```")
            }
        }
        val existing = current.activeSession
        val newSession = existing ?: CodeSession(
            title = visibleText.lineSequence().firstOrNull()?.take(48)?.ifBlank { "New session" } ?: "New session",
            providerName = current.settings.displayName,
            model = current.settings.model
        )
        val userLine = StoredMessage(role = "user", content = promptForApi)
        val updatedSession = newSession.copy(
            title = if (newSession.messages.isEmpty()) visibleText.lineSequence().firstOrNull()?.take(48)?.ifBlank { "New session" } ?: "New session" else newSession.title,
            providerName = current.settings.displayName,
            model = current.settings.model,
            updatedAt = System.currentTimeMillis(),
            messages = newSession.messages + userLine
        )
        val sessions = listOf(updatedSession) + current.sessions.filterNot { it.id == updatedSession.id }
        store.saveSessions(sessions)
        _state.update {
            it.copy(
                screen = AppScreen.CHAT,
                activeSessionId = updatedSession.id,
                sessions = sessions,
                draft = "",
                attachedFileName = null,
                attachedFileContent = null,
                isGenerating = true,
                statusMessage = if (it.settings.enableWorkspaceTools && it.workspaceUri != null && it.settings.format == ApiFormat.OPENAI_CHAT) "Preparing workspace tools…" else null
            )
        }

        viewModelScope.launch {
            try {
                val toolsEnabled = current.settings.enableWorkspaceTools && current.workspaceUri != null && current.settings.format == ApiFormat.OPENAI_CHAT
                if (toolsEnabled) {
                    runAgent(updatedSession.id, current.settings, key, Uri.parse(current.workspaceUri!!))
                } else {
                    runChat(updatedSession.id, current.settings, key)
                }
            } catch (error: Exception) {
                appendAssistant(updatedSession.id, "Request failed: ${error.message ?: "unknown error"}")
            } finally {
                _state.update { it.copy(isGenerating = false, statusMessage = null, pendingChange = null) }
            }
        }
    }

    fun resolveFileChange(approved: Boolean) {
        val pending = _state.value.pendingChange ?: return
        pending.deferred.complete(approved)
        _state.update { it.copy(pendingChange = null, statusMessage = if (approved) "Applying approved change…" else "Change rejected.") }
    }

    private suspend fun runChat(sessionId: String, settings: ProviderSettings, key: String) {
        val messages = messagesFor(sessionId, settings)
        appendAssistant(sessionId, "")
        api.streamChat(settings, key, messages) { delta ->
            appendToLastAssistant(sessionId, delta)
        }
        val session = findSession(sessionId) ?: return
        if (session.messages.lastOrNull()?.role == "assistant" && session.messages.last().content.isBlank()) {
            updateLastAssistant(sessionId, "The provider returned an empty response.")
        }
        persist()
    }

    private suspend fun runAgent(sessionId: String, settings: ProviderSettings, key: String, workspaceUri: Uri) {
        var round = 0
        while (round < 10) {
            round++
            val session = findSession(sessionId) ?: return
            _state.update { it.copy(statusMessage = if (round == 1) "Reading the workspace…" else "Working through tool results…") }
            val completion = api.completeWithTools(
                settings,
                key,
                messagesFor(sessionId, settings, agent = true),
                ToolDefinitions.create()
            )
            if (completion.toolCalls.isEmpty()) {
                if (completion.text.isNotBlank()) appendAssistant(sessionId, completion.text)
                else appendAssistant(sessionId, "The model returned no text. Try a model with tool-calling support.")
                return
            }

            addMessage(
                sessionId,
                StoredMessage(
                    role = "assistant",
                    content = completion.text,
                    toolCallsJson = completion.rawToolCalls
                )
            )

            for (call in completion.toolCalls) {
                _state.update { it.copy(statusMessage = toolStatus(call.name)) }
                val result = executeTool(workspaceUri, call)
                addMessage(sessionId, StoredMessage(role = "tool", content = result, toolCallId = call.id))
            }
        }
        appendAssistant(sessionId, "I paused after 10 tool rounds to keep this session bounded. Review the workspace and send the next instruction to continue.")
    }

    private suspend fun executeTool(uri: Uri, call: ToolCall): String {
        return try {
            val args = JSONObject(call.arguments)
            when (call.name) {
                "list_files" -> withContext(Dispatchers.IO) {
                    workspace.listFiles(uri, args.optString("path"))
                }
                "read_file" -> withContext(Dispatchers.IO) {
                    workspace.readFile(uri, args.getString("path"))
                }
                "search_files" -> withContext(Dispatchers.IO) {
                    workspace.searchFiles(uri, args.getString("query"), args.optString("path"))
                }
                "write_file" -> {
                    val path = args.getString("path")
                    val content = args.getString("content")
                    val oldResult = withContext(Dispatchers.IO) {
                        runCatching { workspace.readFile(uri, path) }
                    }
                    val exists = withContext(Dispatchers.IO) { workspace.fileExists(uri, path) }
                    if (exists && oldResult.isFailure) {
                        throw IllegalStateException("Cannot safely overwrite this file because it could not be read within the mobile text-tool limits.")
                    }
                    val old = oldResult.getOrNull().orEmpty()
                    val deferred = CompletableDeferred<Boolean>()
                    _state.update {
                        it.copy(
                            statusMessage = "Waiting for permission to edit $path",
                            pendingChange = PendingFileChange(
                                path = path,
                                oldPreview = if (exists && old.isBlank()) "(empty file)" else old.take(2200),
                                newPreview = content.take(3600),
                                deferred = deferred
                            )
                        )
                    }
                    val approved = deferred.await()
                    if (!approved) "User rejected the proposed change. Do not retry the same write unless the user asks." else {
                        withContext(Dispatchers.IO) { workspace.writeFile(uri, path, content) }
                    }
                }
                else -> "Unknown tool: ${call.name}"
            }
        } catch (error: Exception) {
            "Tool error: ${error.message ?: "operation failed"}"
        }
    }

    private fun messagesFor(sessionId: String, settings: ProviderSettings, agent: Boolean = false): List<JSONObject> {
        val session = findSession(sessionId) ?: return emptyList()
        val system = if (agent) {
            "You are Code Mobile, a cautious coding agent operating inside one user-selected Android folder. " +
                "Use list_files, read_file and search_files before editing. Use write_file for complete file contents only. " +
                "Every write requires the user's approval in the app. Stay inside the selected workspace; never request absolute paths or parent traversal. " +
                "There is deliberately no shell/terminal tool, so never claim that you ran tests, compiled the app, or executed commands. " +
                "Prefer small, focused edits, explain important changes, and ask before broad refactors. The active model is ${settings.model}."
        } else {
            "You are Code Mobile, a helpful coding assistant. Give practical, accurate coding help. " +
                "Do not claim to have edited or executed files unless a workspace tool actually did so."
        }
        return ApiMessageMapper.fromSession(session, system)
    }

    private fun toolStatus(name: String): String = when (name) {
        "list_files" -> "Inspecting project files…"
        "read_file" -> "Reading source file…"
        "search_files" -> "Searching the workspace…"
        "write_file" -> "Preparing a file change…"
        else -> "Using workspace tool…"
    }

    private fun appendAssistant(sessionId: String, content: String) {
        addMessage(sessionId, StoredMessage(role = "assistant", content = content))
    }

    private fun appendToLastAssistant(sessionId: String, delta: String) {
        updateSession(sessionId) { session ->
            val last = session.messages.lastOrNull()
            if (last?.role == "assistant") {
                session.copy(
                    updatedAt = System.currentTimeMillis(),
                    messages = session.messages.dropLast(1) + last.copy(content = last.content + delta)
                )
            } else {
                session.copy(
                    updatedAt = System.currentTimeMillis(),
                    messages = session.messages + StoredMessage(role = "assistant", content = delta)
                )
            }
        }
    }

    private fun updateLastAssistant(sessionId: String, content: String) {
        updateSession(sessionId) { session ->
            val last = session.messages.lastOrNull()
            if (last?.role == "assistant") session.copy(messages = session.messages.dropLast(1) + last.copy(content = content)) else session
        }
    }

    private fun addMessage(sessionId: String, message: StoredMessage) {
        updateSession(sessionId) { session ->
            session.copy(updatedAt = System.currentTimeMillis(), messages = session.messages + message)
        }
    }

    private fun updateSession(sessionId: String, transform: (CodeSession) -> CodeSession) {
        _state.update { current ->
            val changed = current.sessions.map { if (it.id == sessionId) transform(it) else it }
                .sortedByDescending { it.updatedAt }
            val next = current.copy(sessions = changed)
            store.saveSessions(changed)
            next
        }
    }

    private fun findSession(sessionId: String): CodeSession? = _state.value.sessions.firstOrNull { it.id == sessionId }

    private fun persist() = store.saveSessions(_state.value.sessions)
}
