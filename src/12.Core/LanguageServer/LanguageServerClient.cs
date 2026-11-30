using System.Collections.Concurrent;
using System.Diagnostics;
using System.Text;
using System.Text.Json;
using System.Text.Json.Nodes;

namespace _12.Core.LanguageServer;

/// <summary>
/// JSON-RPC 2.0 client for language servers that communicate over stdio using
/// the Language Server Protocol Content-Length framing.
/// </summary>
public sealed class LanguageServerClient : IAsyncDisposable
{
    private readonly Process _process;
    private readonly Stream _input;
    private readonly Stream _output;
    private readonly SemaphoreSlim _writeLock = new(1, 1);
    private readonly ConcurrentDictionary<long, TaskCompletionSource<JsonElement?>> _pending = new();
    private readonly CancellationTokenSource _lifetime = new();
    private readonly Task _readerTask;
    private readonly Task _stderrTask;
    private long _nextId;
    private bool _disposed;

    public event EventHandler<JsonElement>? NotificationReceived;
    public event EventHandler<Exception>? TransportError;
    public event Action<string>? StandardErrorReceived;

    public bool IsRunning => !_disposed && !_process.HasExited;

    private LanguageServerClient(Process process)
    {
        _process = process;
        _input = process.StandardInput.BaseStream;
        _output = process.StandardOutput.BaseStream;
        _readerTask = Task.Run(ReadMessagesAsync);
        _stderrTask = Task.Run(ReadStandardErrorAsync);
    }

    public static LanguageServerClient Start(string executable, IEnumerable<string>? arguments = null, string? workingDirectory = null, IReadOnlyDictionary<string, string>? environment = null)
    {
        if (string.IsNullOrWhiteSpace(executable)) throw new ArgumentException("Value cannot be null or whitespace.", nameof(executable));
        var start = new ProcessStartInfo
        {
            FileName = executable,
            WorkingDirectory = string.IsNullOrWhiteSpace(workingDirectory) ? Environment.CurrentDirectory : workingDirectory,
            UseShellExecute = false,
            RedirectStandardInput = true,
            RedirectStandardOutput = true,
            RedirectStandardError = true,
            CreateNoWindow = true
        };
        if (arguments is not null)
            foreach (var argument in arguments) start.ArgumentList.Add(argument);
        if (environment is not null)
            foreach (var pair in environment) start.Environment[pair.Key] = pair.Value;

        var process = new Process { StartInfo = start, EnableRaisingEvents = true };
        if (!process.Start())
        {
            process.Dispose();
            throw new InvalidOperationException($"Could not start language server '{executable}'.");
        }
        return new LanguageServerClient(process);
    }

    public async Task<JsonElement?> SendRequestAsync(string method, JsonNode? parameters = null, CancellationToken cancellationToken = default)
    {
        if (_disposed) throw new ObjectDisposedException(GetType().FullName);
        if (string.IsNullOrWhiteSpace(method)) throw new ArgumentException("Value cannot be null or whitespace.", nameof(method));
        var id = Interlocked.Increment(ref _nextId);
        var completion = new TaskCompletionSource<JsonElement?>(TaskCreationOptions.RunContinuationsAsynchronously);
        if (!_pending.TryAdd(id, completion)) throw new InvalidOperationException("Duplicate JSON-RPC request id.");
        using var registration = cancellationToken.Register(() => completion.TrySetCanceled(cancellationToken));
        try
        {
            var message = new JsonObject { ["jsonrpc"] = "2.0", ["id"] = id, ["method"] = method, ["params"] = CloneNode(parameters) };
            await WriteMessageAsync(message, cancellationToken).ConfigureAwait(false);
            return await completion.Task.ConfigureAwait(false);
        }
        finally { _pending.TryRemove(id, out _); }
    }

