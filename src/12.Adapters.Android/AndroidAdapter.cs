using System.Text.RegularExpressions;
using _12.Core.Adapters;
using _12.Core.Processes;
using _12.Core.Projects;

namespace _12.Adapters.Android;

public sealed class AndroidAdapter(ProcessRunner runner) : IProjectAdapter
{
    public string TargetType => "android-native";

    public Task<ProjectValidationResult> ValidateAsync(ProjectContext context, CancellationToken cancellationToken)
    {
        var errors = new List<string>(); var warnings = new List<string>();
        var root = Path.GetFullPath(context.ProjectRoot);
        var wrapper = Path.Combine(root, OperatingSystem.IsWindows() ? "gradlew.bat" : "gradlew");
        if (!File.Exists(wrapper)) errors.Add($"Gradle Wrapper not found: {wrapper}");
        var sdk = Resolve(context.Configuration.Toolchains.Android.SdkPath, "ANDROID_HOME", "ANDROID_SDK_ROOT");
        if (string.IsNullOrWhiteSpace(sdk) || !Directory.Exists(sdk)) errors.Add("Android SDK not found. Configure toolchains.android.sdkPath or ANDROID_HOME.");
        var java = Resolve(context.Configuration.Toolchains.Android.JavaHome, "JAVA_HOME");
        if (string.IsNullOrWhiteSpace(java) || !Directory.Exists(java)) warnings.Add("JAVA_HOME is not configured; Gradle may use its own JDK or fail to start.");
        return Task.FromResult(new ProjectValidationResult(errors.Count == 0, errors, warnings));
    }

    public async Task<BuildResult> BuildAsync(BuildRequest request, IProgress<BuildOutput>? output, CancellationToken cancellationToken)
    {
        var root = Path.GetFullPath(request.Project.ProjectRoot);
        var wrapper = Path.Combine(root, OperatingSystem.IsWindows() ? "gradlew.bat" : "gradlew");
        if (!File.Exists(wrapper)) return new(false, null, null, TimeSpan.Zero, "Gradle Wrapper is missing.");
        var profile = request.Project.Configuration.BuildProfiles.TryGetValue(request.Profile, out var p) ? p : new BuildProfile();
        var task = request.Target ?? (profile.Configuration.Equals("Release", StringComparison.OrdinalIgnoreCase) ? "assembleRelease" : "assembleDebug");
        var args = new List<string> { task, "--console=plain" }; args.AddRange(profile.Arguments); if (request.AdditionalArguments is not null) args.AddRange(request.AdditionalArguments);
        try
        {
            var result = await runner.RunAsync(new ProcessSpec(wrapper, args, root), output, cancellationToken);
            var artifacts = Directory.Exists(root) ? Directory.GetFiles(root, "*.*", SearchOption.AllDirectories).Where(path => path.Contains(Path.Combine("build", "outputs"), StringComparison.OrdinalIgnoreCase) && (Path.GetExtension(path).Equals(".apk", StringComparison.OrdinalIgnoreCase) || Path.GetExtension(path).Equals(".aab", StringComparison.OrdinalIgnoreCase))).OrderByDescending(File.GetLastWriteTimeUtc).ToArray() : Array.Empty<string>();
            var artifact = artifacts.FirstOrDefault();
            return new(result.ExitCode == 0, result.ExitCode, artifact, result.Duration, result.ExitCode == 0 ? null : "Gradle build failed; inspect build output.");
        }
        catch (Exception ex) when (ex is not OperationCanceledException) { return new(false, null, null, TimeSpan.Zero, ex.Message); }
    }

    public Task<DeployResult> DeployAsync(DeployRequest request, CancellationToken cancellationToken)
    {
        var adb = Resolve(request.Project.Configuration.Toolchains.Android.AdbPath, "ADB", null);
        if (string.IsNullOrWhiteSpace(adb))
        {
            var sdk = Resolve(request.Project.Configuration.Toolchains.Android.SdkPath, "ANDROID_HOME", "ANDROID_SDK_ROOT");
            adb = string.IsNullOrWhiteSpace(sdk)
                ? (OperatingSystem.IsWindows() ? "adb.exe" : "adb")
                : Path.Combine(sdk, "platform-tools", OperatingSystem.IsWindows() ? "adb.exe" : "adb");
        }
        return DeployAsync(request, adb, cancellationToken);
    }

