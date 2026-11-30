using System.Text.Json;
using System.Text.RegularExpressions;

namespace _12.Core.Projects;

public sealed record ProjectRequirementCheck(string Name, bool Available, bool Required, string Detail);

public static class ProjectRequirementAnalyzer
{
    public static IReadOnlyList<ProjectRequirementCheck> Analyze(string projectRoot, string target, ToolchainConfiguration toolchains)
    {
        if (string.IsNullOrWhiteSpace(projectRoot)) throw new ArgumentException("Value cannot be null or whitespace.", nameof(projectRoot));
        ArgumentNullException.ThrowIfNull(toolchains);
        var root = Path.GetFullPath(projectRoot);
        if (!Directory.Exists(root)) throw new DirectoryNotFoundException(root);

        return target.Trim().ToLowerInvariant() switch
        {
            "android-native" => AnalyzeAndroid(root, toolchains.Android),
            "unreal" => AnalyzeUnreal(root, toolchains.Unreal),
            "unity" => AnalyzeUnity(root, toolchains.Unity),
            _ => []
        };
    }

    private static IReadOnlyList<ProjectRequirementCheck> AnalyzeAndroid(string root, AndroidToolchain toolchain)
    {
        var wrapperName = OperatingSystem.IsWindows() ? "gradlew.bat" : "gradlew";
        var wrapper = Path.Combine(root, wrapperName);
        var wrapperProperties = Path.Combine(root, "gradle", "wrapper", "gradle-wrapper.properties");
        var wrapperJar = Path.Combine(root, "gradle", "wrapper", "gradle-wrapper.jar");
        var gradleFiles = EnumerateGradleFiles(root).ToArray();
        var scriptExists = gradleFiles.Length > 0 || File.Exists(wrapper);
        var compileSdk = FindIntegerSetting(gradleFiles, @"compileSdk(?:Version)?\s*(?:=\s*)?(?:\(?\s*)?(\d{2,3})")
            ?? FindCatalogIntegerSetting(root, gradleFiles, "compileSdk");
        var minSdk = FindIntegerSetting(gradleFiles, @"minSdk(?:Version)?\s*(?:=\s*)?(?:\(?\s*)?(\d{1,3})")
            ?? FindCatalogIntegerSetting(root, gradleFiles, "minSdk");
        var targetSdk = FindIntegerSetting(gradleFiles, @"targetSdk(?:Version)?\s*(?:=\s*)?(?:\(?\s*)?(\d{1,3})")
            ?? FindCatalogIntegerSetting(root, gradleFiles, "targetSdk");
        var buildToolsVersion = FindStringSetting(gradleFiles, @"buildToolsVersion\s*(?:=\s*)?[""'](\d+\.\d+\.\d+)[""']");
        var ndkVersion = FindStringSetting(gradleFiles, @"ndkVersion\s*(?:=\s*)?[""']([0-9]+\.[0-9]+\.[0-9]+(?:\.[0-9]+)?)[""']");
        var sdkRoot = !string.IsNullOrWhiteSpace(toolchain.SdkPath)
            ? Environment.ExpandEnvironmentVariables(toolchain.SdkPath)
            : Environment.GetEnvironmentVariable("ANDROID_HOME") ?? Environment.GetEnvironmentVariable("ANDROID_SDK_ROOT");
        var platformAvailable = compileSdk is null || (!string.IsNullOrWhiteSpace(sdkRoot)
            && Directory.Exists(Path.Combine(sdkRoot, "platforms", "android-" + compileSdk.Value)));
        var ndkPath = !string.IsNullOrWhiteSpace(toolchain.NdkPath)
            ? Environment.ExpandEnvironmentVariables(toolchain.NdkPath) : null;
        var ndkAvailable = IsAndroidNdkAvailable(sdkRoot, ndkPath, ndkVersion);

        return
        [
            new("Gradle build scripts", scriptExists, true, scriptExists ? "Gradle build configuration found." : "No Gradle build scripts or wrapper were found in the project root."),
            new("Gradle Wrapper launcher", File.Exists(wrapper), true, File.Exists(wrapper) ? $"Wrapper launcher found: {wrapperName}." : $"Missing {wrapperName}; generate or restore the Gradle Wrapper."),
            new("Gradle Wrapper metadata", File.Exists(wrapperProperties), true, File.Exists(wrapperProperties) ? "Wrapper distribution configuration found." : "Missing gradle/wrapper/gradle-wrapper.properties."),
            new("Gradle Wrapper JAR", File.Exists(wrapperJar), true, File.Exists(wrapperJar) ? "Wrapper JAR found." : "Missing gradle/wrapper/gradle-wrapper.jar."),
            new("Android compile SDK", compileSdk is null || platformAvailable, compileSdk is not null,
                compileSdk is null ? "compileSdk was not detected as a literal integer; verify values supplied through variables or version catalogs."
                    : platformAvailable ? $"Android SDK platform android-{compileSdk.Value} is installed."
                    : $"Project requests android-{compileSdk.Value}; install that SDK platform or correct the configured SDK path."),
            new("Android build tools", buildToolsVersion is null || (!string.IsNullOrWhiteSpace(sdkRoot)
                    && Directory.Exists(Path.Combine(sdkRoot, "build-tools", buildToolsVersion))),
                buildToolsVersion is not null,
                buildToolsVersion is null ? "buildToolsVersion was not declared as a literal version; the Android Gradle Plugin may select it automatically."
                    : !string.IsNullOrWhiteSpace(sdkRoot) && Directory.Exists(Path.Combine(sdkRoot, "build-tools", buildToolsVersion))
                        ? $"Android Build Tools {buildToolsVersion} are installed."
                        : $"Project requests Build Tools {buildToolsVersion}; install that version or correct the configured SDK path."),
            new("Android NDK", ndkAvailable, ndkVersion is not null,
                ndkVersion is null ? !string.IsNullOrWhiteSpace(ndkPath) && Directory.Exists(ndkPath)
                    ? $"Configured Android NDK directory found: {ndkPath}."
                    : "No explicit ndkVersion was detected; NDK is optional unless the project uses native C/C++ build components."
                    : ndkAvailable ? $"Android NDK {ndkVersion} is installed."
                    : $"Project requests Android NDK {ndkVersion}; install it under the configured SDK or set toolchains.android.ndkPath to the matching NDK."),

            new("Android SDK levels",
                (minSdk is null || targetSdk is null || minSdk <= targetSdk)
                    && (targetSdk is null || compileSdk is null || targetSdk <= compileSdk),
                false,
                minSdk is null && targetSdk is null
                    ? "minSdk and targetSdk were not detected as literal integers; values may be supplied through variables or version catalogs."
                    : minSdk is not null && targetSdk is not null && minSdk > targetSdk
                        ? $"minSdk {minSdk} is greater than targetSdk {targetSdk}; review the project SDK configuration."
                        : targetSdk is not null && compileSdk is not null && targetSdk > compileSdk
                            ? $"targetSdk {targetSdk} is greater than compileSdk {compileSdk}; raise compileSdk or correct targetSdk."
                            : $"Detected SDK levels: minSdk {(minSdk?.ToString() ?? "unknown")}, targetSdk {(targetSdk?.ToString() ?? "unknown")}, compileSdk {(compileSdk?.ToString() ?? "unknown")}.")
        ];
    }

