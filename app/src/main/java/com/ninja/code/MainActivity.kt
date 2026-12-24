package com.ninja.code

import android.net.Uri
import android.content.Intent
import android.speech.RecognizerIntent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowBack
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Divider
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.rememberDrawerState
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ninja.code.data.ApiFormat
import com.ninja.code.data.AppScreen
import com.ninja.code.data.CodeSession
import com.ninja.code.data.CodeUiState
import com.ninja.code.data.CodeViewModel
import com.ninja.code.data.ProviderCatalog
import com.ninja.code.data.ProviderSettings
import com.ninja.code.data.StoredMessage
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val Page = Color(0xFFFCFCFB)
private val Ink = Color(0xFF22211F)
private val Muted = Color(0xFF96928B)
private val Line = Color(0xFFECEAE6)
private val Soft = Color(0xFFF5F4F1)
private val Coral = Color(0xFFD97856)
private val CoralDark = Color(0xFFB95D3E)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = lightColorScheme(
                primary = Coral,
                onPrimary = Color.White,
                background = Page,
                surface = Color.White,
                onSurface = Ink,
                onBackground = Ink,
                outline = Line
            )) {
                CodeMobileApp()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CodeMobileApp(vm: CodeViewModel = viewModel()) {
    val state by vm.state.collectAsState()
    val drawerScope = rememberCoroutineScope()
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    var settingsOpen by remember { mutableStateOf(false) }

    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri: Uri? ->
        uri?.let(vm::setWorkspace)
    }
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        uri?.let(vm::attachFile)
    }
    val voiceLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            val spoken = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull().orEmpty()
            if (spoken.isNotBlank()) vm.updateDraft(listOf(state.draft, spoken).filter { it.isNotBlank() }.joinToString(" "))
        }
    }

    ModalNavigationDrawer(
        drawerContent = {
            ModalDrawerSheet(
                modifier = Modifier.fillMaxWidth(0.88f),
                drawerContainerColor = Color.White
            ) {
                Column(Modifier.fillMaxSize().padding(horizontal = 22.dp, vertical = 24.dp)) {
                    Text("Code", color = Ink, fontFamily = FontFamily.Serif, fontSize = 34.sp)
                    Text("MOBILE CODING", color = Muted, fontSize = 10.sp, letterSpacing = 1.8.sp)
                    Spacer(Modifier.height(24.dp))
                    DrawerAction("New session", "Start a fresh task") {
                        vm.startNewSession()
                        drawerScope.launch { drawerState.close() }
                    }
                    DrawerAction("All sessions", "Your recent coding tasks") {
                        vm.returnToSessions()
                        drawerScope.launch { drawerState.close() }
                    }
                    DrawerAction("Choose workspace", state.workspaceName ?: "Select a project folder") {
                        folderPicker.launch(null)
                        drawerScope.launch { drawerState.close() }
                    }
                    Spacer(Modifier.height(18.dp))
                    Divider(color = Line)
                    Spacer(Modifier.height(16.dp))
                    Text("RECENT", color = Muted, fontSize = 10.sp, letterSpacing = 1.6.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(8.dp))
                    if (state.sessions.isEmpty()) {
                        Text("No sessions yet", color = Muted, fontSize = 13.sp, modifier = Modifier.padding(vertical = 12.dp))
                    } else {
                        state.sessions.take(12).forEach { session ->
                            DrawerSession(session) {
                                vm.openSession(session.id)
                                drawerScope.launch { drawerState.close() }
                            }
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    Text("Independent mobile client · not affiliated with Anthropic", color = Muted, fontSize = 10.sp)
                }
            }
        },
        drawerState = drawerState,
        modifier = Modifier.background(Page)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Page)
                .statusBarsPadding()
        ) {
            Header(
                state = state,
                onMenu = { drawerScope.launch { drawerState.open() } },
                onBack = { vm.returnToSessions() },
                onNew = { vm.startNewSession() },
                onSettings = { settingsOpen = true }
            )

            when (state.screen) {
                AppScreen.SESSIONS -> SessionsScreen(
                    state = state,
                    onOpen = vm::openSession,
                    onNew = vm::startNewSession
                )
                AppScreen.NEW_SESSION -> NewSessionScreen()
                AppScreen.CHAT -> ChatScreen(state = state)
            }

            if (state.screen != AppScreen.SESSIONS) {
                state.statusMessage?.let { message ->
                    Text(
                        message,
                        color = Muted,
                        fontSize = 11.sp,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 4.dp),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                PromptComposer(
                    state = state,
                    onDraftChange = vm::updateDraft,
                    onSend = vm::sendPrompt,
                    onAttach = { filePicker.launch(arrayOf("text/*", "application/json", "application/xml")) },
                    onFolder = { folderPicker.launch(null) },
                    onSettings = { settingsOpen = true },
                    onRemoveAttachment = vm::removeAttachment,
                    onVoice = {
                        voiceLauncher.launch(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault().toLanguageTag())
                            putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak your coding request")
                        })
                    }
                )
            } else {
                state.statusMessage?.let { message ->
                    Text(message, color = Muted, fontSize = 11.sp, modifier = Modifier.padding(horizontal = 22.dp, vertical = 8.dp))
                }
            }
        }
    }

    if (settingsOpen) {
        ModalBottomSheet(
            onDismissRequest = { settingsOpen = false },
            containerColor = Color.White
        ) {
            SettingsPanel(
                state = state,
                onSave = { settings, key ->
                    vm.saveSettings(settings, key)
                    settingsOpen = false
                },
                onTest = vm::testConnection,
                onRemoveKey = vm::removeCurrentKey,
                onChooseWorkspace = { folderPicker.launch(null) }
            )
        }
    }

    state.pendingChange?.let { change ->
        AlertDialog(
            onDismissRequest = { vm.resolveFileChange(false) },
            title = { Text("Allow this file change?", color = Ink, fontWeight = FontWeight.SemiBold) },
            text = {
                Column(Modifier.heightIn(max = 390.dp).verticalScroll(rememberScrollState())) {
                    Text(change.path, color = CoralDark, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(10.dp))
                    if (change.oldPreview.isNotBlank()) {
                        Text("CURRENT CONTENT", color = Muted, fontSize = 9.sp, letterSpacing = 1.2.sp)
                        Text(change.oldPreview, color = Muted, fontSize = 10.sp, lineHeight = 15.sp, fontFamily = FontFamily.Monospace)
                        Spacer(Modifier.height(12.dp))
                    } else {
                        Text("This will create a new file.", color = Muted, fontSize = 11.sp)
                    }
                    Text("PROPOSED CONTENT", color = Muted, fontSize = 9.sp, letterSpacing = 1.2.sp)
                    Text(change.newPreview, color = Ink, fontSize = 10.sp, lineHeight = 15.sp, fontFamily = FontFamily.Monospace)
                    if (change.newPreview.length >= 3600) Text("Preview shortened.", color = Muted, fontSize = 10.sp)
                }
            },
            confirmButton = {
                Button(onClick = { vm.resolveFileChange(true) }, colors = ButtonDefaults.buttonColors(containerColor = Coral)) {
                    Text("Approve write")
                }
            },
            dismissButton = {
                TextButton(onClick = { vm.resolveFileChange(false) }) { Text("Reject", color = Ink) }
            },
            containerColor = Color.White
        )
    }
}

