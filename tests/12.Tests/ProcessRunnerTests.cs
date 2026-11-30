using _12.Core.Processes;
using Xunit;

namespace _12.Tests;

public sealed class ProcessRunnerTests
{
    [Fact]
    public async Task RunsRealDotnetProcessAndCapturesOutput()
    {
        var runner = new ProcessRunner();
        var result = await runner.RunCaptureAsync(
            new ProcessSpec("dotnet", ["--version"], AppContext.BaseDirectory),
            CancellationToken.None);
        Assert.Equal(0, result.Result.ExitCode);
        Assert.False(string.IsNullOrWhiteSpace(result.StandardOutput));
        Assert.True(result.Result.Duration >= TimeSpan.Zero);
    }
}
