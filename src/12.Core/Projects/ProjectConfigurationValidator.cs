namespace _12.Core.Projects;

public sealed record ConfigurationIssue(string Code, string Message);
public sealed record ConfigurationValidationResult(bool IsValid, string ResolvedProjectRoot, IReadOnlyList<ConfigurationIssue> Errors, IReadOnlyList<ConfigurationIssue> Warnings);

public static class ProjectConfigurationValidator
{
    private static readonly HashSet<string> Targets = new(StringComparer.OrdinalIgnoreCase) { "android-native", "unreal", "unity" };

    public static ConfigurationValidationResult Validate(ProjectConfiguration configuration, string configurationFilePath)
    {
        ArgumentNullException.ThrowIfNull(configuration);
        if (string.IsNullOrWhiteSpace(configurationFilePath)) throw new ArgumentException("Value cannot be null or whitespace.", nameof(configurationFilePath));
        var errors = new List<ConfigurationIssue>();
        var warnings = new List<ConfigurationIssue>();

        if (configuration.Version != ProjectConfiguration.CurrentVersion)
            errors.Add(new("unsupported-version", $"Configuration version {configuration.Version} is not supported."));

        var project = configuration.Project;
        if (project is null)
        {
            errors.Add(new("missing-project", "The project section is missing or null."));
            project = new ProjectMetadata();
        }

        if (string.IsNullOrWhiteSpace(project.Name))
            errors.Add(new("missing-name", "Project name is required."));
        if (!Targets.Contains(project.Target ?? string.Empty))
            errors.Add(new("unsupported-target", $"Target '{project.Target}' is not supported."));

        var resolvedRoot = string.Empty;
        try
        {
            var configDirectory = Path.GetDirectoryName(Path.GetFullPath(configurationFilePath))!;
            var configuredRoot = string.IsNullOrWhiteSpace(project.Root) ? "." : project.Root;
            var rootValue = Environment.ExpandEnvironmentVariables(configuredRoot);
            resolvedRoot = Path.GetFullPath(Path.IsPathRooted(rootValue) ? rootValue : Path.Combine(configDirectory, rootValue));
            if (!Directory.Exists(resolvedRoot))
                errors.Add(new("missing-project-root", $"Project root does not exist: {resolvedRoot}"));
            if (string.IsNullOrWhiteSpace(project.Root))
                warnings.Add(new("default-project-root", "Project root was empty; the configuration directory will be used."));
        }
        catch (Exception exception) when (exception is ArgumentException or NotSupportedException or PathTooLongException)
        {
            errors.Add(new("invalid-project-root", $"Project root is invalid: {exception.Message}"));
        }

        if (configuration.BuildProfiles is null)
        {
            errors.Add(new("missing-build-profiles", "The buildProfiles section is missing or null."));
        }
        else
        {
            if (configuration.BuildProfiles.Count == 0)
                warnings.Add(new("no-build-profiles", "No build profiles are configured."));
            foreach (var profile in configuration.BuildProfiles)
            {
                if (profile.Value is null)
                {
                    errors.Add(new("null-build-profile", $"Build profile '{profile.Key}' is null."));
                    continue;
                }
                if (string.IsNullOrWhiteSpace(profile.Value.Configuration))
                    errors.Add(new("empty-build-configuration", $"Build profile '{profile.Key}' has an empty configuration."));
                if (profile.Value.Arguments is null || profile.Value.Arguments.Any(argument => argument is null))
                    errors.Add(new("null-build-argument", $"Build profile '{profile.Key}' contains missing or null arguments."));
            }
        }

        return new(errors.Count == 0, resolvedRoot, errors, warnings);
    }

    public static string ResolveConfiguredPath(string configuredPath, string baseDirectory)
    {
        if (string.IsNullOrWhiteSpace(configuredPath)) return string.Empty;
        var expanded = Environment.ExpandEnvironmentVariables(configuredPath);
        return Path.GetFullPath(Path.IsPathRooted(expanded) ? expanded : Path.Combine(baseDirectory, expanded));
    }
}
