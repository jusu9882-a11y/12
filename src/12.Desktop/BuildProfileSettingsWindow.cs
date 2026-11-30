using Avalonia;
using Avalonia.Controls;
using Avalonia.Layout;
using Avalonia.Media;
using _12.Core.Projects;

namespace _12.Desktop;

public sealed class BuildProfileSettingsWindow : Window
{
    private readonly Dictionary<string, BuildProfile> _profiles;
    private readonly ComboBox _selector = new();
    private readonly TextBox _name = new();
    private readonly TextBox _configuration = new();
    private readonly TextBox _platform = new();
    private readonly TextBox _arguments = new();
    private readonly TextBlock _status = new();
    private string? _selectedKey;
    private bool _loading;

    public BuildProfileSettingsWindow(IReadOnlyDictionary<string, BuildProfile> profiles)
    {
        _profiles = profiles.ToDictionary(pair => pair.Key, pair => pair.Value, StringComparer.OrdinalIgnoreCase);
        Title = "12 · Build Profiles";
        Width = 620;
        Height = 680;
        MinWidth = 500;
        MinHeight = 560;
        WindowStartupLocation = WindowStartupLocation.CenterOwner;
        Background = Brush.Parse("#10141D");

        var body = new StackPanel { Spacing = 12, Margin = new Thickness(20) };
        body.Children.Add(new TextBlock
        {
            Text = "BUILD PROFILE MANAGER",
            FontSize = 12,
            FontWeight = FontWeight.Bold,
            Foreground = Brush.Parse("#9AAAC2")
        });
        body.Children.Add(new TextBlock
        {
            Text = "Profiles are project-specific. Select one before building. Arguments are entered one per line and passed directly to the native build tool, not through a shell.",
            TextWrapping = TextWrapping.Wrap,
            Foreground = Brush.Parse("#C8D4E6"),
            FontSize = 12
        });

        var selectorRow = new Grid { ColumnDefinitions = new ColumnDefinitions("*,Auto,Auto") };
        _selector.MinWidth = 180;
        _selector.SelectionChanged += (_, _) =>
        {
            if (_loading) return;
            var next = _selector.SelectedItem?.ToString();
            if (string.IsNullOrWhiteSpace(next) || next.Equals(_selectedKey, StringComparison.OrdinalIgnoreCase)) return;
            if (!SaveCurrent()) { SelectKey(_selectedKey); return; }
            LoadProfile(next);
        };
        Grid.SetColumn(_selector, 0);
        selectorRow.Children.Add(_selector);
        var add = new Button { Content = "New", Padding = new Thickness(12, 6), Margin = new Thickness(6, 0, 0, 0) };
        add.Click += (_, _) => AddProfile();
        Grid.SetColumn(add, 1);
        selectorRow.Children.Add(add);
        var delete = new Button { Content = "Delete", Padding = new Thickness(12, 6), Margin = new Thickness(6, 0, 0, 0) };
        delete.Click += (_, _) => DeleteProfile();
        Grid.SetColumn(delete, 2);
        selectorRow.Children.Add(delete);
        body.Children.Add(selectorRow);

        AddField(body, "PROFILE NAME", _name, "e.g. debug, release, staging");
        AddField(body, "BUILD CONFIGURATION", _configuration, "Debug, Release, Development, Shipping");
        AddField(body, "TARGET PLATFORM (optional)", _platform, "e.g. Android, Win64, StandaloneLinux64");
        var argumentPanel = new StackPanel { Spacing = 5 };
        argumentPanel.Children.Add(new TextBlock { Text = "ADDITIONAL BUILD ARGUMENTS · ONE PER LINE", Foreground = Brush.Parse("#C8D4E6"), FontSize = 11, FontWeight = FontWeight.Bold });
        _arguments.AcceptsReturn = true;
        _arguments.TextWrapping = TextWrapping.NoWrap;
        _arguments.Height = 150;
        _arguments.FontFamily = FontFamily.Parse("Cascadia Code,Consolas,monospace");
        _arguments.Watermark = "-DExampleFlag=true";
        argumentPanel.Children.Add(_arguments);
        body.Children.Add(argumentPanel);

        _status.Foreground = Brush.Parse("#E4B86A");
        _status.FontSize = 11;
        _status.TextWrapping = TextWrapping.Wrap;
        body.Children.Add(_status);

        var actions = new StackPanel { Orientation = Orientation.Horizontal, HorizontalAlignment = HorizontalAlignment.Right, Spacing = 8 };
        var cancel = new Button { Content = "Cancel", Padding = new Thickness(16, 8) };
        cancel.Click += (_, _) => Close(null);
        var save = new Button { Content = "Save profiles", Padding = new Thickness(16, 8), Background = Brush.Parse("#526BFF"), Foreground = Brushes.White };
        save.Click += (_, _) =>
        {
            if (!SaveCurrent()) return;
            if (_profiles.Count == 0) { _status.Text = "At least one build profile is required."; return; }
            Close(new Dictionary<string, BuildProfile>(_profiles, StringComparer.OrdinalIgnoreCase));
        };
        actions.Children.Add(cancel);
        actions.Children.Add(save);
        body.Children.Add(actions);

        Content = new Border
        {
            Background = Brush.Parse("#151B26"),
            BorderBrush = Brush.Parse("#2A3547"),
            BorderThickness = new Thickness(1),
            CornerRadius = new CornerRadius(10),
            Margin = new Thickness(12),
            Child = new ScrollViewer { VerticalScrollBarVisibility = Avalonia.Controls.Primitives.ScrollBarVisibility.Auto, Content = body }
        };

        RefreshSelector();
        var initial = _profiles.Keys.FirstOrDefault(key => key.Equals("debug", StringComparison.OrdinalIgnoreCase)) ?? _profiles.Keys.FirstOrDefault();
        if (initial is not null) LoadProfile(initial);
        else AddProfile();
    }