@Composable
private fun Header(
    state: CodeUiState,
    onMenu: () -> Unit,
    onBack: () -> Unit,
    onNew: () -> Unit,
    onSettings: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().height(62.dp).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        when (state.screen) {
            AppScreen.SESSIONS -> {
                IconButton(onClick = onMenu) { Icon(Icons.Outlined.Menu, contentDescription = "Open navigation", tint = Ink) }
                Text("Code", color = Ink, fontFamily = FontFamily.Serif, fontSize = 34.sp, modifier = Modifier.weight(1f))
                IconButton(onClick = onNew) { Icon(Icons.Outlined.Add, contentDescription = "New session", tint = Ink) }
                IconButton(onClick = onSettings) { Icon(Icons.Outlined.Settings, contentDescription = "Settings", tint = Ink) }
            }
            AppScreen.NEW_SESSION -> {
                IconButton(onClick = onBack) { Icon(Icons.Outlined.ArrowBack, contentDescription = "Back", tint = Ink) }
                Text("New session", color = Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                IconButton(onClick = onSettings) { Icon(Icons.Outlined.Settings, contentDescription = "Settings", tint = Muted) }
            }
            AppScreen.CHAT -> {
                IconButton(onClick = onBack) { Icon(Icons.Outlined.ArrowBack, contentDescription = "Back", tint = Ink) }
                Text(
                    state.activeSession?.title ?: "Session",
                    color = Ink,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onSettings) { Icon(Icons.Outlined.Settings, contentDescription = "Settings", tint = Muted) }
            }
        }
    }
}

