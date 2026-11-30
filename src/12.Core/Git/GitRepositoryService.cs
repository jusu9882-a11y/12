using System.Diagnostics;

namespace _12.Core.Git;

public sealed record GitFileChange(string Path, string Status, bool IsStaged, bool IsUntracked);

public sealed record GitRepositoryStatus(string Branch, IReadOnlyList<GitFileChange> Changes, string? TrackingSummary)
{
    public bool IsClean => Changes.Count == 0;
}

public sealed record GitCommandResult(int ExitCode, string StandardOutput, string StandardError)
{
    public bool Success => ExitCode == 0;
}

public sealed record GitConflictVersions(string Path, string? Base, string? Ours, string? Theirs);
public sealed record GitCommitEntry(string Hash, string Author, DateTimeOffset Date, string Subject);
public sealed record GitRemoteEntry(string Name, string FetchUrl, string PushUrl);

public sealed class GitRepositoryService
{
    private readonly string _root;

    public GitRepositoryService(string root)
    {
        if (string.IsNullOrWhiteSpace(root)) throw new ArgumentException("Value cannot be null or whitespace.", nameof(root));
        _root = Path.GetFullPath(root);
        if (!Directory.Exists(_root)) throw new DirectoryNotFoundException(_root);
    }

    public async Task<bool> IsRepositoryAsync(CancellationToken cancellationToken = default)
    {
        var result = await RunAsync(["rev-parse", "--is-inside-work-tree"], cancellationToken);
        return result.Success && string.Equals(result.StandardOutput.Trim(), "true", StringComparison.Ordinal);
    }

    public async Task<GitRepositoryStatus> GetStatusAsync(CancellationToken cancellationToken = default)
    {
        var result = await RunAsync(["status", "--porcelain=v1", "--branch", "--untracked-files=all", "-z"], cancellationToken);
        EnsureSuccess(result, "Could not read Git status");
        var lines = result.StandardOutput.Split('\0');
        var branch = "unknown";
        string? tracking = null;
        var changes = new List<GitFileChange>();
        for (var i = 0; i < lines.Length; i++)
        {
            var line = lines[i];
            if (line.Length == 0) continue;
            if (line.StartsWith("## ", StringComparison.Ordinal))
            {
                var branchLine = line[3..];
                var trackingIndex = branchLine.IndexOf(" [", StringComparison.Ordinal);
                if (trackingIndex >= 0)
                {
                    tracking = branchLine[(trackingIndex + 2)..].TrimEnd(']');
                    branchLine = branchLine[..trackingIndex];
                }
                var upstreamIndex = branchLine.IndexOf("...", StringComparison.Ordinal);
                if (upstreamIndex >= 0)
                    branchLine = branchLine[..upstreamIndex];
                branch = branchLine;
                continue;
            }
            if (line.Length < 4) continue;
            var status = line[..2];
            var path = line[3..];
            var untracked = status == "??";
            changes.Add(new GitFileChange(path, status, !untracked && status[0] != ' ', untracked));
            if (status.Contains('R') || status.Contains('C')) i++;
        }
        return new GitRepositoryStatus(branch, changes, tracking);
    }

    public Task<GitCommandResult> GetDiffAsync(string relativePath, CancellationToken cancellationToken = default)
    {
        var path = ValidateRelativePath(relativePath);
        return RunAsync(["diff", "HEAD", "--no-ext-diff", "--no-color", "--", $":(literal){path}"], cancellationToken);
    }

    public async Task StageAsync(string relativePath, CancellationToken cancellationToken = default)
    {
        var path = ValidateRelativePath(relativePath);
        var result = await RunAsync(["add", "--", $":(literal){path}"], cancellationToken);
        EnsureSuccess(result, $"Could not stage '{path}'");
    }

    public async Task<GitCommandResult> CommitAsync(string message, CancellationToken cancellationToken = default)
    {
        if (string.IsNullOrWhiteSpace(message)) throw new ArgumentException("Value cannot be null or whitespace.", nameof(message));
        var result = await RunAsync(["commit", "-m", message], cancellationToken);
        if (!result.Success) EnsureSuccess(result, "Git commit failed");
        return result;
    }

