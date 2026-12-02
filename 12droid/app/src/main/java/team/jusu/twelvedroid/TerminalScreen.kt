package team.jusu.twelvedroid

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.view.KeyEvent
import android.view.MotionEvent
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.runtime.key
import com.termux.terminal.TerminalSession
import com.termux.terminal.TerminalSessionClient
import com.termux.view.TerminalView
import com.termux.view.TerminalViewClient

private data class TerminalTab(
    val id: Int,
    val title: String,
    val session: TerminalSession,
    val callbacks: TerminalCallbacks
)

@Composable
fun RealTerminalScreen() {
    val context = LocalContext.current
    var status by remember { mutableStateOf("Starting Android shell…") }
    var commandInput by remember { mutableStateOf("") }
    val forgePath = remember(context) { ForgeEngine(context.applicationContext).executableSearchPath() }
    val devicePath = remember(context) { DeviceCommandInstaller.install(context.applicationContext) }

    fun createTab(id: Int): TerminalTab {
        val callbacks = TerminalCallbacks(context) { status = it }
        val session = TerminalSession(
            "/system/bin/sh",
            context.filesDir.absolutePath,
            arrayOf("sh"),
            arrayOf(
                "HOME=${context.filesDir.absolutePath}",
                "PREFIX=${context.filesDir.absolutePath}",
                "PATH=$devicePath:$forgePath",
                "TERM=xterm-256color",
                "LANG=C.UTF-8",
                "PS1=${'$'} "
            ),
            2000,
            callbacks
        )
        callbacks.session = session
        return TerminalTab(id, "Terminal $id", session, callbacks)
    }

    val sessions = remember(context, forgePath, devicePath) {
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

    fun addSession() {
        val tab = createTab(nextId)
        sessions.add(tab)
        activeId = tab.id
        commandInput = ""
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
        Modifier.fillMaxSize().padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Terminal", style = MaterialTheme.typography.headlineSmall)
            Button(onClick = ::addSession) { Text("+ New") }
        }
        Text(
            "Local Android shell • each tab runs its own independent shell process",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            sessions.forEach { tab ->
                if (tab.id == activeId) {
                    Button(onClick = { activeId = tab.id; commandInput = "" }) { Text(tab.title) }
                } else {
                    TextButton(onClick = { activeId = tab.id; commandInput = "" }) { Text(tab.title) }
                }
                TextButton(onClick = { closeSession(tab) }) { Text("×") }
            }
        }
        Text(status, style = MaterialTheme.typography.labelSmall)
        TerminalAdbConsole()
        key(activeTab.id) {
            AndroidView(
                factory = { viewContext ->
                    TerminalView(viewContext, null).apply {
                        setTerminalViewClient(activeTab.callbacks)
                        setTextSize(13)
                        attachSession(activeTab.session)
                        activeTab.callbacks.view = this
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
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = commandInput,
                onValueChange = { commandInput = it },
                modifier = Modifier.weight(1f),
                singleLine = true,
                label = { Text("Enter shell command") }
            )
            Button(
                enabled = commandInput.isNotBlank(),
                onClick = {
                    activeTab.session.write(commandInput + "\n")
                    commandInput = ""
                    status = "Command sent to ${activeTab.title}."
                }
            ) { Text("Run") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            TerminalKey("ESC") { activeTab.session.write("\u001b") }
            TerminalKey("TAB") { activeTab.session.write("\t") }
            TerminalKey("CTRL-C") { activeTab.session.write("\u0003") }
            TerminalKey("CTRL-D") { activeTab.session.write("\u0004") }
            TerminalKey("↑") { activeTab.session.write("\u001b[A") }
            TerminalKey("↓") { activeTab.session.write("\u001b[B") }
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
    override fun onSingleTapUp(e: MotionEvent) { view?.requestFocus() }
    override fun shouldBackButtonBeMappedToEscape(): Boolean = true
    override fun shouldEnforceCharBasedInput(): Boolean = true
    override fun shouldUseCtrlSpaceWorkaround(): Boolean = false
    override fun isTerminalViewSelected(): Boolean = true
    override fun copyModeChanged(copyMode: Boolean) = Unit
    override fun onKeyDown(keyCode: Int, e: KeyEvent, session: TerminalSession): Boolean = false
    override fun onKeyUp(keyCode: Int, e: KeyEvent): Boolean = false
    override fun onLongPress(event: MotionEvent): Boolean = false
    override fun readControlKey(): Boolean = false
    override fun readAltKey(): Boolean = false
    override fun readShiftKey(): Boolean = false
    override fun readFnKey(): Boolean = false
    override fun onCodePoint(codePoint: Int, ctrlDown: Boolean, session: TerminalSession): Boolean = false
    override fun onEmulatorSet() {
        onStatus("Terminal emulator attached.")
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
