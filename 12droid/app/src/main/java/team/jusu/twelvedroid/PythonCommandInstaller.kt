package team.jusu.twelvedroid

import android.content.Context
import java.io.File

object PythonCommandInstaller {
    fun install(context: Context): File {
        val bin = File(context.filesDir, "12forge/bin")
        check(bin.exists() || bin.mkdirs()) { "Could not create runtime command directory." }
        val resultDirectory = File(context.filesDir, "12forge/commands")
        check(resultDirectory.exists() || resultDirectory.mkdirs()) { "Could not create Python command result directory." }

        val script = File(bin, "python")
        script.writeText("""#!/system/bin/sh
result_dir="${resultDirectory.absolutePath}"
request_id="$$"
output_file="${'$'}result_dir/${'$'}request_id.output"
status_file="${'$'}result_dir/${'$'}request_id.status"
more_marker="$(printf '\03612DROID_PYTHON_MORE\036')"

send_python_source() {
  cwd64="$(pwd | base64 | tr -d '\r\n')"
  encoded="$(printf '%s' "$1" | base64 | tr -d '\r\n')"
  rm -f "${'$'}output_file" "${'$'}status_file"
  am broadcast --receiver-foreground -n team.jusu.twelvedroid/.ForgeCommandReceiver \\
    --es team.jusu.twelvedroid.extra.FORGE_COMMAND "python-exec:${'" \\
    --es team.jusu.twelvedroid.extra.FORGE_REQUEST_ID "${'$'}request_id" >/dev/null 2>&1

  attempt=0
  while [ "${'$'}attempt" -lt 60 ]; do
    if [ -f "${'$'}output_file" ] && [ -f "${'$'}status_file" ]; then
      response="$(cat "${'$'}output_file")"
      result="$(cat "${'$'}status_file")"
      rm -f "${'$'}output_file" "${'$'}status_file"
      PY_MORE=0
      case "${'$'}response" in
        *"${'$'}more_marker")
          response="${'$'}{response%"${'$'}more_marker"}"
          PY_MORE=1
          ;;
      esac
      printf '%s' "${'$'}response"
      return "${'$'}result"
    fi
    sleep 1
    attempt=$((attempt + 1))
  done
  echo "python: embedded runtime request timed out; keep 12Droid open." >&2
  return 1
}

case "$1" in
  --version|-V)
    am broadcast --receiver-foreground -n team.jusu.twelvedroid/.ForgeCommandReceiver \\
      --es team.jusu.twelvedroid.extra.FORGE_COMMAND "python-version" \\
      --es team.jusu.twelvedroid.extra.FORGE_REQUEST_ID "${'$'}request_id" >/dev/null 2>&1
    attempt=0
    while [ "${'$'}attempt" -lt 60 ]; do
      if [ -f "${'$'}output_file" ] && [ -f "${'$'}status_file" ]; then
        printf 'Python %s\n' "$(cat "${'$'}output_file")"
        result="$(cat "${'$'}status_file")"
        rm -f "${'$'}output_file" "${'$'}status_file"
        exit "${'$'}result"
      fi
      sleep 1
      attempt=$((attempt + 1))
    done
    echo "python: embedded runtime request timed out." >&2
    exit 1
    ;;
  -c)
    if [ "$#" -lt 2 ]; then
      echo "Usage: python -c <command>" >&2
      exit 2
    fi
    send_python_source "$2"
    exit "$?"
    ;;
  -m)
    if [ "$#" -lt 2 ]; then
      echo "Usage: python -m <module>" >&2
      exit 2
    fi
    module64="$(printf '%s' "$2" | base64 | tr -d '\r\n')"
    source="import base64, runpy; runpy.run_module(base64.b64decode('${'$'}module64').decode('utf-8'), run_name='__main__')"
    send_python_source "${'$'}source"
    exit "$?"
    ;;
  --help|-h)
    echo "12Droid embedded Python ${PythonRuntime.VERSION}"
    echo "Usage: python [--version] [-c command] [-m module] [script.py]"
    echo "Run without arguments to open the persistent interactive REPL."
    exit 0
    ;;
esac

if [ "$#" -gt 0 ]; then
  script64="$(printf '%s' "$1" | base64 | tr -d '\r\n')"
  source="import base64, runpy, sys; _p=base64.b64decode('${'$'}script64').decode('utf-8'); sys.argv=[_p]; runpy.run_path(_p, run_name='__main__')"
  send_python_source "${'$'}source"
  exit "$?"
fi

echo "Python ${PythonRuntime.VERSION} (12Droid embedded CPython)"
echo "Type exit() or press Ctrl-D to leave."
PY_MORE=0
while :; do
  if [ "${'$'}PY_MORE" -eq 1 ]; then
    printf '... '
  else
    printf '>>> '
  fi
  IFS= read -r line || break
  case "${'$'}line" in
    exit|exit\(\)|quit|quit\(\)) break ;;
  esac
  send_python_source "${'$'}line" || break
  printf '\n'
done
""")
        check(script.setExecutable(true, true)) { "Could not make python executable." }
        listOf("python3", "python3.14").forEach { alias ->
            val aliasScript = File(bin, alias)
            aliasScript.writeText(script.readText())
            check(aliasScript.setExecutable(true, true)) { "Could not make $alias executable." }
        }
        return script
    }
}
}cwd64:${'" \\
    --es team.jusu.twelvedroid.extra.FORGE_REQUEST_ID "${'$'}request_id" >/dev/null 2>&1

  attempt=0
  while [ "${'$'}attempt" -lt 60 ]; do
    if [ -f "${'$'}output_file" ] && [ -f "${'$'}status_file" ]; then
      response="$(cat "${'$'}output_file")"
      result="$(cat "${'$'}status_file")"
      rm -f "${'$'}output_file" "${'$'}status_file"
      PY_MORE=0
      case "${'$'}response" in
        *"${'$'}more_marker")
          response="${'$'}{response%"${'$'}more_marker"}"
          PY_MORE=1
          ;;
      esac
      printf '%s' "${'$'}response"
      return "${'$'}result"
    fi
    sleep 1
    attempt=$((attempt + 1))
  done
  echo "python: embedded runtime request timed out; keep 12Droid open." >&2
  return 1
}

