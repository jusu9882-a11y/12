using System.Collections.Concurrent;
using System.Text.Json.Nodes;
using _12.Core.Projects;

namespace _12.Core.LanguageServer;

/// <summary>Owns one configured language-server process per language for a project.</summary>
public sealed class LanguageServerManager : IAsyncDisposable
{
    private readonly string _root;
    private readonly IReadOnlyDictionary<string, LanguageServerConfiguration> _configurations;
    private readonly Dictionary<string, LanguageServerClient> _clients = new(StringComparer.OrdinalIgnoreCase);
    private readonly Dictionary<string, (LanguageServerClient Client, string LanguageId, int Version)> _documents = new(StringComparer.Ordinal);
    private readonly SemaphoreSlim _gate = new(1, 1);
    private bool _disposed;

    public event Action<string, JsonNode?>? NotificationReceived;
    public event Action<string, string>? ServerOutput;
    public event Action<string, Exception>? ServerError;

    public LanguageServerManager(string projectRoot, IReadOnlyDictionary<string, LanguageServerConfiguration> configurations)
    {
        _root = Path.GetFullPath(projectRoot);
        _configurations = configurations;
    }

    public async Task<bool> OpenDocumentAsync(string filePath, string text, CancellationToken cancellationToken = default)
    {
        var languageId = GetLanguageId(filePath);
        if (languageId is null || !_configurations.TryGetValue(languageId, out var configuration) ||
            string.IsNullOrWhiteSpace(configuration.Command))
            return false;

        var path = Path.GetFullPath(filePath);
        var uri = new Uri(path).AbsoluteUri;
        await _gate.WaitAsync(cancellationToken).ConfigureAwait(false);
        try
        {
            if (_disposed) throw new ObjectDisposedException(GetType().FullName);
            if (_documents.ContainsKey(uri)) return true;
            if (_clients.TryGetValue(languageId, out var existing) && !existing.IsRunning)
            {
                await existing.DisposeAsync().ConfigureAwait(false);
                _clients.Remove(languageId);
            }
            if (!_clients.TryGetValue(languageId, out var client))
            {
                client = LanguageServerClient.Start(configuration.Command, configuration.Arguments, _root, configuration.Environment);
                client.NotificationReceived += (_, message) => NotificationReceived?.Invoke(languageId, JsonNode.Parse(message.GetRawText()));
                client.StandardErrorReceived += line => ServerOutput?.Invoke(languageId, line);
                client.TransportError += (_, error) => ServerError?.Invoke(languageId, error);
                _clients[languageId] = client;
                try
                {
                    var rootUri = new Uri(_root.TrimEnd(Path.DirectorySeparatorChar) + Path.DirectorySeparatorChar).AbsoluteUri;
                    await client.SendRequestAsync("initialize", new JsonObject
                    {
                        ["processId"] = Environment.ProcessId,
                        ["rootUri"] = rootUri,
                        ["capabilities"] = new JsonObject(),
                        ["workspaceFolders"] = new JsonArray(new JsonObject { ["uri"] = rootUri, ["name"] = Path.GetFileName(_root) })
                    }, cancellationToken).ConfigureAwait(false);
                    await client.NotifyAsync("initialized", new JsonObject(), cancellationToken).ConfigureAwait(false);
                }
                catch
                {
                    _clients.Remove(languageId);
                    await client.DisposeAsync().ConfigureAwait(false);
                    throw;
                }
            }

            await client.OpenDocumentAsync(uri, languageId, 1, text, cancellationToken).ConfigureAwait(false);
            _documents[uri] = (client, languageId, 1);
            return true;
        }
        finally { _gate.Release(); }
    }

    public async Task ChangeDocumentAsync(string filePath, string text, CancellationToken cancellationToken = default)
    {
        var uri = new Uri(Path.GetFullPath(filePath)).AbsoluteUri;
        await _gate.WaitAsync(cancellationToken).ConfigureAwait(false);
        try
        {
            if (!_documents.TryGetValue(uri, out var document)) return;
            var version = checked(document.Version + 1);
            await document.Client.ChangeDocumentAsync(uri, version, text, cancellationToken).ConfigureAwait(false);
            _documents[uri] = (document.Client, document.LanguageId, version);
        }
        finally { _gate.Release(); }
    }

    public async Task CloseDocumentAsync(string filePath, CancellationToken cancellationToken = default)
    {
        var uri = new Uri(Path.GetFullPath(filePath)).AbsoluteUri;
        await _gate.WaitAsync(cancellationToken).ConfigureAwait(false);
        try
        {
            if (!_documents.Remove(uri, out var document)) return;
            if (document.Client.IsRunning)
                await document.Client.CloseDocumentAsync(uri, cancellationToken).ConfigureAwait(false);
        }
        finally { _gate.Release(); }
    }

    public async Task<System.Text.Json.JsonElement?> RequestDocumentAsync(string filePath, string method, int line, int character, CancellationToken cancellationToken = default)
    {
        var uri = new Uri(Path.GetFullPath(filePath)).AbsoluteUri;
        await _gate.WaitAsync(cancellationToken).ConfigureAwait(false);
        try
        {
            if (!_documents.TryGetValue(uri, out var document) || !document.Client.IsRunning)
                return null;
            var parameters = new JsonObject
            {
                ["textDocument"] = new JsonObject { ["uri"] = uri },
                ["position"] = new JsonObject { ["line"] = Math.Max(0, line), ["character"] = Math.Max(0, character) }
            };
            return await document.Client.SendRequestAsync(method, parameters, cancellationToken).ConfigureAwait(false);
        }
        finally { _gate.Release(); }
    }

    public async Task<System.Text.Json.JsonElement?> FormatDocumentAsync(string filePath, int tabSize = 4, bool insertSpaces = true, CancellationToken cancellationToken = default)
    {
        var uri = new Uri(Path.GetFullPath(filePath)).AbsoluteUri;
        await _gate.WaitAsync(cancellationToken).ConfigureAwait(false);
        try
        {
            if (!_documents.TryGetValue(uri, out var document) || !document.Client.IsRunning)
                return null;
            var parameters = new JsonObject
            {
                ["textDocument"] = new JsonObject { ["uri"] = uri },
                ["options"] = new JsonObject
                {
                    ["tabSize"] = Math.Clamp(tabSize, 1, 16),
                    ["insertSpaces"] = insertSpaces
                }
            };
            return await document.Client.SendRequestAsync("textDocument/formatting", parameters, cancellationToken).ConfigureAwait(false);
        }
        finally { _gate.Release(); }
    }

    private static string? GetLanguageId(string path) => Path.GetExtension(path).ToLowerInvariant() switch
    {
        ".cs" => "csharp", ".cpp" or ".cc" or ".cxx" or ".h" or ".hpp" => "cpp",
        ".c" => "c", ".java" => "java", ".kt" or ".kts" => "kotlin",
        ".json" => "json", ".xml" or ".axaml" => "xml", ".js" or ".jsx" => "javascript",
        ".ts" or ".tsx" => "typescript", ".py" => "python", ".rs" => "rust",
        _ => null
    };

    public async ValueTask DisposeAsync()
    {
        await _gate.WaitAsync().ConfigureAwait(false);
        try
        {
            if (_disposed) return;
            _disposed = true;
            _documents.Clear();
            foreach (var client in _clients.Values)
                await client.DisposeAsync().ConfigureAwait(false);
            _clients.Clear();
        }
        finally
        {
            _gate.Release();
        }
    }
}
