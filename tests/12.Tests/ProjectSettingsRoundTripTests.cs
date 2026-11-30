using _12.Core.Projects;
using Xunit;

namespace _12.Tests;

public sealed class ProjectSettingsRoundTripTests
{
    [Fact]
    public async Task UpdatingProjectMetadataPreservesOtherConfigurationSections()
    {
        var path = Path.Combine(Path.GetTempPath(), "12-settings-" + Guid.NewGuid().ToString("N"), "12.project.json");
        try
        {
            var original = new ProjectConfiguration
            {
                Project = new ProjectMetadata { Name = "Before", Target = "android-native", Root = "." },
                Toolchains = new ToolchainConfiguration { Android = new AndroidToolchain { SdkPath = "/opt/android-sdk" } },
                BuildProfiles = new Dictionary<string, BuildProfile> { ["debug"] = new() { Configuration = "Debug", Arguments = ["--stacktrace"] } },
                LanguageServers = new Dictionary<string, LanguageServerConfiguration> { ["csharp"] = new() { Command = "dotnet", Arguments = ["server.dll"] } }
            };
            var updated = original with
            {
                Project = original.Project with { Name = "After", Description = "Updated description" },
                Deployment = original.Deployment with { DefaultDevice = "device-123", AutoDeploy = true }
            };
            await updated.SaveAsync(path);
            var loaded = ProjectConfiguration.Load(path);
            Assert.Equal("After", loaded.Project.Name);
            Assert.Equal("Updated description", loaded.Project.Description);
            Assert.Equal("/opt/android-sdk", loaded.Toolchains.Android.SdkPath);
            Assert.Equal(new[] { "--stacktrace" }, loaded.BuildProfiles["debug"].Arguments);
            Assert.Equal("dotnet", loaded.LanguageServers["csharp"].Command);
            Assert.Equal("device-123", loaded.Deployment.DefaultDevice);
            Assert.True(loaded.Deployment.AutoDeploy);
        }
        finally
        {
            var directory = Path.GetDirectoryName(path)!;
            if (Directory.Exists(directory)) Directory.Delete(directory, true);
        }
    }

    [Fact]
    public void ProjectSettingsRejectsMissingNameAndUnsupportedTarget()
    {
        var root = Path.Combine(Path.GetTempPath(), "12-validation-" + Guid.NewGuid().ToString("N"));
        Directory.CreateDirectory(root);
        try
        {
            var configPath = Path.Combine(root, "12.project.json");
            var config = new ProjectConfiguration { Project = new ProjectMetadata { Name = "", Target = "unknown", Root = "." } };
            var result = ProjectConfigurationValidator.Validate(config, configPath);
            Assert.False(result.IsValid);
            Assert.Contains(result.Errors, error => error.Code == "missing-name");
            Assert.Contains(result.Errors, error => error.Code == "unsupported-target");
        }
        finally { Directory.Delete(root, true); }
    }
}
