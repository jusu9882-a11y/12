package team.jusu.twelvedroid

import android.content.Context
import android.util.Base64
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.nio.charset.StandardCharsets

data class PythonExecutionResult(
    val stdout: String,
    val stderr: String,
    val needsMoreInput: Boolean
)

/**
 * Embedded CPython runtime shipped as an official Android/Bionic distribution.
 *
 * Android does not expose a system-wide Python executable. The native interpreter
 * is loaded from the app's ABI-specific JNI libraries; the standard library is
 * activated into 12Forge private storage on \`12forge install python\`.
 */
object PythonRuntime {
    const val VERSION = "3.14.10"
    private const val ASSET_ROOT = "python"
    private val moreMarker = "\u001e12DROID_PYTHON_MORE\u001e"
    private var libraryLoaded = false

    private fun runtimeHome(context: Context) =
        File(context.filesDir, "12forge/runtimes/python/$VERSION")

    fun isInstalled(context: Context): Boolean =
        File(runtimeHome(context), ".12forge-python-installed").isFile

    @Synchronized
    fun install(context: Context): File {
        val root = File(context.filesDir, "12forge/runtimes/python")
        val active = runtimeHome(context)
        if (isInstalled(context)) return active
        check(!libraryLoaded) {
            "Python was already loaded in this app session. Restart 12Droid before reinstalling its runtime files."
        }
        check(root.exists() || root.mkdirs()) { "Could not create Python runtime storage." }
        val staging = File(root, ".$VERSION.staging")
        val backup = File(root, ".$VERSION.backup")
        staging.deleteRecursively()
        backup.deleteRecursively()
        check(staging.mkdirs()) { "Could not create Python staging directory." }
        try {
            extractAssetDirectory(context, ASSET_ROOT, staging)
            val library = File(staging, "lib/python3.14")
            check(File(library, "os.py").isFile && File(library, "code.py").isFile) {
                "The bundled CPython standard library is incomplete."
            }
            check(File(library, "lib-dynload").isDirectory) {
                "The bundled CPython native extension modules are missing."
            }
            File(staging, "cwd").mkdirs()
            File(staging, "site-packages").mkdirs()
            File(staging, ".12forge-python-installed").writeText(VERSION)
            if (active.exists()) {
                check(active.renameTo(backup)) { "Could not stage the previous Python runtime." }
            }
            if (!staging.renameTo(active)) {
                if (backup.exists()) backup.renameTo(active)
                error("Could not activate the Python runtime.")
            }
            backup.deleteRecursively()
            return active
        } catch (error: Exception) {
            staging.deleteRecursively()
            if (backup.exists() && !active.exists()) backup.renameTo(active)
            throw error
        }
    }

    @Synchronized
    fun remove(context: Context) {
        check(!libraryLoaded) {
            "Python is loaded in this app session. Close 12Droid and restart it before removing the runtime."
        }
        val active = runtimeHome(context)
        if (active.exists()) {
            check(active.deleteRecursively()) { "Could not remove the Python runtime files." }
        }
    }

    fun execute(
        context: Context,
        source: String,
        workingDirectory: String = context.filesDir.absolutePath
    ): PythonExecutionResult {
        ensureStarted(context)
        val result = nativeExecute(source, workingDirectory)
            ?: error("The embedded Python interpreter returned no result.")
        check(result.size == 3) { "The embedded Python interpreter returned an invalid result." }
        return PythonExecutionResult(
            stdout = result[0].orEmpty(),
            stderr = result[1].orEmpty(),
            needsMoreInput = result[2] == "1"
        )
    }

    fun executeFile(
        context: Context,
        path: String,
        workingDirectory: String = context.filesDir.absolutePath
    ): PythonExecutionResult {
        val encoded = Base64.encodeToString(path.toByteArray(StandardCharsets.UTF_8), Base64.NO_WRAP)
        return execute(
            context,
            "import base64, runpy; runpy.run_path(base64.b64decode('$encoded').decode('utf-8'), run_name='__main__')",
            workingDirectory
        )
    }

    fun version(context: Context): String {
        if (!isInstalled(context)) return "Python $VERSION (not installed)"
        ensureStarted(context)
        return nativeVersion()
    }

    private fun ensureStarted(context: Context) {
        check(isInstalled(context)) { "Python is not installed. Run '12forge install python' first." }
        synchronized(this) {
            if (!libraryLoaded) {
                System.loadLibrary("python_bridge")
                libraryLoaded = true
            }
            val home = runtimeHome(context)
            nativeStart(home.absolutePath, context.cacheDir.absolutePath)
        }
    }

    private fun extractAssetDirectory(context: Context, assetPath: String, target: File) {
        val names = context.assets.list(assetPath)
            ?: throw IOException("Could not list bundled Python asset directory: $assetPath")
        check(target.exists() || target.mkdirs()) { "Could not create Python directory: $target" }
        for (name in names) {
            val childAsset = "$assetPath/$name"
            val input = try {
                context.assets.open(childAsset)
            } catch (_: FileNotFoundException) {
                extractAssetDirectory(context, childAsset, File(target, name))
                continue
            }
            input.use { stream ->
                // Android's asset packager treats .gz specially. The build renames
                // those assets with one trailing dash; restore the original name.
                val outputName = if (name.endsWith("-")) name.dropLast(1) else name
                val output = File(target, outputName)
                output.parentFile?.let { parent ->
                    check(parent.exists() || parent.mkdirs()) { "Could not create $parent" }
                }
                output.outputStream().use { outputStream -> stream.copyTo(outputStream) }
            }
        }
    }

    private external fun nativeStart(home: String, tempDirectory: String)
    private external fun nativeExecute(source: String, workingDirectory: String): Array<String>?
    private external fun nativeVersion(): String

    internal fun appendContinuationMarker(result: PythonExecutionResult): String =
        result.stdout + result.stderr + if (result.needsMoreInput) moreMarker else ""

    internal fun continuationMarker(): String = moreMarker
}
