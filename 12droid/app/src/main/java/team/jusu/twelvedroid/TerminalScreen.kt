package team.jusu.twelvedroid

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.unit.dp
import com.termux.terminal.TerminalSession
import com.termux.terminal.TerminalSessionClient
import com.termux.view.TerminalView
import com.termux.view.TerminalViewClient

@Composable
fun RealTerminalScreen() {
    val context = LocalContext.current
    val status = remember { mutableStateOf("Starting Android shell…") }
    val forgePath = remember(context) { ForgeEngine(context.applicationContext).executableSearchPath() }
    val devicePath = remember(context) { DeviceCommandInstaller.install(context.applicationContext) }
    val callbacks = remember(context) { TerminalCallbacks(context) { status.value = it } }
    val session = remember(context) {
        TerminalSession(
            "/system/bin/sh",
            context.filesDir.absolutePath,
            arrayOf("sh"),
            arrayOf(
                "HOME=${context.filesDir.absolutePath}",
                "PREFIX=${context.filesDir.absolutePath}",
                "PATH=$devicePath:$forgePath",
                "TERM=xterm-256color",
                "LANG=C.UTF-8"
            ),
            2000,
            callbacks
        ).also { callbacks.session = it }
    }

    DisposableEffect(session) {
        onDispose { if (session.pid > 0) session.finishIfRunning() }
    }

    Column(
        Modifier.fillMaxSize().padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text("Terminal", style = MaterialTheme.typography.headlineSmall)
        Text(
            "Local Android shell • app-private working directory",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(status.value, style = MaterialTheme.typography.labelSmall)
        TerminalAdbConsole()
        AndroidView(
            factory = { viewContext ->
                TerminalView(viewContext, null).apply {
                    setTerminalViewClient(callbacks)
                    setTextSize(13)
                    attachSession(session)
                    callbacks.view = this
                }
            },
            modifier = Modifier.fillMaxWidth().weight(1f),
            update = { view ->
                if (view.mTermSession !== session) view.attachSession(session)
            }
        )
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            TerminalKey("ESC") { session.write("\u001b") }
            TerminalKey("TAB") { session.write("\t") }
            TerminalKey("CTRL-C") { session.write("\u0003") }
            TerminalKey("CTRL-D") { session.write("\u0004") }
            TerminalKey("↑") { session.write("\u001b[A") }
            TerminalKey("↓") { session.write("\u001b[B") }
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
        // Restore the last valid preset whenever a fresh PTY session is attached.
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
