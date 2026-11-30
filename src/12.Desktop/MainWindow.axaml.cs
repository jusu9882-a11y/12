using Avalonia.Controls;
using Avalonia.Media;
using AvaloniaEdit;
using AvaloniaEdit.CodeCompletion;
using AvaloniaEdit.Document;
using AvaloniaEdit.Editing;
using AvaloniaEdit.TextMate;
using TextMateSharp.Grammars;
using System.Text.Json;
using Avalonia.Interactivity;
using Avalonia.Input;
using Avalonia.Threading;
using _12.Core.Terminal;
using _12.Core.LanguageServer;
using Avalonia.Platform.Storage;
using _12.Core.Adapters;
using _12.Core.Processes;
using _12.Core.Projects;
using _12.Core.Workspace;
using _12.Core.Git;
using _12.Core.Build;
using _12.Adapters.Android;
using _12.Adapters.Unreal;
using _12.Adapters.Unity;

namespace _12.Desktop;

public sealed partial class MainWindow : Window
{
    private ProjectContext? _activeProject;
    private WorkspaceFileService? _workspaceFiles;
    private CancellationTokenSource? _buildCancellation;
    private string _currentDirectory = ".";
    private string? _openedFile;
    private readonly Dictionary<string, EditorDocument> _documents = new(StringComparer.Ordinal);
    private EditorDocument? _activeDocument;
    private bool _loadingEditor;
    private readonly RegistryOptions _registryOptions = new(ThemeName.DarkPlus);
    private AvaloniaEdit.TextMate.TextMate.Installation? _textMateInstallation;
    private CompletionWindow? _completionWindow;

    private sealed class EditorDocument
    {
        public string Path { get; init; } = string.Empty;
        public string Text { get; set; } = string.Empty;
        public bool IsDirty { get; set; }
    }
    private readonly TerminalSession _terminal = new();
    private LanguageServerManager? _languageServers;
    private GitRepositoryService? _gitRepository;
    private string? _selectedGitPath;
    private readonly AndroidLogcatService _logcatService = new(new ProcessRunner());
    private CancellationTokenSource? _logcatCancellation;
    private Task? _logcatTask;
    private DeviceInfo? _selectedAndroidDevice;
    private string? _lastBuildArtifactPath;
    private IReadOnlyList<BuildArtifact> _buildArtifacts = [];
    private BuildResult? _lastBuildResult;
    private string? _lastBuildProfile;
    private readonly BuildHistoryService _buildHistoryService = new();
    private IReadOnlyList<BuildHistoryEntry> _buildHistory = [];

    public MainWindow()
{
    InitializeComponent();

    // AvaloniaEdit's custom control is not reliably assigned through the
    // generated name field in every publish mode. Resolve it from the loaded
    // window namescope before wiring editor events.
    EditorText = this.FindControl<TextEditor>("EditorText")
        ?? throw new InvalidOperationException("The editor control 'EditorText' was not found in MainWindow.axaml.");
    FindText = this.FindControl<TextBox>("FindText")
        ?? throw new InvalidOperationException("The find input 'FindText' was not found in MainWindow.axaml.");
    ReplaceText = this.FindControl<TextBox>("ReplaceText")
        ?? throw new InvalidOperationException("The replace input 'ReplaceText' was not found in MainWindow.axaml.");

    EditorText.TextChanged += EditorText_TextChanged;
    EditorText.KeyDown += EditorText_KeyDown;
    FindText.KeyDown += FindText_KeyDown;
    ReplaceText.KeyDown += ReplaceText_KeyDown;
    EditorText.Options.HighlightCurrentLine = true;
    EditorText.Options.EnableTextDragDrop = true;
    _textMateInstallation = EditorText.InstallTextMate(_registryOptions);
    _terminal.OutputReceived += (stream, line) => Dispatcher.UIThread.Post(() =>
        TerminalOutputText.Text += $"[{stream}] {line}{Environment.NewLine}");
    Closed += async (_, _) =>
    {
        _completionWindow?.Close();
        _textMateInstallation?.Dispose();
        await StopLogcatAsync();
        if (_languageServers is not null) await _languageServers.DisposeAsync();
        await _terminal.DisposeAsync();
    };
}

    private async void OpenProject_Click(object? sender, RoutedEventArgs e)
    {
        if (_documents.Values.Any(document => document.IsDirty))
        {
            StatusText.Text = "Open project blocked · save or close all modified files first.";
            return;
        }
        var folders = await StorageProvider.OpenFolderPickerAsync(new FolderPickerOpenOptions { Title = "Open native project", AllowMultiple = false });
        if (folders.Count == 0) return;
        var path = folders[0].TryGetLocalPath();
        if (path is null) return;
        try
        {
            var discovered = ProjectDiscovery.Discover(path);
            var target = discovered.FirstOrDefault(p => string.Equals(Path.GetFullPath(p.RootPath), Path.GetFullPath(path), OperatingSystem.IsWindows() ? StringComparison.OrdinalIgnoreCase : StringComparison.Ordinal)) ?? discovered.FirstOrDefault();
            var projectRoot = target?.RootPath ?? path;
            var configPath = Path.Combine(projectRoot, "12.project.json");
            var detectedType = target?.Target switch { ProjectTarget.AndroidNative => "android-native", ProjectTarget.Unreal => "unreal", ProjectTarget.Unity => "unity", _ => "" };
            ProjectConfiguration configuration;
            string? recoveryBackupPath = null;
            if (File.Exists(configPath))
            {
                try
                {
                    configuration = ProjectConfiguration.Load(configPath);
                    var existingValidation = ProjectConfigurationValidator.Validate(configuration, configPath);
                    if (!existingValidation.IsValid)
                        throw new InvalidDataException(string.Join(Environment.NewLine, existingValidation.Errors.Select(issue => $"{issue.Code}: {issue.Message}")));
                }
                catch (Exception configError) when (configError is JsonException or InvalidDataException or NotSupportedException)
                {
                    if (string.IsNullOrWhiteSpace(detectedType))
                        throw new InvalidDataException("The existing 12.project.json is invalid and no supported project type could be detected. The original file was kept unchanged. " + configError.Message, configError);

                    var recoveryWindow = new ProjectConfigurationRecoveryWindow(configPath, configError.Message);
                    if (!await recoveryWindow.ShowDialog<bool>(this))
                    {
                        StatusText.Text = "Project opening cancelled · original 12.project.json was preserved.";
                        return;
                    }

                    configuration = new ProjectConfiguration
                    {
                        Project = new ProjectMetadata { Name = Path.GetFileName(projectRoot), Target = detectedType, Root = "." }
                    };
                    var recoveryValidation = ProjectConfigurationValidator.Validate(configuration, configPath);
                    if (!recoveryValidation.IsValid)
                        throw new InvalidDataException(string.Join(Environment.NewLine, recoveryValidation.Errors.Select(issue => $"{issue.Code}: {issue.Message}")));

                    recoveryBackupPath = await ProjectConfigurationRecovery.BackupAndReplaceWithDefaultsAsync(configPath, configuration);
                }
            }
            else
            {
                if (string.IsNullOrWhiteSpace(detectedType))
                    throw new InvalidDataException("No supported Android, Unreal, or Unity project was detected. No 12.project.json file was created.");
                configuration = new ProjectConfiguration { Project = new ProjectMetadata { Name = Path.GetFileName(projectRoot), Target = detectedType, Root = "." } };
                var initialValidation = ProjectConfigurationValidator.Validate(configuration, configPath);
                if (!initialValidation.IsValid)
                    throw new InvalidDataException(string.Join(Environment.NewLine, initialValidation.Errors.Select(issue => $"{issue.Code}: {issue.Message}")));
                await configuration.SaveAsync(configPath);
            }
            var validation = ProjectConfigurationValidator.Validate(configuration, configPath);
            if (!validation.IsValid)
                throw new InvalidDataException("The workspace configuration is invalid. The existing 12.project.json was left unchanged." + Environment.NewLine +
                    string.Join(Environment.NewLine, validation.Errors.Select(issue => $"{issue.Code}: {issue.Message}")));

            await StopLogcatAsync();
            _selectedAndroidDevice = null;
            _lastBuildArtifactPath = null;
            _buildArtifacts = [];
            _lastBuildResult = null;
            _lastBuildProfile = null;
            _buildHistory = [];
            BuildResultsButton.IsEnabled = false;
            CleanButton.IsEnabled = false;
            DeployButton.IsEnabled = false;
            SelectedDeviceText.Text = "No device selected";
            if (_languageServers is not null) await _languageServers.DisposeAsync();
            _languageServers = new LanguageServerManager(projectRoot, configuration.LanguageServers);
            _languageServers.ServerError += (language, error) => Dispatcher.UIThread.Post(() => StatusText.Text = $"{language} language server error · {error.Message}");
            _languageServers.ServerOutput += (language, line) => Dispatcher.UIThread.Post(() => StatusText.Text = $"[{language}] {line}");
            _languageServers.NotificationReceived += (language, notification) => Dispatcher.UIThread.Post(() =>
            {
                if (notification?["method"]?.GetValue<string>() == "textDocument/publishDiagnostics")
                    RenderDiagnostics(language, notification["params"]);
            });
            _activeProject = new ProjectContext(projectRoot, configuration);
            CleanButton.IsEnabled = CreateAdapter(configuration.Project.Target) is not null;
            try
            {
                _buildHistory = await _buildHistoryService.LoadAsync(projectRoot);
                if (_buildHistory.FirstOrDefault() is { } latest)
                {
                    _lastBuildResult = latest.Result;
                    _lastBuildProfile = latest.Profile;
                    _buildArtifacts = latest.Artifacts;
                    _lastBuildArtifactPath = latest.Artifacts.FirstOrDefault(item => item.Kind == BuildArtifactKind.AndroidApk)?.FullPath;
                    BuildResultsButton.IsEnabled = true;
                }
            }
            catch (Exception historyError)
            {
                _buildHistory = [];
                StatusText.Text = $"Workspace loaded; build history unavailable · {historyError.Message}";
            }
            PopulateBuildProfiles();
            _workspaceFiles = new WorkspaceFileService(projectRoot);
            _currentDirectory = ".";
            _documents.Clear();
            _activeDocument = null;
            _openedFile = null;
            EditorTabs.Children.Clear();
            WorkspaceNameText.Text = configuration.Project.Name;
            InspectorNameText.Text = configuration.Project.Name;
            InspectorDetailText.Text = $"Target: {configuration.Project.Target}\nRoot: {projectRoot}";
            StatusText.Text = $"Workspace loaded · {projectRoot}";
            BuildOutputText.Text = $"Opened {configuration.Project.Name}{Environment.NewLine}Target: {configuration.Project.Target}{Environment.NewLine}Root: {projectRoot}{Environment.NewLine}" +
                (recoveryBackupPath is null ? string.Empty : $"[recovery] Previous configuration backed up to: {recoveryBackupPath}{Environment.NewLine}");
            BuildButton.IsEnabled = !string.IsNullOrWhiteSpace(configuration.Project.Target) && configuration.BuildProfiles.Count > 0;
            await RefreshExplorerAsync();
            _gitRepository = new GitRepositoryService(projectRoot);
            await RefreshGitAsync();
            await _terminal.StopAsync();
            TerminalOutputText.Text = string.Empty;
            await _terminal.StartAsync(projectRoot);
            TerminalOutputText.Text += $"[system] Working directory: {projectRoot}{Environment.NewLine}";
            EditorTitleText.Text = "Select a source file from Explorer";
            _textMateInstallation?.SetGrammar(null);
            EditorText.Text = "Your project files will open here. 12 edits the original files in place.";
            EditorText.IsReadOnly = true;
            SaveButton.IsEnabled = false;
        }
        catch (Exception ex) { StatusText.Text = $"Project open failed · {ex.Message}"; }
    }

