namespace _12.Core.Adapters;

public interface IProjectAdapter
{
    string TargetType { get; }
    Task<ProjectValidationResult> ValidateAsync(ProjectContext context, CancellationToken cancellationToken);
    Task<BuildResult> BuildAsync(BuildRequest request, IProgress<BuildOutput>? output, CancellationToken cancellationToken);
    Task<DeployResult> DeployAsync(DeployRequest request, CancellationToken cancellationToken);
    Task<IReadOnlyList<DeviceInfo>> GetDevicesAsync(CancellationToken cancellationToken);
    Task CleanAsync(ProjectContext context, CancellationToken cancellationToken);
}

public sealed record ProjectContext(string ProjectRoot, Projects.ProjectConfiguration Configuration);
public sealed record ProjectValidationResult(bool IsValid, IReadOnlyList<string> Errors, IReadOnlyList<string> Warnings);
public sealed record BuildRequest(ProjectContext Project, string Profile, string? Target = null, IReadOnlyList<string>? AdditionalArguments = null);
public sealed record BuildResult(bool Succeeded, int? ExitCode, string? ArtifactPath, TimeSpan Duration, string? Error = null);
public sealed record DeployRequest(ProjectContext Project, string DeviceId, string? ArtifactPath = null);
public sealed record DeployResult(bool Succeeded, string DeviceId, string? Message = null);
public sealed record DeviceInfo(string Id, string Name, string Platform, string State, string? Version = null);
public sealed record BuildOutput(DateTimeOffset Timestamp, string Stream, string Text);
