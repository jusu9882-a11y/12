using _12.Core.Adapters;

namespace _12.Core.Build;

public enum BuildArtifactKind
{
    AndroidApk,
    AndroidAppBundle,
    WindowsExecutable,
    MacApplication,
    LinuxExecutable,
    UnrealPackage,
    UnityBuild,
    Directory,
    Other
}

public sealed record BuildArtifact(
    string FullPath,
    string Name,
    BuildArtifactKind Kind,
    bool IsDirectory,
    long SizeBytes,
    DateTimeOffset LastModified);

public static class BuildArtifactService
{
    private static readonly string[] OutputDirectories =
    [
        Path.Combine("app", "build", "outputs"),
        "Builds",
        "Binaries",
        Path.Combine("Saved", "StagedBuilds"),
        Path.Combine("Saved", "Packaging"),
        "Build"
    ];

    public static IReadOnlyList<BuildArtifact> Discover(
        ProjectContext project,
        BuildResult? buildResult = null)
    {
        ArgumentNullException.ThrowIfNull(project);
        var root = Path.GetFullPath(project.ProjectRoot);
        if (!Directory.Exists(root))
            throw new DirectoryNotFoundException($"Project directory does not exist: {root}");

        var candidates = new HashSet<string>(PathComparer());
        if (!string.IsNullOrWhiteSpace(buildResult?.ArtifactPath))
        {
            var explicitPath = Path.GetFullPath(buildResult.ArtifactPath, root);
            if (IsWithinRoot(root, explicitPath) &&
                !HasLinkInPath(root, explicitPath) &&
                (File.Exists(explicitPath) || Directory.Exists(explicitPath)))
                candidates.Add(explicitPath);
        }

        foreach (var relative in OutputDirectories)
        {
            var directory = Path.GetFullPath(Path.Combine(root, relative));
            if (!IsWithinRoot(root, directory) || !Directory.Exists(directory))
                continue;
            Collect(directory, candidates);
        }

        return candidates
            .Select(CreateArtifact)
            .OrderByDescending(item => item.LastModified)
            .ThenBy(item => item.Name, StringComparer.OrdinalIgnoreCase)
            .ToArray();
    }

    public static BuildArtifactKind Classify(string path, bool isDirectory = false)
    {
        var extension = Path.GetExtension(path);
        var name = Path.GetFileName(path);
        if (isDirectory)
        {
            if (name.EndsWith(".app", StringComparison.OrdinalIgnoreCase))
                return BuildArtifactKind.MacApplication;
            if (name.Equals("Build", StringComparison.OrdinalIgnoreCase) ||
                name.Equals("Builds", StringComparison.OrdinalIgnoreCase) ||
                name.Equals("StagedBuilds", StringComparison.OrdinalIgnoreCase))
                return BuildArtifactKind.Directory;
            return BuildArtifactKind.UnityBuild;
        }

        return extension.ToLowerInvariant() switch
        {
            ".apk" => BuildArtifactKind.AndroidApk,
            ".aab" => BuildArtifactKind.AndroidAppBundle,
            ".exe" => BuildArtifactKind.WindowsExecutable,
            ".app" => BuildArtifactKind.MacApplication,
            ".x86_64" or ".so" => BuildArtifactKind.LinuxExecutable,
            ".pak" or ".ucas" or ".utoc" => BuildArtifactKind.UnrealPackage,
            _ => BuildArtifactKind.Other
        };
    }

    private static void Collect(string directory, HashSet<string> results)
    {
        var info = new DirectoryInfo(directory);
        if (IsLink(info)) return;

        foreach (var file in info.EnumerateFiles())
        {
            if (!IsLink(file) && IsRecognizedFile(file.FullName))
                results.Add(file.FullName);
        }

        foreach (var child in info.EnumerateDirectories())
        {
            if (IsLink(child)) continue;
            if (child.Name.EndsWith(".app", StringComparison.OrdinalIgnoreCase))
            {
                results.Add(child.FullName);
                continue;
            }
            if (info.Name.Equals("Builds", StringComparison.OrdinalIgnoreCase) &&
                ContainsUnityPlayer(child.FullName))
                results.Add(child.FullName);
            Collect(child.FullName, results);
        }
    }

    private static bool IsRecognizedFile(string path) =>
        Classify(path) != BuildArtifactKind.Other;

    private static bool ContainsUnityPlayer(string directory)
    {
        var pending = new Stack<string>();
        pending.Push(directory);
        while (pending.Count > 0)
        {
            var current = pending.Pop();
            var info = new DirectoryInfo(current);
            if (IsLink(info)) continue;
            foreach (var file in info.EnumerateFiles())
            {
                if (IsLink(file)) continue;
                var extension = Path.GetExtension(file.Name);
                if (extension.Equals(".exe", StringComparison.OrdinalIgnoreCase) ||
                    extension.Equals(".x86_64", StringComparison.OrdinalIgnoreCase))
                    return true;
            }
            foreach (var child in info.EnumerateDirectories())
                if (!IsLink(child)) pending.Push(child.FullName);
        }
        return false;
    }

    private static BuildArtifact CreateArtifact(string path)
    {
        if (Directory.Exists(path))
        {
            var directory = new DirectoryInfo(path);
            return new BuildArtifact(directory.FullName, directory.Name,
                Classify(path, true), true, 0, directory.LastWriteTimeUtc);
        }

        var file = new FileInfo(path);
        return new BuildArtifact(file.FullName, file.Name,
            Classify(path), false, file.Length, file.LastWriteTimeUtc);
    }

    private static bool IsLink(FileSystemInfo info) =>
        info.LinkTarget is not null || info.Attributes.HasFlag(FileAttributes.ReparsePoint);

    private static bool HasLinkInPath(string root, string path)
    {
        var relative = Path.GetRelativePath(root, path);
        var current = root;
        foreach (var part in relative.Split(Path.DirectorySeparatorChar, Path.AltDirectorySeparatorChar))
        {
            if (string.IsNullOrEmpty(part) || part == ".") continue;
            current = Path.Combine(current, part);
            FileSystemInfo info = Directory.Exists(current)
                ? new DirectoryInfo(current)
                : new FileInfo(current);
            if (IsLink(info)) return true;
        }
        return false;
    }

    private static bool IsWithinRoot(string root, string path)
    {
        var relative = Path.GetRelativePath(root, path);
        return relative != ".." &&
            !relative.StartsWith(".." + Path.DirectorySeparatorChar, PathComparison()) &&
            !Path.IsPathRooted(relative);
    }

    private static StringComparer PathComparer() =>
        OperatingSystem.IsWindows() ? StringComparer.OrdinalIgnoreCase : StringComparer.Ordinal;

    private static StringComparison PathComparison() =>
        OperatingSystem.IsWindows() ? StringComparison.OrdinalIgnoreCase : StringComparison.Ordinal;
}