    public async Task<GitCommandResult> PullAsync(CancellationToken cancellationToken = default)
    {
        var status = await GetStatusAsync(cancellationToken);
        if (!status.IsClean)
            throw new InvalidOperationException("Pull is blocked while the working tree has staged or unstaged changes. Commit or discard them first.");
        var result = await RunAsync(["pull", "--ff-only"], cancellationToken);
        EnsureSuccess(result, "Git pull failed");
        return result;
    }

    public async Task<GitCommandResult> PushAsync(CancellationToken cancellationToken = default)
    {
        var result = await RunAsync(["push"], cancellationToken);
        EnsureSuccess(result, "Git push failed");
        return result;
    }

    public async Task<IReadOnlyList<GitRemoteEntry>> GetRemotesAsync(CancellationToken cancellationToken = default)
    {
        var names = await RunAsync(["remote"], cancellationToken);
        EnsureSuccess(names, "Could not list Git remotes");
        var remotes = new List<GitRemoteEntry>();
        foreach (var name in names.StandardOutput.Split('\n', StringSplitOptions.RemoveEmptyEntries | StringSplitOptions.TrimEntries))
        {
            var fetch = await RunAsync(["remote", "get-url", name], cancellationToken);
            EnsureSuccess(fetch, $"Could not read fetch URL for remote '{name}'");
            var push = await RunAsync(["remote", "get-url", "--push", name], cancellationToken);
            EnsureSuccess(push, $"Could not read push URL for remote '{name}'");
            remotes.Add(new GitRemoteEntry(name, fetch.StandardOutput.Trim(), push.StandardOutput.Trim()));
        }
        return remotes;
    }

    public async Task<string?> GetUpstreamAsync(CancellationToken cancellationToken = default)
    {
        var result = await RunAsync(["rev-parse", "--abbrev-ref", "--symbolic-full-name", "@{upstream}"], cancellationToken);
        return result.Success ? result.StandardOutput.Trim() : null;
    }

    public async Task<GitCommandResult> FetchAsync(CancellationToken cancellationToken = default)
    {
        var remotes = await GetRemotesAsync(cancellationToken);
        if (remotes.Count == 0) throw new InvalidOperationException("No Git remotes are configured.");
        var result = await RunAsync(["fetch", "--all", "--prune"], cancellationToken);
        EnsureSuccess(result, "Git fetch failed");
        return result;
    }

    public async Task SetUpstreamAsync(string remote, string branch, CancellationToken cancellationToken = default)
    {
        if (string.IsNullOrWhiteSpace(remote) || remote.Any(char.IsWhiteSpace) || remote.StartsWith("-", StringComparison.Ordinal))
            throw new ArgumentException("Remote name is invalid.", nameof(remote));
        await ValidateBranchName(branch, cancellationToken);
        var remotes = await GetRemotesAsync(cancellationToken);
        if (!remotes.Any(item => string.Equals(item.Name, remote, StringComparison.Ordinal)))
            throw new InvalidOperationException($"Git remote '{remote}' is not configured.");
        var current = await GetStatusAsync(cancellationToken);
        var target = $"{remote}/{branch}";
        var exists = await RunAsync(["show-ref", "--verify", "--quiet", $"refs/remotes/{target}"], cancellationToken);
        if (!exists.Success) throw new InvalidOperationException($"Remote-tracking branch '{target}' does not exist. Fetch first.");
        var result = await RunAsync(["branch", $"--set-upstream-to={target}", current.Branch], cancellationToken);
        EnsureSuccess(result, $"Could not set upstream to '{target}'");
    }

    public async Task<IReadOnlyList<string>> GetLocalBranchesAsync(CancellationToken cancellationToken = default)
    {
        var result = await RunAsync(["for-each-ref", "--format=%(refname:short)", "refs/heads"], cancellationToken);
        EnsureSuccess(result, "Could not list local Git branches");
        return result.StandardOutput.Split('\n', StringSplitOptions.RemoveEmptyEntries | StringSplitOptions.TrimEntries)
            .OrderBy(name => name, StringComparer.OrdinalIgnoreCase).ToArray();
    }

    public async Task CreateBranchAsync(string name, CancellationToken cancellationToken = default)
    {
        await ValidateBranchName(name, cancellationToken);
        var result = await RunAsync(["switch", "-c", name], cancellationToken);
        EnsureSuccess(result, $"Could not create branch '{name}'");
    }