    private static bool IsAndroidNdkAvailable(string? sdkRoot, string? configuredNdkPath, string? requiredVersion)
    {
        if (requiredVersion is null)
            return !string.IsNullOrWhiteSpace(configuredNdkPath) && Directory.Exists(configuredNdkPath);
        if (!string.IsNullOrWhiteSpace(sdkRoot)
            && Directory.Exists(Path.Combine(sdkRoot, "ndk", requiredVersion)))
            return true;
        if (string.IsNullOrWhiteSpace(configuredNdkPath) || !Directory.Exists(configuredNdkPath))
            return false;

        var propertiesPath = Path.Combine(configuredNdkPath, "source.properties");
        if (!File.Exists(propertiesPath)) return false;
        try
        {
            foreach (var line in File.ReadLines(propertiesPath))
            {
                var match = Regex.Match(line, @"^\s*Pkg\.Revision\s*=\s*([^\s]+)\s*$");
                if (match.Success)
                    return string.Equals(match.Groups[1].Value, requiredVersion, StringComparison.OrdinalIgnoreCase);
            }
        }
        catch (IOException) { }
        catch (UnauthorizedAccessException) { }
        return false;
    }

    private static IEnumerable<string> EnumerateGradleFiles(string root)
    {
        var skipped = new HashSet<string>(StringComparer.OrdinalIgnoreCase)
        {
            ".git", ".gradle", "build", "node_modules", "vendor", "Pods", ".idea"
        };
        var pending = new Stack<(string Path, int Depth)>();
        pending.Push((root, 0));
        var count = 0;
        while (pending.Count > 0 && count < 500)
        {
            var (directory, depth) = pending.Pop();
            IEnumerable<string> files;
            try { files = Directory.EnumerateFiles(directory, "*.gradle*").ToArray(); }
            catch (IOException) { continue; }
            catch (UnauthorizedAccessException) { continue; }
            foreach (var file in files)
            {
                if (++count > 500) yield break;
                yield return file;
            }
            if (depth >= 6) continue;
            IEnumerable<string> children;
            try { children = Directory.EnumerateDirectories(directory).ToArray(); }
            catch (IOException) { continue; }
            catch (UnauthorizedAccessException) { continue; }
            foreach (var child in children)
            {
                var info = new DirectoryInfo(child);
                if (skipped.Contains(info.Name) || (info.Attributes & FileAttributes.ReparsePoint) != 0) continue;
                pending.Push((child, depth + 1));
            }
        }
    }

