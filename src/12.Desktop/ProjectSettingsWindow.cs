using Avalonia;
using Avalonia.Controls;
using Avalonia.Layout;
using Avalonia.Media;
using _12.Core.Projects;

namespace _12.Desktop;

public sealed class ProjectSettingsWindow : Window
{
    private readonly TextBox _name;
    private readonly ComboBox _target;
    private readonly TextBlock _validationText;
    private readonly TextBox _description;
    private readonly TextBox _defaultDevice;
    private readonly CheckBox _autoDeploy;
    private readonly ProjectConfiguration _original;

    public ProjectSettingsWindow(ProjectConfiguration configuration)
    {
        _original = configuration;
        Title = "12 · Project Settings";
        Width = 620;
        SizeToContent = SizeToContent.Height;
        MinWidth = 520;
        CanResize = false;
        WindowStartupLocation = WindowStartupLocation.CenterOwner;
        Background = Brush.Parse("#10141D");

        var content = new StackPanel { Spacing = 12, Margin = new Thickness(20) };
        content.Children.Add(new TextBlock { Text = "PROJECT CONFIGURATION", Foreground = Brush.Parse("#9AAAC2"), FontSize = 11, FontWeight = FontWeight.Bold });
        content.Children.Add(new TextBlock { Text = "Edit workspace metadata and deployment defaults. Build profiles, toolchains, language servers, and other settings are preserved.", Foreground = Brush.Parse("#C8D4E6"), FontSize = 12, TextWrapping = TextWrapping.Wrap });

        _name = AddTextField(content, "Project name", configuration.Project.Name);
        _target = new ComboBox { ItemsSource = new[] { "android-native", "unreal", "unity" }, SelectedItem = configuration.Project.Target, HorizontalAlignment = HorizontalAlignment.Stretch };
        AddField(content, "Native project target", _target);
        _description = AddTextField(content, "Description", configuration.Project.Description);
        AddSection(content, "DEPLOYMENT DEFAULTS");
        _defaultDevice = AddTextField(content, "Default Android device ID (optional)", configuration.Deployment.DefaultDevice);
        _autoDeploy = new CheckBox { Content = "Enable automatic deployment after a successful build", IsChecked = configuration.Deployment.AutoDeploy, Foreground = Brush.Parse("#C8D4E6") };
        content.Children.Add(_autoDeploy);
        _validationText = new TextBlock { Foreground = Brush.Parse("#E2A0A0"), FontSize = 11, TextWrapping = TextWrapping.Wrap };
        content.Children.Add(_validationText);

        var actions = new StackPanel { Orientation = Orientation.Horizontal, HorizontalAlignment = HorizontalAlignment.Right, Spacing = 8 };
        var cancel = new Button { Content = "Cancel", Padding = new Thickness(16, 8) };
        var save = new Button { Content = "Save project settings", Padding = new Thickness(16, 8), Background = Brush.Parse("#526BFF"), Foreground = Brushes.White };
        cancel.Click += (_, _) => Close(null);
        save.Click += (_, _) => Save();
        actions.Children.Add(cancel);
        actions.Children.Add(save);
        content.Children.Add(actions);

        Content = new Border
        {
            Background = Brush.Parse("#151B26"), BorderBrush = Brush.Parse("#2A3547"),
            BorderThickness = new Thickness(1), CornerRadius = new CornerRadius(10), Margin = new Thickness(12),
            Child = new ScrollViewer { VerticalScrollBarVisibility = Avalonia.Controls.Primitives.ScrollBarVisibility.Auto, Content = content }
        };
    }

    private static void AddSection(StackPanel parent, string text)
        => parent.Children.Add(new TextBlock { Text = text, Foreground = Brush.Parse("#8FA0BA"), FontSize = 11, FontWeight = FontWeight.Bold, Margin = new Thickness(0, 8, 0, 0) });

    private static TextBox AddTextField(StackPanel parent, string label, string value)
    {
        var input = new TextBox { Text = value, HorizontalAlignment = HorizontalAlignment.Stretch };
        AddField(parent, label, input);
        return input;
    }

    private static void AddField(StackPanel parent, string label, Control input)
    {
        parent.Children.Add(new TextBlock { Text = label, Foreground = Brush.Parse("#C8D4E6"), FontSize = 11 });
        parent.Children.Add(input);
    }

    private void Save()
    {
        var name = _name.Text?.Trim() ?? string.Empty;
        var target = _target.SelectedItem?.ToString() ?? string.Empty;
        if (string.IsNullOrWhiteSpace(name))
        {
            _validationText.Text = "Project name is required.";
            return;
        }
        if (!new[] { "android-native", "unreal", "unity" }.Contains(target, StringComparer.OrdinalIgnoreCase))
        {
            _validationText.Text = "Select a supported native project target.";
            return;
        }

        var updated = _original with
        {
            Project = _original.Project with
            {
                Name = name,
                Target = target,
                Description = _description.Text?.Trim() ?? string.Empty
            },
            Deployment = _original.Deployment with
            {
                DefaultDevice = _defaultDevice.Text?.Trim() ?? string.Empty,
                AutoDeploy = _autoDeploy.IsChecked == true
            }
        };
        Close(updated);
    }
}
