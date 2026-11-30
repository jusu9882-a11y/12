using _12.Core.Adapters;
using _12.Core.Processes;
using _12.Core.Projects;

namespace _12.Adapters.Unreal;

public sealed class UnrealAdapter(ProcessRunner runner) : IProjectAdapter
{
    public string TargetType => "unreal";

    public Task<ProjectValidationResult> ValidateAsync(ProjectContext context, CancellationToken cancellationToken)
    {
        var errors = new List<string>(); var root = Path.GetFullPath(context.ProjectRoot);
        if (!Directory.EnumerateFiles(root, "*.uproject", SearchOption.TopDirectoryOnly).Any()) errors.Add("No .uproject file found in project root.");
        var engine = Resolve(context.Configuration.Toolchains.Unreal.EnginePath, "UNREAL_ENGINE_ROOT");
        if (string.IsNullOrWhiteSpace(engine) || !Directory.Exists(engine)) errors.Add("Unreal Engine installation not found. Configure toolchains.unreal.enginePath.");
        else if (!File.Exists(ResolveTool(context.Configuration.Toolchains.Unreal.UnrealBuildToolPath, engine, "Engine", "Binaries", "DotNET", "UnrealBuildTool", "UnrealBuildTool.dll"))) errors.Add("UnrealBuildTool was not found at the configured engine location.");
        return Task.FromResult(new ProjectValidationResult(errors.Count == 0, errors, []));
    }

    public async Task<BuildResult> BuildAsync(BuildRequest request, IProgress<BuildOutput>? output, CancellationToken cancellationToken)
    {
        var root = Path.GetFullPath(request.Project.ProjectRoot); var project = Directory.EnumerateFiles(root, "*.uproject", SearchOption.TopDirectoryOnly).FirstOrDefault();
        if (project is null) return new(false, null, null, TimeSpan.Zero, "No .uproject file found.");
        var engine = Resolve(request.Project.Configuration.Toolchains.Unreal.EnginePath, "UNREAL_ENGINE_ROOT");
        if (string.IsNullOrWhiteSpace(engine)) return new(false, null, null, TimeSpan.Zero, "Unreal Engine path is not configured.");
        var configured = request.Project.Configuration.Toolchains.Unreal.UnrealBuildToolPath;
        var ubt = ResolveTool(configured, engine, "Engine", "Binaries", "DotNET", "UnrealBuildTool", "UnrealBuildTool.dll");
        var target = request.Target ?? Path.GetFileNameWithoutExtension(project) + "Editor";
        var profile = request.Project.Configuration.BuildProfiles.TryGetValue(request.Profile, out var p) ? p : new BuildProfile();
        var platform = string.IsNullOrWhiteSpace(profile.Platform) ? "Win64" : profile.Platform;
        var config = profile.Configuration;
        var args = new List<string> { target, platform, config, $"-Project={project}", "-WaitMutex" }; args.AddRange(profile.Arguments); if (request.AdditionalArguments is not null) args.AddRange(request.AdditionalArguments);
        try
        {
            var executable = ubt.EndsWith(".dll", StringComparison.OrdinalIgnoreCase) ? "dotnet" : ubt;
            if (executable == "dotnet") args.Insert(0, ubt);
            var result = await runner.RunAsync(new ProcessSpec(executable, args, root), output, cancellationToken);
            return new(result.ExitCode == 0, result.ExitCode, null, result.Duration, result.ExitCode == 0 ? null : "UnrealBuildTool failed; inspect build output.");
        }
        catch (Exception ex) when (ex is not OperationCanceledException) { return new(false, null, null, TimeSpan.Zero, ex.Message); }
    }

    public Task<DeployResult> DeployAsync(DeployRequest request, CancellationToken cancellationToken) => Task.FromResult(new DeployResult(false, request.DeviceId, "Generic Unreal deployment requires a platform-specific RunUAT target and device configuration."));
    public Task<IReadOnlyList<DeviceInfo>> GetDevicesAsync(CancellationToken cancellationToken) => Task.FromResult<IReadOnlyList<DeviceInfo>>([]);

    public async Task CleanAsync(ProjectContext context, CancellationToken cancellationToken)
    {
        var root = Path.GetFullPath(context.ProjectRoot); var project = Directory.EnumerateFiles(root, "*.uproject").FirstOrDefault() ?? throw new FileNotFoundException(".uproject file not found.");
        var engine = Resolve(context.Configuration.Toolchains.Unreal.EnginePath, "UNREAL_ENGINE_ROOT") ?? throw new DirectoryNotFoundException("Unreal Engine path is not configured.");
        var ubt = ResolveTool(context.Configuration.Toolchains.Unreal.UnrealBuildToolPath, engine, "Engine", "Binaries", "DotNET", "UnrealBuildTool", "UnrealBuildTool.dll");
        var target = Path.GetFileNameWithoutExtension(project) + "Editor"; var args = new List<string> { target, "Win64", "Development", $"-Project={project}", "-Clean", "-WaitMutex" };
        var executable = ubt.EndsWith(".dll", StringComparison.OrdinalIgnoreCase) ? "dotnet" : ubt; if (executable == "dotnet") args.Insert(0, ubt);
        var result = await runner.RunAsync(new ProcessSpec(executable, args, root), null, cancellationToken);
        if (result.ExitCode != 0) throw new InvalidOperationException($"UnrealBuildTool clean exited with code {result.ExitCode}.");
    }

    public async Task<BuildResult> PackageAsync(ProjectContext context, string platform, string configuration, string outputDirectory, IProgress<BuildOutput>? output, CancellationToken cancellationToken)
    {
        var engine = Resolve(context.Configuration.Toolchains.Unreal.EnginePath, "UNREAL_ENGINE_ROOT");
        if (string.IsNullOrWhiteSpace(engine)) return new(false, null, null, TimeSpan.Zero, "Unreal Engine path is not configured.");
        var uat = ResolveTool(context.Configuration.Toolchains.Unreal.RunUATPath, engine, "Engine", "Build", "BatchFiles", OperatingSystem.IsWindows() ? "RunUAT.bat" : "RunUAT.sh");
        var project = Directory.EnumerateFiles(Path.GetFullPath(context.ProjectRoot), "*.uproject").FirstOrDefault();
        if (project is null) return new(false, null, null, TimeSpan.Zero, "No .uproject file found.");
        var args = new List<string> { "BuildCookRun", $"-project={project}", "-noP4", "-build", "-cook", "-stage", "-pak", "-archive", $"-archivedirectory={Path.GetFullPath(outputDirectory)}", $"-platform={platform}", $"-clientconfig={configuration}" };
        var result = await runner.RunAsync(new ProcessSpec(uat, args, context.ProjectRoot), output, cancellationToken);
        return new(result.ExitCode == 0, result.ExitCode, Directory.Exists(outputDirectory) ? Path.GetFullPath(outputDirectory) : null, result.Duration, result.ExitCode == 0 ? null : "RunUAT packaging failed.");
    }

    private static string? Resolve(string configured, string environment) => !string.IsNullOrWhiteSpace(configured) ? Environment.ExpandEnvironmentVariables(configured) : Environment.GetEnvironmentVariable(environment);
    private static string ResolveTool(string configured, string root, params string[] parts) => !string.IsNullOrWhiteSpace(configured) ? Path.GetFullPath(configured) : Path.Combine(new[] { root }.Concat(parts).ToArray());
}
