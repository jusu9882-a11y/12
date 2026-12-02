package team.jusu.twelvedroid

import android.content.Context
import java.io.File

object DeviceCommandInstaller {
    fun install(context: Context): String {
        val bin = File(context.filesDir, "12device/bin")
        check(bin.exists() || bin.mkdirs()) { "Could not create 12device command directory." }
        val command = File(bin, "12device")
        val script = """#!/system/bin/sh
set -u

usage() {
  echo "12device - read-only Android device diagnostics"
  echo "Usage: 12device <info|storage|memory|processes|network|help>"
  echo "These commands use the real Android shell and report only data visible to this app."
}

need() {
  command -v "$1" >/dev/null 2>&1 || {
    echo "Required Android command not available: $1" >&2
    exit 127
  }
}

case "${'$'}{1:-help}" in
  help|-h|--help)
    usage
    ;;
  info)
    echo "Android device information"
    need getprop
    echo "Manufacturer: $(getprop ro.product.manufacturer)"
    echo "Model:        $(getprop ro.product.model)"
    echo "Device:       $(getprop ro.product.device)"
    echo "Android:      $(getprop ro.build.version.release)"
    echo "API level:    $(getprop ro.build.version.sdk)"
    echo "Build:        $(getprop ro.build.display.id)"
    echo "Kernel:       $(uname -sr)"
    ;;
  storage)
    need df
    df -h /data
    ;;
  memory)
    if [ -r /proc/meminfo ]; then
      cat /proc/meminfo
    else
      echo "Kernel memory information is not readable for this app." >&2
      exit 1
    fi
    ;;
  processes)
    need ps
    ps -A
    ;;
  network)
    if command -v ip >/dev/null 2>&1; then
      ip addr show
    elif command -v ifconfig >/dev/null 2>&1; then
      ifconfig -a
    else
      echo "Neither ip nor ifconfig is available in this Android build." >&2
      exit 127
    fi
    ;;
  *)
    usage >&2
    exit 2
    ;;
esac
"""
        if (!command.exists() || command.readText() != script) {
            command.writeText(script)
        }
        check(command.setExecutable(true, true)) {
            "Could not mark the 12device command executable."
        }
        return bin.absolutePath
    }
}
}{1:-help}" in
  help|-h|--help)
    usage
    ;;
  info)
    echo "Android device information"
    need getprop
    echo "Manufacturer: $(getprop ro.product.manufacturer)"
    echo "Model:        $(getprop ro.product.model)"
    echo "Device:       $(getprop ro.product.device)"
    echo "Android:      $(getprop ro.build.version.release)"
    echo "API level:    $(getprop ro.build.version.sdk)"
    echo "Build:        $(getprop ro.build.display.id)"
    echo "Kernel:       $(uname -sr)"
    ;;
  storage)
    need df
    df -h /data
    ;;
  memory)
    if [ -r /proc/meminfo ]; then
      cat /proc/meminfo
    else
      echo "Kernel memory information is not readable for this app." >&2
      exit 1
    fi
    ;;
  processes)
    need ps
    ps -A
    ;;
  network)
    if command -v ip >/dev/null 2>&1; then
      ip addr show
    elif command -v ifconfig >/dev/null 2>&1; then
      ifconfig -a
    else
      echo "Neither ip nor ifconfig is available in this Android build." >&2
      exit 127
    fi
    ;;
  *)
    usage >&2
    exit 2
    ;;
esac
"""
        if (!command.exists() || command.readText() != script) {
            command.writeText(script)
        }
        check(command.setExecutable(true, true)) {
            "Could not mark the 12device command executable."
        }
        return bin.absolutePath
    }
}
