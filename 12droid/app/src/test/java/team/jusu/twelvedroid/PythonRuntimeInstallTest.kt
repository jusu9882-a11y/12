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
    fun forgeInstallsAndRemovesBundledAndroidPythonRuntime() {
        PythonRuntime.remove(context)

        val output = ForgeCommandRunner(context).execute("install python")
        assertTrue(output.contains("Installed embedded CPython ${PythonRuntime.VERSION}"))
        assertTrue(PythonRuntime.isInstalled(context))

        val home = File(context.filesDir, "12forge/runtimes/python/${PythonRuntime.VERSION}")
        assertTrue(File(home, "lib/python3.14/os.py").isFile)
        assertTrue(File(home, "lib/python3.14/code.py").isFile)
        assertTrue(File(home, "lib/python3.14/lib-dynload").isDirectory)

        val details = ForgeCommandRunner(context).execute("info python")
        assertTrue(details.contains("Embedded CPython Android runtime"))
        assertTrue(details.contains("Standard library installed: true"))

        val installed = ForgeCommandRunner(context).execute("list")
        assertTrue(installed.contains("python ${PythonRuntime.VERSION}"))

        ForgeCommandRunner(context).execute("remove python")
        assertFalse(PythonRuntime.isInstalled(context))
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
