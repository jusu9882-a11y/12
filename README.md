# 12 — Cross-Platform Native IDE

12 is a cross-platform desktop IDE for orchestrating existing Android, Unreal Engine, and Unity toolchains. It is built with C#/.NET 8 and Avalonia UI. The native engines, project formats, compilers, SDKs, and build systems remain independent.

## Current implementation

- Avalonia desktop shell with project folder selection and workspace metadata creation.
- Versioned `12.project.json` configuration model with atomic save.
- Android, Unreal, and Unity project discovery.
- Shared adapter contract and registry.
- Cancellable external process execution with streamed stdout/stderr and captured output.
- Android adapter: Gradle Wrapper build, ADB APK installation, ADB device output parsing, and Logcat stream service.
- Unreal adapter: UnrealBuildTool compilation and RunUAT BuildCookRun packaging entry point.
- Unity adapter: Unity batch-mode build using Unity's `BuildPipeline`; the integration script is installed without overwriting an existing project file.
- Initial compiler diagnostic normalization and automated core/adapter tests.
- Configurable stdio LSP integration: project-level server commands, shared per-language processes, initialize/open/change/close lifecycle, completion requests, hover information, definition navigation, and a clickable diagnostics list.
- GitHub Actions workflow for restore, build, and test.

## Build and run

See [docs/SETUP.md](docs/SETUP.md) for prerequisites and native toolchain configuration.

```sh
dotnet restore 12.sln
dotnet build 12.sln --configuration Release
dotnet test 12.sln --configuration Release
dotnet run --project src/12.Desktop/12.Desktop.csproj
```

## Architecture

- `12.Desktop` — Avalonia desktop shell.
- `12.Core` — project configuration, discovery, process execution, adapter contracts, diagnostics.
- `12.Adapters.Android` — Gradle and ADB integration.
- `12.Adapters.Unreal` — UnrealBuildTool and RunUAT integration.
- `12.Adapters.Unity` — Unity batch-mode integration.
- `12.Tests` — automated tests.

## Important status

This is an active implementation, not a completed production IDE. The editor/LSP, integrated terminal, full workspace explorer, Git UI, complete device manager, Logcat UI, rich diagnostics navigation, and platform-specific deployment workflows are not complete. The desktop application has not yet been verified by a successful local or CI build in this environment. The editor remains a basic text editor: syntax highlighting and a full completion suggestion popup are not yet implemented. Completion is currently a basic first-candidate acceptance flow; hover and definition navigation depend on the configured server. Language servers must be installed separately and configured in `12.project.json`; no server binaries are bundled. External engine integrations require the corresponding installed SDKs and have not been integration-tested here.

**One workspace. Three native development ecosystems. Zero engine rewrites.**
