using _12.Adapters.Unity;
using _12.Core.Adapters;
using _12.Core.Processes;
using Xunit;

namespace _12.Tests;

public sealed class UnityCleanTests
{
    [Fact]
    public async Task CleanRemovesGeneratedDirectoriesAndPreservesProjectContent()
    {
        var root = CreateUnityProject();
        try
        {
            foreach (var name in new[] { "Library", "Temp", "Obj", "Logs", "Builds" })
            {
                var directory = Path.Combine(root, name);
                Directory.CreateDirectory(directory);
                await File.WriteAllTextAsync(Path.Combine(directory, "keep-or-clean.txt"), "data");
            }

            await new UnityAdapter(new ProcessRunner()).CleanAsync(
                new ProjectContext(root, new _12.Core.Projects.ProjectConfiguration()), CancellationToken.None);

            foreach (var name in new[] { "Library", "Temp", "Obj", "Logs" })
                Assert.False(Directory.Exists(Path.Combine(root, name)));
            Assert.True(Directory.Exists(Path.Combine(root, "Builds")));
            Assert.True(File.Exists(Path.Combine(root, "Assets", "game.txt")));
            Assert.True(File.Exists(Path.Combine(root, "Packages", "manifest.json")));
            Assert.True(File.Exists(Path.Combine(root, "ProjectSettings", "ProjectVersion.txt")));
        }
        finally { Directory.Delete(root, true); }
    }

    [Fact]
    public async Task CleanRejectsNonUnityFolderWithoutDeletingFiles()
    {
        var root = Path.Combine(Path.GetTempPath(), "12-not-unity-" + Guid.NewGuid().ToString("N"));
        Directory.CreateDirectory(root);
        var sentinel = Path.Combine(root, "Library");
        Directory.CreateDirectory(sentinel);
        var file = Path.Combine(sentinel, "important.txt");
        await File.WriteAllTextAsync(file, "keep");
        try
        {
            await Assert.ThrowsAsync<InvalidOperationException>(() =>
                new UnityAdapter(new ProcessRunner()).CleanAsync(
                    new ProjectContext(root, new _12.Core.Projects.ProjectConfiguration()), CancellationToken.None));
            Assert.True(File.Exists(file));
        }
        finally { Directory.Delete(root, true); }
    }

    [Fact]
    public async Task CleanRefusesGeneratedDirectorySymbolicLinks()
    {
        var root = CreateUnityProject();
        var outside = Path.Combine(Path.GetTempPath(), "12-unity-outside-" + Guid.NewGuid().ToString("N"));
        Directory.CreateDirectory(outside);
        var protectedFile = Path.Combine(outside, "protected.txt");
        await File.WriteAllTextAsync(protectedFile, "keep");
        try
        {
            try { Directory.CreateSymbolicLink(Path.Combine(root, "Library"), outside); }
            catch (Exception ex) when (ex is UnauthorizedAccessException or PlatformNotSupportedException or IOException) { return; }

            await Assert.ThrowsAsync<UnauthorizedAccessException>(() =>
                new UnityAdapter(new ProcessRunner()).CleanAsync(
                    new ProjectContext(root, new _12.Core.Projects.ProjectConfiguration()), CancellationToken.None));
            Assert.True(File.Exists(protectedFile));
        }
        finally
        {
            Directory.Delete(root, true);
            Directory.Delete(outside, true);
        }
    }

    private static string CreateUnityProject()
    {
        var root = Path.Combine(Path.GetTempPath(), "12-unity-clean-" + Guid.NewGuid().ToString("N"));
        Directory.CreateDirectory(root);
        Directory.CreateDirectory(Path.Combine(root, "Assets"));
        Directory.CreateDirectory(Path.Combine(root, "ProjectSettings"));
        Directory.CreateDirectory(Path.Combine(root, "Packages"));
        File.WriteAllText(Path.Combine(root, "Assets", "game.txt"), "source");
        File.WriteAllText(Path.Combine(root, "ProjectSettings", "ProjectVersion.txt"), "version");
        File.WriteAllText(Path.Combine(root, "Packages", "manifest.json"), "{}");
        return root;
    }
}