@Composable
private fun SessionsScreen(state: CodeUiState, onOpen: (String) -> Unit, onNew: () -> Unit) {
    if (state.sessions.isEmpty()) {
        Box(Modifier.fillMaxSize().navigationBarsPadding(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Image(painterResource(R.drawable.pixel_mascot), contentDescription = "Code Mobile mascot", modifier = Modifier.size(120.dp))
                Spacer(Modifier.height(16.dp))
                Text("A clean slate.", color = Ink, fontFamily = FontFamily.Serif, fontSize = 22.sp)
                Text("Start a coding session when you're ready.", color = Muted, fontSize = 12.sp)
                Spacer(Modifier.height(18.dp))
                TextButton(onClick = onNew) { Text("New session", color = CoralDark) }
            }
        }
    } else {
        Column(Modifier.fillMaxSize().navigationBarsPadding().padding(horizontal = 22.dp)) {
            Spacer(Modifier.height(12.dp))
            Text("Recent", color = Muted, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(6.dp))
            LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                items(state.sessions, key = { it.id }) { session ->
                    SessionItem(
                        session = session,
                        isRunning = state.isGenerating && session.id == state.activeSessionId,
                        onClick = { onOpen(session.id) }
                    )
                }
            }
        }
    }
}

@Composable
private fun SessionItem(session: CodeSession, isRunning: Boolean, onClick: () -> Unit) {
    val preview = session.messages.lastOrNull { it.role == "assistant" || it.role == "user" }?.content.orEmpty()
    Column(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick).padding(vertical = 15.dp, horizontal = 2.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(session.title, color = Ink, fontSize = 15.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(if (isRunning) "RUNNING" else "IDLE", color = if (isRunning) CoralDark else Color(0xFF9DAE9B), fontSize = 9.sp, fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.height(4.dp))
        Text(preview.lineSequence().firstOrNull().orEmpty().take(92), color = Muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("${session.providerName} · ${session.model}", color = Color(0xFFAAA69F), fontSize = 10.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(formatDate(session.updatedAt), color = Color(0xFFAAA69F), fontSize = 10.sp)
        }
    }
    Divider(color = Line.copy(alpha = 0.75f))
}

@Composable
private fun NewSessionScreen() {
    // Keep the canvas intentionally quiet, like the supplied reference:
    // the mascot is the only focal point above the fixed chat composer.
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Image(
            painter = painterResource(R.drawable.pixel_mascot),
            contentDescription = "Code Mobile pixel mascot",
            modifier = Modifier.size(96.dp)
        )
    }
}

@Composable
private fun ChatScreen(state: CodeUiState) {
    val session = state.activeSession
    val visible = session?.messages?.filter { (it.role == "user" || it.role == "assistant") && (it.content.isNotBlank() || state.isGenerating && it.role == "assistant") }.orEmpty()
    val listState = rememberLazyListState()
    LaunchedEffect(visible.size, visible.lastOrNull()?.content?.length) {
        if (visible.isNotEmpty()) listState.animateScrollToItem(visible.lastIndex)
    }
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize().padding(horizontal = 18.dp),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(top = 12.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        itemsIndexed(visible, key = { _, message -> message.id }) { _, message ->
            MessageRow(message)
        }
        if (state.isGenerating) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(modifier = Modifier.size(13.dp), strokeWidth = 1.5.dp, color = Coral)
                    Spacer(Modifier.width(9.dp))
                    Text(state.statusMessage ?: "Thinking…", color = Muted, fontSize = 11.sp)
                }
            }
        }
    }
}

