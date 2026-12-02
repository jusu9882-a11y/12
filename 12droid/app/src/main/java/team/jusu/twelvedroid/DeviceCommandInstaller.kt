package team.jusu.twelvedroid

import android.content.Context
import java.io.File

object DeviceCommandInstaller {
    fun install(context: Context): String {
        val bin = File(context.filesDir, "12device/bin")
        check(bin.exists() || bin.mkdirs()) { "Could not create 12device command directory." }

        val deviceScript = """#!/system/bin/sh
set -u

usage() {
  echo "12device - read-only Android device diagnostics"
  echo "Usage: 12device <info|storage|memory|processes|network|help>"
  echo "Commands report only data visible to this app's Android UID."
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

        val colourScript = """#!/system/bin/sh
# Change the live terminal palette using xterm OSC colour sequences.
set -u

choice="${'$'}{1:-}"
case "${'$'}choice" in
  1)
    name="Classic"
    foreground="#d8dee9"; background="#101318"
    palette="#1b1d24 #e06c75 #98c379 #e5c07b #61afef #c678dd #56b6c2 #d8dee9 #5c6370 #ff7a85 #b1e28a #f2cc82 #78baff #d99bea #6ed7e3 #ffffff"
    ;;
  2)
    name="Matrix"
    foreground="#b7f7c1"; background="#020b05"
    palette="#07140a #00a83b #39ff14 #a5ff00 #008f39 #00cc66 #52ffb8 #b7f7c1 #24452c #20d95b #65ff45 #c4ff4d #20c878 #43e6a0 #8affc1 #e0ffe5"
    ;;
  3)
    name="Ocean"
    foreground="#d7f3ff"; background="#071827"
    palette="#102b3f #ff6b8a #62d6a8 #ffd166 #58a6ff #bd93f9 #4dd0e1 #d7f3ff #42647a #ff91a8 #8be7c1 #ffe09a #82bdff #d0adff #78e5f2 #ffffff"
    ;;
  4)
    name="Sunset"
    foreground="#fff0df"; background="#24121b"
    palette="#35202b #ff6b6b #a8d672 #ffc857 #72b7e8 #d58ad6 #62c7c4 #fff0df #76505d #ff8980 #c2e58a #ffda7d #8dcaff #e5a5e4 #83ded7 #ffffff"
    ;;
  5)
    name="Nord"
    foreground="#eceff4"; background="#2e3440"
    palette="#3b4252 #bf616a #a3be8c #ebcb8b #81a1c1 #b48ead #88c0d0 #e5e9f0 #4c566a #d57780 #b1cc9a #f0d399 #8fb1d2 #c3a0bd #98cbd8 #eceff4"
    ;;
  6)
    name="Dracula"
    foreground="#f8f8f2"; background="#282a36"
    palette="#21222c #ff5555 #50fa7b #f1fa8c #bd93f9 #ff79c6 #8be9fd #f8f8f2 #6272a4 #ff6e6e #69ff94 #ffffa5 #d6acff #ff92d0 #a4ffff #ffffff"
    ;;
  7)
    name="Light"
    foreground="#20242b"; background="#f5f6f8"
    palette="#20242b #c62828 #2e7d32 #8a6500 #1565c0 #7b1fa2 #00838f #e6e8eb #626a73 #e53935 #43a047 #b28704 #1e88e5 #8e24aa #00acc1 #ffffff"
    ;;
  8)
    name="Amber"
    foreground="#ffe8a3"; background="#171006"
    palette="#211706 #d18b22 #9ebc3b #ffc247 #c28a35 #d6a04b #b5a15a #ffe8a3 #6d4c1b #f0aa35 #c2d65b #ffda70 #e0aa54 #e8bd6c #d3c078 #fff4cf"
    ;;
  list|--list|-l)
    echo "Terminal colour presets:"
    echo "  1 Classic   2 Matrix   3 Ocean   4 Sunset"
    echo "  5 Nord      6 Dracula  7 Light   8 Amber"
    echo "Use: colour <number> | colour reset"
    exit 0
    ;;
  reset|default|0)
    printf '\033]104;\007\033]110\007\033]111\007'
    echo "Terminal colours restored to emulator defaults."
    exit 0
    ;;
  *)
    echo "Usage: colour <1-8|list|reset>"
    echo "Run 'colour list' to see the available presets."
    exit 2
    ;;
esac

printf '\033]10;%s\007\033]11;%s\007' "${'$'}foreground" "${'$'}background"
index=0
for value in ${'$'}palette; do
  printf '\033]4;%s;%s\007' "${'$'}index" "${'$'}value"
  index=$((index + 1))
done
echo "Terminal colour preset ${'$'}choice (${'$'}name) applied."
"""

        val backgroundScript = """#!/system/bin/sh
# 12Droid project, maintainer, developer, and repository information.
set -u

echo "=================================================="
echo "                 12DROID"
echo "       Android IDE and development terminal"
echo "=================================================="
echo
echo "PROJECT INFORMATION"
echo "  Product:       12Droid"
echo "  Parent project: 12"
echo "  Purpose:       Native Android IDE and development terminal"
echo "  Platform:      Android"
echo
echo "ORGANIZATION"
echo "  Company:       JTT (JUSU TECH TEAM)"
echo "  Founder:       FRANCIS JUSU"
echo "  Maintainer:    FRANCIS JUSU"
echo "  Developer:     FRANCIS JUSU"
echo "  Contact:       jusufrancis08@gmail.com"
echo
echo "GIT / SOURCE CODE"
echo "  Hosting:       GitHub"
echo "  Repository:    jusu9882-a11y/12"
echo "  URL:           https://github.com/jusu9882-a11y/12"
echo "  Source:        Open-source project repository"
echo
echo "12Droid is developed as part of the JUSU TECH TEAM (JTT) project."
echo "For source code, issues, and project updates, visit the repository above."
echo "=================================================="
""" 

        val packageInfo = context.packageManager.getPackageInfo(context.packageName, 0)
        val appVersion = packageInfo.versionName ?: "unknown"
        val appVersionCode = if (android.os.Build.VERSION.SDK_INT >= 28) {
            packageInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            packageInfo.versionCode.toLong()
        }.toString()
        val aboutScript = """#!/system/bin/sh
# 12Droid About command. Version values are supplied by the installed app.
set -u

echo "=================================================="
echo "                    12ABOUT"
echo "=================================================="
echo "12Droid - Android development environment"
echo
echo "APPLICATION"
echo "  App name:       12Droid"
echo "  Package:        ${context.packageName}"
echo "  Version:        $appVersion"
echo "  Version code:   $appVersionCode"
echo "  Android:        $(getprop ro.build.version.release 2>/dev/null || echo unknown)"
echo "  API level:      $(getprop ro.build.version.sdk 2>/dev/null || echo unknown)"
echo
echo "ORGANIZATION"
echo "  Company:        JTT (JUSU TECH TEAM)"
echo "  Founder:        FRANCIS JUSU"
echo "  Developer:      FRANCIS JUSU"
echo "  Maintainer:     FRANCIS JUSU"
echo "  Contact:        jusufrancis08@gmail.com"
echo
echo "SOURCE CODE"
echo "  Git hosting:    GitHub"
echo "  Repository:     jusu9882-a11y/12"
echo "  URL:            https://github.com/jusu9882-a11y/12"
echo
echo "BUILT-IN COMMANDS"
for command_name in 12device 12info-background colour color 12about; do
  if command -v "$command_name" >/dev/null 2>&1; then
    printf "  %-18s installed\n" "$command_name"
  else
    printf "  %-18s not found\n" "$command_name"
  fi
done
echo
echo "For source code, issue tracking, and project updates, visit:"
echo "https://github.com/jusu9882-a11y/12"
echo "=================================================="
"""
 
        fun installExecutable(name: String, contents: String) {
            val file = File(bin, name)
            if (!file.exists() || file.readText() != contents) file.writeText(contents)
            check(file.setExecutable(true, true)) {
                "Could not mark the $name command executable."
            }
        }

        installExecutable("12device", deviceScript)
        installExecutable("12info-background", backgroundScript)
        installExecutable("12about", aboutScript)
        installExecutable("colour", colourScript)
        installExecutable("color", colourScript)
        return bin.absolutePath
    }
}
}foreground" "$background"
index=0
for value in ${'$'}palette; do
  printf '\033]4;%s;%s\007' "${'$'}index" "${'$'}value"
  index=$((index + 1))
done
echo "Terminal colour preset ${'$'}choice (${'$'}name) applied."
"""

        val backgroundScript = """#!/system/bin/sh
# 12Droid project, maintainer, developer, and repository information.
set -u

echo "=================================================="
echo "                 12DROID"
echo "       Android IDE and development terminal"
echo "=================================================="
echo
echo "PROJECT INFORMATION"
echo "  Product:       12Droid"
echo "  Parent project: 12"
echo "  Purpose:       Native Android IDE and development terminal"
echo "  Platform:      Android"
echo
echo "ORGANIZATION"
echo "  Company:       JTT (JUSU TECH TEAM)"
echo "  Founder:       FRANCIS JUSU"
echo "  Maintainer:    FRANCIS JUSU"
echo "  Developer:     FRANCIS JUSU"
echo "  Contact:       jusufrancis08@gmail.com"
echo
echo "GIT / SOURCE CODE"
echo "  Hosting:       GitHub"
echo "  Repository:    jusu9882-a11y/12"
echo "  URL:           https://github.com/jusu9882-a11y/12"
echo "  Source:        Open-source project repository"
echo
echo "12Droid is developed as part of the JUSU TECH TEAM (JTT) project."
echo "For source code, issues, and project updates, visit the repository above."
echo "=================================================="
""" 

        val packageInfo = context.packageManager.getPackageInfo(context.packageName, 0)
        val appVersion = packageInfo.versionName ?: "unknown"
        val appVersionCode = if (android.os.Build.VERSION.SDK_INT >= 28) {
            packageInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            packageInfo.versionCode.toLong()
        }.toString()
        val aboutScript = """#!/system/bin/sh
# 12Droid About command. Version values are supplied by the installed app.
set -u

echo "=================================================="
echo "                    12ABOUT"
echo "=================================================="
echo "12Droid - Android development environment"
echo
echo "APPLICATION"
echo "  App name:       12Droid"
echo "  Package:        ${context.packageName}"
echo "  Version:        $appVersion"
echo "  Version code:   $appVersionCode"
echo "  Android:        $(getprop ro.build.version.release 2>/dev/null || echo unknown)"
echo "  API level:      $(getprop ro.build.version.sdk 2>/dev/null || echo unknown)"
echo
echo "ORGANIZATION"
echo "  Company:        JTT (JUSU TECH TEAM)"
echo "  Founder:        FRANCIS JUSU"
echo "  Developer:      FRANCIS JUSU"
echo "  Maintainer:     FRANCIS JUSU"
echo "  Contact:        jusufrancis08@gmail.com"
echo
echo "SOURCE CODE"
echo "  Git hosting:    GitHub"
echo "  Repository:     jusu9882-a11y/12"
echo "  URL:            https://github.com/jusu9882-a11y/12"
echo
echo "BUILT-IN COMMANDS"
for command_name in 12device 12info-background colour color 12about; do
  if command -v "$command_name" >/dev/null 2>&1; then
    printf "  %-18s installed\n" "$command_name"
  else
    printf "  %-18s not found\n" "$command_name"
  fi
done
echo
echo "For source code, issue tracking, and project updates, visit:"
echo "https://github.com/jusu9882-a11y/12"
echo "=================================================="
"""
 
        fun installExecutable(name: String, contents: String) {
            val file = File(bin, name)
            if (!file.exists() || file.readText() != contents) file.writeText(contents)
            check(file.setExecutable(true, true)) {
                "Could not mark the $name command executable."
            }
        }

        installExecutable("12device", deviceScript)
        installExecutable("12info-background", backgroundScript)
        installExecutable("12about", aboutScript)
        installExecutable("colour", colourScript)
        installExecutable("color", colourScript)
        return bin.absolutePath
    }
}
}background"
index=0
for value in ${'$'}palette; do
  printf '\033]4;%s;%s\007' "${'$'}index" "${'$'}value"
  index=$((index + 1))
done
echo "Terminal colour preset ${'$'}choice (${'$'}name) applied."
"""

        val backgroundScript = """#!/system/bin/sh
# 12Droid project, maintainer, developer, and repository information.
set -u

echo "=================================================="
echo "                 12DROID"
echo "       Android IDE and development terminal"
echo "=================================================="
echo
echo "PROJECT INFORMATION"
echo "  Product:       12Droid"
echo "  Parent project: 12"
echo "  Purpose:       Native Android IDE and development terminal"
echo "  Platform:      Android"
echo
echo "ORGANIZATION"
echo "  Company:       JTT (JUSU TECH TEAM)"
echo "  Founder:       FRANCIS JUSU"
echo "  Maintainer:    FRANCIS JUSU"
echo "  Developer:     FRANCIS JUSU"
echo "  Contact:       jusufrancis08@gmail.com"
echo
echo "GIT / SOURCE CODE"
echo "  Hosting:       GitHub"
echo "  Repository:    jusu9882-a11y/12"
echo "  URL:           https://github.com/jusu9882-a11y/12"
echo "  Source:        Open-source project repository"
echo
echo "12Droid is developed as part of the JUSU TECH TEAM (JTT) project."
echo "For source code, issues, and project updates, visit the repository above."
echo "=================================================="
""" 

        val packageInfo = context.packageManager.getPackageInfo(context.packageName, 0)
        val appVersion = packageInfo.versionName ?: "unknown"
        val appVersionCode = if (android.os.Build.VERSION.SDK_INT >= 28) {
            packageInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            packageInfo.versionCode.toLong()
        }.toString()
        val aboutScript = """#!/system/bin/sh
# 12Droid About command. Version values are supplied by the installed app.
set -u

echo "=================================================="
echo "                    12ABOUT"
echo "=================================================="
echo "12Droid - Android development environment"
echo
echo "APPLICATION"
echo "  App name:       12Droid"
echo "  Package:        ${context.packageName}"
echo "  Version:        $appVersion"
echo "  Version code:   $appVersionCode"
echo "  Android:        $(getprop ro.build.version.release 2>/dev/null || echo unknown)"
echo "  API level:      $(getprop ro.build.version.sdk 2>/dev/null || echo unknown)"
echo
echo "ORGANIZATION"
echo "  Company:        JTT (JUSU TECH TEAM)"
echo "  Founder:        FRANCIS JUSU"
echo "  Developer:      FRANCIS JUSU"
echo "  Maintainer:     FRANCIS JUSU"
echo "  Contact:        jusufrancis08@gmail.com"
echo
echo "SOURCE CODE"
echo "  Git hosting:    GitHub"
echo "  Repository:     jusu9882-a11y/12"
echo "  URL:            https://github.com/jusu9882-a11y/12"
echo
echo "BUILT-IN COMMANDS"
for command_name in 12device 12info-background colour color 12about; do
  if command -v "$command_name" >/dev/null 2>&1; then
    printf "  %-18s installed\n" "$command_name"
  else
    printf "  %-18s not found\n" "$command_name"
  fi
done
echo
echo "For source code, issue tracking, and project updates, visit:"
echo "https://github.com/jusu9882-a11y/12"
echo "=================================================="
"""
 
        fun installExecutable(name: String, contents: String) {
            val file = File(bin, name)
            if (!file.exists() || file.readText() != contents) file.writeText(contents)
            check(file.setExecutable(true, true)) {
                "Could not mark the $name command executable."
            }
        }

        installExecutable("12device", deviceScript)
        installExecutable("12info-background", backgroundScript)
        installExecutable("12about", aboutScript)
        installExecutable("colour", colourScript)
        installExecutable("color", colourScript)
        return bin.absolutePath
    }
}
}foreground" "$background"
index=0
for value in ${'$'}palette; do
  printf '\033]4;%s;%s\007' "${'$'}index" "${'$'}value"
  index=$((index + 1))
done
echo "Terminal colour preset ${'$'}choice (${'$'}name) applied."
"""

        val backgroundScript = """#!/system/bin/sh
# 12Droid project, maintainer, developer, and repository information.
set -u

echo "=================================================="
echo "                 12DROID"
echo "       Android IDE and development terminal"
echo "=================================================="
echo
echo "PROJECT INFORMATION"
echo "  Product:       12Droid"
echo "  Parent project: 12"
echo "  Purpose:       Native Android IDE and development terminal"
echo "  Platform:      Android"
echo
echo "ORGANIZATION"
echo "  Company:       JTT (JUSU TECH TEAM)"
echo "  Founder:       FRANCIS JUSU"
echo "  Maintainer:    FRANCIS JUSU"
echo "  Developer:     FRANCIS JUSU"
echo "  Contact:       jusufrancis08@gmail.com"
echo
echo "GIT / SOURCE CODE"
echo "  Hosting:       GitHub"
echo "  Repository:    jusu9882-a11y/12"
echo "  URL:           https://github.com/jusu9882-a11y/12"
echo "  Source:        Open-source project repository"
echo
echo "12Droid is developed as part of the JUSU TECH TEAM (JTT) project."
echo "For source code, issues, and project updates, visit the repository above."
echo "=================================================="
""" 

        val packageInfo = context.packageManager.getPackageInfo(context.packageName, 0)
        val appVersion = packageInfo.versionName ?: "unknown"
        val appVersionCode = if (android.os.Build.VERSION.SDK_INT >= 28) {
            packageInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            packageInfo.versionCode.toLong()
        }.toString()
        val aboutScript = """#!/system/bin/sh
# 12Droid About command. Version values are supplied by the installed app.
set -u

echo "=================================================="
echo "                    12ABOUT"
echo "=================================================="
echo "12Droid - Android development environment"
echo
echo "APPLICATION"
echo "  App name:       12Droid"
echo "  Package:        ${context.packageName}"
echo "  Version:        $appVersion"
echo "  Version code:   $appVersionCode"
echo "  Android:        $(getprop ro.build.version.release 2>/dev/null || echo unknown)"
echo "  API level:      $(getprop ro.build.version.sdk 2>/dev/null || echo unknown)"
echo
echo "ORGANIZATION"
echo "  Company:        JTT (JUSU TECH TEAM)"
echo "  Founder:        FRANCIS JUSU"
echo "  Developer:      FRANCIS JUSU"
echo "  Maintainer:     FRANCIS JUSU"
echo "  Contact:        jusufrancis08@gmail.com"
echo
echo "SOURCE CODE"
echo "  Git hosting:    GitHub"
echo "  Repository:     jusu9882-a11y/12"
echo "  URL:            https://github.com/jusu9882-a11y/12"
echo
echo "BUILT-IN COMMANDS"
for command_name in 12device 12info-background colour color 12about; do
  if command -v "$command_name" >/dev/null 2>&1; then
    printf "  %-18s installed\n" "$command_name"
  else
    printf "  %-18s not found\n" "$command_name"
  fi
done
echo
echo "For source code, issue tracking, and project updates, visit:"
echo "https://github.com/jusu9882-a11y/12"
echo "=================================================="
"""
 
        fun installExecutable(name: String, contents: String) {
            val file = File(bin, name)
            if (!file.exists() || file.readText() != contents) file.writeText(contents)
            check(file.setExecutable(true, true)) {
                "Could not mark the $name command executable."
            }
        }

        installExecutable("12device", deviceScript)
        installExecutable("12info-background", backgroundScript)
        installExecutable("12about", aboutScript)
        installExecutable("colour", colourScript)
        installExecutable("color", colourScript)
        return bin.absolutePath
    }
}
}palette; do
  printf '\033]4;%s;%s\007' "${'$'}index" "${'$'}value"
  index=$((index + 1))
done
echo "Terminal colour preset ${'$'}choice (${'$'}name) applied."
"""

        val backgroundScript = """#!/system/bin/sh
# 12Droid project, maintainer, developer, and repository information.
set -u

echo "=================================================="
echo "                 12DROID"
echo "       Android IDE and development terminal"
echo "=================================================="
echo
echo "PROJECT INFORMATION"
echo "  Product:       12Droid"
echo "  Parent project: 12"
echo "  Purpose:       Native Android IDE and development terminal"
echo "  Platform:      Android"
echo
echo "ORGANIZATION"
echo "  Company:       JTT (JUSU TECH TEAM)"
echo "  Founder:       FRANCIS JUSU"
echo "  Maintainer:    FRANCIS JUSU"
echo "  Developer:     FRANCIS JUSU"
echo "  Contact:       jusufrancis08@gmail.com"
echo
echo "GIT / SOURCE CODE"
echo "  Hosting:       GitHub"
echo "  Repository:    jusu9882-a11y/12"
echo "  URL:           https://github.com/jusu9882-a11y/12"
echo "  Source:        Open-source project repository"
echo
echo "12Droid is developed as part of the JUSU TECH TEAM (JTT) project."
echo "For source code, issues, and project updates, visit the repository above."
echo "=================================================="
""" 

        val packageInfo = context.packageManager.getPackageInfo(context.packageName, 0)
        val appVersion = packageInfo.versionName ?: "unknown"
        val appVersionCode = if (android.os.Build.VERSION.SDK_INT >= 28) {
            packageInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            packageInfo.versionCode.toLong()
        }.toString()
        val aboutScript = """#!/system/bin/sh
# 12Droid About command. Version values are supplied by the installed app.
set -u

echo "=================================================="
echo "                    12ABOUT"
echo "=================================================="
echo "12Droid - Android development environment"
echo
echo "APPLICATION"
echo "  App name:       12Droid"
echo "  Package:        ${context.packageName}"
echo "  Version:        $appVersion"
echo "  Version code:   $appVersionCode"
echo "  Android:        $(getprop ro.build.version.release 2>/dev/null || echo unknown)"
echo "  API level:      $(getprop ro.build.version.sdk 2>/dev/null || echo unknown)"
echo
echo "ORGANIZATION"
echo "  Company:        JTT (JUSU TECH TEAM)"
echo "  Founder:        FRANCIS JUSU"
echo "  Developer:      FRANCIS JUSU"
echo "  Maintainer:     FRANCIS JUSU"
echo "  Contact:        jusufrancis08@gmail.com"
echo
echo "SOURCE CODE"
echo "  Git hosting:    GitHub"
echo "  Repository:     jusu9882-a11y/12"
echo "  URL:            https://github.com/jusu9882-a11y/12"
echo
echo "BUILT-IN COMMANDS"
for command_name in 12device 12info-background colour color 12about; do
  if command -v "$command_name" >/dev/null 2>&1; then
    printf "  %-18s installed\n" "$command_name"
  else
    printf "  %-18s not found\n" "$command_name"
  fi
done
echo
echo "For source code, issue tracking, and project updates, visit:"
echo "https://github.com/jusu9882-a11y/12"
echo "=================================================="
"""
 
        fun installExecutable(name: String, contents: String) {
            val file = File(bin, name)
            if (!file.exists() || file.readText() != contents) file.writeText(contents)
            check(file.setExecutable(true, true)) {
                "Could not mark the $name command executable."
            }
        }

        installExecutable("12device", deviceScript)
        installExecutable("12info-background", backgroundScript)
        installExecutable("12about", aboutScript)
        installExecutable("colour", colourScript)
        installExecutable("color", colourScript)
        return bin.absolutePath
    }
}
}foreground" "$background"
index=0
for value in ${'$'}palette; do
  printf '\033]4;%s;%s\007' "${'$'}index" "${'$'}value"
  index=$((index + 1))
done
echo "Terminal colour preset ${'$'}choice (${'$'}name) applied."
"""

        val backgroundScript = """#!/system/bin/sh
# 12Droid project, maintainer, developer, and repository information.
set -u

echo "=================================================="
echo "                 12DROID"
echo "       Android IDE and development terminal"
echo "=================================================="
echo
echo "PROJECT INFORMATION"
echo "  Product:       12Droid"
echo "  Parent project: 12"
echo "  Purpose:       Native Android IDE and development terminal"
echo "  Platform:      Android"
echo
echo "ORGANIZATION"
echo "  Company:       JTT (JUSU TECH TEAM)"
echo "  Founder:       FRANCIS JUSU"
echo "  Maintainer:    FRANCIS JUSU"
echo "  Developer:     FRANCIS JUSU"
echo "  Contact:       jusufrancis08@gmail.com"
echo
echo "GIT / SOURCE CODE"
echo "  Hosting:       GitHub"
echo "  Repository:    jusu9882-a11y/12"
echo "  URL:           https://github.com/jusu9882-a11y/12"
echo "  Source:        Open-source project repository"
echo
echo "12Droid is developed as part of the JUSU TECH TEAM (JTT) project."
echo "For source code, issues, and project updates, visit the repository above."
echo "=================================================="
""" 

        val packageInfo = context.packageManager.getPackageInfo(context.packageName, 0)
        val appVersion = packageInfo.versionName ?: "unknown"
        val appVersionCode = if (android.os.Build.VERSION.SDK_INT >= 28) {
            packageInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            packageInfo.versionCode.toLong()
        }.toString()
        val aboutScript = """#!/system/bin/sh
# 12Droid About command. Version values are supplied by the installed app.
set -u

echo "=================================================="
echo "                    12ABOUT"
echo "=================================================="
echo "12Droid - Android development environment"
echo
echo "APPLICATION"
echo "  App name:       12Droid"
echo "  Package:        ${context.packageName}"
echo "  Version:        $appVersion"
echo "  Version code:   $appVersionCode"
echo "  Android:        $(getprop ro.build.version.release 2>/dev/null || echo unknown)"
echo "  API level:      $(getprop ro.build.version.sdk 2>/dev/null || echo unknown)"
echo
echo "ORGANIZATION"
echo "  Company:        JTT (JUSU TECH TEAM)"
echo "  Founder:        FRANCIS JUSU"
echo "  Developer:      FRANCIS JUSU"
echo "  Maintainer:     FRANCIS JUSU"
echo "  Contact:        jusufrancis08@gmail.com"
echo
echo "SOURCE CODE"
echo "  Git hosting:    GitHub"
echo "  Repository:     jusu9882-a11y/12"
echo "  URL:            https://github.com/jusu9882-a11y/12"
echo
echo "BUILT-IN COMMANDS"
for command_name in 12device 12info-background colour color 12about; do
  if command -v "$command_name" >/dev/null 2>&1; then
    printf "  %-18s installed\n" "$command_name"
  else
    printf "  %-18s not found\n" "$command_name"
  fi
done
echo
echo "For source code, issue tracking, and project updates, visit:"
echo "https://github.com/jusu9882-a11y/12"
echo "=================================================="
"""
 
        fun installExecutable(name: String, contents: String) {
            val file = File(bin, name)
            if (!file.exists() || file.readText() != contents) file.writeText(contents)
            check(file.setExecutable(true, true)) {
                "Could not mark the $name command executable."
            }
        }

        installExecutable("12device", deviceScript)
        installExecutable("12info-background", backgroundScript)
        installExecutable("12about", aboutScript)
        installExecutable("colour", colourScript)
        installExecutable("color", colourScript)
        return bin.absolutePath
    }
}
}background"
index=0
for value in ${'$'}palette; do
  printf '\033]4;%s;%s\007' "${'$'}index" "${'$'}value"
  index=$((index + 1))
done
echo "Terminal colour preset ${'$'}choice (${'$'}name) applied."
"""

        val backgroundScript = """#!/system/bin/sh
# 12Droid project, maintainer, developer, and repository information.
set -u

echo "=================================================="
echo "                 12DROID"
echo "       Android IDE and development terminal"
echo "=================================================="
echo
echo "PROJECT INFORMATION"
echo "  Product:       12Droid"
echo "  Parent project: 12"
echo "  Purpose:       Native Android IDE and development terminal"
echo "  Platform:      Android"
echo
echo "ORGANIZATION"
echo "  Company:       JTT (JUSU TECH TEAM)"
echo "  Founder:       FRANCIS JUSU"
echo "  Maintainer:    FRANCIS JUSU"
echo "  Developer:     FRANCIS JUSU"
echo "  Contact:       jusufrancis08@gmail.com"
echo
echo "GIT / SOURCE CODE"
echo "  Hosting:       GitHub"
echo "  Repository:    jusu9882-a11y/12"
echo "  URL:           https://github.com/jusu9882-a11y/12"
echo "  Source:        Open-source project repository"
echo
echo "12Droid is developed as part of the JUSU TECH TEAM (JTT) project."
echo "For source code, issues, and project updates, visit the repository above."
echo "=================================================="
""" 

        val packageInfo = context.packageManager.getPackageInfo(context.packageName, 0)
        val appVersion = packageInfo.versionName ?: "unknown"
        val appVersionCode = if (android.os.Build.VERSION.SDK_INT >= 28) {
            packageInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            packageInfo.versionCode.toLong()
        }.toString()
        val aboutScript = """#!/system/bin/sh
# 12Droid About command. Version values are supplied by the installed app.
set -u

echo "=================================================="
echo "                    12ABOUT"
echo "=================================================="
echo "12Droid - Android development environment"
echo
echo "APPLICATION"
echo "  App name:       12Droid"
echo "  Package:        ${context.packageName}"
echo "  Version:        $appVersion"
echo "  Version code:   $appVersionCode"
echo "  Android:        $(getprop ro.build.version.release 2>/dev/null || echo unknown)"
echo "  API level:      $(getprop ro.build.version.sdk 2>/dev/null || echo unknown)"
echo
echo "ORGANIZATION"
echo "  Company:        JTT (JUSU TECH TEAM)"
echo "  Founder:        FRANCIS JUSU"
echo "  Developer:      FRANCIS JUSU"
echo "  Maintainer:     FRANCIS JUSU"
echo "  Contact:        jusufrancis08@gmail.com"
echo
echo "SOURCE CODE"
echo "  Git hosting:    GitHub"
echo "  Repository:     jusu9882-a11y/12"
echo "  URL:            https://github.com/jusu9882-a11y/12"
echo
echo "BUILT-IN COMMANDS"
for command_name in 12device 12info-background colour color 12about; do
  if command -v "$command_name" >/dev/null 2>&1; then
    printf "  %-18s installed\n" "$command_name"
  else
    printf "  %-18s not found\n" "$command_name"
  fi
