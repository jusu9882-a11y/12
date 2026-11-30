using System;
using System.IO;
using System.Threading.Tasks;
using _12.Core.Workspace;
using Xunit;

namespace _12.Tests;

public sealed class WorkspaceFileServiceTests
{
    [Fact]
    public async Task ListsDirectoriesBeforeFilesAndSkipsGeneratedFolders()
    {
        var root = CreateWorkspace();
        try
        {
            Directory.CreateDirectory(Path.Combine(root, "src"));
            Directory.CreateDirectory(Path.Combine(root, "bin"));
            await File.WriteAllTextAsync(Path.Combine(root, "README.md"), "hello");

            var service = new WorkspaceFileService(root);
            var entries = await service.GetEntriesAsync();

            Assert.Equal("src", entries[0].Name);
            Assert.DoesNotContain(entries, entry => entry.Name == "bin");
            Assert.Contains(entries, entry => entry.Name == "README.md");
        }
        finally { Directory.Delete(root, recursive: true); }
    }

    [Fact]
    public async Task ReadsAndWritesFilesInsideWorkspace()
    {
        var root = CreateWorkspace();
        try
        {
            var service = new WorkspaceFileService(root);
            await service.WriteTextAsync(Path.Combine("src", "Main.kt"), "fun main() {}");

            Assert.Equal("fun main() {}", await service.ReadTextAsync(Path.Combine("src", "Main.kt")));
            Assert.Equal(Path.Combine("src", "Main.kt"), service.GetRelativePath(Path.Combine(root, "src", "Main.kt")));
        }
        finally { Directory.Delete(root, recursive: true); }
    }

    [Fact]
    public async Task RejectsAbsoluteAndParentTraversalPaths()
    {
        var root = CreateWorkspace();
        try
        {
            var service = new WorkspaceFileService(root);
            await Assert.ThrowsAsync<UnauthorizedAccessException>(async () => await service.GetEntriesAsync(".."));
            Assert.Throws<UnauthorizedAccessException>(() => service.GetRelativePath(Path.GetTempPath()));
        }
        finally { Directory.Delete(root, recursive: true); }
    }

    [Fact]
    public void RejectsMissingWorkspace()
    {
        var missing = Path.Combine(Path.GetTempPath(), Guid.NewGuid().ToString("N"));
        Assert.Throws<DirectoryNotFoundException>(() => new WorkspaceFileService(missing));
    }

    private static string CreateWorkspace()
    {
        var path = Path.Combine(Path.GetTempPath(), "12-workspace-" + Guid.NewGuid().ToString("N"));
        Directory.CreateDirectory(path);
        return path;
    }
}