    private static IReadOnlyList<ProjectRequirementCheck> AnalyzeUnreal(string root, UnrealToolchain toolchain)
    {
        var descriptor = Directory.EnumerateFiles(root, "*.uproject", SearchOption.TopDirectoryOnly).FirstOrDefault();
        var hasContent = Directory.Exists(Path.Combine(root, "Content"));
        var hasSource = Directory.Exists(Path.Combine(root, "Source"));
        var checks = new List<ProjectRequirementCheck>
        {
            new("Unreal project descriptor", descriptor is not null, true,
                descriptor is null ? "No .uproject descriptor exists in the project root." : $"Project descriptor found: {Path.GetFileName(descriptor)}."),
            new("Unreal project content/source", hasContent || hasSource, false,
                hasContent || hasSource ? "Content or Source directory found." : "Neither Content nor Source exists at the root; verify this is a valid project layout.")
        };
        if (descriptor is null) return checks;

        try
        {
            using var document = JsonDocument.Parse(File.ReadAllText(descriptor));
            var json = document.RootElement;
            if (json.ValueKind != JsonValueKind.Object)
                throw new JsonException("The project descriptor root must be a JSON object.");
            var association = json.TryGetProperty("EngineAssociation", out var engine) && engine.ValueKind == JsonValueKind.String
                ? engine.GetString() : null;
            var installedEngineVersion = FindUnrealEngineVersion(toolchain.EnginePath);
            var requestedEngineVersion = NormalizeUnrealAssociation(association);
            var engineVersionMatches = requestedEngineVersion is null || installedEngineVersion is null
                || requestedEngineVersion == installedEngineVersion
                || requestedEngineVersion == string.Join(".", installedEngineVersion.Split('.').Take(2));
            checks.Add(new("Unreal engine association", true, false,
                string.IsNullOrWhiteSpace(association) ? "No EngineAssociation is declared in the .uproject descriptor."
                    : $"Project declares EngineAssociation '{association}'."));
            checks.Add(new("Unreal engine version", engineVersionMatches, false,
                requestedEngineVersion is null ? "EngineAssociation is a custom identifier or is not declared; automatic version comparison is unavailable."
                    : installedEngineVersion is null ? $"Project requests Unreal Engine {requestedEngineVersion}, but the configured engine version could not be read."
                    : engineVersionMatches ? $"Configured Unreal Engine {installedEngineVersion} is compatible with association {requestedEngineVersion}."
                    : $"Project requests Unreal Engine {requestedEngineVersion}, but configured engine is {installedEngineVersion}. Configure the matching engine."));
            var enabledPlugins = new List<string>();
            var unnamedEnabledPlugins = 0;
            if (json.TryGetProperty("Plugins", out var plugins) && plugins.ValueKind == JsonValueKind.Array)
            {
                foreach (var plugin in plugins.EnumerateArray())
                {
                    if (plugin.ValueKind != JsonValueKind.Object
                        || !plugin.TryGetProperty("Enabled", out var enabled)
                        || enabled.ValueKind != JsonValueKind.True) continue;
                    if (plugin.TryGetProperty("Name", out var name) && name.ValueKind == JsonValueKind.String
                        && !string.IsNullOrWhiteSpace(name.GetString())) enabledPlugins.Add(name.GetString()!);
                    else unnamedEnabledPlugins++;
                }
            }
            var pluginRoots = new List<string> { Path.Combine(root, "Plugins") };
            if (!string.IsNullOrWhiteSpace(toolchain.EnginePath))
            {
                var enginePath = Environment.ExpandEnvironmentVariables(toolchain.EnginePath);
                pluginRoots.Add(Path.Combine(enginePath, "Engine", "Plugins"));
                pluginRoots.Add(Path.Combine(enginePath, "Plugins"));
            }
            var pluginDescriptors = EnumerateUnrealPluginDescriptors(pluginRoots)
                .GroupBy(item => item.Name, StringComparer.OrdinalIgnoreCase)
                .ToDictionary(group => group.Key, group => group.First().Path, StringComparer.OrdinalIgnoreCase);
            var missingPlugins = enabledPlugins.Where(name => !pluginDescriptors.ContainsKey(name)).ToArray();
            var invalidPlugins = enabledPlugins
                .Where(name => pluginDescriptors.TryGetValue(name, out var path) && !IsValidUnrealPluginDescriptor(path))
                .ToArray();
            var canVerifyPlugins = pluginRoots.Any(Directory.Exists);
            checks.Add(new("Unreal enabled plugins",
                enabledPlugins.Count == 0 || !canVerifyPlugins || (missingPlugins.Length == 0 && invalidPlugins.Length == 0),
                enabledPlugins.Count > 0,
                enabledPlugins.Count == 0 && unnamedEnabledPlugins == 0
                    ? "No explicitly enabled project plugins were found."
                    : !canVerifyPlugins
                        ? $"{enabledPlugins.Count} enabled plugin(s) declared, but no project Plugins directory or configured engine plugin directory is available to verify them."
                        : missingPlugins.Length > 0
                            ? $"Enabled plugin descriptor(s) not found: {string.Join(", ", missingPlugins)}."
                            : invalidPlugins.Length > 0
                                ? $"Enabled plugin descriptor(s) contain invalid JSON or a non-object root: {string.Join(", ", invalidPlugins)}."
                                : $"{enabledPlugins.Count} enabled plugin descriptor(s) found and parsed."
                        + (unnamedEnabledPlugins > 0 ? $" {unnamedEnabledPlugins} enabled plugin declaration(s) have no Name and could not be checked." : "")));
        }
        catch (JsonException ex)
        {
            checks.Add(new("Unreal project descriptor JSON", false, true, $"The .uproject file is not valid JSON: {ex.Message}"));
        }
        catch (IOException ex)
        {
            checks.Add(new("Unreal project descriptor JSON", false, true, $"Could not read the .uproject file: {ex.Message}"));
        }
        catch (UnauthorizedAccessException ex)
        {
            checks.Add(new("Unreal project descriptor JSON", false, true, $"Could not read the .uproject file: {ex.Message}"));
        }
        return checks;
    }



