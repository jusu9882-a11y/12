# 12 — Cross-Platform Native IDE

12 is a native cross-platform desktop IDE that orchestrates existing Android, Unreal Engine, and Unity toolchains without replacing their build systems.

## Architecture

- **C# / .NET 8 / Avalonia UI** for the desktop application.
- **MVVM** for presentation and application state.
- Independent adapters for Android (Gradle/ADB), Unreal (UnrealBuildTool/RunUAT), and Unity (Editor batch mode).
- `12.project.json` stores 12-specific metadata only; native project files remain authoritative.
- External tools are launched as processes with argument lists, cancellation, streamed output, and preserved exit codes.

## Repository status

This repository is being initialized. The first implementation milestone establishes the solution structure, shared adapter contracts, workspace configuration, and automated tests. Engine-specific integrations are added and verified independently; an adapter is not considered production-ready until it invokes the real installed toolchain and its behavior is tested.

## Requirements

- .NET 8 SDK or later
- Avalonia-supported desktop OS: Windows, Linux, or macOS
- Optional per-project toolchains: Android SDK/JDK/Gradle, Unreal Engine and platform SDKs, Unity Editor and build modules

## Build

Once the solution scaffold is present:

```sh
dotnet restore
dotnet build --configuration Release
dotnet test --configuration Release
```

See `docs/` for architecture and toolchain setup as those guides are added.
