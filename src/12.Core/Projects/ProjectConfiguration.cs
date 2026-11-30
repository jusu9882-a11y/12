using System.Text.Json;
using System.Text.Json.Serialization;
using System.Text.RegularExpressions;

namespace _12.Core.Projects;

public sealed record ProjectConfiguration
{
    private sealed class KebabCaseNamingPolicy : JsonNamingPolicy
    {
        public override string ConvertName(string name) =>
            Regex.Replace(name, "([a-z0-9])([A-Z])", "$1-$2").Replace('_', '-').ToLowerInvariant();
    }

    public const int CurrentVersion = 1;
    [JsonPropertyName("$schema")]
    public string Schema { get; init; } = "https://12-ide.dev/schemas/project.schema.json";
    public int Version { get; init; } = CurrentVersion;
    public ProjectMetadata Project { get; init; } = new();
    public ToolchainConfiguration Toolchains { get; init; } = new();
    public Dictionary<string, BuildProfile> BuildProfiles { get; init; } = new(StringComparer.OrdinalIgnoreCase)
    {
        ["debug"] = new() { Configuration = "Debug" },
        ["release"] = new() { Configuration = "Release" }
    };
    public DeploymentConfiguration Deployment { get; init; } = new();
    public Dictionary<string, LanguageServerConfiguration> LanguageServers { get; init; } = new(StringComparer.OrdinalIgnoreCase);

    public static ProjectConfiguration Load(string path)
    {
        if (string.IsNullOrWhiteSpace(path)) throw new ArgumentException("Value cannot be null or whitespace.", nameof(path));
        var json = File.ReadAllText(path);
        var value = JsonSerializer.Deserialize<ProjectConfiguration>(json, JsonOptions)
            ?? throw new InvalidDataException("Project configuration is empty or invalid.");
        if (value.Version != CurrentVersion)
            throw new NotSupportedException($"12.project.json version {value.Version} is not supported. Current version: {CurrentVersion}.");
        return value;
    }

    public async Task SaveAsync(string path, CancellationToken cancellationToken = default)
    {
        if (string.IsNullOrWhiteSpace(path)) throw new ArgumentException("Value cannot be null or whitespace.", nameof(path));
        var fullPath = Path.GetFullPath(path);
        Directory.CreateDirectory(Path.GetDirectoryName(fullPath)!);
        var temporaryPath = fullPath + ".tmp";
        await using (var stream = new FileStream(temporaryPath, FileMode.Create, FileAccess.Write, FileShare.None, 4096, FileOptions.Asynchronous))
            await JsonSerializer.SerializeAsync(stream, this, JsonOptions, cancellationToken);
        File.Move(temporaryPath, fullPath, overwrite: true);
    }

    private static readonly JsonSerializerOptions JsonOptions = new(JsonSerializerDefaults.Web)
    {
        WriteIndented = true,
        Converters = { new JsonStringEnumConverter(new KebabCaseNamingPolicy()) }
    };
}

public sealed record ProjectMetadata
{
    public string Name { get; init; } = "";
    public string Target { get; init; } = "";
    public string Root { get; init; } = ".";
    public string Description { get; init; } = "";
}

public sealed record ToolchainConfiguration
{
    public AndroidToolchain Android { get; init; } = new();
    public UnrealToolchain Unreal { get; init; } = new();
    public UnityToolchain Unity { get; init; } = new();
}

public sealed record AndroidToolchain { public string SdkPath { get; init; } = ""; public string NdkPath { get; init; } = ""; public string JavaHome { get; init; } = ""; public string GradlePath { get; init; } = ""; public string AdbPath { get; init; } = ""; }
public sealed record UnrealToolchain { public string EnginePath { get; init; } = ""; public string UnrealBuildToolPath { get; init; } = ""; public string RunUATPath { get; init; } = ""; }
public sealed record UnityToolchain { public string EditorPath { get; init; } = ""; }
public sealed record BuildProfile { public string Configuration { get; init; } = "Debug"; public string Platform { get; init; } = ""; public string[] Arguments { get; init; } = []; }
public sealed record DeploymentConfiguration { public string DefaultDevice { get; init; } = ""; public bool AutoDeploy { get; init; } }

public sealed record LanguageServerConfiguration
{
    public string Command { get; init; } = "";
    public string[] Arguments { get; init; } = [];
    public Dictionary<string, string> Environment { get; init; } = new(StringComparer.OrdinalIgnoreCase);
}