    private async Task RefreshExplorerAsync()
    {
        if (_workspaceFiles is null) return;
        ExplorerItems.Children.Clear();
        var relative = _workspaceFiles.GetRelativePath(Path.Combine(_workspaceFiles.Root, _currentDirectory));
        if (relative != ".")
        {
            var up = new Button { Content = "↑  ..", HorizontalContentAlignment = Avalonia.Layout.HorizontalAlignment.Left };
            up.Click += async (_, _) =>
            {
                _currentDirectory = Path.GetDirectoryName(_currentDirectory) ?? ".";
                if (string.IsNullOrWhiteSpace(_currentDirectory)) _currentDirectory = ".";
                await RefreshExplorerAsync();
            };
            ExplorerItems.Children.Add(up);
        }

        foreach (var entry in await _workspaceFiles.GetEntriesAsync(_currentDirectory))
        {
            var button = new Button
            {
                Content = (entry.IsDirectory ? "▸  " : "   ") + entry.Name,
                HorizontalContentAlignment = Avalonia.Layout.HorizontalAlignment.Left,
                Background = Avalonia.Media.Brushes.Transparent,
                Foreground = Avalonia.Media.Brush.Parse("#D7E0EF"),
                Padding = new Avalonia.Thickness(8, 5)
            };
            button.Click += async (_, _) =>
            {
                var childPath = Path.Combine(_currentDirectory, entry.Name);
                if (entry.IsDirectory)
                {
                    _currentDirectory = childPath;
                    await RefreshExplorerAsync();
                }
                else await OpenFileAsync(childPath);
            };
            ExplorerItems.Children.Add(button);
        }
    }

    private async Task OpenFileAsync(string relativePath)
    {
        if (_workspaceFiles is null) return;
        try
        {
            if (!_documents.TryGetValue(relativePath, out var document))
            {
                var info = new FileInfo(Path.Combine(_workspaceFiles.Root, relativePath));
                if (info.Length > 2 * 1024 * 1024)
                {
                    StatusText.Text = "File not opened · files larger than 2 MiB are excluded from the text editor.";
                    return;
                }
                document = new EditorDocument { Path = relativePath, Text = await _workspaceFiles.ReadTextAsync(relativePath) };
                _documents.Add(relativePath, document);
            }
            ActivateDocument(document);
            if (_languageServers is not null)
                await _languageServers.OpenDocumentAsync(Path.Combine(_workspaceFiles.Root, relativePath), document.Text);
        }
        catch (Exception ex) { StatusText.Text = $"Could not open file · {ex.Message}"; }
    }

    private void ActivateDocument(EditorDocument document)
    {
        if (_activeDocument is not null && !_loadingEditor)
            _activeDocument.Text = EditorText.Text ?? string.Empty;

        _activeDocument = document;
        _openedFile = document.Path;
        _loadingEditor = true;
        EditorText.Text = document.Text;
        EditorText.IsReadOnly = false;
        ApplyEditorGrammar(document.Path);
        _loadingEditor = false;
        EditorTitleText.Text = document.Path + (document.IsDirty ? "  •  Modified" : string.Empty);
        SaveButton.IsEnabled = true;
        RenderEditorTabs();
        StatusText.Text = $"Opened · {document.Path}";
    }

    private async void EditorText_TextChanged(object? sender, EventArgs e)
    {
        if (_loadingEditor || _activeDocument is null) return;
        _activeDocument.Text = EditorText.Text ?? string.Empty;
        _activeDocument.IsDirty = true;
        if (_workspaceFiles is not null && _languageServers is not null)
        {
            try { await _languageServers.ChangeDocumentAsync(Path.Combine(_workspaceFiles.Root, _activeDocument.Path), _activeDocument.Text); }
            catch (Exception ex) { StatusText.Text = $"Language server update failed · {ex.Message}"; }
        }
        EditorTitleText.Text = _activeDocument.Path + "  •  Modified";
        StatusText.Text = $"Unsaved changes · {_activeDocument.Path}";
        RenderEditorTabs();
    }

    private void RenderDiagnostics(string language, System.Text.Json.Nodes.JsonNode? parameters)
    {
        DiagnosticsItems.Children.Clear();
        var diagnostics = parameters?["diagnostics"]?.AsArray();
        var uriText = parameters?["uri"]?.GetValue<string>();
        if (diagnostics is null || string.IsNullOrWhiteSpace(uriText) || !Uri.TryCreate(uriText, UriKind.Absolute, out var uri) || !uri.IsFile)
        {
            DiagnosticsStatusText.Text = "The language server sent an invalid diagnostics notification.";
            return;
        }
        var count = diagnostics.Count;
        DiagnosticsStatusText.Text = $"{language} · {count} diagnostic(s)";
        var path = uri.LocalPath;
        foreach (var diagnostic in diagnostics)
        {
            if (diagnostic is null) continue;
            var message = diagnostic["message"]?.GetValue<string>() ?? "Diagnostic";
            var severity = diagnostic["severity"]?.GetValue<int>() switch
            {
                1 => "Error", 2 => "Warning", 3 => "Information", 4 => "Hint", _ => "Diagnostic"
            };
            var line = diagnostic["range"]?["start"]?["line"]?.GetValue<int>() ?? 0;
            var button = new Button
            {
                Content = $"{severity} · L{line + 1} · {message}",
                HorizontalContentAlignment = Avalonia.Layout.HorizontalAlignment.Left,
                Background = Avalonia.Media.Brush.Parse("#202A39"),
                Foreground = Avalonia.Media.Brush.Parse("#D7E0EF"),
                Padding = new Avalonia.Thickness(7, 5),
                HorizontalAlignment = Avalonia.Layout.HorizontalAlignment.Stretch
            };
            button.Click += async (_, _) => await NavigateToDiagnosticAsync(path, line);
            DiagnosticsItems.Children.Add(button);
        }
    }

    private async Task NavigateToDiagnosticAsync(string path, int line)
    {
        if (_workspaceFiles is null) return;
        try
        {
            var fullPath = Path.GetFullPath(path);
            var root = Path.GetFullPath(_workspaceFiles.Root) + Path.DirectorySeparatorChar;
            if (!fullPath.StartsWith(root, OperatingSystem.IsWindows() ? StringComparison.OrdinalIgnoreCase : StringComparison.Ordinal) || !File.Exists(fullPath))
            {
                StatusText.Text = "Diagnostic source is outside the workspace or unavailable.";
                return;
            }
            await OpenFileAsync(Path.GetRelativePath(_workspaceFiles.Root, fullPath));
            var lines = (EditorText.Text ?? string.Empty).Split('\n');
            var offset = 0;
            for (var i = 0; i < Math.Min(Math.Max(line, 0), lines.Length); i++) offset += lines[i].Length + 1;
            EditorText.CaretOffset = Math.Clamp(offset, 0, (EditorText.Text ?? string.Empty).Length);
            EditorText.Focus();
            StatusText.Text = $"Diagnostic location · {Path.GetFileName(fullPath)}:{line + 1}";
        }
        catch (Exception ex) { StatusText.Text = $"Could not navigate to diagnostic · {ex.Message}"; }
    }

