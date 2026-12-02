package team.jusu.twelvedroid

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import java.io.File
import java.security.MessageDigest

/**
 * Creates a private POSIX workspace mirror for a SAF project tree.
 * Android document-provider URIs cannot be used as a shell cwd, so the terminal
 * operates on this mirror and explicitly publishes changed/new files back.
 */
class WorkspaceTerminalBridge(private val context: Context) {
    fun prepare(treeUri: Uri): File {
        val source = DocumentFile.fromTreeUri(context, treeUri)
            ?: error("The selected project folder is no longer accessible.")
        require(source.isDirectory) { "The selected project is not a folder." }
        val target = File(File(context.filesDir, "workspaces"), stableName(treeUri.toString()))
        check(target.exists() || target.mkdirs()) { "Could not create the terminal project workspace." }
        copyMissingFromProvider(source, target)
        return target
    }

    fun publish(treeUri: Uri, localRoot: File): Int {
        val destination = DocumentFile.fromTreeUri(context, treeUri)
            ?: error("The selected project folder is no longer accessible.")
        require(destination.isDirectory) { "The selected project is not a folder." }
        require(localRoot.isDirectory && localRoot.canonicalPath.startsWith(
            File(context.filesDir, "workspaces").canonicalPath + File.separator
        )) { "The terminal workspace path is not valid." }
        return publishDirectory(localRoot, destination)
    }

    private fun copyMissingFromProvider(source: DocumentFile, target: File) {
        source.listFiles().forEach { entry ->
            val name = safeName(entry.name ?: return@forEach)
            val output = File(target, name)
            if (entry.isDirectory) {
                if (output.exists()) require(output.isDirectory) { "Project path conflicts with a file: ${entry.name}" }
                else check(output.mkdirs()) { "Could not create ${entry.name}." }
                copyMissingFromProvider(entry, output)
            } else if (entry.isFile && (!output.exists() ||
                    (entry.lastModified() > 0L && entry.lastModified() > output.lastModified()))) {
                output.parentFile?.mkdirs()
                val temporary = File(output.parentFile, output.name + ".12droid-sync")
                context.contentResolver.openInputStream(entry.uri)?.use { input ->
                    temporary.outputStream().use { input.copyTo(it) }
                } ?: error("Could not read ${entry.name}.")
                check(temporary.renameTo(output) || run {
                    temporary.copyTo(output, overwrite = true)
                    temporary.delete()
                }) { "Could not update ${entry.name} in the terminal workspace." }
            }
        }
    }

    private fun publishDirectory(source: File, destination: DocumentFile): Int {
        var count = 0
        source.listFiles()?.forEach { file ->
            if (file.isSymbolicLink()) return@forEach
            val name = safeName(file.name)
            if (file.isDirectory) {
                val child = destination.findFile(name)?.takeIf { it.isDirectory }
                    ?: destination.createDirectory(name)
                    ?: error("Could not create project folder $name.")
                count += publishDirectory(file, child)
            } else if (file.isFile) {
                val existing = destination.findFile(name)
                val target = existing ?: destination.createFile("application/octet-stream", name)
                    ?: error("Could not create project file $name.")
                context.contentResolver.openOutputStream(target.uri, "wt")?.use { output ->
                    file.inputStream().use { it.copyTo(output) }
                } ?: error("Could not write project file $name.")
                count++
            }
        }
        return count
    }

    private fun safeName(name: String): String {
        require(name.isNotBlank() && name != "." && name != ".." &&
            !name.contains('/') && !name.contains('\\') && !name.contains('\u0000')) {
            "Unsafe project path component: $name"
        }
        return name
    }

    private fun stableName(value: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(value.toByteArray())
        return digest.take(12).joinToString("") { "%02x".format(it) }
    }

    private fun File.isSymbolicLink(): Boolean =
        runCatching { canonicalFile != absoluteFile }.getOrDefault(true)
}