    public Task NotifyAsync(string method, JsonNode? parameters = null, CancellationToken cancellationToken = default)
    {
        if (_disposed) throw new ObjectDisposedException(GetType().FullName);
        if (string.IsNullOrWhiteSpace(method)) throw new ArgumentException("Value cannot be null or whitespace.", nameof(method));
        var message = new JsonObject { ["jsonrpc"] = "2.0", ["method"] = method, ["params"] = CloneNode(parameters) };
        return WriteMessageAsync(message, cancellationToken);
    }

    public Task OpenDocumentAsync(string uri, string languageId, int version, string text, CancellationToken cancellationToken = default)
    {
        if (string.IsNullOrWhiteSpace(uri)) throw new ArgumentException("Value cannot be null or whitespace.", nameof(uri));
        if (string.IsNullOrWhiteSpace(languageId)) throw new ArgumentException("Value cannot be null or whitespace.", nameof(languageId));
        return NotifyAsync("textDocument/didOpen", new JsonObject
        {
            ["textDocument"] = new JsonObject { ["uri"] = uri, ["languageId"] = languageId, ["version"] = version, ["text"] = text }
        }, cancellationToken);
    }

    public Task ChangeDocumentAsync(string uri, int version, string text, CancellationToken cancellationToken = default)
    {
        if (string.IsNullOrWhiteSpace(uri)) throw new ArgumentException("Value cannot be null or whitespace.", nameof(uri));
        return NotifyAsync("textDocument/didChange", new JsonObject
        {
            ["textDocument"] = new JsonObject { ["uri"] = uri, ["version"] = version },
            ["contentChanges"] = new JsonArray(new JsonObject { ["text"] = text })
        }, cancellationToken);
    }

    public Task CloseDocumentAsync(string uri, CancellationToken cancellationToken = default)
    {
        if (string.IsNullOrWhiteSpace(uri)) throw new ArgumentException("Value cannot be null or whitespace.", nameof(uri));
        return NotifyAsync("textDocument/didClose", new JsonObject
        {
            ["textDocument"] = new JsonObject { ["uri"] = uri }
        }, cancellationToken);
    }

    private static JsonNode? CloneNode(JsonNode? node) => node is null ? null : JsonNode.Parse(node.ToJsonString());

    private async Task WriteMessageAsync(JsonObject message, CancellationToken cancellationToken)
    {
        var bytes = Encoding.UTF8.GetBytes(message.ToJsonString());
        var header = Encoding.ASCII.GetBytes($"Content-Length: {bytes.Length}\r\n\r\n");
        await _writeLock.WaitAsync(cancellationToken).ConfigureAwait(false);
        try
        {
            await _input.WriteAsync(header, cancellationToken).ConfigureAwait(false);
            await _input.WriteAsync(bytes, cancellationToken).ConfigureAwait(false);
            await _input.FlushAsync(cancellationToken).ConfigureAwait(false);
        }
        finally { _writeLock.Release(); }
    }

    private async Task ReadMessagesAsync()
    {
        try
        {
            while (!_lifetime.IsCancellationRequested)
            {
                var headers = await ReadHeadersAsync(_output, _lifetime.Token).ConfigureAwait(false);
                if (headers is null) break;
                if (!headers.TryGetValue("Content-Length", out var lengthText) ||
                    !int.TryParse(lengthText, out var length) || length < 0 || length > 64 * 1024 * 1024)
                    throw new InvalidDataException("Language server sent an invalid Content-Length header.");

                var payload = new byte[length];
                await ReadExactlyAsync(_output, payload, _lifetime.Token).ConfigureAwait(false);
                using var document = JsonDocument.Parse(payload);
                var root = document.RootElement;
                if (root.TryGetProperty("id", out var idElement) && idElement.TryGetInt64(out var id) &&
                    _pending.TryGetValue(id, out var pending))
                {
                    if (root.TryGetProperty("error", out var error))
                        pending.TrySetException(new InvalidOperationException($"Language server request failed: {error.GetRawText()}"));
                    else
                        pending.TrySetResult(root.TryGetProperty("result", out var result) ? result.Clone() : (JsonElement?)null);
                }
                else if (root.TryGetProperty("method", out _))
                    NotificationReceived?.Invoke(this, root.Clone());
            }
        }
        catch (OperationCanceledException) when (_lifetime.IsCancellationRequested) { }
        catch (EndOfStreamException) when (_lifetime.IsCancellationRequested) { }
        catch (Exception ex)
        {
            foreach (var pending in _pending.Values) pending.TrySetException(ex);
            TransportError?.Invoke(this, ex);
        }
        finally
        {
            var error = new EndOfStreamException("Language server output stream closed.");
            foreach (var pending in _pending.Values) pending.TrySetException(error);
        }
    }