case "$1" in
  --version|-V)
    am broadcast --receiver-foreground -n team.jusu.twelvedroid/.ForgeCommandReceiver \\
      --es team.jusu.twelvedroid.extra.FORGE_COMMAND "python-version" \\
      --es team.jusu.twelvedroid.extra.FORGE_REQUEST_ID "${'$'}request_id" >/dev/null 2>&1
    attempt=0
    while [ "${'$'}attempt" -lt 60 ]; do
      if [ -f "${'$'}output_file" ] && [ -f "${'$'}status_file" ]; then
        printf 'Python %s\n' "$(cat "${'$'}output_file")"
        result="$(cat "${'$'}status_file")"
        rm -f "${'$'}output_file" "${'$'}status_file"
        exit "${'$'}result"
      fi
      sleep 1
      attempt=$((attempt + 1))
    done
    echo "python: embedded runtime request timed out." >&2
    exit 1
    ;;
  -c)
    if [ "$#" -lt 2 ]; then
      echo "Usage: python -c <command>" >&2
      exit 2
    fi
    send_python_source "$2"
    exit "$?"
    ;;
  -m)
    if [ "$#" -lt 2 ]; then
      echo "Usage: python -m <module>" >&2
      exit 2
    fi
    module64="$(printf '%s' "$2" | base64 | tr -d '\r\n')"
    source="import base64, runpy; runpy.run_module(base64.b64decode('${'$'}module64').decode('utf-8'), run_name='__main__')"
    send_python_source "${'$'}source"
    exit "$?"
    ;;
  --help|-h)
    echo "12Droid embedded Python ${PythonRuntime.VERSION}"
    echo "Usage: python [--version] [-c command] [-m module] [script.py]"
    echo "Run without arguments to open the persistent interactive REPL."
    exit 0
    ;;
esac

if [ "$#" -gt 0 ]; then
  script64="$(printf '%s' "$1" | base64 | tr -d '\r\n')"
  source="import base64, runpy, sys; _p=base64.b64decode('${'$'}script64').decode('utf-8'); sys.argv=[_p]; runpy.run_path(_p, run_name='__main__')"
  send_python_source "${'$'}source"
  exit "$?"
fi

echo "Python ${PythonRuntime.VERSION} (12Droid embedded CPython)"
echo "Type exit() or press Ctrl-D to leave."
PY_MORE=0
while :; do
  if [ "${'$'}PY_MORE" -eq 1 ]; then
    printf '... '
  else
    printf '>>> '
  fi
  IFS= read -r line || break
  case "${'$'}line" in
    exit|exit\(\)|quit|quit\(\)) break ;;
  esac
  send_python_source "${'$'}line" || break
  printf '\n'