    public async Task SwitchBranchAsync(string name, CancellationToken cancellationToken = default)
    {
        await ValidateBranchName(name, cancellationToken);
        var status = await GetStatusAsync(cancellationToken);
        if (!status.IsClean)
            throw new InvalidOperationException("Branch switching is blocked while the working tree has changes. Commit or safely stash them first.");
        var result = await RunAsync(["switch", name], cancellationToken);
        EnsureSuccess(result, $"Could not switch to branch '{name}'");
    }

    public async Task DeleteBranchAsync(string name, CancellationToken cancellationToken = default)
    {
        await ValidateBranchName(name, cancellationToken);
        var status = await GetStatusAsync(cancellationToken);
        if (string.Equals(status.Branch, name, StringComparison.Ordinal))
            throw new InvalidOperationException("The currently checked-out branch cannot be deleted.");
        var result = await RunAsync(["branch", "-d", name], cancellationToken);
        EnsureSuccess(result, $"Could not delete branch '{name}'. Git will refuse deletion if it is not merged.");
    }

    public async Task<IReadOnlyList<string>> GetConflictedFilesAsync(CancellationToken cancellationToken = default)
    {
        var result = await RunAsync(["diff", "--name-only", "--diff-filter=U", "-z"], cancellationToken);
        EnsureSuccess(result, "Could not inspect merge conflicts");
        return result.StandardOutput.Split('\0', StringSplitOptions.RemoveEmptyEntries).ToArray();
    }

    public async Task<IReadOnlyList<GitConflictVersions>> GetConflictVersionsAsync(CancellationToken cancellationToken = default)
    {
        var paths = await GetConflictedFilesAsync(cancellationToken);
        var conflicts = new List<GitConflictVersions>(paths.Count);
        foreach (var path in paths)
        {
            var safePath = ValidateRelativePath(path);
            var baseText = await ReadConflictStageAsync("1", safePath, cancellationToken);
            var oursText = await ReadConflictStageAsync("2", safePath, cancellationToken);
            var theirsText = await ReadConflictStageAsync("3", safePath, cancellationToken);
            conflicts.Add(new GitConflictVersions(safePath, baseText, oursText, theirsText));
        }
        return conflicts;
    }

    public async Task ResolveConflictAsync(string relativePath, string content, CancellationToken cancellationToken = default)
    {
        ArgumentNullException.ThrowIfNull(content);
        var path = ValidateRelativePath(relativePath);
        var unmerged = await RunAsync(["ls-files", "-u", "--", path], cancellationToken);
        EnsureSuccess(unmerged, $"Could not verify conflict state for '{path}'");
        if (string.IsNullOrWhiteSpace(unmerged.StandardOutput))
            throw new InvalidOperationException($"'{path}' is no longer an unresolved conflict.");

        var fullPath = Path.GetFullPath(Path.Combine(_root, path.Replace('/', Path.DirectorySeparatorChar)));
        var rootPrefix = _root.TrimEnd(Path.DirectorySeparatorChar, Path.AltDirectorySeparatorChar) + Path.DirectorySeparatorChar;
        if (!fullPath.StartsWith(rootPrefix, OperatingSystem.IsWindows() ? StringComparison.OrdinalIgnoreCase : StringComparison.Ordinal))
            throw new InvalidOperationException("The conflict path resolves outside the workspace.");
        var current = _root;
        foreach (var segment in path.Split('/'))
        {
            current = Path.Combine(current, segment);
            if ((File.Exists(current) || Directory.Exists(current)) &&
                (File.GetAttributes(current) & FileAttributes.ReparsePoint) != 0)
                throw new InvalidOperationException("Conflict resolution refuses to write through symbolic links or reparse points.");
        }
        Directory.CreateDirectory(Path.GetDirectoryName(fullPath)!);
        await File.WriteAllTextAsync(fullPath, content, new System.Text.UTF8Encoding(false), cancellationToken);
        var stage = await RunAsync(["add", "--", $":(literal){path}"], cancellationToken);
        EnsureSuccess(stage, $"Could not stage resolution for '{path}'");
    }

