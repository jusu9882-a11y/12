package team.jusu.twelvedroid

import android.content.Context
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class TerminalSessionStoreTest {
    private val context: Context
        get() = RuntimeEnvironment.getApplication()

    @Test
    fun savesAndRestoresTabsSelectionAndSplitLayout() {
        val store = TerminalSessionStore(context)
        val workspace = TerminalWorkspaceMetadata(
            sessions = listOf(
                TerminalSessionMetadata(3, "Terminal 3", context.filesDir.absolutePath),
                TerminalSessionMetadata(7, "Build", context.cacheDir.absolutePath)
            ),
            activeId = 7,
            focusedId = 3,
            splitId = 3,
            nextId = 8
        )

        store.save(workspace)

        assertEquals(workspace, store.load(context.filesDir.absolutePath))
    }

    @Test
    fun latestShellWorkingDirectoryOverridesOlderMetadata() {
        val store = TerminalSessionStore(context)
        val sessionId = 11
        val recorded = context.cacheDir.canonicalPath
        store.save(
            TerminalWorkspaceMetadata(
                sessions = listOf(TerminalSessionMetadata(sessionId, "Terminal 11", context.filesDir.absolutePath)),
                activeId = sessionId,
                focusedId = sessionId,
                splitId = null,
                nextId = 12
            )
        )
        store.workingDirectoryFile(sessionId).writeText(recorded)

        assertEquals(
            recorded,
            store.resolveWorkingDirectory(sessionId, context.filesDir.absolutePath, context.filesDir.absolutePath)
        )
    }

    @Test
    fun invalidSavedDirectoryFallsBackToExistingDirectory() {
        val store = TerminalSessionStore(context)

        val result = store.resolveWorkingDirectory(99, "/missing/12droid/path", context.cacheDir.absolutePath)

        assertEquals(context.cacheDir.canonicalPath, result)
    }

    @Test
    fun deletingSessionRemovesItsWorkingDirectoryRecord() {
        val store = TerminalSessionStore(context)
        val file = store.workingDirectoryFile(13)
        file.writeText(context.cacheDir.absolutePath)

        store.deleteWorkingDirectory(13)

        assertTrue(!file.exists())
    }
}