done
""")
        check(script.setExecutable(true, true)) { "Could not make python executable." }
        listOf("python3", "python3.14").forEach { alias ->
            val aliasScript = File(bin, alias)
            aliasScript.writeText(script.readText())
            check(aliasScript.setExecutable(true, true)) { "Could not make $alias executable." }
        }
        return script
    }
}
}encoded" \\
    --es team.jusu.twelvedroid.extra.FORGE_REQUEST_ID "${'$'}request_id" >/dev/null 2>&1

  attempt=0
  while [ "${'$'}attempt" -lt 60 ]; do
    if [ -f "${'$'}output_file" ] && [ -f "${'$'}status_file" ]; then
      response="$(cat "${'$'}output_file")"
      result="$(cat "${'$'}status_file")"
      rm -f "${'$'}output_file" "${'$'}status_file"
      PY_MORE=0
      case "${'$'}response" in
        *"${'$'}more_marker")
          response="${'$'}{response%"${'$'}more_marker"}"
          PY_MORE=1
          ;;
      esac
      printf '%s' "${'$'}response"
      return "${'$'}result"
    fi
    sleep 1
    attempt=$((attempt + 1))
  done
  echo "python: embedded runtime request timed out; keep 12Droid open." >&2
  return 1
}

case "$1" in
  --version|-V)
    am broadcast --receiver-foreground -n team.jusu.twelvedroid/.ForgeCommandReceiver \\
      --es team.jusu.twelvedroid.extra.FORGE_COMMAND "python-version" \\
      --es team.jusu.twelvedroid.extra.FORGE_REQUEST_ID "${'$'}request_id" >/dev/null 2>&1
    attempt=0
    while [ "${'$'}attempt" -lt 60 ]; do
      if [ -f "${'$'}output_file" ] && [ -f "${'$'}status_file" ]; then
        printf 'Python %s\n' "$(cat "${'$'}output_file")"
        result="$(cat "${'$'}status_file")"
        rm -f "${'$'}output_file" "${'$'}status_file"
        exit "${'$'}result"
      fi
      sleep 1
      attempt=$((attempt + 1))
    done
    echo "python: embedded runtime request timed out." >&2
    exit 1
    ;;
  -c)
    if [ "$#" -lt 2 ]; then
      echo "Usage: python -c <command>" >&2
      exit 2
    fi
    send_python_source "$2"
    exit "$?"
    ;;
  -m)
    if [ "$#" -lt 2 ]; then
      echo "Usage: python -m <module>" >&2
      exit 2
    fi
    module64="$(printf '%s' "$2" | base64 | tr -d '\r\n')"
    source="import base64, runpy; runpy.run_module(base64.b64decode('${'$'}module64').decode('utf-8'), run_name='__main__')"
    send_python_source "${'$'}source"
    exit "$?"
    ;;
  --help|-h)
    echo "12Droid embedded Python ${PythonRuntime.VERSION}"
    echo "Usage: python [--version] [-c command] [-m module] [script.py]"
    echo "Run without arguments to open the persistent interactive REPL."
    exit 0
    ;;
esac

if [ "$#" -gt 0 ]; then
  script64="$(printf '%s' "$1" | base64 | tr -d '\r\n')"
  source="import base64, runpy, sys; _p=base64.b64decode('${'$'}script64').decode('utf-8'); sys.argv=[_p]; runpy.run_path(_p, run_name='__main__')"
  send_python_source "${'$'}source"
  exit "$?"
fi

echo "Python ${PythonRuntime.VERSION} (12Droid embedded CPython)"
echo "Type exit() or press Ctrl-D to leave."
PY_MORE=0
while :; do
  if [ "${'$'}PY_MORE" -eq 1 ]; then
    printf '... '
  else
    printf '>>> '
  fi
  IFS= read -r line || break
  case "${'$'}line" in
    exit|exit\(\)|quit|quit\(\)) break ;;
  esac
  send_python_source "${'$'}line" || break
  printf '\n'
done
""")
        check(script.setExecutable(true, true)) { "Could not make python executable." }
        listOf("python3", "python3.14").forEach { alias ->
            val aliasScript = File(bin, alias)
            aliasScript.writeText(script.readText())
            check(aliasScript.setExecutable(true, true)) { "Could not make $alias executable." }
        }
        return script
    }
}
