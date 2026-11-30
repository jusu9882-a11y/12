using _12.Core.Projects;
using Xunit;

namespace _12.Tests;

public sealed class ProjectRequirementAnalyzerTests
{
    [Fact]
    public void DetectsAndroidWrapperAndRequiredCompileSdkPlatform()
    {
        var root = Path.Combine(Path.GetTempPath(), "12-requirements-" + Guid.NewGuid().ToString("N"));
        try
        {
            Directory.CreateDirectory(Path.Combine(root, "gradle", "wrapper"));
            Directory.CreateDirectory(Path.Combine(root, "app"));
            var launcher = OperatingSystem.IsWindows() ? "gradlew.bat" : "gradlew";
            File.WriteAllText(Path.Combine(root, launcher), "");
            File.WriteAllText(Path.Combine(root, "gradle", "wrapper", "gradle-wrapper.jar"), "");
            File.WriteAllText(Path.Combine(root, "gradle", "wrapper", "gradle-wrapper.properties"), "distributionUrl=https://services.gradle.org/distributions/gradle-8.7-bin.zip");
            File.WriteAllText(Path.Combine(root, "app", "build.gradle.kts"), "android { compileSdk = 35 }");
            var sdk = Path.Combine(root, "sdk");
            Directory.CreateDirectory(sdk);

            var checks = ProjectRequirementAnalyzer.Analyze(root, "android-native",
                new ToolchainConfiguration { Android = new AndroidToolchain { SdkPath = sdk } });

            Assert.True(checks.Single(item => item.Name == "Gradle build scripts").Available);
            Assert.True(checks.Single(item => item.Name == "Gradle Wrapper launcher").Available);
            Assert.False(checks.Single(item => item.Name == "Android compile SDK").Available);
            Directory.CreateDirectory(Path.Combine(sdk, "platforms", "android-35"));
            checks = ProjectRequirementAnalyzer.Analyze(root, "android-native",
                new ToolchainConfiguration { Android = new AndroidToolchain { SdkPath = sdk } });
            Assert.True(checks.Single(item => item.Name == "Android compile SDK").Available);
        }
        finally
        {
            if (Directory.Exists(root)) Directory.Delete(root, recursive: true);
        }
    }

    [Fact]
    public void ReportsMissingUnityProjectMarkers()
    {
        var root = Path.Combine(Path.GetTempPath(), "12-unity-requirements-" + Guid.NewGuid().ToString("N"));
        Directory.CreateDirectory(root);
        try
        {
            var checks = ProjectRequirementAnalyzer.Analyze(root, "unity", new ToolchainConfiguration());
            Assert.Equal(3, checks.Count);
            Assert.All(checks, check => Assert.False(check.Available));
            Assert.All(checks, check => Assert.True(check.Required));
        }
        finally
        {
            Directory.Delete(root, recursive: true);
        }
    }
}
