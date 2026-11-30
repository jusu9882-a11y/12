using System.Diagnostics;
using _12.Core.Git;
using Xunit;

namespace _12.Tests;

public sealed class GitRepositoryServiceTests
{
    [Fact]
    public async Task StatusDiffStageAndCommitOperateOnRealRepository()
    {
        var root = Path.Combine(Path.GetTempPath(), "12-git-tests-" + Guid.NewGuid().ToString("N"));
        Directory.CreateDirectory(root);
        try
        {
            await RunGitAsync(root, "init");
            await RunGitAsync(root, "config", "user.name", "12 Tests");
            await RunGitAsync(root, "config", "user.email", "12-tests@example.invalid");

            var trackedPath = Path.Combine(root, "source file.txt");
            await File.WriteAllTextAsync(trackedPath, "original\n");
            await RunGitAsync(root, "add", "--", "source file.txt");
            await RunGitAsync(root, "commit", "-m", "initial");

            await File.WriteAllTextAsync(trackedPath, "updated\n");
            await File.WriteAllTextAsync(Path.Combine(root, "new file.txt"), "new\n");

            var git = new GitRepositoryService(root);
            Assert.True(await git.IsRepositoryAsync());

            var status = await git.GetStatusAsync();
            Assert.Equal(2, status.Changes.Count);
            Assert.True(status.Changes.Any(item => item.Path == "source file.txt"), string.Join(" | ", status.Changes));
            Assert.Equal(" M", status.Changes.Single(item => item.Path == "source file.txt").Status);
            Assert.True(status.Changes.Any(item => item.Path == "new file.txt" && item.IsUntracked), string.Join(" | ", status.Changes));
            await Assert.ThrowsAsync<InvalidOperationException>(() => git.PullAsync());

            var diff = await git.GetDiffAsync("source file.txt");
            Assert.True(diff.Success, diff.StandardError);
            Assert.Contains("+updated", diff.StandardOutput);

            await git.StageAsync("source file.txt");
            var staged = await git.GetStatusAsync();
            Assert.True(staged.Changes.Any(item => item.Path == "source file.txt" && item.IsStaged), string.Join(" | ", staged.Changes));

            var commit = await git.CommitAsync("update tracked source");
            Assert.True(commit.Success, commit.StandardError);
            var afterCommit = await git.GetStatusAsync();
            Assert.False(afterCommit.Changes.Any(item => item.Path == "source file.txt"), string.Join(" | ", afterCommit.Changes));
            Assert.True(afterCommit.Changes.Any(item => item.Path == "new file.txt"), string.Join(" | ", afterCommit.Changes));
        }
        finally
        {
            TryDeleteDirectory(root);
        }
    }

    [Fact]
    public async Task PushAndFastForwardPullSynchronizeWithLocalRemote()
    {
        var root = Path.Combine(Path.GetTempPath(), "12-git-remote-tests-" + Guid.NewGuid().ToString("N"));
        var local = Path.Combine(root, "local");
        var peer = Path.Combine(root, "peer");
        var remote = Path.Combine(root, "remote.git");
        Directory.CreateDirectory(root);
        Directory.CreateDirectory(local);
        try
        {
            await RunGitAsync(root, "init", "--bare", remote);
            await RunGitAsync(local, "init");
            await RunGitAsync(local, "config", "user.name", "12 Tests");
            await RunGitAsync(local, "config", "user.email", "12-tests@example.invalid");
            await File.WriteAllTextAsync(Path.Combine(local, "shared.txt"), "initial\n");
            await RunGitAsync(local, "add", "--", "shared.txt");
            await RunGitAsync(local, "commit", "-m", "initial");
            await RunGitAsync(local, "remote", "add", "origin", remote);
            await RunGitAsync(local, "push", "-u", "origin", "HEAD");
            await RunGitAsync(root, "clone", remote, peer);
            await RunGitAsync(peer, "config", "user.name", "12 Peer");
            await RunGitAsync(peer, "config", "user.email", "peer@example.invalid");

            await File.WriteAllTextAsync(Path.Combine(peer, "shared.txt"), "peer update\n");
            await RunGitAsync(peer, "add", "--", "shared.txt");
            await RunGitAsync(peer, "commit", "-m", "peer update");
            await RunGitAsync(peer, "push");

            var git = new GitRepositoryService(local);
            var pull = await git.PullAsync();
            Assert.True(pull.Success, pull.StandardError);
            Assert.Equal("peer update\n", (await File.ReadAllTextAsync(Path.Combine(local, "shared.txt"))).Replace("\r\n", "\n", StringComparison.Ordinal));

            await File.WriteAllTextAsync(Path.Combine(local, "shared.txt"), "local update\n");
            await RunGitAsync(local, "add", "--", "shared.txt");
            await RunGitAsync(local, "commit", "-m", "local update");
            var push = await git.PushAsync();
            Assert.True(push.Success, push.StandardError);

            await RunGitAsync(peer, "pull", "--ff-only");
            Assert.Equal("local update\n", (await File.ReadAllTextAsync(Path.Combine(peer, "shared.txt"))).Replace("\r\n", "\n", StringComparison.Ordinal));
        }
        finally
        {
            TryDeleteDirectory(root);
        }
    }

