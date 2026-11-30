using System.Diagnostics;
using Avalonia;
using Avalonia.Controls;
using Avalonia.Layout;
using Avalonia.Media;
using _12.Core.Adapters;
using _12.Core.Build;

namespace _12.Desktop;

public sealed class BuildResultsWindow : Window
{
    private readonly IReadOnlyList<BuildArtifact> _artifacts;
    private readonly ListBox _list = new();
    private readonly TextBlock _details = new();
    private readonly Button _useForInstall = new() { Content = "Use APK for Install", IsEnabled = false };
    private readonly Action<BuildArtifact>? _onUseApk;

    public BuildResultsWindow(IReadOnlyList<BuildArtifact> artifacts, BuildResult result, string profile, Action<BuildArtifact>? onUseApk = null)
    {
        _artifacts = artifacts;
        _onUseApk = onUseApk;
        Title = "12 — Build Results";
        Width = 820;
        Height = 560;
        MinWidth = 620;
        MinHeight = 420;
        Background = Brush.Parse("#10141D");
        WindowStartupLocation = WindowStartupLocation.CenterOwner;

        var status = new TextBlock
        {
            Text = $"{(result.Succeeded ? "BUILD SUCCEEDED" : "BUILD FAILED")}  ·  Profile: {profile}  ·  {result.Duration.TotalSeconds:F1}s  ·  Exit: {result.ExitCode?.ToString() ?? "unknown"}",
            Foreground = Brush.Parse(result.Succeeded ? "#75D6A3" : "#FF9A9A"),
            FontWeight = FontWeight.Bold,
            Margin = new Thickness(0, 0, 0, 8)
        };
        var error = new TextBlock
        {
            Text = result.Error ?? string.Empty,
            Foreground = Brush.Parse("#D7A6A6"),
            TextWrapping = TextWrapping.Wrap,
            Margin = new Thickness(0, 0, 0, 8)
        };
        _list.ItemsSource = artifacts.Select(FormatArtifact).ToArray();
        _list.SelectionChanged += (_, _) => UpdateDetails();
        _list.Background = Brush.Parse("#151B26");
        _list.Foreground = Brush.Parse("#D7E0EF");
        _list.MinHeight = 180;
        _details.Text = artifacts.Count == 0
            ? "No recognized build outputs were found in the configured output locations."
            : "Select an artifact to inspect its path and metadata.";
        _details.Foreground = Brush.Parse("#9AAAC2");
        _details.TextWrapping = TextWrapping.Wrap;

        var copy = new Button { Content = "Copy path", IsEnabled = false };
        var open = new Button { Content = "Open containing folder", IsEnabled = false };
        copy.Click += async (_, _) =>
        {
            if (SelectedArtifact() is { } artifact && TopLevel.GetTopLevel(this)?.Clipboard is { } clipboard)
                await clipboard.SetTextAsync(artifact.FullPath);
        };
        open.Click += (_, _) =>
        {
            if (SelectedArtifact() is { } artifact)
                OpenContainingFolder(artifact);
        };
        _list.SelectionChanged += (_, _) =>
        {
            var selected = SelectedArtifact();
            copy.IsEnabled = selected is not null;
            open.IsEnabled = selected is not null;
            _useForInstall.IsEnabled = selected?.Kind == BuildArtifactKind.AndroidApk && _onUseApk is not null;
        };
        _useForInstall.Click += (_, _) =>
        {
            if (SelectedArtifact() is { Kind: BuildArtifactKind.AndroidApk } artifact)
            {
                _onUseApk?.Invoke(artifact);
                Close();
            }
        };

        var buttons = new StackPanel
        {
            Orientation = Orientation.Horizontal,
            HorizontalAlignment = HorizontalAlignment.Right,
            Spacing = 8,
            Children = { _useForInstall, copy, open, new Button { Content = "Close" } }
        };
        var close = buttons.Children.OfType<Button>().Last();
        close.Click += (_, _) => Close();

        Content = new Border
        {
            Padding = new Thickness(18),
            Child = new StackPanel
            {
                Spacing = 8,
                Children =
                {
                    new TextBlock { Text = "BUILD RESULTS", Foreground = Brush.Parse("#8FA0BA"), FontSize = 11, FontWeight = FontWeight.Bold },
                    status,
                    error,
                    new TextBlock { Text = $"Artifacts found: {artifacts.Count}", Foreground = Brush.Parse("#D7E0EF"), FontWeight = FontWeight.SemiBold },
                    _list,
                    _details,
                    buttons
                }
            }
        };
    }

    private BuildArtifact? SelectedArtifact()
    {
        var index = _list.SelectedIndex;
        return index >= 0 && index < _artifacts.Count ? _artifacts[index] : null;
    }

    private void UpdateDetails()
    {
        if (SelectedArtifact() is not { } artifact) return;
        var size = artifact.IsDirectory ? "Directory" : $"{artifact.SizeBytes:N0} bytes";
        _details.Text = $"{artifact.FullPath}{Environment.NewLine}{artifact.Kind}  ·  {size}  ·  Modified {artifact.LastModified.ToLocalTime():g}";
    }

    private static string FormatArtifact(BuildArtifact artifact)
    {
        var kind = artifact.Kind.ToString();
        var size = artifact.IsDirectory ? "directory" : $"{artifact.SizeBytes:N0} B";
        return $"{kind}  ·  {artifact.Name}  ·  {size}";
    }

    private static void OpenContainingFolder(BuildArtifact artifact)
    {
        var folder = artifact.IsDirectory ? artifact.FullPath : Path.GetDirectoryName(artifact.FullPath);
        if (string.IsNullOrWhiteSpace(folder) || !Directory.Exists(folder)) return;
        var (file, args) = OperatingSystem.IsWindows()
            ? ("explorer", new[] { folder })
            : OperatingSystem.IsMacOS()
                ? ("open", new[] { folder })
                : ("xdg-open", new[] { folder });
        Process.Start(new ProcessStartInfo
        {
            FileName = file,
            UseShellExecute = false,
            ArgumentList = { args[0] }
        });
    }
}
