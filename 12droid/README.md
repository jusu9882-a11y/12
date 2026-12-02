# 12Droid

12Droid is the native Android development environment in the 12 project. Its goal is an AIDE-like Android IDE combined with a Termux-like development terminal. It is independent of the Termux app and does not control other apps.

## Current implementation

- Native Kotlin and Jetpack Compose application.
- Workspace folder selection through Android's Storage Access Framework.
- Persistent read/write permission for the folder explicitly selected by the user.
- A real interactive PTY-backed Android system shell terminal (not a Linux distribution or Termux app): switching between 12Droid navigation destinations keeps its terminal composable mounted, so running shell processes and live PTY sessions continue while the app process remains alive. Explicitly closing a session still terminates it. The app persists tab IDs and titles, active/focused/split layout, and each shell's last working directory; after process death it recreates fresh shells at those directories. Running processes, terminal screen buffers, and exact in-memory shell state cannot be resumed.  type commands directly into the terminal view using the Android keyboard, receive live terminal output, use CTRL/ALT/ESC/TAB/arrow/navigation keys, copy/paste, and create/switch/close independent shell sessions. CTRL/ALT modifier state is isolated per session. Two independent terminal sessions can be displayed in a vertical split; focus a pane to direct keyboard input and terminal shortcut keys to that session. The interactive mksh profile configures persistent command history, Emacs-style line editing, and a prompt that displays the current directory and previous command exit status. The Termux terminal view recalculates its row/column grid when its view size changes and updates the PTY window size. When a project folder is selected, the terminal opens in a private POSIX mirror of that project; use **Sync project** to publish terminal-created/edited files back to the selected Android document folder. Newer files saved by the editor/provider are imported when the terminal workspace is prepared again. An embedded external-device ADB console handles USB discovery, Android USB permission, RSA authorization, and real target-shell command execution.
- `12device` terminal diagnostics (`info`, `storage`, `memory`, `processes`, and `network`) backed by actual Android shell commands; output is subject to Android app-UID permissions.
- `12info-background` terminal command showing 12Droid project identity, JTT (JUSU TECH TEAM), founder/maintainer/developer attribution, contact email, and the GitHub source repository.
- `12about` terminal command showing the installed app version/version code, Android release/API level, company and developer attribution, source repository, and availability of built-in commands.
- Terminal colour presets available as `colour 1` through `colour 8` (also `color`), with `colour list` and `colour reset`; presets change the live terminal palette using standard xterm colour sequences.
- A Device screen backed by Android system APIs for live device identity, battery, active network transport, storage capacity, and available sensors.
- USB host discovery through Android `UsbManager`, including the real Android per-device permission prompt, interface/endpoint descriptor inspection, and permission-gated bulk IN reads / bulk OUT writes with bounded transfer sizes. Standard ADB USB interfaces can be authenticated with a persistent RSA host key in Android Keystore and used to run explicitly submitted shell commands on the connected target.
- 12Forge package manager foundation: configurable HTTPS catalogue (saved locally), package search, install/update/remove, SHA-256 archive verification, staged activation, guarded ZIP extraction, and optional executable manifests.
- Embedded CPython 3.14.10 Android ARM64 integration: official CPython Android libraries, a JNI embedding bridge, private standard-library activation through `12forge install python`, and a terminal launcher with a persistent interactive console. Native compilation, unit tests, and APK assembly have passed CI; actual CPython execution on a physical device is still awaiting validation.
- Declared 12Forge executables are path-validated, marked executable after extraction, and added to the embedded terminal PATH; undeclared files are not automatically executable.
- Top-level project folder browsing and navigation into subfolders.
- Open text files, edit their contents, and save changes back to the selected document provider.
- Workspace permission is limited to the folder the user chooses; no broad all-files permission is requested.
- ChatGPT and Gemini are not embedded in the IDE. Optional external AI connectors are a later milestone and will be disabled by default.

A 12Forge index uses schema 1 with a `packages` array. Each package has `name`, `version`, `description`, `url`, and `sha256`. Optional `abis` declares compatible Android ABIs (for example `["arm64-v8a"]`; use `["any"]` only for architecture-independent content), and `min_android_api` declares the minimum Android API level. Legacy entries default to `["any"]` and API 26. Optional `executables` is an array of package-relative file paths (for example `["bin/tool"]`); every declared path must exist inside the extracted archive. The terminal adds the parent directories of installed declared executables to PATH. 12Forge checks ABI and minimum API compatibility before downloading a package. Every catalogue is accompanied by a detached raw 64-byte Ed25519 signature at `<index-url>.sig`. 12Droid verifies the exact downloaded index bytes using the configured Base64-encoded Ed25519 X.509 public key before parsing the catalogue. Obtain and verify that public key through a trusted independent channel before entering it; the key field is not a first-use trust bootstrap. Package SHA-256 values are covered by the signed index, so archive integrity and publisher authentication are checked separately.

