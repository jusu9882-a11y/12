# 12 — Cross-Platform Native IDE

12 is a cross-platform desktop IDE for orchestrating existing Android, Unreal Engine, and Unity toolchains. It is built with C#/.NET 10, Avalonia UI, and AvaloniaEdit. The native engines, project formats, compilers, SDKs, and build systems remain independent.

## Current implementation

- Avalonia desktop shell with project folder selection, project discovery, and workspace metadata creation.
- Versioned `12.project.json` configuration model with atomic save and JSON schema.
- Workspace explorer with safe in-place file access, multi-file editor tabs, dirty-state tracking, and save.
- AvaloniaEdit code editor with line numbers, DarkPlus TextMate syntax highlighting, current-line highlighting, and drag/drop.
- Editor workflows: find/replace, formatting requests, LSP completion popup, hover, definition navigation, and clickable diagnostics.
- Configurable stdio Language Server Protocol integration with per-language server processes, initialize/open/change/close lifecycle, and error/output routing. Language-server executables must be installed separately and configured by the project.
- Integrated interactive terminal with streamed output and process-tree cancellation.
- Git source-control panel: real repository detection, branch and working-tree status, selected-file diff, explicit per-file staging, commits of staged changes, push, and fast-forward-only pull. Pull is blocked when the working tree is dirty or editor tabs are open. Git commands use argument lists rather than shell interpolation.
- Android, Unreal, and Unity project discovery and adapter registry.
- Native toolchain detector in the project inspector: checks configured/environment Android SDK, ADB, Java, Unreal Engine, UnrealBuildTool, RunUAT, and Unity Editor paths without changing machine configuration.
- Persistent build history: retains the latest 50 build results per workspace in `.12/build-history.json`, including target, profile, outcome, exit code, duration, error, and artifact metadata. History uses atomic writes, is hidden from the workspace explorer, and is available after reopening the project; missing or external artifact paths are filtered on reload.
- Build results/history window: browse previous builds, inspect artifacts, copy paths, open containing folders, and select a historical APK for Android installation.
- Build artifact discovery in Core: recognizes APK/AAB, desktop executables, Unreal package files, and Unity build directories in known output locations; captures file size and modification time, includes adapter-reported outputs, deduplicates results, and skips symbolic links.
- Android adapter and inspector: Gradle Wrapper builds, configured ADB device discovery, selectable authorized devices, installation of the latest APK built in the current IDE session, and live cancellable Logcat streaming with an optional ADB filter expression.
- Unreal adapter: UnrealBuildTool compilation and RunUAT BuildCookRun packaging entry point.
- Unity adapter: Unity batch-mode builds using Unity's BuildPipeline; the integration script is installed without overwriting an existing project file.
- Process execution with streamed stdout/stderr, captured output, and cancellation.
- Diagnostic normalization and automated core/adapter/Git tests.
- GitHub Actions CI for Windows and Linux restore, build, and test, plus Windows 10/11 x64 installer, Linux x64 Debian package, and portable-package publishing.

## Build and run

See [docs/SETUP.md](docs/SETUP.md) for prerequisites and native toolchain configuration. See [docs/WINDOWS-COMPATIBILITY.md](docs/WINDOWS-COMPATIBILITY.md) and [docs/LINUX-COMPATIBILITY.md](docs/LINUX-COMPATIBILITY.md) for desktop packaging and OS support boundaries.

```sh
dotnet restore 12.sln
dotnet build 12.sln --configuration Release
dotnet test 12.sln --configuration Release
dotnet run --project src/12.Desktop/12.Desktop.csproj
```

## Architecture

- `12.Desktop` — Avalonia desktop shell, editor, explorer, terminal, source-control UI, and project inspector.
- `12.Core` — project configuration, discovery, process execution, Git operations, adapter contracts, diagnostics, workspace, and language-server lifecycle.
- `12.Adapters.Android` — Gradle and ADB integration.
- `12.Adapters.Unreal` — UnrealBuildTool and RunUAT integration.
- `12.Adapters.Unity` — Unity batch-mode integration.
- `12.Tests` — automated unit and integration tests.

## Important status and limitations

12 is an active implementation, not yet a completed production IDE. It has not yet completed end-to-end runtime testing across all three desktop operating systems and native engine toolchains. CI build/test results are tracked in [GitHub Actions](https://github.com/jusu9882-a11y/12/actions).

The editor's advanced language features depend on the capabilities of the separately installed and configured language server. No language-server binaries are bundled. Git supports local inspection, diff, staging, commit, push, and fast-forward-only pull; branch management is future work. The Android deployment path is implemented through ADB for APK artifacts built in the current IDE session; App Bundles (.aab) cannot be installed directly with `adb install`. The inspector now provides device selection, APK installation, and cancellable Logcat streaming. ADB authorization and physical-device behavior still require end-to-end testing on a host with the Android SDK and a connected device. Unreal and Unity deployment still require target-specific deployment work. Each engine integration requires its corresponding SDK or editor installation and still needs real-world integration testing.

**One workspace. Three native development ecosystems. Zero engine rewrites.**


## Build profiles

Use the profile selector beside **Build** to choose a project-specific configuration. Open **Profiles** to create, edit, rename, or delete profiles. Each profile stores a build configuration, an optional target platform, and additional native-tool arguments (one argument per line). Arguments are passed directly to the adapter process and are not interpreted by a shell. Profile changes are saved to the `buildProfiles` section of `12.project.json` without replacing other project settings. At least one profile must remain.

### Persistent 12Droid terminal colours

The Android terminal includes eight ANSI/xterm colour presets:

- `colour 1` Classic
- `colour 2` Matrix
- `colour 3` Ocean
- `colour 4` Sunset
- `colour 5` Nord
- `colour 6` Dracula
- `colour 7` Light
- `colour 8` Amber

Use `colour list` to view the presets and `colour reset` to restore the emulator defaults. The selected preset is stored in the app-private home directory and reapplied when a new terminal session attaches. The `color` command is an alias.