done
echo
echo "For source code, issue tracking, and project updates, visit:"
echo "https://github.com/jusu9882-a11y/12"
echo "=================================================="
"""
 
        fun installExecutable(name: String, contents: String) {
            val file = File(bin, name)
            if (!file.exists() || file.readText() != contents) file.writeText(contents)
            check(file.setExecutable(true, true)) {
                "Could not mark the $name command executable."
            }
        }

        installExecutable("12device", deviceScript)
        installExecutable("12info-background", backgroundScript)
        installExecutable("12about", aboutScript)
        installExecutable("colour", colourScript)
        installExecutable("color", colourScript)
        return bin.absolutePath
    }
}
}foreground" "$background"
index=0
for value in ${'$'}palette; do
  printf '\033]4;%s;%s\007' "${'$'}index" "${'$'}value"
  index=$((index + 1))
done
echo "Terminal colour preset ${'$'}choice (${'$'}name) applied."
"""

        val backgroundScript = """#!/system/bin/sh
# 12Droid project, maintainer, developer, and repository information.
set -u

echo "=================================================="
echo "                 12DROID"
echo "       Android IDE and development terminal"
echo "=================================================="
echo
echo "PROJECT INFORMATION"
echo "  Product:       12Droid"
echo "  Parent project: 12"
echo "  Purpose:       Native Android IDE and development terminal"
echo "  Platform:      Android"
echo
echo "ORGANIZATION"
echo "  Company:       JTT (JUSU TECH TEAM)"
echo "  Founder:       FRANCIS JUSU"
echo "  Maintainer:    FRANCIS JUSU"
echo "  Developer:     FRANCIS JUSU"
echo "  Contact:       jusufrancis08@gmail.com"
echo
echo "GIT / SOURCE CODE"
echo "  Hosting:       GitHub"
echo "  Repository:    jusu9882-a11y/12"
echo "  URL:           https://github.com/jusu9882-a11y/12"
echo "  Source:        Open-source project repository"
echo
echo "12Droid is developed as part of the JUSU TECH TEAM (JTT) project."
echo "For source code, issues, and project updates, visit the repository above."
echo "=================================================="
""" 

        val packageInfo = context.packageManager.getPackageInfo(context.packageName, 0)
        val appVersion = packageInfo.versionName ?: "unknown"
        val appVersionCode = if (android.os.Build.VERSION.SDK_INT >= 28) {
            packageInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            packageInfo.versionCode.toLong()
        }.toString()
        val aboutScript = """#!/system/bin/sh
# 12Droid About command. Version values are supplied by the installed app.
set -u

echo "=================================================="
echo "                    12ABOUT"
echo "=================================================="
echo "12Droid - Android development environment"
echo
echo "APPLICATION"
echo "  App name:       12Droid"
echo "  Package:        ${context.packageName}"
echo "  Version:        $appVersion"
echo "  Version code:   $appVersionCode"
echo "  Android:        $(getprop ro.build.version.release 2>/dev/null || echo unknown)"
echo "  API level:      $(getprop ro.build.version.sdk 2>/dev/null || echo unknown)"
echo
echo "ORGANIZATION"
echo "  Company:        JTT (JUSU TECH TEAM)"
echo "  Founder:        FRANCIS JUSU"
echo "  Developer:      FRANCIS JUSU"
echo "  Maintainer:     FRANCIS JUSU"
echo "  Contact:        jusufrancis08@gmail.com"
echo
echo "SOURCE CODE"
echo "  Git hosting:    GitHub"
echo "  Repository:     jusu9882-a11y/12"
echo "  URL:            https://github.com/jusu9882-a11y/12"
echo
echo "BUILT-IN COMMANDS"
for command_name in 12device 12info-background colour color 12about; do
  if command -v "$command_name" >/dev/null 2>&1; then
    printf "  %-18s installed\n" "$command_name"
  else
    printf "  %-18s not found\n" "$command_name"
  fi
done
echo
echo "For source code, issue tracking, and project updates, visit:"
echo "https://github.com/jusu9882-a11y/12"
echo "=================================================="
"""
 
        fun installExecutable(name: String, contents: String) {
            val file = File(bin, name)
            if (!file.exists() || file.readText() != contents) file.writeText(contents)
            check(file.setExecutable(true, true)) {
                "Could not mark the $name command executable."
            }
        }

        installExecutable("12device", deviceScript)
        installExecutable("12info-background", backgroundScript)
        installExecutable("12about", aboutScript)
        installExecutable("colour", colourScript)
        installExecutable("color", colourScript)
        return bin.absolutePath
    }
}
}index" "${'
  index=$((index + 1))
done
echo "Terminal colour preset ${'$'}choice (${'$'}name) applied."
"""

        val backgroundScript = """#!/system/bin/sh
# 12Droid project, maintainer, developer, and repository information.
set -u

echo "=================================================="
echo "                 12DROID"
echo "       Android IDE and development terminal"
echo "=================================================="
echo
echo "PROJECT INFORMATION"
echo "  Product:       12Droid"
echo "  Parent project: 12"
echo "  Purpose:       Native Android IDE and development terminal"
echo "  Platform:      Android"
echo
echo "ORGANIZATION"
echo "  Company:       JTT (JUSU TECH TEAM)"
echo "  Founder:       FRANCIS JUSU"
echo "  Maintainer:    FRANCIS JUSU"
echo "  Developer:     FRANCIS JUSU"
echo "  Contact:       jusufrancis08@gmail.com"
echo
echo "GIT / SOURCE CODE"
echo "  Hosting:       GitHub"
echo "  Repository:    jusu9882-a11y/12"
echo "  URL:           https://github.com/jusu9882-a11y/12"
echo "  Source:        Open-source project repository"
echo
echo "12Droid is developed as part of the JUSU TECH TEAM (JTT) project."
echo "For source code, issues, and project updates, visit the repository above."
echo "=================================================="
""" 

        val packageInfo = context.packageManager.getPackageInfo(context.packageName, 0)
        val appVersion = packageInfo.versionName ?: "unknown"
        val appVersionCode = if (android.os.Build.VERSION.SDK_INT >= 28) {
            packageInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            packageInfo.versionCode.toLong()
        }.toString()
        val aboutScript = """#!/system/bin/sh
# 12Droid About command. Version values are supplied by the installed app.
set -u

echo "=================================================="
echo "                    12ABOUT"
echo "=================================================="
echo "12Droid - Android development environment"
echo
echo "APPLICATION"
echo "  App name:       12Droid"
echo "  Package:        ${context.packageName}"
echo "  Version:        $appVersion"
echo "  Version code:   $appVersionCode"
echo "  Android:        $(getprop ro.build.version.release 2>/dev/null || echo unknown)"
echo "  API level:      $(getprop ro.build.version.sdk 2>/dev/null || echo unknown)"
echo
echo "ORGANIZATION"
echo "  Company:        JTT (JUSU TECH TEAM)"
echo "  Founder:        FRANCIS JUSU"
echo "  Developer:      FRANCIS JUSU"
echo "  Maintainer:     FRANCIS JUSU"
echo "  Contact:        jusufrancis08@gmail.com"
echo
echo "SOURCE CODE"
echo "  Git hosting:    GitHub"
echo "  Repository:     jusu9882-a11y/12"
echo "  URL:            https://github.com/jusu9882-a11y/12"
echo
echo "BUILT-IN COMMANDS"
for command_name in 12device 12info-background colour color 12about; do
  if command -v "$command_name" >/dev/null 2>&1; then
    printf "  %-18s installed\n" "$command_name"
  else
    printf "  %-18s not found\n" "$command_name"
  fi
done
echo
echo "For source code, issue tracking, and project updates, visit:"
echo "https://github.com/jusu9882-a11y/12"
echo "=================================================="
"""
 
        fun installExecutable(name: String, contents: String) {
            val file = File(bin, name)
            if (!file.exists() || file.readText() != contents) file.writeText(contents)
            check(file.setExecutable(true, true)) {
                "Could not mark the $name command executable."
            }
        }

        installExecutable("12device", deviceScript)
        installExecutable("12info-background", backgroundScript)
        installExecutable("12about", aboutScript)
        installExecutable("colour", colourScript)
        installExecutable("color", colourScript)
        return bin.absolutePath
    }
}
}foreground" "$background"
index=0
for value in ${'$'}palette; do
  printf '\033]4;%s;%s\007' "${'$'}index" "${'$'}value"
  index=$((index + 1))
done
echo "Terminal colour preset ${'$'}choice (${'$'}name) applied."
"""

        val backgroundScript = """#!/system/bin/sh
# 12Droid project, maintainer, developer, and repository information.
set -u

echo "=================================================="
echo "                 12DROID"
echo "       Android IDE and development terminal"
echo "=================================================="
echo
echo "PROJECT INFORMATION"
echo "  Product:       12Droid"
echo "  Parent project: 12"
echo "  Purpose:       Native Android IDE and development terminal"
echo "  Platform:      Android"
echo
echo "ORGANIZATION"
echo "  Company:       JTT (JUSU TECH TEAM)"
echo "  Founder:       FRANCIS JUSU"
echo "  Maintainer:    FRANCIS JUSU"
echo "  Developer:     FRANCIS JUSU"
echo "  Contact:       jusufrancis08@gmail.com"
echo
echo "GIT / SOURCE CODE"
echo "  Hosting:       GitHub"
echo "  Repository:    jusu9882-a11y/12"
echo "  URL:           https://github.com/jusu9882-a11y/12"
echo "  Source:        Open-source project repository"
echo
echo "12Droid is developed as part of the JUSU TECH TEAM (JTT) project."
echo "For source code, issues, and project updates, visit the repository above."
echo "=================================================="
""" 

        val packageInfo = context.packageManager.getPackageInfo(context.packageName, 0)
        val appVersion = packageInfo.versionName ?: "unknown"
        val appVersionCode = if (android.os.Build.VERSION.SDK_INT >= 28) {
            packageInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            packageInfo.versionCode.toLong()
        }.toString()
        val aboutScript = """#!/system/bin/sh
# 12Droid About command. Version values are supplied by the installed app.
set -u

echo "=================================================="
echo "                    12ABOUT"
echo "=================================================="
echo "12Droid - Android development environment"
echo
echo "APPLICATION"
echo "  App name:       12Droid"
echo "  Package:        ${context.packageName}"
echo "  Version:        $appVersion"
echo "  Version code:   $appVersionCode"
echo "  Android:        $(getprop ro.build.version.release 2>/dev/null || echo unknown)"
echo "  API level:      $(getprop ro.build.version.sdk 2>/dev/null || echo unknown)"
echo
echo "ORGANIZATION"
echo "  Company:        JTT (JUSU TECH TEAM)"
echo "  Founder:        FRANCIS JUSU"
echo "  Developer:      FRANCIS JUSU"
echo "  Maintainer:     FRANCIS JUSU"
echo "  Contact:        jusufrancis08@gmail.com"
echo
echo "SOURCE CODE"
echo "  Git hosting:    GitHub"
echo "  Repository:     jusu9882-a11y/12"
echo "  URL:            https://github.com/jusu9882-a11y/12"
echo
echo "BUILT-IN COMMANDS"
for command_name in 12device 12info-background colour color 12about; do
  if command -v "$command_name" >/dev/null 2>&1; then
    printf "  %-18s installed\n" "$command_name"
  else
    printf "  %-18s not found\n" "$command_name"
  fi
done
echo
echo "For source code, issue tracking, and project updates, visit:"
echo "https://github.com/jusu9882-a11y/12"
echo "=================================================="
"""
 
        fun installExecutable(name: String, contents: String) {
            val file = File(bin, name)
            if (!file.exists() || file.readText() != contents) file.writeText(contents)
            check(file.setExecutable(true, true)) {
                "Could not mark the $name command executable."
            }
        }

        installExecutable("12device", deviceScript)
        installExecutable("12info-background", backgroundScript)
        installExecutable("12about", aboutScript)
        installExecutable("colour", colourScript)
        installExecutable("color", colourScript)
        return bin.absolutePath
    }
}
}background"
index=0
for value in ${'$'}palette; do
  printf '\033]4;%s;%s\007' "${'$'}index" "${'$'}value"
  index=$((index + 1))
done
echo "Terminal colour preset ${'$'}choice (${'$'}name) applied."
"""

        val backgroundScript = """#!/system/bin/sh
# 12Droid project, maintainer, developer, and repository information.
set -u

echo "=================================================="
echo "                 12DROID"
echo "       Android IDE and development terminal"
echo "=================================================="
echo
echo "PROJECT INFORMATION"
echo "  Product:       12Droid"
echo "  Parent project: 12"
echo "  Purpose:       Native Android IDE and development terminal"
echo "  Platform:      Android"
echo
echo "ORGANIZATION"
echo "  Company:       JTT (JUSU TECH TEAM)"
echo "  Founder:       FRANCIS JUSU"
echo "  Maintainer:    FRANCIS JUSU"
echo "  Developer:     FRANCIS JUSU"
echo "  Contact:       jusufrancis08@gmail.com"
echo
echo "GIT / SOURCE CODE"
echo "  Hosting:       GitHub"
echo "  Repository:    jusu9882-a11y/12"
echo "  URL:           https://github.com/jusu9882-a11y/12"
echo "  Source:        Open-source project repository"
echo
echo "12Droid is developed as part of the JUSU TECH TEAM (JTT) project."
echo "For source code, issues, and project updates, visit the repository above."
echo "=================================================="
""" 

        val packageInfo = context.packageManager.getPackageInfo(context.packageName, 0)
        val appVersion = packageInfo.versionName ?: "unknown"
        val appVersionCode = if (android.os.Build.VERSION.SDK_INT >= 28) {
            packageInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            packageInfo.versionCode.toLong()
        }.toString()
        val aboutScript = """#!/system/bin/sh
# 12Droid About command. Version values are supplied by the installed app.
set -u

echo "=================================================="
echo "                    12ABOUT"
echo "=================================================="
echo "12Droid - Android development environment"
echo
echo "APPLICATION"
echo "  App name:       12Droid"
echo "  Package:        ${context.packageName}"
echo "  Version:        $appVersion"
echo "  Version code:   $appVersionCode"
echo "  Android:        $(getprop ro.build.version.release 2>/dev/null || echo unknown)"
echo "  API level:      $(getprop ro.build.version.sdk 2>/dev/null || echo unknown)"
echo
echo "ORGANIZATION"
echo "  Company:        JTT (JUSU TECH TEAM)"
echo "  Founder:        FRANCIS JUSU"
echo "  Developer:      FRANCIS JUSU"
echo "  Maintainer:     FRANCIS JUSU"
echo "  Contact:        jusufrancis08@gmail.com"
echo
echo "SOURCE CODE"
echo "  Git hosting:    GitHub"
echo "  Repository:     jusu9882-a11y/12"
echo "  URL:            https://github.com/jusu9882-a11y/12"
echo
echo "BUILT-IN COMMANDS"
for command_name in 12device 12info-background colour color 12about; do
  if command -v "$command_name" >/dev/null 2>&1; then
    printf "  %-18s installed\n" "$command_name"
  else
    printf "  %-18s not found\n" "$command_name"
  fi
done
echo
echo "For source code, issue tracking, and project updates, visit:"
echo "https://github.com/jusu9882-a11y/12"
echo "=================================================="
"""
 
        fun installExecutable(name: String, contents: String) {
            val file = File(bin, name)
            if (!file.exists() || file.readText() != contents) file.writeText(contents)
            check(file.setExecutable(true, true)) {
                "Could not mark the $name command executable."
            }
        }

        installExecutable("12device", deviceScript)
        installExecutable("12info-background", backgroundScript)
        installExecutable("12about", aboutScript)
        installExecutable("colour", colourScript)
        installExecutable("color", colourScript)
        return bin.absolutePath
    }
}
}foreground" "$background"
index=0
for value in ${'$'}palette; do
  printf '\033]4;%s;%s\007' "${'$'}index" "${'$'}value"
  index=$((index + 1))
done
echo "Terminal colour preset ${'$'}choice (${'$'}name) applied."
"""

        val backgroundScript = """#!/system/bin/sh
# 12Droid project, maintainer, developer, and repository information.
set -u

echo "=================================================="
echo "                 12DROID"
echo "       Android IDE and development terminal"
echo "=================================================="
echo
echo "PROJECT INFORMATION"
echo "  Product:       12Droid"
echo "  Parent project: 12"
echo "  Purpose:       Native Android IDE and development terminal"
echo "  Platform:      Android"
echo
echo "ORGANIZATION"
echo "  Company:       JTT (JUSU TECH TEAM)"
echo "  Founder:       FRANCIS JUSU"
echo "  Maintainer:    FRANCIS JUSU"
echo "  Developer:     FRANCIS JUSU"
echo "  Contact:       jusufrancis08@gmail.com"
echo
echo "GIT / SOURCE CODE"
echo "  Hosting:       GitHub"
echo "  Repository:    jusu9882-a11y/12"
echo "  URL:           https://github.com/jusu9882-a11y/12"
echo "  Source:        Open-source project repository"
echo
echo "12Droid is developed as part of the JUSU TECH TEAM (JTT) project."
echo "For source code, issues, and project updates, visit the repository above."
echo "=================================================="
""" 

        val packageInfo = context.packageManager.getPackageInfo(context.packageName, 0)
        val appVersion = packageInfo.versionName ?: "unknown"
        val appVersionCode = if (android.os.Build.VERSION.SDK_INT >= 28) {
            packageInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            packageInfo.versionCode.toLong()
        }.toString()
        val aboutScript = """#!/system/bin/sh
# 12Droid About command. Version values are supplied by the installed app.
set -u

echo "=================================================="
echo "                    12ABOUT"
echo "=================================================="
echo "12Droid - Android development environment"
echo
echo "APPLICATION"
echo "  App name:       12Droid"
echo "  Package:        ${context.packageName}"
echo "  Version:        $appVersion"
echo "  Version code:   $appVersionCode"
echo "  Android:        $(getprop ro.build.version.release 2>/dev/null || echo unknown)"
echo "  API level:      $(getprop ro.build.version.sdk 2>/dev/null || echo unknown)"
echo
echo "ORGANIZATION"
echo "  Company:        JTT (JUSU TECH TEAM)"
echo "  Founder:        FRANCIS JUSU"
echo "  Developer:      FRANCIS JUSU"
echo "  Maintainer:     FRANCIS JUSU"
echo "  Contact:        jusufrancis08@gmail.com"
echo
echo "SOURCE CODE"
echo "  Git hosting:    GitHub"
echo "  Repository:     jusu9882-a11y/12"
echo "  URL:            https://github.com/jusu9882-a11y/12"
echo
echo "BUILT-IN COMMANDS"
for command_name in 12device 12info-background colour color 12about; do
  if command -v "$command_name" >/dev/null 2>&1; then
    printf "  %-18s installed\n" "$command_name"
  else
    printf "  %-18s not found\n" "$command_name"
  fi
done
echo
echo "For source code, issue tracking, and project updates, visit:"
echo "https://github.com/jusu9882-a11y/12"
echo "=================================================="
"""
 
        fun installExecutable(name: String, contents: String) {
            val file = File(bin, name)
            if (!file.exists() || file.readText() != contents) file.writeText(contents)
            check(file.setExecutable(true, true)) {
                "Could not mark the $name command executable."
            }
        }

        installExecutable("12device", deviceScript)
        installExecutable("12info-background", backgroundScript)
        installExecutable("12about", aboutScript)
        installExecutable("colour", colourScript)
        installExecutable("color", colourScript)
        return bin.absolutePath
    }
}
}palette; do
  printf '\033]4;%s;%s\007' "${'$'}index" "${'$'}value"
  index=$((index + 1))
done
echo "Terminal colour preset ${'$'}choice (${'$'}name) applied."
"""

        val backgroundScript = """#!/system/bin/sh
# 12Droid project, maintainer, developer, and repository information.
set -u

echo "=================================================="
echo "                 12DROID"
echo "       Android IDE and development terminal"
echo "=================================================="
echo
echo "PROJECT INFORMATION"
echo "  Product:       12Droid"
echo "  Parent project: 12"
echo "  Purpose:       Native Android IDE and development terminal"
echo "  Platform:      Android"
echo
echo "ORGANIZATION"
echo "  Company:       JTT (JUSU TECH TEAM)"
echo "  Founder:       FRANCIS JUSU"
echo "  Maintainer:    FRANCIS JUSU"
echo "  Developer:     FRANCIS JUSU"
echo "  Contact:       jusufrancis08@gmail.com"
echo
echo "GIT / SOURCE CODE"
echo "  Hosting:       GitHub"
echo "  Repository:    jusu9882-a11y/12"
echo "  URL:           https://github.com/jusu9882-a11y/12"
echo "  Source:        Open-source project repository"
echo
echo "12Droid is developed as part of the JUSU TECH TEAM (JTT) project."
echo "For source code, issues, and project updates, visit the repository above."
echo "=================================================="
""" 

        val packageInfo = context.packageManager.getPackageInfo(context.packageName, 0)
        val appVersion = packageInfo.versionName ?: "unknown"
        val appVersionCode = if (android.os.Build.VERSION.SDK_INT >= 28) {
            packageInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            packageInfo.versionCode.toLong()
        }.toString()
        val aboutScript = """#!/system/bin/sh
# 12Droid About command. Version values are supplied by the installed app.
set -u

echo "=================================================="
echo "                    12ABOUT"
echo "=================================================="
echo "12Droid - Android development environment"
echo
echo "APPLICATION"
echo "  App name:       12Droid"
echo "  Package:        ${context.packageName}"
echo "  Version:        $appVersion"
echo "  Version code:   $appVersionCode"
echo "  Android:        $(getprop ro.build.version.release 2>/dev/null || echo unknown)"
echo "  API level:      $(getprop ro.build.version.sdk 2>/dev/null || echo unknown)"
echo
echo "ORGANIZATION"
echo "  Company:        JTT (JUSU TECH TEAM)"
echo "  Founder:        FRANCIS JUSU"
echo "  Developer:      FRANCIS JUSU"
echo "  Maintainer:     FRANCIS JUSU"
echo "  Contact:        jusufrancis08@gmail.com"
echo
echo "SOURCE CODE"
echo "  Git hosting:    GitHub"
echo "  Repository:     jusu9882-a11y/12"
echo "  URL:            https://github.com/jusu9882-a11y/12"
echo
echo "BUILT-IN COMMANDS"
for command_name in 12device 12info-background colour color 12about; do
  if command -v "$command_name" >/dev/null 2>&1; then
    printf "  %-18s installed\n" "$command_name"
  else
    printf "  %-18s not found\n" "$command_name"
  fi
done
echo
echo "For source code, issue tracking, and project updates, visit:"
echo "https://github.com/jusu9882-a11y/12"
echo "=================================================="
"""
 
        fun installExecutable(name: String, contents: String) {
            val file = File(bin, name)
            if (!file.exists() || file.readText() != contents) file.writeText(contents)
            check(file.setExecutable(true, true)) {
                "Could not mark the $name command executable."
            }
        }

        installExecutable("12device", deviceScript)
        installExecutable("12info-background", backgroundScript)
        installExecutable("12about", aboutScript)
        installExecutable("colour", colourScript)
        installExecutable("color", colourScript)
        return bin.absolutePath
    }
}
}foreground" "$background"
index=0
for value in ${'$'}palette; do
  printf '\033]4;%s;%s\007' "${'$'}index" "${'$'}value"
  index=$((index + 1))
done
echo "Terminal colour preset ${'$'}choice (${'$'}name) applied."
"""

        val backgroundScript = """#!/system/bin/sh
# 12Droid project, maintainer, developer, and repository information.
set -u

echo "=================================================="
echo "                 12DROID"
echo "       Android IDE and development terminal"
echo "=================================================="
echo
echo "PROJECT INFORMATION"
echo "  Product:       12Droid"
echo "  Parent project: 12"
echo "  Purpose:       Native Android IDE and development terminal"
echo "  Platform:      Android"
echo
echo "ORGANIZATION"
echo "  Company:       JTT (JUSU TECH TEAM)"
echo "  Founder:       FRANCIS JUSU"
echo "  Maintainer:    FRANCIS JUSU"
echo "  Developer:     FRANCIS JUSU"
echo "  Contact:       jusufrancis08@gmail.com"
echo
echo "GIT / SOURCE CODE"
echo "  Hosting:       GitHub"
echo "  Repository:    jusu9882-a11y/12"
echo "  URL:           https://github.com/jusu9882-a11y/12"
echo "  Source:        Open-source project repository"
echo
echo "12Droid is developed as part of the JUSU TECH TEAM (JTT) project."
echo "For source code, issues, and project updates, visit the repository above."
echo "=================================================="
""" 

        val packageInfo = context.packageManager.getPackageInfo(context.packageName, 0)
        val appVersion = packageInfo.versionName ?: "unknown"
        val appVersionCode = if (android.os.Build.VERSION.SDK_INT >= 28) {
            packageInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            packageInfo.versionCode.toLong()
        }.toString()
        val aboutScript = """#!/system/bin/sh
# 12Droid About command. Version values are supplied by the installed app.
set -u

echo "=================================================="
echo "                    12ABOUT"
echo "=================================================="
echo "12Droid - Android development environment"
echo
echo "APPLICATION"
echo "  App name:       12Droid"
echo "  Package:        ${context.packageName}"
echo "  Version:        $appVersion"
echo "  Version code:   $appVersionCode"
echo "  Android:        $(getprop ro.build.version.release 2>/dev/null || echo unknown)"
echo "  API level:      $(getprop ro.build.version.sdk 2>/dev/null || echo unknown)"
echo
echo "ORGANIZATION"
echo "  Company:        JTT (JUSU TECH TEAM)"
echo "  Founder:        FRANCIS JUSU"
echo "  Developer:      FRANCIS JUSU"
echo "  Maintainer:     FRANCIS JUSU"
echo "  Contact:        jusufrancis08@gmail.com"
echo
echo "SOURCE CODE"
echo "  Git hosting:    GitHub"
echo "  Repository:     jusu9882-a11y/12"
echo "  URL:            https://github.com/jusu9882-a11y/12"
echo
echo "BUILT-IN COMMANDS"
for command_name in 12device 12info-background colour color 12about; do
  if command -v "$command_name" >/dev/null 2>&1; then
    printf "  %-18s installed\n" "$command_name"
  else
    printf "  %-18s not found\n" "$command_name"
  fi
done
echo
echo "For source code, issue tracking, and project updates, visit:"
echo "https://github.com/jusu9882-a11y/12"
echo "=================================================="
"""
 
        fun installExecutable(name: String, contents: String) {
            val file = File(bin, name)
            if (!file.exists() || file.readText() != contents) file.writeText(contents)
            check(file.setExecutable(true, true)) {
                "Could not mark the $name command executable."
            }
        }

        installExecutable("12device", deviceScript)
        installExecutable("12info-background", backgroundScript)
        installExecutable("12about", aboutScript)
        installExecutable("colour", colourScript)
        installExecutable("color", colourScript)
        return bin.absolutePath
    }
}
}background"
index=0
for value in ${'$'}palette; do
  printf '\033]4;%s;%s\007' "${'$'}index" "${'$'}value"
  index=$((index + 1))
done
echo "Terminal colour preset ${'$'}choice (${'$'}name) applied."
"""

        val backgroundScript = """#!/system/bin/sh
# 12Droid project, maintainer, developer, and repository information.
set -u

echo "=================================================="
echo "                 12DROID"
echo "       Android IDE and development terminal"
echo "=================================================="
echo
echo "PROJECT INFORMATION"
echo "  Product:       12Droid"
echo "  Parent project: 12"
echo "  Purpose:       Native Android IDE and development terminal"
echo "  Platform:      Android"
echo
echo "ORGANIZATION"
echo "  Company:       JTT (JUSU TECH TEAM)"
echo "  Founder:       FRANCIS JUSU"
echo "  Maintainer:    FRANCIS JUSU"
echo "  Developer:     FRANCIS JUSU"
echo "  Contact:       jusufrancis08@gmail.com"
echo
echo "GIT / SOURCE CODE"
echo "  Hosting:       GitHub"
echo "  Repository:    jusu9882-a11y/12"
echo "  URL:           https://github.com/jusu9882-a11y/12"
echo "  Source:        Open-source project repository"
echo
echo "12Droid is developed as part of the JUSU TECH TEAM (JTT) project."
echo "For source code, issues, and project updates, visit the repository above."
echo "=================================================="
""" 

        val packageInfo = context.packageManager.getPackageInfo(context.packageName, 0)
        val appVersion = packageInfo.versionName ?: "unknown"
        val appVersionCode = if (android.os.Build.VERSION.SDK_INT >= 28) {
            packageInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            packageInfo.versionCode.toLong()
        }.toString()
        val aboutScript = """#!/system/bin/sh
# 12Droid About command. Version values are supplied by the installed app.
set -u

echo "=================================================="
echo "                    12ABOUT"
echo "=================================================="
echo "12Droid - Android development environment"
echo
echo "APPLICATION"
echo "  App name:       12Droid"
echo "  Package:        ${context.packageName}"
echo "  Version:        $appVersion"
echo "  Version code:   $appVersionCode"
echo "  Android:        $(getprop ro.build.version.release 2>/dev/null || echo unknown)"
echo "  API level:      $(getprop ro.build.version.sdk 2>/dev/null || echo unknown)"
echo
echo "ORGANIZATION"
echo "  Company:        JTT (JUSU TECH TEAM)"
echo "  Founder:        FRANCIS JUSU"
echo "  Developer:      FRANCIS JUSU"
echo "  Maintainer:     FRANCIS JUSU"
echo "  Contact:        jusufrancis08@gmail.com"
echo
echo "SOURCE CODE"
echo "  Git hosting:    GitHub"
echo "  Repository:     jusu9882-a11y/12"
echo "  URL:            https://github.com/jusu9882-a11y/12"
echo
echo "BUILT-IN COMMANDS"
for command_name in 12device 12info-background colour color 12about; do
  if command -v "$command_name" >/dev/null 2>&1; then
    printf "  %-18s installed\n" "$command_name"
  else
    printf "  %-18s not found\n" "$command_name"
  fi
done
echo
echo "For source code, issue tracking, and project updates, visit:"
echo "https://github.com/jusu9882-a11y/12"
echo "=================================================="
"""
 
        fun installExecutable(name: String, contents: String) {
            val file = File(bin, name)
            if (!file.exists() || file.readText() != contents) file.writeText(contents)
            check(file.setExecutable(true, true)) {
                "Could not mark the $name command executable."
            }
        }

        installExecutable("12device", deviceScript)
        installExecutable("12info-background", backgroundScript)
        installExecutable("12about", aboutScript)
        installExecutable("colour", colourScript)
        installExecutable("color", colourScript)
        return bin.absolutePath
    }
}
}foreground" "$background"
index=0
for value in ${'$'}palette; do
  printf '\033]4;%s;%s\007' "${'$'}index" "${'$'}value"
  index=$((index + 1))
done
echo "Terminal colour preset ${'$'}choice (${'$'}name) applied."
"""

        val backgroundScript = """#!/system/bin/sh
# 12Droid project, maintainer, developer, and repository information.
set -u

echo "=================================================="
echo "                 12DROID"
echo "       Android IDE and development terminal"
echo "=================================================="
echo
echo "PROJECT INFORMATION"
echo "  Product:       12Droid"
echo "  Parent project: 12"
echo "  Purpose:       Native Android IDE and development terminal"
echo "  Platform:      Android"
echo
echo "ORGANIZATION"
echo "  Company:       JTT (JUSU TECH TEAM)"
echo "  Founder:       FRANCIS JUSU"
echo "  Maintainer:    FRANCIS JUSU"
echo "  Developer:     FRANCIS JUSU"
echo "  Contact:       jusufrancis08@gmail.com"
echo
echo "GIT / SOURCE CODE"
echo "  Hosting:       GitHub"
echo "  Repository:    jusu9882-a11y/12"
echo "  URL:           https://github.com/jusu9882-a11y/12"
echo "  Source:        Open-source project repository"
echo
echo "12Droid is developed as part of the JUSU TECH TEAM (JTT) project."
echo "For source code, issues, and project updates, visit the repository above."
echo "=================================================="
""" 

        val packageInfo = context.packageManager.getPackageInfo(context.packageName, 0)
        val appVersion = packageInfo.versionName ?: "unknown"
        val appVersionCode = if (android.os.Build.VERSION.SDK_INT >= 28) {
            packageInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            packageInfo.versionCode.toLong()
        }.toString()
        val aboutScript = """#!/system/bin/sh
# 12Droid About command. Version values are supplied by the installed app.
set -u

echo "=================================================="
echo "                    12ABOUT"
echo "=================================================="
echo "12Droid - Android development environment"
echo
echo "APPLICATION"
echo "  App name:       12Droid"
echo "  Package:        ${context.packageName}"
echo "  Version:        $appVersion"
echo "  Version code:   $appVersionCode"
echo "  Android:        $(getprop ro.build.version.release 2>/dev/null || echo unknown)"
echo "  API level:      $(getprop ro.build.version.sdk 2>/dev/null || echo unknown)"
echo
echo "ORGANIZATION"
echo "  Company:        JTT (JUSU TECH TEAM)"
echo "  Founder:        FRANCIS JUSU"
echo "  Developer:      FRANCIS JUSU"
echo "  Maintainer:     FRANCIS JUSU"
echo "  Contact:        jusufrancis08@gmail.com"
echo
echo "SOURCE CODE"
echo "  Git hosting:    GitHub"
echo "  Repository:     jusu9882-a11y/12"
echo "  URL:            https://github.com/jusu9882-a11y/12"
echo
echo "BUILT-IN COMMANDS"
for command_name in 12device 12info-background colour color 12about; do
  if command -v "$command_name" >/dev/null 2>&1; then
    printf "  %-18s installed\n" "$command_name"
  else
    printf "  %-18s not found\n" "$command_name"
  fi
done
echo
echo "For source code, issue tracking, and project updates, visit:"
echo "https://github.com/jusu9882-a11y/12"
echo "=================================================="
"""
 
        fun installExecutable(name: String, contents: String) {
            val file = File(bin, name)
            if (!file.exists() || file.readText() != contents) file.writeText(contents)
            check(file.setExecutable(true, true)) {
                "Could not mark the $name command executable."
            }
        }

        installExecutable("12device", deviceScript)
        installExecutable("12info-background", backgroundScript)
        installExecutable("12about", aboutScript)
        installExecutable("colour", colourScript)
        installExecutable("color", colourScript)
        return bin.absolutePath
    }
}
}value"
  index=$((index + 1))
done
echo "Terminal colour preset ${'$'}choice (${'$'}name) applied."
"""

        val backgroundScript = """#!/system/bin/sh
# 12Droid project, maintainer, developer, and repository information.
set -u

echo "=================================================="
echo "                 12DROID"
echo "       Android IDE and development terminal"
echo "=================================================="
echo
echo "PROJECT INFORMATION"
echo "  Product:       12Droid"
echo "  Parent project: 12"
echo "  Purpose:       Native Android IDE and development terminal"
echo "  Platform:      Android"
echo
echo "ORGANIZATION"
echo "  Company:       JTT (JUSU TECH TEAM)"
echo "  Founder:       FRANCIS JUSU"
echo "  Maintainer:    FRANCIS JUSU"
echo "  Developer:     FRANCIS JUSU"
echo "  Contact:       jusufrancis08@gmail.com"
echo
echo "GIT / SOURCE CODE"
echo "  Hosting:       GitHub"
echo "  Repository:    jusu9882-a11y/12"
echo "  URL:           https://github.com/jusu9882-a11y/12"
echo "  Source:        Open-source project repository"
echo
echo "12Droid is developed as part of the JUSU TECH TEAM (JTT) project."
echo "For source code, issues, and project updates, visit the repository above."
echo "=================================================="
""" 

        val packageInfo = context.packageManager.getPackageInfo(context.packageName, 0)
        val appVersion = packageInfo.versionName ?: "unknown"
        val appVersionCode = if (android.os.Build.VERSION.SDK_INT >= 28) {
            packageInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            packageInfo.versionCode.toLong()
        }.toString()
        val aboutScript = """#!/system/bin/sh
# 12Droid About command. Version values are supplied by the installed app.
set -u

echo "=================================================="
echo "                    12ABOUT"
echo "=================================================="
echo "12Droid - Android development environment"
echo
echo "APPLICATION"
echo "  App name:       12Droid"
echo "  Package:        ${context.packageName}"
echo "  Version:        $appVersion"
echo "  Version code:   $appVersionCode"
echo "  Android:        $(getprop ro.build.version.release 2>/dev/null || echo unknown)"
echo "  API level:      $(getprop ro.build.version.sdk 2>/dev/null || echo unknown)"
echo
echo "ORGANIZATION"
echo "  Company:        JTT (JUSU TECH TEAM)"
echo "  Founder:        FRANCIS JUSU"
echo "  Developer:      FRANCIS JUSU"
echo "  Maintainer:     FRANCIS JUSU"
echo "  Contact:        jusufrancis08@gmail.com"
echo
echo "SOURCE CODE"
echo "  Git hosting:    GitHub"
echo "  Repository:     jusu9882-a11y/12"
echo "  URL:            https://github.com/jusu9882-a11y/12"
echo
echo "BUILT-IN COMMANDS"
for command_name in 12device 12info-background colour color 12about; do
  if command -v "$command_name" >/dev/null 2>&1; then
    printf "  %-18s installed\n" "$command_name"
  else
    printf "  %-18s not found\n" "$command_name"
  fi
