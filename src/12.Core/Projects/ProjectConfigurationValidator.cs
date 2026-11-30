namespace _12.Core.Projects;

public sealed record ConfigurationIssue(string Code, string Message);
public sealed record ConfigurationValidationResult(bool IsValid, string ResolvedProjectRoot, IReadOnlyList<ConfigurationIssue> Errors, IReadOnlyList<ConfigurationIssue> Warnings);

public static class ProjectConfigurationValidator
{
    private static readonly HashSet<string> Targets = new(StringComparer.OrdinalIgnoreCase) { "android-native", "unreal", "unity" };

    public static ConfigurationValidationResult Validate(ProjectConfiguration configuration, string configurationFilePath)
    {
        ArgumentNullException.ThrowIfNull(configuration);
        ArgumentException.ThrowIfNullOrWhiteSpace(configurationFilePath);
        var errors = new List<ConfigurationIssue>(); var warnings = new List<ConfigurationIssue>();
        if (configuration.Version != ProjectConfiguration.CurrentVersion) errors.Add(new("unsupported-version", $"Configuration version {configuration.Version} is not supported."));
        if (string.IsNullOrWhiteSpace(configuration.Project.Name)) errors.Add(new("missing-name", "Project name is required."));
        if (!Targets.Contains(configuration.Project.Target)) errors.Add(new("unsupported-target", $"Target '{configuration.Project.Target}' is not supported."));
        var configDirectory = Path.GetDirectoryName(Path.GetFullPath(configurationFilePath))!;
        var rootValue = Environment.ExpandEnvironmentVariables(configuration.Project.Root);
        var projectRoot = Path.GetFullPath(Path.IsPathRooted(rootValue) ? rootValue : Path.Combine(configDirectory, rootValue));
        if (!Directory.Exists(projectRoot)) errors.Add(new("missing-project-root", $"Project root does not exist: {projectRoot}"));
        if (configuration.BuildProfiles.Count == 0) warnings.Add(new("no-build-profiles", "No build profiles are configured."));
        foreach (var profile in configuration.BuildProfiles)
        {
            if (string.IsNullOrWhiteSpace(profile.Value.Configuration)) errors.Add(new("empty-build-configuration", $"Build profile '{profile.Key}' has an empty configuration."));
            if (profile.Value.Arguments.Any(argument => argument is null)) errors.Add(new("null-build-argument", $"Build profile '{profile.Key}' contains a null argument."));
        }
        return new(errors.Count == 0, projectRoot, errors, warnings);
    }

    public static string ResolveConfiguredPath(string configuredPath, string baseDirectory)
    {
        if (string.IsNullOrWhiteSpace(configuredPath)) return string.Empty;
        var expanded = Environment.ExpandEnvironmentVariables(configuredPath);
        return Path.GetFullPath(Path.IsPathRooted(expanded) ? expanded : Path.Combine(baseDirectory, expanded));
    }
}
