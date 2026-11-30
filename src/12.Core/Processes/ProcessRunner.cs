using System.Diagnostics;

namespace _12.Core.Processes;

public sealed record ProcessSpec(string Executable, IReadOnlyList<string> Arguments, string WorkingDirectory, IReadOnlyDictionary<string, string?>? Environment = null);
public sealed record ProcessResult(int ExitCode, TimeSpan Duration);

public sealed class ProcessRunner
{
    private sealed class InlineProgress(Action<Adapters.BuildOutput> callback) : IProgress<Adapters.BuildOutput>
    {
        public void Report(Adapters.BuildOutput value) => callback(value);
    }

    public async Task<(ProcessResult Result, string StandardOutput, string StandardError)> RunCaptureAsync(ProcessSpec spec, CancellationToken cancellationToken)
    {
        var stdout = new System.Text.StringBuilder();
        var stderr = new System.Text.StringBuilder();
        var progress = new InlineProgress(item => { if (item.Stream == "stdout") stdout.AppendLine(item.Text); else stderr.AppendLine(item.Text); });
        var result = await RunAsync(spec, progress, cancellationToken);
        return (result, stdout.ToString(), stderr.ToString());
    }

    public async Task<ProcessResult> RunAsync(ProcessSpec spec, IProgress<Adapters.BuildOutput>? output, CancellationToken cancellationToken)
    {
        ArgumentNullException.ThrowIfNull(spec);
        if (string.IsNullOrWhiteSpace(spec.Executable)) throw new ArgumentException("Executable is required.", nameof(spec));
        if (!Directory.Exists(spec.WorkingDirectory)) throw new DirectoryNotFoundException(spec.WorkingDirectory);
        var executableExtension = Path.GetExtension(spec.Executable);
        var isWindowsScript = OperatingSystem.IsWindows() && (executableExtension.Equals(".bat", StringComparison.OrdinalIgnoreCase) || executableExtension.Equals(".cmd", StringComparison.OrdinalIgnoreCase));
        var start = new ProcessStartInfo { FileName = isWindowsScript ? (Environment.GetEnvironmentVariable("ComSpec") ?? "cmd.exe") : spec.Executable, WorkingDirectory = Path.GetFullPath(spec.WorkingDirectory), UseShellExecute = false, RedirectStandardOutput = true, RedirectStandardError = true, CreateNoWindow = true };
        if (isWindowsScript)
        {
            var values = new[] { Path.GetFullPath(spec.Executable) }.Concat(spec.Arguments).ToArray();
            if (values.Any(value => value.IndexOfAny(['%', '!', '"', '\r', '\n']) >= 0))
                throw new ArgumentException("Batch-file arguments containing %, !, quotes, or newlines are rejected for command-shell safety.", nameof(spec));
            var command = "\"" + string.Join(" ", values.Select(value => "\"" + value + "\"")) + "\"";
            start.ArgumentList.Add("/d");
            start.ArgumentList.Add("/s");
            start.ArgumentList.Add("/c");
            start.ArgumentList.Add(command);
        }
        else
        {
            foreach (var argument in spec.Arguments) start.ArgumentList.Add(argument);
        }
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
            try { await Task.WhenAll(stdout, stderr); } catch (OperationCanceledException) { }
            throw;
        }
        await Task.WhenAll(stdout, stderr);
        clock.Stop();
        return new(process.ExitCode, clock.Elapsed);
    }

    private static async Task PumpAsync(StreamReader reader, string stream, IProgress<Adapters.BuildOutput>? output, CancellationToken cancellationToken)
    {
        while (await reader.ReadLineAsync().WaitAsync(cancellationToken) is { } line)
            output?.Report(new(DateTimeOffset.UtcNow, stream, line));
    }
}
