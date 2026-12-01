package team.jusu.twelvedroid

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.weight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { TwelveDroidApp() }
    }
}

private enum class Destination(val title: String) {
    WORKSPACE("Workspace"), EDITOR("Editor"), ASSISTANT("Assistant")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TwelveDroidApp() {
    var destination by rememberSaveable { mutableStateOf(Destination.WORKSPACE) }
    MaterialTheme {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text("12Droid", fontWeight = FontWeight.Bold)
                            Text("Mobile development workspace", style = MaterialTheme.typography.labelSmall)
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
                                        Destination.ASSISTANT -> Icons.Default.SmartToy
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
                when (destination) {
                    Destination.WORKSPACE -> WorkspaceScreen()
                    Destination.EDITOR -> EditorScreen()
                    Destination.ASSISTANT -> AssistantScreen()
                }
            }
        }
    }
}

@Composable
private fun WorkspaceScreen() {
    val features = listOf(
        "Project workspace" to "Open and manage source projects on this device.",
        "Code editor" to "Read and edit project files with a mobile-friendly editor.",
        "Git integration" to "Inspect changes, branches and commit history.",
        "Build tools" to "Run supported Android builds locally or use a remote build worker."
    )
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
            ) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Build anywhere.", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text("A native Android companion to the 12 desktop IDE.")
                    Text("12Droid  •  Preview 0.1.0", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
        items(features) { (title, detail) ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(title, fontWeight = FontWeight.SemiBold)
                    Text(detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun EditorScreen() {
    var source by rememberSaveable { mutableStateOf("// Select a project file to begin editing.\n") }
    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Editor", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text("The editor surface is ready; project file access and syntax services are the next implementation stage.")
        OutlinedTextField(
            value = source,
            onValueChange = { source = it },
            modifier = Modifier.fillMaxWidth().weight(1f),
            label = { Text("Scratch editor") },
            minLines = 12
        )
    }
}

@Composable
private fun AssistantScreen() {
    var prompt by rememberSaveable { mutableStateOf("") }
    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Default.SmartToy, contentDescription = null)
            Text("ChatGPT assistant", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        }
        Card(Modifier.fillMaxWidth()) {
            Text(
                "The assistant interface is planned for project-aware conversations, file reading and reviewed edits. Connect it to your OpenAI API key when the secure API client is implemented.",
                Modifier.padding(16.dp)
            )
        }
        OutlinedTextField(
            value = prompt,
            onValueChange = { prompt = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Ask about your code") },
            minLines = 3
        )
        Button(onClick = { }, enabled = false, modifier = Modifier.fillMaxWidth()) {
            Text("Assistant connection coming next")
        }
        Spacer(Modifier.weight(1f))
        Text("No API key is requested or stored in this preview.", style = MaterialTheme.typography.labelSmall)
    }
}