    private static string? NormalizeUnrealAssociation(string? association)
    {
        if (string.IsNullOrWhiteSpace(association)) return null;
        var match = Regex.Match(association.Trim(), @"^(\d+\.\d+(?:\.\d+)?)$");
        return match.Success ? match.Groups[1].Value : null;
    }

    private static string? FindUnrealEngineVersion(string? enginePath)
    {
        if (string.IsNullOrWhiteSpace(enginePath)) return null;
        var buildVersionPath = Path.Combine(Environment.ExpandEnvironmentVariables(enginePath),
            "Engine", "Build", "Build.version");
        try
        {
            if (!File.Exists(buildVersionPath)) return null;
            using var document = JsonDocument.Parse(File.ReadAllText(buildVersionPath));
            var json = document.RootElement;
            if (!json.TryGetProperty("MajorVersion", out var major)
                || !json.TryGetProperty("MinorVersion", out var minor)
                || !major.TryGetInt32(out var majorValue)
                || !minor.TryGetInt32(out var minorValue)) return null;
            var patchValue = json.TryGetProperty("PatchVersion", out var patch) && patch.TryGetInt32(out var parsedPatch)
                ? parsedPatch : 0;
            return $"{majorValue}.{minorValue}.{patchValue}";
        }
        catch (IOException) { return null; }
        catch (UnauthorizedAccessException) { return null; }
        catch (JsonException) { return null; }
    }