    private async void EditorText_KeyDown(object? sender, KeyEventArgs e)
    {
        var control = e.KeyModifiers.HasFlag(KeyModifiers.Control);
        if (control && e.Key == Key.S)
        {
            e.Handled = true;
            SaveFile_Click(sender, new RoutedEventArgs());
            return;
        }
        if (control && e.Key == Key.F)
        {
            e.Handled = true;
            FindText.Focus();
            return;
        }
        if (control && e.Key == Key.H)
        {
            e.Handled = true;
            FindText.Focus();
            return;
        }
        if (e.Key == Key.Escape && _completionWindow is not null)
        {
            e.Handled = true;
            _completionWindow.Close();
            return;
        }
        if (_activeDocument is null || _languageServers is null || _workspaceFiles is null) return;
        if (e.Key == Key.Space && control)
        {
            e.Handled = true;
            await RequestCompletionsAsync();
        }
        else if (e.Key == Key.F12)
        {
            e.Handled = true;
            await GoToDefinitionAsync();
        }
        else if (e.Key == Key.F1)
        {
            e.Handled = true;
            await ShowHoverAsync();
        }
    }

    private void FindText_KeyDown(object? sender, KeyEventArgs e)
    {
        if (e.Key != Key.Enter) return;
        e.Handled = true;
        FindNext_Click(sender, new RoutedEventArgs());
    }

    private async void ReplaceText_KeyDown(object? sender, KeyEventArgs e)
    {
        if (e.Key != Key.Enter) return;
        e.Handled = true;
        await ReplaceAllAsync();
    }

    private (int Line, int Character) GetEditorPosition()
    {
        var text = EditorText.Text ?? string.Empty;
        var caret = Math.Clamp(EditorText.CaretOffset, 0, text.Length);
        var before = text.AsSpan(0, caret);
        var line = 0;
        var lastNewLine = -1;
        for (var i = 0; i < before.Length; i++)
            if (before[i] == '\n') { line++; lastNewLine = i; }
        return (line, caret - lastNewLine - 1);
    }

    private async Task RequestCompletionsAsync()
    {
        if (_activeDocument is null || _workspaceFiles is null || _languageServers is null) return;
        try
        {
            var position = GetEditorPosition();
            var result = await _languageServers.RequestDocumentAsync(
                Path.Combine(_workspaceFiles.Root, _activeDocument.Path),
                "textDocument/completion", position.Line, position.Character);
            if (result is not { } value || value.ValueKind == JsonValueKind.Null)
            {
                StatusText.Text = "No completion response from the configured language server.";
                return;
            }

            var items = value.ValueKind == JsonValueKind.Array ? value :
                value.TryGetProperty("items", out var list) ? list : default;
            if (items.ValueKind != JsonValueKind.Array || items.GetArrayLength() == 0)
            {
                StatusText.Text = "No code completions at this position.";
                return;
            }

            _completionWindow?.Close();
            var window = new CompletionWindow(EditorText.TextArea);
            _completionWindow = window;
            window.Closed += (_, _) => { if (ReferenceEquals(_completionWindow, window)) _completionWindow = null; };

            var source = EditorText.Text ?? string.Empty;
            var caret = Math.Clamp(EditorText.CaretOffset, 0, source.Length);
            var wordStart = caret;
            while (wordStart > 0 && (char.IsLetterOrDigit(source[wordStart - 1]) || source[wordStart - 1] == '_'))
                wordStart--;

            var count = 0;
            foreach (var item in items.EnumerateArray().Take(50))
            {
                var label = item.TryGetProperty("label", out var labelNode) ? labelNode.GetString() : null;
                var insertion = item.TryGetProperty("insertText", out var insertNode) ? insertNode.GetString() : label;
                var description = item.TryGetProperty("detail", out var detailNode) ? detailNode.GetString() : string.Empty;
                if (item.TryGetProperty("textEdit", out var edit) && edit.TryGetProperty("newText", out var newText))
                {
                    insertion = newText.GetString() ?? insertion;
                    if (edit.TryGetProperty("range", out var range) &&
                        range.TryGetProperty("start", out var rangeStart) &&
                        range.TryGetProperty("end", out var rangeEnd))
                    {
                        wordStart = GetOffsetForPosition(source, rangeStart.GetProperty("line").GetInt32(), rangeStart.GetProperty("character").GetInt32());
                        caret = GetOffsetForPosition(source, rangeEnd.GetProperty("line").GetInt32(), rangeEnd.GetProperty("character").GetInt32());
                    }
                }
                if (string.IsNullOrWhiteSpace(insertion)) continue;
                window.CompletionList.CompletionData.Add(new LspCompletionData(label ?? insertion, insertion, description ?? string.Empty));
                count++;
            }

            if (count == 0)
            {
                window.Close();
                StatusText.Text = "No usable completion items.";
                return;
            }

            window.StartOffset = Math.Clamp(wordStart, 0, source.Length);
            window.EndOffset = Math.Clamp(caret, window.StartOffset, source.Length);
            window.Show();
            StatusText.Text = $"Code completion · {count} suggestions · type to filter, Enter or Tab to accept.";
        }
        catch (Exception ex) { StatusText.Text = $"Completion request failed · {ex.Message}"; }
    }

    private sealed class LspCompletionData(string label, string insertion, string description) : ICompletionData
    {
        public IImage Image => null!;
        public string Text { get; } = label;
        public object Content => Text;
        public object Description => description;
        public double Priority => 0;

        public void Complete(TextArea textArea, ISegment completionSegment, EventArgs insertionRequestEventArgs)
            => textArea.Document.Replace(completionSegment, insertion);
    }

    private void ApplyEditorGrammar(string filePath)
    {
        if (_textMateInstallation is null) return;
        try
        {
            var language = _registryOptions.GetLanguageByExtension(Path.GetExtension(filePath));
            _textMateInstallation.SetGrammar(_registryOptions.GetScopeByLanguageId(language.Id));
        }
        catch
        {
            _textMateInstallation.SetGrammar(null);
        }
    }

    private async Task ShowHoverAsync()
    {
        if (_activeDocument is null || _workspaceFiles is null || _languageServers is null) return;
        try
        {
            var position = GetEditorPosition();
            var result = await _languageServers.RequestDocumentAsync(
                Path.Combine(_workspaceFiles.Root, _activeDocument.Path),
                "textDocument/hover", position.Line, position.Character);
            if (result is not { } value || value.ValueKind == JsonValueKind.Null ||
                !value.TryGetProperty("contents", out var contents))
            {
                StatusText.Text = "No hover information at this position.";
                return;
            }
            var summary = contents.ValueKind == JsonValueKind.String ? contents.GetString() :
                contents.ValueKind == JsonValueKind.Object && contents.TryGetProperty("value", out var valueNode) ? valueNode.GetString() :
                contents.ValueKind == JsonValueKind.Array ? string.Join(" ", contents.EnumerateArray().Select(x => x.ValueKind == JsonValueKind.String ? x.GetString() : x.ToString())) : contents.ToString();
            StatusText.Text = string.IsNullOrWhiteSpace(summary) ? "No hover information." : "Hover · " + summary.Replace("\r", " ").Replace("\n", " ");
        }
        catch (Exception ex) { StatusText.Text = $"Hover request failed · {ex.Message}"; }
    }

    private async Task GoToDefinitionAsync()
    {
        if (_activeDocument is null || _workspaceFiles is null || _languageServers is null) return;
        try
        {
            var position = GetEditorPosition();
            var result = await _languageServers.RequestDocumentAsync(
                Path.Combine(_workspaceFiles.Root, _activeDocument.Path),
                "textDocument/definition", position.Line, position.Character);
            if (result is not { } value || value.ValueKind == JsonValueKind.Null)
            {
                StatusText.Text = "No definition found.";
                return;
            }
            var location = value.ValueKind == JsonValueKind.Array
                ? (value.GetArrayLength() > 0 ? value[0] : default)
                : value;
            if (location.ValueKind != JsonValueKind.Object || !location.TryGetProperty("uri", out var uriNode) ||
                !Uri.TryCreate(uriNode.GetString(), UriKind.Absolute, out var uri) || !uri.IsFile)
            {
                StatusText.Text = "The language server returned an unsupported definition location.";
                return;
            }
            var targetPath = Path.GetFullPath(uri.LocalPath);
            var root = Path.GetFullPath(_workspaceFiles.Root) + Path.DirectorySeparatorChar;
            if (!targetPath.StartsWith(root, OperatingSystem.IsWindows() ? StringComparison.OrdinalIgnoreCase : StringComparison.Ordinal) &&
                !string.Equals(targetPath, Path.GetFullPath(_workspaceFiles.Root), OperatingSystem.IsWindows() ? StringComparison.OrdinalIgnoreCase : StringComparison.Ordinal))
            {
                StatusText.Text = "Definition is outside this workspace; navigation was blocked.";
                return;
            }
            if (!File.Exists(targetPath)) { StatusText.Text = "Definition file is not available on disk."; return; }
            var relative = Path.GetRelativePath(_workspaceFiles.Root, targetPath);
            await OpenFileAsync(relative);
            if (location.TryGetProperty("range", out var range) && range.TryGetProperty("start", out var start))
            {
                var line = start.TryGetProperty("line", out var lineNode) ? lineNode.GetInt32() : 0;
                var character = start.TryGetProperty("character", out var characterNode) ? characterNode.GetInt32() : 0;
                var lines = (EditorText.Text ?? string.Empty).Split('\n');
                var offset = 0;
                for (var i = 0; i < Math.Min(line, lines.Length); i++) offset += lines[i].Length + 1;
                EditorText.CaretOffset = Math.Clamp(offset + character, 0, (EditorText.Text ?? string.Empty).Length);
                EditorText.Focus();
            }
            StatusText.Text = $"Definition · {relative}";
        }
        catch (Exception ex) { StatusText.Text = $"Definition request failed · {ex.Message}"; }
    }

