using System.Net.Http.Headers;
using System.Text;
using System.Text.Json;
using System.Text.RegularExpressions;
using Avalonia;
using Avalonia.Controls;
using Avalonia.Layout;
using Avalonia.Media;
using _12.Core.Workspace;

namespace _12.Desktop;

public sealed class ChatAssistantWindow : Window
{
    private readonly WorkspaceFileService _workspace;
    private readonly HttpClient _http = new() { Timeout = TimeSpan.FromMinutes(2) };
    private readonly TextBox _apiKey = new() { Watermark = "OpenAI API key (memory only)", PasswordChar = '•' };
    private readonly TextBox _model = new() { Text = "gpt-4.1-mini" };
    private readonly TextBox _filePath = new() { Watermark = "Workspace-relative file path" };
    private readonly TextBox _question = new() { Watermark = "Ask about this project or request a code change...", AcceptsReturn = true, MinHeight = 76, TextWrapping = TextWrapping.Wrap };
    private readonly TextBox _transcript = new() { IsReadOnly = true, AcceptsReturn = true, TextWrapping = TextWrapping.Wrap, MinHeight = 220 };
    private readonly TextBox _filePreview = new() { IsReadOnly = true, AcceptsReturn = true, TextWrapping = TextWrapping.NoWrap, MinHeight = 180, FontFamily = new FontFamily("Cascadia Code, Consolas, monospace") };
    private readonly TextBlock _status = new() { Text = "OpenAI API is not connected. Add your API key to begin.", TextWrapping = TextWrapping.Wrap };
    private readonly Button _send = new() { Content = "Send to ChatGPT" };
    private readonly Button _load = new() { Content = "Read file" };
    private readonly Button _apply = new() { Content = "Apply reviewed code to file", IsEnabled = false };
    private readonly List<Dictionary<string, string>> _messages = [];
    private string? _loadedFileContent;
    private string? _proposedCode;

    public ChatAssistantWindow(string workspaceRoot, string? activeFile)
    {
        _workspace = new WorkspaceFileService(workspaceRoot);
        Title = "12 — ChatGPT Workspace Assistant";
        Width = 900;
        Height = 820;
        MinWidth = 680;
        MinHeight = 620;
        Background = Brush.Parse("#10141D");
        _filePath.Text = activeFile ?? "";
        _load.Click += async (_, _) => await LoadFileAsync();
        _send.Click += async (_, _) => await SendAsync();
        _apply.Click += async (_, _) => await ApplyCodeAsync();
        _question.KeyDown += async (_, e) =>
        {
            if (e.Key == Avalonia.Input.Key.Enter && e.KeyModifiers.HasFlag(Avalonia.Input.KeyModifiers.Control))
            {
                e.Handled = true;
                await SendAsync();
            }
        };

        var content = new StackPanel { Margin = new Thickness(16), Spacing = 9 };
        content.Children.Add(new TextBlock { Text = "CHATGPT CONNECTOR", FontSize = 17, FontWeight = FontWeight.Bold, Foreground = Brushes.White });
        content.Children.Add(new TextBlock { Text = "Connect with your OpenAI API key. The key stays in memory only and is not written to project files. File access is limited to this workspace.", Foreground = Brush.Parse("#AAB8CC"), TextWrapping = TextWrapping.Wrap });
        content.Children.Add(new TextBlock { Text = "OpenAI API key", Foreground = Brushes.White });
        content.Children.Add(_apiKey);
        content.Children.Add(new TextBlock { Text = "Model", Foreground = Brushes.White });
        content.Children.Add(_model);
        content.Children.Add(new TextBlock { Text = "Workspace file to read / edit", Foreground = Brushes.White });
        var fileRow = new StackPanel { Orientation = Orientation.Horizontal, Spacing = 8 };
        fileRow.Children.Add(_filePath);
        fileRow.Children.Add(_load);
        content.Children.Add(fileRow);
        content.Children.Add(new TextBlock { Text = "Conversation", Foreground = Brushes.White, FontWeight = FontWeight.SemiBold });
        content.Children.Add(_transcript);
        content.Children.Add(_question);
        content.Children.Add(_send);
        content.Children.Add(new TextBlock { Text = "Proposed file contents (review before writing)", Foreground = Brushes.White, FontWeight = FontWeight.SemiBold });
        content.Children.Add(_filePreview);
        content.Children.Add(_apply);
        content.Children.Add(_status);
        Content = new ScrollViewer { Content = content, VerticalScrollBarVisibility = Avalonia.Controls.Primitives.ScrollBarVisibility.Auto };
        if (!string.IsNullOrWhiteSpace(_filePath.Text)) _ = LoadFileAsync();
    }

    private async Task LoadFileAsync()
    {
        try
        {
            var path = _filePath.Text?.Trim() ?? string.Empty;
            if (string.IsNullOrWhiteSpace(path)) throw new InvalidOperationException("Enter a workspace-relative file path.");
            var text = await _workspace.ReadTextAsync(path);
            if (text.Length > 120_000) throw new InvalidOperationException("File exceeds the 120,000-character context limit. Select a smaller file.");
            _loadedFileContent = text;
            _proposedCode = null;
            _filePreview.Text = "";
            _apply.IsEnabled = false;
            _status.Text = $"Read {path} ({text.Length:N0} characters).";
        }
        catch (Exception ex) { _status.Text = $"File read failed: {ex.Message}"; }
    }