done
echo
echo "For source code, issue tracking, and project updates, visit:"
echo "https://github.com/jusu9882-a11y/12"
echo "=================================================="
"""
 
        fun installExecutable(name: String, contents: String) {
            val file = File(bin, name)
            if (!file.exists() || file.readText() != contents) file.writeText(contents)
            check(file.setExecutable(true, true)) {
                "Could not mark the $name command executable."
            }
        }

        installExecutable("12device", deviceScript)
        installExecutable("12info-background", backgroundScript)
        installExecutable("12about", aboutScript)
        installExecutable("colour", colourScript)
        installExecutable("color", colourScript)
        return bin.absolutePath
    }
}
}foreground" "$background"
index=0
for value in ${'$'}palette; do
  printf '\033]4;%s;%s\007' "${'$'}index" "${'$'}value"
  index=$((index + 1))
done
echo "Terminal colour preset ${'$'}choice (${'$'}name) applied."
"""

        val backgroundScript = """#!/system/bin/sh
# 12Droid project, maintainer, developer, and repository information.
set -u

echo "=================================================="
echo "                 12DROID"
echo "       Android IDE and development terminal"
echo "=================================================="
echo
echo "PROJECT INFORMATION"
echo "  Product:       12Droid"
echo "  Parent project: 12"
echo "  Purpose:       Native Android IDE and development terminal"
echo "  Platform:      Android"
echo
echo "ORGANIZATION"
echo "  Company:       JTT (JUSU TECH TEAM)"
echo "  Founder:       FRANCIS JUSU"
echo "  Maintainer:    FRANCIS JUSU"
echo "  Developer:     FRANCIS JUSU"
echo "  Contact:       jusufrancis08@gmail.com"
echo
echo "GIT / SOURCE CODE"
echo "  Hosting:       GitHub"
echo "  Repository:    jusu9882-a11y/12"
echo "  URL:           https://github.com/jusu9882-a11y/12"
echo "  Source:        Open-source project repository"
echo
echo "12Droid is developed as part of the JUSU TECH TEAM (JTT) project."
echo "For source code, issues, and project updates, visit the repository above."
echo "=================================================="
""" 

        val packageInfo = context.packageManager.getPackageInfo(context.packageName, 0)
        val appVersion = packageInfo.versionName ?: "unknown"
        val appVersionCode = if (android.os.Build.VERSION.SDK_INT >= 28) {
            packageInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            packageInfo.versionCode.toLong()
        }.toString()
        val aboutScript = """#!/system/bin/sh
# 12Droid About command. Version values are supplied by the installed app.
set -u

echo "=================================================="
echo "                    12ABOUT"
echo "=================================================="
echo "12Droid - Android development environment"
echo
echo "APPLICATION"
echo "  App name:       12Droid"
echo "  Package:        ${context.packageName}"
echo "  Version:        $appVersion"
echo "  Version code:   $appVersionCode"
echo "  Android:        $(getprop ro.build.version.release 2>/dev/null || echo unknown)"
echo "  API level:      $(getprop ro.build.version.sdk 2>/dev/null || echo unknown)"
echo
echo "ORGANIZATION"
echo "  Company:        JTT (JUSU TECH TEAM)"
echo "  Founder:        FRANCIS JUSU"
echo "  Developer:      FRANCIS JUSU"
echo "  Maintainer:     FRANCIS JUSU"
echo "  Contact:        jusufrancis08@gmail.com"
echo
echo "SOURCE CODE"
echo "  Git hosting:    GitHub"
echo "  Repository:     jusu9882-a11y/12"
echo "  URL:            https://github.com/jusu9882-a11y/12"
echo
echo "BUILT-IN COMMANDS"
for command_name in 12device 12info-background colour color 12about; do
  if command -v "$command_name" >/dev/null 2>&1; then
    printf "  %-18s installed\n" "$command_name"
  else
    printf "  %-18s not found\n" "$command_name"
  fi
done
echo
echo "For source code, issue tracking, and project updates, visit:"
echo "https://github.com/jusu9882-a11y/12"
echo "=================================================="
"""
 
        fun installExecutable(name: String, contents: String) {
            val file = File(bin, name)
            if (!file.exists() || file.readText() != contents) file.writeText(contents)
            check(file.setExecutable(true, true)) {
                "Could not mark the $name command executable."
            }
        }

        installExecutable("12device", deviceScript)
        installExecutable("12info-background", backgroundScript)
        installExecutable("12about", aboutScript)
        installExecutable("colour", colourScript)
        installExecutable("color", colourScript)
        return bin.absolutePath
    }
}
}background"
index=0
for value in ${'$'}palette; do
  printf '\033]4;%s;%s\007' "${'$'}index" "${'$'}value"
  index=$((index + 1))
done
echo "Terminal colour preset ${'$'}choice (${'$'}name) applied."
"""

        val backgroundScript = """#!/system/bin/sh
# 12Droid project, maintainer, developer, and repository information.
set -u

echo "=================================================="
echo "                 12DROID"
echo "       Android IDE and development terminal"
echo "=================================================="
echo
echo "PROJECT INFORMATION"
echo "  Product:       12Droid"
echo "  Parent project: 12"
echo "  Purpose:       Native Android IDE and development terminal"
echo "  Platform:      Android"
echo
echo "ORGANIZATION"
echo "  Company:       JTT (JUSU TECH TEAM)"
echo "  Founder:       FRANCIS JUSU"
echo "  Maintainer:    FRANCIS JUSU"
echo "  Developer:     FRANCIS JUSU"
echo "  Contact:       jusufrancis08@gmail.com"
echo
echo "GIT / SOURCE CODE"
echo "  Hosting:       GitHub"
echo "  Repository:    jusu9882-a11y/12"
echo "  URL:           https://github.com/jusu9882-a11y/12"
echo "  Source:        Open-source project repository"
echo
echo "12Droid is developed as part of the JUSU TECH TEAM (JTT) project."
echo "For source code, issues, and project updates, visit the repository above."
echo "=================================================="
""" 

        val packageInfo = context.packageManager.getPackageInfo(context.packageName, 0)
        val appVersion = packageInfo.versionName ?: "unknown"
        val appVersionCode = if (android.os.Build.VERSION.SDK_INT >= 28) {
            packageInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            packageInfo.versionCode.toLong()
        }.toString()
        val aboutScript = """#!/system/bin/sh
# 12Droid About command. Version values are supplied by the installed app.
set -u

echo "=================================================="
echo "                    12ABOUT"
echo "=================================================="
echo "12Droid - Android development environment"
echo
echo "APPLICATION"
echo "  App name:       12Droid"
echo "  Package:        ${context.packageName}"
echo "  Version:        $appVersion"
echo "  Version code:   $appVersionCode"
echo "  Android:        $(getprop ro.build.version.release 2>/dev/null || echo unknown)"
echo "  API level:      $(getprop ro.build.version.sdk 2>/dev/null || echo unknown)"
echo
echo "ORGANIZATION"
echo "  Company:        JTT (JUSU TECH TEAM)"
echo "  Founder:        FRANCIS JUSU"
echo "  Developer:      FRANCIS JUSU"
echo "  Maintainer:     FRANCIS JUSU"
echo "  Contact:        jusufrancis08@gmail.com"
echo
echo "SOURCE CODE"
echo "  Git hosting:    GitHub"
echo "  Repository:     jusu9882-a11y/12"
echo "  URL:            https://github.com/jusu9882-a11y/12"
echo
echo "BUILT-IN COMMANDS"
for command_name in 12device 12info-background colour color 12about; do
  if command -v "$command_name" >/dev/null 2>&1; then
    printf "  %-18s installed\n" "$command_name"
  else
    printf "  %-18s not found\n" "$command_name"
  fi
done
echo
echo "For source code, issue tracking, and project updates, visit:"
echo "https://github.com/jusu9882-a11y/12"
echo "=================================================="
"""
 
        fun installExecutable(name: String, contents: String) {
            val file = File(bin, name)
            if (!file.exists() || file.readText() != contents) file.writeText(contents)
            check(file.setExecutable(true, true)) {
                "Could not mark the $name command executable."
            }
        }

        installExecutable("12device", deviceScript)
        installExecutable("12info-background", backgroundScript)
        installExecutable("12about", aboutScript)
        installExecutable("colour", colourScript)
        installExecutable("color", colourScript)
        return bin.absolutePath
    }
}
}foreground" "$background"
index=0
for value in ${'$'}palette; do
  printf '\033]4;%s;%s\007' "${'$'}index" "${'$'}value"
  index=$((index + 1))
done
echo "Terminal colour preset ${'$'}choice (${'$'}name) applied."
"""

        val backgroundScript = """#!/system/bin/sh
# 12Droid project, maintainer, developer, and repository information.
set -u

echo "=================================================="
echo "                 12DROID"
echo "       Android IDE and development terminal"
echo "=================================================="
echo
echo "PROJECT INFORMATION"
echo "  Product:       12Droid"
echo "  Parent project: 12"
echo "  Purpose:       Native Android IDE and development terminal"
echo "  Platform:      Android"
echo
echo "ORGANIZATION"
echo "  Company:       JTT (JUSU TECH TEAM)"
echo "  Founder:       FRANCIS JUSU"
echo "  Maintainer:    FRANCIS JUSU"
echo "  Developer:     FRANCIS JUSU"
echo "  Contact:       jusufrancis08@gmail.com"
echo
echo "GIT / SOURCE CODE"
echo "  Hosting:       GitHub"
echo "  Repository:    jusu9882-a11y/12"
echo "  URL:           https://github.com/jusu9882-a11y/12"
echo "  Source:        Open-source project repository"
echo
echo "12Droid is developed as part of the JUSU TECH TEAM (JTT) project."
echo "For source code, issues, and project updates, visit the repository above."
echo "=================================================="
""" 

        val packageInfo = context.packageManager.getPackageInfo(context.packageName, 0)
        val appVersion = packageInfo.versionName ?: "unknown"
        val appVersionCode = if (android.os.Build.VERSION.SDK_INT >= 28) {
            packageInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            packageInfo.versionCode.toLong()
        }.toString()
        val aboutScript = """#!/system/bin/sh
# 12Droid About command. Version values are supplied by the installed app.
set -u

echo "=================================================="
echo "                    12ABOUT"
echo "=================================================="
echo "12Droid - Android development environment"
echo
echo "APPLICATION"
echo "  App name:       12Droid"
echo "  Package:        ${context.packageName}"
echo "  Version:        $appVersion"
echo "  Version code:   $appVersionCode"
echo "  Android:        $(getprop ro.build.version.release 2>/dev/null || echo unknown)"
echo "  API level:      $(getprop ro.build.version.sdk 2>/dev/null || echo unknown)"
echo
echo "ORGANIZATION"
echo "  Company:        JTT (JUSU TECH TEAM)"
echo "  Founder:        FRANCIS JUSU"
echo "  Developer:      FRANCIS JUSU"
echo "  Maintainer:     FRANCIS JUSU"
echo "  Contact:        jusufrancis08@gmail.com"
echo
echo "SOURCE CODE"
echo "  Git hosting:    GitHub"
echo "  Repository:     jusu9882-a11y/12"
echo "  URL:            https://github.com/jusu9882-a11y/12"
echo
echo "BUILT-IN COMMANDS"
for command_name in 12device 12info-background colour color 12about; do
  if command -v "$command_name" >/dev/null 2>&1; then
    printf "  %-18s installed\n" "$command_name"
  else
    printf "  %-18s not found\n" "$command_name"
  fi
done
echo
echo "For source code, issue tracking, and project updates, visit:"
echo "https://github.com/jusu9882-a11y/12"
echo "=================================================="
"""
 
        fun installExecutable(name: String, contents: String) {
            val file = File(bin, name)
            if (!file.exists() || file.readText() != contents) file.writeText(contents)
            check(file.setExecutable(true, true)) {
                "Could not mark the $name command executable."
            }
        }

        installExecutable("12device", deviceScript)
        installExecutable("12info-background", backgroundScript)
        installExecutable("12about", aboutScript)
        installExecutable("colour", colourScript)
        installExecutable("color", colourScript)
        return bin.absolutePath
    }
}
}palette; do
  printf '\033]4;%s;%s\007' "${'$'}index" "${'$'}value"
  index=$((index + 1))
done
echo "Terminal colour preset ${'$'}choice (${'$'}name) applied."
"""

        val backgroundScript = """#!/system/bin/sh
# 12Droid project, maintainer, developer, and repository information.
set -u

echo "=================================================="
echo "                 12DROID"
echo "       Android IDE and development terminal"
echo "=================================================="
echo
echo "PROJECT INFORMATION"
echo "  Product:       12Droid"
echo "  Parent project: 12"
echo "  Purpose:       Native Android IDE and development terminal"
echo "  Platform:      Android"
echo
echo "ORGANIZATION"
echo "  Company:       JTT (JUSU TECH TEAM)"
echo "  Founder:       FRANCIS JUSU"
echo "  Maintainer:    FRANCIS JUSU"
echo "  Developer:     FRANCIS JUSU"
echo "  Contact:       jusufrancis08@gmail.com"
echo
echo "GIT / SOURCE CODE"
echo "  Hosting:       GitHub"
echo "  Repository:    jusu9882-a11y/12"
echo "  URL:           https://github.com/jusu9882-a11y/12"
echo "  Source:        Open-source project repository"
echo
echo "12Droid is developed as part of the JUSU TECH TEAM (JTT) project."
echo "For source code, issues, and project updates, visit the repository above."
echo "=================================================="
""" 

        val packageInfo = context.packageManager.getPackageInfo(context.packageName, 0)
        val appVersion = packageInfo.versionName ?: "unknown"
        val appVersionCode = if (android.os.Build.VERSION.SDK_INT >= 28) {
            packageInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            packageInfo.versionCode.toLong()
        }.toString()
        val aboutScript = """#!/system/bin/sh
# 12Droid About command. Version values are supplied by the installed app.
set -u

echo "=================================================="
echo "                    12ABOUT"
echo "=================================================="
echo "12Droid - Android development environment"
echo
echo "APPLICATION"
echo "  App name:       12Droid"
echo "  Package:        ${context.packageName}"
echo "  Version:        $appVersion"
echo "  Version code:   $appVersionCode"
echo "  Android:        $(getprop ro.build.version.release 2>/dev/null || echo unknown)"
echo "  API level:      $(getprop ro.build.version.sdk 2>/dev/null || echo unknown)"
echo
echo "ORGANIZATION"
echo "  Company:        JTT (JUSU TECH TEAM)"
echo "  Founder:        FRANCIS JUSU"
echo "  Developer:      FRANCIS JUSU"
echo "  Maintainer:     FRANCIS JUSU"
echo "  Contact:        jusufrancis08@gmail.com"
echo
echo "SOURCE CODE"
echo "  Git hosting:    GitHub"
echo "  Repository:     jusu9882-a11y/12"
echo "  URL:            https://github.com/jusu9882-a11y/12"
echo
echo "BUILT-IN COMMANDS"
for command_name in 12device 12info-background colour color 12about; do
  if command -v "$command_name" >/dev/null 2>&1; then
    printf "  %-18s installed\n" "$command_name"
  else
    printf "  %-18s not found\n" "$command_name"
  fi
done
echo
echo "For source code, issue tracking, and project updates, visit:"
echo "https://github.com/jusu9882-a11y/12"
echo "=================================================="
"""
 
        fun installExecutable(name: String, contents: String) {
            val file = File(bin, name)
            if (!file.exists() || file.readText() != contents) file.writeText(contents)
            check(file.setExecutable(true, true)) {
                "Could not mark the $name command executable."
            }
        }

        installExecutable("12device", deviceScript)
        installExecutable("12info-background", backgroundScript)
        installExecutable("12about", aboutScript)
        installExecutable("colour", colourScript)
        installExecutable("color", colourScript)
        return bin.absolutePath
    }
}
}foreground" "$background"
index=0
for value in ${'$'}palette; do
  printf '\033]4;%s;%s\007' "${'$'}index" "${'$'}value"
  index=$((index + 1))
done
echo "Terminal colour preset ${'$'}choice (${'$'}name) applied."
"""

        val backgroundScript = """#!/system/bin/sh
# 12Droid project, maintainer, developer, and repository information.
set -u

echo "=================================================="
echo "                 12DROID"
echo "       Android IDE and development terminal"
echo "=================================================="
echo
echo "PROJECT INFORMATION"
echo "  Product:       12Droid"
echo "  Parent project: 12"
echo "  Purpose:       Native Android IDE and development terminal"
echo "  Platform:      Android"
echo
echo "ORGANIZATION"
echo "  Company:       JTT (JUSU TECH TEAM)"
echo "  Founder:       FRANCIS JUSU"
echo "  Maintainer:    FRANCIS JUSU"
echo "  Developer:     FRANCIS JUSU"
echo "  Contact:       jusufrancis08@gmail.com"
echo
echo "GIT / SOURCE CODE"
echo "  Hosting:       GitHub"
echo "  Repository:    jusu9882-a11y/12"
echo "  URL:           https://github.com/jusu9882-a11y/12"
echo "  Source:        Open-source project repository"
echo
echo "12Droid is developed as part of the JUSU TECH TEAM (JTT) project."
echo "For source code, issues, and project updates, visit the repository above."
echo "=================================================="
""" 

        val packageInfo = context.packageManager.getPackageInfo(context.packageName, 0)
        val appVersion = packageInfo.versionName ?: "unknown"
        val appVersionCode = if (android.os.Build.VERSION.SDK_INT >= 28) {
            packageInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            packageInfo.versionCode.toLong()
        }.toString()
        val aboutScript = """#!/system/bin/sh
# 12Droid About command. Version values are supplied by the installed app.
set -u

echo "=================================================="
echo "                    12ABOUT"
echo "=================================================="
echo "12Droid - Android development environment"
echo
echo "APPLICATION"
echo "  App name:       12Droid"
echo "  Package:        ${context.packageName}"
echo "  Version:        $appVersion"
echo "  Version code:   $appVersionCode"
echo "  Android:        $(getprop ro.build.version.release 2>/dev/null || echo unknown)"
echo "  API level:      $(getprop ro.build.version.sdk 2>/dev/null || echo unknown)"
echo
echo "ORGANIZATION"
echo "  Company:        JTT (JUSU TECH TEAM)"
echo "  Founder:        FRANCIS JUSU"
echo "  Developer:      FRANCIS JUSU"
echo "  Maintainer:     FRANCIS JUSU"
echo "  Contact:        jusufrancis08@gmail.com"
echo
echo "SOURCE CODE"
echo "  Git hosting:    GitHub"
echo "  Repository:     jusu9882-a11y/12"
echo "  URL:            https://github.com/jusu9882-a11y/12"
echo
echo "BUILT-IN COMMANDS"
for command_name in 12device 12info-background colour color 12about; do
  if command -v "$command_name" >/dev/null 2>&1; then
    printf "  %-18s installed\n" "$command_name"
  else
    printf "  %-18s not found\n" "$command_name"
  fi
done
echo
echo "For source code, issue tracking, and project updates, visit:"
echo "https://github.com/jusu9882-a11y/12"
echo "=================================================="
"""
 
        fun installExecutable(name: String, contents: String) {
            val file = File(bin, name)
            if (!file.exists() || file.readText() != contents) file.writeText(contents)
            check(file.setExecutable(true, true)) {
                "Could not mark the $name command executable."
            }
        }

        installExecutable("12device", deviceScript)
        installExecutable("12info-background", backgroundScript)
        installExecutable("12about", aboutScript)
        installExecutable("colour", colourScript)
        installExecutable("color", colourScript)
        return bin.absolutePath
    }
}
}background"
index=0
for value in ${'$'}palette; do
  printf '\033]4;%s;%s\007' "${'$'}index" "${'$'}value"
  index=$((index + 1))
done
echo "Terminal colour preset ${'$'}choice (${'$'}name) applied."
"""

        val backgroundScript = """#!/system/bin/sh
# 12Droid project, maintainer, developer, and repository information.
set -u

echo "=================================================="
echo "                 12DROID"
echo "       Android IDE and development terminal"
echo "=================================================="
echo
echo "PROJECT INFORMATION"
echo "  Product:       12Droid"
echo "  Parent project: 12"
echo "  Purpose:       Native Android IDE and development terminal"
echo "  Platform:      Android"
echo
echo "ORGANIZATION"
echo "  Company:       JTT (JUSU TECH TEAM)"
echo "  Founder:       FRANCIS JUSU"
echo "  Maintainer:    FRANCIS JUSU"
echo "  Developer:     FRANCIS JUSU"
echo "  Contact:       jusufrancis08@gmail.com"
echo
echo "GIT / SOURCE CODE"
echo "  Hosting:       GitHub"
echo "  Repository:    jusu9882-a11y/12"
echo "  URL:           https://github.com/jusu9882-a11y/12"
echo "  Source:        Open-source project repository"
echo
echo "12Droid is developed as part of the JUSU TECH TEAM (JTT) project."
echo "For source code, issues, and project updates, visit the repository above."
echo "=================================================="
""" 

        val packageInfo = context.packageManager.getPackageInfo(context.packageName, 0)
        val appVersion = packageInfo.versionName ?: "unknown"
        val appVersionCode = if (android.os.Build.VERSION.SDK_INT >= 28) {
            packageInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            packageInfo.versionCode.toLong()
        }.toString()
        val aboutScript = """#!/system/bin/sh
# 12Droid About command. Version values are supplied by the installed app.
set -u

echo "=================================================="
echo "                    12ABOUT"
echo "=================================================="
echo "12Droid - Android development environment"
echo
echo "APPLICATION"
echo "  App name:       12Droid"
echo "  Package:        ${context.packageName}"
echo "  Version:        $appVersion"
echo "  Version code:   $appVersionCode"
echo "  Android:        $(getprop ro.build.version.release 2>/dev/null || echo unknown)"
echo "  API level:      $(getprop ro.build.version.sdk 2>/dev/null || echo unknown)"
echo
echo "ORGANIZATION"
echo "  Company:        JTT (JUSU TECH TEAM)"
echo "  Founder:        FRANCIS JUSU"
echo "  Developer:      FRANCIS JUSU"
echo "  Maintainer:     FRANCIS JUSU"
echo "  Contact:        jusufrancis08@gmail.com"
echo
echo "SOURCE CODE"
echo "  Git hosting:    GitHub"
echo "  Repository:     jusu9882-a11y/12"
echo "  URL:            https://github.com/jusu9882-a11y/12"
echo
echo "BUILT-IN COMMANDS"
for command_name in 12device 12info-background colour color 12about; do
  if command -v "$command_name" >/dev/null 2>&1; then
    printf "  %-18s installed\n" "$command_name"
  else
    printf "  %-18s not found\n" "$command_name"
  fi
done
echo
echo "For source code, issue tracking, and project updates, visit:"
echo "https://github.com/jusu9882-a11y/12"
echo "=================================================="
"""
 
        fun installExecutable(name: String, contents: String) {
            val file = File(bin, name)
            if (!file.exists() || file.readText() != contents) file.writeText(contents)
            check(file.setExecutable(true, true)) {
                "Could not mark the $name command executable."
            }
        }

        installExecutable("12device", deviceScript)
        installExecutable("12info-background", backgroundScript)
        installExecutable("12about", aboutScript)
        installExecutable("colour", colourScript)
        installExecutable("color", colourScript)
        return bin.absolutePath
    }
}
}foreground" "$background"
index=0
for value in ${'$'}palette; do
  printf '\033]4;%s;%s\007' "${'$'}index" "${'$'}value"
  index=$((index + 1))
done
echo "Terminal colour preset ${'$'}choice (${'$'}name) applied."
"""

        val backgroundScript = """#!/system/bin/sh
# 12Droid project, maintainer, developer, and repository information.
set -u

echo "=================================================="
echo "                 12DROID"
echo "       Android IDE and development terminal"
echo "=================================================="
echo
echo "PROJECT INFORMATION"
echo "  Product:       12Droid"
echo "  Parent project: 12"
echo "  Purpose:       Native Android IDE and development terminal"
echo "  Platform:      Android"
echo
echo "ORGANIZATION"
echo "  Company:       JTT (JUSU TECH TEAM)"
echo "  Founder:       FRANCIS JUSU"
echo "  Maintainer:    FRANCIS JUSU"
echo "  Developer:     FRANCIS JUSU"
echo "  Contact:       jusufrancis08@gmail.com"
echo
echo "GIT / SOURCE CODE"
echo "  Hosting:       GitHub"
echo "  Repository:    jusu9882-a11y/12"
echo "  URL:           https://github.com/jusu9882-a11y/12"
echo "  Source:        Open-source project repository"
echo
echo "12Droid is developed as part of the JUSU TECH TEAM (JTT) project."
echo "For source code, issues, and project updates, visit the repository above."
echo "=================================================="
""" 

        val packageInfo = context.packageManager.getPackageInfo(context.packageName, 0)
        val appVersion = packageInfo.versionName ?: "unknown"
        val appVersionCode = if (android.os.Build.VERSION.SDK_INT >= 28) {
            packageInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            packageInfo.versionCode.toLong()
        }.toString()
        val aboutScript = """#!/system/bin/sh
# 12Droid About command. Version values are supplied by the installed app.
set -u

echo "=================================================="
echo "                    12ABOUT"
echo "=================================================="
echo "12Droid - Android development environment"
echo
echo "APPLICATION"
echo "  App name:       12Droid"
echo "  Package:        ${context.packageName}"
echo "  Version:        $appVersion"
echo "  Version code:   $appVersionCode"
echo "  Android:        $(getprop ro.build.version.release 2>/dev/null || echo unknown)"
echo "  API level:      $(getprop ro.build.version.sdk 2>/dev/null || echo unknown)"
echo
echo "ORGANIZATION"
echo "  Company:        JTT (JUSU TECH TEAM)"
echo "  Founder:        FRANCIS JUSU"
echo "  Developer:      FRANCIS JUSU"
echo "  Maintainer:     FRANCIS JUSU"
echo "  Contact:        jusufrancis08@gmail.com"
echo
echo "SOURCE CODE"
echo "  Git hosting:    GitHub"
echo "  Repository:     jusu9882-a11y/12"
echo "  URL:            https://github.com/jusu9882-a11y/12"
echo
echo "BUILT-IN COMMANDS"
for command_name in 12device 12info-background colour color 12about; do
  if command -v "$command_name" >/dev/null 2>&1; then
    printf "  %-18s installed\n" "$command_name"
  else
    printf "  %-18s not found\n" "$command_name"
  fi
done
echo
echo "For source code, issue tracking, and project updates, visit:"
echo "https://github.com/jusu9882-a11y/12"
echo "=================================================="
"""
 
        fun installExecutable(name: String, contents: String) {
            val file = File(bin, name)
            if (!file.exists() || file.readText() != contents) file.writeText(contents)
            check(file.setExecutable(true, true)) {
                "Could not mark the $name command executable."
            }
        }

        installExecutable("12device", deviceScript)
        installExecutable("12info-background", backgroundScript)
        installExecutable("12about", aboutScript)
        installExecutable("colour", colourScript)
        installExecutable("color", colourScript)
        return bin.absolutePath
    }
}
}choice (${' applied."
"""

        val backgroundScript = """#!/system/bin/sh
# 12Droid project, maintainer, developer, and repository information.
set -u

echo "=================================================="
echo "                 12DROID"
echo "       Android IDE and development terminal"
echo "=================================================="
echo
echo "PROJECT INFORMATION"
echo "  Product:       12Droid"
echo "  Parent project: 12"
echo "  Purpose:       Native Android IDE and development terminal"
echo "  Platform:      Android"
echo
echo "ORGANIZATION"
echo "  Company:       JTT (JUSU TECH TEAM)"
echo "  Founder:       FRANCIS JUSU"
echo "  Maintainer:    FRANCIS JUSU"
echo "  Developer:     FRANCIS JUSU"
echo "  Contact:       jusufrancis08@gmail.com"
echo
echo "GIT / SOURCE CODE"
echo "  Hosting:       GitHub"
echo "  Repository:    jusu9882-a11y/12"
echo "  URL:           https://github.com/jusu9882-a11y/12"
echo "  Source:        Open-source project repository"
echo
echo "12Droid is developed as part of the JUSU TECH TEAM (JTT) project."
echo "For source code, issues, and project updates, visit the repository above."
echo "=================================================="
""" 

        val packageInfo = context.packageManager.getPackageInfo(context.packageName, 0)
        val appVersion = packageInfo.versionName ?: "unknown"
        val appVersionCode = if (android.os.Build.VERSION.SDK_INT >= 28) {
            packageInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            packageInfo.versionCode.toLong()
        }.toString()
        val aboutScript = """#!/system/bin/sh
# 12Droid About command. Version values are supplied by the installed app.
set -u

echo "=================================================="
echo "                    12ABOUT"
echo "=================================================="
echo "12Droid - Android development environment"
echo
echo "APPLICATION"
echo "  App name:       12Droid"
echo "  Package:        ${context.packageName}"
echo "  Version:        $appVersion"
echo "  Version code:   $appVersionCode"
echo "  Android:        $(getprop ro.build.version.release 2>/dev/null || echo unknown)"
echo "  API level:      $(getprop ro.build.version.sdk 2>/dev/null || echo unknown)"
echo
echo "ORGANIZATION"
echo "  Company:        JTT (JUSU TECH TEAM)"
echo "  Founder:        FRANCIS JUSU"
echo "  Developer:      FRANCIS JUSU"
echo "  Maintainer:     FRANCIS JUSU"
echo "  Contact:        jusufrancis08@gmail.com"
echo
echo "SOURCE CODE"
echo "  Git hosting:    GitHub"
echo "  Repository:     jusu9882-a11y/12"
echo "  URL:            https://github.com/jusu9882-a11y/12"
echo
echo "BUILT-IN COMMANDS"
for command_name in 12device 12info-background colour color 12about; do
  if command -v "$command_name" >/dev/null 2>&1; then
    printf "  %-18s installed\n" "$command_name"
  else
    printf "  %-18s not found\n" "$command_name"
  fi
done
echo
echo "For source code, issue tracking, and project updates, visit:"
echo "https://github.com/jusu9882-a11y/12"
echo "=================================================="
"""
 
        fun installExecutable(name: String, contents: String) {
            val file = File(bin, name)
            if (!file.exists() || file.readText() != contents) file.writeText(contents)
            check(file.setExecutable(true, true)) {
                "Could not mark the $name command executable."
            }
        }

        installExecutable("12device", deviceScript)
        installExecutable("12info-background", backgroundScript)
        installExecutable("12about", aboutScript)
        installExecutable("colour", colourScript)
        installExecutable("color", colourScript)
        return bin.absolutePath
    }
}
}foreground" "$background"
index=0
for value in ${'$'}palette; do
  printf '\033]4;%s;%s\007' "${'$'}index" "${'$'}value"
  index=$((index + 1))
done
echo "Terminal colour preset ${'$'}choice (${'$'}name) applied."
"""

        val backgroundScript = """#!/system/bin/sh
# 12Droid project, maintainer, developer, and repository information.
set -u

echo "=================================================="
echo "                 12DROID"
echo "       Android IDE and development terminal"
echo "=================================================="
echo
echo "PROJECT INFORMATION"
echo "  Product:       12Droid"
echo "  Parent project: 12"
echo "  Purpose:       Native Android IDE and development terminal"
echo "  Platform:      Android"
echo
echo "ORGANIZATION"
echo "  Company:       JTT (JUSU TECH TEAM)"
echo "  Founder:       FRANCIS JUSU"
echo "  Maintainer:    FRANCIS JUSU"
echo "  Developer:     FRANCIS JUSU"
echo "  Contact:       jusufrancis08@gmail.com"
echo
echo "GIT / SOURCE CODE"
echo "  Hosting:       GitHub"
echo "  Repository:    jusu9882-a11y/12"
echo "  URL:           https://github.com/jusu9882-a11y/12"
echo "  Source:        Open-source project repository"
echo
echo "12Droid is developed as part of the JUSU TECH TEAM (JTT) project."
echo "For source code, issues, and project updates, visit the repository above."
echo "=================================================="
""" 

        val packageInfo = context.packageManager.getPackageInfo(context.packageName, 0)
        val appVersion = packageInfo.versionName ?: "unknown"
        val appVersionCode = if (android.os.Build.VERSION.SDK_INT >= 28) {
            packageInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            packageInfo.versionCode.toLong()
        }.toString()
        val aboutScript = """#!/system/bin/sh
# 12Droid About command. Version values are supplied by the installed app.
set -u

echo "=================================================="
echo "                    12ABOUT"
echo "=================================================="
echo "12Droid - Android development environment"
echo
echo "APPLICATION"
echo "  App name:       12Droid"
echo "  Package:        ${context.packageName}"
echo "  Version:        $appVersion"
echo "  Version code:   $appVersionCode"
echo "  Android:        $(getprop ro.build.version.release 2>/dev/null || echo unknown)"
echo "  API level:      $(getprop ro.build.version.sdk 2>/dev/null || echo unknown)"
echo
echo "ORGANIZATION"
echo "  Company:        JTT (JUSU TECH TEAM)"
echo "  Founder:        FRANCIS JUSU"
echo "  Developer:      FRANCIS JUSU"
echo "  Maintainer:     FRANCIS JUSU"
echo "  Contact:        jusufrancis08@gmail.com"
echo
echo "SOURCE CODE"
echo "  Git hosting:    GitHub"
echo "  Repository:     jusu9882-a11y/12"
echo "  URL:            https://github.com/jusu9882-a11y/12"
echo
echo "BUILT-IN COMMANDS"
for command_name in 12device 12info-background colour color 12about; do
  if command -v "$command_name" >/dev/null 2>&1; then
    printf "  %-18s installed\n" "$command_name"
  else
    printf "  %-18s not found\n" "$command_name"
  fi
done
echo
echo "For source code, issue tracking, and project updates, visit:"
echo "https://github.com/jusu9882-a11y/12"
echo "=================================================="
"""
 
        fun installExecutable(name: String, contents: String) {
            val file = File(bin, name)
            if (!file.exists() || file.readText() != contents) file.writeText(contents)
            check(file.setExecutable(true, true)) {
                "Could not mark the $name command executable."
            }
        }

        installExecutable("12device", deviceScript)
        installExecutable("12info-background", backgroundScript)
        installExecutable("12about", aboutScript)
        installExecutable("colour", colourScript)
        installExecutable("color", colourScript)
        return bin.absolutePath
    }
}
}background"
index=0
for value in ${'$'}palette; do
  printf '\033]4;%s;%s\007' "${'$'}index" "${'$'}value"
  index=$((index + 1))
done
echo "Terminal colour preset ${'$'}choice (${'$'}name) applied."
"""

        val backgroundScript = """#!/system/bin/sh
# 12Droid project, maintainer, developer, and repository information.
set -u

echo "=================================================="
echo "                 12DROID"
echo "       Android IDE and development terminal"
echo "=================================================="
echo
echo "PROJECT INFORMATION"
echo "  Product:       12Droid"
echo "  Parent project: 12"
echo "  Purpose:       Native Android IDE and development terminal"
echo "  Platform:      Android"
echo
echo "ORGANIZATION"
echo "  Company:       JTT (JUSU TECH TEAM)"
echo "  Founder:       FRANCIS JUSU"
echo "  Maintainer:    FRANCIS JUSU"
echo "  Developer:     FRANCIS JUSU"
echo "  Contact:       jusufrancis08@gmail.com"
echo
echo "GIT / SOURCE CODE"
echo "  Hosting:       GitHub"
echo "  Repository:    jusu9882-a11y/12"
echo "  URL:           https://github.com/jusu9882-a11y/12"
echo "  Source:        Open-source project repository"
echo
echo "12Droid is developed as part of the JUSU TECH TEAM (JTT) project."
echo "For source code, issues, and project updates, visit the repository above."
echo "=================================================="
""" 

        val packageInfo = context.packageManager.getPackageInfo(context.packageName, 0)
        val appVersion = packageInfo.versionName ?: "unknown"
        val appVersionCode = if (android.os.Build.VERSION.SDK_INT >= 28) {
            packageInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            packageInfo.versionCode.toLong()
        }.toString()
        val aboutScript = """#!/system/bin/sh