    private static int GetOffsetForPosition(string text, int line, int character)
    {
        var currentLine = 0;
        var offset = 0;
        while (currentLine < Math.Max(0, line) && offset < text.Length)
        {
            var next = text.IndexOf('\n', offset);
            if (next < 0) return text.Length;
            offset = next + 1;
            currentLine++;
        }
        var lineEnd = text.IndexOf('\n', offset);
        if (lineEnd < 0) lineEnd = text.Length;
        return Math.Clamp(offset + Math.Max(0, character), offset, lineEnd);
    }

    private async void FormatDocument_Click(object? sender, RoutedEventArgs e)
    {
        if (_activeDocument is null || _workspaceFiles is null || _languageServers is null) return;
        try
        {
            var path = Path.Combine(_workspaceFiles.Root, _activeDocument.Path);
            var edits = await _languageServers.FormatDocumentAsync(path);
            if (edits is not { } value || value.ValueKind != JsonValueKind.Array || value.GetArrayLength() == 0)
            {
                StatusText.Text = "No formatting edits returned. Check that the configured language server supports formatting.";
                return;
            }

            var updated = EditorText.Text ?? string.Empty;
            var changes = new List<(int Start, int End, string NewText)>();
            foreach (var edit in value.EnumerateArray())
            {
                if (!edit.TryGetProperty("range", out var range) ||
                    !range.TryGetProperty("start", out var start) ||
                    !range.TryGetProperty("end", out var end) ||
                    !edit.TryGetProperty("newText", out var newText))
                    continue;
                var startOffset = GetOffsetForPosition(updated, start.GetProperty("line").GetInt32(), start.GetProperty("character").GetInt32());
                var endOffset = GetOffsetForPosition(updated, end.GetProperty("line").GetInt32(), end.GetProperty("character").GetInt32());
                if (endOffset >= startOffset)
                    changes.Add((startOffset, endOffset, newText.GetString() ?? string.Empty));
            }

            foreach (var change in changes.OrderByDescending(x => x.Start))
                updated = updated.Remove(change.Start, change.End - change.Start).Insert(change.Start, change.NewText);

            if (changes.Count == 0)
            {
                StatusText.Text = "The language server returned no applicable formatting edits.";
                return;
            }

            _loadingEditor = true;
            EditorText.Text = updated;
            _loadingEditor = false;
            _activeDocument.Text = updated;
            _activeDocument.IsDirty = true;
            await _languageServers.ChangeDocumentAsync(path, updated);
            EditorTitleText.Text = _activeDocument.Path + "  •  Modified";
            RenderEditorTabs();
            StatusText.Text = $"Formatted · {changes.Count} edit(s). Save to write changes to disk.";
        }
        catch (Exception ex)
        {
            _loadingEditor = false;
            StatusText.Text = $"Formatting failed · {ex.Message}";
        }
    }

    private void FindNext_Click(object? sender, RoutedEventArgs e)
    {
        var query = FindText.Text ?? string.Empty;
        var source = EditorText.Text ?? string.Empty;
        if (query.Length == 0) { StatusText.Text = "Enter text to find."; return; }
        var start = Math.Clamp(EditorText.CaretOffset, 0, source.Length);
        var index = source.IndexOf(query, start, StringComparison.OrdinalIgnoreCase);
        if (index < 0) index = source.IndexOf(query, 0, StringComparison.OrdinalIgnoreCase);
        if (index < 0) { StatusText.Text = $"Not found · {query}"; return; }
        EditorText.Focus();
        EditorText.Select(index, query.Length);
        EditorText.CaretOffset = index + query.Length;
        StatusText.Text = $"Found · position {index + 1}";
    }

    private async void ReplaceAll_Click(object? sender, RoutedEventArgs e)
        => await ReplaceAllAsync();

    private async Task ReplaceAllAsync()
    {
        var query = FindText.Text ?? string.Empty;
        if (query.Length == 0 || _activeDocument is null)
        {
            StatusText.Text = "Enter text to find before replacing.";
            return;
        }
        var source = EditorText.Text ?? string.Empty;
        var updated = source.Replace(query, ReplaceText.Text ?? string.Empty, StringComparison.OrdinalIgnoreCase);
        if (updated == source) { StatusText.Text = $"No matches · {query}"; return; }
        EditorText.Text = updated;
        _activeDocument.Text = updated;
        _activeDocument.IsDirty = true;
        if (_workspaceFiles is not null && _languageServers is not null)
            await _languageServers.ChangeDocumentAsync(Path.Combine(_workspaceFiles.Root, _activeDocument.Path), updated);
        EditorTitleText.Text = _activeDocument.Path + "  •  Modified";
        RenderEditorTabs();
        StatusText.Text = $"Replaced {CountOccurrences(source, query)} occurrence(s). Save to write changes to disk.";
    }

    private static int CountOccurrences(string source, string query)
    {
        var count = 0;
        var offset = 0;
        while ((offset = source.IndexOf(query, offset, StringComparison.OrdinalIgnoreCase)) >= 0)
        {
            count++;
            offset += query.Length;
        }
        return count;
    }

    private void RenderEditorTabs()
    {
        EditorTabs.Children.Clear();
        foreach (var document in _documents.Values)
        {
            var tab = new StackPanel { Orientation = Avalonia.Layout.Orientation.Horizontal, Spacing = 2 };
            var select = new Button
            {
                Content = (document.IsDirty ? "● " : string.Empty) + Path.GetFileName(document.Path),
                Padding = new Avalonia.Thickness(10, 5),
                Background = ReferenceEquals(document, _activeDocument) ? Avalonia.Media.Brush.Parse("#293750") : Avalonia.Media.Brush.Parse("#1B2432"),
                Foreground = Avalonia.Media.Brush.Parse("#D7E0EF")
            };
            select.Click += (_, _) => ActivateDocument(document);
            var close = new Button { Content = "×", Padding = new Avalonia.Thickness(6, 5), Background = Avalonia.Media.Brushes.Transparent, Foreground = Avalonia.Media.Brush.Parse("#9AAAC2") };
            close.Click += (_, _) => CloseDocument(document);
            tab.Children.Add(select);
            tab.Children.Add(close);
            EditorTabs.Children.Add(tab);
        }
    }

    private async void CloseDocument(EditorDocument document)
    {
        if (document.IsDirty)
        {
            StatusText.Text = $"Cannot close {document.Path} · save its unsaved changes first.";
            return;
        }
        if (_workspaceFiles is not null && _languageServers is not null)
        {
            try { await _languageServers.CloseDocumentAsync(Path.Combine(_workspaceFiles.Root, document.Path)); }
            catch (Exception ex) { StatusText.Text = $"Language server close failed · {ex.Message}"; }
        }
        _documents.Remove(document.Path);
        if (ReferenceEquals(document, _activeDocument))
        {
            _activeDocument = null;
            _openedFile = null;
            var next = _documents.Values.LastOrDefault();
            if (next is not null) ActivateDocument(next);
            else
            {
                _loadingEditor = true;
                EditorText.Text = string.Empty;
                EditorText.IsReadOnly = true;
                _textMateInstallation?.SetGrammar(null);
                _loadingEditor = false;
                EditorTitleText.Text = "Select a source file from Explorer";
                SaveButton.IsEnabled = false;
                RenderEditorTabs();
            }
        }
        else RenderEditorTabs();
    }

    private async void SaveFile_Click(object? sender, RoutedEventArgs e)
    {
        if (_workspaceFiles is null || _activeDocument is null) return;
        try
        {
            _activeDocument.Text = EditorText.Text ?? string.Empty;
            await _workspaceFiles.WriteTextAsync(_activeDocument.Path, _activeDocument.Text);
            _activeDocument.IsDirty = false;
            EditorTitleText.Text = _activeDocument.Path;
            RenderEditorTabs();
            StatusText.Text = $"Saved · {_activeDocument.Path}";
        }
        catch (Exception ex) { StatusText.Text = $"Save failed · {ex.Message}"; }
    }



    private async void PullGit_Click(object? sender, RoutedEventArgs e)
    {
        if (_gitRepository is null)
        {
            GitStatusText.Text = "Open a Git repository first.";
            return;
        }
        if (_documents.Count > 0)
        {
            GitStatusText.Text = "Close all editor tabs before pulling so open files cannot become stale.";
            return;
        }
        try
        {
            var result = await _gitRepository.PullAsync();
            BuildOutputText.Text = result.StandardOutput + result.StandardError;
            StatusText.Text = "Git pull completed (fast-forward only).";
            await RefreshExplorerAsync();
            await RefreshGitAsync();
        }
        catch (Exception ex) { GitStatusText.Text = $"Pull failed · {ex.Message}"; }
    }

