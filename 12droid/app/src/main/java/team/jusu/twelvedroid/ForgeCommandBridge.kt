package team.jusu.twelvedroid

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Base64
import java.nio.charset.StandardCharsets
import java.io.File
import java.util.concurrent.Executors

/** Private terminal-to-engine bridge with request-specific output and exit-status files. */
class ForgeCommandReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val requestId = intent.getStringExtra(EXTRA_REQUEST_ID).orEmpty()
        if (!requestId.matches(Regex("[0-9]{1,20}"))) return
        val command = intent.getStringExtra(EXTRA_COMMAND).orEmpty()
        val pending = goAsync()
        executor.execute {
            val directory = File(context.filesDir, "12forge/commands")
            try {
                check(directory.exists() || directory.mkdirs()) { "Could not create command result directory." }
                val result = runCatching { ForgeCommandRunner(context.applicationContext).execute(command) }
                val outputTemp = File(directory, "$requestId.output.tmp")
                val statusTemp = File(directory, "$requestId.status.tmp")
                outputTemp.writeText(result.getOrElse { "12forge: ${it.message ?: "operation failed"}" })
                statusTemp.writeText(if (result.isSuccess) "0" else "1")
                check(outputTemp.renameTo(File(directory, "$requestId.output"))) { "Could not publish command output." }
                check(statusTemp.renameTo(File(directory, "$requestId.status"))) { "Could not publish command status." }
            } catch (_: Exception) {
                // The shell client reports a timeout if the result cannot be published.
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val EXTRA_COMMAND = "team.jusu.twelvedroid.extra.FORGE_COMMAND"
        const val EXTRA_REQUEST_ID = "team.jusu.twelvedroid.extra.FORGE_REQUEST_ID"
        private val executor = Executors.newCachedThreadPool()
    }
}

class ForgeCommandRunner(private val context: Context) {
    private val engine = ForgeEngine(context)
    private val preferences = context.getSharedPreferences("12forge", Context.MODE_PRIVATE)

    fun execute(raw: String): String {
        if (raw.startsWith("python-exec:")) {
            val payload = raw.substringAfter("python-exec:")
            val separator = payload.indexOf(':')
            require(separator > 0) { "Invalid encoded Python command or working directory." }
            val encodedWorkingDirectory = payload.substring(0, separator)
            val encodedSource = payload.substring(separator + 1)
            require(
                encodedWorkingDirectory.matches(Regex("[A-Za-z0-9+/=]+")) &&
                    encodedSource.matches(Regex("[A-Za-z0-9+/=]*"))
            ) {
                "Invalid encoded Python command or working directory."
            }
            val workingDirectory = String(Base64.decode(encodedWorkingDirectory, Base64.DEFAULT), StandardCharsets.UTF_8)
            val source = String(Base64.decode(encodedSource, Base64.DEFAULT), StandardCharsets.UTF_8)
            return PythonRuntime.appendContinuationMarker(
                PythonRuntime.execute(context, source, workingDirectory)
            )
        }
        if (raw == "python-version") return PythonRuntime.version(context)

        val args = raw.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        val action = args.firstOrNull()?.lowercase() ?: "help"
        return when (action) {
            "help", "--help", "-h" -> help()
            "list" -> {
                val lines = engine.installedPackages().map { "${it.name} ${it.version}" }.toMutableList()
                if (PythonRuntime.isInstalled(context)) lines += "python ${PythonRuntime.VERSION} (embedded)"
                if (lines.isEmpty()) "No 12Forge packages installed."
                else lines.joinToString("\n")
            }
            "search" -> {
                val term = args.drop(1).joinToString(" ")
                require(term.isNotBlank()) { "Usage: 12forge search <term>" }
                val builtin = if (term.contains("python", true)) {
                    listOf("python ${PythonRuntime.VERSION} — embedded CPython Android runtime")
                } else emptyList()
                val available = if (builtin.isNotEmpty()) {
                    runCatching { catalogue() }.getOrDefault(emptyList())
                } else {
                    catalogue()
                }
                val matches = available.filter {
                    it.name.contains(term, true) || it.description.contains(term, true)
                }
                val lines = builtin + matches.map { "${it.name} ${it.version} — ${it.description}" }
                if (lines.isEmpty()) "No packages match '$term'."
                else lines.joinToString("\n")
            }
            "info" -> {
                val name = packageArgument(args)
                if (name == "python") {
                    buildString {
                        appendLine("python ${PythonRuntime.VERSION}")
                        appendLine("Embedded CPython Android runtime (arm64-v8a).")
                        appendLine("Native interpreter: packaged with 12Droid.")
                        appendLine("Standard library installed: ${PythonRuntime.isInstalled(context)}")
                        append("Runtime location: 12Forge private storage")
                    }
                } else {
                    val pkg = catalogue().firstOrNull { it.name == name }
                        ?: error("Package '$name' was not found in the verified catalogue.")
                    val installed = engine.installedPackages().firstOrNull { it.name == name }
                    buildString {
                        appendLine("${pkg.name} ${pkg.version}")
                        if (pkg.description.isNotBlank()) appendLine(pkg.description)
                        appendLine("Android ABI: ${pkg.supportedAbis.sorted().joinToString()}")
                        appendLine("Minimum Android API: ${pkg.minAndroidApi}")
                        append("Installed: ")
                        append(installed?.version ?: "no")
                    }
                }
            }
            "install", "update" -> {
                val name = packageArgument(args)
                if (name == "python") {
                    if (action == "update") {
                        error("CPython ${PythonRuntime.VERSION} is packaged with this 12Droid build. Update 12Droid to update the native interpreter.")
                    } else {
                        val installed = PythonRuntime.install(context)
                        "Installed embedded CPython ${PythonRuntime.VERSION} standard library at ${installed.absolutePath}. The native interpreter is included in 12Droid."
                    }
                } else {
                    val pkg = catalogue().firstOrNull { it.name == name }
                        ?: error("Package '$name' was not found in the verified catalogue.")
                    val current = engine.installedPackages().firstOrNull { it.name == name }
                    if (current?.version == pkg.version) "$name ${pkg.version} is already installed."
                    else {
                        val installed = engine.install(pkg)
                        "Installed ${installed.name} ${installed.version}; signature and archive checksum verified."
                    }
                }
            }
            "upgrade", "update-all" -> {
                val available = catalogue()
                val installed = engine.installedPackages()
                var changed = 0
                installed.forEach { current ->
                    val candidate = available.firstOrNull { it.name == current.name }
                    if (candidate != null && candidate.version != current.version) {
                        engine.install(candidate)
                        changed++
                    }
                }
                "12Forge updated $changed package(s)."
            }
            "remove", "uninstall" -> {
                val name = packageArgument(args)
                if (name == "python") {
                    PythonRuntime.remove(context)
                    "Removed Python ${PythonRuntime.VERSION} runtime files."
                } else {
                    engine.remove(name)
                    "Removed $name."
                }
            }
            "refresh" -> "Verified repository catalogue: ${catalogue().size} package(s)."
            else -> error("Unknown command '$action'. Run '12forge help'.")
        }
    }