    public async Task<DeployResult> DeployAsync(DeployRequest request, string adbExecutable, CancellationToken cancellationToken)
    {
        if (string.IsNullOrWhiteSpace(adbExecutable)) throw new ArgumentException("Value cannot be null or whitespace.", nameof(adbExecutable));
        var apk = request.ArtifactPath;
        if (string.IsNullOrWhiteSpace(apk) || !File.Exists(apk)) return new(false, request.DeviceId, "APK artifact does not exist.");
        try
        {
            var install = await runner.RunAsync(new ProcessSpec(adbExecutable, ["-s", request.DeviceId, "install", "-r", Path.GetFullPath(apk)], request.Project.ProjectRoot), null, cancellationToken);
            return new(install.ExitCode == 0, request.DeviceId, install.ExitCode == 0 ? "APK installed." : "ADB install failed; check device authorization and logs.");
        }
        catch (Exception ex) when (ex is not OperationCanceledException) { return new(false, request.DeviceId, ex.Message); }
    }

    public Task<IReadOnlyList<DeviceInfo>> GetDevicesAsync(CancellationToken cancellationToken)
    {
        var configured = Environment.GetEnvironmentVariable("ADB");
        var adb = !string.IsNullOrWhiteSpace(configured) ? configured : (OperatingSystem.IsWindows() ? "adb.exe" : "adb");
        return GetDevicesAsync(adb, cancellationToken);
    }

    public async Task<IReadOnlyList<DeviceInfo>> GetDevicesAsync(string adbExecutable, CancellationToken cancellationToken)
    {
        if (string.IsNullOrWhiteSpace(adbExecutable)) throw new ArgumentException("Value cannot be null or whitespace.", nameof(adbExecutable));
        var capture = await runner.RunCaptureAsync(new ProcessSpec(adbExecutable, ["devices", "-l"], Environment.CurrentDirectory), cancellationToken);
        if (capture.Result.ExitCode != 0) throw new InvalidOperationException($"ADB devices failed with exit code {capture.Result.ExitCode}: {capture.StandardError}");
        return ParseDevices(capture.StandardOutput);
    }

    public async Task CleanAsync(ProjectContext context, CancellationToken cancellationToken)
    {
        var root = Path.GetFullPath(context.ProjectRoot); var wrapper = Path.Combine(root, OperatingSystem.IsWindows() ? "gradlew.bat" : "gradlew");
        if (!File.Exists(wrapper)) throw new FileNotFoundException("Gradle Wrapper not found.", wrapper);
        var result = await runner.RunAsync(new ProcessSpec(wrapper, ["clean", "--console=plain"], root), null, cancellationToken);
        if (result.ExitCode != 0) throw new InvalidOperationException($"Gradle clean exited with code {result.ExitCode}.");
    }

    public static IReadOnlyList<DeviceInfo> ParseDevices(string output) => output.Split('\n', StringSplitOptions.RemoveEmptyEntries).Skip(1).Select(line => line.Trim()).Where(line => line.Length > 0).Select(line =>
    {
        var parts = Regex.Split(line, "\\s+"); var id = parts[0]; var state = parts.Length > 1 ? parts[1] : "unknown";
        var model = parts.FirstOrDefault(p => p.StartsWith("model:", StringComparison.Ordinal))?.Split(':', 2)[1] ?? id;
        var version = parts.FirstOrDefault(p => p.StartsWith("device:", StringComparison.Ordinal))?.Split(':', 2)[1];
        return new DeviceInfo(id, model, "Android", state, version);
    }).ToArray();

    private static string? Resolve(string configured, string? env1, string? env2 = null) => !string.IsNullOrWhiteSpace(configured) ? Environment.ExpandEnvironmentVariables(configured) : (env1 is null ? null : Environment.GetEnvironmentVariable(env1)) ?? (env2 is null ? null : Environment.GetEnvironmentVariable(env2));
}