@Composable
private fun MessageRow(message: StoredMessage) {
    val isUser = message.role == "user"
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start) {
        if (isUser) {
            Surface(
                color = Soft,
                shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = 18.dp, bottomEnd = 5.dp),
                modifier = Modifier.fillMaxWidth(0.88f)
            ) {
                SelectionContainer {
                    Text(message.content, color = Ink, fontSize = 14.sp, lineHeight = 22.sp, modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp))
                }
            }
        } else {
            Column(Modifier.fillMaxWidth(0.98f)) {
                SelectionContainer {
                    Text(message.content, color = Ink, fontSize = 14.sp, lineHeight = 23.sp)
                }
            }
        }
    }
}

@Composable
private fun PromptComposer(
    state: CodeUiState,
    onDraftChange: (String) -> Unit,
    onSend: () -> Unit,
    onAttach: () -> Unit,
    onFolder: () -> Unit,
    onSettings: () -> Unit,
    onRemoveAttachment: () -> Unit,
    onVoice: () -> Unit
) {
    val focusManager = LocalFocusManager.current
    val canSend = !state.isGenerating && (state.draft.isNotBlank() || state.attachedFileContent != null)
    var addMenuExpanded by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier.fillMaxWidth()
            .imePadding()
            .navigationBarsPadding()
            .padding(start = 14.dp, end = 14.dp, bottom = 10.dp)
    ) {
        if (state.attachedFileName != null) {
            Row(
                modifier = Modifier.padding(start = 12.dp, bottom = 7.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(Soft)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Outlined.AttachFile, contentDescription = null, tint = Muted, modifier = Modifier.size(13.dp))
                Spacer(Modifier.width(5.dp))
                Text(state.attachedFileName, color = Ink, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                IconButton(onClick = onRemoveAttachment, modifier = Modifier.size(20.dp)) {
                    Icon(Icons.Outlined.Close, contentDescription = "Remove attachment", tint = Muted, modifier = Modifier.size(13.dp))
                }
            }
        }
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(25.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            border = BorderStroke(1.dp, Line),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
        ) {
            Column(Modifier.padding(start = 16.dp, end = 12.dp, top = 13.dp, bottom = 9.dp)) {
                BasicTextField(
                    value = state.draft,
                    onValueChange = onDraftChange,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp, max = 126.dp),
                    textStyle = TextStyle(color = Ink, fontSize = 14.sp, lineHeight = 21.sp),
                    cursorBrush = SolidColor(Coral),
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences,
                        keyboardType = KeyboardType.Text,
                        imeAction = ImeAction.Default
                    ),
                    decorationBox = { inner ->
                        Box {
                            if (state.draft.isEmpty()) {
                                Text("Code anything…", color = Color(0xFFA7A39D), fontSize = 14.sp)
                            }
                            inner()
                        }
                    }
                )
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        color = Soft,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.clickable(onClick = onSettings)
                    ) {
                        Row(Modifier.padding(horizontal = 9.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(6.dp).clip(CircleShape).background(if (state.hasApiKey) Color(0xFF8EAA8A) else Color(0xFFCC9A76)))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                "${state.settings.displayName} / ${state.settings.model.ifBlank { "model" }}",
                                color = Color(0xFF77736D), fontSize = 9.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    Box {
                        IconButton(onClick = { addMenuExpanded = true }, modifier = Modifier.size(36.dp)) {
                            Icon(Icons.Outlined.Add, contentDescription = "Add attachment", tint = Color(0xFF77736D), modifier = Modifier.size(23.dp))
                        }
                        DropdownMenu(expanded = addMenuExpanded, onDismissRequest = { addMenuExpanded = false }) {
                            DropdownMenuItem(
                                text = { Text("Attach a file") },
                                leadingIcon = { Icon(Icons.Outlined.AttachFile, contentDescription = null) },
                                onClick = { addMenuExpanded = false; onAttach() }
                            )
                            DropdownMenuItem(
                                text = { Text("Choose project folder") },
                                leadingIcon = { Icon(Icons.Outlined.FolderOpen, contentDescription = null) },
                                onClick = { addMenuExpanded = false; onFolder() }
                            )
                        }
                    }
                    IconButton(onClick = onFolder, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Outlined.Cloud, contentDescription = "Connect project workspace", tint = if (state.workspaceUri != null) Coral else Color(0xFF77736D), modifier = Modifier.size(21.dp))
                    }
                    IconButton(onClick = onVoice, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Outlined.Mic, contentDescription = "Dictate prompt", tint = Color(0xFF77736D), modifier = Modifier.size(21.dp))
                    }
                    Spacer(Modifier.width(3.dp))
                    Box(
                        modifier = Modifier.size(40.dp).clip(CircleShape)
                            .background(if (canSend) Coral else Color(0xFFE8BBAA))
                            .clickable(enabled = canSend) {
                                focusManager.clearFocus()
                                onSend()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        if (state.isGenerating) {
                            CircularProgressIndicator(modifier = Modifier.size(17.dp), color = Color.White, strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Filled.ArrowUpward, contentDescription = "Send prompt", tint = Color.White, modifier = Modifier.size(21.dp))
                        }
                    }
                }
            }
        }
        if (state.workspaceName != null) {
            Text(
                "Workspace · ${state.workspaceName}",
                color = Muted, fontSize = 9.sp,
                modifier = Modifier.padding(start = 14.dp, top = 6.dp),
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SettingsPanel(
    state: CodeUiState,
    onSave: (ProviderSettings, String) -> Unit,
    onTest: (ProviderSettings, String) -> Unit,
    onRemoveKey: () -> Unit,
    onChooseWorkspace: () -> Unit
) {
    var settings by remember(state.settings) { mutableStateOf(state.settings) }
    var apiKey by remember { mutableStateOf("") }
    var providerMenu by remember { mutableStateOf(false) }
    var modelMenu by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier.fillMaxWidth().heightIn(max = 760.dp).verticalScroll(rememberScrollState()).padding(horizontal = 22.dp).padding(bottom = 30.dp)
    ) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Settings", color = Ink, fontSize = 22.sp, fontFamily = FontFamily.Serif)
                Text("Provider and workspace", color = Muted, fontSize = 11.sp)
            }
        }
        Spacer(Modifier.height(22.dp))
        Text("PROVIDER", color = Muted, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.4.sp)
        Spacer(Modifier.height(7.dp))
        Box {
            Surface(
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, Line),
                color = Color.White,
                modifier = Modifier.fillMaxWidth().clickable { providerMenu = true }
            ) {
                Row(Modifier.padding(horizontal = 14.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(settings.displayName, color = Ink, fontSize = 14.sp, modifier = Modifier.weight(1f))
                    Text("Change", color = CoralDark, fontSize = 11.sp)
                }
            }
            DropdownMenu(expanded = providerMenu, onDismissRequest = { providerMenu = false }) {
                ProviderCatalog.presets.forEach { preset ->
                    DropdownMenuItem(
                        text = { Text(preset.name) },
                        onClick = {
                            settings = ProviderCatalog.settingsFor(preset.id)
                            providerMenu = false
                        }
                    )
                }
            }
        }
        Spacer(Modifier.height(7.dp))
        Text(ProviderCatalog.find(settings.providerId)?.hint.orEmpty(), color = Muted, fontSize = 10.sp, lineHeight = 15.sp)

        Spacer(Modifier.height(18.dp))
        SettingsLabel("API BASE URL")
        OutlinedTextField(
            value = settings.baseUrl,
            onValueChange = { settings = settings.copy(baseUrl = it) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            textStyle = TextStyle(fontSize = 12.sp, color = Ink),
            placeholder = { Text("https://api.example.com/v1", fontSize = 12.sp) },
            colors = settingsFieldColors()
        )

        Spacer(Modifier.height(14.dp))
        SettingsLabel("MODEL ID")
        Box {
            OutlinedTextField(
                value = settings.model,
                onValueChange = { settings = settings.copy(model = it) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                textStyle = TextStyle(fontSize = 12.sp, color = Ink),
                placeholder = { Text("provider/model-id", fontSize = 12.sp) },
                trailingIcon = {
                    if (state.availableModels.isNotEmpty()) {
                        TextButton(onClick = { modelMenu = true }) { Text("List", color = CoralDark, fontSize = 10.sp) }
                    }
                },
                colors = settingsFieldColors()
            )
            DropdownMenu(expanded = modelMenu, onDismissRequest = { modelMenu = false }) {
                state.availableModels.take(80).forEach { model ->
                    DropdownMenuItem(text = { Text(model, fontSize = 12.sp) }, onClick = {
                        settings = settings.copy(model = model)
                        modelMenu = false
                    })
                }
            }
        }

        Spacer(Modifier.height(14.dp))
        SettingsLabel("API KEY")
        OutlinedTextField(
            value = apiKey,
            onValueChange = { apiKey = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
            textStyle = TextStyle(fontSize = 12.sp, color = Ink),
            placeholder = { Text(if (state.hasApiKey && settings.providerId == state.settings.providerId) "Key saved on this device · enter to replace" else "Paste your API key", fontSize = 11.sp) },
            colors = settingsFieldColors()
        )
        Text("Keys are encrypted with Android Keystore and are never included in the source or build workflow.", color = Muted, fontSize = 10.sp, lineHeight = 15.sp, modifier = Modifier.padding(top = 6.dp))

        Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(
                checked = settings.enableWorkspaceTools,
                onCheckedChange = { settings = settings.copy(enableWorkspaceTools = it) },
                enabled = settings.format == ApiFormat.OPENAI_CHAT
            )
            Column(Modifier.weight(1f)) {
                Text("Workspace tools", color = Ink, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                Text("Read and propose edits in a selected folder. Every write requires approval.", color = Muted, fontSize = 10.sp, lineHeight = 14.sp)
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.weight(1f)) {
                Text("Project folder", color = Ink, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                Text(state.workspaceName ?: "No folder selected", color = Muted, fontSize = 10.sp)
            }
            TextButton(onClick = onChooseWorkspace) { Text("Choose", color = CoralDark, fontSize = 11.sp) }
        }

        state.connectionMessage?.let {
            Spacer(Modifier.height(8.dp))
            Text(it, color = if (it.startsWith("Connected")) Color(0xFF60835F) else Muted, fontSize = 11.sp, lineHeight = 16.sp)
        }
        Spacer(Modifier.height(18.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(9.dp), modifier = Modifier.fillMaxWidth()) {
            Button(
                onClick = { onTest(settings, apiKey) },
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = Soft, contentColor = Ink)
            ) { Text("Test connection", fontSize = 11.sp) }
            Button(
                onClick = { onSave(settings, apiKey) },
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = Coral)
            ) { Text("Save settings", fontSize = 11.sp) }
        }
        if (state.hasApiKey && settings.providerId == state.settings.providerId) {
            TextButton(onClick = onRemoveKey, modifier = Modifier.align(Alignment.End)) {
                Text("Remove saved key", color = CoralDark, fontSize = 10.sp)
            }
        }
    }
}

@Composable
private fun settingsFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = Coral,
    unfocusedBorderColor = Line,
    focusedLabelColor = CoralDark,
    cursorColor = Coral
)

@Composable
private fun SettingsLabel(text: String) {
    Text(text, color = Muted, fontSize = 9.sp, letterSpacing = 1.3.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(bottom = 6.dp))
}

@Composable
private fun DrawerAction(title: String, subtitle: String, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(vertical = 12.dp, horizontal = 8.dp)) {
        Text(title, color = Ink, fontSize = 14.sp, fontWeight = FontWeight.Medium)
        Text(subtitle, color = Muted, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun DrawerSession(session: CodeSession, onClick: () -> Unit) {
    Text(
        session.title,
        color = Color(0xFF4D4A45),
        fontSize = 12.sp,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable(onClick = onClick).padding(vertical = 10.dp, horizontal = 8.dp)
    )
}

private fun formatDate(timestamp: Long): String =
    SimpleDateFormat("MMM d", Locale.getDefault()).format(Date(timestamp))
