using _12.Core.Adapters;
using _12.Core.Processes;

namespace _12.Adapters.Android;

public sealed class AndroidLogcatService(ProcessRunner runner)
{
    public Task<ProcessResult> StreamAsync(string adbExecutable, string deviceId, IProgress<BuildOutput> output, CancellationToken cancellationToken, string? filter = null)
    {
        if (string.IsNullOrWhiteSpace(adbExecutable)) throw new ArgumentException("Value cannot be null or whitespace.", nameof(adbExecutable));
        if (string.IsNullOrWhiteSpace(deviceId)) throw new ArgumentException("Value cannot be null or whitespace.", nameof(deviceId));
        var args = new List<string> { "-s", deviceId, "logcat", "-v", "threadtime" };
        if (!string.IsNullOrWhiteSpace(filter)) args.Add(filter);
        return runner.RunAsync(new ProcessSpec(adbExecutable, args, Environment.CurrentDirectory), output, cancellationToken);
    }
}
