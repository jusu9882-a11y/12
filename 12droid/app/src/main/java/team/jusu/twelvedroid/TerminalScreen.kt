package team.jusu.twelvedroid

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.inputmethod.InputMethodManager
import android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.termux.terminal.TerminalSession
import com.termux.terminal.TerminalSessionClient
import com.termux.view.TerminalView
import com.termux.view.TerminalViewClient
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class TerminalTab(
    val id: Int,
    val title: String,
    val session: TerminalSession,
    val callbacks: TerminalCallbacks
)

@Composable
fun RealTerminalScreen(projectRootUri: Uri? = null) {
    val context = LocalContext.current
    var status by remember { mutableStateOf("Starting local Android shell…") }
    var adbExpanded by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    var projectRootPath by remember(projectRootUri) { mutableStateOf<String?>(null) }
    LaunchedEffect(projectRootUri) {
        projectRootPath = projectRootUri?.let { uri ->
            runCatching {
                withContext(Dispatchers.IO) {
                    WorkspaceTerminalBridge(context.applicationContext).prepare(uri).absolutePath
                }
            }.onFailure { status = "Project workspace unavailable: ${it.message}" }
                .getOrNull()
        }
        if (projectRootUri != null && projectRootPath != null) {
            status = "Project workspace ready: ${File(projectRootPath!!).name}"
        }
    }
    val forgePath = remember(context) { ForgeEngine(context.applicationContext).executableSearchPath() }
    val devicePath = remember(context) { DeviceCommandInstaller.install(context.applicationContext) }
    val forgeCommandPath = remember(context) { ForgeCommandInstaller.install(context.applicationContext) }

    val shellRc = remember(context) { TerminalShellConfig.ensure(context.applicationContext) }

    fun createTab(id: Int): TerminalTab {
        val callbacks = TerminalCallbacks(context) { status = it }
        val session = TerminalSession(
            "/system/bin/sh",
            projectRootPath ?: context.filesDir.absolutePath,
            arrayOf("sh"),
            arrayOf(
                "HOME=${context.filesDir.absolutePath}",
                "ENV=${shellRc.absolutePath}",
                "HISTFILE=${File(context.filesDir, ".12droid_history").absolutePath}",
                "HISTSIZE=1000",
                "PROJECT_DIR=${projectRootPath ?: ""}",
                "PREFIX=${context.filesDir.absolutePath}",
                "PATH=$forgeCommandPath:$devicePath:$forgePath:/system/bin:/system/xbin",
                "TERM=xterm-256color",
                "COLORTERM=truecolor",
                "LANG=C.UTF-8",
                "PS1=\${PWD} [\$?] \$ "
            ),
            2000,
            callbacks
        )
        callbacks.session = session
        return TerminalTab(id, "Terminal $id", session, callbacks)
    }

    val sessions = remember(context, forgePath, devicePath, projectRootPath) {
        mutableStateListOf(createTab(1))
    }
    var activeId by remember { mutableStateOf(1) }
    var nextId by remember { mutableStateOf(2) }
    val activeTab = sessions.firstOrNull { it.id == activeId } ?: sessions.first()

    DisposableEffect(sessions) {
        onDispose {
            sessions.forEach { tab ->
                if (tab.session.pid > 0) tab.session.finishIfRunning()
            }
        }
    }

    fun focusTerminal(view: TerminalView) {
        view.isFocusableInTouchMode = true
        view.requestFocus()
        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.showSoftInput(view, SHOW_IMPLICIT)
    }

    fun addSession() {
        val tab = createTab(nextId)
        sessions.add(tab)
        activeId = tab.id
        nextId += 1
        status = "${tab.title} started."
    }

    fun closeSession(tab: TerminalTab) {
        if (tab.session.pid > 0) tab.session.finishIfRunning()
        sessions.remove(tab)
        if (sessions.isEmpty()) {
            val replacement = createTab(nextId)
            sessions.add(replacement)
            activeId = replacement.id
            nextId += 1
            status = "Started a fresh terminal session."
        } else if (activeId == tab.id) {
            activeId = sessions.last().id
            status = "Switched to ${sessions.last().title}."
        }
    }

    Column(
        Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text("Terminal", style = MaterialTheme.typography.titleLarge)
                Text(
                    projectRootPath?.let { "Project: ${File(it).name}" } ?: "Directory: app-private storage",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (projectRootUri != null) {
                    OutlinedButton(
                        enabled = projectRootPath != null,
                        onClick = {
                            val local = projectRootPath?.let(::File) ?: return@OutlinedButton
                            status = "Publishing terminal workspace to project…"
                            scope.launch {
                                val result = runCatching {
                                    withContext(Dispatchers.IO) {
                                        WorkspaceTerminalBridge(context.applicationContext).publish(projectRootUri, local)
                                    }
                                }
                                status = result.fold(
                                    { "Synced ${it} file(s) to the selected project folder." },
                                    { "Project sync failed: ${it.message ?: "unknown error"}" }
                                )
                            }
                        }
                    ) { Text("Sync project") }
                }
                OutlinedButton(onClick = { adbExpanded = !adbExpanded }) {
                    Text(if (adbExpanded) "Hide ADB" else "USB ADB")
                }
                Button(onClick = ::addSession) { Text("+ New") }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            sessions.forEach { tab ->
                if (tab.id == activeId) {
                    Button(onClick = { activeId = tab.id }) { Text(tab.title) }
                } else {
                    TextButton(onClick = { activeId = tab.id }) { Text(tab.title) }
                }
                TextButton(onClick = { closeSession(tab) }) { Text("×") }
            }
        }

        if (adbExpanded) {
            TerminalAdbConsole()
        }

        key(activeTab.id) {
            AndroidView(
                factory = { viewContext ->
                    TerminalView(viewContext, null).apply {
                        setTerminalViewClient(activeTab.callbacks)
                        setTextSize(14)
                        isFocusable = true
                        isFocusableInTouchMode = true
                        attachSession(activeTab.session)
                        activeTab.callbacks.view = this
                        post { focusTerminal(this) }
                    }
                },
                modifier = Modifier.fillMaxWidth().weight(1f),
                update = { view ->
                    if (view.mTermSession !== activeTab.session) {
                        view.setTerminalViewClient(activeTab.callbacks)
                        view.attachSession(activeTab.session)
                        activeTab.callbacks.view = view
                    }
                }
            )
        }

        Text(status, style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)

        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            TerminalKey(if (activeTab.callbacks.controlKey) "CTRL ✓" else "CTRL") { activeTab.callbacks.controlKey = !activeTab.callbacks.controlKey }
            TerminalKey(if (activeTab.callbacks.altKey) "ALT ✓" else "ALT") { activeTab.callbacks.altKey = !activeTab.callbacks.altKey }
            TerminalKey("ESC") { activeTab.session.write("\u001b") }
            TerminalKey("TAB") { activeTab.session.write("\t") }
            TerminalKey("↑") { activeTab.session.write("\u001b[A") }
            TerminalKey("↓") { activeTab.session.write("\u001b[B") }
            TerminalKey("←") { activeTab.session.write("\u001b[D") }
            TerminalKey("→") { activeTab.session.write("\u001b[C") }
            TerminalKey("HOME") { activeTab.session.write("\u001b[H") }
            TerminalKey("END") { activeTab.session.write("\u001b[F") }
            TerminalKey("PGUP") { activeTab.session.write("\u001b[5~") }
            TerminalKey("PGDN") { activeTab.session.write("\u001b[6~") }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            TerminalKey("CTRL-C") { activeTab.session.write("\u0003"); activeTab.callbacks.controlKey = false }
            TerminalKey("CTRL-D") { activeTab.session.write("\u0004"); activeTab.callbacks.controlKey = false }
            TerminalKey("CTRL-Z") { activeTab.session.write("\u001a"); activeTab.callbacks.controlKey = false }
            TerminalKey("CTRL-L") { activeTab.session.write("\u000c"); activeTab.callbacks.controlKey = false }
            TerminalKey("Keyboard") {
                activeTab.callbacks.view?.let(::focusTerminal)
            }
        }
    }
}

