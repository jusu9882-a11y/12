using _12.Core.Projects;
using Xunit;

namespace _12.Tests;

public sealed class ToolchainDetectorTests
{
    [Theory]
    [InlineData("android-native", 5)]
    [InlineData("unreal", 3)]
    [InlineData("unity", 1)]
    public void DetectFiltersChecksForActiveProjectTarget(string target, int expectedCount)
    {
        var configuration = new ProjectConfiguration
        {
            Project = new ProjectMetadata { Target = target }
        };

        var checks = ToolchainDetector.Detect(configuration, target);

        Assert.Equal(expectedCount, checks.Count);
        Assert.All(checks, check => Assert.True(target switch
        {
            "android-native" => check.Name is "Android SDK" or "ADB" or "Java" or "Android NDK" or "Gradle",
            "unreal" => check.Name is "Unreal Engine" or "UnrealBuildTool" or "RunUAT",
            "unity" => check.Name == "Unity Editor",
            _ => false
        }));
    }

    [Fact]
    public void MarksDeviceAndPackagingToolsAsOptional()
    {
        var checks = ToolchainDetector.Detect(new ProjectConfiguration());

        Assert.False(checks.Single(check => check.Name == "ADB").Required);
        Assert.False(checks.Single(check => check.Name == "RunUAT").Required);
        Assert.True(checks.Single(check => check.Name == "Android SDK").Required);
        Assert.True(checks.Single(check => check.Name == "UnrealBuildTool").Required);
    }

    [Fact]
    public void DetectsConfiguredAndroidUnrealAndUnityTools()
    {
        var root = Path.Combine(Path.GetTempPath(), "12-toolchains-" + Guid.NewGuid().ToString("N"));
        try
        {
            var sdk = Path.Combine(root, "android-sdk");
            var platformTools = Path.Combine(sdk, "platform-tools");
            var javaHome = Path.Combine(root, "jdk");
            var javaBin = Path.Combine(javaHome, "bin");
            var engine = Path.Combine(root, "Unreal");
            var ubt = Path.Combine(engine, "Engine", "Binaries", "DotNET", "UnrealBuildTool");
            var uat = Path.Combine(engine, "Engine", "Build", "BatchFiles");
            var unity = Path.Combine(root, "Unity");
            Directory.CreateDirectory(platformTools);
            Directory.CreateDirectory(javaBin);
            Directory.CreateDirectory(ubt);
            Directory.CreateDirectory(uat);
            Directory.CreateDirectory(unity);

            var adbName = OperatingSystem.IsWindows() ? "adb.exe" : "adb";
            var javaName = OperatingSystem.IsWindows() ? "java.exe" : "java";
            var unityName = OperatingSystem.IsWindows() ? "Unity.exe" : "Unity";
            File.WriteAllText(Path.Combine(platformTools, adbName), "");
            File.WriteAllText(Path.Combine(javaBin, javaName), "");
            File.WriteAllText(Path.Combine(ubt, "UnrealBuildTool.dll"), "");
            File.WriteAllText(Path.Combine(uat, OperatingSystem.IsWindows() ? "RunUAT.bat" : "RunUAT.sh"), "");
            File.WriteAllText(Path.Combine(unity, unityName), "");

            var configuration = new ProjectConfiguration
            {
                Toolchains = new ToolchainConfiguration
                {
                    Android = new AndroidToolchain { SdkPath = sdk, JavaHome = javaHome },
                    Unreal = new UnrealToolchain { EnginePath = engine, UnrealBuildToolPath = Path.Combine("Engine", "Binaries", "DotNET", "UnrealBuildTool", "UnrealBuildTool.dll"), RunUATPath = Path.Combine("Engine", "Build", "BatchFiles", OperatingSystem.IsWindows() ? "RunUAT.bat" : "RunUAT.sh") },
                    Unity = new UnityToolchain { EditorPath = unity }
                }
            };

            var checks = ToolchainDetector.Detect(configuration);

            Assert.True(checks.Single(item => item.Name == "Android SDK").Available);
            Assert.True(checks.Single(item => item.Name == "ADB").Available);
            Assert.True(checks.Single(item => item.Name == "Java").Available);
            Assert.True(checks.Single(item => item.Name == "Unreal Engine").Available);
            Assert.True(checks.Single(item => item.Name == "UnrealBuildTool").Available);
            Assert.True(checks.Single(item => item.Name == "RunUAT").Available);
            Assert.True(checks.Single(item => item.Name == "Unity Editor").Available);
        }
        finally
        {
            if (Directory.Exists(root)) Directory.Delete(root, recursive: true);
        }
    }

    [Fact]
    public void ReportsMissingToolchainsWithoutThrowing()
    {
        var configuration = new ProjectConfiguration
        {
            Toolchains = new ToolchainConfiguration
            {
                Android = new AndroidToolchain { SdkPath = Path.Combine(Path.GetTempPath(), Guid.NewGuid().ToString("N")) },
                Unreal = new UnrealToolchain { EnginePath = Path.Combine(Path.GetTempPath(), Guid.NewGuid().ToString("N")) },
                Unity = new UnityToolchain { EditorPath = Path.Combine(Path.GetTempPath(), Guid.NewGuid().ToString("N")) }
            }
        };

        var checks = ToolchainDetector.Detect(configuration);

        Assert.Equal(9, checks.Count);
        Assert.False(checks.Single(item => item.Name == "Android SDK").Available);
        Assert.False(checks.Single(item => item.Name == "Unreal Engine").Available);
        Assert.False(checks.Single(item => item.Name == "UnrealBuildTool").Available);
        Assert.False(checks.Single(item => item.Name == "RunUAT").Available);
        Assert.False(checks.Single(item => item.Name == "Unity Editor").Available);
        Assert.False(checks.Single(item => item.Name == "Android NDK").Required);
        Assert.False(checks.Single(item => item.Name == "Gradle").Required);
    }
}