    private async Task ReadStandardErrorAsync()
    {
        try
        {
            while (!_lifetime.IsCancellationRequested)
            {
                var line = await _process.StandardError.ReadLineAsync().WaitAsync(_lifetime.Token).ConfigureAwait(false);
                if (line is null) break;
                StandardErrorReceived?.Invoke(line);
            }
        }
        catch (OperationCanceledException) when (_lifetime.IsCancellationRequested) { }
        catch (ObjectDisposedException) when (_lifetime.IsCancellationRequested) { }
    }

    private static async Task<Dictionary<string, string>?> ReadHeadersAsync(Stream stream, CancellationToken cancellationToken)
    {
        var headers = new Dictionary<string, string>(StringComparer.OrdinalIgnoreCase);
        var line = new List<byte>();
        while (true)
        {
            var one = new byte[1];
            var read = await stream.ReadAsync(one, cancellationToken).ConfigureAwait(false);
            if (read == 0)
            {
                if (line.Count == 0 && headers.Count == 0) return null;
                throw new EndOfStreamException("Language server closed in the middle of an LSP header.");
            }
            var value = one[0];
            if (value == (byte)'\n')
            {
                if (line.Count > 0 && line[^1] == (byte)'\r') line.RemoveAt(line.Count - 1);
                var text = Encoding.ASCII.GetString(line.ToArray());
                line.Clear();
                if (text.Length == 0) return headers;
                var separator = text.IndexOf(':');
                if (separator <= 0) throw new InvalidDataException("Malformed language server header.");
                headers[text[..separator].Trim()] = text[(separator + 1)..].Trim();
            }
            else
            {
                line.Add(value);
                if (line.Count > 8192) throw new InvalidDataException("Language server header is too large.");
            }
        }
    }

    private static async Task ReadExactlyAsync(Stream stream, Memory<byte> buffer, CancellationToken cancellationToken)
    {
        var offset = 0;
        while (offset < buffer.Length)
        {
            var read = await stream.ReadAsync(buffer[offset..], cancellationToken).ConfigureAwait(false);
            if (read == 0) throw new EndOfStreamException("Language server closed during a message.");
            offset += read;
        }
    }

    public async ValueTask DisposeAsync()
    {
        if (_disposed) return;
        _disposed = true;
        _lifetime.Cancel();
        try
        {
            if (!_process.HasExited)
            {
                _process.StandardInput.Close();
                using var timeout = new CancellationTokenSource(TimeSpan.FromSeconds(2));
                try { await _process.WaitForExitAsync(timeout.Token).ConfigureAwait(false); }
                catch (OperationCanceledException)
                {
                    _process.Kill(entireProcessTree: true);
                    await _process.WaitForExitAsync().ConfigureAwait(false);
                }
            }
        }
        catch (InvalidOperationException) { }
        try { await Task.WhenAll(_readerTask, _stderrTask).ConfigureAwait(false); }
        catch (OperationCanceledException) { }
        foreach (var pending in _pending.Values) pending.TrySetCanceled();
        _process.Dispose();
        _writeLock.Dispose();
        _lifetime.Dispose();
    }
}
