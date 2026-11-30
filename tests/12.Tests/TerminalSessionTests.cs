using _12.Core.Terminal;
using Xunit;

namespace _12.Tests;

public sealed class TerminalSessionTests
{
    [Fact]
    public async Task RunsCommandsInPersistentShellAndStreamsOutput()
    {
        var root = Path.Combine(Path.GetTempPath(), "12-terminal-" + Guid.NewGuid().ToString("N"));
        Directory.CreateDirectory(root);
        await using var terminal = new TerminalSession();
        var received = new TaskCompletionSource<string>(TaskCreationOptions.RunContinuationsAsynchronously);
        terminal.OutputReceived += (stream, line) =>
        {
            if (line.Contains("TWELVE_TERMINAL_TEST", StringComparison.Ordinal))
                received.TrySetResult(line);
        };

        try
        {
            await terminal.StartAsync(root);
            var command = OperatingSystem.IsWindows()
                ? "echo TWELVE_TERMINAL_TEST"
                : "printf 'TWELVE_TERMINAL_TEST\\n'";
            await terminal.WriteLineAsync(command);
            var output = await received.Task.WaitAsync(TimeSpan.FromSeconds(10));
            Assert.Contains("TWELVE_TERMINAL_TEST", output);
            Assert.True(terminal.IsRunning);
        }
        finally
        {
            await terminal.StopAsync();
            Directory.Delete(root, recursive: true);
        }
    }
}
