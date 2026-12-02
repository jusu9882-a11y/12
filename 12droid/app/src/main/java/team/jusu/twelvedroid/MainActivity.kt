package team.jusu.twelvedroid

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Divider
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { TwelveDroidApp() }
    }
}

private enum class Destination(val title: String) {
    WORKSPACE("Workspace"), EDITOR("Editor"), TERMINAL("Terminal"), DEVICE("Device"), FORGE("12Forge")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TwelveDroidApp() {
    val context = LocalContext.current
    val storage = remember { WorkspaceStorage(context.applicationContext) }
    var destination by rememberSaveable { mutableStateOf(Destination.WORKSPACE) }
    var rootUriText by rememberSaveable { mutableStateOf(storage.savedRoot()?.toString().orEmpty()) }
    var currentUriText by rememberSaveable { mutableStateOf(rootUriText) }
    val folderStack = remember { mutableStateListOf<String>() }
    var entries by remember { mutableStateOf(emptyList<WorkspaceEntry>()) }
    var openFileUriText by rememberSaveable { mutableStateOf("") }
    var openFileName by rememberSaveable { mutableStateOf("") }
    var source by rememberSaveable { mutableStateOf("") }
    var status by rememberSaveable { mutableStateOf("Choose a project folder to get started.") }

    fun refreshFolder(uri: Uri, resetStack: Boolean = false) {
        currentUriText = uri.toString()
        entries = try {
            storage.list(uri)
        } catch (error: Exception) {
            status = error.message ?: "Could not read this folder."
            emptyList()
        }
        if (resetStack) {
            folderStack.clear()
        }
    }

    LaunchedEffect(rootUriText) {
        rootUriText.toUriOrNull()?.let { savedUri ->
            currentUriText = savedUri.toString()
            folderStack.clear()
            try {
                entries = storage.list(savedUri)
            } catch (error: Exception) {
                status = error.message ?: "The saved project folder is no longer available."
            }
        }
    }

    val folderPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
                storage.rememberRoot(uri)
                rootUriText = uri.toString()
                refreshFolder(uri, resetStack = true)
                status = "Project folder connected. Access is limited to the folder you selected."
            } catch (error: Exception) {
                status = "Folder access could not be saved: ${error.message ?: "permission unavailable"}"
            }
        }
    }

    MaterialTheme {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text("12Droid", fontWeight = FontWeight.Bold)
                            Text("Android development environment", style = MaterialTheme.typography.labelSmall)
                        }
                    },
                    navigationIcon = {
                        if (destination == Destination.EDITOR && openFileUriText.isNotEmpty()) {
                            TextButton(onClick = { destination = Destination.WORKSPACE }) {
                                Icon(Icons.Default.ArrowBack, contentDescription = "Back")
                            }
                        }
                    }
                )
            },
            bottomBar = {
                NavigationBar {
                    Destination.entries.forEach { item ->
                        NavigationBarItem(
                            selected = destination == item,
                            onClick = { destination = item },
                            icon = {
                                Icon(
                                    when (item) {
                                        Destination.WORKSPACE -> Icons.Default.FolderOpen
                                        Destination.EDITOR -> Icons.Default.Code
                                        Destination.TERMINAL -> Icons.Default.Terminal
                                        Destination.DEVICE -> Icons.Default.Info
                                        Destination.FORGE -> Icons.Default.Build
                                    },
                                    contentDescription = item.title
                                )
                            },
                            label = { Text(item.title) }
                        )
                    }
                }
            }
        ) { padding ->
            Surface(Modifier.fillMaxSize().padding(padding)) {
                Box(Modifier.fillMaxSize()) {
                    TerminalScreen(
                        projectRootUri = rootUriText.toUriOrNull(),
                        modifier = Modifier.fillMaxSize().graphicsLayer {
                            if (destination != Destination.TERMINAL) {
                                alpha = 0f
                                scaleX = 0f
                                scaleY = 0f
                            }
                        }
                    )
                    if (destination != Destination.TERMINAL) {
                        when (destination) {
                    Destination.WORKSPACE -> WorkspaceScreen(
                        rootUriText = rootUriText,
                        currentUriText = currentUriText,
                        entries = entries,
                        status = status,
                        onChooseFolder = { folderPicker.launch(null) },
                        onRefresh = { currentUriText.toUriOrNull()?.let { refreshFolder(it) } },
                        onGoUp = {
                            if (folderStack.isNotEmpty()) {
                                val parent = Uri.parse(folderStack.removeAt(folderStack.lastIndex))
                                refreshFolder(parent)
                            } else {
                                rootUriText.toUriOrNull()?.let { refreshFolder(it, resetStack = true) }
                            }
                        },
                        onCreate = { name, isDirectory ->
                            try {
                                val current = currentUriText.toUriOrNull() ?: error("Choose a project folder first.")
                                val created = if (isDirectory) storage.createDirectory(current, name)
                                    else storage.createTextFile(current, name)
                                refreshFolder(current)
                                status = "Created ${created.name ?: name}"
                                if (!isDirectory) {
                                    source = ""
                                    openFileUriText = created.uri.toString()
                                    openFileName = created.name ?: name
                                    destination = Destination.EDITOR
                                }
                            } catch (error: Exception) {
                                status = error.message ?: "Could not create item."
                            }
                        },
                        onRename = { entry, newName ->
                            try {
                                storage.rename(entry.uri, newName)
                                currentUriText.toUriOrNull()?.let { refreshFolder(it) }
                                status = "Renamed to $newName"
                            } catch (error: Exception) {
                                status = error.message ?: "Rename failed."
                            }
                        },
                        onDelete = { entry ->
                            try {
                                storage.delete(entry.uri)
                                currentUriText.toUriOrNull()?.let { refreshFolder(it) }
                                status = "Deleted ${entry.name}"
                            } catch (error: Exception) {
                                status = error.message ?: "Delete failed."
                            }
                        },
                        onOpenEntry = { entry ->
                            if (entry.isDirectory) {
                                currentUriText.toUriOrNull()?.let { folderStack.add(it.toString()) }
                                refreshFolder(entry.uri)
                            } else {
                                try {
                                    if (!storage.isLikelyText(entry.name)) {
                                        status = "This file looks binary. Open it with a suitable external app instead."
                                    } else {
                                        source = storage.read(entry.uri)
                                        openFileUriText = entry.uri.toString()
                                        openFileName = entry.name
                                        status = "Opened $openFileName"
                                        destination = Destination.EDITOR
                                    }
                                } catch (error: Exception) {
                                    status = error.message ?: "Could not open this file."
                                }
                            }
                        }
                    )
                    Destination.EDITOR -> EditorScreen(
                        fileName = openFileName,
                        source = source,
                        status = status,
                        onSourceChange = { source = it },
                        onSave = {
                            try {
                                if (openFileUriText.isBlank()) error("Open a project file before saving.")
                                storage.write(Uri.parse(openFileUriText), source)
                                status = "Saved $openFileName"
                            } catch (error: Exception) {
                                status = error.message ?: "Save failed."
                            }
                        }
                    )
                    Destination.TERMINAL -> Unit
                    Destination.DEVICE -> DeviceScreen()
                    Destination.FORGE -> ForgeScreen()
                        }
                    }
                }
            }
        }
    }
}

