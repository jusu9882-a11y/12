using Avalonia;
using Avalonia.Controls;
using Avalonia.Layout;
using Avalonia.Media;
using _12.Core.Git;

namespace _12.Desktop;

public sealed class GitConflictResolutionWindow : Window
{
    private readonly GitRepositoryService _git;
    private readonly ComboBox _files = new() { MinWidth = 280 };
    private readonly TextBox _content = new()
    {
        AcceptsReturn = true,
        AcceptsTab = true,
        TextWrapping = TextWrapping.NoWrap,
        HorizontalScrollBarVisibility = Avalonia.Controls.Primitives.ScrollBarVisibility.Auto,
        VerticalScrollBarVisibility = Avalonia.Controls.Primitives.ScrollBarVisibility.Auto,
        FontFamily = new FontFamily("Cascadia Code,Consolas,monospace"),
        FontSize = 12
    };
    private readonly TextBlock _status = new() { TextWrapping = TextWrapping.Wrap, Foreground = Brush.Parse("#A9B9D0") };
    private IReadOnlyList<GitConflictVersions> _conflicts = [];
    private GitConflictVersions? _selected;

    public GitConflictResolutionWindow(GitRepositoryService git)
    {
        _git = git ?? throw new ArgumentNullException(nameof(git));
        Title = "12 · Git Conflict Resolution";
        Width = 1000;
        Height = 720;
        MinWidth = 700;
        MinHeight = 480;
        Background = Brush.Parse("#10141D");

        var chooseOurs = new Button { Content = "Use Current Branch (Ours)" };
        var chooseTheirs = new Button { Content = "Use Incoming Branch (Theirs)" };
        var stage = new Button { Content = "Save Resolution & Stage", Background = Brush.Parse("#526BFF"), Foreground = Brushes.White };
        var refresh = new Button { Content = "Refresh Conflicts" };
        var header = new StackPanel { Orientation = Orientation.Horizontal, Spacing = 8 };
        header.Children.Add(new TextBlock { Text = "CONFLICTED FILE", VerticalAlignment = VerticalAlignment.Center, Foreground = Brush.Parse("#9AAAC2") });
        header.Children.Add(_files);
        header.Children.Add(refresh);
        var actions = new StackPanel { Orientation = Orientation.Horizontal, Spacing = 8 };
        actions.Children.Add(chooseOurs);
        actions.Children.Add(chooseTheirs);
        actions.Children.Add(stage);
        var layout = new Grid { RowDefinitions = new RowDefinitions("Auto,*,Auto,Auto"), Margin = new Thickness(14), RowSpacing = 10 };
        layout.Children.Add(header);
        Grid.SetRow(_content, 1); layout.Children.Add(_content);
        Grid.SetRow(actions, 2); layout.Children.Add(actions);
        Grid.SetRow(_status, 3); layout.Children.Add(_status);
        Content = layout;

        _files.SelectionChanged += (_, _) => LoadSelectedConflict();
        chooseOurs.Click += (_, _) => SetVersion(_selected?.Ours, "Current branch version is unavailable (for example, an add/delete conflict).");
        chooseTheirs.Click += (_, _) => SetVersion(_selected?.Theirs, "Incoming branch version is unavailable (for example, an add/delete conflict).");
        refresh.Click += async (_, _) => await RefreshConflictsAsync();
        stage.Click += async (_, _) => await SaveAndStageAsync();
        Opened += async (_, _) => await RefreshConflictsAsync();
    }

    private async Task RefreshConflictsAsync()
    {
        try
        {
            _conflicts = await _git.GetConflictVersionsAsync();
            _files.ItemsSource = _conflicts.Select(item => item.Path).ToArray();
            if (_conflicts.Count == 0)
            {
                _selected = null;
                _content.Text = string.Empty;
                _content.IsEnabled = false;
                _status.Text = "No unresolved conflicts remain. If all files are staged, create the merge commit from Source Control.";
                return;
            }
            _files.SelectedIndex = 0;
            _content.IsEnabled = true;
            _status.Text = $"{_conflicts.Count} unresolved file(s). Edit the result below or choose one side, then save and stage.";
        }
        catch (Exception ex) { _status.Text = $"Could not load conflicts · {ex.Message}"; }
    }

    private void LoadSelectedConflict()
    {
        var path = _files.SelectedItem?.ToString();
        _selected = _conflicts.FirstOrDefault(item => string.Equals(item.Path, path, StringComparison.Ordinal));
        if (_selected is null) return;
        _content.Text = _selected.Ours is not null && _selected.Theirs is not null
            ? BuildConflictPreview(_selected.Ours, _selected.Theirs)
            : _selected.Ours ?? _selected.Theirs ?? string.Empty;
        _status.Text = $"Editing {_selected.Path}. Conflict markers in the preview are explanatory; remove/resolve them before staging.";
    }

    private static string BuildConflictPreview(string ours, string theirs)
    {
        var left = ours.EndsWith('\n') ? ours : ours + Environment.NewLine;
        var right = theirs.EndsWith('\n') ? theirs : theirs + Environment.NewLine;
        return $"<<<<<<< CURRENT BRANCH{Environment.NewLine}{left}======={Environment.NewLine}{right}>>>>>>> INCOMING BRANCH{Environment.NewLine}";
    }

    private void SetVersion(string? version, string unavailableMessage)
    {
        if (_selected is null) return;
        if (version is null) { _status.Text = unavailableMessage; return; }
        _content.Text = version;
        _status.Text = "Selected version loaded. Review it, then save and stage.";
    }

    private async Task SaveAndStageAsync()
    {
        if (_selected is null) return;
        try
        {
            await _git.ResolveConflictAsync(_selected.Path, _content.Text ?? string.Empty);
            _status.Text = $"Resolved and staged · {_selected.Path}";
            await RefreshConflictsAsync();
        }
        catch (Exception ex) { _status.Text = $"Resolution was not staged · {ex.Message}"; }
    }
}
