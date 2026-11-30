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