private fun String.toUriOrNull(): Uri? = takeIf { it.isNotBlank() }?.let(Uri::parse)

@Composable
private fun WorkspaceScreen(
    rootUriText: String,
    currentUriText: String,
    entries: List<WorkspaceEntry>,
    status: String,
    onChooseFolder: () -> Unit,
    onRefresh: () -> Unit,
    onGoUp: () -> Unit,
    onCreate: (String, Boolean) -> Unit,
    onRename: (WorkspaceEntry, String) -> Unit,
    onDelete: (WorkspaceEntry) -> Unit,
    onOpenEntry: (WorkspaceEntry) -> Unit
) {
    var dialogMode by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var selectedEntry by remember { mutableStateOf<WorkspaceEntry?>(null) }
    var confirmDelete by remember { mutableStateOf<WorkspaceEntry?>(null) }

    Column(
        Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("Project workspace", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onChooseFolder) { Text(if (rootUriText.isBlank()) "Open project folder" else "Change folder") }
            if (rootUriText.isNotBlank()) TextButton(onClick = onRefresh) { Text("Refresh") }
            if (rootUriText.isNotBlank() && currentUriText != rootUriText) {
                TextButton(onClick = onGoUp) { Text("Up") }
            }
        }
        if (rootUriText.isNotBlank()) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = { name = ""; dialogMode = "file" }) { Text("+ File") }
                TextButton(onClick = { name = ""; dialogMode = "folder" }) { Text("+ Folder") }
            }
        }
        Text(status, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (rootUriText.isBlank()) {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.FolderOpen, contentDescription = null)
                    Text("Your projects stay under your control.", fontWeight = FontWeight.SemiBold)
                    Text("Choose a folder using Android's system picker. 12Droid will only access the folder you grant.")
                }
            }
        } else if (entries.isEmpty()) {
            Text("This folder is empty, or it contains no items that the provider can display.")
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                items(entries, key = { it.uri.toString() }) { entry ->
                    Column {
                        Row(
                            Modifier.fillMaxWidth().clickable { onOpenEntry(entry) }.padding(vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(if (entry.isDirectory) Icons.Default.Folder else Icons.Default.Code, contentDescription = null)
                            Column(Modifier.weight(1f)) {
                                Text(entry.name, fontWeight = FontWeight.Medium)
                                Text(
                                    if (entry.isDirectory) "Folder" else if (entry.sizeBytes > 0) "${entry.sizeBytes} bytes" else "File",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            TextButton(onClick = { selectedEntry = entry; name = entry.name; dialogMode = "rename" }) { Text("Rename") }
                            TextButton(onClick = { confirmDelete = entry }) { Text("Delete") }
                        }
                        Divider()
                    }
                }
            }
        }
    }

    if (dialogMode.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { dialogMode = "" },
            title = { Text(when (dialogMode) { "file" -> "Create file"; "folder" -> "Create folder"; else -> "Rename item" }) },
            text = {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name") }, singleLine = true)
            },
            confirmButton = {
                TextButton(
                    enabled = name.isNotBlank() && name != "." && name != ".." && !name.contains('/'),
                    onClick = {
                        when (dialogMode) {
                            "file" -> onCreate(name.trim(), false)
                            "folder" -> onCreate(name.trim(), true)
                            "rename" -> selectedEntry?.let { onRename(it, name.trim()) }
                        }
                        dialogMode = ""
                    }
                ) { Text(if (dialogMode == "rename") "Rename" else "Create") }
            },
            dismissButton = { TextButton(onClick = { dialogMode = "" }) { Text("Cancel") } }
        )
    }
    confirmDelete?.let { entry ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text("Delete ${entry.name}?") },
            text = { Text("This permanently deletes the selected item from the connected project folder.") },
            confirmButton = {
                TextButton(onClick = { onDelete(entry); confirmDelete = null }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun EditorScreen(
    fileName: String,
    source: String,
    status: String,
    onSourceChange: (String) -> Unit,
    onSave: () -> Unit
) {
    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Editor", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text(if (fileName.isBlank()) "No file open" else fileName, style = MaterialTheme.typography.titleMedium)
        OutlinedTextField(
            value = source,
            onValueChange = onSourceChange,
            modifier = Modifier.fillMaxWidth().weight(1f),
            label = { Text("Source") },
            minLines = 12
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(onClick = onSave, enabled = fileName.isNotBlank()) { Text("Save file") }
            Text(status, modifier = Modifier.weight(1f), style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun TerminalScreen(projectRootUri: Uri?, modifier: Modifier) {
    RealTerminalScreen(projectRootUri, modifier)
}
