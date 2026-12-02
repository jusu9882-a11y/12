package team.jusu.twelvedroid

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.io.File

@RunWith(RobolectricTestRunner::class)
class PythonRuntimeInstallTest {
    private val context = RuntimeEnvironment.getApplication()

    @Test
    fun builtInPythonIsDiscoverableWithoutRemoteRepository() {
        val runner = ForgeCommandRunner(context)
        val search = runner.execute("search python")
        assertTrue(search.contains("python ${PythonRuntime.VERSION}"))
        val details = runner.execute("info python")
        assertTrue(details.contains("Embedded CPython Android runtime"))
        assertTrue(details.contains("Standard library installed: false"))
    }

    @Test
    fun pythonCommandLauncherIsInstalledAlongsideForgeCommand() {
        val path = ForgeCommandInstaller.install(context)
        assertTrue(File(path, "12forge").canExecute())
        assertTrue(File(path, "python").canExecute())
        assertTrue(File(path, "python3").canExecute())
        assertTrue(File(path, "python3.14").canExecute())
        assertTrue(File(path, "python").readText().contains("python-exec:"))
    }
}
