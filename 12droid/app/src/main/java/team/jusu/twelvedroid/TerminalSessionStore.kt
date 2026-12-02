package team.jusu.twelvedroid

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

internal data class TerminalSessionMetadata(
    val id: Int,
    val title: String,
    val workingDirectory: String
)

internal data class TerminalWorkspaceMetadata(
    val sessions: List<TerminalSessionMetadata>,
    val activeId: Int,
    val focusedId: Int,
    val splitId: Int?,
    val nextId: Int
)

/** Persists restorable terminal layout metadata, never claims to persist live processes. */
internal class TerminalSessionStore(context: Context) {
    private val preferences = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
    private val home = context.filesDir

    fun workingDirectoryFile(sessionId: Int): File =
        File(home, ".12droid_session_$sessionId.cwd")

    fun readWorkingDirectory(sessionId: Int, fallback: String): String {
        val recorded = runCatching { workingDirectoryFile(sessionId).readText().trim() }.getOrNull().orEmpty()
        return validDirectory(recorded) ?: validDirectory(fallback) ?: home.absolutePath
    }

    fun resolveWorkingDirectory(sessionId: Int, saved: String, fallback: String): String {
        val recorded = runCatching { workingDirectoryFile(sessionId).readText().trim() }.getOrNull().orEmpty()
        return validDirectory(recorded) ?: validDirectory(saved) ?: validDirectory(fallback) ?: home.absolutePath
    }

    fun deleteWorkingDirectory(sessionId: Int) {
        workingDirectoryFile(sessionId).delete()
    }

    fun load(defaultWorkingDirectory: String): TerminalWorkspaceMetadata {
        val raw = preferences.getString(SNAPSHOT_KEY, null) ?: return defaultSnapshot(defaultWorkingDirectory)
        return runCatching {
            val root = JSONObject(raw)
            val array = root.optJSONArray("sessions") ?: JSONArray()
            val sessions = buildList {
                for (index in 0 until array.length()) {
                    val item = array.optJSONObject(index) ?: continue
                    val id = item.optInt("id", -1)
                    if (id <= 0 || any { it.id == id }) continue
                    add(
                        TerminalSessionMetadata(
                            id = id,
                            title = item.optString("title").ifBlank { "Terminal $id" },
                            workingDirectory = item.optString("workingDirectory").ifBlank { defaultWorkingDirectory }
                        )
                    )
                }
            }.ifEmpty { return@runCatching defaultSnapshot(defaultWorkingDirectory) }

            val ids = sessions.map { it.id }.toSet()
            val active = root.optInt("activeId", sessions.first().id).takeIf(ids::contains) ?: sessions.first().id
            val focused = root.optInt("focusedId", active).takeIf(ids::contains) ?: active
            val split = root.optInt("splitId", -1).takeIf { it in ids && it != active }
            TerminalWorkspaceMetadata(
                sessions = sessions,
                activeId = active,
                focusedId = focused,
                splitId = split,
                nextId = maxOf(root.optInt("nextId", 1), sessions.maxOf { it.id } + 1)
            )
        }.getOrElse { defaultSnapshot(defaultWorkingDirectory) }
    }

    fun save(snapshot: TerminalWorkspaceMetadata) {
        val sessions = JSONArray()
        snapshot.sessions.forEach { session ->
            sessions.put(
                JSONObject()
                    .put("id", session.id)
                    .put("title", session.title)
                    .put("workingDirectory", session.workingDirectory)
            )
        }
        val root = JSONObject()
            .put("sessions", sessions)
            .put("activeId", snapshot.activeId)
            .put("focusedId", snapshot.focusedId)
            .put("splitId", snapshot.splitId ?: -1)
            .put("nextId", snapshot.nextId)
        check(preferences.edit().putString(SNAPSHOT_KEY, root.toString()).commit()) {
            "Could not save terminal session metadata."
        }
    }

    private fun validDirectory(path: String): String? {
        if (path.isBlank()) return null
        return runCatching { File(path).canonicalFile.takeIf { it.isDirectory }?.absolutePath }.getOrNull()
    }

    private fun defaultSnapshot(directory: String) = TerminalWorkspaceMetadata(
        sessions = listOf(TerminalSessionMetadata(1, "Terminal 1", validDirectory(directory) ?: home.absolutePath)),
        activeId = 1,
        focusedId = 1,
        splitId = null,
        nextId = 2
    )

    private companion object {
        const val PREFERENCES = "12droid_terminal_sessions"
        const val SNAPSHOT_KEY = "workspace"
    }
}
