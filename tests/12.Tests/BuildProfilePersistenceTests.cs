using _12.Core.Projects;
using Xunit;

namespace _12.Tests;

public sealed class BuildProfilePersistenceTests
{
    [Fact]
    public async Task SavesAndLoadsNamedProfilesWithArgumentsAndKeepsOtherSettings()
    {
        var directory = Path.Combine(Path.GetTempPath(), "12-profiles-" + Guid.NewGuid().ToString("N"));
        Directory.CreateDirectory(directory);
        var path = Path.Combine(directory, "12.project.json");
        try
        {
            var configuration = new ProjectConfiguration
            {
                Project = new ProjectMetadata { Name = "Sample", Target = "unity", Root = "." },
                BuildProfiles = new Dictionary<string, BuildProfile>(StringComparer.OrdinalIgnoreCase)
                {
                    ["debug"] = new() { Configuration = "Debug", Platform = "StandaloneWindows64" },
                    ["release"] = new() { Configuration = "Release", Platform = "Android", Arguments = ["-customFlag", "value with spaces"] },
                    ["staging"] = new() { Configuration = "Development", Platform = "Win64", Arguments = ["-cook", "-stage"] }
                },
                Deployment = new DeploymentConfiguration { DefaultDevice = "device-01", AutoDeploy = false },
                LanguageServers = new Dictionary<string, LanguageServerConfiguration>
                {
                    ["csharp"] = new() { Command = "csharp-ls", Arguments = ["--stdio"] }
                }
            };

            await configuration.SaveAsync(path);
            var loaded = ProjectConfiguration.Load(path);

            Assert.Equal("Debug", loaded.BuildProfiles["debug"].Configuration);
            Assert.Equal("Android", loaded.BuildProfiles["release"].Platform);
            Assert.Equal(new[] { "-customFlag", "value with spaces" }, loaded.BuildProfiles["release"].Arguments);
            Assert.Equal(new[] { "-cook", "-stage" }, loaded.BuildProfiles["staging"].Arguments);
            Assert.Equal("device-01", loaded.Deployment.DefaultDevice);
            Assert.Equal("csharp-ls", loaded.LanguageServers["csharp"].Command);
        }
        finally
        {
            Directory.Delete(directory, recursive: true);
        }
    }
}
