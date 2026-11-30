using _12.Core.Adapters;
using _12.Core.Build;
using _12.Core.Projects;
using Xunit;

namespace _12.Tests;

public sealed class BuildArtifactServiceTests
{
    [Theory]
    [InlineData("release.apk", BuildArtifactKind.AndroidApk)]
    [InlineData("release.aab", BuildArtifactKind.AndroidAppBundle)]
    [InlineData("Game.exe", BuildArtifactKind.WindowsExecutable)]
    [InlineData("Game.x86_64", BuildArtifactKind.LinuxExecutable)]
    [InlineData("pakchunk0-Windows.pak", BuildArtifactKind.UnrealPackage)]
    public void ClassifiesNativeBuildOutputs(string name, BuildArtifactKind expected)
    {
        Assert.Equal(expected, BuildArtifactService.Classify(name));
    }

    [Fact]
    public void DiscoversAndroidOutputsAndIncludesFileMetadata()
    {
        var root = CreateProject();
        try
        {
            var output = Path.Combine(root, "app", "build", "outputs", "apk", "debug");
            Directory.CreateDirectory(output);
            var apk = Path.Combine(output, "app-debug.apk");
            File.WriteAllBytes(apk, [1, 2, 3, 4]);
            var project = new ProjectContext(root, new ProjectConfiguration());

            var artifacts = BuildArtifactService.Discover(project);

            var artifact = Assert.Single(artifacts);
            Assert.Equal(Path.GetFullPath(apk), artifact.FullPath);
            Assert.Equal(BuildArtifactKind.AndroidApk, artifact.Kind);
            Assert.Equal(4, artifact.SizeBytes);
            Assert.False(artifact.IsDirectory);
        }
        finally { Directory.Delete(root, true); }
    }

    [Fact]
    public void IncludesAdapterReportedArtifactAndDeduplicatesIt()
    {
        var root = CreateProject();
        try
        {
            var output = Path.Combine(root, "Builds", "Android");
            Directory.CreateDirectory(output);
            var apk = Path.Combine(output, "game.apk");
            File.WriteAllText(apk, "apk");
            var project = new ProjectContext(root, new ProjectConfiguration());

            var artifacts = BuildArtifactService.Discover(
                project, new BuildResult(true, 0, apk, TimeSpan.FromSeconds(4)));

            Assert.Single(artifacts);
        }
        finally { Directory.Delete(root, true); }
    }

    [Fact]
    public void RejectsAdapterReportedArtifactOutsideProjectRoot()
    {
        var root = CreateProject();
        var outside = CreateProject();
        try
        {
            var apk = Path.Combine(outside, "external.apk");
            File.WriteAllText(apk, "not part of this workspace");
            var artifacts = BuildArtifactService.Discover(
                new ProjectContext(root, new ProjectConfiguration()),
                new BuildResult(true, 0, apk, TimeSpan.FromSeconds(1)));
            Assert.Empty(artifacts);
        }
        finally
        {
            Directory.Delete(root, true);
            Directory.Delete(outside, true);
        }
    }

    [Fact]
    public void DiscoversUnityBuildOutputDirectories()
    {
        var root = CreateProject();
        try
        {
            var build = Path.Combine(root, "Builds", "StandaloneWindows64");
            Directory.CreateDirectory(build);
            File.WriteAllText(Path.Combine(build, "Game.exe"), "binary");
            var artifacts = BuildArtifactService.Discover(new ProjectContext(root, new ProjectConfiguration()));
            Assert.Contains(artifacts, item => item.IsDirectory && item.Kind == BuildArtifactKind.UnityBuild &&
                item.FullPath == build);
        }
        finally { Directory.Delete(root, true); }
    }

    [Fact]
    public void IgnoresUnrecognizedFilesAndDoesNotFollowDirectoryLinks()
    {
        var root = CreateProject();
        var outside = CreateProject();
        try
        {
            var output = Path.Combine(root, "Builds");
            Directory.CreateDirectory(output);
            File.WriteAllText(Path.Combine(output, "notes.txt"), "not an artifact");
            var externalApk = Path.Combine(outside, "secret.apk");
            File.WriteAllText(externalApk, "apk");
            try
            {
                Directory.CreateSymbolicLink(Path.Combine(output, "external"), outside);
            }
            catch (Exception ex) when (ex is UnauthorizedAccessException or PlatformNotSupportedException or IOException)
            {
                return;
            }

            var artifacts = BuildArtifactService.Discover(new ProjectContext(root, new ProjectConfiguration()));

            Assert.Empty(artifacts);
        }
        finally
        {
            Directory.Delete(root, true);
            Directory.Delete(outside, true);
        }
    }

    private static string CreateProject()
    {
        var path = Path.Combine(Path.GetTempPath(), "12-artifacts-" + Guid.NewGuid().ToString("N"));
        Directory.CreateDirectory(path);
        return path;
    }
}
