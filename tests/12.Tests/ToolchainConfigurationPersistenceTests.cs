using Xunit;
using _12.Core.Projects;

namespace _12.Tests;

public sealed class ToolchainConfigurationPersistenceTests
{
    [Fact]
    public async Task SaveAndLoad_PreservesToolchainPathsAndOtherProjectSettings()
    {
        var directory = Path.Combine(Path.GetTempPath(), "12-toolchains-" + Guid.NewGuid().ToString("N"));
        Directory.CreateDirectory(directory);
        var path = Path.Combine(directory, "12.project.json");
        try
        {
            var configuration = new ProjectConfiguration
            {
                Project = new ProjectMetadata { Name = "Sample", Target = "android-native", Root = "." },
                Toolchains = new ToolchainConfiguration
                {
                    Android = new AndroidToolchain
                    {
                        SdkPath = "/opt/android-sdk",
                        NdkPath = "/opt/android-ndk",
                        AdbPath = "/opt/android-sdk/platform-tools/adb",
                        JavaHome = "/opt/jdk",
                        GradlePath = "/opt/gradle/bin/gradle"
                    },
                    Unreal = new UnrealToolchain
                    {
                        EnginePath = "/opt/Unreal",
                        UnrealBuildToolPath = "/opt/Unreal/Engine/Binaries/DotNET/UnrealBuildTool/UnrealBuildTool.dll",
                        RunUATPath = "/opt/Unreal/Engine/Build/BatchFiles/RunUAT.sh"
                    },
                    Unity = new UnityToolchain { EditorPath = "/opt/Unity/Editor/Unity" }
                },
                BuildProfiles = new Dictionary<string, BuildProfile>
                {
                    ["release"] = new() { Configuration = "Release", Platform = "Android", Arguments = ["--clean"] }
                },
                LanguageServers = new Dictionary<string, LanguageServerConfiguration>
                {
                    ["csharp"] = new() { Command = "csharp-ls", Arguments = ["--stdio"] }
                }
            };

            await configuration.SaveAsync(path);
            var loaded = ProjectConfiguration.Load(path);

            Assert.Equal(configuration.Toolchains, loaded.Toolchains);
            Assert.Equal("Sample", loaded.Project.Name);
            Assert.Equal("Android", loaded.BuildProfiles["release"].Platform);
            Assert.Equal("csharp-ls", loaded.LanguageServers["csharp"].Command);
        }
        finally
        {
            Directory.Delete(directory, recursive: true);
        }
    }
}
