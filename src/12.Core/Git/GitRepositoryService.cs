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
        var result = await RunAsync(["add", "--", path], cancellationToken);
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
