using System.IO;
using _12.Core.Projects;

namespace _12.Core.Projects;

public static class ProjectConfigurationRecovery
{
    public static async Task<string> BackupAndReplaceWithDefaultsAsync(
        string configurationPath,
        ProjectConfiguration replacement,
        CancellationToken cancellationToken = default)
    {
        if (string.IsNullOrWhiteSpace(configurationPath)) throw new ArgumentException("Value cannot be null or whitespace.", nameof(configurationPath));
        ArgumentNullException.ThrowIfNull(replacement);

        var fullPath = Path.GetFullPath(configurationPath);
        if (!File.Exists(fullPath))
            throw new FileNotFoundException("The configuration to recover no longer exists.", fullPath);

        if ((File.GetAttributes(fullPath) & FileAttributes.ReparsePoint) != 0)
            throw new IOException("Refusing to replace a symbolic link or reparse-point configuration file.");

        var directory = Path.GetDirectoryName(fullPath)!;
        var fileName = Path.GetFileName(fullPath);
        string backupPath;
        var suffix = DateTimeOffset.UtcNow.ToString("yyyyMMdd-HHmmss-fff");
        var attempt = 0;
        while (true)
        {
            var extra = attempt == 0 ? string.Empty : $"-{attempt}";
            backupPath = Path.Combine(directory, $"{fileName}.backup-{suffix}{extra}");
            try
            {
                await using var source = new FileStream(fullPath, FileMode.Open, FileAccess.Read, FileShare.Read, 81920, FileOptions.Asynchronous);
                await using var backup = new FileStream(backupPath, FileMode.CreateNew, FileAccess.Write, FileShare.None, 81920, FileOptions.Asynchronous);
                await source.CopyToAsync(backup, cancellationToken);
                await backup.FlushAsync(cancellationToken);
                break;
            }
            catch (IOException) when (File.Exists(backupPath))
            {
                attempt++;
            }
        }

        await replacement.SaveAsync(fullPath, cancellationToken);
        return backupPath;
    }
}