    [Fact]
    public async Task RemoteDiscoveryFetchAndUpstreamTrackingWorkWithLocalRemote()
    {
        var root = Path.Combine(Path.GetTempPath(), "12-git-upstream-tests-" + Guid.NewGuid().ToString("N"));
        var local = Path.Combine(root, "local");
        var remote = Path.Combine(root, "remote.git");
        Directory.CreateDirectory(local);
        Directory.CreateDirectory(root);
        try
        {
            await RunGitAsync(root, "init", "--bare", remote);
            await RunGitAsync(local, "init");
            await RunGitAsync(local, "config", "user.name", "12 Tests");
            await RunGitAsync(local, "config", "user.email", "12-tests@example.invalid");
            await File.WriteAllTextAsync(Path.Combine(local, "tracked.txt"), "first\\n");
            await RunGitAsync(local, "add", "--", "tracked.txt");
            await RunGitAsync(local, "commit", "-m", "initial");
            await RunGitAsync(local, "remote", "add", "origin", remote);
            await RunGitAsync(local, "push", "-u", "origin", "HEAD");

            var git = new GitRepositoryService(local);
            var branch = (await git.GetStatusAsync()).Branch;
            Assert.Equal(branch, (await git.GetStatusAsync()).Branch);
            var remotes = await git.GetRemotesAsync();
            var origin = Assert.Single(remotes);
            Assert.Equal("origin", origin.Name);
            Assert.Equal(remote, origin.FetchUrl);
            Assert.Equal(remote, origin.PushUrl);
            Assert.Equal($"origin/{branch}", await git.GetUpstreamAsync());

            await RunGitAsync(local, "branch", "--unset-upstream");
            Assert.Null(await git.GetUpstreamAsync());
            await git.SetUpstreamAsync("origin", branch);
            Assert.Equal($"origin/{branch}", await git.GetUpstreamAsync());
            var fetch = await git.FetchAsync();
            Assert.True(fetch.Success, fetch.StandardError);
        }
        finally
        {
            TryDeleteDirectory(root);
        }
    }

    [Fact]
    public async Task BranchLifecycleAndMergeOperateOnRealRepository()
    {
        var root = Path.Combine(Path.GetTempPath(), "12-git-branch-tests-" + Guid.NewGuid().ToString("N"));
        Directory.CreateDirectory(root);
        try
        {
            await RunGitAsync(root, "init");
            await RunGitAsync(root, "config", "user.name", "12 Tests");
            await RunGitAsync(root, "config", "user.email", "12-tests@example.invalid");
            await File.WriteAllTextAsync(Path.Combine(root, "base.txt"), "base\n");
            await RunGitAsync(root, "add", "--", "base.txt");
            await RunGitAsync(root, "commit", "-m", "initial");

            var git = new GitRepositoryService(root);
            var originalBranch = (await git.GetStatusAsync()).Branch;
            await git.CreateBranchAsync("feature/test-branch");
            Assert.Equal("feature/test-branch", (await git.GetStatusAsync()).Branch);
            Assert.Contains("feature/test-branch", await git.GetLocalBranchesAsync());

            await File.WriteAllTextAsync(Path.Combine(root, "feature.txt"), "feature\n");
            await RunGitAsync(root, "add", "--", "feature.txt");
            await RunGitAsync(root, "commit", "-m", "feature work");
            await git.SwitchBranchAsync(originalBranch);
            Assert.False(File.Exists(Path.Combine(root, "feature.txt")));

            await Assert.ThrowsAsync<InvalidOperationException>(() => git.DeleteBranchAsync("feature/test-branch"));
            var merge = await git.MergeBranchAsync("feature/test-branch");
            Assert.True(merge.Success, merge.StandardError);
            Assert.Equal("feature\n", (await File.ReadAllTextAsync(Path.Combine(root, "feature.txt"))).Replace("\r\n", "\n"));
            await git.DeleteBranchAsync("feature/test-branch");
            Assert.DoesNotContain("feature/test-branch", await git.GetLocalBranchesAsync());

            await File.WriteAllTextAsync(Path.Combine(root, "dirty.txt"), "uncommitted\n");
            await Assert.ThrowsAsync<InvalidOperationException>(() => git.SwitchBranchAsync(originalBranch));
        }
        finally
        {
            TryDeleteDirectory(root);
        }
    }

