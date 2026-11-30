# 12 setup and toolchains

## Desktop prerequisites

- .NET 10 SDK
- Windows 10 version 21H2 or later (Enterprise/LTSC recommended), Windows 11, or a supported Linux desktop
- Git 2.x on PATH for source-control integration
- Network access for the first NuGet restore

## Build the IDE

```sh
git clone https://github.com/jusu9882-a11y/12.git
cd 12
dotnet restore 12.sln
dotnet build 12.sln -c Release
dotnet test 12.sln -c Release
dotnet run --project src/12.Desktop/12.Desktop.csproj
```

The Avalonia desktop project is cross-platform. Release packaging for each OS should be produced on that OS or with an appropriate .NET RID and native packaging toolchain.

## Native toolchain detection

The project inspector's **Detect** action checks the project-configured paths and supported environment variables for Android SDK, ADB, Java, Unreal Engine, UnrealBuildTool, RunUAT, and Unity Editor. Detection is read-only: it does not install tools, change PATH, edit shell profiles, or modify `12.project.json`. Missing entries include a short setup hint. The detector checks whether the configured executables and directories exist; it does not claim to validate license status, SDK component completeness, or engine compatibility.

## Android native projects

Install a JDK, Android SDK platform-tools, Android SDK platforms/build-tools, and keep the project's Gradle Wrapper. Configure `toolchains.android.sdkPath`, `javaHome`, `adbPath`, and `ndkPath` in `12.project.json` where needed, or use `ANDROID_HOME` / `ANDROID_SDK_ROOT` and `JAVA_HOME`. The adapter runs the project's own Gradlew script; it does not replace Gradle or the Android Gradle Plugin. Connected devices require USB debugging authorization.

## Unreal Engine projects

Install the Unreal Engine version required by the project, UnrealBuildTool, RunUAT, and the native compiler/SDK for the requested platform. Configure `toolchains.unreal.enginePath`, `unrealBuildToolPath`, and `runUATPath`. UBT compilation is invoked by the adapter. Packaging is exposed through RunUAT `BuildCookRun`; it requires platform support installed in the engine and on the host.

## Unity projects

Install the Unity Editor version required by `ProjectVersion.txt` and the build modules for the target platform. Configure `toolchains.unity.editorPath` or `UNITY_EDITOR`. The adapter installs its own build entry point under `Assets/Editor/12Integration/BuildAutomation.cs` only when that path does not already exist; it never overwrites an existing file. Builds run through Unity batch mode and Unity's `BuildPipeline`.

## Configuration safety

`12.project.json` is 12-owned metadata. Native Gradle, Unreal, and Unity project files remain authoritative. 12 does not silently edit shell profiles or system environment variables. Do not put credentials in project configuration.

## Current integration boundaries

- Android Gradle builds, configured ADB device enumeration, inspector device selection, APK installation, and cancellable Logcat streaming are implemented. Installation requires an authorized device (`adb devices` state `device`) and an APK artifact from a successful build in the current IDE session; `.aab` files are not directly installable with `adb install`. Logcat's optional filter field accepts an ADB logcat filter expression such as `MyTag:D` or `*:E`.
- UnrealBuildTool build and RunUAT packaging command paths are implemented. Generic deployment is deliberately reported unsupported until a platform-specific transport is configured.
- Unity batch-mode build and a project-local build automation entry point are implemented. Unity deployment and editor-version/module discovery remain in progress.
- The desktop shell opens/imports a detected project, edits workspace files in place, and invokes the selected native adapter build.
- The editor uses AvaloniaEdit with TextMate syntax highlighting, multi-file tabs, save/dirty tracking, find/replace, and configured LSP features.
- The integrated terminal and Git source-control panel are available. Git supports status, selected-file diff, staging, commit, push, and fast-forward-only pull. Pull is blocked when the worktree is dirty or editor tabs are open.
- The inspector provides ADB device discovery and selection, an install-latest-APK action, and a Logcat output panel with Start/Stop controls. Refreshing after a device disconnect stops an active Logcat process. Physical-device authorization, driver setup, and live streaming should still be verified on the target host.

Git operations use the Git executable installed on the host and the credentials/remotes already configured in that repository. Pull uses --ff-only to avoid creating merge commits and is disabled while editor tabs are open. Push uses the current branch's configured upstream. Branch switching and conflict resolution are not yet provided by the IDE.

Run CI and inspect the Actions tab for actual build/test results. A successful configuration commit is not proof of a successful build.

## Language servers

The editor can launch external Language Server Protocol (LSP) processes configured per project. 12 does not download or bundle language servers. Install the server separately, then add its executable and arguments under `languageServers` in `12.project.json`. Keys are LSP language IDs such as `csharp`, `kotlin`, `java`, `cpp`, `typescript`, or `python`.

```json
{
  "languageServers": {
    "csharp": {
      "command": "dotnet",
      "arguments": ["path/to/your-language-server.dll"],
      "environment": {}
    },
    "kotlin": {
      "command": "kotlin-language-server",
      "arguments": []
    }
  }
}
```

Use an executable available on the host PATH or provide its absolute path. Arguments are passed as separate process arguments (not shell text). Server processes start when a matching source file is opened and are reused for other open files of the same language. Remove a language entry to disable that server. Do not place credentials in this configuration.

### Editor language-server shortcuts

When a configured server supports the relevant LSP feature:

- **Ctrl+Space** requests completion candidates. **Tab** accepts the first returned candidate.
- **F1** requests hover information at the caret.
- **F12** navigates to the first returned definition inside the current workspace. External paths are blocked.

These features are server-dependent. Unsupported methods or unavailable servers are reported in the IDE status line; 12 does not fabricate completions or symbol information.


## Project toolchain settings

Open a project and use **Project Inspector → Native Toolchains → Settings** to configure project-specific Android SDK, NDK, ADB, Java, Gradle, Unreal Engine, UnrealBuildTool, RunUAT, and Unity Editor paths. Directory and executable fields include native file pickers. Saving updates only the `toolchains` section of the active `12.project.json`; project metadata, build profiles, deployment settings, and language-server configuration are preserved. Leave a field blank to allow the supported environment-variable or PATH fallback. Use **Detect** after saving to inspect which components are found. Detection checks path existence, not SDK completeness, licenses, or version compatibility.
