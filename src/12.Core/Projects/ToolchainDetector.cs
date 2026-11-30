namespace _12.Core.Projects;

public sealed record ToolchainCheck(string Name, bool Available, string? ResolvedPath, string Detail, bool Required = true);

public static class ToolchainDetector
{
    public static IReadOnlyList<ToolchainCheck> Detect(ProjectConfiguration configuration)
    {
        ArgumentNullException.ThrowIfNull(configuration);
        var android = configuration.Toolchains.Android;
        var sdk = ConfiguredOrEnvironment(android.SdkPath, "ANDROID_HOME", "ANDROID_SDK_ROOT");
        var adbName = OperatingSystem.IsWindows() ? "adb.exe" : "adb";
        var adb = ResolveExecutable(ConfiguredOrEnvironment(android.AdbPath, "ADB"), adbName);
        if (string.IsNullOrWhiteSpace(adb) && !string.IsNullOrWhiteSpace(sdk))
            adb = Path.Combine(sdk, "platform-tools", adbName);
        adb ??= FindOnPath(adbName);

        var javaHome = ConfiguredOrEnvironment(android.JavaHome, "JAVA_HOME");
        var javaName = OperatingSystem.IsWindows() ? "java.exe" : "java";
        var java = !string.IsNullOrWhiteSpace(javaHome)
            ? Path.Combine(javaHome, "bin", javaName)
            : FindOnPath(javaName);
        if (!IsFile(java)) java = FindOnPath(javaName);

        var ndk = ConfiguredOrEnvironment(android.NdkPath, "ANDROID_NDK_HOME", "ANDROID_NDK_ROOT");
        var gradleName = OperatingSystem.IsWindows() ? "gradle.bat" : "gradle";
        var gradle = ResolveExecutable(ConfiguredOrEnvironment(android.GradlePath, "GRADLE_HOME"), gradleName);
        if (string.IsNullOrWhiteSpace(gradle))
        {
            var gradleHome = Environment.GetEnvironmentVariable("GRADLE_HOME");
            if (!string.IsNullOrWhiteSpace(gradleHome))
            {
                var candidate = Path.Combine(Environment.ExpandEnvironmentVariables(gradleHome), "bin", gradleName);
                if (File.Exists(candidate)) gradle = candidate;
            }
        }

        var unreal = configuration.Toolchains.Unreal;
        var engine = ConfiguredOrEnvironment(unreal.EnginePath, "UE_ROOT", "UNREAL_ENGINE_ROOT");
        var ubt = ResolveConfiguredTool(FirstConfigured(unreal.UnrealBuildToolPath), engine);
        var uat = ResolveConfiguredTool(FirstConfigured(unreal.RunUATPath), engine);
        if (!string.IsNullOrWhiteSpace(engine))
        {
            ubt ??= FindFirstExisting(
                Path.Combine(engine, "Engine", "Binaries", "DotNET", "UnrealBuildTool", "UnrealBuildTool.dll"),
                Path.Combine(engine, "Engine", "Binaries", "DotNET", "UnrealBuildTool.exe"));
            uat ??= FindFirstExisting(
                Path.Combine(engine, "Engine", "Build", "BatchFiles", OperatingSystem.IsWindows() ? "RunUAT.bat" : "RunUAT.sh"),
                Path.Combine(engine, "Engine", "Build", "BatchFiles", "RunUAT.sh"));
        }

        var unityConfigured = ConfiguredOrEnvironment(configuration.Toolchains.Unity.EditorPath, "UNITY_EDITOR");
        var unity = ResolveUnityExecutable(unityConfigured);

        return
        [
            new("Android SDK", !string.IsNullOrWhiteSpace(sdk) && Directory.Exists(sdk), sdk,
                !string.IsNullOrWhiteSpace(sdk) && Directory.Exists(sdk) ? "SDK directory found." : "Set toolchains.android.sdkPath or ANDROID_HOME / ANDROID_SDK_ROOT."),
            new("ADB", IsFile(adb), adb,
                IsFile(adb) ? "Android Debug Bridge executable found." : "Install Android SDK Platform-Tools or configure toolchains.android.adbPath. Required for device discovery and deployment, not compilation.", Required: false),
            new("Java", IsFile(java), java,
                IsFile(java) ? "Java executable found." : "Install a JDK and configure toolchains.android.javaHome or JAVA_HOME."),
            new("Android NDK", !string.IsNullOrWhiteSpace(ndk) && Directory.Exists(ndk), ndk,
                !string.IsNullOrWhiteSpace(ndk) && Directory.Exists(ndk) ? "NDK directory found." : "Optional for projects using native C/C++; configure toolchains.android.ndkPath or ANDROID_NDK_HOME / ANDROID_NDK_ROOT.", Required: false),
            new("Gradle", IsFile(gradle), gradle,
                IsFile(gradle) ? "Gradle executable found." : "Optional when the project includes a Gradle Wrapper; configure toolchains.android.gradlePath or install Gradle on PATH.", Required: false),
            new("Unreal Engine", !string.IsNullOrWhiteSpace(engine) && Directory.Exists(engine), engine,
                !string.IsNullOrWhiteSpace(engine) && Directory.Exists(engine) ? "Engine directory found." : "Configure toolchains.unreal.enginePath or UE_ROOT."),
            new("UnrealBuildTool", IsFile(ubt), ubt,
                IsFile(ubt) ? "Build tool found." : "Configure toolchains.unreal.unrealBuildToolPath or verify the engine installation."),
            new("RunUAT", IsFile(uat), uat,
                IsFile(uat) ? "Automation Tool launcher found." : "Configure toolchains.unreal.runUATPath or verify the engine installation. Required for packaging workflows.", Required: false),
            new("Unity Editor", IsFile(unity), unity,
                IsFile(unity) ? "Unity Editor executable found." : "Configure toolchains.unity.editorPath or UNITY_EDITOR.")
        ];
    }

