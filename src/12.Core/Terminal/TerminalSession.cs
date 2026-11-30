using System.Diagnostics;

namespace _12.Core.Terminal;

public sealed class TerminalSession : IAsyncDisposable
{
    private Process? _process;
    private Task _stdoutPump = Task.CompletedTask;
    private Task _stderrPump = Task.CompletedTask;
    private readonly SemaphoreSlim _writeLock = new(1, 1);
    public event Action<string, string>? OutputReceived;
    public bool IsRunning => _process is { HasExited: false };

    public async Task StartAsync(string workingDirectory, CancellationToken cancellationToken = default)
    {
        if (IsRunning) return;
        if (!Directory.Exists(workingDirectory)) throw new DirectoryNotFoundException(workingDirectory);
        var start = new ProcessStartInfo
        {
            FileName = OperatingSystem.IsWindows()
                ? (Environment.GetEnvironmentVariable("ComSpec") ?? "cmd.exe")
                : (Environment.GetEnvironmentVariable("SHELL") ?? "/bin/sh"),
            WorkingDirectory = Path.GetFullPath(workingDirectory),
            UseShellExecute = false,
            RedirectStandardInput = true,
            RedirectStandardOutput = true,
            RedirectStandardError = true,
            CreateNoWindow = true
        };
        if (OperatingSystem.IsWindows()) start.ArgumentList.Add("/q");
        else start.ArgumentList.Add("-i");

        var process = new Process { StartInfo = start, EnableRaisingEvents = true };
        if (!process.Start()) throw new InvalidOperationException("Could not start terminal shell.");
        _process = process;
        _stdoutPump = PumpAsync(process.StandardOutput, "stdout", cancellationToken);
        _stderrPump = PumpAsync(process.StandardError, "stderr", cancellationToken);
        OutputReceived?.Invoke("system", $"Terminal started: {start.FileName}");
        await Task.CompletedTask;
    }

    public async Task WriteLineAsync(string command, CancellationToken cancellationToken = default)
    {
        if (string.IsNullOrWhiteSpace(command)) return;
        var process = _process;
        if (process is null || process.HasExited) throw new InvalidOperationException("Terminal is not running.");
        await _writeLock.WaitAsync(cancellationToken);
        try
        {
            await process.StandardInput.WriteLineAsync(command).WaitAsync(cancellationToken);
            await process.StandardInput.FlushAsync().WaitAsync(cancellationToken);
        }
        finally { _writeLock.Release(); }
    }

    public async Task StopAsync()
    {
        var process = _process;
        _process = null;
        if (process is null) return;
        try
        {
            if (!process.HasExited) process.Kill(entireProcessTree: true);
            await process.WaitForExitAsync();
        }
        catch (InvalidOperationException) { }
        finally
        {
            // The redirected stream readers can retain process handles until
            // they observe EOF. Await both pumps before disposing the process
            // so callers can safely remove the terminal working directory.
            await Task.WhenAll(_stdoutPump, _stderrPump);
            process.Dispose();
            _stdoutPump = Task.CompletedTask;
            _stderrPump = Task.CompletedTask;
        }
        OutputReceived?.Invoke("system", "Terminal stopped.");
    }

    private async Task PumpAsync(StreamReader reader, string stream, CancellationToken cancellationToken)
    {
        try
        {
            while (await reader.ReadLineAsync().WaitAsync(cancellationToken) is { } line)
                OutputReceived?.Invoke(stream, line);
        }
        catch (OperationCanceledException) { }
        catch (ObjectDisposedException) { }
    }

    public async ValueTask DisposeAsync()
    {
        await StopAsync();
        _writeLock.Dispose();
    }
}