@Composable
private fun TerminalKey(label: String, onClick: () -> Unit) {
    TextButton(onClick = onClick) { Text(label) }
}

private class TerminalCallbacks(
    private val context: Context,
    private val onStatus: (String) -> Unit
) : TerminalSessionClient, TerminalViewClient {
    lateinit var session: TerminalSession
    var view: TerminalView? = null
    var controlKey by mutableStateOf(false)
    var altKey by mutableStateOf(false)

    override fun onTextChanged(changedSession: TerminalSession) {
        view?.postInvalidate()
    }

    override fun onTitleChanged(changedSession: TerminalSession) {
        changedSession.getTitle()?.let { onStatus(it) }
    }

    override fun onSessionFinished(finishedSession: TerminalSession) {
        onStatus("Shell exited with code ${finishedSession.exitStatus}.")
    }

    override fun onCopyTextToClipboard(session: TerminalSession, text: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("Terminal selection", text))
        onStatus("Copied terminal selection.")
    }

    override fun onPasteTextFromClipboard(session: TerminalSession?) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val text = clipboard.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
        session?.write(text)
    }

    override fun onBell(session: TerminalSession) = Unit
    override fun onColorsChanged(session: TerminalSession) { view?.invalidate() }
    override fun onTerminalCursorStateChange(state: Boolean) { view?.invalidate() }
    override fun getTerminalCursorStyle(): Int? = null
    override fun logError(tag: String, message: String) { onStatus("$tag: $message") }
    override fun logWarn(tag: String, message: String) { onStatus("$tag: $message") }
    override fun logInfo(tag: String, message: String) = Unit
    override fun logDebug(tag: String, message: String) = Unit
    override fun logVerbose(tag: String, message: String) = Unit
    override fun logStackTraceWithMessage(tag: String, message: String, e: Exception) {
        onStatus("$message: ${e.message}")
    }
    override fun logStackTrace(tag: String, e: Exception) {
        onStatus("$tag: ${e.message}")
    }

    override fun onScale(scale: Float): Float = scale.coerceIn(0.75f, 2.0f)
    override fun onSingleTapUp(e: MotionEvent) {
        view?.requestFocus()
        view?.let {
            val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
            imm.showSoftInput(it, SHOW_IMPLICIT)
        }
    }
    override fun shouldBackButtonBeMappedToEscape(): Boolean = true
    override fun shouldEnforceCharBasedInput(): Boolean = true
    override fun shouldUseCtrlSpaceWorkaround(): Boolean = false
    override fun isTerminalViewSelected(): Boolean = true
    override fun copyModeChanged(copyMode: Boolean) = Unit
    override fun onKeyDown(keyCode: Int, e: KeyEvent, session: TerminalSession): Boolean = false
    override fun onKeyUp(keyCode: Int, e: KeyEvent): Boolean = false
    override fun onLongPress(event: MotionEvent): Boolean = false
    override fun readControlKey(): Boolean = controlKey
    override fun readAltKey(): Boolean = altKey
    override fun readShiftKey(): Boolean = false
    override fun readFnKey(): Boolean = false
    override fun onCodePoint(codePoint: Int, ctrlDown: Boolean, session: TerminalSession): Boolean = false
    override fun onEmulatorSet() {
        onStatus("Local shell ready. Tap the terminal and type; use the keyboard key row for terminal controls.")
        session.write(
            """if [ -r "${'$'}HOME/.12droid-colour" ]; then
  saved_colour="${'$'}(cat "${'$'}HOME/.12droid-colour")"
  case "${'$'}saved_colour" in
    1|2|3|4|5|6|7|8) colour "${'$'}saved_colour" ;;
  esac
fi
"""
        )
    }
}
}{PWD} [${'            ),
            2000,
            callbacks
        )
        callbacks.session = session
        return TerminalTab(id, "Terminal $id", session, callbacks)
    }

    val sessions = remember(context, forgePath, devicePath, projectRootPath) {
        mutableStateListOf(createTab(1))
    }
    var activeId by remember { mutableStateOf(1) }
    var nextId by remember { mutableStateOf(2) }
    val activeTab = sessions.firstOrNull { it.id == activeId } ?: sessions.first()

    DisposableEffect(sessions) {
        onDispose {
            sessions.forEach { tab ->
                if (tab.session.pid > 0) tab.session.finishIfRunning()
            }
        }
    }

    fun focusTerminal(view: TerminalView) {
        view.isFocusableInTouchMode = true
        view.requestFocus()
        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.showSoftInput(view, SHOW_IMPLICIT)
    }

    fun addSession() {
        val tab = createTab(nextId)
        sessions.add(tab)
        activeId = tab.id
        nextId += 1
        status = "${tab.title} started."
    }

    fun closeSession(tab: TerminalTab) {
        if (tab.session.pid > 0) tab.session.finishIfRunning()
        sessions.remove(tab)
        if (sessions.isEmpty()) {
            val replacement = createTab(nextId)
            sessions.add(replacement)
            activeId = replacement.id
            nextId += 1
            status = "Started a fresh terminal session."
        } else if (activeId == tab.id) {
            activeId = sessions.last().id
            status = "Switched to ${sessions.last().title}."
        }
    }

    Column(
        Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text("Terminal", style = MaterialTheme.typography.titleLarge)
                Text(
                    projectRootPath?.let { "Project: ${File(it).name}" } ?: "Directory: app-private storage",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (projectRootUri != null) {
                    OutlinedButton(
                        enabled = projectRootPath != null,
                        onClick = {
                            val local = projectRootPath?.let(::File) ?: return@OutlinedButton
                            status = "Publishing terminal workspace to project…"
                            scope.launch {
                                val result = runCatching {
                                    withContext(Dispatchers.IO) {
                                        WorkspaceTerminalBridge(context.applicationContext).publish(projectRootUri, local)
                                    }
                                }
                                status = result.fold(
                                    { "Synced ${it} file(s) to the selected project folder." },
                                    { "Project sync failed: ${it.message ?: "unknown error"}" }
                                )
                            }
                        }
                    ) { Text("Sync project") }
                }
                OutlinedButton(onClick = { adbExpanded = !adbExpanded }) {
                    Text(if (adbExpanded) "Hide ADB" else "USB ADB")
                }
                Button(onClick = ::addSession) { Text("+ New") }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            sessions.forEach { tab ->
                if (tab.id == activeId) {
                    Button(onClick = { activeId = tab.id }) { Text(tab.title) }
                } else {
                    TextButton(onClick = { activeId = tab.id }) { Text(tab.title) }
                }
                TextButton(onClick = { closeSession(tab) }) { Text("×") }
            }
        }

        if (adbExpanded) {
            TerminalAdbConsole()
        }

        key(activeTab.id) {
            AndroidView(
                factory = { viewContext ->
                    TerminalView(viewContext, null).apply {
                        setTerminalViewClient(activeTab.callbacks)
                        setTextSize(14)
                        isFocusable = true
                        isFocusableInTouchMode = true
                        attachSession(activeTab.session)
                        activeTab.callbacks.view = this
                        post { focusTerminal(this) }
                    }
                },
                modifier = Modifier.fillMaxWidth().weight(1f),
                update = { view ->
                    if (view.mTermSession !== activeTab.session) {
                        view.setTerminalViewClient(activeTab.callbacks)
                        view.attachSession(activeTab.session)
                        activeTab.callbacks.view = view
                    }
                }
            )
        }

        Text(status, style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)

        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            TerminalKey(if (activeTab.callbacks.controlKey) "CTRL ✓" else "CTRL") { activeTab.callbacks.controlKey = !activeTab.callbacks.controlKey }
            TerminalKey(if (activeTab.callbacks.altKey) "ALT ✓" else "ALT") { activeTab.callbacks.altKey = !activeTab.callbacks.altKey }
            TerminalKey("ESC") { activeTab.session.write("\u001b") }
            TerminalKey("TAB") { activeTab.session.write("\t") }
            TerminalKey("↑") { activeTab.session.write("\u001b[A") }
            TerminalKey("↓") { activeTab.session.write("\u001b[B") }
            TerminalKey("←") { activeTab.session.write("\u001b[D") }
            TerminalKey("→") { activeTab.session.write("\u001b[C") }
            TerminalKey("HOME") { activeTab.session.write("\u001b[H") }
            TerminalKey("END") { activeTab.session.write("\u001b[F") }
            TerminalKey("PGUP") { activeTab.session.write("\u001b[5~") }
            TerminalKey("PGDN") { activeTab.session.write("\u001b[6~") }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            TerminalKey("CTRL-C") { activeTab.session.write("\u0003"); activeTab.callbacks.controlKey = false }
            TerminalKey("CTRL-D") { activeTab.session.write("\u0004"); activeTab.callbacks.controlKey = false }
            TerminalKey("CTRL-Z") { activeTab.session.write("\u001a"); activeTab.callbacks.controlKey = false }
            TerminalKey("CTRL-L") { activeTab.session.write("\u000c"); activeTab.callbacks.controlKey = false }
            TerminalKey("Keyboard") {
                activeTab.callbacks.view?.let(::focusTerminal)
            }
        }
    }
}