The terminal shell-profile Robolectric tests verify that the interactive history/prompt configuration is written and is not needlessly rewritten. The current editor is a functional plain-text editor. Syntax highlighting, editor tabs, Git integration, a managed Linux root filesystem, and Android build tooling are not implemented yet. Python uses the official embedded Android model: the native `libpython` library is packaged for ARM64, and the standard library is activated in 12Forge private storage. It is not a standalone Linux executable or a system-wide Android install. The [official CPython Android guide](https://docs.python.org/3/using/android.html) documents this model. Python `pip`, Android-compatible wheel installation, and third-party native Python extensions are not implemented yet. USB support discovers devices, inspects descriptors, and performs generic bulk endpoint reads/writes after permission is granted. A minimal ADB-over-USB host client supports RSA token authentication, target-side key authorization, and one-shot shell commands on standard ADB USB interfaces. The ADB console is available directly inside the Terminal screen as well as the Device screen. It is not yet physically validated across device vendors. USB control transfers, wireless ADB pairing, and non-ADB device-specific protocols remain future work. The terminal project folder is a local mirror, not a live POSIX mount of the Android document provider; click **Sync project** to publish local terminal changes. It does not delete files from the provider when files are deleted in the mirror. Terminal limitations still include a guaranteed shell-independent tab-completion/reverse-search implementation, separate stdout/stderr panes (the PTY combines them), persistent session recording/recovery, and a verified physical-device test of SIGWINCH/job-control behavior. Split panes display two existing independent PTY sessions; they are not a separate process or shell implementation. History, editing, aliases, globbing, pipes, redirection, and job control remain dependent on the Android mksh shell and its version. The terminal is an app-UID shell, not a root shell: Android restricts access to protected processes, private data belonging to other apps, and privileged system services. 12Forge currently has no official public package repository; users must provide a compatible HTTPS repository index until the official catalogue is published.

## Requirements

- JDK 17
- Android SDK Platform 35
- Android Gradle Plugin 8.13.0 / Gradle 8.13
- Android NDK 27.2.12479018 and CMake 3.22.1
- curl, tar, and sha256sum for the verified CPython bootstrap
- Android 8.0 (API 26) or later

## Build

From this directory, with the Android SDK, NDK, CMake, and Gradle 8.13 installed:

```sh
bash ./scripts/bootstrap-cpython.sh
cd app
gradle testDebugUnitTest assembleDebug
```

The bootstrap downloads the official CPython 3.14.10 Android ARM64 distribution from python.org and verifies its published SHA-256 before extracting the build prefix. The CPython PSF license notice is included in the APK at `assets/licenses/CPython-PSF-LICENSE.txt`. The generated prefix is ignored by Git and is not committed. The APK is generated at `app/build/outputs/apk/debug/app-debug.apk`.

## Python runtime (ARM64 preview)

After installing the 12Droid build that contains the embedded runtime, use:

```sh
12forge install python
python --version
python -c "print('Hello from 12Droid')"
python
>>> value = 12 * 12
>>> print(value)
144
>>> exit()
```

You can also run a Python script by passing its path to `python script.py`. The interactive console keeps interpreter state between entered lines while the 12Droid app process remains alive. The runtime's native `libpython` is shipped in the app for ARM64; `12forge install python` stages the matching standard library and runtime files in app-private storage. Updating the native CPython version currently requires a new 12Droid build.

**Not yet supported:** `pip`, Android wheel resolution/installation, native extension builds, bridging Python's `input()`/stdin to the terminal, Python debugger integration, and Python project/editor integration. Do not install Linux wheels or use Linux Python binaries on Android. Run `gradle connectedDebugAndroidTest` from `12droid/app` with an ARM64 Android device connected to execute the CPython REPL and script smoke tests. Physical-device testing is still required.

## Roadmap

12Droid is being developed as a complete, independent Android IDE. Its modules must share one project/workspace model and tool registry rather than behaving like disconnected utilities.

1. Complete the workspace and editor: file/folder creation, rename, delete, search, editor tabs, syntax highlighting, completion, and diagnostics.
2. Finish the integrated terminal and runtime manager. Use 12Forge to install and manage real Android-compatible runtimes, beginning with Python, then Node.js; OpenCV follows as a native library/toolkit with matching ABI builds.
3. Connect language services and project-aware execution so editor actions, terminal commands, runtime selection, and project settings use the same workspace and environment.
4. Add real build/run/debug adapters with task output, exit codes, diagnostics, breakpoints and runtime-supported debugging.
5. Add Git operations and repository status/diff/branch/commit workflows.
6. Add Android SDK/Gradle provisioning, APK/AAB build workflows, installation and deployment; use remote builds where on-device constraints require them.
7. Expand device management, logs, connected-device workflows and supported deployment targets.
8. Add opt-in ChatGPT and Gemini connectors through secure external integrations. No AI chat agent will be built into 12Droid; connector access requires explicit user enablement, scoped permissions and revocation.
9. Test on physical Android devices, optimize for limited memory/storage, and prepare signed release builds.

## Relationship to desktop 12

12Droid is not a companion or a reduced mobile viewer. It is a full native Android IDE with its own editor, workspace, terminal, package manager, language runtimes, build/run tools, debugging and device integrations. Desktop 12 is the separate Windows/Linux IDE. The two products may share project formats, repository workflows and compatible tooling, but each has its own platform-native implementation.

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
