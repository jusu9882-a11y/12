# Unreal Engine adapter

Configure `toolchains.unreal.enginePath` or `UNREAL_ENGINE_ROOT`. The adapter invokes the installed UnrealBuildTool (DLL through `dotnet` where available) and exposes a separate `PackageAsync` operation that invokes the installed RunUAT `BuildCookRun` command. Platform SDKs, engine binaries, and native compilers remain the responsibility of the installed Unreal distribution.

The current generic deployment contract deliberately reports unsupported rather than claiming a deployment succeeded without a platform-specific target and transport.