    private async void PushGit_Click(object? sender, RoutedEventArgs e)
    {
        if (_gitRepository is null)
        {
            GitStatusText.Text = "Open a Git repository first.";
            return;
        }
        try
        {
            var result = await _gitRepository.PushAsync();
            BuildOutputText.Text = result.StandardOutput + result.StandardError;
            StatusText.Text = "Git push completed.";
            await RefreshGitAsync();
        }
        catch (Exception ex) { GitStatusText.Text = $"Push failed · {ex.Message}"; }
    }

    private async Task RefreshGitAsync()
    {
        GitChangesItems.Children.Clear();
        _selectedGitPath = null;
        if (_gitRepository is null)
        {
            GitBranchText.Text = "No project open";
            GitRemoteText.Text = "Remotes · none";
            GitStatusText.Text = "Open a project to inspect Git.";
            return;
        }
        try
        {
            if (!await _gitRepository.IsRepositoryAsync())
            {
                GitBranchText.Text = "Not a Git repository";
                GitRemoteText.Text = "Remotes · none";
                GitStatusText.Text = "Initialize or clone a repository to use source control.";
                return;
            }
            var status = await _gitRepository.GetStatusAsync();
            var upstream = await _gitRepository.GetUpstreamAsync();
            GitBranchText.Text = "Branch · " + status.Branch + (upstream is null ? " · No upstream" : " · Tracks " + upstream);
            var remotes = await _gitRepository.GetRemotesAsync();
            GitRemoteText.Text = remotes.Count == 0 ? "Remotes · none configured" : "Remotes · " + string.Join(", ", remotes.Select(remote => remote.Name));
            GitBranchSelector.ItemsSource = await _gitRepository.GetLocalBranchesAsync();
            GitBranchSelector.SelectedItem = status.Branch;
            GitStatusText.Text = status.IsClean
                ? "Working tree clean"
                : $"{status.Changes.Count} changed file(s)" + (status.TrackingSummary is null ? string.Empty : " · " + status.TrackingSummary);
            foreach (var change in status.Changes)
            {
                var item = new Button
                {
                    Content = $"{change.Status}  {change.Path}",
                    Tag = change.Path,
                    HorizontalContentAlignment = Avalonia.Layout.HorizontalAlignment.Left,
                    HorizontalAlignment = Avalonia.Layout.HorizontalAlignment.Stretch,
                    Background = Avalonia.Media.Brushes.Transparent,
                    Foreground = Avalonia.Media.Brush.Parse("#D7E0EF"),
                    Padding = new Avalonia.Thickness(5, 4),
                    FontSize = 10
                };
                item.Click += (_, _) =>
                {
                    _selectedGitPath = change.Path;
                    foreach (var child in GitChangesItems.Children.OfType<Button>())
                        child.Background = Equals(child.Tag, change.Path)
                            ? Avalonia.Media.Brush.Parse("#34435D")
                            : Avalonia.Media.Brushes.Transparent;
                    GitStatusText.Text = $"Selected · {change.Status} {change.Path}";
                };
                GitChangesItems.Children.Add(item);
            }
        }
        catch (Exception ex)
        {
            GitBranchText.Text = "Git unavailable";
            GitRemoteText.Text = "Remotes · unavailable";
            GitStatusText.Text = ex.Message;
        }
    }

    private string? SelectedGitBranch() => GitBranchSelector.SelectedItem?.ToString();
    private async void FetchGit_Click(object? sender, RoutedEventArgs e)
    {
        if (_gitRepository is null) return;
        try
        {
            var result = await _gitRepository.FetchAsync();
            GitStatusText.Text = "Fetched all remotes and pruned stale remote-tracking branches.";
            BuildOutputText.Text = result.StandardOutput + result.StandardError;
            await RefreshGitAsync();
        }
        catch (Exception ex) { GitStatusText.Text = $"Fetch failed · {ex.Message}"; }
    }

    private async void SetGitUpstream_Click(object? sender, RoutedEventArgs e)
    {
        if (_gitRepository is null) return;
        var value = GitUpstreamInput.Text?.Trim();
        if (string.IsNullOrWhiteSpace(value))
        {
            GitStatusText.Text = "Enter an upstream as remote/branch, for example origin/main.";
            return;
        }
        var separator = value.IndexOf('/');
        if (separator <= 0 || separator >= value.Length - 1)
        {
            GitStatusText.Text = "Enter an upstream as remote/branch, for example origin/main.";
            return;
        }
        try
        {
            await _gitRepository.SetUpstreamAsync(value[..separator], value[(separator + 1)..]);
            GitStatusText.Text = $"Upstream set to '{value}'.";
            await RefreshGitAsync();
        }
        catch (Exception ex) { GitStatusText.Text = $"Could not set upstream · {ex.Message}"; }
    }


    private async void CreateGitBranch_Click(object? sender, RoutedEventArgs e)
    {
        if (_gitRepository is null) return;
        if (_documents.Count > 0) { GitStatusText.Text = "Close editor tabs before creating a branch because this operation switches branches."; return; }
        var name = GitBranchName.Text?.Trim();
        if (string.IsNullOrWhiteSpace(name)) { GitStatusText.Text = "Enter a branch name first."; return; }
        try { await _gitRepository.CreateBranchAsync(name); GitBranchName.Text = string.Empty; GitStatusText.Text = $"Created and switched to '{name}'."; await RefreshGitAsync(); }
        catch (Exception ex) { GitStatusText.Text = $"Branch creation failed · {ex.Message}"; }
    }

    private async void SwitchGitBranch_Click(object? sender, RoutedEventArgs e)
    {
        var branch = SelectedGitBranch();
        if (_gitRepository is null || string.IsNullOrWhiteSpace(branch)) return;
        if (_documents.Count > 0) { GitStatusText.Text = "Close editor tabs before switching branches to avoid stale editor contents."; return; }
        try { await _gitRepository.SwitchBranchAsync(branch); GitStatusText.Text = $"Switched to '{branch}'."; await RefreshExplorerAsync(); await RefreshGitAsync(); }
        catch (Exception ex) { GitStatusText.Text = $"Branch switch blocked · {ex.Message}"; }
    }

    private async void DeleteGitBranch_Click(object? sender, RoutedEventArgs e)
    {
        var branch = SelectedGitBranch();
        if (_gitRepository is null || string.IsNullOrWhiteSpace(branch)) return;
        try { await _gitRepository.DeleteBranchAsync(branch); GitStatusText.Text = $"Deleted merged branch '{branch}'."; await RefreshGitAsync(); }
        catch (Exception ex) { GitStatusText.Text = $"Branch deletion blocked · {ex.Message}"; }
    }

    private async void MergeGitBranch_Click(object? sender, RoutedEventArgs e)
    {
        var branch = SelectedGitBranch();
        if (_gitRepository is null || string.IsNullOrWhiteSpace(branch)) return;
        if (_documents.Count > 0) { GitStatusText.Text = "Close editor tabs before merging so changed files cannot become stale."; return; }
        try
        {
            var result = await _gitRepository.MergeBranchAsync(branch);
            BuildOutputText.Text = result.StandardOutput + result.StandardError;
            if (result.Success) GitStatusText.Text = $"Merged '{branch}'.";
            else
            {
                var conflicts = await _gitRepository.GetConflictedFilesAsync();
                GitStatusText.Text = conflicts.Count == 0 ? $"Merge failed · {result.StandardError.Trim()}" : "Resolve conflicted files, stage each resolution, then commit: " + string.Join(", ", conflicts);
            }
            await RefreshExplorerAsync(); await RefreshGitAsync();
        }
        catch (Exception ex) { GitStatusText.Text = $"Merge failed · {ex.Message}"; }
    }

    private async void AbortGitMerge_Click(object? sender, RoutedEventArgs e)
    {
        if (_gitRepository is null) return;
        try { await _gitRepository.AbortMergeAsync(); GitStatusText.Text = "Merge aborted."; await RefreshExplorerAsync(); await RefreshGitAsync(); }
        catch (Exception ex) { GitStatusText.Text = $"Could not abort merge · {ex.Message}"; }
    }

    private async void ResolveGitConflicts_Click(object? sender, RoutedEventArgs e)
    {
        if (_gitRepository is null) { GitStatusText.Text = "Open a Git repository first."; return; }
        if (_documents.Count > 0)
        {
            GitStatusText.Text = "Close editor tabs before resolving conflicts so resolved files cannot remain stale.";
            return;
        }
        try
        {
            var conflicts = await _gitRepository.GetConflictedFilesAsync();
            if (conflicts.Count == 0) { GitStatusText.Text = "No unresolved Git conflicts."; return; }
            var window = new GitConflictResolutionWindow(_gitRepository);
            await window.ShowDialog(this);
            await RefreshExplorerAsync();
            await RefreshGitAsync();
        }
        catch (Exception ex) { GitStatusText.Text = $"Could not open conflict resolution · {ex.Message}"; }
    }

    private async void ShowGitHistory_Click(object? sender, RoutedEventArgs e)
    {
        if (_gitRepository is null) { GitStatusText.Text = "Open a Git repository first."; return; }
        try
        {
            var commits = await _gitRepository.GetRecentCommitsAsync(100);
            var window = new GitHistoryWindow(commits);
            await window.ShowDialog(this);
        }
        catch (Exception ex) { GitStatusText.Text = $"Could not load Git history · {ex.Message}"; }
    }

    private async void RefreshGit_Click(object? sender, RoutedEventArgs e)
        => await RefreshGitAsync();

