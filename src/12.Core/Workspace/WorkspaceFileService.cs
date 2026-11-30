using System;
using System.Collections.Generic;
using System.IO;
using System.Linq;
using System.Threading;
using System.Threading.Tasks;

namespace _12.Core.Workspace;

public sealed record WorkspaceEntry(string Name, string FullPath, bool IsDirectory, long? Length);

public sealed class WorkspaceFileService
{
    private static readonly HashSet<string> IgnoredDirectories = new(StringComparer.OrdinalIgnoreCase)
    {
        ".git", ".vs", ".idea", ".12", "bin", "obj", "Library", "Temp", "Logs", "Build", "Builds", "node_modules"
    };

    private readonly string _root;

    public WorkspaceFileService(string projectRoot)
    {
        if (string.IsNullOrWhiteSpace(projectRoot)) throw new ArgumentException("Value cannot be null or whitespace.", nameof(projectRoot));
        _root = Path.GetFullPath(projectRoot);
        if (!Directory.Exists(_root))
            throw new DirectoryNotFoundException($"Workspace directory does not exist: {_root}");
    }

    public string Root => _root;

    public Task<IReadOnlyList<WorkspaceEntry>> GetEntriesAsync(
        string? relativeDirectory = null,
        CancellationToken cancellationToken = default)
    {
        cancellationToken.ThrowIfCancellationRequested();
        var directory = ResolvePath(relativeDirectory ?? ".");
        if (!Directory.Exists(directory))
            throw new DirectoryNotFoundException(directory);

        IReadOnlyList<WorkspaceEntry> entries = Directory.EnumerateFileSystemEntries(directory)
            .Select(path =>
            {
                var attributes = File.GetAttributes(path);
                var isDirectory = (attributes & FileAttributes.Directory) != 0;
                var info = isDirectory ? null : new FileInfo(path);
                return new WorkspaceEntry(Path.GetFileName(path), path, isDirectory, info?.Length);
            })
            .Where(entry => !entry.IsDirectory || !IgnoredDirectories.Contains(entry.Name))
            .OrderByDescending(entry => entry.IsDirectory)
            .ThenBy(entry => entry.Name, StringComparer.OrdinalIgnoreCase)
            .ToArray();

        return Task.FromResult(entries);
    }

    public async Task<string> ReadTextAsync(string relativePath, CancellationToken cancellationToken = default)
    {
        var path = ResolvePath(relativePath);
        if (Directory.Exists(path))
            throw new IOException("A directory cannot be opened as a text file.");
        return await File.ReadAllTextAsync(path, cancellationToken).ConfigureAwait(false);
    }

    public async Task WriteTextAsync(string relativePath, string content, CancellationToken cancellationToken = default)
    {
        ArgumentNullException.ThrowIfNull(content);
        var path = ResolvePath(relativePath);
        var parent = Path.GetDirectoryName(path) ?? throw new IOException("Invalid file path.");
        Directory.CreateDirectory(parent);
        await File.WriteAllTextAsync(path, content, cancellationToken).ConfigureAwait(false);
    }

    public string GetRelativePath(string fullPath)
    {
        var resolved = Path.GetFullPath(fullPath);
        EnsureInsideRoot(resolved);
        return Path.GetRelativePath(_root, resolved);
    }

    private string ResolvePath(string relativePath)
    {
        if (string.IsNullOrWhiteSpace(relativePath)) throw new ArgumentException("Value cannot be null or whitespace.", nameof(relativePath));
        if (Path.IsPathRooted(relativePath))
            throw new UnauthorizedAccessException("Workspace paths must be relative.");

        var fullPath = Path.GetFullPath(Path.Combine(_root, relativePath));
        EnsureInsideRoot(fullPath);

        // Resolve existing links before accepting the path, preventing traversal through a
        // symlink/junction that points outside the workspace.
        var current = fullPath;
        while (!string.IsNullOrEmpty(current) && !Path.GetRelativePath(_root, current).StartsWith("..", StringComparison.Ordinal))
        {
            FileSystemInfo? info = Directory.Exists(current)
                ? new DirectoryInfo(current)
                : File.Exists(current) ? new FileInfo(current) : null;

            if (info?.LinkTarget is not null)
            {
                var target = info.ResolveLinkTarget(returnFinalTarget: true);
                if (target is null)
                    throw new IOException($"Unable to resolve workspace link: {current}");
                EnsureInsideRoot(Path.GetFullPath(target.FullName));
            }

            var parent = Path.GetDirectoryName(current);
            if (string.IsNullOrEmpty(parent) || string.Equals(parent, current, PathComparison))
                break;
            current = parent;
        }

        return fullPath;
    }

    private void EnsureInsideRoot(string path)
    {
        var relative = Path.GetRelativePath(_root, path);
        if (relative == ".." || relative.StartsWith(".." + Path.DirectorySeparatorChar, StringComparison.Ordinal)
            || Path.IsPathRooted(relative))
            throw new UnauthorizedAccessException("The requested path is outside the workspace.");
    }

    private static StringComparison PathComparison =>
        OperatingSystem.IsWindows() ? StringComparison.OrdinalIgnoreCase : StringComparison.Ordinal;
}
