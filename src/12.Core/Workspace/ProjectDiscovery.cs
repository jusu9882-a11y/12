namespace _12.Core.Workspace;

public enum ProjectTarget { AndroidNative, Unreal, Unity }
public sealed record DiscoveredProject(string Name, string RootPath, ProjectTarget Target, string MarkerPath);

public static class ProjectDiscovery
{
    public static IReadOnlyList<DiscoveredProject> Discover(string root, int maxDepth = 5)
    {
        if (string.IsNullOrWhiteSpace(root)) throw new ArgumentException("Value cannot be null or whitespace.", nameof(root));
        if (maxDepth < 0) throw new ArgumentOutOfRangeException(nameof(maxDepth));
        var start = Path.GetFullPath(root);
        if (!Directory.Exists(start)) throw new DirectoryNotFoundException(start);
        var results = new List<DiscoveredProject>();
        var pending = new Queue<(string Path, int Depth)>();
        pending.Enqueue((start, 0));
        while (pending.TryDequeue(out var current))
        {
            var marker = FindMarker(current.Path);
            if (marker is not null)
            {
                results.Add(new(Path.GetFileName(current.Path), current.Path, marker.Value.Target, marker.Value.Path));
                continue;
            }
            if (current.Depth >= maxDepth) continue;
            foreach (var directory in Directory.EnumerateDirectories(current.Path))
            {
                var name = Path.GetFileName(directory);
                if (name is ".git" or "bin" or "obj" or "Library" or "Temp" or "Intermediate" or "node_modules") continue;
                pending.Enqueue((directory, current.Depth + 1));
            }
        }
        return results;
    }

    private static (ProjectTarget Target, string Path)? FindMarker(string path)
    {
        var unreal = Directory.EnumerateFiles(path, "*.uproject", SearchOption.TopDirectoryOnly).FirstOrDefault();
        if (unreal is not null) return (ProjectTarget.Unreal, unreal);
        if (Directory.Exists(Path.Combine(path, "Assets")) && File.Exists(Path.Combine(path, "Packages", "manifest.json")) && Directory.Exists(Path.Combine(path, "ProjectSettings")) )
            return (ProjectTarget.Unity, Path.Combine(path, "ProjectSettings"));
        var gradle = new[] { "settings.gradle", "settings.gradle.kts", "build.gradle", "build.gradle.kts", "gradlew" }
            .Select(file => Path.Combine(path, file)).FirstOrDefault(File.Exists);
        return gradle is null ? null : (ProjectTarget.AndroidNative, gradle);
    }
}
