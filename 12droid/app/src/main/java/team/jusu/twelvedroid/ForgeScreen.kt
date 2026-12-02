package team.jusu.twelvedroid

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun ForgeScreen() {
    val context = LocalContext.current
    val engine = remember { ForgeEngine(context.applicationContext) }
    val scope = rememberCoroutineScope()
    val preferences = remember { context.getSharedPreferences("12forge", android.content.Context.MODE_PRIVATE) }
    var repository by remember { mutableStateOf(preferences.getString("repository_url", "").orEmpty()) }
    var trustedKey by remember { mutableStateOf(preferences.getString("repository_public_key", "").orEmpty()) }
    var query by remember { mutableStateOf("") }
    var catalogue by remember { mutableStateOf(emptyList<ForgePackage>()) }
    var installed by remember { mutableStateOf(emptyList<ForgeInstalledPackage>()) }
    var status by remember { mutableStateOf("Add a repository URL and its trusted Ed25519 public key to verify the catalogue.") }
    var busy by remember { mutableStateOf(false) }

    fun <T> runForge(message: String, action: suspend () -> T, onSuccess: (T) -> Unit = {}) {
        if (busy) return
        busy = true
        status = message
        scope.launch {
            try {
                val result = withContext(Dispatchers.IO) { action() }
                onSuccess(result)
                installed = withContext(Dispatchers.IO) { engine.installedPackages() }
                status = when (result) {
                    is String -> result
                    else -> "12Forge operation completed."
                }
            } catch (error: Exception) {
                status = error.message ?: "12Forge operation failed."
            } finally {
                busy = false
            }
        }
    }

    val filtered = catalogue.filter {
        query.isBlank() || it.name.contains(query, true) || it.description.contains(query, true)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("12Forge", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text("Package and toolchain manager", style = MaterialTheme.typography.labelMedium)
                OutlinedTextField(
                    value = repository,
                    onValueChange = {
                        repository = it
                        preferences.edit().putString("repository_url", it).apply()
                    },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Trusted HTTPS repository index") },
                    placeholder = { Text("https://packages.example/index.json") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = trustedKey,
                    onValueChange = {
                        trustedKey = it
                        preferences.edit().putString("repository_public_key", it).apply()
                    },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Trusted Ed25519 public key (Base64 X.509)") },
                    placeholder = { Text("Paste the repository publisher public key") },
                    minLines = 2,
                    maxLines = 3
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        enabled = !busy && repository.startsWith("https://") && trustedKey.isNotBlank(),
                        onClick = {
                            runForge(
                                "Loading and verifying repository catalogue…",
                                action = { engine.fetchCatalogue(repository, trustedKey) },
                                onSuccess = { catalogue = it }
                            )
                        }
                    ) { Text("Refresh catalogue") }
                    TextButton(
                        enabled = !busy,
                        onClick = {
                            runForge("Refreshing installed packages…", action = { engine.installedPackages() }, onSuccess = { installed = it })
                        }
                    ) { Text("Installed") }
                }
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Search packages") },
                    singleLine = true
                )
                if (busy) CircularProgressIndicator()
                Text(status, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("Installed locally (${installed.size})", fontWeight = FontWeight.SemiBold)
            }
        }
        if (installed.isEmpty()) {
            item { Text("No packages installed yet.", style = MaterialTheme.typography.bodySmall) }
        } else {
            items(installed, key = { "installed:${it.name}" }) { pkg ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp)) {
                        Text(pkg.name, fontWeight = FontWeight.SemiBold)
                        Text("Version ${pkg.version}", style = MaterialTheme.typography.bodySmall)
                        TextButton(
                            enabled = !busy,
                            onClick = {
                                runForge("Removing ${pkg.name}…", action = {
                                    engine.remove(pkg.name)
                                    "Removed ${pkg.name}."
                                })
                            }
                        ) { Text("Remove") }
                    }
                }
            }
        }
        item { Text("Repository packages (${catalogue.size})", fontWeight = FontWeight.SemiBold) }
        if (filtered.isEmpty()) {
            item {
                Text(
                    if (catalogue.isEmpty()) "No repository configured or no catalogue loaded yet."
                    else "No packages match your search.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        } else {
            items(filtered, key = { "catalogue:${it.name}" }) { pkg ->
                val current = installed.firstOrNull { it.name == pkg.name }
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp)) {
                        Text(pkg.name, fontWeight = FontWeight.SemiBold)
                        Text("Version ${pkg.version}", style = MaterialTheme.typography.labelMedium)
                        if (pkg.description.isNotBlank()) Text(pkg.description, style = MaterialTheme.typography.bodySmall)
                        Button(
                            enabled = !busy && current?.version != pkg.version,
                            onClick = {
                                runForge(
                                    "Verifying and installing ${pkg.name}…",
                                    action = {
                                        val result = engine.install(pkg)
                                        "Installed ${result.name} ${result.version} after checksum verification."
                                    }
                                )
                            }
                        ) { Text(if (current == null) "Install" else "Update") }
                    }
                }
            }
        }
        item {
            Text(
                "Packages install inside 12Droid's private storage. A valid Ed25519 signature is required for every catalogue refresh. Configure the publisher public key from a trusted source. Package ZIPs are checked against signed SHA-256 hashes before installation. No root access is used.",
                modifier = Modifier.padding(bottom = 20.dp),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
