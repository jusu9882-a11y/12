using _12.Core.Adapters;
using _12.Core.Processes;
using _12.Core.Projects;

namespace _12.Adapters.Unity;

public sealed class UnityAdapter(ProcessRunner runner) : IProjectAdapter
{
    public string TargetType => "unity";
    public Task<ProjectValidationResult> ValidateAsync(ProjectContext context, CancellationToken cancellationToken)
    {
        var errors = new List<string>(); var root = Path.GetFullPath(context.ProjectRoot);
        if (!Directory.Exists(Path.Combine(root, "Assets")) || !Directory.Exists(Path.Combine(root, "ProjectSettings")) || !File.Exists(Path.Combine(root, "Packages", "manifest.json"))) errors.Add("Unity project markers are incomplete (Assets, ProjectSettings, Packages/manifest.json).");
        var editor = ResolveEditor(context.Configuration.Toolchains.Unity.EditorPath);
        if (string.IsNullOrWhiteSpace(editor) || !File.Exists(editor)) errors.Add("Unity Editor executable not found. Configure toolchains.unity.editorPath.");
        return Task.FromResult(new ProjectValidationResult(errors.Count == 0, errors, []));
    }

    public async Task<BuildResult> BuildAsync(BuildRequest request, IProgress<BuildOutput>? output, CancellationToken cancellationToken)
    {
        var root = Path.GetFullPath(request.Project.ProjectRoot); var editor = ResolveEditor(request.Project.Configuration.Toolchains.Unity.EditorPath);
        InstallBuildScript(root);
        if (string.IsNullOrWhiteSpace(editor) || !File.Exists(editor)) return new(false, null, null, TimeSpan.Zero, "Unity Editor executable not found.");
        var profile = request.Project.Configuration.BuildProfiles.TryGetValue(request.Profile, out var p) ? p : new BuildProfile();
        var target = request.Target ?? (string.IsNullOrWhiteSpace(profile.Platform) ? "StandaloneWindows64" : profile.Platform);
        var outputPath = Path.Combine(root, "Builds", target, Path.GetFileName(root) + GetExtension(target));
        var args = new List<string> { "-batchmode", "-quit", "-projectPath", root, "-executeMethod", "Twelve.Editor.BuildAutomation.PerformBuild", "-logFile", "-", "-12BuildTarget", target, "-12OutputPath", outputPath, "-12Configuration", profile.Configuration };
        args.AddRange(profile.Arguments); if (request.AdditionalArguments is not null) args.AddRange(request.AdditionalArguments);
        try
        {
            var result = await runner.RunAsync(new ProcessSpec(editor, args, root), output, cancellationToken);
            var artifact = File.Exists(outputPath) || Directory.Exists(outputPath) ? outputPath : Directory.Exists(Path.GetDirectoryName(outputPath)) ? Directory.GetFiles(Path.GetDirectoryName(outputPath)!, "*", SearchOption.AllDirectories).FirstOrDefault() : null;
            return new(result.ExitCode == 0 && artifact is not null, result.ExitCode, artifact, result.Duration, result.ExitCode == 0 ? artifact is null ? "Unity exited successfully but no output artifact was found." : null : "Unity batch build failed; inspect Editor log output.");
        }
        catch (Exception ex) when (ex is not OperationCanceledException) { return new(false, null, null, TimeSpan.Zero, ex.Message); }
    }

    public Task<DeployResult> DeployAsync(DeployRequest request, CancellationToken cancellationToken) => Task.FromResult(new DeployResult(false, request.DeviceId, "Unity deployment is platform-specific and is not yet available through this adapter."));
    public Task<IReadOnlyList<DeviceInfo>> GetDevicesAsync(CancellationToken cancellationToken) => Task.FromResult<IReadOnlyList<DeviceInfo>>([]);
    public Task CleanAsync(ProjectContext context, CancellationToken cancellationToken)
    {
        cancellationToken.ThrowIfCancellationRequested();
        var root = Path.GetFullPath(context.ProjectRoot);
        if (!Directory.Exists(root)) throw new DirectoryNotFoundException(root);
        var rootInfo = new DirectoryInfo(root);
        if (rootInfo.LinkTarget is not null || rootInfo.Attributes.HasFlag(FileAttributes.ReparsePoint))
            throw new UnauthorizedAccessException("Unity clean refuses a symbolic-link project root.");
        if (!Directory.Exists(Path.Combine(root, "Assets")) ||
            !Directory.Exists(Path.Combine(root, "ProjectSettings")) ||
            !File.Exists(Path.Combine(root, "Packages", "manifest.json")))
            throw new InvalidOperationException("Unity clean requires a valid project (Assets, ProjectSettings, and Packages/manifest.json).");

        foreach (var name in new[] { "Library", "Temp", "Obj", "Logs" })
        {
            cancellationToken.ThrowIfCancellationRequested();
            var path = Path.GetFullPath(Path.Combine(root, name));
            if (!string.Equals(Path.GetDirectoryName(path), root,
                    OperatingSystem.IsWindows() ? StringComparison.OrdinalIgnoreCase : StringComparison.Ordinal))
                throw new InvalidOperationException($"Refusing to clean an unexpected path: {path}");
            if (!Directory.Exists(path)) continue;
            var directory = new DirectoryInfo(path);
            if (directory.LinkTarget is not null || directory.Attributes.HasFlag(FileAttributes.ReparsePoint))
                throw new UnauthorizedAccessException($"Unity clean refuses symbolic-link output directories: {path}");
            Directory.Delete(path, recursive: true);
        }
        return Task.CompletedTask;
    }

    private static void InstallBuildScript(string projectRoot)
    {
        var destination = Path.Combine(projectRoot, "Assets", "Editor", "12Integration", "BuildAutomation.cs");
        if (File.Exists(destination)) return;
        var assembly = typeof(UnityAdapter).Assembly;
        var resource = assembly.GetManifestResourceNames().FirstOrDefault(name => name.EndsWith("Editor.BuildAutomation.cs", StringComparison.Ordinal));
        if (resource is null) throw new InvalidOperationException("Embedded Unity build automation script is missing from the adapter assembly.");
        Directory.CreateDirectory(Path.GetDirectoryName(destination)!);
        using var source = assembly.GetManifestResourceStream(resource) ?? throw new InvalidOperationException("Unable to read embedded Unity build script.");
        using var target = new FileStream(destination, FileMode.CreateNew, FileAccess.Write, FileShare.None);
        source.CopyTo(target);
    }

    private static string? ResolveEditor(string configured)
    {
        if (!string.IsNullOrWhiteSpace(configured)) return Environment.ExpandEnvironmentVariables(configured);
        var path = Environment.GetEnvironmentVariable("UNITY_EDITOR"); if (!string.IsNullOrWhiteSpace(path)) return path;
        return null;
    }
    private static string GetExtension(string target) => target switch { "Android" => ".apk", "StandaloneWindows64" => ".exe", "StandaloneLinux64" => ".x86_64", "StandaloneOSX" => ".app", "iOS" => "", _ => ".build" };
}