    private static void AddField(StackPanel parent, string label, TextBox input, string hint)
    {
        var panel = new StackPanel { Spacing = 4 };
        panel.Children.Add(new TextBlock { Text = label, Foreground = Brush.Parse("#C8D4E6"), FontSize = 11, FontWeight = FontWeight.Bold });
        input.Watermark = hint;
        panel.Children.Add(input);
        parent.Children.Add(panel);
    }

    private void AddProfile()
    {
        if (!SaveCurrent()) return;
        var key = "custom";
        var suffix = 1;
        while (_profiles.ContainsKey(key)) key = $"custom-{suffix++}";
        _profiles.Add(key, new BuildProfile());
        RefreshSelector();
        LoadProfile(key);
    }

    private void DeleteProfile()
    {
        if (_selectedKey is null) return;
        _profiles.Remove(_selectedKey);
        _selectedKey = null;
        RefreshSelector();
        var next = _profiles.Keys.FirstOrDefault();
        if (next is not null) LoadProfile(next);
        else ClearFields();
        _status.Text = _profiles.Count == 0 ? "Create a profile before saving." : "Profile deleted from this editing session.";
    }

    private bool SaveCurrent()
    {
        if (_selectedKey is null) return true;
        var key = _name.Text?.Trim() ?? "";
        if (string.IsNullOrWhiteSpace(key) || key.Length > 64 || key.Contains('\n') || key.Contains('\r'))
        {
            _status.Text = "Profile name is required and must be 64 characters or fewer.";
            return false;
        }
        var configuration = _configuration.Text?.Trim() ?? "";
        if (string.IsNullOrWhiteSpace(configuration))
        {
            _status.Text = "Build configuration is required (for example Debug or Release).";
            return false;
        }
        if (_profiles.TryGetValue(key, out _) && !_selectedKey.Equals(key, StringComparison.OrdinalIgnoreCase))
        {
            _status.Text = $"A profile named '{key}' already exists.";
            return false;
        }

        var arguments = (_arguments.Text ?? "")
            .Split(new[] { "\r\n", "\n" }, StringSplitOptions.RemoveEmptyEntries | StringSplitOptions.TrimEntries);
        _profiles.Remove(_selectedKey);
        _profiles[key] = new BuildProfile
        {
            Configuration = configuration,
            Platform = _platform.Text?.Trim() ?? "",
            Arguments = arguments
        };
        _selectedKey = key;
        RefreshSelector();
        return true;
    }

    private void LoadProfile(string key)
    {
        if (!_profiles.TryGetValue(key, out var profile)) return;
        _selectedKey = key;
        _loading = true;
        _name.Text = key;
        _configuration.Text = profile.Configuration;
        _platform.Text = profile.Platform;
        _arguments.Text = string.Join(Environment.NewLine, profile.Arguments);
        _selector.SelectedItem = key;
        _loading = false;
        _status.Text = "";
    }

    private void ClearFields()
    {
        _loading = true;
        _name.Text = "";
        _configuration.Text = "Debug";
        _platform.Text = "";
        _arguments.Text = "";
        _loading = false;
    }

    private void RefreshSelector()
    {
        _loading = true;
        _selector.Items.Clear();
        foreach (var key in _profiles.Keys.OrderBy(key => key, StringComparer.OrdinalIgnoreCase))
            _selector.Items.Add(key);
        _selector.SelectedItem = _selectedKey;
        _loading = false;
    }

    private void SelectKey(string? key)
    {
        _loading = true;
        _selector.SelectedItem = key;
        _loading = false;
    }
}
