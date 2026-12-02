# 12Droid

12Droid is the native Android development environment in the 12 project. Its goal is an AIDE-like Android IDE combined with a Termux-like development terminal. It is independent of the Termux app and does not control other apps.

## Current implementation

- Native Kotlin and Jetpack Compose application.
- Workspace folder selection through Android's Storage Access Framework.
- Persistent read/write permission for the folder explicitly selected by the user.
- A real PTY-backed Android system shell terminal (not a Linux distribution or Termux app), with an embedded external-device ADB console for USB discovery, Android USB permission, RSA authorization, and real target-shell command execution.
- `12device` terminal diagnostics (`info`, `storage`, `memory`, `processes`, and `network`) backed by actual Android shell commands; output is subject to Android app-UID permissions.
- `12info-background` terminal command showing 12Droid project identity, JTT (JUSU TECH TEAM), founder/maintainer/developer attribution, contact email, and the GitHub source repository.
- `12about` terminal command showing the installed app version/version code, Android release/API level, company and developer attribution, source repository, and availability of built-in commands.
- Terminal colour presets available as `colour 1` through `colour 8` (also `color`), with `colour list` and `colour reset`; presets change the live terminal palette using standard xterm colour sequences.
- A Device screen backed by Android system APIs for live device identity, battery, active network transport, storage capacity, and available sensors.
- USB host discovery through Android `UsbManager`, including the real Android per-device permission prompt, interface/endpoint descriptor inspection, and permission-gated bulk IN reads / bulk OUT writes with bounded transfer sizes. Standard ADB USB interfaces can be authenticated with a persistent RSA host key in Android Keystore and used to run explicitly submitted shell commands on the connected target.
- 12Forge package manager foundation: configurable HTTPS catalogue (saved locally), package search, install/update/remove, SHA-256 archive verification, staged activation, guarded ZIP extraction, and optional executable manifests.
- Declared 12Forge executables are path-validated, marked executable after extraction, and added to the embedded terminal PATH; undeclared files are not automatically executable.
- Top-level project folder browsing and navigation into subfolders.
- Open text files, edit their contents, and save changes back to the selected document provider.
- Workspace permission is limited to the folder the user chooses; no broad all-files permission is requested.
- ChatGPT and Gemini are not embedded in the IDE. Optional external AI connectors are a later milestone and will be disabled by default.

A 12Forge index uses schema 1 with a `packages` array. Each package has `name`, `version`, `description`, `url`, and `sha256`. Optional `executables` is an array of package-relative file paths (for example `["bin/tool"]`); every declared path must exist inside the extracted archive. The terminal adds the parent directories of installed declared executables to PATH. Every catalogue is accompanied by a detached raw 64-byte Ed25519 signature at `<index-url>.sig`. 12Droid verifies the exact downloaded index bytes using the configured Base64-encoded Ed25519 X.509 public key before parsing the catalogue. Obtain and verify that public key through a trusted independent channel before entering it; the key field is not a first-use trust bootstrap. Package SHA-256 values are covered by the signed index, so archive integrity and publisher authentication are checked separately.

The current editor is a functional plain-text editor. Syntax highlighting, tabs, Git integration, a managed Linux root filesystem, and Android build tooling are not implemented yet. USB support discovers devices, inspects descriptors, and performs generic bulk endpoint reads/writes after permission is granted. A minimal ADB-over-USB host client supports RSA token authentication, target-side key authorization, and interactive one-shot shell commands on standard ADB USB interfaces. The ADB console is available directly inside the Terminal screen as well as the Device screen. It is not yet physically validated across device vendors. USB control transfers, wireless ADB pairing, and non-ADB device-specific protocols remain future work. The terminal is an app-UID shell, not a root shell: Android restricts access to protected processes, private data belonging to other apps, and privileged system services. 12Forge currently has no official public package repository; users must provide a compatible HTTPS repository index until the official catalogue is published.

## Requirements

- JDK 17
- Android SDK Platform 35
- Android Gradle Plugin 8.13.0 / Gradle 8.13
- Android 8.0 (API 26) or later

## Build

From this directory, with Gradle 8.13 installed:

```sh
gradle assembleDebug
```

The APK is generated at `app/build/outputs/apk/debug/app-debug.apk`.

## Roadmap

1. Finish workspace operations: create files/folders, rename, delete, search, tabs, and syntax highlighting.
2. Expand the PTY terminal with terminal-native command integration, persistent sessions, and an independently managed development environment.
3. Add Git operations and repository status/diff/commit workflows.
4. Add Gradle/Android SDK provisioning and APK build/install workflows, with remote builds where on-device constraints require them.
5. Add opt-in ChatGPT and Gemini connectors using a secure external MCP connection. No AI chat agent will be built into 12Droid. Connector access will require explicit user enablement, scoped permissions, and revocation.
6. Test on physical Android devices, optimize for limited memory/storage, and prepare signed release builds.

## Relationship to desktop 12

The desktop app remains the full Windows/Linux IDE. 12Droid is a native Android companion sharing compatible project formats where practical; it does not attempt to run desktop Avalonia UI on Android.

## 12about command

Run `12about` in the terminal for the installed app's About information. The app injects its actual package name, version name, and version code when installing the command; Android release and API level are read from the running device. The command also checks whether the built-in diagnostic and colour commands are available.

## 12Droid project information command

Run `12info-background` in the terminal to display the product overview and attribution:

- Product: 12Droid, part of the 12 project
- Company: JTT (JUSU TECH TEAM)
- Founder: FRANCIS JUSU
- Maintainer: FRANCIS JUSU
- Developer: FRANCIS JUSU
- Contact: jusufrancis08@gmail.com
- Git hosting: GitHub
- Repository: [jusu9882-a11y/12](https://github.com/jusu9882-a11y/12)

## Terminal colour commands

```sh
colour list       # show the eight built-in palettes
colour 1          # Classic
colour 2          # Matrix
colour 3          # Ocean
colour 4          # Sunset
colour 5          # Nord
colour 6          # Dracula
colour 7          # Light
colour 8          # Amber
colour reset      # restore terminal emulator defaults
```

The American spelling `color` is an alias. The palette is changed in the active terminal session; the emulator's default palette is restored with `reset` or when the terminal emulator is restarted.


## Android CI

The repository's dedicated `12Droid Android CI` workflow runs the Android unit tests and assembles a debug APK with JDK 17, Gradle 8.13, and Android SDK Platform 35. On successful runs, the `12droid-debug-apk` artifact contains `app-debug.apk` for installation and device testing. The workflow is defined in `.github/workflows/12droid-android.yml`.