# 12Droid About command. Version values are supplied by the installed app.
set -u

echo "=================================================="
echo "                    12ABOUT"
echo "=================================================="
echo "12Droid - Android development environment"
echo
echo "APPLICATION"
echo "  App name:       12Droid"
echo "  Package:        ${context.packageName}"
echo "  Version:        $appVersion"
echo "  Version code:   $appVersionCode"
echo "  Android:        $(getprop ro.build.version.release 2>/dev/null || echo unknown)"
echo "  API level:      $(getprop ro.build.version.sdk 2>/dev/null || echo unknown)"
echo
echo "ORGANIZATION"
echo "  Company:        JTT (JUSU TECH TEAM)"
echo "  Founder:        FRANCIS JUSU"
echo "  Developer:      FRANCIS JUSU"
echo "  Maintainer:     FRANCIS JUSU"
echo "  Contact:        jusufrancis08@gmail.com"
echo
echo "SOURCE CODE"
echo "  Git hosting:    GitHub"
echo "  Repository:     jusu9882-a11y/12"
echo "  URL:            https://github.com/jusu9882-a11y/12"
echo
echo "BUILT-IN COMMANDS"
for command_name in 12device 12info-background colour color 12about; do
  if command -v "$command_name" >/dev/null 2>&1; then
    printf "  %-18s installed\n" "$command_name"
  else
    printf "  %-18s not found\n" "$command_name"
  fi
done
echo
echo "For source code, issue tracking, and project updates, visit:"
echo "https://github.com/jusu9882-a11y/12"
echo "=================================================="
"""
 
        fun installExecutable(name: String, contents: String) {
            val file = File(bin, name)
            if (!file.exists() || file.readText() != contents) file.writeText(contents)
            check(file.setExecutable(true, true)) {
                "Could not mark the $name command executable."
            }
        }

        installExecutable("12device", deviceScript)
        installExecutable("12info-background", backgroundScript)
        installExecutable("12about", aboutScript)
        installExecutable("colour", colourScript)
        installExecutable("color", colourScript)
        return bin.absolutePath
    }
}
}foreground" "$background"
index=0
for value in ${'$'}palette; do
  printf '\033]4;%s;%s\007' "${'$'}index" "${'$'}value"
  index=$((index + 1))
done
echo "Terminal colour preset ${'$'}choice (${'$'}name) applied."
"""

        val backgroundScript = """#!/system/bin/sh
# 12Droid project, maintainer, developer, and repository information.
set -u

echo "=================================================="
echo "                 12DROID"
echo "       Android IDE and development terminal"
echo "=================================================="
echo
echo "PROJECT INFORMATION"
echo "  Product:       12Droid"
echo "  Parent project: 12"
echo "  Purpose:       Native Android IDE and development terminal"
echo "  Platform:      Android"
echo
echo "ORGANIZATION"
echo "  Company:       JTT (JUSU TECH TEAM)"
echo "  Founder:       FRANCIS JUSU"
echo "  Maintainer:    FRANCIS JUSU"
echo "  Developer:     FRANCIS JUSU"
echo "  Contact:       jusufrancis08@gmail.com"
echo
echo "GIT / SOURCE CODE"
echo "  Hosting:       GitHub"
echo "  Repository:    jusu9882-a11y/12"
echo "  URL:           https://github.com/jusu9882-a11y/12"
echo "  Source:        Open-source project repository"
echo
echo "12Droid is developed as part of the JUSU TECH TEAM (JTT) project."
echo "For source code, issues, and project updates, visit the repository above."
echo "=================================================="
""" 

        val packageInfo = context.packageManager.getPackageInfo(context.packageName, 0)
        val appVersion = packageInfo.versionName ?: "unknown"
        val appVersionCode = if (android.os.Build.VERSION.SDK_INT >= 28) {
            packageInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            packageInfo.versionCode.toLong()
        }.toString()
        val aboutScript = """#!/system/bin/sh
# 12Droid About command. Version values are supplied by the installed app.
set -u

echo "=================================================="
echo "                    12ABOUT"
echo "=================================================="
echo "12Droid - Android development environment"
echo
echo "APPLICATION"
echo "  App name:       12Droid"
echo "  Package:        ${context.packageName}"
echo "  Version:        $appVersion"
echo "  Version code:   $appVersionCode"
echo "  Android:        $(getprop ro.build.version.release 2>/dev/null || echo unknown)"
echo "  API level:      $(getprop ro.build.version.sdk 2>/dev/null || echo unknown)"
echo
echo "ORGANIZATION"
echo "  Company:        JTT (JUSU TECH TEAM)"
echo "  Founder:        FRANCIS JUSU"
echo "  Developer:      FRANCIS JUSU"
echo "  Maintainer:     FRANCIS JUSU"
echo "  Contact:        jusufrancis08@gmail.com"
echo
echo "SOURCE CODE"
echo "  Git hosting:    GitHub"
echo "  Repository:     jusu9882-a11y/12"
echo "  URL:            https://github.com/jusu9882-a11y/12"
echo
echo "BUILT-IN COMMANDS"
for command_name in 12device 12info-background colour color 12about; do
  if command -v "$command_name" >/dev/null 2>&1; then
    printf "  %-18s installed\n" "$command_name"
  else
    printf "  %-18s not found\n" "$command_name"
  fi
done
echo
echo "For source code, issue tracking, and project updates, visit:"
echo "https://github.com/jusu9882-a11y/12"
echo "=================================================="
"""
 
        fun installExecutable(name: String, contents: String) {
            val file = File(bin, name)
            if (!file.exists() || file.readText() != contents) file.writeText(contents)
            check(file.setExecutable(true, true)) {
                "Could not mark the $name command executable."
            }
        }

        installExecutable("12device", deviceScript)
        installExecutable("12info-background", backgroundScript)
        installExecutable("12about", aboutScript)
        installExecutable("colour", colourScript)
        installExecutable("color", colourScript)
        return bin.absolutePath
    }
}
}palette; do
  printf '\033]4;%s;%s\007' "${'$'}index" "${'$'}value"
  index=$((index + 1))
done
echo "Terminal colour preset ${'$'}choice (${'$'}name) applied."
"""

        val backgroundScript = """#!/system/bin/sh
# 12Droid project, maintainer, developer, and repository information.
set -u

echo "=================================================="
echo "                 12DROID"
echo "       Android IDE and development terminal"
echo "=================================================="
echo
echo "PROJECT INFORMATION"
echo "  Product:       12Droid"
echo "  Parent project: 12"
echo "  Purpose:       Native Android IDE and development terminal"
echo "  Platform:      Android"
echo
echo "ORGANIZATION"
echo "  Company:       JTT (JUSU TECH TEAM)"
echo "  Founder:       FRANCIS JUSU"
echo "  Maintainer:    FRANCIS JUSU"
echo "  Developer:     FRANCIS JUSU"
echo "  Contact:       jusufrancis08@gmail.com"
echo
echo "GIT / SOURCE CODE"
echo "  Hosting:       GitHub"
echo "  Repository:    jusu9882-a11y/12"
echo "  URL:           https://github.com/jusu9882-a11y/12"
echo "  Source:        Open-source project repository"
echo
echo "12Droid is developed as part of the JUSU TECH TEAM (JTT) project."
echo "For source code, issues, and project updates, visit the repository above."
echo "=================================================="
""" 

        val packageInfo = context.packageManager.getPackageInfo(context.packageName, 0)
        val appVersion = packageInfo.versionName ?: "unknown"
        val appVersionCode = if (android.os.Build.VERSION.SDK_INT >= 28) {
            packageInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            packageInfo.versionCode.toLong()
        }.toString()
        val aboutScript = """#!/system/bin/sh
# 12Droid About command. Version values are supplied by the installed app.
set -u

echo "=================================================="
echo "                    12ABOUT"
echo "=================================================="
echo "12Droid - Android development environment"
echo
echo "APPLICATION"
echo "  App name:       12Droid"
echo "  Package:        ${context.packageName}"
echo "  Version:        $appVersion"
echo "  Version code:   $appVersionCode"
echo "  Android:        $(getprop ro.build.version.release 2>/dev/null || echo unknown)"
echo "  API level:      $(getprop ro.build.version.sdk 2>/dev/null || echo unknown)"
echo
echo "ORGANIZATION"
echo "  Company:        JTT (JUSU TECH TEAM)"
echo "  Founder:        FRANCIS JUSU"
echo "  Developer:      FRANCIS JUSU"
echo "  Maintainer:     FRANCIS JUSU"
echo "  Contact:        jusufrancis08@gmail.com"
echo
echo "SOURCE CODE"
echo "  Git hosting:    GitHub"
echo "  Repository:     jusu9882-a11y/12"
echo "  URL:            https://github.com/jusu9882-a11y/12"
echo
echo "BUILT-IN COMMANDS"
for command_name in 12device 12info-background colour color 12about; do
  if command -v "$command_name" >/dev/null 2>&1; then
    printf "  %-18s installed\n" "$command_name"
  else
    printf "  %-18s not found\n" "$command_name"
  fi
done
echo
echo "For source code, issue tracking, and project updates, visit:"
echo "https://github.com/jusu9882-a11y/12"
echo "=================================================="
"""
 
        fun installExecutable(name: String, contents: String) {
            val file = File(bin, name)
            if (!file.exists() || file.readText() != contents) file.writeText(contents)
            check(file.setExecutable(true, true)) {
                "Could not mark the $name command executable."
            }
        }

        installExecutable("12device", deviceScript)
        installExecutable("12info-background", backgroundScript)
        installExecutable("12about", aboutScript)
        installExecutable("colour", colourScript)
        installExecutable("color", colourScript)
        return bin.absolutePath
    }
}
}foreground" "$background"
index=0
for value in ${'$'}palette; do
  printf '\033]4;%s;%s\007' "${'$'}index" "${'$'}value"
  index=$((index + 1))
done
echo "Terminal colour preset ${'$'}choice (${'$'}name) applied."
"""

        val backgroundScript = """#!/system/bin/sh
# 12Droid project, maintainer, developer, and repository information.
set -u

echo "=================================================="
echo "                 12DROID"
echo "       Android IDE and development terminal"
echo "=================================================="
echo
echo "PROJECT INFORMATION"
echo "  Product:       12Droid"
echo "  Parent project: 12"
echo "  Purpose:       Native Android IDE and development terminal"
echo "  Platform:      Android"
echo
echo "ORGANIZATION"
echo "  Company:       JTT (JUSU TECH TEAM)"
echo "  Founder:       FRANCIS JUSU"
echo "  Maintainer:    FRANCIS JUSU"
echo "  Developer:     FRANCIS JUSU"
echo "  Contact:       jusufrancis08@gmail.com"
echo
echo "GIT / SOURCE CODE"
echo "  Hosting:       GitHub"
echo "  Repository:    jusu9882-a11y/12"
echo "  URL:           https://github.com/jusu9882-a11y/12"
echo "  Source:        Open-source project repository"
echo
echo "12Droid is developed as part of the JUSU TECH TEAM (JTT) project."
echo "For source code, issues, and project updates, visit the repository above."
echo "=================================================="
""" 

        val packageInfo = context.packageManager.getPackageInfo(context.packageName, 0)
        val appVersion = packageInfo.versionName ?: "unknown"
        val appVersionCode = if (android.os.Build.VERSION.SDK_INT >= 28) {
            packageInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            packageInfo.versionCode.toLong()
        }.toString()
        val aboutScript = """#!/system/bin/sh
# 12Droid About command. Version values are supplied by the installed app.
set -u

echo "=================================================="
echo "                    12ABOUT"
echo "=================================================="
echo "12Droid - Android development environment"
echo
echo "APPLICATION"
echo "  App name:       12Droid"
echo "  Package:        ${context.packageName}"
echo "  Version:        $appVersion"
echo "  Version code:   $appVersionCode"
echo "  Android:        $(getprop ro.build.version.release 2>/dev/null || echo unknown)"
echo "  API level:      $(getprop ro.build.version.sdk 2>/dev/null || echo unknown)"
echo
echo "ORGANIZATION"
echo "  Company:        JTT (JUSU TECH TEAM)"
echo "  Founder:        FRANCIS JUSU"
echo "  Developer:      FRANCIS JUSU"
echo "  Maintainer:     FRANCIS JUSU"
echo "  Contact:        jusufrancis08@gmail.com"
echo
echo "SOURCE CODE"
echo "  Git hosting:    GitHub"
echo "  Repository:     jusu9882-a11y/12"
echo "  URL:            https://github.com/jusu9882-a11y/12"
echo
echo "BUILT-IN COMMANDS"
for command_name in 12device 12info-background colour color 12about; do
  if command -v "$command_name" >/dev/null 2>&1; then
    printf "  %-18s installed\n" "$command_name"
  else
    printf "  %-18s not found\n" "$command_name"
  fi
done
echo
echo "For source code, issue tracking, and project updates, visit:"
echo "https://github.com/jusu9882-a11y/12"
echo "=================================================="
"""
 
        fun installExecutable(name: String, contents: String) {
            val file = File(bin, name)
            if (!file.exists() || file.readText() != contents) file.writeText(contents)
            check(file.setExecutable(true, true)) {
                "Could not mark the $name command executable."
            }
        }

        installExecutable("12device", deviceScript)
        installExecutable("12info-background", backgroundScript)
        installExecutable("12about", aboutScript)
        installExecutable("colour", colourScript)
        installExecutable("color", colourScript)
        return bin.absolutePath
    }
}
}background"
index=0
for value in ${'$'}palette; do
  printf '\033]4;%s;%s\007' "${'$'}index" "${'$'}value"
  index=$((index + 1))
done
echo "Terminal colour preset ${'$'}choice (${'$'}name) applied."
"""

        val backgroundScript = """#!/system/bin/sh
# 12Droid project, maintainer, developer, and repository information.
set -u

echo "=================================================="
echo "                 12DROID"
echo "       Android IDE and development terminal"
echo "=================================================="
echo
echo "PROJECT INFORMATION"
echo "  Product:       12Droid"
echo "  Parent project: 12"
echo "  Purpose:       Native Android IDE and development terminal"
echo "  Platform:      Android"
echo
echo "ORGANIZATION"
echo "  Company:       JTT (JUSU TECH TEAM)"
echo "  Founder:       FRANCIS JUSU"
echo "  Maintainer:    FRANCIS JUSU"
echo "  Developer:     FRANCIS JUSU"
echo "  Contact:       jusufrancis08@gmail.com"
echo
echo "GIT / SOURCE CODE"
echo "  Hosting:       GitHub"
echo "  Repository:    jusu9882-a11y/12"
echo "  URL:           https://github.com/jusu9882-a11y/12"
echo "  Source:        Open-source project repository"
echo
echo "12Droid is developed as part of the JUSU TECH TEAM (JTT) project."
echo "For source code, issues, and project updates, visit the repository above."
echo "=================================================="
""" 

        val packageInfo = context.packageManager.getPackageInfo(context.packageName, 0)
        val appVersion = packageInfo.versionName ?: "unknown"
        val appVersionCode = if (android.os.Build.VERSION.SDK_INT >= 28) {
            packageInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            packageInfo.versionCode.toLong()
        }.toString()
        val aboutScript = """#!/system/bin/sh
# 12Droid About command. Version values are supplied by the installed app.
set -u

echo "=================================================="
echo "                    12ABOUT"
echo "=================================================="
echo "12Droid - Android development environment"
echo
echo "APPLICATION"
echo "  App name:       12Droid"
echo "  Package:        ${context.packageName}"
echo "  Version:        $appVersion"
echo "  Version code:   $appVersionCode"
echo "  Android:        $(getprop ro.build.version.release 2>/dev/null || echo unknown)"
echo "  API level:      $(getprop ro.build.version.sdk 2>/dev/null || echo unknown)"
echo
echo "ORGANIZATION"
echo "  Company:        JTT (JUSU TECH TEAM)"
echo "  Founder:        FRANCIS JUSU"
echo "  Developer:      FRANCIS JUSU"
echo "  Maintainer:     FRANCIS JUSU"
echo "  Contact:        jusufrancis08@gmail.com"
echo
echo "SOURCE CODE"
echo "  Git hosting:    GitHub"
echo "  Repository:     jusu9882-a11y/12"
echo "  URL:            https://github.com/jusu9882-a11y/12"
echo
echo "BUILT-IN COMMANDS"
for command_name in 12device 12info-background colour color 12about; do
  if command -v "$command_name" >/dev/null 2>&1; then
    printf "  %-18s installed\n" "$command_name"
  else
    printf "  %-18s not found\n" "$command_name"
  fi
done
echo
echo "For source code, issue tracking, and project updates, visit:"
echo "https://github.com/jusu9882-a11y/12"
echo "=================================================="
"""
 
        fun installExecutable(name: String, contents: String) {
            val file = File(bin, name)
            if (!file.exists() || file.readText() != contents) file.writeText(contents)
            check(file.setExecutable(true, true)) {
                "Could not mark the $name command executable."
            }
        }

        installExecutable("12device", deviceScript)
        installExecutable("12info-background", backgroundScript)
        installExecutable("12about", aboutScript)
        installExecutable("colour", colourScript)
        installExecutable("color", colourScript)
        return bin.absolutePath
    }
}
}foreground" "$background"
index=0
for value in ${'$'}palette; do
  printf '\033]4;%s;%s\007' "${'$'}index" "${'$'}value"
  index=$((index + 1))
done
echo "Terminal colour preset ${'$'}choice (${'$'}name) applied."
"""

        val backgroundScript = """#!/system/bin/sh
# 12Droid project, maintainer, developer, and repository information.
set -u

echo "=================================================="
echo "                 12DROID"
echo "       Android IDE and development terminal"
echo "=================================================="
echo
echo "PROJECT INFORMATION"
echo "  Product:       12Droid"
echo "  Parent project: 12"
echo "  Purpose:       Native Android IDE and development terminal"
echo "  Platform:      Android"
echo
echo "ORGANIZATION"
echo "  Company:       JTT (JUSU TECH TEAM)"
echo "  Founder:       FRANCIS JUSU"
echo "  Maintainer:    FRANCIS JUSU"
echo "  Developer:     FRANCIS JUSU"
echo "  Contact:       jusufrancis08@gmail.com"
echo
echo "GIT / SOURCE CODE"
echo "  Hosting:       GitHub"
echo "  Repository:    jusu9882-a11y/12"
echo "  URL:           https://github.com/jusu9882-a11y/12"
echo "  Source:        Open-source project repository"
echo
echo "12Droid is developed as part of the JUSU TECH TEAM (JTT) project."
echo "For source code, issues, and project updates, visit the repository above."
echo "=================================================="
""" 

        val packageInfo = context.packageManager.getPackageInfo(context.packageName, 0)
        val appVersion = packageInfo.versionName ?: "unknown"
        val appVersionCode = if (android.os.Build.VERSION.SDK_INT >= 28) {
            packageInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            packageInfo.versionCode.toLong()
        }.toString()
        val aboutScript = """#!/system/bin/sh
# 12Droid About command. Version values are supplied by the installed app.
set -u

echo "=================================================="
echo "                    12ABOUT"
echo "=================================================="
echo "12Droid - Android development environment"
echo
echo "APPLICATION"
echo "  App name:       12Droid"
echo "  Package:        ${context.packageName}"
echo "  Version:        $appVersion"
echo "  Version code:   $appVersionCode"
echo "  Android:        $(getprop ro.build.version.release 2>/dev/null || echo unknown)"
echo "  API level:      $(getprop ro.build.version.sdk 2>/dev/null || echo unknown)"
echo
echo "ORGANIZATION"
echo "  Company:        JTT (JUSU TECH TEAM)"
echo "  Founder:        FRANCIS JUSU"
echo "  Developer:      FRANCIS JUSU"
echo "  Maintainer:     FRANCIS JUSU"
echo "  Contact:        jusufrancis08@gmail.com"
echo
echo "SOURCE CODE"
echo "  Git hosting:    GitHub"
echo "  Repository:     jusu9882-a11y/12"
echo "  URL:            https://github.com/jusu9882-a11y/12"
echo
echo "BUILT-IN COMMANDS"
for command_name in 12device 12info-background colour color 12about; do
  if command -v "$command_name" >/dev/null 2>&1; then
    printf "  %-18s installed\n" "$command_name"
  else
    printf "  %-18s not found\n" "$command_name"
  fi
done
echo
echo "For source code, issue tracking, and project updates, visit:"
echo "https://github.com/jusu9882-a11y/12"
echo "=================================================="
"""
 
        fun installExecutable(name: String, contents: String) {
            val file = File(bin, name)
            if (!file.exists() || file.readText() != contents) file.writeText(contents)
            check(file.setExecutable(true, true)) {
                "Could not mark the $name command executable."
            }
        }

        installExecutable("12device", deviceScript)
        installExecutable("12info-background", backgroundScript)
        installExecutable("12about", aboutScript)
        installExecutable("colour", colourScript)
        installExecutable("color", colourScript)
        return bin.absolutePath
    }
}
}index" "${'
  index=$((index + 1))
done
echo "Terminal colour preset ${'$'}choice (${'$'}name) applied."
"""

        val backgroundScript = """#!/system/bin/sh
# 12Droid project, maintainer, developer, and repository information.
set -u

echo "=================================================="
echo "                 12DROID"
echo "       Android IDE and development terminal"
echo "=================================================="
echo
echo "PROJECT INFORMATION"
echo "  Product:       12Droid"
echo "  Parent project: 12"
echo "  Purpose:       Native Android IDE and development terminal"
echo "  Platform:      Android"
echo
echo "ORGANIZATION"
echo "  Company:       JTT (JUSU TECH TEAM)"
echo "  Founder:       FRANCIS JUSU"
echo "  Maintainer:    FRANCIS JUSU"
echo "  Developer:     FRANCIS JUSU"
echo "  Contact:       jusufrancis08@gmail.com"
echo
echo "GIT / SOURCE CODE"
echo "  Hosting:       GitHub"
echo "  Repository:    jusu9882-a11y/12"
echo "  URL:           https://github.com/jusu9882-a11y/12"
echo "  Source:        Open-source project repository"
echo
echo "12Droid is developed as part of the JUSU TECH TEAM (JTT) project."
echo "For source code, issues, and project updates, visit the repository above."
echo "=================================================="
""" 

        val packageInfo = context.packageManager.getPackageInfo(context.packageName, 0)
        val appVersion = packageInfo.versionName ?: "unknown"
        val appVersionCode = if (android.os.Build.VERSION.SDK_INT >= 28) {
            packageInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            packageInfo.versionCode.toLong()
        }.toString()
        val aboutScript = """#!/system/bin/sh
# 12Droid About command. Version values are supplied by the installed app.
set -u

echo "=================================================="
echo "                    12ABOUT"
echo "=================================================="
echo "12Droid - Android development environment"
echo
echo "APPLICATION"
echo "  App name:       12Droid"
echo "  Package:        ${context.packageName}"
echo "  Version:        $appVersion"
echo "  Version code:   $appVersionCode"
echo "  Android:        $(getprop ro.build.version.release 2>/dev/null || echo unknown)"
echo "  API level:      $(getprop ro.build.version.sdk 2>/dev/null || echo unknown)"
echo
echo "ORGANIZATION"
echo "  Company:        JTT (JUSU TECH TEAM)"
echo "  Founder:        FRANCIS JUSU"
echo "  Developer:      FRANCIS JUSU"
echo "  Maintainer:     FRANCIS JUSU"
echo "  Contact:        jusufrancis08@gmail.com"
echo
echo "SOURCE CODE"
echo "  Git hosting:    GitHub"
echo "  Repository:     jusu9882-a11y/12"
echo "  URL:            https://github.com/jusu9882-a11y/12"
echo
echo "BUILT-IN COMMANDS"
for command_name in 12device 12info-background colour color 12about; do
  if command -v "$command_name" >/dev/null 2>&1; then
    printf "  %-18s installed\n" "$command_name"
  else
    printf "  %-18s not found\n" "$command_name"
  fi
done
echo
echo "For source code, issue tracking, and project updates, visit:"
echo "https://github.com/jusu9882-a11y/12"
echo "=================================================="
"""
 
        fun installExecutable(name: String, contents: String) {
            val file = File(bin, name)
            if (!file.exists() || file.readText() != contents) file.writeText(contents)
            check(file.setExecutable(true, true)) {
                "Could not mark the $name command executable."
            }
        }

        installExecutable("12device", deviceScript)
        installExecutable("12info-background", backgroundScript)
        installExecutable("12about", aboutScript)
        installExecutable("colour", colourScript)
        installExecutable("color", colourScript)
        return bin.absolutePath
    }
}
}foreground" "$background"
index=0
for value in ${'$'}palette; do
  printf '\033]4;%s;%s\007' "${'$'}index" "${'$'}value"
  index=$((index + 1))
done
echo "Terminal colour preset ${'$'}choice (${'$'}name) applied."
"""

        val backgroundScript = """#!/system/bin/sh
# 12Droid project, maintainer, developer, and repository information.
set -u

echo "=================================================="
echo "                 12DROID"
echo "       Android IDE and development terminal"
echo "=================================================="
echo
echo "PROJECT INFORMATION"
echo "  Product:       12Droid"
echo "  Parent project: 12"
echo "  Purpose:       Native Android IDE and development terminal"
echo "  Platform:      Android"
echo
echo "ORGANIZATION"
echo "  Company:       JTT (JUSU TECH TEAM)"
echo "  Founder:       FRANCIS JUSU"
echo "  Maintainer:    FRANCIS JUSU"
echo "  Developer:     FRANCIS JUSU"
echo "  Contact:       jusufrancis08@gmail.com"
echo
echo "GIT / SOURCE CODE"
echo "  Hosting:       GitHub"
echo "  Repository:    jusu9882-a11y/12"
echo "  URL:           https://github.com/jusu9882-a11y/12"
echo "  Source:        Open-source project repository"
echo
echo "12Droid is developed as part of the JUSU TECH TEAM (JTT) project."
echo "For source code, issues, and project updates, visit the repository above."
echo "=================================================="
""" 

        val packageInfo = context.packageManager.getPackageInfo(context.packageName, 0)
        val appVersion = packageInfo.versionName ?: "unknown"
        val appVersionCode = if (android.os.Build.VERSION.SDK_INT >= 28) {
            packageInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            packageInfo.versionCode.toLong()
        }.toString()
        val aboutScript = """#!/system/bin/sh
# 12Droid About command. Version values are supplied by the installed app.
set -u

echo "=================================================="
echo "                    12ABOUT"
echo "=================================================="
echo "12Droid - Android development environment"
echo
echo "APPLICATION"
echo "  App name:       12Droid"
echo "  Package:        ${context.packageName}"
echo "  Version:        $appVersion"
echo "  Version code:   $appVersionCode"
echo "  Android:        $(getprop ro.build.version.release 2>/dev/null || echo unknown)"
echo "  API level:      $(getprop ro.build.version.sdk 2>/dev/null || echo unknown)"
echo
echo "ORGANIZATION"
echo "  Company:        JTT (JUSU TECH TEAM)"
echo "  Founder:        FRANCIS JUSU"
echo "  Developer:      FRANCIS JUSU"
echo "  Maintainer:     FRANCIS JUSU"
echo "  Contact:        jusufrancis08@gmail.com"
echo
echo "SOURCE CODE"
echo "  Git hosting:    GitHub"
echo "  Repository:     jusu9882-a11y/12"
echo "  URL:            https://github.com/jusu9882-a11y/12"
echo
echo "BUILT-IN COMMANDS"
for command_name in 12device 12info-background colour color 12about; do
  if command -v "$command_name" >/dev/null 2>&1; then
    printf "  %-18s installed\n" "$command_name"
  else
    printf "  %-18s not found\n" "$command_name"
  fi
done
echo
echo "For source code, issue tracking, and project updates, visit:"
echo "https://github.com/jusu9882-a11y/12"
echo "=================================================="
"""
 
        fun installExecutable(name: String, contents: String) {
            val file = File(bin, name)
            if (!file.exists() || file.readText() != contents) file.writeText(contents)
            check(file.setExecutable(true, true)) {
                "Could not mark the $name command executable."
            }
        }

        installExecutable("12device", deviceScript)
        installExecutable("12info-background", backgroundScript)
        installExecutable("12about", aboutScript)
        installExecutable("colour", colourScript)
        installExecutable("color", colourScript)
        return bin.absolutePath
    }
}
}background"
index=0
for value in ${'$'}palette; do
  printf '\033]4;%s;%s\007' "${'$'}index" "${'$'}value"
  index=$((index + 1))
done
echo "Terminal colour preset ${'$'}choice (${'$'}name) applied."
"""

        val backgroundScript = """#!/system/bin/sh
# 12Droid project, maintainer, developer, and repository information.
set -u

echo "=================================================="
echo "                 12DROID"
echo "       Android IDE and development terminal"
echo "=================================================="
echo
echo "PROJECT INFORMATION"
echo "  Product:       12Droid"
echo "  Parent project: 12"
echo "  Purpose:       Native Android IDE and development terminal"
echo "  Platform:      Android"
echo
echo "ORGANIZATION"
echo "  Company:       JTT (JUSU TECH TEAM)"
echo "  Founder:       FRANCIS JUSU"
echo "  Maintainer:    FRANCIS JUSU"
echo "  Developer:     FRANCIS JUSU"
echo "  Contact:       jusufrancis08@gmail.com"
echo
echo "GIT / SOURCE CODE"
echo "  Hosting:       GitHub"
echo "  Repository:    jusu9882-a11y/12"
echo "  URL:           https://github.com/jusu9882-a11y/12"
echo "  Source:        Open-source project repository"
echo
echo "12Droid is developed as part of the JUSU TECH TEAM (JTT) project."
echo "For source code, issues, and project updates, visit the repository above."
echo "=================================================="
""" 

        val packageInfo = context.packageManager.getPackageInfo(context.packageName, 0)
        val appVersion = packageInfo.versionName ?: "unknown"
        val appVersionCode = if (android.os.Build.VERSION.SDK_INT >= 28) {
            packageInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            packageInfo.versionCode.toLong()
        }.toString()
        val aboutScript = """#!/system/bin/sh
# 12Droid About command. Version values are supplied by the installed app.
set -u

echo "=================================================="
echo "                    12ABOUT"
echo "=================================================="
echo "12Droid - Android development environment"
echo
echo "APPLICATION"
echo "  App name:       12Droid"
echo "  Package:        ${context.packageName}"
echo "  Version:        $appVersion"
echo "  Version code:   $appVersionCode"
echo "  Android:        $(getprop ro.build.version.release 2>/dev/null || echo unknown)"
echo "  API level:      $(getprop ro.build.version.sdk 2>/dev/null || echo unknown)"
echo
echo "ORGANIZATION"
echo "  Company:        JTT (JUSU TECH TEAM)"
echo "  Founder:        FRANCIS JUSU"
echo "  Developer:      FRANCIS JUSU"
echo "  Maintainer:     FRANCIS JUSU"
echo "  Contact:        jusufrancis08@gmail.com"
echo
echo "SOURCE CODE"
echo "  Git hosting:    GitHub"
echo "  Repository:     jusu9882-a11y/12"
echo "  URL:            https://github.com/jusu9882-a11y/12"
echo
echo "BUILT-IN COMMANDS"
for command_name in 12device 12info-background colour color 12about; do
  if command -v "$command_name" >/dev/null 2>&1; then
    printf "  %-18s installed\n" "$command_name"
  else
    printf "  %-18s not found\n" "$command_name"
  fi