    private static bool IsValidUnrealPluginDescriptor(string path)
    {
        try
        {
            using var document = JsonDocument.Parse(File.ReadAllText(path));
            return document.RootElement.ValueKind == JsonValueKind.Object;
        }
        catch (JsonException) { return false; }
        catch (IOException) { return false; }
        catch (UnauthorizedAccessException) { return false; }
    }

    private static IEnumerable<(string Name, string Path)> EnumerateUnrealPluginDescriptors(IEnumerable<string> roots)
    {
        var skipped = new HashSet<string>(StringComparer.OrdinalIgnoreCase)
        {
            ".git", "Binaries", "Intermediate", "Saved", "DerivedDataCache"
        };
        var pending = new Stack<(string Path, int Depth)>();
        foreach (var root in roots.Where(Directory.Exists).Distinct(StringComparer.OrdinalIgnoreCase))
            pending.Push((root, 0));

        var count = 0;
        while (pending.Count > 0 && count < 2000)
        {
            var (directory, depth) = pending.Pop();
            IEnumerable<string> files;
            try { files = Directory.EnumerateFiles(directory, "*.uplugin").ToArray(); }
            catch (IOException) { continue; }
            catch (UnauthorizedAccessException) { continue; }
            foreach (var file in files)
            {
                if (++count > 2000) yield break;
                yield return (Path.GetFileNameWithoutExtension(file), file);
            }

            if (depth >= 8) continue;
            IEnumerable<string> children;
            try { children = Directory.EnumerateDirectories(directory).ToArray(); }
            catch (IOException) { continue; }
            catch (UnauthorizedAccessException) { continue; }
            foreach (var child in children)
            {
                var info = new DirectoryInfo(child);
                if (skipped.Contains(info.Name) || (info.Attributes & FileAttributes.ReparsePoint) != 0) continue;
                pending.Push((child, depth + 1));
            }
        }
    }