    private async void ShowGitDiff_Click(object? sender, RoutedEventArgs e)
    {
        if (_gitRepository is null || string.IsNullOrWhiteSpace(_selectedGitPath))
        {
            GitStatusText.Text = "Select a changed file first.";
            return;
        }
        try
        {
            var result = await _gitRepository.GetDiffAsync(_selectedGitPath);
            BuildOutputText.Text = result.Success
                ? $"GIT DIFF · {_selectedGitPath}{Environment.NewLine}{result.StandardOutput}"
                : $"Git diff failed{Environment.NewLine}{result.StandardError}";
            StatusText.Text = result.Success ? $"Diff loaded · {_selectedGitPath}" : "Git diff failed.";
        }
        catch (Exception ex) { GitStatusText.Text = ex.Message; }
    }

    private async void StageGitFile_Click(object? sender, RoutedEventArgs e)
    {
        if (_gitRepository is null || string.IsNullOrWhiteSpace(_selectedGitPath))
        {
            GitStatusText.Text = "Select a changed file before staging.";
            return;
        }
        try
        {
            await _gitRepository.StageAsync(_selectedGitPath);
            StatusText.Text = $"Staged · {_selectedGitPath}";
            await RefreshGitAsync();
        }
        catch (Exception ex) { GitStatusText.Text = $"Stage failed · {ex.Message}"; }
    }

    private async void CommitGit_Click(object? sender, RoutedEventArgs e)
    {
        if (_gitRepository is null)
        {
            GitStatusText.Text = "Open a Git repository first.";
            return;
        }
        var message = GitCommitMessage.Text?.Trim();
        if (string.IsNullOrWhiteSpace(message))
        {
            GitStatusText.Text = "Enter a commit message.";
            return;
        }
        try
        {
            var result = await _gitRepository.CommitAsync(message);
            BuildOutputText.Text = result.StandardOutput + result.StandardError;
            GitCommitMessage.Text = string.Empty;
            StatusText.Text = "Git commit created.";
            await RefreshGitAsync();
        }
        catch (Exception ex) { GitStatusText.Text = $"Commit failed · {ex.Message}"; }
    }

    private void CheckToolchains_Click(object? sender, RoutedEventArgs e)
    {
        if (_activeProject is null)
        {
            ToolchainStatusText.Text = "Open a project to detect its configured native toolchains.";
            return;
        }

        var target = _activeProject.Configuration.Project.Target;
        var checks = ToolchainDetector.Detect(_activeProject.Configuration, target);
        var requirements = ProjectRequirementAnalyzer.Analyze(_activeProject.ProjectRoot, target, _activeProject.Configuration.Toolchains);
        var toolchainLines = checks.Select(check =>
            $"{(check.Available ? "FOUND" : check.Required ? "REQUIRED · MISSING" : "OPTIONAL · MISSING")}  {check.Name}" +
            (string.IsNullOrWhiteSpace(check.ResolvedPath) ? "" : $" · {check.ResolvedPath}") +
            $"{Environment.NewLine}    {check.Detail}");
        var requirementLines = requirements.Select(check =>
            $"{(check.Available ? "OK" : check.Required ? "REQUIRED · MISSING" : "WARNING")}  {check.Name}" +
            $"{Environment.NewLine}    {check.Detail}");
        ToolchainStatusText.Text = string.Join(Environment.NewLine, toolchainLines.Concat(requirementLines));
        var allChecks = checks.Count + requirements.Count;
        var available = checks.Count(check => check.Available) + requirements.Count(check => check.Available);
        var requiredMissing = checks.Count(check => check.Required && !check.Available) + requirements.Count(check => check.Required && !check.Available);
        StatusText.Text = requiredMissing == 0
            ? $"Diagnostics completed · {available}/{allChecks} checks satisfied; no required components missing"
            : $"Project diagnostics · {requiredMissing} required component(s) missing";
    }

    private async void OpenProjectSettings_Click(object? sender, RoutedEventArgs e)
    {
        if (_activeProject is null)
        {
            StatusText.Text = "Open a project before editing project settings.";
            return;
        }

        var dialog = new ProjectSettingsWindow(_activeProject.Configuration);
        var updated = await dialog.ShowDialog<ProjectConfiguration?>(this);
        if (updated is null) return;

        try
        {
            var configPath = Path.Combine(_activeProject.ProjectRoot, "12.project.json");
            var validation = ProjectConfigurationValidator.Validate(updated, configPath);
            if (!validation.IsValid)
            {
                StatusText.Text = "Project settings were not saved · " +
                    string.Join("; ", validation.Errors.Select(issue => issue.Message));
                return;
            }

            await updated.SaveAsync(configPath);
            _activeProject = _activeProject with { Configuration = updated };
            WorkspaceNameText.Text = updated.Project.Name;
            InspectorNameText.Text = updated.Project.Name;
            InspectorDetailText.Text = $"{updated.Project.Target} · {updated.Project.Description}";
            PopulateBuildProfiles();
            CleanButton.IsEnabled = CreateAdapter(updated.Project.Target) is not null;
            StatusText.Text = "Project settings saved to 12.project.json.";
        }
        catch (Exception ex)
        {
            StatusText.Text = $"Could not save project settings · {ex.Message}";
        }
    }

    private async void OpenToolchainSettings_Click(object? sender, RoutedEventArgs e)
    {
        if (_activeProject is null)
        {
            ToolchainStatusText.Text = "Open a project before configuring its toolchains.";
            return;
        }

        var dialog = new ToolchainSettingsWindow(_activeProject.Configuration.Toolchains);
        var updatedToolchains = await dialog.ShowDialog<ToolchainConfiguration?>(this);
        if (updatedToolchains is null) return;

        try
        {
            var updatedConfiguration = _activeProject.Configuration with { Toolchains = updatedToolchains };
            var configPath = Path.Combine(_activeProject.ProjectRoot, "12.project.json");
            await updatedConfiguration.SaveAsync(configPath);
            _activeProject = _activeProject with { Configuration = updatedConfiguration };
            CheckToolchains_Click(this, new RoutedEventArgs());
            StatusText.Text = "Project toolchain settings saved to 12.project.json.";
        }
        catch (Exception ex)
        {
            StatusText.Text = $"Could not save toolchain settings · {ex.Message}";
        }
    }

    private async void RefreshDevices_Click(object? sender, RoutedEventArgs e)
        => await RefreshDevicesAsync();

    private async Task RefreshDevicesAsync()
    {
        DeviceItems.Children.Clear();
        if (_activeProject is null)
        {
            DevicesStatusText.Text = "Open an Android project first.";
            return;
        }
        if (!string.Equals(_activeProject.Configuration.Project.Target, "android-native", StringComparison.OrdinalIgnoreCase))
        {
            DevicesStatusText.Text = "ADB device discovery is available for Android projects.";
            return;
        }

        DevicesStatusText.Text = "Querying ADB devices...";
        try
        {
            var adapter = new AndroidAdapter(new ProcessRunner());
            var devices = await adapter.GetDevicesAsync(GetAndroidAdbExecutable(), CancellationToken.None);
            if (devices.Count == 0)
            {
                _selectedAndroidDevice = null;
                SelectedDeviceText.Text = "No device selected";
                DeployButton.IsEnabled = false;
                StartLogcatButton.IsEnabled = false;
                _logcatCancellation?.Cancel();
                DevicesStatusText.Text = "No devices attached. Connect a device and enable USB debugging.";
                return;
            }

            DevicesStatusText.Text = $"{devices.Count} ADB device(s) found.";
            foreach (var device in devices)
            {
                var item = new Button
                {
                    Content = $"{device.Name}\n{device.Platform} · {device.State}\n{device.Id}",
                    Tag = device.Id,
                    HorizontalContentAlignment = Avalonia.Layout.HorizontalAlignment.Left,
                    Background = _selectedAndroidDevice?.Id == device.Id
                        ? Avalonia.Media.Brush.Parse("#34435D")
                        : Avalonia.Media.Brush.Parse("#202A39"),
                    Foreground = Avalonia.Media.Brush.Parse("#D7E0EF"),
                    Padding = new Avalonia.Thickness(9)
                };
                item.Click += (_, _) => SelectAndroidDevice(device);
                DeviceItems.Children.Add(item);
            }

            if (_selectedAndroidDevice is not null)
            {
                var stillConnected = devices.FirstOrDefault(device => device.Id == _selectedAndroidDevice.Id);
                if (stillConnected is null)
                {
                    _selectedAndroidDevice = null;
                    SelectedDeviceText.Text = "Previously selected device disconnected";
                    DeployButton.IsEnabled = false;
                    if (_logcatCancellation is not null) _logcatCancellation.Cancel();
                }
                else SelectAndroidDevice(stillConnected);
            }
        }
        catch (Exception ex)
        {
            DevicesStatusText.Text = $"ADB device query failed: {ex.Message}";
        }
    }

    private void SelectAndroidDevice(DeviceInfo device)
    {
        _selectedAndroidDevice = device;
        var authorized = string.Equals(device.State, "device", StringComparison.OrdinalIgnoreCase);
        SelectedDeviceText.Text = $"{device.Name} · {device.Id} · {device.State}";
        DeployButton.IsEnabled = authorized && !string.IsNullOrWhiteSpace(_lastBuildArtifactPath);
        StartLogcatButton.IsEnabled = authorized && _logcatCancellation is null;
        foreach (var child in DeviceItems.Children.OfType<Button>())
            child.Background = Equals(child.Tag, device.Id)
                ? Avalonia.Media.Brush.Parse("#34435D")
                : Avalonia.Media.Brush.Parse("#202A39");
        StatusText.Text = authorized
            ? $"Selected Android device · {device.Name}"
            : $"Device {device.Id} is {device.State}; authorize it on the device before deploying or streaming Logcat.";
    }