    [Fact]
    public async Task ConflictResolutionReadsBothSidesStagesResolutionAndReturnsHistory()
    {
        var root = Path.Combine(Path.GetTempPath(), "12-git-conflict-tests-" + Guid.NewGuid().ToString("N"));
        Directory.CreateDirectory(root);
        try
        {
            await RunGitAsync(root, "init");
            await RunGitAsync(root, "config", "user.name", "12 Tests");
            await RunGitAsync(root, "config", "user.email", "12-tests@example.invalid");
            var file = Path.Combine(root, "conflicted.txt");
            await File.WriteAllTextAsync(file, "base\n");
            await RunGitAsync(root, "add", "--", "conflicted.txt");
            await RunGitAsync(root, "commit", "-m", "base commit");
            var branch = (await new GitRepositoryService(root).GetStatusAsync()).Branch;
            await RunGitAsync(root, "switch", "-c", "feature/conflict");
            await File.WriteAllTextAsync(file, "incoming side\n");
            await RunGitAsync(root, "add", "--", "conflicted.txt");
            await RunGitAsync(root, "commit", "-m", "incoming change");
            await RunGitAsync(root, "switch", branch);
            await File.WriteAllTextAsync(file, "current side\n");
            await RunGitAsync(root, "add", "--", "conflicted.txt");
            await RunGitAsync(root, "commit", "-m", "current change");

            var git = new GitRepositoryService(root);
            var merge = await git.MergeBranchAsync("feature/conflict");
            Assert.False(merge.Success);
            var conflicts = await git.GetConflictVersionsAsync();
            var conflict = Assert.Single(conflicts);
            Assert.Equal("conflicted.txt", conflict.Path);
            Assert.Contains("current side", conflict.Ours);
            Assert.Contains("incoming side", conflict.Theirs);
            Assert.Contains("base", conflict.Base);

            await git.ResolveConflictAsync(conflict.Path, "resolved result\n");
            Assert.Empty(await git.GetConflictedFilesAsync());
            Assert.Equal("resolved result\n", await File.ReadAllTextAsync(file));
            var status = await git.GetStatusAsync();
            Assert.Contains(status.Changes, item => item.Path == "conflicted.txt" && item.IsStaged);
            var history = await git.GetRecentCommitsAsync(10);
            Assert.True(history.Count >= 2);
            Assert.Contains(history, item => item.Subject == "current change");
            await git.CommitAsync("complete merge resolution");
            Assert.True((await git.GetStatusAsync()).IsClean);
        }
        finally
        {
            TryDeleteDirectory(root);
        }
    }

    [Fact]
    public async Task StatusReportsNonRepositoryWithoutThrowingFromDetection()
    {
        var root = Path.Combine(Path.GetTempPath(), "12-not-git-" + Guid.NewGuid().ToString("N"));
        Directory.CreateDirectory(root);
        try
        {
            var git = new GitRepositoryService(root);
            Assert.False(await git.IsRepositoryAsync());
        }
        finally
        {
            try { Directory.Delete(root, recursive: true); } catch (IOException) { }
        }
    }

    private static void TryDeleteDirectory(string root)
    {
        if (!Directory.Exists(root)) return;
        try
        {
            foreach (var path in Directory.EnumerateFileSystemEntries(root, "*", SearchOption.AllDirectories))
            {
                try { File.SetAttributes(path, FileAttributes.Normal); } catch (IOException) { }
                catch (UnauthorizedAccessException) { }
            }
            Directory.Delete(root, recursive: true);
        }
        catch (IOException) { }
        catch (UnauthorizedAccessException) { }
    }

    private static async Task RunGitAsync(string workingDirectory, params string[] arguments)
    {
        var start = new ProcessStartInfo
        {
            FileName = "git",
            WorkingDirectory = workingDirectory,
            UseShellExecute = false,
            RedirectStandardOutput = true,
            RedirectStandardError = true
        };
        foreach (var argument in arguments) start.ArgumentList.Add(argument);
        using var process = Process.Start(start) ?? throw new InvalidOperationException("Git did not start.");
        var stdout = process.StandardOutput.ReadToEndAsync();
        var stderr = process.StandardError.ReadToEndAsync();
        await process.WaitForExitAsync();
        var error = await stderr;
        if (process.ExitCode != 0)
            throw new InvalidOperationException($"git {string.Join(' ', arguments)} failed: {error}\n{await stdout}");
    }
}