done
echo
echo "For source code, issue tracking, and project updates, visit:"
echo "https://github.com/jusu9882-a11y/12"
echo "=================================================="
"""
 
        fun installExecutable(name: String, contents: String) {
            val file = File(bin, name)
            if (!file.exists() || file.readText() != contents) file.writeText(contents)
            check(file.setExecutable(true, true)) {
                "Could not mark the $name command executable."
            }
        }

        installExecutable("12device", deviceScript)
        installExecutable("12info-background", backgroundScript)
        installExecutable("12about", aboutScript)
        installExecutable("colour", colourScript)
        installExecutable("color", colourScript)
        return bin.absolutePath
    }
}
}foreground" "$background"
index=0
for value in ${'$'}palette; do
  printf '\033]4;%s;%s\007' "${'$'}index" "${'$'}value"
  index=$((index + 1))
done
echo "Terminal colour preset ${'$'}choice (${'$'}name) applied."
"""

        val backgroundScript = """#!/system/bin/sh
# 12Droid project, maintainer, developer, and repository information.
set -u

echo "=================================================="
echo "                 12DROID"
echo "       Android IDE and development terminal"
echo "=================================================="
echo
echo "PROJECT INFORMATION"
echo "  Product:       12Droid"
echo "  Parent project: 12"
echo "  Purpose:       Native Android IDE and development terminal"
echo "  Platform:      Android"
echo
echo "ORGANIZATION"
echo "  Company:       JTT (JUSU TECH TEAM)"
echo "  Founder:       FRANCIS JUSU"
echo "  Maintainer:    FRANCIS JUSU"
echo "  Developer:     FRANCIS JUSU"
echo "  Contact:       jusufrancis08@gmail.com"
echo
echo "GIT / SOURCE CODE"
echo "  Hosting:       GitHub"
echo "  Repository:    jusu9882-a11y/12"
echo "  URL:           https://github.com/jusu9882-a11y/12"
echo "  Source:        Open-source project repository"
echo
echo "12Droid is developed as part of the JUSU TECH TEAM (JTT) project."
echo "For source code, issues, and project updates, visit the repository above."
echo "=================================================="
""" 

        val packageInfo = context.packageManager.getPackageInfo(context.packageName, 0)
        val appVersion = packageInfo.versionName ?: "unknown"
        val appVersionCode = if (android.os.Build.VERSION.SDK_INT >= 28) {
            packageInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            packageInfo.versionCode.toLong()
        }.toString()
        val aboutScript = """#!/system/bin/sh
# 12Droid About command. Version values are supplied by the installed app.
set -u

echo "=================================================="
echo "                    12ABOUT"
echo "=================================================="
echo "12Droid - Android development environment"
echo
echo "APPLICATION"
echo "  App name:       12Droid"
echo "  Package:        ${context.packageName}"
echo "  Version:        $appVersion"
echo "  Version code:   $appVersionCode"
echo "  Android:        $(getprop ro.build.version.release 2>/dev/null || echo unknown)"
echo "  API level:      $(getprop ro.build.version.sdk 2>/dev/null || echo unknown)"
echo
echo "ORGANIZATION"
echo "  Company:        JTT (JUSU TECH TEAM)"
echo "  Founder:        FRANCIS JUSU"
echo "  Developer:      FRANCIS JUSU"
echo "  Maintainer:     FRANCIS JUSU"
echo "  Contact:        jusufrancis08@gmail.com"
echo
echo "SOURCE CODE"
echo "  Git hosting:    GitHub"
echo "  Repository:     jusu9882-a11y/12"
echo "  URL:            https://github.com/jusu9882-a11y/12"
echo
echo "BUILT-IN COMMANDS"
for command_name in 12device 12info-background colour color 12about; do
  if command -v "$command_name" >/dev/null 2>&1; then
    printf "  %-18s installed\n" "$command_name"
  else
    printf "  %-18s not found\n" "$command_name"
  fi
done
echo
echo "For source code, issue tracking, and project updates, visit:"
echo "https://github.com/jusu9882-a11y/12"
echo "=================================================="
"""
 
        fun installExecutable(name: String, contents: String) {
            val file = File(bin, name)
            if (!file.exists() || file.readText() != contents) file.writeText(contents)
            check(file.setExecutable(true, true)) {
                "Could not mark the $name command executable."
            }
        }

        installExecutable("12device", deviceScript)
        installExecutable("12info-background", backgroundScript)
        installExecutable("12about", aboutScript)
        installExecutable("colour", colourScript)
        installExecutable("color", colourScript)
        return bin.absolutePath
    }
}
}palette; do
  printf '\033]4;%s;%s\007' "${'$'}index" "${'$'}value"
  index=$((index + 1))
done
echo "Terminal colour preset ${'$'}choice (${'$'}name) applied."
"""

        val backgroundScript = """#!/system/bin/sh
# 12Droid project, maintainer, developer, and repository information.
set -u

echo "=================================================="
echo "                 12DROID"
echo "       Android IDE and development terminal"
echo "=================================================="
echo
echo "PROJECT INFORMATION"
echo "  Product:       12Droid"
echo "  Parent project: 12"
echo "  Purpose:       Native Android IDE and development terminal"
echo "  Platform:      Android"
echo
echo "ORGANIZATION"
echo "  Company:       JTT (JUSU TECH TEAM)"
echo "  Founder:       FRANCIS JUSU"
echo "  Maintainer:    FRANCIS JUSU"
echo "  Developer:     FRANCIS JUSU"
echo "  Contact:       jusufrancis08@gmail.com"
echo
echo "GIT / SOURCE CODE"
echo "  Hosting:       GitHub"
echo "  Repository:    jusu9882-a11y/12"
echo "  URL:           https://github.com/jusu9882-a11y/12"
echo "  Source:        Open-source project repository"
echo
echo "12Droid is developed as part of the JUSU TECH TEAM (JTT) project."
echo "For source code, issues, and project updates, visit the repository above."
echo "=================================================="
""" 

        val packageInfo = context.packageManager.getPackageInfo(context.packageName, 0)
        val appVersion = packageInfo.versionName ?: "unknown"
        val appVersionCode = if (android.os.Build.VERSION.SDK_INT >= 28) {
            packageInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            packageInfo.versionCode.toLong()
        }.toString()
        val aboutScript = """#!/system/bin/sh
# 12Droid About command. Version values are supplied by the installed app.
set -u

echo "=================================================="
echo "                    12ABOUT"
echo "=================================================="
echo "12Droid - Android development environment"
echo
echo "APPLICATION"
echo "  App name:       12Droid"
echo "  Package:        ${context.packageName}"
echo "  Version:        $appVersion"
echo "  Version code:   $appVersionCode"
echo "  Android:        $(getprop ro.build.version.release 2>/dev/null || echo unknown)"
echo "  API level:      $(getprop ro.build.version.sdk 2>/dev/null || echo unknown)"
echo
echo "ORGANIZATION"
echo "  Company:        JTT (JUSU TECH TEAM)"
echo "  Founder:        FRANCIS JUSU"
echo "  Developer:      FRANCIS JUSU"
echo "  Maintainer:     FRANCIS JUSU"
echo "  Contact:        jusufrancis08@gmail.com"
echo
echo "SOURCE CODE"
echo "  Git hosting:    GitHub"
echo "  Repository:     jusu9882-a11y/12"
echo "  URL:            https://github.com/jusu9882-a11y/12"
echo
echo "BUILT-IN COMMANDS"
for command_name in 12device 12info-background colour color 12about; do
  if command -v "$command_name" >/dev/null 2>&1; then
    printf "  %-18s installed\n" "$command_name"
  else
    printf "  %-18s not found\n" "$command_name"
  fi
done
echo
echo "For source code, issue tracking, and project updates, visit:"
echo "https://github.com/jusu9882-a11y/12"
echo "=================================================="
"""
 
        fun installExecutable(name: String, contents: String) {
            val file = File(bin, name)
            if (!file.exists() || file.readText() != contents) file.writeText(contents)
            check(file.setExecutable(true, true)) {
                "Could not mark the $name command executable."
            }
        }

        installExecutable("12device", deviceScript)
        installExecutable("12info-background", backgroundScript)
        installExecutable("12about", aboutScript)
        installExecutable("colour", colourScript)
        installExecutable("color", colourScript)
        return bin.absolutePath
    }
}
}foreground" "$background"
index=0
for value in ${'$'}palette; do
  printf '\033]4;%s;%s\007' "${'$'}index" "${'$'}value"
  index=$((index + 1))
done
echo "Terminal colour preset ${'$'}choice (${'$'}name) applied."
"""

        val backgroundScript = """#!/system/bin/sh
# 12Droid project, maintainer, developer, and repository information.
set -u

echo "=================================================="
echo "                 12DROID"
echo "       Android IDE and development terminal"
echo "=================================================="
echo
echo "PROJECT INFORMATION"
echo "  Product:       12Droid"
echo "  Parent project: 12"
echo "  Purpose:       Native Android IDE and development terminal"
echo "  Platform:      Android"
echo
echo "ORGANIZATION"
echo "  Company:       JTT (JUSU TECH TEAM)"
echo "  Founder:       FRANCIS JUSU"
echo "  Maintainer:    FRANCIS JUSU"
echo "  Developer:     FRANCIS JUSU"
echo "  Contact:       jusufrancis08@gmail.com"
echo
echo "GIT / SOURCE CODE"
echo "  Hosting:       GitHub"
echo "  Repository:    jusu9882-a11y/12"
echo "  URL:           https://github.com/jusu9882-a11y/12"
echo "  Source:        Open-source project repository"
echo
echo "12Droid is developed as part of the JUSU TECH TEAM (JTT) project."
echo "For source code, issues, and project updates, visit the repository above."
echo "=================================================="
""" 

        val packageInfo = context.packageManager.getPackageInfo(context.packageName, 0)
        val appVersion = packageInfo.versionName ?: "unknown"
        val appVersionCode = if (android.os.Build.VERSION.SDK_INT >= 28) {
            packageInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            packageInfo.versionCode.toLong()
        }.toString()
        val aboutScript = """#!/system/bin/sh
# 12Droid About command. Version values are supplied by the installed app.
set -u

echo "=================================================="
echo "                    12ABOUT"
echo "=================================================="
echo "12Droid - Android development environment"
echo
echo "APPLICATION"
echo "  App name:       12Droid"
echo "  Package:        ${context.packageName}"
echo "  Version:        $appVersion"
echo "  Version code:   $appVersionCode"
echo "  Android:        $(getprop ro.build.version.release 2>/dev/null || echo unknown)"
echo "  API level:      $(getprop ro.build.version.sdk 2>/dev/null || echo unknown)"
echo
echo "ORGANIZATION"
echo "  Company:        JTT (JUSU TECH TEAM)"
echo "  Founder:        FRANCIS JUSU"
echo "  Developer:      FRANCIS JUSU"
echo "  Maintainer:     FRANCIS JUSU"
echo "  Contact:        jusufrancis08@gmail.com"
echo
echo "SOURCE CODE"
echo "  Git hosting:    GitHub"
echo "  Repository:     jusu9882-a11y/12"
echo "  URL:            https://github.com/jusu9882-a11y/12"
echo
echo "BUILT-IN COMMANDS"
for command_name in 12device 12info-background colour color 12about; do
  if command -v "$command_name" >/dev/null 2>&1; then
    printf "  %-18s installed\n" "$command_name"
  else
    printf "  %-18s not found\n" "$command_name"
  fi
done
echo
echo "For source code, issue tracking, and project updates, visit:"
echo "https://github.com/jusu9882-a11y/12"
echo "=================================================="
"""
 
        fun installExecutable(name: String, contents: String) {
            val file = File(bin, name)
            if (!file.exists() || file.readText() != contents) file.writeText(contents)
            check(file.setExecutable(true, true)) {
                "Could not mark the $name command executable."
            }
        }

        installExecutable("12device", deviceScript)
        installExecutable("12info-background", backgroundScript)
        installExecutable("12about", aboutScript)
        installExecutable("colour", colourScript)
        installExecutable("color", colourScript)
        return bin.absolutePath
    }
}
}background"
index=0
for value in ${'$'}palette; do
  printf '\033]4;%s;%s\007' "${'$'}index" "${'$'}value"
  index=$((index + 1))
done
echo "Terminal colour preset ${'$'}choice (${'$'}name) applied."
"""

        val backgroundScript = """#!/system/bin/sh
# 12Droid project, maintainer, developer, and repository information.
set -u

echo "=================================================="
echo "                 12DROID"
echo "       Android IDE and development terminal"
echo "=================================================="
echo
echo "PROJECT INFORMATION"
echo "  Product:       12Droid"
echo "  Parent project: 12"
echo "  Purpose:       Native Android IDE and development terminal"
echo "  Platform:      Android"
echo
echo "ORGANIZATION"
echo "  Company:       JTT (JUSU TECH TEAM)"
echo "  Founder:       FRANCIS JUSU"
echo "  Maintainer:    FRANCIS JUSU"
echo "  Developer:     FRANCIS JUSU"
echo "  Contact:       jusufrancis08@gmail.com"
echo
echo "GIT / SOURCE CODE"
echo "  Hosting:       GitHub"
echo "  Repository:    jusu9882-a11y/12"
echo "  URL:           https://github.com/jusu9882-a11y/12"
echo "  Source:        Open-source project repository"
echo
echo "12Droid is developed as part of the JUSU TECH TEAM (JTT) project."
echo "For source code, issues, and project updates, visit the repository above."
echo "=================================================="
""" 

        val packageInfo = context.packageManager.getPackageInfo(context.packageName, 0)
        val appVersion = packageInfo.versionName ?: "unknown"
        val appVersionCode = if (android.os.Build.VERSION.SDK_INT >= 28) {
            packageInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            packageInfo.versionCode.toLong()
        }.toString()
        val aboutScript = """#!/system/bin/sh
# 12Droid About command. Version values are supplied by the installed app.
set -u

echo "=================================================="
echo "                    12ABOUT"
echo "=================================================="
echo "12Droid - Android development environment"
echo
echo "APPLICATION"
echo "  App name:       12Droid"
echo "  Package:        ${context.packageName}"
echo "  Version:        $appVersion"
echo "  Version code:   $appVersionCode"
echo "  Android:        $(getprop ro.build.version.release 2>/dev/null || echo unknown)"
echo "  API level:      $(getprop ro.build.version.sdk 2>/dev/null || echo unknown)"
echo
echo "ORGANIZATION"
echo "  Company:        JTT (JUSU TECH TEAM)"
echo "  Founder:        FRANCIS JUSU"
echo "  Developer:      FRANCIS JUSU"
echo "  Maintainer:     FRANCIS JUSU"
echo "  Contact:        jusufrancis08@gmail.com"
echo
echo "SOURCE CODE"
echo "  Git hosting:    GitHub"
echo "  Repository:     jusu9882-a11y/12"
echo "  URL:            https://github.com/jusu9882-a11y/12"
echo
echo "BUILT-IN COMMANDS"
for command_name in 12device 12info-background colour color 12about; do
  if command -v "$command_name" >/dev/null 2>&1; then
    printf "  %-18s installed\n" "$command_name"
  else
    printf "  %-18s not found\n" "$command_name"
  fi
done
echo
echo "For source code, issue tracking, and project updates, visit:"
echo "https://github.com/jusu9882-a11y/12"
echo "=================================================="
"""
 
        fun installExecutable(name: String, contents: String) {
            val file = File(bin, name)
            if (!file.exists() || file.readText() != contents) file.writeText(contents)
            check(file.setExecutable(true, true)) {
                "Could not mark the $name command executable."
            }
        }

        installExecutable("12device", deviceScript)
        installExecutable("12info-background", backgroundScript)
        installExecutable("12about", aboutScript)
        installExecutable("colour", colourScript)
        installExecutable("color", colourScript)
        return bin.absolutePath
    }
}
}foreground" "$background"
index=0
for value in ${'$'}palette; do
  printf '\033]4;%s;%s\007' "${'$'}index" "${'$'}value"
  index=$((index + 1))
done
echo "Terminal colour preset ${'$'}choice (${'$'}name) applied."
"""

        val backgroundScript = """#!/system/bin/sh
# 12Droid project, maintainer, developer, and repository information.
set -u

echo "=================================================="
echo "                 12DROID"
echo "       Android IDE and development terminal"
echo "=================================================="
echo
echo "PROJECT INFORMATION"
echo "  Product:       12Droid"
echo "  Parent project: 12"
echo "  Purpose:       Native Android IDE and development terminal"
echo "  Platform:      Android"
echo
echo "ORGANIZATION"
echo "  Company:       JTT (JUSU TECH TEAM)"
echo "  Founder:       FRANCIS JUSU"
echo "  Maintainer:    FRANCIS JUSU"
echo "  Developer:     FRANCIS JUSU"
echo "  Contact:       jusufrancis08@gmail.com"
echo
echo "GIT / SOURCE CODE"
echo "  Hosting:       GitHub"
echo "  Repository:    jusu9882-a11y/12"
echo "  URL:           https://github.com/jusu9882-a11y/12"
echo "  Source:        Open-source project repository"
echo
echo "12Droid is developed as part of the JUSU TECH TEAM (JTT) project."
echo "For source code, issues, and project updates, visit the repository above."
echo "=================================================="
""" 

        val packageInfo = context.packageManager.getPackageInfo(context.packageName, 0)
        val appVersion = packageInfo.versionName ?: "unknown"
        val appVersionCode = if (android.os.Build.VERSION.SDK_INT >= 28) {
            packageInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            packageInfo.versionCode.toLong()
        }.toString()
        val aboutScript = """#!/system/bin/sh
# 12Droid About command. Version values are supplied by the installed app.
set -u

echo "=================================================="
echo "                    12ABOUT"
echo "=================================================="
echo "12Droid - Android development environment"
echo
echo "APPLICATION"
echo "  App name:       12Droid"
echo "  Package:        ${context.packageName}"
echo "  Version:        $appVersion"
echo "  Version code:   $appVersionCode"
echo "  Android:        $(getprop ro.build.version.release 2>/dev/null || echo unknown)"
echo "  API level:      $(getprop ro.build.version.sdk 2>/dev/null || echo unknown)"
echo
echo "ORGANIZATION"
echo "  Company:        JTT (JUSU TECH TEAM)"
echo "  Founder:        FRANCIS JUSU"
echo "  Developer:      FRANCIS JUSU"
echo "  Maintainer:     FRANCIS JUSU"
echo "  Contact:        jusufrancis08@gmail.com"
echo
echo "SOURCE CODE"
echo "  Git hosting:    GitHub"
echo "  Repository:     jusu9882-a11y/12"
echo "  URL:            https://github.com/jusu9882-a11y/12"
echo
echo "BUILT-IN COMMANDS"
for command_name in 12device 12info-background colour color 12about; do
  if command -v "$command_name" >/dev/null 2>&1; then
    printf "  %-18s installed\n" "$command_name"
  else
    printf "  %-18s not found\n" "$command_name"
  fi
done
echo
echo "For source code, issue tracking, and project updates, visit:"
echo "https://github.com/jusu9882-a11y/12"
echo "=================================================="
"""
 
        fun installExecutable(name: String, contents: String) {
            val file = File(bin, name)
            if (!file.exists() || file.readText() != contents) file.writeText(contents)
            check(file.setExecutable(true, true)) {
                "Could not mark the $name command executable."
            }
        }

        installExecutable("12device", deviceScript)
        installExecutable("12info-background", backgroundScript)
        installExecutable("12about", aboutScript)
        installExecutable("colour", colourScript)
        installExecutable("color", colourScript)
        return bin.absolutePath
    }
}
}value"
  index=$((index + 1))
done
echo "Terminal colour preset ${'$'}choice (${'$'}name) applied."
"""

        val backgroundScript = """#!/system/bin/sh
# 12Droid project, maintainer, developer, and repository information.
set -u

echo "=================================================="
echo "                 12DROID"
echo "       Android IDE and development terminal"
echo "=================================================="
echo
echo "PROJECT INFORMATION"
echo "  Product:       12Droid"
echo "  Parent project: 12"
echo "  Purpose:       Native Android IDE and development terminal"
echo "  Platform:      Android"
echo
echo "ORGANIZATION"
echo "  Company:       JTT (JUSU TECH TEAM)"
echo "  Founder:       FRANCIS JUSU"
echo "  Maintainer:    FRANCIS JUSU"
echo "  Developer:     FRANCIS JUSU"
echo "  Contact:       jusufrancis08@gmail.com"
echo
echo "GIT / SOURCE CODE"
echo "  Hosting:       GitHub"
echo "  Repository:    jusu9882-a11y/12"
echo "  URL:           https://github.com/jusu9882-a11y/12"
echo "  Source:        Open-source project repository"
echo
echo "12Droid is developed as part of the JUSU TECH TEAM (JTT) project."
echo "For source code, issues, and project updates, visit the repository above."
echo "=================================================="
""" 

        val packageInfo = context.packageManager.getPackageInfo(context.packageName, 0)
        val appVersion = packageInfo.versionName ?: "unknown"
        val appVersionCode = if (android.os.Build.VERSION.SDK_INT >= 28) {
            packageInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            packageInfo.versionCode.toLong()
        }.toString()
        val aboutScript = """#!/system/bin/sh
# 12Droid About command. Version values are supplied by the installed app.
set -u

echo "=================================================="
echo "                    12ABOUT"
echo "=================================================="
echo "12Droid - Android development environment"
echo
echo "APPLICATION"
echo "  App name:       12Droid"
echo "  Package:        ${context.packageName}"
echo "  Version:        $appVersion"
echo "  Version code:   $appVersionCode"
echo "  Android:        $(getprop ro.build.version.release 2>/dev/null || echo unknown)"
echo "  API level:      $(getprop ro.build.version.sdk 2>/dev/null || echo unknown)"
echo
echo "ORGANIZATION"
echo "  Company:        JTT (JUSU TECH TEAM)"
echo "  Founder:        FRANCIS JUSU"
echo "  Developer:      FRANCIS JUSU"
echo "  Maintainer:     FRANCIS JUSU"
echo "  Contact:        jusufrancis08@gmail.com"
echo
echo "SOURCE CODE"
echo "  Git hosting:    GitHub"
echo "  Repository:     jusu9882-a11y/12"
echo "  URL:            https://github.com/jusu9882-a11y/12"
echo
echo "BUILT-IN COMMANDS"
for command_name in 12device 12info-background colour color 12about; do
  if command -v "$command_name" >/dev/null 2>&1; then
    printf "  %-18s installed\n" "$command_name"
  else
    printf "  %-18s not found\n" "$command_name"
  fi
done
echo
echo "For source code, issue tracking, and project updates, visit:"
echo "https://github.com/jusu9882-a11y/12"
echo "=================================================="
"""
 
        fun installExecutable(name: String, contents: String) {
            val file = File(bin, name)
            if (!file.exists() || file.readText() != contents) file.writeText(contents)
            check(file.setExecutable(true, true)) {
                "Could not mark the $name command executable."
            }
        }

        installExecutable("12device", deviceScript)
        installExecutable("12info-background", backgroundScript)
        installExecutable("12about", aboutScript)
        installExecutable("colour", colourScript)
        installExecutable("color", colourScript)
        return bin.absolutePath
    }
}
}foreground" "$background"
index=0
for value in ${'$'}palette; do
  printf '\033]4;%s;%s\007' "${'$'}index" "${'$'}value"
  index=$((index + 1))
done
echo "Terminal colour preset ${'$'}choice (${'$'}name) applied."
"""

        val backgroundScript = """#!/system/bin/sh
# 12Droid project, maintainer, developer, and repository information.
set -u

echo "=================================================="
echo "                 12DROID"
echo "       Android IDE and development terminal"
echo "=================================================="
echo
echo "PROJECT INFORMATION"
echo "  Product:       12Droid"
echo "  Parent project: 12"
echo "  Purpose:       Native Android IDE and development terminal"
echo "  Platform:      Android"
echo
echo "ORGANIZATION"
echo "  Company:       JTT (JUSU TECH TEAM)"
echo "  Founder:       FRANCIS JUSU"
echo "  Maintainer:    FRANCIS JUSU"
echo "  Developer:     FRANCIS JUSU"
echo "  Contact:       jusufrancis08@gmail.com"
echo
echo "GIT / SOURCE CODE"
echo "  Hosting:       GitHub"
echo "  Repository:    jusu9882-a11y/12"
echo "  URL:           https://github.com/jusu9882-a11y/12"
echo "  Source:        Open-source project repository"
echo
echo "12Droid is developed as part of the JUSU TECH TEAM (JTT) project."
echo "For source code, issues, and project updates, visit the repository above."
echo "=================================================="
""" 

        val packageInfo = context.packageManager.getPackageInfo(context.packageName, 0)
        val appVersion = packageInfo.versionName ?: "unknown"
        val appVersionCode = if (android.os.Build.VERSION.SDK_INT >= 28) {
            packageInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            packageInfo.versionCode.toLong()
        }.toString()
        val aboutScript = """#!/system/bin/sh
# 12Droid About command. Version values are supplied by the installed app.
set -u

echo "=================================================="
echo "                    12ABOUT"
echo "=================================================="
echo "12Droid - Android development environment"
echo
echo "APPLICATION"
echo "  App name:       12Droid"
echo "  Package:        ${context.packageName}"
echo "  Version:        $appVersion"
echo "  Version code:   $appVersionCode"
echo "  Android:        $(getprop ro.build.version.release 2>/dev/null || echo unknown)"
echo "  API level:      $(getprop ro.build.version.sdk 2>/dev/null || echo unknown)"
echo
echo "ORGANIZATION"
echo "  Company:        JTT (JUSU TECH TEAM)"
echo "  Founder:        FRANCIS JUSU"
echo "  Developer:      FRANCIS JUSU"
echo "  Maintainer:     FRANCIS JUSU"
echo "  Contact:        jusufrancis08@gmail.com"
echo
echo "SOURCE CODE"
echo "  Git hosting:    GitHub"
echo "  Repository:     jusu9882-a11y/12"
echo "  URL:            https://github.com/jusu9882-a11y/12"
echo
echo "BUILT-IN COMMANDS"
for command_name in 12device 12info-background colour color 12about; do
  if command -v "$command_name" >/dev/null 2>&1; then
    printf "  %-18s installed\n" "$command_name"
  else
    printf "  %-18s not found\n" "$command_name"
  fi
done
echo
echo "For source code, issue tracking, and project updates, visit:"
echo "https://github.com/jusu9882-a11y/12"
echo "=================================================="
"""
 
        fun installExecutable(name: String, contents: String) {
            val file = File(bin, name)
            if (!file.exists() || file.readText() != contents) file.writeText(contents)
            check(file.setExecutable(true, true)) {
                "Could not mark the $name command executable."
            }
        }

        installExecutable("12device", deviceScript)
        installExecutable("12info-background", backgroundScript)
        installExecutable("12about", aboutScript)
        installExecutable("colour", colourScript)
        installExecutable("color", colourScript)
        return bin.absolutePath
    }
}
}background"
index=0
for value in ${'$'}palette; do
  printf '\033]4;%s;%s\007' "${'$'}index" "${'$'}value"
  index=$((index + 1))
done
echo "Terminal colour preset ${'$'}choice (${'$'}name) applied."
"""

        val backgroundScript = """#!/system/bin/sh
# 12Droid project, maintainer, developer, and repository information.
set -u

echo "=================================================="
echo "                 12DROID"
echo "       Android IDE and development terminal"
echo "=================================================="
echo
echo "PROJECT INFORMATION"
echo "  Product:       12Droid"
echo "  Parent project: 12"
echo "  Purpose:       Native Android IDE and development terminal"
echo "  Platform:      Android"
echo
echo "ORGANIZATION"
echo "  Company:       JTT (JUSU TECH TEAM)"
echo "  Founder:       FRANCIS JUSU"
echo "  Maintainer:    FRANCIS JUSU"
echo "  Developer:     FRANCIS JUSU"
echo "  Contact:       jusufrancis08@gmail.com"
echo
echo "GIT / SOURCE CODE"
echo "  Hosting:       GitHub"
echo "  Repository:    jusu9882-a11y/12"
echo "  URL:           https://github.com/jusu9882-a11y/12"
echo "  Source:        Open-source project repository"
echo
echo "12Droid is developed as part of the JUSU TECH TEAM (JTT) project."
echo "For source code, issues, and project updates, visit the repository above."
echo "=================================================="
""" 

        val packageInfo = context.packageManager.getPackageInfo(context.packageName, 0)
        val appVersion = packageInfo.versionName ?: "unknown"
        val appVersionCode = if (android.os.Build.VERSION.SDK_INT >= 28) {
            packageInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            packageInfo.versionCode.toLong()
        }.toString()
        val aboutScript = """#!/system/bin/sh
# 12Droid About command. Version values are supplied by the installed app.
set -u

echo "=================================================="
echo "                    12ABOUT"
echo "=================================================="
echo "12Droid - Android development environment"
echo
echo "APPLICATION"
echo "  App name:       12Droid"
echo "  Package:        ${context.packageName}"
echo "  Version:        $appVersion"
echo "  Version code:   $appVersionCode"
echo "  Android:        $(getprop ro.build.version.release 2>/dev/null || echo unknown)"
echo "  API level:      $(getprop ro.build.version.sdk 2>/dev/null || echo unknown)"
echo
echo "ORGANIZATION"
echo "  Company:        JTT (JUSU TECH TEAM)"
echo "  Founder:        FRANCIS JUSU"
echo "  Developer:      FRANCIS JUSU"
echo "  Maintainer:     FRANCIS JUSU"
echo "  Contact:        jusufrancis08@gmail.com"
echo
echo "SOURCE CODE"
echo "  Git hosting:    GitHub"
echo "  Repository:     jusu9882-a11y/12"
echo "  URL:            https://github.com/jusu9882-a11y/12"
echo
echo "BUILT-IN COMMANDS"
for command_name in 12device 12info-background colour color 12about; do
  if command -v "$command_name" >/dev/null 2>&1; then
    printf "  %-18s installed\n" "$command_name"
  else
    printf "  %-18s not found\n" "$command_name"
  fi
done
echo
echo "For source code, issue tracking, and project updates, visit:"
echo "https://github.com/jusu9882-a11y/12"
echo "=================================================="
"""
 
        fun installExecutable(name: String, contents: String) {
            val file = File(bin, name)
            if (!file.exists() || file.readText() != contents) file.writeText(contents)
            check(file.setExecutable(true, true)) {
                "Could not mark the $name command executable."
            }
        }

        installExecutable("12device", deviceScript)
        installExecutable("12info-background", backgroundScript)
        installExecutable("12about", aboutScript)
        installExecutable("colour", colourScript)
        installExecutable("color", colourScript)
        return bin.absolutePath
    }
}
}foreground" "$background"
index=0
for value in ${'$'}palette; do
  printf '\033]4;%s;%s\007' "${'$'}index" "${'$'}value"
  index=$((index + 1))
done
echo "Terminal colour preset ${'$'}choice (${'$'}name) applied."
"""

        val backgroundScript = """#!/system/bin/sh
# 12Droid project, maintainer, developer, and repository information.
set -u

echo "=================================================="
echo "                 12DROID"
echo "       Android IDE and development terminal"
echo "=================================================="
echo
echo "PROJECT INFORMATION"
echo "  Product:       12Droid"
echo "  Parent project: 12"
echo "  Purpose:       Native Android IDE and development terminal"
echo "  Platform:      Android"
echo
echo "ORGANIZATION"
echo "  Company:       JTT (JUSU TECH TEAM)"
echo "  Founder:       FRANCIS JUSU"
echo "  Maintainer:    FRANCIS JUSU"
echo "  Developer:     FRANCIS JUSU"
echo "  Contact:       jusufrancis08@gmail.com"
echo
echo "GIT / SOURCE CODE"
echo "  Hosting:       GitHub"
echo "  Repository:    jusu9882-a11y/12"
echo "  URL:           https://github.com/jusu9882-a11y/12"
echo "  Source:        Open-source project repository"
echo
echo "12Droid is developed as part of the JUSU TECH TEAM (JTT) project."
echo "For source code, issues, and project updates, visit the repository above."
echo "=================================================="
""" 

        val packageInfo = context.packageManager.getPackageInfo(context.packageName, 0)
        val appVersion = packageInfo.versionName ?: "unknown"
        val appVersionCode = if (android.os.Build.VERSION.SDK_INT >= 28) {
            packageInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            packageInfo.versionCode.toLong()
        }.toString()
        val aboutScript = """#!/system/bin/sh
# 12Droid About command. Version values are supplied by the installed app.
set -u

echo "=================================================="
echo "                    12ABOUT"
echo "=================================================="
echo "12Droid - Android development environment"
echo
echo "APPLICATION"
echo "  App name:       12Droid"
echo "  Package:        ${context.packageName}"
echo "  Version:        $appVersion"
echo "  Version code:   $appVersionCode"
echo "  Android:        $(getprop ro.build.version.release 2>/dev/null || echo unknown)"
echo "  API level:      $(getprop ro.build.version.sdk 2>/dev/null || echo unknown)"
echo
echo "ORGANIZATION"
echo "  Company:        JTT (JUSU TECH TEAM)"
echo "  Founder:        FRANCIS JUSU"
echo "  Developer:      FRANCIS JUSU"
echo "  Maintainer:     FRANCIS JUSU"
echo "  Contact:        jusufrancis08@gmail.com"
echo
echo "SOURCE CODE"
echo "  Git hosting:    GitHub"
echo "  Repository:     jusu9882-a11y/12"
echo "  URL:            https://github.com/jusu9882-a11y/12"
echo
echo "BUILT-IN COMMANDS"
for command_name in 12device 12info-background colour color 12about; do
  if command -v "$command_name" >/dev/null 2>&1; then
    printf "  %-18s installed\n" "$command_name"
  else
    printf "  %-18s not found\n" "$command_name"
  fi
done
echo
echo "For source code, issue tracking, and project updates, visit:"
echo "https://github.com/jusu9882-a11y/12"
echo "=================================================="
"""
 
        fun installExecutable(name: String, contents: String) {
            val file = File(bin, name)
            if (!file.exists() || file.readText() != contents) file.writeText(contents)
            check(file.setExecutable(true, true)) {
                "Could not mark the $name command executable."
            }
        }

        installExecutable("12device", deviceScript)
        installExecutable("12info-background", backgroundScript)
        installExecutable("12about", aboutScript)
        installExecutable("colour", colourScript)
        installExecutable("color", colourScript)
        return bin.absolutePath
    }
}
}palette; do
  printf '\033]4;%s;%s\007' "${'$'}index" "${'$'}value"
  index=$((index + 1))
done
echo "Terminal colour preset ${'$'}choice (${'$'}name) applied."
"""

        val backgroundScript = """#!/system/bin/sh
# 12Droid project, maintainer, developer, and repository information.
set -u

echo "=================================================="
echo "                 12DROID"
echo "       Android IDE and development terminal"
echo "=================================================="
echo
echo "PROJECT INFORMATION"
echo "  Product:       12Droid"
echo "  Parent project: 12"
echo "  Purpose:       Native Android IDE and development terminal"
echo "  Platform:      Android"
echo
echo "ORGANIZATION"
echo "  Company:       JTT (JUSU TECH TEAM)"
echo "  Founder:       FRANCIS JUSU"
echo "  Maintainer:    FRANCIS JUSU"
echo "  Developer:     FRANCIS JUSU"
echo "  Contact:       jusufrancis08@gmail.com"
echo
echo "GIT / SOURCE CODE"
echo "  Hosting:       GitHub"
echo "  Repository:    jusu9882-a11y/12"
echo "  URL:           https://github.com/jusu9882-a11y/12"
echo "  Source:        Open-source project repository"
echo
echo "12Droid is developed as part of the JUSU TECH TEAM (JTT) project."
echo "For source code, issues, and project updates, visit the repository above."
echo "=================================================="
""" 

        val packageInfo = context.packageManager.getPackageInfo(context.packageName, 0)
        val appVersion = packageInfo.versionName ?: "unknown"
        val appVersionCode = if (android.os.Build.VERSION.SDK_INT >= 28) {
            packageInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            packageInfo.versionCode.toLong()
        }.toString()
        val aboutScript = """#!/system/bin/sh
# 12Droid About command. Version values are supplied by the installed app.
set -u