@Composable
private fun TerminalKey(label: String, onClick: () -> Unit) {
    TextButton(onClick = onClick) { Text(label) }
}

private class TerminalCallbacks(
    private val context: Context,
    private val onStatus: (String) -> Unit
) : TerminalSessionClient, TerminalViewClient {
    lateinit var session: TerminalSession
    var view: TerminalView? = null
    var controlKey by mutableStateOf(false)
    var altKey by mutableStateOf(false)

    override fun onTextChanged(changedSession: TerminalSession) {
        view?.postInvalidate()
    }

    override fun onTitleChanged(changedSession: TerminalSession) {
        changedSession.getTitle()?.let { onStatus(it) }
    }

    override fun onSessionFinished(finishedSession: TerminalSession) {
        onStatus("Shell exited with code ${finishedSession.exitStatus}.")
    }

    override fun onCopyTextToClipboard(session: TerminalSession, text: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("Terminal selection", text))
        onStatus("Copied terminal selection.")
    }

    override fun onPasteTextFromClipboard(session: TerminalSession?) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val text = clipboard.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
        session?.write(text)
    }

    override fun onBell(session: TerminalSession) = Unit
    override fun onColorsChanged(session: TerminalSession) { view?.invalidate() }
    override fun onTerminalCursorStateChange(state: Boolean) { view?.invalidate() }
    override fun getTerminalCursorStyle(): Int? = null
    override fun logError(tag: String, message: String) { onStatus("$tag: $message") }
    override fun logWarn(tag: String, message: String) { onStatus("$tag: $message") }
    override fun logInfo(tag: String, message: String) = Unit
    override fun logDebug(tag: String, message: String) = Unit
    override fun logVerbose(tag: String, message: String) = Unit
    override fun logStackTraceWithMessage(tag: String, message: String, e: Exception) {
        onStatus("$message: ${e.message}")
    }
    override fun logStackTrace(tag: String, e: Exception) {
        onStatus("$tag: ${e.message}")
    }

    override fun onScale(scale: Float): Float = scale.coerceIn(0.75f, 2.0f)
    override fun onSingleTapUp(e: MotionEvent) {
        view?.requestFocus()
        view?.let {
            val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
            imm.showSoftInput(it, SHOW_IMPLICIT)
        }
    }
    override fun shouldBackButtonBeMappedToEscape(): Boolean = true
    override fun shouldEnforceCharBasedInput(): Boolean = true
    override fun shouldUseCtrlSpaceWorkaround(): Boolean = false
    override fun isTerminalViewSelected(): Boolean = true
    override fun copyModeChanged(copyMode: Boolean) = Unit
    override fun onKeyDown(keyCode: Int, e: KeyEvent, session: TerminalSession): Boolean = false
    override fun onKeyUp(keyCode: Int, e: KeyEvent): Boolean = false
    override fun onLongPress(event: MotionEvent): Boolean = false
    override fun readControlKey(): Boolean = controlKey
    override fun readAltKey(): Boolean = altKey
    override fun readShiftKey(): Boolean = false
    override fun readFnKey(): Boolean = false
    override fun onCodePoint(codePoint: Int, ctrlDown: Boolean, session: TerminalSession): Boolean = false
    override fun onEmulatorSet() {
        onStatus("Local shell ready. Tap the terminal and type; use the keyboard key row for terminal controls.")
        session.write(
            """if [ -r "${'$'}HOME/.12droid-colour" ]; then
  saved_colour="${'$'}(cat "${'$'}HOME/.12droid-colour")"
  case "${'$'}saved_colour" in
    1|2|3|4|5|6|7|8) colour "${'$'}saved_colour" ;;
  esac
fi
"""
        )
    }
}
}?] ${'            ),
            2000,
            callbacks
        )
        callbacks.session = session
        return TerminalTab(id, "Terminal $id", session, callbacks)
    }

    val sessions = remember(context, forgePath, devicePath, projectRootPath) {
        mutableStateListOf(createTab(1))
    }
    var activeId by remember { mutableStateOf(1) }
    var nextId by remember { mutableStateOf(2) }
    val activeTab = sessions.firstOrNull { it.id == activeId } ?: sessions.first()

    DisposableEffect(sessions) {
        onDispose {
            sessions.forEach { tab ->
                if (tab.session.pid > 0) tab.session.finishIfRunning()
            }
        }
    }

    fun focusTerminal(view: TerminalView) {
        view.isFocusableInTouchMode = true
        view.requestFocus()
        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.showSoftInput(view, SHOW_IMPLICIT)
    }

    fun addSession() {
        val tab = createTab(nextId)
        sessions.add(tab)
        activeId = tab.id
        nextId += 1
        status = "${tab.title} started."
    }

    fun closeSession(tab: TerminalTab) {
        if (tab.session.pid > 0) tab.session.finishIfRunning()
        sessions.remove(tab)
        if (sessions.isEmpty()) {
            val replacement = createTab(nextId)
            sessions.add(replacement)
            activeId = replacement.id
            nextId += 1
            status = "Started a fresh terminal session."
        } else if (activeId == tab.id) {
            activeId = sessions.last().id
            status = "Switched to ${sessions.last().title}."
        }
    }

    Column(
        Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text("Terminal", style = MaterialTheme.typography.titleLarge)
                Text(
                    projectRootPath?.let { "Project: ${File(it).name}" } ?: "Directory: app-private storage",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (projectRootUri != null) {
                    OutlinedButton(
                        enabled = projectRootPath != null,
                        onClick = {
                            val local = projectRootPath?.let(::File) ?: return@OutlinedButton
                            status = "Publishing terminal workspace to project…"
                            scope.launch {
                                val result = runCatching {
                                    withContext(Dispatchers.IO) {
                                        WorkspaceTerminalBridge(context.applicationContext).publish(projectRootUri, local)
                                    }
                                }
                                status = result.fold(
                                    { "Synced ${it} file(s) to the selected project folder." },
                                    { "Project sync failed: ${it.message ?: "unknown error"}" }
                                )
                            }
                        }
                    ) { Text("Sync project") }
                }
                OutlinedButton(onClick = { adbExpanded = !adbExpanded }) {
                    Text(if (adbExpanded) "Hide ADB" else "USB ADB")
                }
                Button(onClick = ::addSession) { Text("+ New") }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            sessions.forEach { tab ->
                if (tab.id == activeId) {
                    Button(onClick = { activeId = tab.id }) { Text(tab.title) }
                } else {
                    TextButton(onClick = { activeId = tab.id }) { Text(tab.title) }
                }
                TextButton(onClick = { closeSession(tab) }) { Text("×") }
            }
        }

        if (adbExpanded) {
            TerminalAdbConsole()
        }

        key(activeTab.id) {
            AndroidView(
                factory = { viewContext ->
                    TerminalView(viewContext, null).apply {
                        setTerminalViewClient(activeTab.callbacks)
                        setTextSize(14)
                        isFocusable = true
                        isFocusableInTouchMode = true
                        attachSession(activeTab.session)
                        activeTab.callbacks.view = this
                        post { focusTerminal(this) }
                    }
                },
                modifier = Modifier.fillMaxWidth().weight(1f),
                update = { view ->
                    if (view.mTermSession !== activeTab.session) {
                        view.setTerminalViewClient(activeTab.callbacks)
                        view.attachSession(activeTab.session)
                        activeTab.callbacks.view = view
                    }
                }
            )
        }

        Text(status, style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)

        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            TerminalKey(if (activeTab.callbacks.controlKey) "CTRL ✓" else "CTRL") { activeTab.callbacks.controlKey = !activeTab.callbacks.controlKey }
            TerminalKey(if (activeTab.callbacks.altKey) "ALT ✓" else "ALT") { activeTab.callbacks.altKey = !activeTab.callbacks.altKey }
            TerminalKey("ESC") { activeTab.session.write("\u001b") }
            TerminalKey("TAB") { activeTab.session.write("\t") }
            TerminalKey("↑") { activeTab.session.write("\u001b[A") }
            TerminalKey("↓") { activeTab.session.write("\u001b[B") }
            TerminalKey("←") { activeTab.session.write("\u001b[D") }
            TerminalKey("→") { activeTab.session.write("\u001b[C") }
            TerminalKey("HOME") { activeTab.session.write("\u001b[H") }
            TerminalKey("END") { activeTab.session.write("\u001b[F") }
            TerminalKey("PGUP") { activeTab.session.write("\u001b[5~") }
            TerminalKey("PGDN") { activeTab.session.write("\u001b[6~") }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            TerminalKey("CTRL-C") { activeTab.session.write("\u0003"); activeTab.callbacks.controlKey = false }
            TerminalKey("CTRL-D") { activeTab.session.write("\u0004"); activeTab.callbacks.controlKey = false }
            TerminalKey("CTRL-Z") { activeTab.session.write("\u001a"); activeTab.callbacks.controlKey = false }
            TerminalKey("CTRL-L") { activeTab.session.write("\u000c"); activeTab.callbacks.controlKey = false }
            TerminalKey("Keyboard") {
                activeTab.callbacks.view?.let(::focusTerminal)
            }
        }
    }
}

