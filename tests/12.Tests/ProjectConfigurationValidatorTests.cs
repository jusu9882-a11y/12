using _12.Core.Projects;
using Xunit;

namespace _12.Tests;

public sealed class ProjectConfigurationValidatorTests
{
    [Fact]
    public void ResolvesRelativeProjectRootFromConfigurationLocation()
    {
        var directory = Path.Combine(Path.GetTempPath(), $"12-config-{Guid.NewGuid():N}");
        var project = Path.Combine(directory, "sample");
        Directory.CreateDirectory(project);
        try
        {
            var configuration = new ProjectConfiguration { Project = new ProjectMetadata { Name = "Sample", Target = "unity", Root = "sample" } };
            var result = ProjectConfigurationValidator.Validate(configuration, Path.Combine(directory, "12.project.json"));
            Assert.True(result.IsValid);
            Assert.Equal(Path.GetFullPath(project), result.ResolvedProjectRoot);
        }
        finally { Directory.Delete(directory, recursive: true); }
    }

    [Fact]
    public void ReportsNullProjectAndBuildProfilesWithoutThrowing()
    {
        var configuration = System.Text.Json.JsonSerializer.Deserialize<ProjectConfiguration>(
            """{"version":1,"project":null,"buildProfiles":null}""",
            new System.Text.Json.JsonSerializerOptions(System.Text.Json.JsonSerializerDefaults.Web))!;
        var result = ProjectConfigurationValidator.Validate(configuration, Path.Combine(Path.GetTempPath(), "12.project.json"));

        Assert.False(result.IsValid);
        Assert.Contains(result.Errors, issue => issue.Code == "missing-project");
        Assert.Contains(result.Errors, issue => issue.Code == "missing-build-profiles");
    }

    [Fact]
    public void RejectsUnsupportedTarget()
    {
        var configuration = new ProjectConfiguration { Project = new ProjectMetadata { Name = "Sample", Target = "other" } };
        var result = ProjectConfigurationValidator.Validate(configuration, Path.Combine(Path.GetTempPath(), "12.project.json"));
        Assert.Contains(result.Errors, issue => issue.Code == "unsupported-target");
    }
}