    public async Task<IReadOnlyList<GitCommitEntry>> GetRecentCommitsAsync(int limit = 50, CancellationToken cancellationToken = default)
    {
        if (limit is < 1 or > 500) throw new ArgumentOutOfRangeException(nameof(limit), "Commit history limit must be between 1 and 500.");
        var result = await RunAsync(["log", $"-n{limit}", "--date=iso-strict", "--format=%H%x1f%an%x1f%aI%x1f%s"], cancellationToken);
        EnsureSuccess(result, "Could not read Git history");
        var entries = new List<GitCommitEntry>();
        foreach (var line in result.StandardOutput.Split('\n', StringSplitOptions.RemoveEmptyEntries))
        {
            var fields = line.TrimEnd('\r').Split('\x1f', 4);
            if (fields.Length != 4 || !DateTimeOffset.TryParse(fields[2], out var date)) continue;
            entries.Add(new GitCommitEntry(fields[0], fields[1], date, fields[3]));
        }
        return entries;
    }

    private async Task<string?> ReadConflictStageAsync(string stage, string path, CancellationToken cancellationToken)
    {
        var result = await RunAsync(["show", $":{stage}:{path}"], cancellationToken);
        return result.Success ? result.StandardOutput : null;
    }

    public async Task<GitCommandResult> MergeBranchAsync(string name, CancellationToken cancellationToken = default)
    {
        await ValidateBranchName(name, cancellationToken);
        var status = await GetStatusAsync(cancellationToken);
        if (!status.IsClean)
            throw new InvalidOperationException("Merge is blocked while the working tree has changes. Commit or safely stash them first.");
        return await RunAsync(["merge", "--no-edit", name], cancellationToken);
    }

    public async Task AbortMergeAsync(CancellationToken cancellationToken = default)
    {
        var result = await RunAsync(["merge", "--abort"], cancellationToken);
        EnsureSuccess(result, "Could not abort the current merge");
    }

    private async Task ValidateBranchName(string name, CancellationToken cancellationToken = default)
    {
        if (string.IsNullOrWhiteSpace(name)) throw new ArgumentException("Branch name cannot be empty.", nameof(name));
        var result = await RunAsync(["check-ref-format", "--branch", name], cancellationToken);
        EnsureSuccess(result, "The branch name is invalid");
    }

    private string ValidateRelativePath(string path)
    {
        if (string.IsNullOrWhiteSpace(path)) throw new ArgumentException("Value cannot be null or whitespace.", nameof(path));
        if (Path.IsPathRooted(path)) throw new ArgumentException("Git paths must be workspace-relative.", nameof(path));
        var normalized = path.Replace('\\', '/');
        if (normalized.Split('/').Any(part => part == ".."))
            throw new ArgumentException("Git paths cannot traverse outside the workspace.", nameof(path));
        return normalized;
    }

    private async Task<GitCommandResult> RunAsync(IReadOnlyList<string> arguments, CancellationToken cancellationToken)
    {
        var start = new ProcessStartInfo
        {
            FileName = "git",
            WorkingDirectory = _root,
            UseShellExecute = false,
            RedirectStandardOutput = true,
            RedirectStandardError = true,
            CreateNoWindow = true
        };
        foreach (var argument in arguments) start.ArgumentList.Add(argument);
        start.Environment["GIT_TERMINAL_PROMPT"] = "0";
        start.Environment["GCM_INTERACTIVE"] = "Never";
        start.Environment["GIT_PAGER"] = "cat";
        start.Environment["GIT_CONFIG_NOSYSTEM"] = "0";

        using var process = new Process { StartInfo = start };
        try
        {
            if (!process.Start())
                throw new InvalidOperationException("Git could not be started. Install Git and ensure it is on PATH.");
        }
        catch (System.ComponentModel.Win32Exception ex)
        {
            throw new InvalidOperationException("Git was not found. Install Git and ensure it is on PATH.", ex);
        }

        var stdoutTask = process.StandardOutput.ReadToEndAsync().WaitAsync(cancellationToken);
        var stderrTask = process.StandardError.ReadToEndAsync().WaitAsync(cancellationToken);
        try
        {
            await process.WaitForExitAsync(cancellationToken);
            return new GitCommandResult(process.ExitCode, await stdoutTask, await stderrTask);
        }
        catch (OperationCanceledException)
        {
            try { if (!process.HasExited) process.Kill(entireProcessTree: true); }
            catch (InvalidOperationException) { }
            await process.WaitForExitAsync(CancellationToken.None);
            throw;
        }
    }

    private static void EnsureSuccess(GitCommandResult result, string message)
    {
        if (!result.Success)
        {
            var detail = result.StandardError.Trim();
            if (detail.Length == 0) detail = result.StandardOutput.Trim();
            throw new InvalidOperationException(detail.Length == 0 ? message : $"{message}: {detail}");
        }
    }
}