    private static IReadOnlyList<ProjectRequirementCheck> AnalyzeUnity(string root, UnityToolchain toolchain)
    {
        var assets = Directory.Exists(Path.Combine(root, "Assets"));
        var settingsPath = Path.Combine(root, "ProjectSettings");
        var settings = Directory.Exists(settingsPath);
        var manifestPath = Path.Combine(root, "Packages", "manifest.json");
        var (manifestAvailable, manifestDetail) = ValidateUnityPackageManifest(manifestPath);
        var versionPath = Path.Combine(settingsPath, "ProjectVersion.txt");
        var versionText = File.Exists(versionPath) ? File.ReadAllText(versionPath) : null;
        var versionMatch = versionText is null ? null : Regex.Match(versionText,
            @"(?m)^m_EditorVersion:\s*(\d+\.\d+\.\d+[a-zA-Z0-9.-]*)\s*$");
        var version = versionMatch is { Success: true } ? versionMatch.Groups[1].Value : null;
        var installedVersion = FindUnityInstallationVersion(toolchain.EditorPath);
        var versionAvailable = version is not null && (installedVersion is null
            || string.Equals(version, installedVersion, StringComparison.OrdinalIgnoreCase));
        return
        [
            new("Unity Assets directory", assets, true, assets ? "Assets directory found." : "Required Assets directory is missing."),
            new("Unity ProjectSettings directory", settings, true, settings ? "ProjectSettings directory found." : "Required ProjectSettings directory is missing."),
            new("Unity package manifest", manifestAvailable, true, manifestDetail),
            new("Unity editor version", versionAvailable, false,
                version is null ? !File.Exists(versionPath) ? "ProjectSettings/ProjectVersion.txt is missing; the project Editor version cannot be determined."
                    : "ProjectVersion.txt does not contain a recognized m_EditorVersion value."
                    : installedVersion is null ? $"Project requires Unity {version}. The configured Editor installation version could not be determined; verify compatibility."
                    : string.Equals(version, installedVersion, StringComparison.OrdinalIgnoreCase)
                        ? $"Configured Unity Editor version {installedVersion} matches the project version."
                        : $"Project requires Unity {version}, but the configured Editor appears to be {installedVersion}. Configure the matching Editor version.")
        ];
    }


    private static (bool Available, string Detail) ValidateUnityPackageManifest(string path)
    {
        if (!File.Exists(path))
            return (false, "Required Packages/manifest.json is missing.");

        try
        {
            using var document = JsonDocument.Parse(File.ReadAllText(path));
            var root = document.RootElement;
            if (root.ValueKind != JsonValueKind.Object)
                return (false, "Packages/manifest.json must contain a JSON object.");
            if (!root.TryGetProperty("dependencies", out var dependencies)
                || dependencies.ValueKind != JsonValueKind.Object)
                return (false, "Packages/manifest.json must contain a dependencies object.");
            foreach (var dependency in dependencies.EnumerateObject())
            {
                if (dependency.Value.ValueKind != JsonValueKind.String)
                    return (false, $"Package dependency '{dependency.Name}' must have a string version or source.");
            }
            return (true, $"Packages/manifest.json is valid and declares {dependencies.EnumerateObject().Count()} package dependencies.");
        }
        catch (JsonException ex)
        {
            return (false, $"Packages/manifest.json contains invalid JSON: {ex.Message}");
        }
        catch (IOException ex)
        {
            return (false, $"Could not read Packages/manifest.json: {ex.Message}");
        }
        catch (UnauthorizedAccessException ex)
        {
            return (false, $"Could not read Packages/manifest.json: {ex.Message}");
        }
    }

    private static string? FindUnityInstallationVersion(string? editorPath)
    {
        if (string.IsNullOrWhiteSpace(editorPath)) return null;
        var expanded = Environment.ExpandEnvironmentVariables(editorPath);
        var versionPattern = new Regex(@"^\d+\.\d+\.\d+[a-zA-Z0-9.-]*$", RegexOptions.CultureInvariant);
        var current = File.Exists(expanded)
            ? new FileInfo(expanded).Directory
            : new DirectoryInfo(expanded);
        for (var depth = 0; current is not null && depth < 8; depth++, current = current.Parent)
        {
            if (versionPattern.IsMatch(current.Name)) return current.Name;
        }
        return null;
    }