    private string GetAndroidAdbExecutable()
    {
        if (_activeProject is null) return OperatingSystem.IsWindows() ? "adb.exe" : "adb";
        var android = _activeProject.Configuration.Toolchains.Android;
        if (!string.IsNullOrWhiteSpace(android.AdbPath))
            return Environment.ExpandEnvironmentVariables(android.AdbPath);
        var sdk = !string.IsNullOrWhiteSpace(android.SdkPath)
            ? Environment.ExpandEnvironmentVariables(android.SdkPath)
            : Environment.GetEnvironmentVariable("ANDROID_HOME") ?? Environment.GetEnvironmentVariable("ANDROID_SDK_ROOT");
        if (!string.IsNullOrWhiteSpace(sdk))
            return Path.Combine(sdk, "platform-tools", OperatingSystem.IsWindows() ? "adb.exe" : "adb");
        var configured = Environment.GetEnvironmentVariable("ADB");
        return !string.IsNullOrWhiteSpace(configured) ? configured : (OperatingSystem.IsWindows() ? "adb.exe" : "adb");
    }

    private async void DeploySelectedDevice_Click(object? sender, RoutedEventArgs e)
    {
        if (_activeProject is null || _selectedAndroidDevice is null)
        {
            DevicesStatusText.Text = "Select an authorized Android device first.";
            return;
        }
        if (!string.Equals(_selectedAndroidDevice.State, "device", StringComparison.OrdinalIgnoreCase))
        {
            DevicesStatusText.Text = "The selected device is not authorized. Accept the USB debugging prompt and refresh devices.";
            return;
        }
        if (string.IsNullOrWhiteSpace(_lastBuildArtifactPath) || !File.Exists(_lastBuildArtifactPath))
        {
            DevicesStatusText.Text = "Build an APK first. Android App Bundles (.aab) cannot be installed directly with adb install.";
            return;
        }

        DeployButton.IsEnabled = false;
        try
        {
            var adapter = new AndroidAdapter(new ProcessRunner());
            var result = await adapter.DeployAsync(
                new DeployRequest(_activeProject, _selectedAndroidDevice.Id, _lastBuildArtifactPath),
                GetAndroidAdbExecutable(),
                CancellationToken.None);
            DevicesStatusText.Text = result.Succeeded
                ? $"Installed on {_selectedAndroidDevice.Name}."
                : $"Install failed · {result.Message}";
            StatusText.Text = result.Succeeded ? "APK deployment completed." : "APK deployment failed.";
            BuildOutputText.Text += $"{Environment.NewLine}[deploy] {result.Message}{Environment.NewLine}";
        }
        catch (Exception ex)
        {
            DevicesStatusText.Text = $"APK deployment failed · {ex.Message}";
        }
        finally
        {
            DeployButton.IsEnabled = _selectedAndroidDevice is { State: "device" } &&
                !string.IsNullOrWhiteSpace(_lastBuildArtifactPath);
        }
    }

    private async void StartLogcat_Click(object? sender, RoutedEventArgs e)
        => await StartLogcatAsync();

    private async Task StartLogcatAsync()
    {
        if (_activeProject is null || _selectedAndroidDevice is null ||
            !string.Equals(_activeProject.Configuration.Project.Target, "android-native", StringComparison.OrdinalIgnoreCase) ||
            !string.Equals(_selectedAndroidDevice.State, "device", StringComparison.OrdinalIgnoreCase))
        {
            DevicesStatusText.Text = "Select an authorized Android device before starting Logcat.";
            return;
        }
        if (_logcatCancellation is not null) return;

        var cancellation = new CancellationTokenSource();
        _logcatCancellation = cancellation;
        StartLogcatButton.IsEnabled = false;
        StopLogcatButton.IsEnabled = true;
        LogcatOutputText.Text = $"Streaming device {_selectedAndroidDevice.Id}...{Environment.NewLine}";
        var deviceId = _selectedAndroidDevice.Id;
        var filter = LogcatFilterText.Text?.Trim();
        var progress = new Progress<BuildOutput>(item => Dispatcher.UIThread.Post(() =>
        {
            LogcatOutputText.Text += $"[{item.Stream}] {item.Text}{Environment.NewLine}";
            if (LogcatOutputText.Text.Length > 120000)
                LogcatOutputText.Text = LogcatOutputText.Text[^90000..];
        }));

        try
        {
            var streamTask = _logcatService.StreamAsync(GetAndroidAdbExecutable(), deviceId, progress, cancellation.Token, filter);
            _logcatTask = streamTask;
            var result = await streamTask;
            if (!cancellation.IsCancellationRequested && result.ExitCode != 0)
                LogcatOutputText.Text += $"[system] adb logcat exited with code {result.ExitCode}.{Environment.NewLine}";
        }
        catch (OperationCanceledException)
        {
            LogcatOutputText.Text += $"[system] Logcat stopped.{Environment.NewLine}";
        }
        catch (Exception ex)
        {
            LogcatOutputText.Text += $"[error] {ex.Message}{Environment.NewLine}";
            DevicesStatusText.Text = $"Logcat failed · {ex.Message}";
        }
        finally
        {
            if (ReferenceEquals(_logcatCancellation, cancellation))
            {
                _logcatCancellation = null;
                _logcatTask = null;
                cancellation.Dispose();
                StopLogcatButton.IsEnabled = false;
                StartLogcatButton.IsEnabled = _selectedAndroidDevice is { State: "device" };
            }
        }
    }

    private async void StopLogcat_Click(object? sender, RoutedEventArgs e)
        => await StopLogcatAsync();

    private async Task StopLogcatAsync()
    {
        var cancellation = _logcatCancellation;
        if (cancellation is null) return;
        cancellation.Cancel();
        var task = _logcatTask;
        if (task is not null)
        {
            try { await task; }
            catch (OperationCanceledException) { }
            catch (Exception) { }
        }
    }

    private async void TerminalSend_Click(object? sender, RoutedEventArgs e) => await SendTerminalCommandAsync();

    private async void TerminalInput_KeyDown(object? sender, KeyEventArgs e)
    {
        if (e.Key == Key.Enter)
        {
            e.Handled = true;
            await SendTerminalCommandAsync();
        }
    }

    private async Task SendTerminalCommandAsync()
    {
        var command = TerminalInput.Text ?? string.Empty;
        if (string.IsNullOrWhiteSpace(command)) return;
        TerminalOutputText.Text += $"> {command}{Environment.NewLine}";
        TerminalInput.Text = string.Empty;
        try
        {
            if (!_terminal.IsRunning)
            {
                if (_activeProject is null) throw new InvalidOperationException("Open a project before starting its terminal.");
                await _terminal.StartAsync(_activeProject.ProjectRoot);
            }
            await _terminal.WriteLineAsync(command);
        }
        catch (Exception ex)
        {
            TerminalOutputText.Text += $"[error] {ex.Message}{Environment.NewLine}";
        }
    }

    private async void TerminalStop_Click(object? sender, RoutedEventArgs e)
    {
        await _terminal.StopAsync();
    }

    private async void Build_Click(object? sender, RoutedEventArgs e)
    {
        if (_activeProject is null) { StatusText.Text = "Open a supported project before building."; return; }
        var profileName = BuildProfileSelector.SelectedItem?.ToString();
        if (string.IsNullOrWhiteSpace(profileName) || !_activeProject.Configuration.BuildProfiles.ContainsKey(profileName))
        {
            StatusText.Text = "Select a valid build profile before building.";
            return;
        }
        var adapter = CreateAdapter(_activeProject.Configuration.Project.Target);
        if (adapter is null) { StatusText.Text = "Unsupported project target. Supported targets: android-native, unreal, unity."; return; }
        _buildCancellation?.Dispose();
        _buildCancellation = new CancellationTokenSource();
        BuildButton.IsEnabled = false; StopButton.IsEnabled = true; BuildOutputText.Text = $"Starting native build · profile: {profileName}...\n";
        try
        {
            var validation = await adapter.ValidateAsync(_activeProject, _buildCancellation.Token);
            foreach (var error in validation.Errors) BuildOutputText.Text += $"ERROR: {error}\n";
            foreach (var warning in validation.Warnings) BuildOutputText.Text += $"WARNING: {warning}\n";
            if (!validation.IsValid) { StatusText.Text = "Build blocked · toolchain validation failed"; return; }
            var progress = new Progress<BuildOutput>(item => BuildOutputText.Text += $"[{item.Stream}] {item.Text}\n");
            var result = await adapter.BuildAsync(new BuildRequest(_activeProject, profileName), progress, _buildCancellation.Token);
            _lastBuildResult = result;
            _lastBuildProfile = profileName;
            _buildArtifacts = BuildArtifactService.Discover(_activeProject, result);
            var historyEntry = new BuildHistoryEntry(Guid.NewGuid().ToString("N"), DateTimeOffset.UtcNow,
                _activeProject.Configuration.Project.Target, profileName, result, _buildArtifacts.ToArray());
            try
            {
                _buildHistory = await _buildHistoryService.AppendAsync(_activeProject.ProjectRoot, historyEntry);
            }
            catch (Exception historyError)
            {
                _buildHistory = new[] { historyEntry }.Concat(_buildHistory).Take(BuildHistoryService.MaximumEntries).ToArray();
                BuildOutputText.Text += $"[history] Persistence failed · {historyError.Message}{Environment.NewLine}";
            }
            BuildResultsButton.IsEnabled = _buildHistory.Count > 0;
            _lastBuildArtifactPath = result.Succeeded && !string.IsNullOrWhiteSpace(result.ArtifactPath) &&
                Path.GetExtension(result.ArtifactPath).Equals(".apk", StringComparison.OrdinalIgnoreCase)
                ? result.ArtifactPath : null;
            DeployButton.IsEnabled = _selectedAndroidDevice is { State: "device" } &&
                !string.IsNullOrWhiteSpace(_lastBuildArtifactPath);
            StatusText.Text = result.Succeeded ? $"Build succeeded · {profileName} · {result.Duration.TotalSeconds:F1}s" : $"Build failed · {result.Error ?? $"exit code {result.ExitCode}"}";
            BuildOutputText.Text += $"\n{StatusText.Text}\n";
            if (!string.IsNullOrWhiteSpace(result.ArtifactPath)) BuildOutputText.Text += $"Artifact: {result.ArtifactPath}\n";
        }
        catch (OperationCanceledException) { StatusText.Text = "Build cancelled."; BuildOutputText.Text += "\nBuild cancelled.\n"; }
        catch (Exception ex) { StatusText.Text = $"Build error · {ex.Message}"; BuildOutputText.Text += $"\n{ex}\n"; }
        finally { BuildButton.IsEnabled = true; StopButton.IsEnabled = false; }
    }