@Composable
private fun TerminalKey(label: String, onClick: () -> Unit) {
    TextButton(onClick = onClick) { Text(label) }
}

private class TerminalCallbacks(
    private val context: Context,
    private val onStatus: (String) -> Unit
) : TerminalSessionClient, TerminalViewClient {
    lateinit var session: TerminalSession
    var view: TerminalView? = null
    var controlKey by mutableStateOf(false)
    var altKey by mutableStateOf(false)

    override fun onTextChanged(changedSession: TerminalSession) {
        view?.postInvalidate()
    }

    override fun onTitleChanged(changedSession: TerminalSession) {
        changedSession.getTitle()?.let { onStatus(it) }
    }

    override fun onSessionFinished(finishedSession: TerminalSession) {
        onStatus("Shell exited with code ${finishedSession.exitStatus}.")
    }

    override fun onCopyTextToClipboard(session: TerminalSession, text: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("Terminal selection", text))
        onStatus("Copied terminal selection.")
    }

    override fun onPasteTextFromClipboard(session: TerminalSession?) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val text = clipboard.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
        session?.write(text)
    }

    override fun onBell(session: TerminalSession) = Unit
    override fun onColorsChanged(session: TerminalSession) { view?.invalidate() }
    override fun onTerminalCursorStateChange(state: Boolean) { view?.invalidate() }
    override fun getTerminalCursorStyle(): Int? = null
    override fun logError(tag: String, message: String) { onStatus("$tag: $message") }
    override fun logWarn(tag: String, message: String) { onStatus("$tag: $message") }
    override fun logInfo(tag: String, message: String) = Unit
    override fun logDebug(tag: String, message: String) = Unit
    override fun logVerbose(tag: String, message: String) = Unit
    override fun logStackTraceWithMessage(tag: String, message: String, e: Exception) {
        onStatus("$message: ${e.message}")
    }
    override fun logStackTrace(tag: String, e: Exception) {
        onStatus("$tag: ${e.message}")
    }

    override fun onScale(scale: Float): Float = scale.coerceIn(0.75f, 2.0f)
    override fun onSingleTapUp(e: MotionEvent) {
        view?.requestFocus()
        view?.let {
            val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
            imm.showSoftInput(it, SHOW_IMPLICIT)
        }
    }
    override fun shouldBackButtonBeMappedToEscape(): Boolean = true
    override fun shouldEnforceCharBasedInput(): Boolean = true
    override fun shouldUseCtrlSpaceWorkaround(): Boolean = false
    override fun isTerminalViewSelected(): Boolean = true
    override fun copyModeChanged(copyMode: Boolean) = Unit
    override fun onKeyDown(keyCode: Int, e: KeyEvent, session: TerminalSession): Boolean = false
    override fun onKeyUp(keyCode: Int, e: KeyEvent): Boolean = false
    override fun onLongPress(event: MotionEvent): Boolean = false
    override fun readControlKey(): Boolean = controlKey
    override fun readAltKey(): Boolean = altKey
    override fun readShiftKey(): Boolean = false
    override fun readFnKey(): Boolean = false
    override fun onCodePoint(codePoint: Int, ctrlDown: Boolean, session: TerminalSession): Boolean = false
    override fun onEmulatorSet() {
        onStatus("Local shell ready. Tap the terminal and type; use the keyboard key row for terminal controls.")
        session.write(
            """if [ -r "${'$'}HOME/.12droid-colour" ]; then
  saved_colour="${'$'}(cat "${'$'}HOME/.12droid-colour")"
  case "${'$'}saved_colour" in
    1|2|3|4|5|6|7|8) colour "${'$'}saved_colour" ;;
  esac
fi
"""
        )
    }
}
} "
            ),
            2000,
            callbacks
        )
        callbacks.session = session
        return TerminalTab(id, "Terminal $id", session, callbacks)
    }

    val sessions = remember(context, forgePath, devicePath, projectRootPath) {
        mutableStateListOf(createTab(1))
    }
    var activeId by remember { mutableStateOf(1) }
    var nextId by remember { mutableStateOf(2) }
    val activeTab = sessions.firstOrNull { it.id == activeId } ?: sessions.first()

    DisposableEffect(sessions) {
        onDispose {
            sessions.forEach { tab ->
                if (tab.session.pid > 0) tab.session.finishIfRunning()
            }
        }
    }

    fun focusTerminal(view: TerminalView) {
        view.isFocusableInTouchMode = true
        view.requestFocus()
        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.showSoftInput(view, SHOW_IMPLICIT)
    }

    fun addSession() {
        val tab = createTab(nextId)
        sessions.add(tab)
        activeId = tab.id
        nextId += 1
        status = "${tab.title} started."
    }

    fun closeSession(tab: TerminalTab) {
        if (tab.session.pid > 0) tab.session.finishIfRunning()
        sessions.remove(tab)
        if (sessions.isEmpty()) {
            val replacement = createTab(nextId)
            sessions.add(replacement)
            activeId = replacement.id
            nextId += 1
            status = "Started a fresh terminal session."
        } else if (activeId == tab.id) {
            activeId = sessions.last().id
            status = "Switched to ${sessions.last().title}."
        }
    }

    Column(
        Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text("Terminal", style = MaterialTheme.typography.titleLarge)
                Text(
                    projectRootPath?.let { "Project: ${File(it).name}" } ?: "Directory: app-private storage",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (projectRootUri != null) {
                    OutlinedButton(
                        enabled = projectRootPath != null,
                        onClick = {
                            val local = projectRootPath?.let(::File) ?: return@OutlinedButton
                            status = "Publishing terminal workspace to project…"
                            scope.launch {
                                val result = runCatching {
                                    withContext(Dispatchers.IO) {
                                        WorkspaceTerminalBridge(context.applicationContext).publish(projectRootUri, local)
                                    }
                                }
                                status = result.fold(
                                    { "Synced ${it} file(s) to the selected project folder." },
                                    { "Project sync failed: ${it.message ?: "unknown error"}" }
                                )
                            }
                        }
                    ) { Text("Sync project") }
                }
                OutlinedButton(onClick = { adbExpanded = !adbExpanded }) {
                    Text(if (adbExpanded) "Hide ADB" else "USB ADB")
                }
                Button(onClick = ::addSession) { Text("+ New") }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            sessions.forEach { tab ->
                if (tab.id == activeId) {
                    Button(onClick = { activeId = tab.id }) { Text(tab.title) }
                } else {
                    TextButton(onClick = { activeId = tab.id }) { Text(tab.title) }
                }
                TextButton(onClick = { closeSession(tab) }) { Text("×") }
            }
        }

        if (adbExpanded) {
            TerminalAdbConsole()
        }

        key(activeTab.id) {
            AndroidView(
                factory = { viewContext ->
                    TerminalView(viewContext, null).apply {
                        setTerminalViewClient(activeTab.callbacks)
                        setTextSize(14)
                        isFocusable = true
                        isFocusableInTouchMode = true
                        attachSession(activeTab.session)
                        activeTab.callbacks.view = this
                        post { focusTerminal(this) }
                    }
                },
                modifier = Modifier.fillMaxWidth().weight(1f),
                update = { view ->
                    if (view.mTermSession !== activeTab.session) {
                        view.setTerminalViewClient(activeTab.callbacks)
                        view.attachSession(activeTab.session)
                        activeTab.callbacks.view = view
                    }
                }
            )
        }

        Text(status, style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)

        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            TerminalKey(if (activeTab.callbacks.controlKey) "CTRL ✓" else "CTRL") { activeTab.callbacks.controlKey = !activeTab.callbacks.controlKey }
            TerminalKey(if (activeTab.callbacks.altKey) "ALT ✓" else "ALT") { activeTab.callbacks.altKey = !activeTab.callbacks.altKey }
            TerminalKey("ESC") { activeTab.session.write("\u001b") }
            TerminalKey("TAB") { activeTab.session.write("\t") }
            TerminalKey("↑") { activeTab.session.write("\u001b[A") }
            TerminalKey("↓") { activeTab.session.write("\u001b[B") }
            TerminalKey("←") { activeTab.session.write("\u001b[D") }
            TerminalKey("→") { activeTab.session.write("\u001b[C") }
            TerminalKey("HOME") { activeTab.session.write("\u001b[H") }
            TerminalKey("END") { activeTab.session.write("\u001b[F") }
            TerminalKey("PGUP") { activeTab.session.write("\u001b[5~") }
            TerminalKey("PGDN") { activeTab.session.write("\u001b[6~") }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            TerminalKey("CTRL-C") { activeTab.session.write("\u0003"); activeTab.callbacks.controlKey = false }
            TerminalKey("CTRL-D") { activeTab.session.write("\u0004"); activeTab.callbacks.controlKey = false }
            TerminalKey("CTRL-Z") { activeTab.session.write("\u001a"); activeTab.callbacks.controlKey = false }
            TerminalKey("CTRL-L") { activeTab.session.write("\u000c"); activeTab.callbacks.controlKey = false }
            TerminalKey("Keyboard") {
                activeTab.callbacks.view?.let(::focusTerminal)
            }
        }
    }
}

