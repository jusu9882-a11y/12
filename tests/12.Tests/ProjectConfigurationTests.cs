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
            var expected = new ProjectConfiguration { Project = new ProjectMetadata { Name = "Sample", Target = "android-native" } };
            await expected.SaveAsync(path);
            var actual = ProjectConfiguration.Load(path);
            Assert.Equal("Sample", actual.Project.Name);
            Assert.Equal("android-native", actual.Project.Target);
            Assert.Contains("debug", actual.BuildProfiles.Keys);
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
