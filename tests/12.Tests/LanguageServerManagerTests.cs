using _12.Core.LanguageServer;
using _12.Core.Projects;
using Xunit;

namespace _12.Tests;

public sealed class LanguageServerManagerTests
{
    [Fact]
    public async Task UnconfiguredLanguageDoesNotStartAProcess()
    {
        var root = Path.Combine(Path.GetTempPath(), $"12-lsp-{Guid.NewGuid():N}");
        Directory.CreateDirectory(root);
        var manager = new LanguageServerManager(root, new Dictionary<string, LanguageServerConfiguration>());
        try
        {
            Assert.False(await manager.OpenDocumentAsync(Path.Combine(root, "Program.cs"), "class Program {}"));
        }
        finally
        {
            await manager.DisposeAsync();
            Directory.Delete(root, recursive: true);
        }
    }

    [Fact]
    public async Task ManagerDisposalIsIdempotent()
    {
        var root = Path.Combine(Path.GetTempPath(), $"12-lsp-{Guid.NewGuid():N}");
        Directory.CreateDirectory(root);
        var manager = new LanguageServerManager(root, new Dictionary<string, LanguageServerConfiguration>());
        await manager.DisposeAsync();
        await manager.DisposeAsync();
        Directory.Delete(root, recursive: true);
    }
}