echo "=================================================="
echo "                    12ABOUT"
echo "=================================================="
echo "12Droid - Android development environment"
echo
echo "APPLICATION"
echo "  App name:       12Droid"
echo "  Package:        ${context.packageName}"
echo "  Version:        $appVersion"
echo "  Version code:   $appVersionCode"
echo "  Android:        $(getprop ro.build.version.release 2>/dev/null || echo unknown)"
echo "  API level:      $(getprop ro.build.version.sdk 2>/dev/null || echo unknown)"
echo
echo "ORGANIZATION"
echo "  Company:        JTT (JUSU TECH TEAM)"
echo "  Founder:        FRANCIS JUSU"
echo "  Developer:      FRANCIS JUSU"
echo "  Maintainer:     FRANCIS JUSU"
echo "  Contact:        jusufrancis08@gmail.com"
echo
echo "SOURCE CODE"
echo "  Git hosting:    GitHub"
echo "  Repository:     jusu9882-a11y/12"
echo "  URL:            https://github.com/jusu9882-a11y/12"
echo
echo "BUILT-IN COMMANDS"
for command_name in 12device 12info-background colour color 12about; do
  if command -v "$command_name" >/dev/null 2>&1; then
    printf "  %-18s installed\n" "$command_name"
  else
    printf "  %-18s not found\n" "$command_name"
  fi
done
echo
echo "For source code, issue tracking, and project updates, visit:"
echo "https://github.com/jusu9882-a11y/12"
echo "=================================================="
"""
 
        fun installExecutable(name: String, contents: String) {
            val file = File(bin, name)
            if (!file.exists() || file.readText() != contents) file.writeText(contents)
            check(file.setExecutable(true, true)) {
                "Could not mark the $name command executable."
            }
        }

        installExecutable("12device", deviceScript)
        installExecutable("12info-background", backgroundScript)
        installExecutable("12about", aboutScript)
        installExecutable("colour", colourScript)
        installExecutable("color", colourScript)
        return bin.absolutePath
    }
}
}foreground" "$background"
index=0
for value in ${'$'}palette; do
  printf '\033]4;%s;%s\007' "${'$'}index" "${'$'}value"
  index=$((index + 1))
done
echo "Terminal colour preset ${'$'}choice (${'$'}name) applied."
"""

        val backgroundScript = """#!/system/bin/sh
# 12Droid project, maintainer, developer, and repository information.
set -u

echo "=================================================="
echo "                 12DROID"
echo "       Android IDE and development terminal"
echo "=================================================="
echo
echo "PROJECT INFORMATION"
echo "  Product:       12Droid"
echo "  Parent project: 12"
echo "  Purpose:       Native Android IDE and development terminal"
echo "  Platform:      Android"
echo
echo "ORGANIZATION"
echo "  Company:       JTT (JUSU TECH TEAM)"
echo "  Founder:       FRANCIS JUSU"
echo "  Maintainer:    FRANCIS JUSU"
echo "  Developer:     FRANCIS JUSU"
echo "  Contact:       jusufrancis08@gmail.com"
echo
echo "GIT / SOURCE CODE"
echo "  Hosting:       GitHub"
echo "  Repository:    jusu9882-a11y/12"
echo "  URL:           https://github.com/jusu9882-a11y/12"
echo "  Source:        Open-source project repository"
echo
echo "12Droid is developed as part of the JUSU TECH TEAM (JTT) project."
echo "For source code, issues, and project updates, visit the repository above."
echo "=================================================="
""" 

        val packageInfo = context.packageManager.getPackageInfo(context.packageName, 0)
        val appVersion = packageInfo.versionName ?: "unknown"
        val appVersionCode = if (android.os.Build.VERSION.SDK_INT >= 28) {
            packageInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            packageInfo.versionCode.toLong()
        }.toString()
        val aboutScript = """#!/system/bin/sh
# 12Droid About command. Version values are supplied by the installed app.
set -u

echo "=================================================="
echo "                    12ABOUT"
echo "=================================================="
echo "12Droid - Android development environment"
echo
echo "APPLICATION"
echo "  App name:       12Droid"
echo "  Package:        ${context.packageName}"
echo "  Version:        $appVersion"
echo "  Version code:   $appVersionCode"
echo "  Android:        $(getprop ro.build.version.release 2>/dev/null || echo unknown)"
echo "  API level:      $(getprop ro.build.version.sdk 2>/dev/null || echo unknown)"
echo
echo "ORGANIZATION"
echo "  Company:        JTT (JUSU TECH TEAM)"
echo "  Founder:        FRANCIS JUSU"
echo "  Developer:      FRANCIS JUSU"
echo "  Maintainer:     FRANCIS JUSU"
echo "  Contact:        jusufrancis08@gmail.com"
echo
echo "SOURCE CODE"
echo "  Git hosting:    GitHub"
echo "  Repository:     jusu9882-a11y/12"
echo "  URL:            https://github.com/jusu9882-a11y/12"
echo
echo "BUILT-IN COMMANDS"
for command_name in 12device 12info-background colour color 12about; do
  if command -v "$command_name" >/dev/null 2>&1; then
    printf "  %-18s installed\n" "$command_name"
  else
    printf "  %-18s not found\n" "$command_name"
  fi
done
echo
echo "For source code, issue tracking, and project updates, visit:"
echo "https://github.com/jusu9882-a11y/12"
echo "=================================================="
"""
 
        fun installExecutable(name: String, contents: String) {
            val file = File(bin, name)
            if (!file.exists() || file.readText() != contents) file.writeText(contents)
            check(file.setExecutable(true, true)) {
                "Could not mark the $name command executable."
            }
        }

        installExecutable("12device", deviceScript)
        installExecutable("12info-background", backgroundScript)
        installExecutable("12about", aboutScript)
        installExecutable("colour", colourScript)
        installExecutable("color", colourScript)
        return bin.absolutePath
    }
}
}background"
index=0
for value in ${'$'}palette; do
  printf '\033]4;%s;%s\007' "${'$'}index" "${'$'}value"
  index=$((index + 1))
done
echo "Terminal colour preset ${'$'}choice (${'$'}name) applied."
"""

        val backgroundScript = """#!/system/bin/sh
# 12Droid project, maintainer, developer, and repository information.
set -u

echo "=================================================="
echo "                 12DROID"
echo "       Android IDE and development terminal"
echo "=================================================="
echo
echo "PROJECT INFORMATION"
echo "  Product:       12Droid"
echo "  Parent project: 12"
echo "  Purpose:       Native Android IDE and development terminal"
echo "  Platform:      Android"
echo
echo "ORGANIZATION"
echo "  Company:       JTT (JUSU TECH TEAM)"
echo "  Founder:       FRANCIS JUSU"
echo "  Maintainer:    FRANCIS JUSU"
echo "  Developer:     FRANCIS JUSU"
echo "  Contact:       jusufrancis08@gmail.com"
echo
echo "GIT / SOURCE CODE"
echo "  Hosting:       GitHub"
echo "  Repository:    jusu9882-a11y/12"
echo "  URL:           https://github.com/jusu9882-a11y/12"
echo "  Source:        Open-source project repository"
echo
echo "12Droid is developed as part of the JUSU TECH TEAM (JTT) project."
echo "For source code, issues, and project updates, visit the repository above."
echo "=================================================="
""" 

        val packageInfo = context.packageManager.getPackageInfo(context.packageName, 0)
        val appVersion = packageInfo.versionName ?: "unknown"
        val appVersionCode = if (android.os.Build.VERSION.SDK_INT >= 28) {
            packageInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            packageInfo.versionCode.toLong()
        }.toString()
        val aboutScript = """#!/system/bin/sh
# 12Droid About command. Version values are supplied by the installed app.
set -u

echo "=================================================="
echo "                    12ABOUT"
echo "=================================================="
echo "12Droid - Android development environment"
echo
echo "APPLICATION"
echo "  App name:       12Droid"
echo "  Package:        ${context.packageName}"
echo "  Version:        $appVersion"
echo "  Version code:   $appVersionCode"
echo "  Android:        $(getprop ro.build.version.release 2>/dev/null || echo unknown)"
echo "  API level:      $(getprop ro.build.version.sdk 2>/dev/null || echo unknown)"
echo
echo "ORGANIZATION"
echo "  Company:        JTT (JUSU TECH TEAM)"
echo "  Founder:        FRANCIS JUSU"
echo "  Developer:      FRANCIS JUSU"
echo "  Maintainer:     FRANCIS JUSU"
echo "  Contact:        jusufrancis08@gmail.com"
echo
echo "SOURCE CODE"
echo "  Git hosting:    GitHub"
echo "  Repository:     jusu9882-a11y/12"
echo "  URL:            https://github.com/jusu9882-a11y/12"
echo
echo "BUILT-IN COMMANDS"
for command_name in 12device 12info-background colour color 12about; do
  if command -v "$command_name" >/dev/null 2>&1; then
    printf "  %-18s installed\n" "$command_name"
  else
    printf "  %-18s not found\n" "$command_name"
  fi
done
echo
echo "For source code, issue tracking, and project updates, visit:"
echo "https://github.com/jusu9882-a11y/12"
echo "=================================================="
"""
 
        fun installExecutable(name: String, contents: String) {
            val file = File(bin, name)
            if (!file.exists() || file.readText() != contents) file.writeText(contents)
            check(file.setExecutable(true, true)) {
                "Could not mark the $name command executable."
            }
        }

        installExecutable("12device", deviceScript)
        installExecutable("12info-background", backgroundScript)
        installExecutable("12about", aboutScript)
        installExecutable("colour", colourScript)
        installExecutable("color", colourScript)
        return bin.absolutePath
    }
}
}foreground" "$background"
index=0
for value in ${'$'}palette; do
  printf '\033]4;%s;%s\007' "${'$'}index" "${'$'}value"
  index=$((index + 1))
done
echo "Terminal colour preset ${'$'}choice (${'$'}name) applied."
"""

        val backgroundScript = """#!/system/bin/sh
# 12Droid project, maintainer, developer, and repository information.
set -u

echo "=================================================="
echo "                 12DROID"
echo "       Android IDE and development terminal"
echo "=================================================="
echo
echo "PROJECT INFORMATION"
echo "  Product:       12Droid"
echo "  Parent project: 12"
echo "  Purpose:       Native Android IDE and development terminal"
echo "  Platform:      Android"
echo
echo "ORGANIZATION"
echo "  Company:       JTT (JUSU TECH TEAM)"
echo "  Founder:       FRANCIS JUSU"
echo "  Maintainer:    FRANCIS JUSU"
echo "  Developer:     FRANCIS JUSU"
echo "  Contact:       jusufrancis08@gmail.com"
echo
echo "GIT / SOURCE CODE"
echo "  Hosting:       GitHub"
echo "  Repository:    jusu9882-a11y/12"
echo "  URL:           https://github.com/jusu9882-a11y/12"
echo "  Source:        Open-source project repository"
echo
echo "12Droid is developed as part of the JUSU TECH TEAM (JTT) project."
echo "For source code, issues, and project updates, visit the repository above."
echo "=================================================="
""" 

        val packageInfo = context.packageManager.getPackageInfo(context.packageName, 0)
        val appVersion = packageInfo.versionName ?: "unknown"
        val appVersionCode = if (android.os.Build.VERSION.SDK_INT >= 28) {
            packageInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            packageInfo.versionCode.toLong()
        }.toString()
        val aboutScript = """#!/system/bin/sh
# 12Droid About command. Version values are supplied by the installed app.
set -u

echo "=================================================="
echo "                    12ABOUT"
echo "=================================================="
echo "12Droid - Android development environment"
echo
echo "APPLICATION"
echo "  App name:       12Droid"
echo "  Package:        ${context.packageName}"
echo "  Version:        $appVersion"
echo "  Version code:   $appVersionCode"
echo "  Android:        $(getprop ro.build.version.release 2>/dev/null || echo unknown)"
echo "  API level:      $(getprop ro.build.version.sdk 2>/dev/null || echo unknown)"
echo
echo "ORGANIZATION"
echo "  Company:        JTT (JUSU TECH TEAM)"
echo "  Founder:        FRANCIS JUSU"
echo "  Developer:      FRANCIS JUSU"
echo "  Maintainer:     FRANCIS JUSU"
echo "  Contact:        jusufrancis08@gmail.com"
echo
echo "SOURCE CODE"
echo "  Git hosting:    GitHub"
echo "  Repository:     jusu9882-a11y/12"
echo "  URL:            https://github.com/jusu9882-a11y/12"
echo
echo "BUILT-IN COMMANDS"
for command_name in 12device 12info-background colour color 12about; do
  if command -v "$command_name" >/dev/null 2>&1; then
    printf "  %-18s installed\n" "$command_name"
  else
    printf "  %-18s not found\n" "$command_name"
  fi
done
echo
echo "For source code, issue tracking, and project updates, visit:"
echo "https://github.com/jusu9882-a11y/12"
echo "=================================================="
"""
 
        fun installExecutable(name: String, contents: String) {
            val file = File(bin, name)
            if (!file.exists() || file.readText() != contents) file.writeText(contents)
            check(file.setExecutable(true, true)) {
                "Could not mark the $name command executable."
            }
        }

        installExecutable("12device", deviceScript)
        installExecutable("12info-background", backgroundScript)
        installExecutable("12about", aboutScript)
        installExecutable("colour", colourScript)
        installExecutable("color", colourScript)
        return bin.absolutePath
    }
}
}name) applied."
"""

        val backgroundScript = """#!/system/bin/sh
# 12Droid project, maintainer, developer, and repository information.
set -u

echo "=================================================="
echo "                 12DROID"
echo "       Android IDE and development terminal"
echo "=================================================="
echo
echo "PROJECT INFORMATION"
echo "  Product:       12Droid"
echo "  Parent project: 12"
echo "  Purpose:       Native Android IDE and development terminal"
echo "  Platform:      Android"
echo
echo "ORGANIZATION"
echo "  Company:       JTT (JUSU TECH TEAM)"
echo "  Founder:       FRANCIS JUSU"
echo "  Maintainer:    FRANCIS JUSU"
echo "  Developer:     FRANCIS JUSU"
echo "  Contact:       jusufrancis08@gmail.com"
echo
echo "GIT / SOURCE CODE"
echo "  Hosting:       GitHub"
echo "  Repository:    jusu9882-a11y/12"
echo "  URL:           https://github.com/jusu9882-a11y/12"
echo "  Source:        Open-source project repository"
echo
echo "12Droid is developed as part of the JUSU TECH TEAM (JTT) project."
echo "For source code, issues, and project updates, visit the repository above."
echo "=================================================="
""" 

        val packageInfo = context.packageManager.getPackageInfo(context.packageName, 0)
        val appVersion = packageInfo.versionName ?: "unknown"
        val appVersionCode = if (android.os.Build.VERSION.SDK_INT >= 28) {
            packageInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            packageInfo.versionCode.toLong()
        }.toString()
        val aboutScript = """#!/system/bin/sh
# 12Droid About command. Version values are supplied by the installed app.
set -u

echo "=================================================="
echo "                    12ABOUT"
echo "=================================================="
echo "12Droid - Android development environment"
echo
echo "APPLICATION"
echo "  App name:       12Droid"
echo "  Package:        ${context.packageName}"
echo "  Version:        $appVersion"
echo "  Version code:   $appVersionCode"
echo "  Android:        $(getprop ro.build.version.release 2>/dev/null || echo unknown)"
echo "  API level:      $(getprop ro.build.version.sdk 2>/dev/null || echo unknown)"
echo
echo "ORGANIZATION"
echo "  Company:        JTT (JUSU TECH TEAM)"
echo "  Founder:        FRANCIS JUSU"
echo "  Developer:      FRANCIS JUSU"
echo "  Maintainer:     FRANCIS JUSU"
echo "  Contact:        jusufrancis08@gmail.com"
echo
echo "SOURCE CODE"
echo "  Git hosting:    GitHub"
echo "  Repository:     jusu9882-a11y/12"
echo "  URL:            https://github.com/jusu9882-a11y/12"
echo
echo "BUILT-IN COMMANDS"
for command_name in 12device 12info-background colour color 12about; do
  if command -v "$command_name" >/dev/null 2>&1; then
    printf "  %-18s installed\n" "$command_name"
  else
    printf "  %-18s not found\n" "$command_name"
  fi
done
echo
echo "For source code, issue tracking, and project updates, visit:"
echo "https://github.com/jusu9882-a11y/12"
echo "=================================================="
"""
 
        fun installExecutable(name: String, contents: String) {
            val file = File(bin, name)
            if (!file.exists() || file.readText() != contents) file.writeText(contents)
            check(file.setExecutable(true, true)) {
                "Could not mark the $name command executable."
            }
        }

        installExecutable("12device", deviceScript)
        installExecutable("12info-background", backgroundScript)
        installExecutable("12about", aboutScript)
        installExecutable("colour", colourScript)
        installExecutable("color", colourScript)
        return bin.absolutePath
    }
}
}foreground" "$background"
index=0
for value in ${'$'}palette; do
  printf '\033]4;%s;%s\007' "${'$'}index" "${'$'}value"
  index=$((index + 1))
done
echo "Terminal colour preset ${'$'}choice (${'$'}name) applied."
"""

        val backgroundScript = """#!/system/bin/sh
# 12Droid project, maintainer, developer, and repository information.
set -u

echo "=================================================="
echo "                 12DROID"
echo "       Android IDE and development terminal"
echo "=================================================="
echo
echo "PROJECT INFORMATION"
echo "  Product:       12Droid"
echo "  Parent project: 12"
echo "  Purpose:       Native Android IDE and development terminal"
echo "  Platform:      Android"
echo
echo "ORGANIZATION"
echo "  Company:       JTT (JUSU TECH TEAM)"
echo "  Founder:       FRANCIS JUSU"
echo "  Maintainer:    FRANCIS JUSU"
echo "  Developer:     FRANCIS JUSU"
echo "  Contact:       jusufrancis08@gmail.com"
echo
echo "GIT / SOURCE CODE"
echo "  Hosting:       GitHub"
echo "  Repository:    jusu9882-a11y/12"
echo "  URL:           https://github.com/jusu9882-a11y/12"
echo "  Source:        Open-source project repository"
echo
echo "12Droid is developed as part of the JUSU TECH TEAM (JTT) project."
echo "For source code, issues, and project updates, visit the repository above."
echo "=================================================="
""" 

        val packageInfo = context.packageManager.getPackageInfo(context.packageName, 0)
        val appVersion = packageInfo.versionName ?: "unknown"
        val appVersionCode = if (android.os.Build.VERSION.SDK_INT >= 28) {
            packageInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            packageInfo.versionCode.toLong()
        }.toString()
        val aboutScript = """#!/system/bin/sh
# 12Droid About command. Version values are supplied by the installed app.
set -u

echo "=================================================="
echo "                    12ABOUT"
echo "=================================================="
echo "12Droid - Android development environment"
echo
echo "APPLICATION"
echo "  App name:       12Droid"
echo "  Package:        ${context.packageName}"
echo "  Version:        $appVersion"
echo "  Version code:   $appVersionCode"
echo "  Android:        $(getprop ro.build.version.release 2>/dev/null || echo unknown)"
echo "  API level:      $(getprop ro.build.version.sdk 2>/dev/null || echo unknown)"
echo
echo "ORGANIZATION"
echo "  Company:        JTT (JUSU TECH TEAM)"
echo "  Founder:        FRANCIS JUSU"
echo "  Developer:      FRANCIS JUSU"
echo "  Maintainer:     FRANCIS JUSU"
echo "  Contact:        jusufrancis08@gmail.com"
echo
echo "SOURCE CODE"
echo "  Git hosting:    GitHub"
echo "  Repository:     jusu9882-a11y/12"
echo "  URL:            https://github.com/jusu9882-a11y/12"
echo
echo "BUILT-IN COMMANDS"
for command_name in 12device 12info-background colour color 12about; do
  if command -v "$command_name" >/dev/null 2>&1; then
    printf "  %-18s installed\n" "$command_name"
  else
    printf "  %-18s not found\n" "$command_name"
  fi
done
echo
echo "For source code, issue tracking, and project updates, visit:"
echo "https://github.com/jusu9882-a11y/12"
echo "=================================================="
"""
 
        fun installExecutable(name: String, contents: String) {
            val file = File(bin, name)
            if (!file.exists() || file.readText() != contents) file.writeText(contents)
            check(file.setExecutable(true, true)) {
                "Could not mark the $name command executable."
            }
        }

        installExecutable("12device", deviceScript)
        installExecutable("12info-background", backgroundScript)
        installExecutable("12about", aboutScript)
        installExecutable("colour", colourScript)
        installExecutable("color", colourScript)
        return bin.absolutePath
    }
}
}background"
index=0
for value in ${'$'}palette; do
  printf '\033]4;%s;%s\007' "${'$'}index" "${'$'}value"
  index=$((index + 1))
done
echo "Terminal colour preset ${'$'}choice (${'$'}name) applied."
"""

        val backgroundScript = """#!/system/bin/sh
# 12Droid project, maintainer, developer, and repository information.
set -u

echo "=================================================="
echo "                 12DROID"
echo "       Android IDE and development terminal"
echo "=================================================="
echo
echo "PROJECT INFORMATION"
echo "  Product:       12Droid"
echo "  Parent project: 12"
echo "  Purpose:       Native Android IDE and development terminal"
echo "  Platform:      Android"
echo
echo "ORGANIZATION"
echo "  Company:       JTT (JUSU TECH TEAM)"
echo "  Founder:       FRANCIS JUSU"
echo "  Maintainer:    FRANCIS JUSU"
echo "  Developer:     FRANCIS JUSU"
echo "  Contact:       jusufrancis08@gmail.com"
echo
echo "GIT / SOURCE CODE"
echo "  Hosting:       GitHub"
echo "  Repository:    jusu9882-a11y/12"
echo "  URL:           https://github.com/jusu9882-a11y/12"
echo "  Source:        Open-source project repository"
echo
echo "12Droid is developed as part of the JUSU TECH TEAM (JTT) project."
echo "For source code, issues, and project updates, visit the repository above."
echo "=================================================="
""" 

        val packageInfo = context.packageManager.getPackageInfo(context.packageName, 0)
        val appVersion = packageInfo.versionName ?: "unknown"
        val appVersionCode = if (android.os.Build.VERSION.SDK_INT >= 28) {
            packageInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            packageInfo.versionCode.toLong()
        }.toString()
        val aboutScript = """#!/system/bin/sh
# 12Droid About command. Version values are supplied by the installed app.
set -u

echo "=================================================="
echo "                    12ABOUT"
echo "=================================================="
echo "12Droid - Android development environment"
echo
echo "APPLICATION"
echo "  App name:       12Droid"
echo "  Package:        ${context.packageName}"
echo "  Version:        $appVersion"
echo "  Version code:   $appVersionCode"
echo "  Android:        $(getprop ro.build.version.release 2>/dev/null || echo unknown)"
echo "  API level:      $(getprop ro.build.version.sdk 2>/dev/null || echo unknown)"
echo
echo "ORGANIZATION"
echo "  Company:        JTT (JUSU TECH TEAM)"
echo "  Founder:        FRANCIS JUSU"
echo "  Developer:      FRANCIS JUSU"
echo "  Maintainer:     FRANCIS JUSU"
echo "  Contact:        jusufrancis08@gmail.com"
echo
echo "SOURCE CODE"
echo "  Git hosting:    GitHub"
echo "  Repository:     jusu9882-a11y/12"
echo "  URL:            https://github.com/jusu9882-a11y/12"
echo
echo "BUILT-IN COMMANDS"
for command_name in 12device 12info-background colour color 12about; do
  if command -v "$command_name" >/dev/null 2>&1; then
    printf "  %-18s installed\n" "$command_name"
  else
    printf "  %-18s not found\n" "$command_name"
  fi
done
echo
echo "For source code, issue tracking, and project updates, visit:"
echo "https://github.com/jusu9882-a11y/12"
echo "=================================================="
"""
 
        fun installExecutable(name: String, contents: String) {
            val file = File(bin, name)
            if (!file.exists() || file.readText() != contents) file.writeText(contents)
            check(file.setExecutable(true, true)) {
                "Could not mark the $name command executable."
            }
        }

        installExecutable("12device", deviceScript)
        installExecutable("12info-background", backgroundScript)
        installExecutable("12about", aboutScript)
        installExecutable("colour", colourScript)
        installExecutable("color", colourScript)
        return bin.absolutePath
    }
}
}foreground" "$background"
index=0
for value in ${'$'}palette; do
  printf '\033]4;%s;%s\007' "${'$'}index" "${'$'}value"
  index=$((index + 1))
done
echo "Terminal colour preset ${'$'}choice (${'$'}name) applied."
"""

        val backgroundScript = """#!/system/bin/sh
# 12Droid project, maintainer, developer, and repository information.
set -u

echo "=================================================="
echo "                 12DROID"
echo "       Android IDE and development terminal"
echo "=================================================="
echo
echo "PROJECT INFORMATION"
echo "  Product:       12Droid"
echo "  Parent project: 12"
echo "  Purpose:       Native Android IDE and development terminal"
echo "  Platform:      Android"
echo
echo "ORGANIZATION"
echo "  Company:       JTT (JUSU TECH TEAM)"
echo "  Founder:       FRANCIS JUSU"
echo "  Maintainer:    FRANCIS JUSU"
echo "  Developer:     FRANCIS JUSU"
echo "  Contact:       jusufrancis08@gmail.com"
echo
echo "GIT / SOURCE CODE"
echo "  Hosting:       GitHub"
echo "  Repository:    jusu9882-a11y/12"
echo "  URL:           https://github.com/jusu9882-a11y/12"
echo "  Source:        Open-source project repository"
echo
echo "12Droid is developed as part of the JUSU TECH TEAM (JTT) project."
echo "For source code, issues, and project updates, visit the repository above."
echo "=================================================="
""" 

        val packageInfo = context.packageManager.getPackageInfo(context.packageName, 0)
        val appVersion = packageInfo.versionName ?: "unknown"
        val appVersionCode = if (android.os.Build.VERSION.SDK_INT >= 28) {
            packageInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            packageInfo.versionCode.toLong()
        }.toString()
        val aboutScript = """#!/system/bin/sh
# 12Droid About command. Version values are supplied by the installed app.
set -u

echo "=================================================="
echo "                    12ABOUT"
echo "=================================================="
echo "12Droid - Android development environment"
echo
echo "APPLICATION"
echo "  App name:       12Droid"
echo "  Package:        ${context.packageName}"
echo "  Version:        $appVersion"
echo "  Version code:   $appVersionCode"
echo "  Android:        $(getprop ro.build.version.release 2>/dev/null || echo unknown)"
echo "  API level:      $(getprop ro.build.version.sdk 2>/dev/null || echo unknown)"
echo
echo "ORGANIZATION"
echo "  Company:        JTT (JUSU TECH TEAM)"
echo "  Founder:        FRANCIS JUSU"
echo "  Developer:      FRANCIS JUSU"
echo "  Maintainer:     FRANCIS JUSU"
echo "  Contact:        jusufrancis08@gmail.com"
echo
echo "SOURCE CODE"
echo "  Git hosting:    GitHub"
echo "  Repository:     jusu9882-a11y/12"
echo "  URL:            https://github.com/jusu9882-a11y/12"
echo
echo "BUILT-IN COMMANDS"
for command_name in 12device 12info-background colour color 12about; do
  if command -v "$command_name" >/dev/null 2>&1; then
    printf "  %-18s installed\n" "$command_name"
  else
    printf "  %-18s not found\n" "$command_name"
  fi
done
echo
echo "For source code, issue tracking, and project updates, visit:"
echo "https://github.com/jusu9882-a11y/12"
echo "=================================================="
"""
 
        fun installExecutable(name: String, contents: String) {
            val file = File(bin, name)
            if (!file.exists() || file.readText() != contents) file.writeText(contents)
            check(file.setExecutable(true, true)) {
                "Could not mark the $name command executable."
            }
        }

        installExecutable("12device", deviceScript)
        installExecutable("12info-background", backgroundScript)
        installExecutable("12about", aboutScript)
        installExecutable("colour", colourScript)
        installExecutable("color", colourScript)
        return bin.absolutePath
    }
}
}palette; do
  printf '\033]4;%s;%s\007' "${'$'}index" "${'$'}value"
  index=$((index + 1))
done
echo "Terminal colour preset ${'$'}choice (${'$'}name) applied."
"""

        val backgroundScript = """#!/system/bin/sh
# 12Droid project, maintainer, developer, and repository information.
set -u

echo "=================================================="
echo "                 12DROID"
echo "       Android IDE and development terminal"
echo "=================================================="
echo
echo "PROJECT INFORMATION"
echo "  Product:       12Droid"
echo "  Parent project: 12"
echo "  Purpose:       Native Android IDE and development terminal"
echo "  Platform:      Android"
echo
echo "ORGANIZATION"
echo "  Company:       JTT (JUSU TECH TEAM)"
echo "  Founder:       FRANCIS JUSU"
echo "  Maintainer:    FRANCIS JUSU"
echo "  Developer:     FRANCIS JUSU"
echo "  Contact:       jusufrancis08@gmail.com"
echo
echo "GIT / SOURCE CODE"
echo "  Hosting:       GitHub"
echo "  Repository:    jusu9882-a11y/12"
echo "  URL:           https://github.com/jusu9882-a11y/12"
echo "  Source:        Open-source project repository"
echo
echo "12Droid is developed as part of the JUSU TECH TEAM (JTT) project."
echo "For source code, issues, and project updates, visit the repository above."
echo "=================================================="
""" 

        val packageInfo = context.packageManager.getPackageInfo(context.packageName, 0)
        val appVersion = packageInfo.versionName ?: "unknown"
        val appVersionCode = if (android.os.Build.VERSION.SDK_INT >= 28) {
            packageInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            packageInfo.versionCode.toLong()
        }.toString()
        val aboutScript = """#!/system/bin/sh
# 12Droid About command. Version values are supplied by the installed app.
set -u

echo "=================================================="
echo "                    12ABOUT"
echo "=================================================="
echo "12Droid - Android development environment"
echo
echo "APPLICATION"
echo "  App name:       12Droid"
echo "  Package:        ${context.packageName}"
echo "  Version:        $appVersion"
echo "  Version code:   $appVersionCode"
echo "  Android:        $(getprop ro.build.version.release 2>/dev/null || echo unknown)"
echo "  API level:      $(getprop ro.build.version.sdk 2>/dev/null || echo unknown)"
echo
echo "ORGANIZATION"
echo "  Company:        JTT (JUSU TECH TEAM)"
echo "  Founder:        FRANCIS JUSU"
echo "  Developer:      FRANCIS JUSU"
echo "  Maintainer:     FRANCIS JUSU"
echo "  Contact:        jusufrancis08@gmail.com"
echo
echo "SOURCE CODE"
echo "  Git hosting:    GitHub"
echo "  Repository:     jusu9882-a11y/12"
echo "  URL:            https://github.com/jusu9882-a11y/12"
echo
echo "BUILT-IN COMMANDS"
for command_name in 12device 12info-background colour color 12about; do
  if command -v "$command_name" >/dev/null 2>&1; then
    printf "  %-18s installed\n" "$command_name"
  else
    printf "  %-18s not found\n" "$command_name"
  fi
done
echo
echo "For source code, issue tracking, and project updates, visit:"
echo "https://github.com/jusu9882-a11y/12"
echo "=================================================="
"""
 
        fun installExecutable(name: String, contents: String) {
            val file = File(bin, name)
            if (!file.exists() || file.readText() != contents) file.writeText(contents)
            check(file.setExecutable(true, true)) {
                "Could not mark the $name command executable."
            }
        }

        installExecutable("12device", deviceScript)
        installExecutable("12info-background", backgroundScript)
        installExecutable("12about", aboutScript)
        installExecutable("colour", colourScript)
        installExecutable("color", colourScript)
        return bin.absolutePath
    }
}
}foreground" "$background"
index=0
for value in ${'$'}palette; do
  printf '\033]4;%s;%s\007' "${'$'}index" "${'$'}value"
  index=$((index + 1))
done
echo "Terminal colour preset ${'$'}choice (${'$'}name) applied."
"""

        val backgroundScript = """#!/system/bin/sh
# 12Droid project, maintainer, developer, and repository information.
set -u

echo "=================================================="
echo "                 12DROID"
echo "       Android IDE and development terminal"
echo "=================================================="
echo
echo "PROJECT INFORMATION"
echo "  Product:       12Droid"
echo "  Parent project: 12"
echo "  Purpose:       Native Android IDE and development terminal"
echo "  Platform:      Android"
echo
echo "ORGANIZATION"
echo "  Company:       JTT (JUSU TECH TEAM)"
echo "  Founder:       FRANCIS JUSU"
echo "  Maintainer:    FRANCIS JUSU"
echo "  Developer:     FRANCIS JUSU"
echo "  Contact:       jusufrancis08@gmail.com"
echo
echo "GIT / SOURCE CODE"
echo "  Hosting:       GitHub"
echo "  Repository:    jusu9882-a11y/12"
echo "  URL:           https://github.com/jusu9882-a11y/12"
echo "  Source:        Open-source project repository"
echo
echo "12Droid is developed as part of the JUSU TECH TEAM (JTT) project."
echo "For source code, issues, and project updates, visit the repository above."
echo "=================================================="
""" 

        val packageInfo = context.packageManager.getPackageInfo(context.packageName, 0)
        val appVersion = packageInfo.versionName ?: "unknown"
        val appVersionCode = if (android.os.Build.VERSION.SDK_INT >= 28) {
            packageInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            packageInfo.versionCode.toLong()
        }.toString()
        val aboutScript = """#!/system/bin/sh
# 12Droid About command. Version values are supplied by the installed app.
set -u

echo "=================================================="
echo "                    12ABOUT"
echo "=================================================="
echo "12Droid - Android development environment"
echo
echo "APPLICATION"
echo "  App name:       12Droid"
echo "  Package:        ${context.packageName}"
echo "  Version:        $appVersion"
echo "  Version code:   $appVersionCode"
echo "  Android:        $(getprop ro.build.version.release 2>/dev/null || echo unknown)"
echo "  API level:      $(getprop ro.build.version.sdk 2>/dev/null || echo unknown)"
echo
echo "ORGANIZATION"
echo "  Company:        JTT (JUSU TECH TEAM)"
echo "  Founder:        FRANCIS JUSU"
echo "  Developer:      FRANCIS JUSU"
echo "  Maintainer:     FRANCIS JUSU"
echo "  Contact:        jusufrancis08@gmail.com"
echo
echo "SOURCE CODE"
echo "  Git hosting:    GitHub"
echo "  Repository:     jusu9882-a11y/12"
echo "  URL:            https://github.com/jusu9882-a11y/12"
echo
echo "BUILT-IN COMMANDS"
for command_name in 12device 12info-background colour color 12about; do
  if command -v "$command_name" >/dev/null 2>&1; then
    printf "  %-18s installed\n" "$command_name"
  else
    printf "  %-18s not found\n" "$command_name"
  fi
done
echo
echo "For source code, issue tracking, and project updates, visit:"
echo "https://github.com/jusu9882-a11y/12"
echo "=================================================="
"""
 
        fun installExecutable(name: String, contents: String) {
            val file = File(bin, name)
            if (!file.exists() || file.readText() != contents) file.writeText(contents)
            check(file.setExecutable(true, true)) {
                "Could not mark the $name command executable."
            }
        }

        installExecutable("12device", deviceScript)
        installExecutable("12info-background", backgroundScript)
        installExecutable("12about", aboutScript)
        installExecutable("colour", colourScript)
        installExecutable("color", colourScript)
        return bin.absolutePath
    }
}
}background"
index=0
for value in ${'$'}palette; do
  printf '\033]4;%s;%s\007' "${'$'}index" "${'$'}value"
  index=$((index + 1))
