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

    fun createDirectory(parent: Uri, name: String): DocumentFile {
        validateName(name)
        val directory = requireDirectory(parent)
        if (directory.findFile(name) != null) error("An item named '$name' already exists.")
        return directory.createDirectory(name) ?: error("The selected provider could not create the folder.")
    }

    fun createTextFile(parent: Uri, name: String): DocumentFile {
        validateName(name)
        val directory = requireDirectory(parent)
        if (directory.findFile(name) != null) error("An item named '$name' already exists.")
        return directory.createFile(mimeTypeFor(name), name)
            ?: error("The selected provider could not create the file.")
    }

    fun rename(uri: Uri, newName: String) {
        validateName(newName)
        val file = DocumentFile.fromSingleUri(context, uri)
            ?: DocumentFile.fromTreeUri(context, uri)
            ?: error("The selected item is no longer available.")
        if (!file.renameTo(newName)) error("The selected provider refused to rename this item.")
    }

    fun delete(uri: Uri) {
        val file = DocumentFile.fromSingleUri(context, uri)
            ?: DocumentFile.fromTreeUri(context, uri)
            ?: error("The selected item is no longer available.")
        if (!file.delete()) error("The selected provider refused to delete this item.")
    }

    fun read(uri: Uri): String {
        return context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
            ?: error("The selected file could not be opened.")
    }

    fun write(uri: Uri, contents: String) {
        context.contentResolver.openOutputStream(uri, "wt")?.bufferedWriter(Charsets.UTF_8)?.use { it.write(contents) }
            ?: error("The selected file provider does not allow writing.")
    }

    fun isLikelyText(name: String): Boolean {
        val extension = name.substringAfterLast('.', "").lowercase()
        return extension in TEXT_EXTENSIONS || extension.isEmpty() || name.startsWith(".")
    }

    private fun requireDirectory(uri: Uri): DocumentFile {
        val directory = DocumentFile.fromTreeUri(context, uri)
            ?: DocumentFile.fromSingleUri(context, uri)
            ?: error("The selected folder is unavailable.")
        if (!directory.isDirectory) error("The current workspace location is not a folder.")
        return directory
    }

    private fun validateName(name: String) {
        require(name.isNotBlank()) { "A name is required." }
        require(name == name.trim() && name != "." && name != ".." && !name.contains('/') && !name.contains('\\')) {
            "Use a simple file or folder name without path separators."
        }
    }

    private fun mimeTypeFor(name: String): String =
        if (name.substringAfterLast('.', "").lowercase() in TEXT_EXTENSIONS) "text/plain" else "application/octet-stream"

    companion object {
        private const val KEY_ROOT_URI = "root_uri"
        private val TEXT_EXTENSIONS = setOf(
            "txt", "md", "kt", "kts", "java", "xml", "json", "yaml", "yml", "toml",
            "gradle", "properties", "pro", "sh", "bash", "py", "js", "jsx", "ts", "tsx",
            "html", "css", "scss", "c", "h", "cpp", "hpp", "rs", "go", "sql", "mosh",
            "gitignore", "editorconfig", "csv", "log"
        )
    }
}
