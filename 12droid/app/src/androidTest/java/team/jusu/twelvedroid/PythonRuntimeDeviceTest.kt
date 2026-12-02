package team.jusu.twelvedroid

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PythonRuntimeDeviceTest {
    @Test
    fun embeddedInterpreterExecutesCodeAndKeepsReplState() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        PythonRuntime.install(context)

        val assignment = PythonRuntime.execute(context, "answer = 40")
        assertEquals("", assignment.stdout)
        assertEquals("", assignment.stderr)
        assertFalse(assignment.needsMoreInput)

        val expression = PythonRuntime.execute(context, "print(answer + 2)")
        assertEquals("42\n", expression.stdout)
        assertEquals("", expression.stderr)

        val functionStart = PythonRuntime.execute(context, "def double(value):")
        assertTrue(functionStart.needsMoreInput)

        val functionBody = PythonRuntime.execute(context, "    return value * 2")
        assertTrue(functionBody.needsMoreInput)

        val functionEnd = PythonRuntime.execute(context, "")
        assertFalse(functionEnd.needsMoreInput)

        val functionCall = PythonRuntime.execute(context, "print(double(21))")
        assertEquals("42\n", functionCall.stdout)
        assertEquals("", functionCall.stderr)
    }

    @Test
    fun embeddedInterpreterRunsPythonFiles() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        PythonRuntime.install(context)
        val script = java.io.File(context.filesDir, "runtime-smoke.py")
        script.writeText("print('12Droid Python file execution passed')\n")
        val result = PythonRuntime.executeFile(context, script.absolutePath)
        assertTrue(result.stdout.contains("12Droid Python file execution passed"))
        assertEquals("", result.stderr)
    }
}