done
echo "Terminal colour preset ${'$'}choice (${'$'}name) applied."
"""

        val backgroundScript = """#!/system/bin/sh
# 12Droid project, maintainer, developer, and repository information.
set -u

echo "=================================================="
echo "                 12DROID"
echo "       Android IDE and development terminal"
echo "=================================================="
echo
echo "PROJECT INFORMATION"
echo "  Product:       12Droid"
echo "  Parent project: 12"
echo "  Purpose:       Native Android IDE and development terminal"
echo "  Platform:      Android"
echo
echo "ORGANIZATION"
echo "  Company:       JTT (JUSU TECH TEAM)"
echo "  Founder:       FRANCIS JUSU"
echo "  Maintainer:    FRANCIS JUSU"
echo "  Developer:     FRANCIS JUSU"
echo "  Contact:       jusufrancis08@gmail.com"
echo
echo "GIT / SOURCE CODE"
echo "  Hosting:       GitHub"
echo "  Repository:    jusu9882-a11y/12"
echo "  URL:           https://github.com/jusu9882-a11y/12"
echo "  Source:        Open-source project repository"
echo
echo "12Droid is developed as part of the JUSU TECH TEAM (JTT) project."
echo "For source code, issues, and project updates, visit the repository above."
echo "=================================================="
""" 

        val packageInfo = context.packageManager.getPackageInfo(context.packageName, 0)
        val appVersion = packageInfo.versionName ?: "unknown"
        val appVersionCode = if (android.os.Build.VERSION.SDK_INT >= 28) {
            packageInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            packageInfo.versionCode.toLong()
        }.toString()
        val aboutScript = """#!/system/bin/sh
# 12Droid About command. Version values are supplied by the installed app.
set -u

echo "=================================================="
echo "                    12ABOUT"
echo "=================================================="
echo "12Droid - Android development environment"
echo
echo "APPLICATION"
echo "  App name:       12Droid"
echo "  Package:        ${context.packageName}"
echo "  Version:        $appVersion"
echo "  Version code:   $appVersionCode"
echo "  Android:        $(getprop ro.build.version.release 2>/dev/null || echo unknown)"
echo "  API level:      $(getprop ro.build.version.sdk 2>/dev/null || echo unknown)"
echo
echo "ORGANIZATION"
echo "  Company:        JTT (JUSU TECH TEAM)"
echo "  Founder:        FRANCIS JUSU"
echo "  Developer:      FRANCIS JUSU"
echo "  Maintainer:     FRANCIS JUSU"
echo "  Contact:        jusufrancis08@gmail.com"
echo
echo "SOURCE CODE"
echo "  Git hosting:    GitHub"
echo "  Repository:     jusu9882-a11y/12"
echo "  URL:            https://github.com/jusu9882-a11y/12"
echo
echo "BUILT-IN COMMANDS"
for command_name in 12device 12info-background colour color 12about; do
  if command -v "$command_name" >/dev/null 2>&1; then
    printf "  %-18s installed\n" "$command_name"
  else
    printf "  %-18s not found\n" "$command_name"
  fi
done
echo
echo "For source code, issue tracking, and project updates, visit:"
echo "https://github.com/jusu9882-a11y/12"
echo "=================================================="
"""
 
        fun installExecutable(name: String, contents: String) {
            val file = File(bin, name)
            if (!file.exists() || file.readText() != contents) file.writeText(contents)
            check(file.setExecutable(true, true)) {
                "Could not mark the $name command executable."
            }
        }

        installExecutable("12device", deviceScript)
        installExecutable("12info-background", backgroundScript)
        installExecutable("12about", aboutScript)
        installExecutable("colour", colourScript)
        installExecutable("color", colourScript)
        return bin.absolutePath
    }
}
}foreground" "$background"
index=0
for value in ${'$'}palette; do
  printf '\033]4;%s;%s\007' "${'$'}index" "${'$'}value"
  index=$((index + 1))
done
echo "Terminal colour preset ${'$'}choice (${'$'}name) applied."
"""

        val backgroundScript = """#!/system/bin/sh
# 12Droid project, maintainer, developer, and repository information.
set -u

echo "=================================================="
echo "                 12DROID"
echo "       Android IDE and development terminal"
echo "=================================================="
echo
echo "PROJECT INFORMATION"
echo "  Product:       12Droid"
echo "  Parent project: 12"
echo "  Purpose:       Native Android IDE and development terminal"
echo "  Platform:      Android"
echo
echo "ORGANIZATION"
echo "  Company:       JTT (JUSU TECH TEAM)"
echo "  Founder:       FRANCIS JUSU"
echo "  Maintainer:    FRANCIS JUSU"
echo "  Developer:     FRANCIS JUSU"
echo "  Contact:       jusufrancis08@gmail.com"
echo
echo "GIT / SOURCE CODE"
echo "  Hosting:       GitHub"
echo "  Repository:    jusu9882-a11y/12"
echo "  URL:           https://github.com/jusu9882-a11y/12"
echo "  Source:        Open-source project repository"
echo
echo "12Droid is developed as part of the JUSU TECH TEAM (JTT) project."
echo "For source code, issues, and project updates, visit the repository above."
echo "=================================================="
""" 

        val packageInfo = context.packageManager.getPackageInfo(context.packageName, 0)
        val appVersion = packageInfo.versionName ?: "unknown"
        val appVersionCode = if (android.os.Build.VERSION.SDK_INT >= 28) {
            packageInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            packageInfo.versionCode.toLong()
        }.toString()
        val aboutScript = """#!/system/bin/sh
# 12Droid About command. Version values are supplied by the installed app.
set -u

echo "=================================================="
echo "                    12ABOUT"
echo "=================================================="
echo "12Droid - Android development environment"
echo
echo "APPLICATION"
echo "  App name:       12Droid"
echo "  Package:        ${context.packageName}"
echo "  Version:        $appVersion"
echo "  Version code:   $appVersionCode"
echo "  Android:        $(getprop ro.build.version.release 2>/dev/null || echo unknown)"
echo "  API level:      $(getprop ro.build.version.sdk 2>/dev/null || echo unknown)"
echo
echo "ORGANIZATION"
echo "  Company:        JTT (JUSU TECH TEAM)"
echo "  Founder:        FRANCIS JUSU"
echo "  Developer:      FRANCIS JUSU"
echo "  Maintainer:     FRANCIS JUSU"
echo "  Contact:        jusufrancis08@gmail.com"
echo
echo "SOURCE CODE"
echo "  Git hosting:    GitHub"
echo "  Repository:     jusu9882-a11y/12"
echo "  URL:            https://github.com/jusu9882-a11y/12"
echo
echo "BUILT-IN COMMANDS"
for command_name in 12device 12info-background colour color 12about; do
  if command -v "$command_name" >/dev/null 2>&1; then
    printf "  %-18s installed\n" "$command_name"
  else
    printf "  %-18s not found\n" "$command_name"
  fi
done
echo
echo "For source code, issue tracking, and project updates, visit:"
echo "https://github.com/jusu9882-a11y/12"
echo "=================================================="
"""
 
        fun installExecutable(name: String, contents: String) {
            val file = File(bin, name)
            if (!file.exists() || file.readText() != contents) file.writeText(contents)
            check(file.setExecutable(true, true)) {
                "Could not mark the $name command executable."
            }
        }

        installExecutable("12device", deviceScript)
        installExecutable("12info-background", backgroundScript)
        installExecutable("12about", aboutScript)
        installExecutable("colour", colourScript)
        installExecutable("color", colourScript)
        return bin.absolutePath
    }
}
}index" "${'
  index=$((index + 1))
done
echo "Terminal colour preset ${'$'}choice (${'$'}name) applied."
"""

        val backgroundScript = """#!/system/bin/sh
# 12Droid project, maintainer, developer, and repository information.
set -u

echo "=================================================="
echo "                 12DROID"
echo "       Android IDE and development terminal"
echo "=================================================="
echo
echo "PROJECT INFORMATION"
echo "  Product:       12Droid"
echo "  Parent project: 12"
echo "  Purpose:       Native Android IDE and development terminal"
echo "  Platform:      Android"
echo
echo "ORGANIZATION"
echo "  Company:       JTT (JUSU TECH TEAM)"
echo "  Founder:       FRANCIS JUSU"
echo "  Maintainer:    FRANCIS JUSU"
echo "  Developer:     FRANCIS JUSU"
echo "  Contact:       jusufrancis08@gmail.com"
echo
echo "GIT / SOURCE CODE"
echo "  Hosting:       GitHub"
echo "  Repository:    jusu9882-a11y/12"
echo "  URL:           https://github.com/jusu9882-a11y/12"
echo "  Source:        Open-source project repository"
echo
echo "12Droid is developed as part of the JUSU TECH TEAM (JTT) project."
echo "For source code, issues, and project updates, visit the repository above."
echo "=================================================="
""" 

        val packageInfo = context.packageManager.getPackageInfo(context.packageName, 0)
        val appVersion = packageInfo.versionName ?: "unknown"
        val appVersionCode = if (android.os.Build.VERSION.SDK_INT >= 28) {
            packageInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            packageInfo.versionCode.toLong()
        }.toString()
        val aboutScript = """#!/system/bin/sh
# 12Droid About command. Version values are supplied by the installed app.
set -u

echo "=================================================="
echo "                    12ABOUT"
echo "=================================================="
echo "12Droid - Android development environment"
echo
echo "APPLICATION"
echo "  App name:       12Droid"
echo "  Package:        ${context.packageName}"
echo "  Version:        $appVersion"
echo "  Version code:   $appVersionCode"
echo "  Android:        $(getprop ro.build.version.release 2>/dev/null || echo unknown)"
echo "  API level:      $(getprop ro.build.version.sdk 2>/dev/null || echo unknown)"
echo
echo "ORGANIZATION"
echo "  Company:        JTT (JUSU TECH TEAM)"
echo "  Founder:        FRANCIS JUSU"
echo "  Developer:      FRANCIS JUSU"
echo "  Maintainer:     FRANCIS JUSU"
echo "  Contact:        jusufrancis08@gmail.com"
echo
echo "SOURCE CODE"
echo "  Git hosting:    GitHub"
echo "  Repository:     jusu9882-a11y/12"
echo "  URL:            https://github.com/jusu9882-a11y/12"
echo
echo "BUILT-IN COMMANDS"
for command_name in 12device 12info-background colour color 12about; do
  if command -v "$command_name" >/dev/null 2>&1; then
    printf "  %-18s installed\n" "$command_name"
  else
    printf "  %-18s not found\n" "$command_name"
  fi
done
echo
echo "For source code, issue tracking, and project updates, visit:"
echo "https://github.com/jusu9882-a11y/12"
echo "=================================================="
"""
 
        fun installExecutable(name: String, contents: String) {
            val file = File(bin, name)
            if (!file.exists() || file.readText() != contents) file.writeText(contents)
            check(file.setExecutable(true, true)) {
                "Could not mark the $name command executable."
            }
        }

        installExecutable("12device", deviceScript)
        installExecutable("12info-background", backgroundScript)
        installExecutable("12about", aboutScript)
        installExecutable("colour", colourScript)
        installExecutable("color", colourScript)
        return bin.absolutePath
    }
}
}foreground" "$background"
index=0
for value in ${'$'}palette; do
  printf '\033]4;%s;%s\007' "${'$'}index" "${'$'}value"
  index=$((index + 1))
done
echo "Terminal colour preset ${'$'}choice (${'$'}name) applied."
"""

        val backgroundScript = """#!/system/bin/sh
# 12Droid project, maintainer, developer, and repository information.
set -u

echo "=================================================="
echo "                 12DROID"
echo "       Android IDE and development terminal"
echo "=================================================="
echo
echo "PROJECT INFORMATION"
echo "  Product:       12Droid"
echo "  Parent project: 12"
echo "  Purpose:       Native Android IDE and development terminal"
echo "  Platform:      Android"
echo
echo "ORGANIZATION"
echo "  Company:       JTT (JUSU TECH TEAM)"
echo "  Founder:       FRANCIS JUSU"
echo "  Maintainer:    FRANCIS JUSU"
echo "  Developer:     FRANCIS JUSU"
echo "  Contact:       jusufrancis08@gmail.com"
echo
echo "GIT / SOURCE CODE"
echo "  Hosting:       GitHub"
echo "  Repository:    jusu9882-a11y/12"
echo "  URL:           https://github.com/jusu9882-a11y/12"
echo "  Source:        Open-source project repository"
echo
echo "12Droid is developed as part of the JUSU TECH TEAM (JTT) project."
echo "For source code, issues, and project updates, visit the repository above."
echo "=================================================="
""" 

        val packageInfo = context.packageManager.getPackageInfo(context.packageName, 0)
        val appVersion = packageInfo.versionName ?: "unknown"
        val appVersionCode = if (android.os.Build.VERSION.SDK_INT >= 28) {
            packageInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            packageInfo.versionCode.toLong()
        }.toString()
        val aboutScript = """#!/system/bin/sh
# 12Droid About command. Version values are supplied by the installed app.
set -u

echo "=================================================="
echo "                    12ABOUT"
echo "=================================================="
echo "12Droid - Android development environment"
echo
echo "APPLICATION"
echo "  App name:       12Droid"
echo "  Package:        ${context.packageName}"
echo "  Version:        $appVersion"
echo "  Version code:   $appVersionCode"
echo "  Android:        $(getprop ro.build.version.release 2>/dev/null || echo unknown)"
echo "  API level:      $(getprop ro.build.version.sdk 2>/dev/null || echo unknown)"
echo
echo "ORGANIZATION"
echo "  Company:        JTT (JUSU TECH TEAM)"
echo "  Founder:        FRANCIS JUSU"
echo "  Developer:      FRANCIS JUSU"
echo "  Maintainer:     FRANCIS JUSU"
echo "  Contact:        jusufrancis08@gmail.com"
echo
echo "SOURCE CODE"
echo "  Git hosting:    GitHub"
echo "  Repository:     jusu9882-a11y/12"
echo "  URL:            https://github.com/jusu9882-a11y/12"
echo
echo "BUILT-IN COMMANDS"
for command_name in 12device 12info-background colour color 12about; do
  if command -v "$command_name" >/dev/null 2>&1; then
    printf "  %-18s installed\n" "$command_name"
  else
    printf "  %-18s not found\n" "$command_name"
  fi
done
echo
echo "For source code, issue tracking, and project updates, visit:"
echo "https://github.com/jusu9882-a11y/12"
echo "=================================================="
"""
 
        fun installExecutable(name: String, contents: String) {
            val file = File(bin, name)
            if (!file.exists() || file.readText() != contents) file.writeText(contents)
            check(file.setExecutable(true, true)) {
                "Could not mark the $name command executable."
            }
        }

        installExecutable("12device", deviceScript)
        installExecutable("12info-background", backgroundScript)
        installExecutable("12about", aboutScript)
        installExecutable("colour", colourScript)
        installExecutable("color", colourScript)
        return bin.absolutePath
    }
}
}background"
index=0
for value in ${'$'}palette; do
  printf '\033]4;%s;%s\007' "${'$'}index" "${'$'}value"
  index=$((index + 1))
done
echo "Terminal colour preset ${'$'}choice (${'$'}name) applied."
"""

        val backgroundScript = """#!/system/bin/sh
# 12Droid project, maintainer, developer, and repository information.
set -u

echo "=================================================="
echo "                 12DROID"
echo "       Android IDE and development terminal"
echo "=================================================="
echo
echo "PROJECT INFORMATION"
echo "  Product:       12Droid"
echo "  Parent project: 12"
echo "  Purpose:       Native Android IDE and development terminal"
echo "  Platform:      Android"
echo
echo "ORGANIZATION"
echo "  Company:       JTT (JUSU TECH TEAM)"
echo "  Founder:       FRANCIS JUSU"
echo "  Maintainer:    FRANCIS JUSU"
echo "  Developer:     FRANCIS JUSU"
echo "  Contact:       jusufrancis08@gmail.com"
echo
echo "GIT / SOURCE CODE"
echo "  Hosting:       GitHub"
echo "  Repository:    jusu9882-a11y/12"
echo "  URL:           https://github.com/jusu9882-a11y/12"
echo "  Source:        Open-source project repository"
echo
echo "12Droid is developed as part of the JUSU TECH TEAM (JTT) project."
echo "For source code, issues, and project updates, visit the repository above."
echo "=================================================="
""" 

        val packageInfo = context.packageManager.getPackageInfo(context.packageName, 0)
        val appVersion = packageInfo.versionName ?: "unknown"
        val appVersionCode = if (android.os.Build.VERSION.SDK_INT >= 28) {
            packageInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            packageInfo.versionCode.toLong()
        }.toString()
        val aboutScript = """#!/system/bin/sh
# 12Droid About command. Version values are supplied by the installed app.
set -u

echo "=================================================="
echo "                    12ABOUT"
echo "=================================================="
echo "12Droid - Android development environment"
echo
echo "APPLICATION"
echo "  App name:       12Droid"
echo "  Package:        ${context.packageName}"
echo "  Version:        $appVersion"
echo "  Version code:   $appVersionCode"
echo "  Android:        $(getprop ro.build.version.release 2>/dev/null || echo unknown)"
echo "  API level:      $(getprop ro.build.version.sdk 2>/dev/null || echo unknown)"
echo
echo "ORGANIZATION"
echo "  Company:        JTT (JUSU TECH TEAM)"
echo "  Founder:        FRANCIS JUSU"
echo "  Developer:      FRANCIS JUSU"
echo "  Maintainer:     FRANCIS JUSU"
echo "  Contact:        jusufrancis08@gmail.com"
echo
echo "SOURCE CODE"
echo "  Git hosting:    GitHub"
echo "  Repository:     jusu9882-a11y/12"
echo "  URL:            https://github.com/jusu9882-a11y/12"
echo
echo "BUILT-IN COMMANDS"
for command_name in 12device 12info-background colour color 12about; do
  if command -v "$command_name" >/dev/null 2>&1; then
    printf "  %-18s installed\n" "$command_name"
  else
    printf "  %-18s not found\n" "$command_name"
  fi
done
echo
echo "For source code, issue tracking, and project updates, visit:"
echo "https://github.com/jusu9882-a11y/12"
echo "=================================================="
"""
 
        fun installExecutable(name: String, contents: String) {
            val file = File(bin, name)
            if (!file.exists() || file.readText() != contents) file.writeText(contents)
            check(file.setExecutable(true, true)) {
                "Could not mark the $name command executable."
            }
        }

        installExecutable("12device", deviceScript)
        installExecutable("12info-background", backgroundScript)
        installExecutable("12about", aboutScript)
        installExecutable("colour", colourScript)
        installExecutable("color", colourScript)
        return bin.absolutePath
    }
}
}foreground" "$background"
index=0
for value in ${'$'}palette; do
  printf '\033]4;%s;%s\007' "${'$'}index" "${'$'}value"
  index=$((index + 1))
done
echo "Terminal colour preset ${'$'}choice (${'$'}name) applied."
"""

        val backgroundScript = """#!/system/bin/sh
# 12Droid project, maintainer, developer, and repository information.
set -u

echo "=================================================="
echo "                 12DROID"
echo "       Android IDE and development terminal"
echo "=================================================="
echo
echo "PROJECT INFORMATION"
echo "  Product:       12Droid"
echo "  Parent project: 12"
echo "  Purpose:       Native Android IDE and development terminal"
echo "  Platform:      Android"
echo
echo "ORGANIZATION"
echo "  Company:       JTT (JUSU TECH TEAM)"
echo "  Founder:       FRANCIS JUSU"
echo "  Maintainer:    FRANCIS JUSU"
echo "  Developer:     FRANCIS JUSU"
echo "  Contact:       jusufrancis08@gmail.com"
echo
echo "GIT / SOURCE CODE"
echo "  Hosting:       GitHub"
echo "  Repository:    jusu9882-a11y/12"
echo "  URL:           https://github.com/jusu9882-a11y/12"
echo "  Source:        Open-source project repository"
echo
echo "12Droid is developed as part of the JUSU TECH TEAM (JTT) project."
echo "For source code, issues, and project updates, visit the repository above."
echo "=================================================="
""" 

        val packageInfo = context.packageManager.getPackageInfo(context.packageName, 0)
        val appVersion = packageInfo.versionName ?: "unknown"
        val appVersionCode = if (android.os.Build.VERSION.SDK_INT >= 28) {
            packageInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            packageInfo.versionCode.toLong()
        }.toString()
        val aboutScript = """#!/system/bin/sh
# 12Droid About command. Version values are supplied by the installed app.
set -u

echo "=================================================="
echo "                    12ABOUT"
echo "=================================================="
echo "12Droid - Android development environment"
echo
echo "APPLICATION"
echo "  App name:       12Droid"
echo "  Package:        ${context.packageName}"
echo "  Version:        $appVersion"
echo "  Version code:   $appVersionCode"
echo "  Android:        $(getprop ro.build.version.release 2>/dev/null || echo unknown)"
echo "  API level:      $(getprop ro.build.version.sdk 2>/dev/null || echo unknown)"
echo
echo "ORGANIZATION"
echo "  Company:        JTT (JUSU TECH TEAM)"
echo "  Founder:        FRANCIS JUSU"
echo "  Developer:      FRANCIS JUSU"
echo "  Maintainer:     FRANCIS JUSU"
echo "  Contact:        jusufrancis08@gmail.com"
echo
echo "SOURCE CODE"
echo "  Git hosting:    GitHub"
echo "  Repository:     jusu9882-a11y/12"
echo "  URL:            https://github.com/jusu9882-a11y/12"
echo
echo "BUILT-IN COMMANDS"
for command_name in 12device 12info-background colour color 12about; do
  if command -v "$command_name" >/dev/null 2>&1; then
    printf "  %-18s installed\n" "$command_name"
  else
    printf "  %-18s not found\n" "$command_name"
  fi
done
echo
echo "For source code, issue tracking, and project updates, visit:"
echo "https://github.com/jusu9882-a11y/12"
echo "=================================================="
"""
 
        fun installExecutable(name: String, contents: String) {
            val file = File(bin, name)
            if (!file.exists() || file.readText() != contents) file.writeText(contents)
            check(file.setExecutable(true, true)) {
                "Could not mark the $name command executable."
            }
        }

        installExecutable("12device", deviceScript)
        installExecutable("12info-background", backgroundScript)
        installExecutable("12about", aboutScript)
        installExecutable("colour", colourScript)
        installExecutable("color", colourScript)
        return bin.absolutePath
    }
}
}palette; do
  printf '\033]4;%s;%s\007' "${'$'}index" "${'$'}value"
  index=$((index + 1))
done
echo "Terminal colour preset ${'$'}choice (${'$'}name) applied."
"""

        val backgroundScript = """#!/system/bin/sh
# 12Droid project, maintainer, developer, and repository information.
set -u

echo "=================================================="
echo "                 12DROID"
echo "       Android IDE and development terminal"
echo "=================================================="
echo
echo "PROJECT INFORMATION"
echo "  Product:       12Droid"
echo "  Parent project: 12"
echo "  Purpose:       Native Android IDE and development terminal"
echo "  Platform:      Android"
echo
echo "ORGANIZATION"
echo "  Company:       JTT (JUSU TECH TEAM)"
echo "  Founder:       FRANCIS JUSU"
echo "  Maintainer:    FRANCIS JUSU"
echo "  Developer:     FRANCIS JUSU"
echo "  Contact:       jusufrancis08@gmail.com"
echo
echo "GIT / SOURCE CODE"
echo "  Hosting:       GitHub"
echo "  Repository:    jusu9882-a11y/12"
echo "  URL:           https://github.com/jusu9882-a11y/12"
echo "  Source:        Open-source project repository"
echo
echo "12Droid is developed as part of the JUSU TECH TEAM (JTT) project."
echo "For source code, issues, and project updates, visit the repository above."
echo "=================================================="
""" 

        val packageInfo = context.packageManager.getPackageInfo(context.packageName, 0)
        val appVersion = packageInfo.versionName ?: "unknown"
        val appVersionCode = if (android.os.Build.VERSION.SDK_INT >= 28) {
            packageInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            packageInfo.versionCode.toLong()
        }.toString()
        val aboutScript = """#!/system/bin/sh
# 12Droid About command. Version values are supplied by the installed app.
set -u

echo "=================================================="
echo "                    12ABOUT"
echo "=================================================="
echo "12Droid - Android development environment"
echo
echo "APPLICATION"
echo "  App name:       12Droid"
echo "  Package:        ${context.packageName}"
echo "  Version:        $appVersion"
echo "  Version code:   $appVersionCode"
echo "  Android:        $(getprop ro.build.version.release 2>/dev/null || echo unknown)"
echo "  API level:      $(getprop ro.build.version.sdk 2>/dev/null || echo unknown)"
echo
echo "ORGANIZATION"
echo "  Company:        JTT (JUSU TECH TEAM)"
echo "  Founder:        FRANCIS JUSU"
echo "  Developer:      FRANCIS JUSU"
echo "  Maintainer:     FRANCIS JUSU"
echo "  Contact:        jusufrancis08@gmail.com"
echo
echo "SOURCE CODE"
echo "  Git hosting:    GitHub"
echo "  Repository:     jusu9882-a11y/12"
echo "  URL:            https://github.com/jusu9882-a11y/12"
echo
echo "BUILT-IN COMMANDS"
for command_name in 12device 12info-background colour color 12about; do
  if command -v "$command_name" >/dev/null 2>&1; then
    printf "  %-18s installed\n" "$command_name"
  else
    printf "  %-18s not found\n" "$command_name"
  fi
done
echo
echo "For source code, issue tracking, and project updates, visit:"
echo "https://github.com/jusu9882-a11y/12"
echo "=================================================="
"""
 
        fun installExecutable(name: String, contents: String) {
            val file = File(bin, name)
            if (!file.exists() || file.readText() != contents) file.writeText(contents)
            check(file.setExecutable(true, true)) {
                "Could not mark the $name command executable."
            }
        }

        installExecutable("12device", deviceScript)
        installExecutable("12info-background", backgroundScript)
        installExecutable("12about", aboutScript)
        installExecutable("colour", colourScript)
        installExecutable("color", colourScript)
        return bin.absolutePath
    }
}
}foreground" "$background"
index=0
for value in ${'$'}palette; do
  printf '\033]4;%s;%s\007' "${'$'}index" "${'$'}value"
  index=$((index + 1))
done
echo "Terminal colour preset ${'$'}choice (${'$'}name) applied."
"""

        val backgroundScript = """#!/system/bin/sh
# 12Droid project, maintainer, developer, and repository information.
set -u

echo "=================================================="
echo "                 12DROID"
echo "       Android IDE and development terminal"
echo "=================================================="
echo
echo "PROJECT INFORMATION"
echo "  Product:       12Droid"
echo "  Parent project: 12"
echo "  Purpose:       Native Android IDE and development terminal"
echo "  Platform:      Android"
echo
echo "ORGANIZATION"
echo "  Company:       JTT (JUSU TECH TEAM)"
echo "  Founder:       FRANCIS JUSU"
echo "  Maintainer:    FRANCIS JUSU"
echo "  Developer:     FRANCIS JUSU"
echo "  Contact:       jusufrancis08@gmail.com"
echo
echo "GIT / SOURCE CODE"
echo "  Hosting:       GitHub"
echo "  Repository:    jusu9882-a11y/12"
echo "  URL:           https://github.com/jusu9882-a11y/12"
echo "  Source:        Open-source project repository"
echo
echo "12Droid is developed as part of the JUSU TECH TEAM (JTT) project."
echo "For source code, issues, and project updates, visit the repository above."
echo "=================================================="
""" 

        val packageInfo = context.packageManager.getPackageInfo(context.packageName, 0)
        val appVersion = packageInfo.versionName ?: "unknown"
        val appVersionCode = if (android.os.Build.VERSION.SDK_INT >= 28) {
            packageInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            packageInfo.versionCode.toLong()
        }.toString()
        val aboutScript = """#!/system/bin/sh
# 12Droid About command. Version values are supplied by the installed app.
set -u

echo "=================================================="
echo "                    12ABOUT"
echo "=================================================="
echo "12Droid - Android development environment"
echo
echo "APPLICATION"
echo "  App name:       12Droid"
echo "  Package:        ${context.packageName}"
echo "  Version:        $appVersion"
echo "  Version code:   $appVersionCode"
echo "  Android:        $(getprop ro.build.version.release 2>/dev/null || echo unknown)"
echo "  API level:      $(getprop ro.build.version.sdk 2>/dev/null || echo unknown)"
echo
echo "ORGANIZATION"
echo "  Company:        JTT (JUSU TECH TEAM)"
echo "  Founder:        FRANCIS JUSU"
echo "  Developer:      FRANCIS JUSU"
echo "  Maintainer:     FRANCIS JUSU"
echo "  Contact:        jusufrancis08@gmail.com"
echo
echo "SOURCE CODE"
echo "  Git hosting:    GitHub"
echo "  Repository:     jusu9882-a11y/12"
echo "  URL:            https://github.com/jusu9882-a11y/12"
echo
echo "BUILT-IN COMMANDS"
for command_name in 12device 12info-background colour color 12about; do
  if command -v "$command_name" >/dev/null 2>&1; then
    printf "  %-18s installed\n" "$command_name"
  else
    printf "  %-18s not found\n" "$command_name"
  fi
done
echo
echo "For source code, issue tracking, and project updates, visit:"
echo "https://github.com/jusu9882-a11y/12"
echo "=================================================="
"""
 
        fun installExecutable(name: String, contents: String) {
            val file = File(bin, name)
            if (!file.exists() || file.readText() != contents) file.writeText(contents)
            check(file.setExecutable(true, true)) {
                "Could not mark the $name command executable."
            }
        }

        installExecutable("12device", deviceScript)
        installExecutable("12info-background", backgroundScript)
        installExecutable("12about", aboutScript)
        installExecutable("colour", colourScript)
        installExecutable("color", colourScript)
        return bin.absolutePath
    }
}
}background"
index=0
for value in ${'$'}palette; do
  printf '\033]4;%s;%s\007' "${'$'}index" "${'$'}value"
  index=$((index + 1))
done
echo "Terminal colour preset ${'$'}choice (${'$'}name) applied."
"""

        val backgroundScript = """#!/system/bin/sh
# 12Droid project, maintainer, developer, and repository information.
set -u

echo "=================================================="
echo "                 12DROID"
echo "       Android IDE and development terminal"
echo "=================================================="
echo
echo "PROJECT INFORMATION"
echo "  Product:       12Droid"
echo "  Parent project: 12"
echo "  Purpose:       Native Android IDE and development terminal"
echo "  Platform:      Android"
echo
echo "ORGANIZATION"
echo "  Company:       JTT (JUSU TECH TEAM)"
echo "  Founder:       FRANCIS JUSU"
echo "  Maintainer:    FRANCIS JUSU"
echo "  Developer:     FRANCIS JUSU"
echo "  Contact:       jusufrancis08@gmail.com"
echo
echo "GIT / SOURCE CODE"
echo "  Hosting:       GitHub"
echo "  Repository:    jusu9882-a11y/12"
echo "  URL:           https://github.com/jusu9882-a11y/12"
echo "  Source:        Open-source project repository"
echo
echo "12Droid is developed as part of the JUSU TECH TEAM (JTT) project."
echo "For source code, issues, and project updates, visit the repository above."
echo "=================================================="
""" 

        val packageInfo = context.packageManager.getPackageInfo(context.packageName, 0)
        val appVersion = packageInfo.versionName ?: "unknown"
        val appVersionCode = if (android.os.Build.VERSION.SDK_INT >= 28) {
            packageInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            packageInfo.versionCode.toLong()
        }.toString()
        val aboutScript = """#!/system/bin/sh
# 12Droid About command. Version values are supplied by the installed app.
set -u

echo "=================================================="
echo "                    12ABOUT"
echo "=================================================="
echo "12Droid - Android development environment"
echo
echo "APPLICATION"
echo "  App name:       12Droid"
echo "  Package:        ${context.packageName}"
echo "  Version:        $appVersion"
echo "  Version code:   $appVersionCode"
echo "  Android:        $(getprop ro.build.version.release 2>/dev/null || echo unknown)"
echo "  API level:      $(getprop ro.build.version.sdk 2>/dev/null || echo unknown)"
echo
echo "ORGANIZATION"
echo "  Company:        JTT (JUSU TECH TEAM)"
echo "  Founder:        FRANCIS JUSU"
echo "  Developer:      FRANCIS JUSU"
echo "  Maintainer:     FRANCIS JUSU"
echo "  Contact:        jusufrancis08@gmail.com"
echo
echo "SOURCE CODE"
echo "  Git hosting:    GitHub"
echo "  Repository:     jusu9882-a11y/12"
echo "  URL:            https://github.com/jusu9882-a11y/12"
echo
echo "BUILT-IN COMMANDS"
for command_name in 12device 12info-background colour color 12about; do
  if command -v "$command_name" >/dev/null 2>&1; then
    printf "  %-18s installed\n" "$command_name"
  else
    printf "  %-18s not found\n" "$command_name"
  fi
