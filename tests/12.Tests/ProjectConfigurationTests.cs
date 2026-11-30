using _12.Core.Projects;
using Xunit;

namespace _12.Tests;

public sealed class ProjectConfigurationTests
{
    [Fact]
    public async Task SavesAndLoadsConfiguration()
    {
        var path = Path.Combine(Path.GetTempPath(), $"12-{Guid.NewGuid():N}", "12.project.json");
        try
        {
            var expected = new ProjectConfiguration { Project = new ProjectMetadata { Name = "Sample", Target = "android-native" }, LanguageServers = new Dictionary<string, LanguageServerConfiguration> { ["csharp"] = new() { Command = "dotnet", Arguments = ["exec", "server.dll"], Environment = new Dictionary<string, string> { ["DOTNET_ENVIRONMENT"] = "Development" } } } };
            await expected.SaveAsync(path);
            var actual = ProjectConfiguration.Load(path);
            Assert.Equal("Sample", actual.Project.Name);
            Assert.Equal("android-native", actual.Project.Target);
            Assert.Contains("debug", actual.BuildProfiles.Keys);
            Assert.Equal("dotnet", actual.LanguageServers["csharp"].Command);
            Assert.Equal(new[] { "exec", "server.dll" }, actual.LanguageServers["csharp"].Arguments);
            Assert.Equal("Development", actual.LanguageServers["csharp"].Environment["DOTNET_ENVIRONMENT"]);
        }
        finally
        {
            var directory = Path.GetDirectoryName(path)!;
            if (Directory.Exists(directory)) Directory.Delete(directory, recursive: true);
        }
    }

    [Fact]
    public void RejectsUnknownSchemaVersion()
    {
        var path = Path.GetTempFileName();
        try
        {
            File.WriteAllText(path, "{\"version\":99}");
            Assert.Throws<NotSupportedException>(() => ProjectConfiguration.Load(path));
        }
        finally { File.Delete(path); }
    }
}
