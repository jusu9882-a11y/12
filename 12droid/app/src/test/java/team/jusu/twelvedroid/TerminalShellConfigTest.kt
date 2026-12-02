package team.jusu.twelvedroid

import android.content.Context
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class TerminalShellConfigTest {
    @Test
    fun writesInteractiveHistoryAndPromptConfiguration() {
        val context = RuntimeEnvironment.getApplication<Context>()

        val profile = TerminalShellConfig.ensure(context)
        val contents = profile.readText()

        assertTrue(profile.isFile)
        assertTrue(contents.contains("HISTFILE=\"${'$'}HOME/.12droid_history\""))
        assertTrue(contents.contains("HISTSIZE=1000"))
        assertTrue(contents.contains("set -o emacs"))
        assertTrue(contents.contains("PS1='${'$'}{PWD} [${'$'}?] ${'$'} '"))
    }

    @Test
    fun doesNotRewriteAnUnchangedProfile() {
        val context = RuntimeEnvironment.getApplication<Context>()

        val first = TerminalShellConfig.ensure(context)
        val firstModified = first.lastModified()
        val second = TerminalShellConfig.ensure(context)

        assertEquals(first.absolutePath, second.absolutePath)
        assertEquals(firstModified, second.lastModified())
    }
}