done
echo
echo "For source code, issue tracking, and project updates, visit:"
echo "https://github.com/jusu9882-a11y/12"
echo "=================================================="
"""
 
        fun installExecutable(name: String, contents: String) {
            val file = File(bin, name)
            if (!file.exists() || file.readText() != contents) file.writeText(contents)
            check(file.setExecutable(true, true)) {
                "Could not mark the $name command executable."
            }
        }

        installExecutable("12device", deviceScript)
        installExecutable("12info-background", backgroundScript)
        installExecutable("12about", aboutScript)
        installExecutable("colour", colourScript)
        installExecutable("color", colourScript)
        return bin.absolutePath
    }
}
}foreground" "$background"
index=0
for value in ${'$'}palette; do
  printf '\033]4;%s;%s\007' "${'$'}index" "${'$'}value"
  index=$((index + 1))
done
echo "Terminal colour preset ${'$'}choice (${'$'}name) applied."
"""

        val backgroundScript = """#!/system/bin/sh
# 12Droid project, maintainer, developer, and repository information.
set -u

echo "=================================================="
echo "                 12DROID"
echo "       Android IDE and development terminal"
echo "=================================================="
echo
echo "PROJECT INFORMATION"
echo "  Product:       12Droid"
echo "  Parent project: 12"
echo "  Purpose:       Native Android IDE and development terminal"
echo "  Platform:      Android"
echo
echo "ORGANIZATION"
echo "  Company:       JTT (JUSU TECH TEAM)"
echo "  Founder:       FRANCIS JUSU"
echo "  Maintainer:    FRANCIS JUSU"
echo "  Developer:     FRANCIS JUSU"
echo "  Contact:       jusufrancis08@gmail.com"
echo
echo "GIT / SOURCE CODE"
echo "  Hosting:       GitHub"
echo "  Repository:    jusu9882-a11y/12"
echo "  URL:           https://github.com/jusu9882-a11y/12"
echo "  Source:        Open-source project repository"
echo
echo "12Droid is developed as part of the JUSU TECH TEAM (JTT) project."
echo "For source code, issues, and project updates, visit the repository above."
echo "=================================================="
""" 

        val packageInfo = context.packageManager.getPackageInfo(context.packageName, 0)
        val appVersion = packageInfo.versionName ?: "unknown"
        val appVersionCode = if (android.os.Build.VERSION.SDK_INT >= 28) {
            packageInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            packageInfo.versionCode.toLong()
        }.toString()
        val aboutScript = """#!/system/bin/sh
# 12Droid About command. Version values are supplied by the installed app.
set -u

echo "=================================================="
echo "                    12ABOUT"
echo "=================================================="
echo "12Droid - Android development environment"
echo
echo "APPLICATION"
echo "  App name:       12Droid"
echo "  Package:        ${context.packageName}"
echo "  Version:        $appVersion"
echo "  Version code:   $appVersionCode"
echo "  Android:        $(getprop ro.build.version.release 2>/dev/null || echo unknown)"
echo "  API level:      $(getprop ro.build.version.sdk 2>/dev/null || echo unknown)"
echo
echo "ORGANIZATION"
echo "  Company:        JTT (JUSU TECH TEAM)"
echo "  Founder:        FRANCIS JUSU"
echo "  Developer:      FRANCIS JUSU"
echo "  Maintainer:     FRANCIS JUSU"
echo "  Contact:        jusufrancis08@gmail.com"
echo
echo "SOURCE CODE"
echo "  Git hosting:    GitHub"
echo "  Repository:     jusu9882-a11y/12"
echo "  URL:            https://github.com/jusu9882-a11y/12"
echo
echo "BUILT-IN COMMANDS"
for command_name in 12device 12info-background colour color 12about; do
  if command -v "$command_name" >/dev/null 2>&1; then
    printf "  %-18s installed\n" "$command_name"
  else
    printf "  %-18s not found\n" "$command_name"
  fi
done
echo
echo "For source code, issue tracking, and project updates, visit:"
echo "https://github.com/jusu9882-a11y/12"
echo "=================================================="
"""
 
        fun installExecutable(name: String, contents: String) {
            val file = File(bin, name)
            if (!file.exists() || file.readText() != contents) file.writeText(contents)
            check(file.setExecutable(true, true)) {
                "Could not mark the $name command executable."
            }
        }

        installExecutable("12device", deviceScript)
        installExecutable("12info-background", backgroundScript)
        installExecutable("12about", aboutScript)
        installExecutable("colour", colourScript)
        installExecutable("color", colourScript)
        return bin.absolutePath
    }
}
}value"
  index=$((index + 1))
done
echo "Terminal colour preset ${'$'}choice (${'$'}name) applied."
"""

        val backgroundScript = """#!/system/bin/sh
# 12Droid project, maintainer, developer, and repository information.
set -u

echo "=================================================="
echo "                 12DROID"
echo "       Android IDE and development terminal"
echo "=================================================="
echo
echo "PROJECT INFORMATION"
echo "  Product:       12Droid"
echo "  Parent project: 12"
echo "  Purpose:       Native Android IDE and development terminal"
echo "  Platform:      Android"
echo
echo "ORGANIZATION"
echo "  Company:       JTT (JUSU TECH TEAM)"
echo "  Founder:       FRANCIS JUSU"
echo "  Maintainer:    FRANCIS JUSU"
echo "  Developer:     FRANCIS JUSU"
echo "  Contact:       jusufrancis08@gmail.com"
echo
echo "GIT / SOURCE CODE"
echo "  Hosting:       GitHub"
echo "  Repository:    jusu9882-a11y/12"
echo "  URL:           https://github.com/jusu9882-a11y/12"
echo "  Source:        Open-source project repository"
echo
echo "12Droid is developed as part of the JUSU TECH TEAM (JTT) project."
echo "For source code, issues, and project updates, visit the repository above."
echo "=================================================="
""" 

        val packageInfo = context.packageManager.getPackageInfo(context.packageName, 0)
        val appVersion = packageInfo.versionName ?: "unknown"
        val appVersionCode = if (android.os.Build.VERSION.SDK_INT >= 28) {
            packageInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            packageInfo.versionCode.toLong()
        }.toString()
        val aboutScript = """#!/system/bin/sh
# 12Droid About command. Version values are supplied by the installed app.
set -u

echo "=================================================="
echo "                    12ABOUT"
echo "=================================================="
echo "12Droid - Android development environment"
echo
echo "APPLICATION"
echo "  App name:       12Droid"
echo "  Package:        ${context.packageName}"
echo "  Version:        $appVersion"
echo "  Version code:   $appVersionCode"
echo "  Android:        $(getprop ro.build.version.release 2>/dev/null || echo unknown)"
echo "  API level:      $(getprop ro.build.version.sdk 2>/dev/null || echo unknown)"
echo
echo "ORGANIZATION"
echo "  Company:        JTT (JUSU TECH TEAM)"
echo "  Founder:        FRANCIS JUSU"
echo "  Developer:      FRANCIS JUSU"
echo "  Maintainer:     FRANCIS JUSU"
echo "  Contact:        jusufrancis08@gmail.com"
echo
echo "SOURCE CODE"
echo "  Git hosting:    GitHub"
echo "  Repository:     jusu9882-a11y/12"
echo "  URL:            https://github.com/jusu9882-a11y/12"
echo
echo "BUILT-IN COMMANDS"
for command_name in 12device 12info-background colour color 12about; do
  if command -v "$command_name" >/dev/null 2>&1; then
    printf "  %-18s installed\n" "$command_name"
  else
    printf "  %-18s not found\n" "$command_name"
  fi
done
echo
echo "For source code, issue tracking, and project updates, visit:"
echo "https://github.com/jusu9882-a11y/12"
echo "=================================================="
"""
 
        fun installExecutable(name: String, contents: String) {
            val file = File(bin, name)
            if (!file.exists() || file.readText() != contents) file.writeText(contents)
            check(file.setExecutable(true, true)) {
                "Could not mark the $name command executable."
            }
        }

        installExecutable("12device", deviceScript)
        installExecutable("12info-background", backgroundScript)
        installExecutable("12about", aboutScript)
        installExecutable("colour", colourScript)
        installExecutable("color", colourScript)
        return bin.absolutePath
    }
}
}foreground" "$background"
index=0
for value in ${'$'}palette; do
  printf '\033]4;%s;%s\007' "${'$'}index" "${'$'}value"
  index=$((index + 1))
done
echo "Terminal colour preset ${'$'}choice (${'$'}name) applied."
"""

        val backgroundScript = """#!/system/bin/sh
# 12Droid project, maintainer, developer, and repository information.
set -u

echo "=================================================="
echo "                 12DROID"
echo "       Android IDE and development terminal"
echo "=================================================="
echo
echo "PROJECT INFORMATION"
echo "  Product:       12Droid"
echo "  Parent project: 12"
echo "  Purpose:       Native Android IDE and development terminal"
echo "  Platform:      Android"
echo
echo "ORGANIZATION"
echo "  Company:       JTT (JUSU TECH TEAM)"
echo "  Founder:       FRANCIS JUSU"
echo "  Maintainer:    FRANCIS JUSU"
echo "  Developer:     FRANCIS JUSU"
echo "  Contact:       jusufrancis08@gmail.com"
echo
echo "GIT / SOURCE CODE"
echo "  Hosting:       GitHub"
echo "  Repository:    jusu9882-a11y/12"
echo "  URL:           https://github.com/jusu9882-a11y/12"
echo "  Source:        Open-source project repository"
echo
echo "12Droid is developed as part of the JUSU TECH TEAM (JTT) project."
echo "For source code, issues, and project updates, visit the repository above."
echo "=================================================="
""" 

        val packageInfo = context.packageManager.getPackageInfo(context.packageName, 0)
        val appVersion = packageInfo.versionName ?: "unknown"
        val appVersionCode = if (android.os.Build.VERSION.SDK_INT >= 28) {
            packageInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            packageInfo.versionCode.toLong()
        }.toString()
        val aboutScript = """#!/system/bin/sh
# 12Droid About command. Version values are supplied by the installed app.
set -u

echo "=================================================="
echo "                    12ABOUT"
echo "=================================================="
echo "12Droid - Android development environment"
echo
echo "APPLICATION"
echo "  App name:       12Droid"
echo "  Package:        ${context.packageName}"
echo "  Version:        $appVersion"
echo "  Version code:   $appVersionCode"
echo "  Android:        $(getprop ro.build.version.release 2>/dev/null || echo unknown)"
echo "  API level:      $(getprop ro.build.version.sdk 2>/dev/null || echo unknown)"
echo
echo "ORGANIZATION"
echo "  Company:        JTT (JUSU TECH TEAM)"
echo "  Founder:        FRANCIS JUSU"
echo "  Developer:      FRANCIS JUSU"
echo "  Maintainer:     FRANCIS JUSU"
echo "  Contact:        jusufrancis08@gmail.com"
echo
echo "SOURCE CODE"
echo "  Git hosting:    GitHub"
echo "  Repository:     jusu9882-a11y/12"
echo "  URL:            https://github.com/jusu9882-a11y/12"
echo
echo "BUILT-IN COMMANDS"
for command_name in 12device 12info-background colour color 12about; do
  if command -v "$command_name" >/dev/null 2>&1; then
    printf "  %-18s installed\n" "$command_name"
  else
    printf "  %-18s not found\n" "$command_name"
  fi
done
echo
echo "For source code, issue tracking, and project updates, visit:"
echo "https://github.com/jusu9882-a11y/12"
echo "=================================================="
"""
 
        fun installExecutable(name: String, contents: String) {
            val file = File(bin, name)
            if (!file.exists() || file.readText() != contents) file.writeText(contents)
            check(file.setExecutable(true, true)) {
                "Could not mark the $name command executable."
            }
        }

        installExecutable("12device", deviceScript)
        installExecutable("12info-background", backgroundScript)
        installExecutable("12about", aboutScript)
        installExecutable("colour", colourScript)
        installExecutable("color", colourScript)
        return bin.absolutePath
    }
}
}background"
index=0
for value in ${'$'}palette; do
  printf '\033]4;%s;%s\007' "${'$'}index" "${'$'}value"
  index=$((index + 1))
done
echo "Terminal colour preset ${'$'}choice (${'$'}name) applied."
"""

        val backgroundScript = """#!/system/bin/sh
# 12Droid project, maintainer, developer, and repository information.
set -u

echo "=================================================="
echo "                 12DROID"
echo "       Android IDE and development terminal"
echo "=================================================="
echo
echo "PROJECT INFORMATION"
echo "  Product:       12Droid"
echo "  Parent project: 12"
echo "  Purpose:       Native Android IDE and development terminal"
echo "  Platform:      Android"
echo
echo "ORGANIZATION"
echo "  Company:       JTT (JUSU TECH TEAM)"
echo "  Founder:       FRANCIS JUSU"
echo "  Maintainer:    FRANCIS JUSU"
echo "  Developer:     FRANCIS JUSU"
echo "  Contact:       jusufrancis08@gmail.com"
echo
echo "GIT / SOURCE CODE"
echo "  Hosting:       GitHub"
echo "  Repository:    jusu9882-a11y/12"
echo "  URL:           https://github.com/jusu9882-a11y/12"
echo "  Source:        Open-source project repository"
echo
echo "12Droid is developed as part of the JUSU TECH TEAM (JTT) project."
echo "For source code, issues, and project updates, visit the repository above."
echo "=================================================="
""" 

        val packageInfo = context.packageManager.getPackageInfo(context.packageName, 0)
        val appVersion = packageInfo.versionName ?: "unknown"
        val appVersionCode = if (android.os.Build.VERSION.SDK_INT >= 28) {
            packageInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            packageInfo.versionCode.toLong()
        }.toString()
        val aboutScript = """#!/system/bin/sh
# 12Droid About command. Version values are supplied by the installed app.
set -u

echo "=================================================="
echo "                    12ABOUT"
echo "=================================================="
echo "12Droid - Android development environment"
echo
echo "APPLICATION"
echo "  App name:       12Droid"
echo "  Package:        ${context.packageName}"
echo "  Version:        $appVersion"
echo "  Version code:   $appVersionCode"
echo "  Android:        $(getprop ro.build.version.release 2>/dev/null || echo unknown)"
echo "  API level:      $(getprop ro.build.version.sdk 2>/dev/null || echo unknown)"
echo
echo "ORGANIZATION"
echo "  Company:        JTT (JUSU TECH TEAM)"
echo "  Founder:        FRANCIS JUSU"
echo "  Developer:      FRANCIS JUSU"
echo "  Maintainer:     FRANCIS JUSU"
echo "  Contact:        jusufrancis08@gmail.com"
echo
echo "SOURCE CODE"
echo "  Git hosting:    GitHub"
echo "  Repository:     jusu9882-a11y/12"
echo "  URL:            https://github.com/jusu9882-a11y/12"
echo
echo "BUILT-IN COMMANDS"
for command_name in 12device 12info-background colour color 12about; do
  if command -v "$command_name" >/dev/null 2>&1; then
    printf "  %-18s installed\n" "$command_name"
  else
    printf "  %-18s not found\n" "$command_name"
  fi
done
echo
echo "For source code, issue tracking, and project updates, visit:"
echo "https://github.com/jusu9882-a11y/12"
echo "=================================================="
"""
 
        fun installExecutable(name: String, contents: String) {
            val file = File(bin, name)
            if (!file.exists() || file.readText() != contents) file.writeText(contents)
            check(file.setExecutable(true, true)) {
                "Could not mark the $name command executable."
            }
        }

        installExecutable("12device", deviceScript)
        installExecutable("12info-background", backgroundScript)
        installExecutable("12about", aboutScript)
        installExecutable("colour", colourScript)
        installExecutable("color", colourScript)
        return bin.absolutePath
    }
}
}foreground" "$background"
index=0
for value in ${'$'}palette; do
  printf '\033]4;%s;%s\007' "${'$'}index" "${'$'}value"
  index=$((index + 1))
done
echo "Terminal colour preset ${'$'}choice (${'$'}name) applied."
"""

        val backgroundScript = """#!/system/bin/sh
# 12Droid project, maintainer, developer, and repository information.
set -u

echo "=================================================="
echo "                 12DROID"
echo "       Android IDE and development terminal"
echo "=================================================="
echo
echo "PROJECT INFORMATION"
echo "  Product:       12Droid"
echo "  Parent project: 12"
echo "  Purpose:       Native Android IDE and development terminal"
echo "  Platform:      Android"
echo
echo "ORGANIZATION"
echo "  Company:       JTT (JUSU TECH TEAM)"
echo "  Founder:       FRANCIS JUSU"
echo "  Maintainer:    FRANCIS JUSU"
echo "  Developer:     FRANCIS JUSU"
echo "  Contact:       jusufrancis08@gmail.com"
echo
echo "GIT / SOURCE CODE"
echo "  Hosting:       GitHub"
echo "  Repository:    jusu9882-a11y/12"
echo "  URL:           https://github.com/jusu9882-a11y/12"
echo "  Source:        Open-source project repository"
echo
echo "12Droid is developed as part of the JUSU TECH TEAM (JTT) project."
echo "For source code, issues, and project updates, visit the repository above."
echo "=================================================="
""" 

        val packageInfo = context.packageManager.getPackageInfo(context.packageName, 0)
        val appVersion = packageInfo.versionName ?: "unknown"
        val appVersionCode = if (android.os.Build.VERSION.SDK_INT >= 28) {
            packageInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            packageInfo.versionCode.toLong()
        }.toString()
        val aboutScript = """#!/system/bin/sh
# 12Droid About command. Version values are supplied by the installed app.
set -u

echo "=================================================="
echo "                    12ABOUT"
echo "=================================================="
echo "12Droid - Android development environment"
echo
echo "APPLICATION"
echo "  App name:       12Droid"
echo "  Package:        ${context.packageName}"
echo "  Version:        $appVersion"
echo "  Version code:   $appVersionCode"
echo "  Android:        $(getprop ro.build.version.release 2>/dev/null || echo unknown)"
echo "  API level:      $(getprop ro.build.version.sdk 2>/dev/null || echo unknown)"
echo
echo "ORGANIZATION"
echo "  Company:        JTT (JUSU TECH TEAM)"
echo "  Founder:        FRANCIS JUSU"
echo "  Developer:      FRANCIS JUSU"
echo "  Maintainer:     FRANCIS JUSU"
echo "  Contact:        jusufrancis08@gmail.com"
echo
echo "SOURCE CODE"
echo "  Git hosting:    GitHub"
echo "  Repository:     jusu9882-a11y/12"
echo "  URL:            https://github.com/jusu9882-a11y/12"
echo
echo "BUILT-IN COMMANDS"
for command_name in 12device 12info-background colour color 12about; do
  if command -v "$command_name" >/dev/null 2>&1; then
    printf "  %-18s installed\n" "$command_name"
  else
    printf "  %-18s not found\n" "$command_name"
  fi
done
echo
echo "For source code, issue tracking, and project updates, visit:"
echo "https://github.com/jusu9882-a11y/12"
echo "=================================================="
"""
 
        fun installExecutable(name: String, contents: String) {
            val file = File(bin, name)
            if (!file.exists() || file.readText() != contents) file.writeText(contents)
            check(file.setExecutable(true, true)) {
                "Could not mark the $name command executable."
            }
        }

        installExecutable("12device", deviceScript)
        installExecutable("12info-background", backgroundScript)
        installExecutable("12about", aboutScript)
        installExecutable("colour", colourScript)
        installExecutable("color", colourScript)
        return bin.absolutePath
    }
}
}palette; do
  printf '\033]4;%s;%s\007' "${'$'}index" "${'$'}value"
  index=$((index + 1))
done
echo "Terminal colour preset ${'$'}choice (${'$'}name) applied."
"""

        val backgroundScript = """#!/system/bin/sh
# 12Droid project, maintainer, developer, and repository information.
set -u

echo "=================================================="
echo "                 12DROID"
echo "       Android IDE and development terminal"
echo "=================================================="
echo
echo "PROJECT INFORMATION"
echo "  Product:       12Droid"
echo "  Parent project: 12"
echo "  Purpose:       Native Android IDE and development terminal"
echo "  Platform:      Android"
echo
echo "ORGANIZATION"
echo "  Company:       JTT (JUSU TECH TEAM)"
echo "  Founder:       FRANCIS JUSU"
echo "  Maintainer:    FRANCIS JUSU"
echo "  Developer:     FRANCIS JUSU"
echo "  Contact:       jusufrancis08@gmail.com"
echo
echo "GIT / SOURCE CODE"
echo "  Hosting:       GitHub"
echo "  Repository:    jusu9882-a11y/12"
echo "  URL:           https://github.com/jusu9882-a11y/12"
echo "  Source:        Open-source project repository"
echo
echo "12Droid is developed as part of the JUSU TECH TEAM (JTT) project."
echo "For source code, issues, and project updates, visit the repository above."
echo "=================================================="
""" 

        val packageInfo = context.packageManager.getPackageInfo(context.packageName, 0)
        val appVersion = packageInfo.versionName ?: "unknown"
        val appVersionCode = if (android.os.Build.VERSION.SDK_INT >= 28) {
            packageInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            packageInfo.versionCode.toLong()
        }.toString()
        val aboutScript = """#!/system/bin/sh
# 12Droid About command. Version values are supplied by the installed app.
set -u

echo "=================================================="
echo "                    12ABOUT"
echo "=================================================="
echo "12Droid - Android development environment"
echo
echo "APPLICATION"
echo "  App name:       12Droid"
echo "  Package:        ${context.packageName}"
echo "  Version:        $appVersion"
echo "  Version code:   $appVersionCode"
echo "  Android:        $(getprop ro.build.version.release 2>/dev/null || echo unknown)"
echo "  API level:      $(getprop ro.build.version.sdk 2>/dev/null || echo unknown)"
echo
echo "ORGANIZATION"
echo "  Company:        JTT (JUSU TECH TEAM)"
echo "  Founder:        FRANCIS JUSU"
echo "  Developer:      FRANCIS JUSU"
echo "  Maintainer:     FRANCIS JUSU"
echo "  Contact:        jusufrancis08@gmail.com"
echo
echo "SOURCE CODE"
echo "  Git hosting:    GitHub"
echo "  Repository:     jusu9882-a11y/12"
echo "  URL:            https://github.com/jusu9882-a11y/12"
echo
echo "BUILT-IN COMMANDS"
for command_name in 12device 12info-background colour color 12about; do
  if command -v "$command_name" >/dev/null 2>&1; then
    printf "  %-18s installed\n" "$command_name"
  else
    printf "  %-18s not found\n" "$command_name"
  fi
done
echo
echo "For source code, issue tracking, and project updates, visit:"
echo "https://github.com/jusu9882-a11y/12"
echo "=================================================="
"""
 
        fun installExecutable(name: String, contents: String) {
            val file = File(bin, name)
            if (!file.exists() || file.readText() != contents) file.writeText(contents)
            check(file.setExecutable(true, true)) {
                "Could not mark the $name command executable."
            }
        }

        installExecutable("12device", deviceScript)
        installExecutable("12info-background", backgroundScript)
        installExecutable("12about", aboutScript)
        installExecutable("colour", colourScript)
        installExecutable("color", colourScript)
        return bin.absolutePath
    }
}
}foreground" "$background"
index=0
for value in ${'$'}palette; do
  printf '\033]4;%s;%s\007' "${'$'}index" "${'$'}value"
  index=$((index + 1))
done
echo "Terminal colour preset ${'$'}choice (${'$'}name) applied."
"""

        val backgroundScript = """#!/system/bin/sh
# 12Droid project, maintainer, developer, and repository information.
set -u

echo "=================================================="
echo "                 12DROID"
echo "       Android IDE and development terminal"
echo "=================================================="
echo
echo "PROJECT INFORMATION"
echo "  Product:       12Droid"
echo "  Parent project: 12"
echo "  Purpose:       Native Android IDE and development terminal"
echo "  Platform:      Android"
echo
echo "ORGANIZATION"
echo "  Company:       JTT (JUSU TECH TEAM)"
echo "  Founder:       FRANCIS JUSU"
echo "  Maintainer:    FRANCIS JUSU"
echo "  Developer:     FRANCIS JUSU"
echo "  Contact:       jusufrancis08@gmail.com"
echo
echo "GIT / SOURCE CODE"
echo "  Hosting:       GitHub"
echo "  Repository:    jusu9882-a11y/12"
echo "  URL:           https://github.com/jusu9882-a11y/12"
echo "  Source:        Open-source project repository"
echo
echo "12Droid is developed as part of the JUSU TECH TEAM (JTT) project."
echo "For source code, issues, and project updates, visit the repository above."
echo "=================================================="
""" 

        val packageInfo = context.packageManager.getPackageInfo(context.packageName, 0)
        val appVersion = packageInfo.versionName ?: "unknown"
        val appVersionCode = if (android.os.Build.VERSION.SDK_INT >= 28) {
            packageInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            packageInfo.versionCode.toLong()
        }.toString()
        val aboutScript = """#!/system/bin/sh
# 12Droid About command. Version values are supplied by the installed app.
set -u

echo "=================================================="
echo "                    12ABOUT"
echo "=================================================="
echo "12Droid - Android development environment"
echo
echo "APPLICATION"
echo "  App name:       12Droid"
echo "  Package:        ${context.packageName}"
echo "  Version:        $appVersion"
echo "  Version code:   $appVersionCode"
echo "  Android:        $(getprop ro.build.version.release 2>/dev/null || echo unknown)"
echo "  API level:      $(getprop ro.build.version.sdk 2>/dev/null || echo unknown)"
echo
echo "ORGANIZATION"
echo "  Company:        JTT (JUSU TECH TEAM)"
echo "  Founder:        FRANCIS JUSU"
echo "  Developer:      FRANCIS JUSU"
echo "  Maintainer:     FRANCIS JUSU"
echo "  Contact:        jusufrancis08@gmail.com"
echo
echo "SOURCE CODE"
echo "  Git hosting:    GitHub"
echo "  Repository:     jusu9882-a11y/12"
echo "  URL:            https://github.com/jusu9882-a11y/12"
echo
echo "BUILT-IN COMMANDS"
for command_name in 12device 12info-background colour color 12about; do
  if command -v "$command_name" >/dev/null 2>&1; then
    printf "  %-18s installed\n" "$command_name"
  else
    printf "  %-18s not found\n" "$command_name"
  fi
done
echo
echo "For source code, issue tracking, and project updates, visit:"
echo "https://github.com/jusu9882-a11y/12"
echo "=================================================="
"""
 
        fun installExecutable(name: String, contents: String) {
            val file = File(bin, name)
            if (!file.exists() || file.readText() != contents) file.writeText(contents)
            check(file.setExecutable(true, true)) {
                "Could not mark the $name command executable."
            }
        }

        installExecutable("12device", deviceScript)
        installExecutable("12info-background", backgroundScript)
        installExecutable("12about", aboutScript)
        installExecutable("colour", colourScript)
        installExecutable("color", colourScript)
        return bin.absolutePath
    }
}
}background"
index=0
for value in ${'$'}palette; do
  printf '\033]4;%s;%s\007' "${'$'}index" "${'$'}value"
  index=$((index + 1))
done
echo "Terminal colour preset ${'$'}choice (${'$'}name) applied."
"""

        val backgroundScript = """#!/system/bin/sh
# 12Droid project, maintainer, developer, and repository information.
set -u

echo "=================================================="
echo "                 12DROID"
echo "       Android IDE and development terminal"
echo "=================================================="
echo
echo "PROJECT INFORMATION"
echo "  Product:       12Droid"
echo "  Parent project: 12"
echo "  Purpose:       Native Android IDE and development terminal"
echo "  Platform:      Android"
echo
echo "ORGANIZATION"
echo "  Company:       JTT (JUSU TECH TEAM)"
echo "  Founder:       FRANCIS JUSU"
echo "  Maintainer:    FRANCIS JUSU"
echo "  Developer:     FRANCIS JUSU"
echo "  Contact:       jusufrancis08@gmail.com"
echo
echo "GIT / SOURCE CODE"
echo "  Hosting:       GitHub"
echo "  Repository:    jusu9882-a11y/12"
echo "  URL:           https://github.com/jusu9882-a11y/12"
echo "  Source:        Open-source project repository"
echo
echo "12Droid is developed as part of the JUSU TECH TEAM (JTT) project."
echo "For source code, issues, and project updates, visit the repository above."
echo "=================================================="
""" 

        val packageInfo = context.packageManager.getPackageInfo(context.packageName, 0)
        val appVersion = packageInfo.versionName ?: "unknown"
        val appVersionCode = if (android.os.Build.VERSION.SDK_INT >= 28) {
            packageInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            packageInfo.versionCode.toLong()
        }.toString()
        val aboutScript = """#!/system/bin/sh
# 12Droid About command. Version values are supplied by the installed app.
set -u

echo "=================================================="
echo "                    12ABOUT"
echo "=================================================="
echo "12Droid - Android development environment"
echo
echo "APPLICATION"
echo "  App name:       12Droid"
echo "  Package:        ${context.packageName}"
echo "  Version:        $appVersion"
echo "  Version code:   $appVersionCode"
echo "  Android:        $(getprop ro.build.version.release 2>/dev/null || echo unknown)"
echo "  API level:      $(getprop ro.build.version.sdk 2>/dev/null || echo unknown)"
echo
echo "ORGANIZATION"
echo "  Company:        JTT (JUSU TECH TEAM)"
echo "  Founder:        FRANCIS JUSU"
echo "  Developer:      FRANCIS JUSU"
echo "  Maintainer:     FRANCIS JUSU"
echo "  Contact:        jusufrancis08@gmail.com"
echo
echo "SOURCE CODE"
echo "  Git hosting:    GitHub"
echo "  Repository:     jusu9882-a11y/12"
echo "  URL:            https://github.com/jusu9882-a11y/12"
echo
echo "BUILT-IN COMMANDS"
for command_name in 12device 12info-background colour color 12about; do
  if command -v "$command_name" >/dev/null 2>&1; then
    printf "  %-18s installed\n" "$command_name"
  else
    printf "  %-18s not found\n" "$command_name"
  fi
done
echo
echo "For source code, issue tracking, and project updates, visit:"
echo "https://github.com/jusu9882-a11y/12"
echo "=================================================="
"""
 
        fun installExecutable(name: String, contents: String) {
            val file = File(bin, name)
            if (!file.exists() || file.readText() != contents) file.writeText(contents)
            check(file.setExecutable(true, true)) {
                "Could not mark the $name command executable."
            }
        }

        installExecutable("12device", deviceScript)
        installExecutable("12info-background", backgroundScript)
        installExecutable("12about", aboutScript)
        installExecutable("colour", colourScript)
        installExecutable("color", colourScript)
        return bin.absolutePath
    }
}
}foreground" "$background"
index=0
for value in ${'$'}palette; do
  printf '\033]4;%s;%s\007' "${'$'}index" "${'$'}value"
  index=$((index + 1))
done
echo "Terminal colour preset ${'$'}choice (${'$'}name) applied."
"""

        val backgroundScript = """#!/system/bin/sh
# 12Droid project, maintainer, developer, and repository information.
set -u

echo "=================================================="
echo "                 12DROID"
echo "       Android IDE and development terminal"
echo "=================================================="
echo
echo "PROJECT INFORMATION"
echo "  Product:       12Droid"
echo "  Parent project: 12"
echo "  Purpose:       Native Android IDE and development terminal"
echo "  Platform:      Android"
echo
echo "ORGANIZATION"
echo "  Company:       JTT (JUSU TECH TEAM)"
echo "  Founder:       FRANCIS JUSU"
echo "  Maintainer:    FRANCIS JUSU"
echo "  Developer:     FRANCIS JUSU"
echo "  Contact:       jusufrancis08@gmail.com"
echo
echo "GIT / SOURCE CODE"
echo "  Hosting:       GitHub"
echo "  Repository:    jusu9882-a11y/12"
echo "  URL:           https://github.com/jusu9882-a11y/12"
echo "  Source:        Open-source project repository"
echo
echo "12Droid is developed as part of the JUSU TECH TEAM (JTT) project."
echo "For source code, issues, and project updates, visit the repository above."
echo "=================================================="
""" 

        val packageInfo = context.packageManager.getPackageInfo(context.packageName, 0)
        val appVersion = packageInfo.versionName ?: "unknown"
        val appVersionCode = if (android.os.Build.VERSION.SDK_INT >= 28) {
            packageInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            packageInfo.versionCode.toLong()
        }.toString()
        val aboutScript = """#!/system/bin/sh
# 12Droid About command. Version values are supplied by the installed app.
set -u

echo "=================================================="
echo "                    12ABOUT"
echo "=================================================="
echo "12Droid - Android development environment"
echo
echo "APPLICATION"
echo "  App name:       12Droid"
echo "  Package:        ${context.packageName}"
echo "  Version:        $appVersion"
echo "  Version code:   $appVersionCode"
echo "  Android:        $(getprop ro.build.version.release 2>/dev/null || echo unknown)"
echo "  API level:      $(getprop ro.build.version.sdk 2>/dev/null || echo unknown)"
echo
echo "ORGANIZATION"
echo "  Company:        JTT (JUSU TECH TEAM)"
echo "  Founder:        FRANCIS JUSU"
echo "  Developer:      FRANCIS JUSU"
echo "  Maintainer:     FRANCIS JUSU"
echo "  Contact:        jusufrancis08@gmail.com"
echo
echo "SOURCE CODE"
echo "  Git hosting:    GitHub"
echo "  Repository:     jusu9882-a11y/12"
echo "  URL:            https://github.com/jusu9882-a11y/12"
echo
echo "BUILT-IN COMMANDS"
for command_name in 12device 12info-background colour color 12about; do
  if command -v "$command_name" >/dev/null 2>&1; then
    printf "  %-18s installed\n" "$command_name"
  else
    printf "  %-18s not found\n" "$command_name"
  fi
done
echo
echo "For source code, issue tracking, and project updates, visit:"
echo "https://github.com/jusu9882-a11y/12"
echo "=================================================="
"""
 
        fun installExecutable(name: String, contents: String) {
            val file = File(bin, name)
            if (!file.exists() || file.readText() != contents) file.writeText(contents)
            check(file.setExecutable(true, true)) {
                "Could not mark the $name command executable."
            }
        }

        installExecutable("12device", deviceScript)
        installExecutable("12info-background", backgroundScript)
        installExecutable("12about", aboutScript)
        installExecutable("colour", colourScript)
        installExecutable("color", colourScript)
        return bin.absolutePath
    }
}
