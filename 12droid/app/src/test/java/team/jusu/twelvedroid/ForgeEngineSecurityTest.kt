package team.jusu.twelvedroid

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.io.File
import java.lang.reflect.InvocationTargetException
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
class ForgeEngineSecurityTest {
    private val engine = ForgeEngine(RuntimeEnvironment.getApplication())

    @Test
    fun rejectsParentTraversalInDeclaredExecutablePath() {
        val failure = invokeFailure("validateRelativePath", "../outside")
        assertTrue(failure is IllegalArgumentException)
    }

    @Test
    fun rejectsAbsoluteAndEmptyExecutablePaths() {
        assertTrue(invokeFailure("validateRelativePath", "/system/bin/sh") is IllegalArgumentException)
        assertTrue(invokeFailure("validateRelativePath", "bin//tool") is IllegalArgumentException)
    }

    @Test
    fun acceptsNestedPackageRelativeExecutablePath() {
        invoke("validateRelativePath", "bin/compiler")
    }

    @Test
    fun zipExtractionRejectsParentDirectoryTraversal() {
        val directory = createTempDir(prefix = "forge-security-")
        try {
            val archive = File(directory, "malicious.zip")
            ZipOutputStream(archive.outputStream()).use { zip ->
                zip.putNextEntry(ZipEntry("../escaped.txt"))
                zip.write("not allowed".toByteArray())
                zip.closeEntry()
            }
            val destination = File(directory, "stage").apply { mkdirs() }

            val failure = invokeFailure("extractSafely", archive, destination)
            assertTrue(failure is IllegalStateException)
            assertFalse(File(directory, "escaped.txt").exists())
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test
    fun extractsValidNestedZipEntryInsideStagingDirectory() {
        val directory = createTempDir(prefix = "forge-valid-")
        try {
            val archive = File(directory, "valid.zip")
            ZipOutputStream(archive.outputStream()).use { zip ->
                zip.putNextEntry(ZipEntry("bin/compiler"))
                zip.write("compiler payload".toByteArray())
                zip.closeEntry()
            }
            val destination = File(directory, "stage").apply { mkdirs() }

            invoke("extractSafely", archive, destination)

            assertEquals("compiler payload", File(destination, "bin/compiler").readText())
        } finally {
            directory.deleteRecursively()
        }
    }

    private fun invoke(methodName: String, vararg args: Any?) {
        val method = engine.javaClass.declaredMethods.first {
            it.name == methodName && it.parameterTypes.size == args.size
        }
        method.isAccessible = true
        method.invoke(engine, *args)
    }

    private fun invokeFailure(methodName: String, vararg args: Any?): Throwable {
        return try {
            invoke(methodName, *args)
            throw AssertionError("Expected $methodName to reject the supplied input.")
        } catch (error: InvocationTargetException) {
            error.targetException
        }
    }
}