    private async Task SendAsync()
    {
        var key = _apiKey.Text?.Trim();
        var question = _question.Text?.Trim();
        if (string.IsNullOrWhiteSpace(key)) { _status.Text = "Enter your OpenAI API key first."; return; }
        if (string.IsNullOrWhiteSpace(question)) { _status.Text = "Enter a message first."; return; }
        var model = _model.Text?.Trim();
        if (string.IsNullOrWhiteSpace(model)) { _status.Text = "Enter an OpenAI model name."; return; }
        _send.IsEnabled = false;
        _apply.IsEnabled = false;
        try
        {
            var filePath = _filePath.Text?.Trim() ?? string.Empty;
            var fence = new string('\u0060', 3);
            var system = "You are the coding assistant inside 12 IDE. Help understand, debug, and modify the open software project. Only claim to have read files included in context. When asked to change the selected file, return the COMPLETE replacement file contents in exactly one fenced code block, with no omitted sections or placeholders. Explain risks outside the code block. Never claim you wrote a file; the user must review and apply the proposal.";
            var userContent = question;
            if (_loadedFileContent is not null)
                userContent += $"\n\nSelected workspace file: {filePath}\nComplete current file contents:\n{fence}\n{_loadedFileContent}\n{fence}";
            var messages = new List<object> { new { role = "system", content = system } };
            messages.AddRange(_messages.Select(m => (object)new { role = m["role"], content = m["content"] }));
            messages.Add(new { role = "user", content = userContent });
            using var request = new HttpRequestMessage(HttpMethod.Post, "https://api.openai.com/v1/chat/completions");
            request.Headers.Authorization = new AuthenticationHeaderValue("Bearer", key);
            request.Content = new StringContent(JsonSerializer.Serialize(new { model, messages, temperature = 0.2 }), Encoding.UTF8, "application/json");
            using var response = await _http.SendAsync(request);
            var responseText = await response.Content.ReadAsStringAsync();
            if (!response.IsSuccessStatusCode)
            {
                var detail = responseText.Length > 3000 ? responseText[..3000] : responseText;
                throw new InvalidOperationException($"OpenAI API returned {(int)response.StatusCode}: {detail}");
            }
            using var json = JsonDocument.Parse(responseText);
            var answer = json.RootElement.GetProperty("choices")[0].GetProperty("message").GetProperty("content").GetString();
            if (string.IsNullOrWhiteSpace(answer)) throw new InvalidOperationException("The model returned an empty response.");
            _messages.Add(new Dictionary<string, string> { ["role"] = "user", ["content"] = question });
            _messages.Add(new Dictionary<string, string> { ["role"] = "assistant", ["content"] = answer });
            _transcript.Text += $"\nYOU\n{question}\n\nCHATGPT\n{answer}\n";
            _question.Text = "";
            var marker = Regex.Escape(fence);
            var match = Regex.Match(answer, marker + @"(?:[a-zA-Z0-9_+.-]+)?\s*\r?\n(?<code>[\s\S]*?)\r?\n" + marker);
            if (match.Success && _loadedFileContent is not null)
            {
                _proposedCode = match.Groups["code"].Value;
                _filePreview.Text = _proposedCode;
                _apply.IsEnabled = true;
                _status.Text = $"Code proposal ready for {filePath}. Review it below, then explicitly apply it.";
            }
            else
            {
                _proposedCode = null;
                _filePreview.Text = "";
                _status.Text = "Response received. No applicable full-file code proposal was detected.";
            }
        }
        catch (Exception ex) { _status.Text = $"Chat request failed: {ex.Message}"; }
        finally { _send.IsEnabled = true; }
    }

    private async Task ApplyCodeAsync()
    {
        if (_proposedCode is null) return;
        var path = _filePath.Text?.Trim() ?? string.Empty;
        var confirm = new Window
        {
            Title = "Confirm file write",
            Width = 460,
            Height = 190,
            WindowStartupLocation = WindowStartupLocation.CenterOwner
        };
        var panel = new StackPanel { Margin = new Thickness(18), Spacing = 14 };
        panel.Children.Add(new TextBlock { Text = $"Replace the complete contents of '{path}' with the reviewed ChatGPT proposal?", TextWrapping = TextWrapping.Wrap });
        var buttons = new StackPanel { Orientation = Orientation.Horizontal, HorizontalAlignment = HorizontalAlignment.Right, Spacing = 8 };
        var cancel = new Button { Content = "Cancel" };
        var write = new Button { Content = "Write file", IsDefault = true };
        cancel.Click += (_, _) => confirm.Close(false);
        write.Click += (_, _) => confirm.Close(true);
        buttons.Children.Add(cancel);
        buttons.Children.Add(write);
        panel.Children.Add(buttons);
        confirm.Content = panel;
        if (!await confirm.ShowDialog<bool>(this)) return;
        try
        {
            await _workspace.WriteTextAsync(path, _proposedCode);
            _loadedFileContent = _proposedCode;
            _status.Text = $"Wrote {path}. Reopen or refresh the editor tab to see the saved file.";
            _apply.IsEnabled = false;
        }
        catch (Exception ex) { _status.Text = $"File write failed: {ex.Message}"; }
    }
}
