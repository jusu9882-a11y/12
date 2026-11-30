using _12.Core.Workspace;
using Xunit;

namespace _12.Tests;

public sealed class ProjectDiscoveryTests
{
    [Fact]
    public void DiscoversGradleProjectWithoutChangingItsFiles()
    {
        var root = Path.Combine(Path.GetTempPath(), $"12-discovery-{Guid.NewGuid():N}");
        Directory.CreateDirectory(root);
        try
        {
            File.WriteAllText(Path.Combine(root, "settings.gradle.kts"), "rootProject.name = \"sample\"");
            var found = ProjectDiscovery.Discover(root);
            var project = Assert.Single(found);
            Assert.Equal(ProjectTarget.AndroidNative, project.Target);
            Assert.True(File.Exists(Path.Combine(root, "settings.gradle.kts")));
        }
        finally { Directory.Delete(root, recursive: true); }
    }
}
