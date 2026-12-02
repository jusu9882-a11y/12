package team.jusu.twelvedroid

import android.content.Context
import java.io.File

/** Prepares the interactive mksh profile used by every local terminal session. */
internal object TerminalShellConfig {
    fun ensure(context: Context): File {
        val home = context.filesDir
        val profile = File(home, ".mkshrc")
        val contents = """
            # 12Droid interactive shell defaults
            HISTFILE="${'$'}HOME/.12droid_history"
            HISTSIZE=1000
            export HISTFILE HISTSIZE
            set -o emacs 2>/dev/null || :
            PS1='${'
            export PS1
        """.trimIndent() + "\n"

        if (!profile.isFile || profile.readText() != contents) {
            val temporary = File(home, ".mkshrc.tmp")
            temporary.writeText(contents)
            check(temporary.renameTo(profile) || run {
                temporary.copyTo(profile, overwrite = true)
                temporary.delete()
            }) { "Could not prepare the terminal shell profile." }
        }
        return profile
    }
}}(pwd > "${'
            export PS1
        """.trimIndent() + "\n"

        if (!profile.isFile || profile.readText() != contents) {
            val temporary = File(home, ".mkshrc.tmp")
            temporary.writeText(contents)
            check(temporary.renameTo(profile) || run {
                temporary.copyTo(profile, overwrite = true)
                temporary.delete()
            }) { "Could not prepare the terminal shell profile." }
        }
        return profile
    }
}}TWELVEDROID_CWD_FILE")${'
            export PS1
        """.trimIndent() + "\n"

        if (!profile.isFile || profile.readText() != contents) {
            val temporary = File(home, ".mkshrc.tmp")
            temporary.writeText(contents)
            check(temporary.renameTo(profile) || run {
                temporary.copyTo(profile, overwrite = true)
                temporary.delete()
            }) { "Could not prepare the terminal shell profile." }
        }
        return profile
    }
}}{PWD} [${'
            export PS1
        """.trimIndent() + "\n"

        if (!profile.isFile || profile.readText() != contents) {
            val temporary = File(home, ".mkshrc.tmp")
            temporary.writeText(contents)
            check(temporary.renameTo(profile) || run {
                temporary.copyTo(profile, overwrite = true)
                temporary.delete()
            }) { "Could not prepare the terminal shell profile." }
        }
        return profile
    }
}}?] ${'
            export PS1
        """.trimIndent() + "\n"

        if (!profile.isFile || profile.readText() != contents) {
            val temporary = File(home, ".mkshrc.tmp")
            temporary.writeText(contents)
            check(temporary.renameTo(profile) || run {
                temporary.copyTo(profile, overwrite = true)
                temporary.delete()
            }) { "Could not prepare the terminal shell profile." }
        }
        return profile
    }
}} '
            export PS1
        """.trimIndent() + "\n"

        if (!profile.isFile || profile.readText() != contents) {
            val temporary = File(home, ".mkshrc.tmp")
            temporary.writeText(contents)
            check(temporary.renameTo(profile) || run {
                temporary.copyTo(profile, overwrite = true)
                temporary.delete()
            }) { "Could not prepare the terminal shell profile." }
        }
        return profile
    }
}