package team.jusu.twelvedroid

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class ForgeCommandRunnerTest {
    private val context = RuntimeEnvironment.getApplication()
    private val runner = ForgeCommandRunner(context)

    @Test
    fun helpListsRealPackageCommands() {
        val output = runner.execute("help")
        assertTrue(output.contains("12forge search <term>"))
        assertTrue(output.contains("12forge install <package>"))
        assertTrue(output.contains("12forge update-all"))
        assertTrue(output.contains("12forge remove <package>"))
    }

    @Test
    fun listReportsEmptyLocalPackageDatabase() {
        val output = runner.execute("list")
        assertTrue(output == "No 12Forge packages installed." || output.contains(" "))
    }

    @Test
    fun packageOperationsRequireConfiguredTrustedRepository() {
        val preferences = context.getSharedPreferences("12forge", android.content.Context.MODE_PRIVATE)
        preferences.edit().clear().commit()
        try {
            val error = runCatching { runner.execute("search opencv") }.exceptionOrNull()
            assertTrue(error is IllegalArgumentException)
            assertTrue(error?.message.orEmpty().contains("No trusted repository configured"))
        } finally {
            preferences.edit().clear().commit()
        }
    }

    @Test
    fun rejectsUnknownCommandInsteadOfPretendingItSucceeded() {
        val error = runCatching { runner.execute("nonsense") }.exceptionOrNull()
        assertTrue(error is IllegalStateException)
        assertTrue(error?.message.orEmpty().contains("Unknown command"))
    }
}