    private static string NormalizeCatalogAlias(string alias)
    {
        var normalized = Regex.Replace(alias, @"([a-z0-9])([A-Z])", "$1-$2");
        return normalized.Replace('.', '-').ToLowerInvariant();
    }

    private static int? FindCatalogIntegerSetting(string root, IEnumerable<string> gradleFiles, string settingName)
    {
        // Resolve only explicit Gradle version-catalog references. Dynamic expressions remain unknown.
        var aliases = new HashSet<string>(StringComparer.OrdinalIgnoreCase);
        var referencePattern = $@"\b{Regex.Escape(settingName)}(?:Version)?\s*(?:=\s*)?libs\.versions\.([A-Za-z0-9_.-]+)";
        foreach (var file in gradleFiles)
        {
            try
            {
                var match = Regex.Match(RemoveGradleComments(File.ReadAllText(file)), referencePattern,
                    RegexOptions.IgnoreCase | RegexOptions.CultureInvariant);
                if (match.Success)
                {
                    var alias = match.Groups[1].Value;
                    // Gradle Provider accessors append .get(); it is not part of the TOML alias.
                    if (alias.EndsWith(".get", StringComparison.OrdinalIgnoreCase))
                        alias = alias[..^4];
                    aliases.Add(NormalizeCatalogAlias(alias));
                }
            }
            catch (IOException) { }
            catch (UnauthorizedAccessException) { }
        }

        if (aliases.Count == 0) return null;
        var catalogPath = Path.Combine(root, "gradle", "libs.versions.toml");
        if (!File.Exists(catalogPath)) return null;
        try
        {
            var inVersions = false;
            foreach (var rawLine in File.ReadLines(catalogPath))
            {
                var line = rawLine.Trim();
                if (line.Length == 0 || line.StartsWith('#')) continue;
                if (line.StartsWith('[') && line.EndsWith(']'))
                {
                    inVersions = string.Equals(line, "[versions]", StringComparison.OrdinalIgnoreCase);
                    continue;
                }
                if (!inVersions) continue;
                var match = Regex.Match(line, @"^([A-Za-z0-9_.-]+)\s*=\s*(?:[""'](\d+)[""']|(\d+))(?:\s*(?:#.*)?)$");
                if (!match.Success || !aliases.Contains(NormalizeCatalogAlias(match.Groups[1].Value))) continue;
                var value = match.Groups[2].Success ? match.Groups[2].Value : match.Groups[3].Value;
                if (int.TryParse(value, out var parsed)) return parsed;
            }
        }
        catch (IOException) { }
        catch (UnauthorizedAccessException) { }
        return null;
    }


    private static string RemoveGradleComments(string source)
    {
        // Preserve URL schemes while removing ordinary line and block comments.
        source = Regex.Replace(source, @"/\*[\s\S]*?\*/", " ");
        return Regex.Replace(source, @"(?<!:)//[^\r\n]*", " ");
    }

    private static string? FindStringSetting(IEnumerable<string> files, string pattern)
    {
        foreach (var file in files)
        {
            try
            {
                var match = Regex.Match(RemoveGradleComments(File.ReadAllText(file)), pattern, RegexOptions.IgnoreCase | RegexOptions.CultureInvariant);
                if (match.Success) return match.Groups[1].Value;
            }
            catch (IOException) { }
            catch (UnauthorizedAccessException) { }
        }
        return null;
    }

    private static int? FindIntegerSetting(IEnumerable<string> files, string pattern)
    {
        foreach (var file in files)
        {
            try
            {
                var match = Regex.Match(RemoveGradleComments(File.ReadAllText(file)), pattern, RegexOptions.IgnoreCase | RegexOptions.CultureInvariant);
                if (match.Success && int.TryParse(match.Groups[1].Value, out var value)) return value;
            }
            catch (IOException) { }
            catch (UnauthorizedAccessException) { }
        }
        return null;
    }
}