    public static IReadOnlyList<ToolchainCheck> Detect(ProjectConfiguration configuration, string? target)
    {
        var checks = Detect(configuration);
        return target?.Trim().ToLowerInvariant() switch
        {
            "android-native" => checks.Where(check => check.Name is "Android SDK" or "ADB" or "Java" or "Android NDK" or "Gradle").ToArray(),
            "unreal" => checks.Where(check => check.Name is "Unreal Engine" or "UnrealBuildTool" or "RunUAT").ToArray(),
            "unity" => checks.Where(check => check.Name == "Unity Editor").ToArray(),
            _ => checks
        };
    }

    private static string? ConfiguredOrEnvironment(string? configured, params string[] environmentNames)
    {
        if (!string.IsNullOrWhiteSpace(configured))
            return Environment.ExpandEnvironmentVariables(configured);
        foreach (var name in environmentNames)
        {
            var value = Environment.GetEnvironmentVariable(name);
            if (!string.IsNullOrWhiteSpace(value))
                return Environment.ExpandEnvironmentVariables(value);
        }
        return null;
    }

    private static string? FirstConfigured(params string?[] values)
    {
        foreach (var value in values)
        {
            if (!string.IsNullOrWhiteSpace(value))
                return Environment.ExpandEnvironmentVariables(value);
        }
        return null;
    }

    private static string? FindFirstExisting(params string[] paths) =>
        paths.FirstOrDefault(path => File.Exists(path));

    private static string? ResolveConfiguredTool(string? configured, string? engineRoot)
    {
        if (string.IsNullOrWhiteSpace(configured)) return null;
        var expanded = Environment.ExpandEnvironmentVariables(configured);
        if (Path.IsPathRooted(expanded))
            return File.Exists(expanded) ? expanded : null;
        if (!string.IsNullOrWhiteSpace(engineRoot))
        {
            var engineRelative = Path.GetFullPath(Path.Combine(engineRoot, expanded));
            if (File.Exists(engineRelative)) return engineRelative;
        }
        return FindOnPath(expanded) ?? (File.Exists(expanded) ? Path.GetFullPath(expanded) : null);
    }

    private static string? ResolveExecutable(string? configured, string executableName)
    {
        if (string.IsNullOrWhiteSpace(configured)) return FindOnPath(executableName);
        var expanded = Environment.ExpandEnvironmentVariables(configured);
        if (File.Exists(expanded)) return Path.GetFullPath(expanded);
        return FindOnPath(expanded);
    }

    private static bool IsFile(string? path) => !string.IsNullOrWhiteSpace(path) && File.Exists(path);

    private static string? ResolveUnityExecutable(string? configured)
    {
        if (string.IsNullOrWhiteSpace(configured)) return null;
        if (File.Exists(configured)) return configured;
        if (!Directory.Exists(configured)) return null;
        var executable = OperatingSystem.IsWindows() ? "Unity.exe" : "Unity";
        var direct = Path.Combine(configured, executable);
        if (File.Exists(direct)) return direct;
        var macBundle = Path.Combine(configured, "Contents", "MacOS", "Unity");
        return File.Exists(macBundle) ? macBundle : null;
    }

    private static string? FindOnPath(string executable)
    {
        var path = Environment.GetEnvironmentVariable("PATH");
        if (string.IsNullOrWhiteSpace(path)) return null;
        var executableNames = OperatingSystem.IsWindows() && !Path.HasExtension(executable)
            ? new[] { executable }.Concat((Environment.GetEnvironmentVariable("PATHEXT") ?? ".EXE;.CMD;.BAT")
                .Split(';', StringSplitOptions.RemoveEmptyEntries).Select(extension => executable + extension))
            : new[] { executable };
        foreach (var directory in path.Split(Path.PathSeparator, StringSplitOptions.RemoveEmptyEntries))
        {
            foreach (var executableName in executableNames)
            {
                var candidate = Path.Combine(directory.Trim('"'), executableName);
                if (File.Exists(candidate)) return candidate;
            }
        }
        return null;
    }
}