@Composable
private fun TerminalKey(label: String, onClick: () -> Unit) {
    TextButton(onClick = onClick) { Text(label) }
}

private class TerminalCallbacks(
    private val context: Context,
    private val onStatus: (String) -> Unit
) : TerminalSessionClient, TerminalViewClient {
    lateinit var session: TerminalSession
    var view: TerminalView? = null
    var controlKey by mutableStateOf(false)
    var altKey by mutableStateOf(false)

    override fun onTextChanged(changedSession: TerminalSession) {
        view?.postInvalidate()
    }

    override fun onTitleChanged(changedSession: TerminalSession) {
        changedSession.getTitle()?.let { onStatus(it) }
    }

    override fun onSessionFinished(finishedSession: TerminalSession) {
        onStatus("Shell exited with code ${finishedSession.exitStatus}.")
    }

    override fun onCopyTextToClipboard(session: TerminalSession, text: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("Terminal selection", text))
        onStatus("Copied terminal selection.")
    }

    override fun onPasteTextFromClipboard(session: TerminalSession?) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val text = clipboard.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
        session?.write(text)
    }

    override fun onBell(session: TerminalSession) = Unit
    override fun onColorsChanged(session: TerminalSession) { view?.invalidate() }
    override fun onTerminalCursorStateChange(state: Boolean) { view?.invalidate() }
    override fun getTerminalCursorStyle(): Int? = null
    override fun logError(tag: String, message: String) { onStatus("$tag: $message") }
    override fun logWarn(tag: String, message: String) { onStatus("$tag: $message") }
    override fun logInfo(tag: String, message: String) = Unit
    override fun logDebug(tag: String, message: String) = Unit
    override fun logVerbose(tag: String, message: String) = Unit
    override fun logStackTraceWithMessage(tag: String, message: String, e: Exception) {
        onStatus("$message: ${e.message}")
    }
    override fun logStackTrace(tag: String, e: Exception) {
        onStatus("$tag: ${e.message}")
    }

    override fun onScale(scale: Float): Float = scale.coerceIn(0.75f, 2.0f)
    override fun onSingleTapUp(e: MotionEvent) {
        view?.requestFocus()
        view?.let {
            val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
            imm.showSoftInput(it, SHOW_IMPLICIT)
        }
    }
    override fun shouldBackButtonBeMappedToEscape(): Boolean = true
    override fun shouldEnforceCharBasedInput(): Boolean = true
    override fun shouldUseCtrlSpaceWorkaround(): Boolean = false
    override fun isTerminalViewSelected(): Boolean = true
    override fun copyModeChanged(copyMode: Boolean) = Unit
    override fun onKeyDown(keyCode: Int, e: KeyEvent, session: TerminalSession): Boolean = false
    override fun onKeyUp(keyCode: Int, e: KeyEvent): Boolean = false
    override fun onLongPress(event: MotionEvent): Boolean = false
    override fun readControlKey(): Boolean = controlKey
    override fun readAltKey(): Boolean = altKey
    override fun readShiftKey(): Boolean = false
    override fun readFnKey(): Boolean = false
    override fun onCodePoint(codePoint: Int, ctrlDown: Boolean, session: TerminalSession): Boolean = false
    override fun onEmulatorSet() {
        onStatus("Local shell ready. Tap the terminal and type; use the keyboard key row for terminal controls.")
        session.write(
            """if [ -r "${'$'}HOME/.12droid-colour" ]; then
  saved_colour="${'$'}(cat "${'$'}HOME/.12droid-colour")"
  case "${'$'}saved_colour" in
    1|2|3|4|5|6|7|8) colour "${'$'}saved_colour" ;;
  esac
fi
"""
        )
    }
}
