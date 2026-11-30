using _12.Core.Projects;
using Xunit;

namespace _12.Tests;

public sealed class ProjectConfigurationRecoveryTests
{
    [Fact]
    public async Task BacksUpOriginalBeforeWritingReplacement()
    {
        var directory = Path.Combine(Path.GetTempPath(), $"12-recovery-{Guid.NewGuid():N}");
        Directory.CreateDirectory(directory);
        var path = Path.Combine(directory, "12.project.json");
        const string original = "{ this is not valid json";
        await File.WriteAllTextAsync(path, original);
        try
        {
            var replacement = new ProjectConfiguration
            {
                Project = new ProjectMetadata { Name = "Recovered", Target = "unity", Root = "." }
            };

            var backup = await ProjectConfigurationRecovery.BackupAndReplaceWithDefaultsAsync(path, replacement);

            Assert.True(File.Exists(backup));
            Assert.Equal(original, await File.ReadAllTextAsync(backup));
            Assert.Equal("Recovered", ProjectConfiguration.Load(path).Project.Name);
            Assert.NotEqual(Path.GetFullPath(path), Path.GetFullPath(backup));
        }
        finally
        {
            if (Directory.Exists(directory)) Directory.Delete(directory, recursive: true);
        }
    }

    [Fact]
    public async Task DoesNotOverwriteExistingBackupOrOriginalWhenBackupCannotBeCreated()
    {
        var directory = Path.Combine(Path.GetTempPath(), $"12-recovery-{Guid.NewGuid():N}");
        Directory.CreateDirectory(directory);
        var path = Path.Combine(directory, "12.project.json");
        await File.WriteAllTextAsync(path, "original");
        try
        {
            var replacement = new ProjectConfiguration
            {
                Project = new ProjectMetadata { Name = "Recovered", Target = "unity" }
            };
            await Assert.ThrowsAsync<FileNotFoundException>(() =>
                ProjectConfigurationRecovery.BackupAndReplaceWithDefaultsAsync(Path.Combine(directory, "missing.json"), replacement));
            Assert.Equal("original", await File.ReadAllTextAsync(path));
        }
        finally
        {
            if (Directory.Exists(directory)) Directory.Delete(directory, recursive: true);
        }
    }
}
