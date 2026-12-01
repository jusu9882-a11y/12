package team.jusu.twelvedroid

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile

data class WorkspaceEntry(
    val name: String,
    val uri: Uri,
    val isDirectory: Boolean,
    val sizeBytes: Long
)

class WorkspaceStorage(private val context: Context) {
    private val preferences = context.getSharedPreferences("workspace", Context.MODE_PRIVATE)

    fun savedRoot(): Uri? = preferences.getString(KEY_ROOT_URI, null)?.let(Uri::parse)

    fun rememberRoot(uri: Uri) {
        preferences.edit().putString(KEY_ROOT_URI, uri.toString()).apply()
    }

    fun list(uri: Uri): List<WorkspaceEntry> {
        val directory = DocumentFile.fromTreeUri(context, uri)
            ?: DocumentFile.fromSingleUri(context, uri)
            ?: return emptyList()
        if (!directory.isDirectory) return emptyList()
        return directory.listFiles()
            .map { file ->
                WorkspaceEntry(
                    name = file.name ?: "Unnamed",
                    uri = file.uri,
                    isDirectory = file.isDirectory,
                    sizeBytes = file.length()
                )
            }
            .sortedWith(compareBy<WorkspaceEntry> { !it.isDirectory }.thenBy { it.name.lowercase() })
    }

    fun read(uri: Uri): String {
        return context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            ?: error("The selected file could not be opened.")
    }

    fun write(uri: Uri, contents: String) {
        context.contentResolver.openOutputStream(uri, "wt")?.bufferedWriter()?.use { it.write(contents) }
            ?: error("The selected file provider does not allow writing.")
    }

    fun displayName(uri: Uri): String =
        (DocumentFile.fromSingleUri(context, uri)?.name
            ?: DocumentFile.fromTreeUri(context, uri)?.name
            ?: "Project file")

    companion object {
        private const val KEY_ROOT_URI = "root_uri"
    }
}
