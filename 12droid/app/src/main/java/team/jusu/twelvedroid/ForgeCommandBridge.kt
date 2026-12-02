package team.jusu.twelvedroid

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import java.util.concurrent.Executors

/**
 * Private, same-UID bridge between the interactive shell and the Kotlin 12Forge engine.
 * The terminal's shell invokes this receiver with an explicit package/component broadcast.
 */
class ForgeCommandReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        val command = intent.getStringExtra(EXTRA_COMMAND).orEmpty()
        executor.execute {
            try {
                val output = ForgeCommandRunner(context.applicationContext).execute(command)
                pending.setResultCode(-1) // Activity.RESULT_OK
                pending.setResultData(output)
            } catch (error: Exception) {
                pending.setResultCode(0) // Activity.RESULT_CANCELED
                pending.setResultData("12forge: ${error.message ?: "operation failed"}")
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val EXTRA_COMMAND = "team.jusu.twelvedroid.extra.FORGE_COMMAND"
        private val executor = Executors.newCachedThreadPool()
    }
}

class ForgeCommandRunner(private val context: Context) {
    private val engine = ForgeEngine(context)
    private val preferences = context.getSharedPreferences("12forge", Context.MODE_PRIVATE)

    fun execute(raw: String): String {
        val args = raw.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        val action = args.firstOrNull()?.lowercase() ?: "help"
        return when (action) {
            "help", "--help", "-h" -> help()
            "list" -> {
                val installed = engine.installedPackages()
                if (installed.isEmpty()) "No 12Forge packages installed."
                else installed.joinToString("\n") { "${it.name} ${it.version}" }
            }
            "search" -> {
                val term = args.drop(1).joinToString(" ")
                require(term.isNotBlank()) { "Usage: 12forge search <name>" }
                val matches = catalogue().filter {
                    it.name.contains(term, true) || it.description.contains(term, true)
                }
                if (matches.isEmpty()) "No packages match '$term'."
                else matches.joinToString("\n") { "${it.name} ${it.version} — ${it.description}" }
            }
            "info" -> {
                val name = packageArgument(args)
                val pkg = catalogue().firstOrNull { it.name == name }
                    ?: error("Package '$name' was not found in the verified catalogue.")
                val installed = engine.installedPackages().firstOrNull { it.name == name }
                buildString {
                    appendLine(pkg.name + " " + pkg.version)
                    if (pkg.description.isNotBlank()) appendLine(pkg.description)
                    append("Installed: ")
                    append(installed?.version ?: "no")
                }
            }
            "install", "update" -> {
                val name = packageArgument(args)
                val pkg = catalogue().firstOrNull { it.name == name }
                    ?: error("Package '$name' was not found in the verified catalogue.")
                val current = engine.installedPackages().firstOrNull { it.name == name }
                if (current?.version == pkg.version) "$name ${pkg.version} is already installed."
                else {
                    val result = engine.install(pkg)
                    "Installed ${result.name} ${result.version} (catalogue signature and archive SHA-256 verified)."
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
                engine.remove(name)
                "Removed $name."
            }
            "refresh" -> {
                val count = catalogue().size
                "Verified repository catalogue: $count package(s)."
            }
            else -> error("Unknown command '$action'. Run '12forge help'.")
        }
    }

    private fun catalogue() : List<ForgePackage> {
        val url = preferences.getString("repository_url", "").orEmpty()
        val key = preferences.getString("repository_public_key", "").orEmpty()
        require(url.isNotBlank() && key.isNotBlank()) {
            "No trusted repository configured. Open 12Forge in the app and set its HTTPS index URL and Ed25519 public key."
        }
        return engine.fetchCatalogue(url, key)
    }

    private fun packageArgument(args: List<String>): String {
        val name = args.getOrNull(1).orEmpty()
        require(name.matches(Regex("[a-z0-9][a-z0-9._+-]{0,63}"))) {
            "A valid package name is required."
        }
        return name
    }

    private fun help() = """
12Forge — 12Droid package manager

Usage:
  12forge search <term>       Search the verified repository
  12forge info <package>      Show package details and install status
  12forge install <package>   Download, verify and install a package
  12forge update <package>    Update one package
  12forge update-all          Update every installed package with a newer version
  12forge remove <package>    Remove an installed package
  12forge list                List locally installed packages
  12forge refresh             Verify and count repository packages
  12forge help                Show this help

Packages run with 12Droid's Android app UID and private storage; no root access is used.
""".trimIndent()
}

object ForgeCommandInstaller {
    fun install(context: Context): String {
        val bin = java.io.File(context.filesDir, "12forge/bin")
        check(bin.exists() || bin.mkdirs()) { "Could not create 12Forge command directory." }
        val script = java.io.File(bin, "12forge")
        script.writeText("""#!/system/bin/sh
# Same-UID, explicit-component bridge to the real Kotlin 12Forge engine.
if [ "${'$'}#" -eq 0 ]; then
  command_text="help"
else
  command_text="${'$'}*"
fi
response="\$(am broadcast --receiver-foreground -n team.jusu.twelvedroid/.ForgeCommandReceiver \\
  --es team.jusu.twelvedroid.extra.FORGE_COMMAND "${'$'}command_text" 2>&1)"
printf '%s\\n' "${'$'}response"
case "${'$'}response" in
  *"result=0"*) exit 1 ;;
esac
""")
        check(script.setExecutable(true, true)) { "Could not make 12forge executable." }
        return bin.absolutePath
    }
}