    private async void ShowBuildResults_Click(object? sender, RoutedEventArgs e)
    {
        if (_activeProject is null || _buildHistory.Count == 0)
        {
            StatusText.Text = "No build history is available for this workspace yet.";
            return;
        }

        var window = new BuildResultsWindow(_buildHistory, artifact =>
        {
            _lastBuildArtifactPath = artifact.FullPath;
            DeployButton.IsEnabled = _selectedAndroidDevice is { State: "device" };
            StatusText.Text = DeployButton.IsEnabled
                ? $"Selected APK for installation · {artifact.Name}"
                : $"Selected APK · connect and authorize an Android device to install {artifact.Name}";
            DevicesStatusText.Text = "APK selected from Build History. Choose an authorized device, then install.";
        }, entry =>
        {
            _lastBuildResult = entry.Result;
            _lastBuildProfile = entry.Profile;
            _buildArtifacts = entry.Artifacts;
            _lastBuildArtifactPath = entry.Artifacts.FirstOrDefault(item => item.Kind == BuildArtifactKind.AndroidApk)?.FullPath;
            DeployButton.IsEnabled = _selectedAndroidDevice is { State: "device" } &&
                !string.IsNullOrWhiteSpace(_lastBuildArtifactPath);
        });
        await window.ShowDialog(this);
    }

    private async void CleanProject_Click(object? sender, RoutedEventArgs e)
    {
        if (_activeProject is null)
        {
            StatusText.Text = "Open a project before cleaning.";
            return;
        }

        var target = _activeProject.Configuration.Project.Target;
        var cleanDescription = target.ToLowerInvariant() switch
        {
            "android-native" => "Run the Gradle clean task for this project. Gradle-managed build outputs will be removed; source files and project configuration are preserved.",
            "unreal" => "Run UnrealBuildTool's clean operation for the project's Editor target. Source files and project configuration are preserved.",
            "unity" => "Remove only Unity-generated Library, Temp, Obj, and Logs directories. Assets, Packages, ProjectSettings, and Builds are preserved.",
            _ => "The selected project target does not support cleaning."
        };
        var adapter = CreateAdapter(target);
        if (adapter is null)
        {
            StatusText.Text = "Clean unavailable · unsupported project target.";
            return;
        }

        var confirmation = new CleanConfirmationWindow(target, cleanDescription);
        if (!await confirmation.ShowDialog<bool>(this)) return;

        CleanButton.IsEnabled = false;
        BuildButton.IsEnabled = false;
        StatusText.Text = $"Cleaning {target} project...";
        BuildOutputText.Text += $"{Environment.NewLine}[clean] Starting {target} clean...{Environment.NewLine}";
        try
        {
            await adapter.CleanAsync(_activeProject, CancellationToken.None);
            _buildHistory = await _buildHistoryService.LoadAsync(_activeProject.ProjectRoot);
            var latest = _buildHistory.FirstOrDefault();
            _buildArtifacts = latest?.Artifacts ?? [];
            _lastBuildResult = latest?.Result;
            _lastBuildProfile = latest?.Profile;
            _lastBuildArtifactPath = latest?.Artifacts.FirstOrDefault(item => item.Kind == BuildArtifactKind.AndroidApk)?.FullPath;
            BuildResultsButton.IsEnabled = _buildHistory.Count > 0;
            DeployButton.IsEnabled = _selectedAndroidDevice is { State: "device" } &&
                !string.IsNullOrWhiteSpace(_lastBuildArtifactPath);
            StatusText.Text = $"{target} clean completed.";
            BuildOutputText.Text += $"[clean] {target} clean completed successfully.{Environment.NewLine}";
        }
        catch (Exception ex)
        {
            StatusText.Text = $"{target} clean failed · {ex.Message}";
            BuildOutputText.Text += $"[clean] ERROR: {ex.Message}{Environment.NewLine}";
        }
        finally
        {
            CleanButton.IsEnabled = _activeProject is not null;
            BuildButton.IsEnabled = _activeProject is not null &&
                !string.IsNullOrWhiteSpace(_activeProject.Configuration.Project.Target) &&
                _activeProject.Configuration.BuildProfiles.Count > 0;
        }
    }

    private void PopulateBuildProfiles()
    {
        BuildProfileSelector.Items.Clear();
        if (_activeProject is null)
        {
            BuildProfileSelector.IsEnabled = false;
            BuildProfilesButton.IsEnabled = false;
            return;
        }

        foreach (var profile in _activeProject.Configuration.BuildProfiles.Keys.OrderBy(key => key, StringComparer.OrdinalIgnoreCase))
            BuildProfileSelector.Items.Add(profile);

        var selected = _activeProject.Configuration.BuildProfiles.Keys
            .FirstOrDefault(key => key.Equals("debug", StringComparison.OrdinalIgnoreCase))
            ?? _activeProject.Configuration.BuildProfiles.Keys.FirstOrDefault();
        BuildProfileSelector.SelectedItem = selected;
        BuildProfileSelector.IsEnabled = BuildProfileSelector.Items.Count > 0;
        BuildProfilesButton.IsEnabled = true;
        BuildButton.IsEnabled = !string.IsNullOrWhiteSpace(_activeProject.Configuration.Project.Target) && BuildProfileSelector.Items.Count > 0;
    }

    private async void ManageBuildProfiles_Click(object? sender, RoutedEventArgs e)
    {
        if (_activeProject is null)
        {
            StatusText.Text = "Open a project before managing build profiles.";
            return;
        }

        var dialog = new BuildProfileSettingsWindow(_activeProject.Configuration.BuildProfiles);
        var profiles = await dialog.ShowDialog<Dictionary<string, BuildProfile>?>(this);
        if (profiles is null) return;

        try
        {
            if (profiles.Count == 0) throw new InvalidOperationException("At least one build profile is required.");
            var updatedConfiguration = _activeProject.Configuration with { BuildProfiles = profiles };
            var configPath = Path.Combine(_activeProject.ProjectRoot, "12.project.json");
            await updatedConfiguration.SaveAsync(configPath);
            _activeProject = _activeProject with { Configuration = updatedConfiguration };
            PopulateBuildProfiles();
            StatusText.Text = $"Saved {profiles.Count} build profile(s) to 12.project.json.";
        }
        catch (Exception ex)
        {
            StatusText.Text = $"Could not save build profiles · {ex.Message}";
        }
    }

    private async void OpenChatAssistant_Click(object? sender, RoutedEventArgs e)
    {
        if (_activeProject is null)
        {
            StatusText.Text = "Open a workspace before using the ChatGPT assistant.";
            return;
        }

        var assistant = new ChatAssistantWindow(_activeProject.ProjectRoot, _activeDocument?.Path);
        await assistant.ShowDialog(this);
        if (_activeDocument is not null && _workspaceFiles is not null)
        {
            try
            {
                _activeDocument.Text = await _workspaceFiles.ReadTextAsync(_activeDocument.Path);
                ActivateDocument(_activeDocument);
                StatusText.Text = "Workspace assistant closed · active editor file refreshed from disk.";
            }
            catch (Exception ex) { StatusText.Text = $"Assistant closed · editor refresh failed: {ex.Message}"; }
        }
    }

    private void Stop_Click(object? sender, RoutedEventArgs e) => _buildCancellation?.Cancel();

    private static IProjectAdapter? CreateAdapter(string target)
    {
        var runner = new ProcessRunner();
        return target.ToLowerInvariant() switch
        {
            "android-native" => new AndroidAdapter(runner),
            "unreal" => new UnrealAdapter(runner),
            "unity" => new UnityAdapter(runner),
            _ => null
        };
    }

    private void InitializeComponent() => Avalonia.Markup.Xaml.AvaloniaXamlLoader.Load(this);
}