    private fun catalogue(): List<ForgePackage> {
        val url = preferences.getString("repository_url", "").orEmpty()
        val key = preferences.getString("repository_public_key", "").orEmpty()
        require(url.isNotBlank() && key.isNotBlank()) {
            "No trusted repository configured. Open 12Forge and configure its HTTPS index URL and Ed25519 public key."
        }
        return engine.fetchCatalogue(url, key)
    }

    private fun packageArgument(args: List<String>): String {
        val name = args.getOrNull(1).orEmpty()
        require(name.matches(Regex("[a-z0-9][a-z0-9._+-]{0,63}"))) { "A valid package name is required." }
        return name
    }

    private fun help() = """
12Forge — 12Droid package manager

Usage:
  12forge search <term>       Search the verified repository
  12forge info <package>      Show package details and install status
  12forge install <package>   Install a package or activate built-in Python
  12forge install python      Activate embedded CPython 3.14.10 (ARM64)
  12forge update <package>    Update one package
  12forge update-all          Update installed packages
  12forge remove <package>    Remove an installed package
  12forge list                List locally installed packages
  12forge refresh             Verify and count repository packages
  12forge help                Show this help

Python is embedded in 12Droid; its standard library is activated in private storage.
Other packages install from a verified HTTPS repository. No root access is used.
""".trimIndent()
}

object ForgeCommandInstaller {
    fun install(context: Context): String {
        val bin = File(context.filesDir, "12forge/bin")
        check(bin.exists() || bin.mkdirs()) { "Could not create 12Forge command directory." }
        val resultDirectory = File(context.filesDir, "12forge/commands")
        check(resultDirectory.exists() || resultDirectory.mkdirs()) { "Could not create command result directory." }
        val script = File(bin, "12forge")
        script.writeText("""#!/system/bin/sh
if [ "${'$'}#" -eq 0 ]; then
  command_text="help"
else
  command_text="${'$'}*"
fi
request_id="${'$'}${'$'}"
result_dir="${resultDirectory.absolutePath}"
output_file="${'$'}result_dir/${'$'}request_id.output"
status_file="${'$'}result_dir/${'$'}request_id.status"
rm -f "${'$'}output_file" "${'$'}status_file"
am broadcast --receiver-foreground -n team.jusu.twelvedroid/.ForgeCommandReceiver \\
  --es team.jusu.twelvedroid.extra.FORGE_COMMAND "${'$'}command_text" \\
  --es team.jusu.twelvedroid.extra.FORGE_REQUEST_ID "${'$'}request_id" >/dev/null 2>&1
attempt=0
while [ "${'$'}attempt" -lt 60 ]; do
  if [ -f "${'$'}output_file" ] && [ -f "${'$'}status_file" ]; then
    cat "${'$'}output_file"
    result="$(cat "${'$'}status_file")"
    rm -f "${'$'}output_file" "${'$'}status_file"
    exit "${'$'}result"
  fi
  sleep 1
  attempt=$((attempt + 1))
done
echo "12forge: command bridge timed out; keep 12Droid open and try again." >&2
exit 1
""")
        check(script.setExecutable(true, true)) { "Could not make 12forge executable." }
        PythonCommandInstaller.install(context)
        return bin.absolutePath
    }
}
