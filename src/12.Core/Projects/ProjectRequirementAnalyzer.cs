using System.Text.RegularExpressions;

namespace _12.Core.Projects;

public sealed record ProjectRequirementCheck(string Name, bool Available, bool Required, string Detail);

public static class ProjectRequirementAnalyzer
{
    public static IReadOnlyList<ProjectRequirementCheck> Analyze(string projectRoot, string target, ToolchainConfiguration toolchains)
    {
        ArgumentException.ThrowIfNullOrWhiteSpace(projectRoot);
        ArgumentNullException.ThrowIfNull(toolchains);
        var root = Path.GetFullPath(projectRoot);
        if (!Directory.Exists(root)) throw new DirectoryNotFoundException(root);

        return target.Trim().ToLowerInvariant() switch
        {
            "android-native" => AnalyzeAndroid(root, toolchains.Android),
            "unreal" => AnalyzeUnreal(root),
            "unity" => AnalyzeUnity(root),
            _ => []
        };
    }

    private static IReadOnlyList<ProjectRequirementCheck> AnalyzeAndroid(string root, AndroidToolchain toolchain)
    {
        var wrapperName = OperatingSystem.IsWindows() ? "gradlew.bat" : "gradlew";
        var wrapper = Path.Combine(root, wrapperName);
        var wrapperProperties = Path.Combine(root, "gradle", "wrapper", "gradle-wrapper.properties");
        var wrapperJar = Path.Combine(root, "gradle", "wrapper", "gradle-wrapper.jar");
        var gradleFiles = Directory.EnumerateFiles(root, "*.gradle*", SearchOption.AllDirectories)
            .Where(path => !path.Contains($"{Path.DirectorySeparatorChar}build{Path.DirectorySeparatorChar}", StringComparison.OrdinalIgnoreCase)
                && !path.Contains($"{Path.DirectorySeparatorChar}.gradle{Path.DirectorySeparatorChar}", StringComparison.OrdinalIgnoreCase))
            .Take(200).ToArray();
        var scriptExists = gradleFiles.Length > 0 || File.Exists(wrapper);
        var compileSdk = FindIntegerSetting(gradleFiles, @"compileSdk(?:Version)?\s*(?:=\s*)?(?:\(?\s*)?(\d{2,3})");
        var sdkRoot = !string.IsNullOrWhiteSpace(toolchain.SdkPath)
            ? Environment.ExpandEnvironmentVariables(toolchain.SdkPath)
            : Environment.GetEnvironmentVariable("ANDROID_HOME") ?? Environment.GetEnvironmentVariable("ANDROID_SDK_ROOT");
        var platformAvailable = compileSdk is null || (!string.IsNullOrWhiteSpace(sdkRoot)
            && Directory.Exists(Path.Combine(sdkRoot, "platforms", "android-" + compileSdk.Value)));

        return
        [
            new("Gradle build scripts", scriptExists, true, scriptExists ? "Gradle build configuration found." : "No Gradle build scripts or wrapper were found in the project root."),
            new("Gradle Wrapper launcher", File.Exists(wrapper), true, File.Exists(wrapper) ? $"Wrapper launcher found: {wrapperName}." : $"Missing {wrapperName}; generate or restore the Gradle Wrapper."),
            new("Gradle Wrapper metadata", File.Exists(wrapperProperties), true, File.Exists(wrapperProperties) ? "Wrapper distribution configuration found." : "Missing gradle/wrapper/gradle-wrapper.properties."),
            new("Gradle Wrapper JAR", File.Exists(wrapperJar), true, File.Exists(wrapperJar) ? "Wrapper JAR found." : "Missing gradle/wrapper/gradle-wrapper.jar."),
            new("Android compile SDK", compileSdk is null || platformAvailable, compileSdk is not null,
                compileSdk is null ? "compileSdk was not detected automatically; verify it in the Android Gradle plugin configuration."
                    : platformAvailable ? $"Android SDK platform android-{compileSdk.Value} is installed."
                    : $"Project requests android-{compileSdk.Value}; install that SDK platform or correct the configured SDK path.")
        ];
    }

    private static IReadOnlyList<ProjectRequirementCheck> AnalyzeUnreal(string root)
    {
        var project = Directory.EnumerateFiles(root, "*.uproject", SearchOption.TopDirectoryOnly).FirstOrDefault();
        var hasContent = Directory.Exists(Path.Combine(root, "Content"));
        var hasSource = Directory.Exists(Path.Combine(root, "Source"));
        return
        [
            new("Unreal project descriptor", project is not null, true, project is null ? "No .uproject descriptor exists in the project root." : $"Project descriptor found: {Path.GetFileName(project)}."),
            new("Unreal project content/source", hasContent || hasSource, false, hasContent || hasSource ? "Content or Source directory found." : "Neither Content nor Source exists at the root; verify this is a valid project layout.")
        ];
    }

    private static IReadOnlyList<ProjectRequirementCheck> AnalyzeUnity(string root)
    {
        var assets = Directory.Exists(Path.Combine(root, "Assets"));
        var settings = Directory.Exists(Path.Combine(root, "ProjectSettings"));
        var manifest = File.Exists(Path.Combine(root, "Packages", "manifest.json"));
        return
        [
            new("Unity Assets directory", assets, true, assets ? "Assets directory found." : "Required Assets directory is missing."),
            new("Unity ProjectSettings directory", settings, true, settings ? "ProjectSettings directory found." : "Required ProjectSettings directory is missing."),
            new("Unity package manifest", manifest, true, manifest ? "Packages/manifest.json found." : "Required Packages/manifest.json is missing.")
        ];
    }

    private static int? FindIntegerSetting(IEnumerable<string> files, string pattern)
    {
        foreach (var file in files)
        {
            try
            {
                var match = Regex.Match(File.ReadAllText(file), pattern, RegexOptions.IgnoreCase | RegexOptions.CultureInvariant);
                if (match.Success && int.TryParse(match.Groups[1].Value, out var value)) return value;
            }
            catch (IOException) { }
            catch (UnauthorizedAccessException) { }
        }
        return null;
    }
}
