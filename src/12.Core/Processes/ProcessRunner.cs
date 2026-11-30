using System.Diagnostics;

namespace _12.Core.Processes;

public sealed record ProcessSpec(string Executable, IReadOnlyList<string> Arguments, string WorkingDirectory, IReadOnlyDictionary<string, string?>? Environment = null);
public sealed record ProcessResult(int ExitCode, TimeSpan Duration);

public sealed class ProcessRunner
{
    public async Task<ProcessResult> RunAsync(ProcessSpec spec, IProgress<Adapters.BuildOutput>? output, CancellationToken cancellationToken)
    {
        ArgumentNullException.ThrowIfNull(spec);
        if (string.IsNullOrWhiteSpace(spec.Executable)) throw new ArgumentException("Executable is required.", nameof(spec));
        if (!Directory.Exists(spec.WorkingDirectory)) throw new DirectoryNotFoundException(spec.WorkingDirectory);
        var start = new ProcessStartInfo { FileName = spec.Executable, WorkingDirectory = Path.GetFullPath(spec.WorkingDirectory), UseShellExecute = false, RedirectStandardOutput = true, RedirectStandardError = true, CreateNoWindow = true };
        foreach (var argument in spec.Arguments) start.ArgumentList.Add(argument);
        if (spec.Environment is not null) foreach (var pair in spec.Environment) start.Environment[pair.Key] = pair.Value;
        using var process = new Process { StartInfo = start, EnableRaisingEvents = true };
        var clock = Stopwatch.StartNew();
        if (!process.Start()) throw new InvalidOperationException($"Failed to start '{spec.Executable}'.");
        var stdout = PumpAsync(process.StandardOutput, "stdout", output, cancellationToken);
        var stderr = PumpAsync(process.StandardError, "stderr", output, cancellationToken);
        try { await process.WaitForExitAsync(cancellationToken); }
        catch (OperationCanceledException)
        {
            try { if (!process.HasExited) process.Kill(entireProcessTree: true); } catch (InvalidOperationException) { }
            await process.WaitForExitAsync(CancellationToken.None);
            throw;
        }
        await Task.WhenAll(stdout, stderr);
        clock.Stop();
        return new(process.ExitCode, clock.Elapsed);
    }

    private static async Task PumpAsync(StreamReader reader, string stream, IProgress<Adapters.BuildOutput>? output, CancellationToken cancellationToken)
    {
        while (await reader.ReadLineAsync(cancellationToken) is { } line)
            output?.Report(new(DateTimeOffset.UtcNow, stream, line));
    }
}
