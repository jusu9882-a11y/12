using Avalonia;
using Avalonia.Controls;
using Avalonia.Layout;
using Avalonia.Media;
using Avalonia.Platform.Storage;
using _12.Core.Projects;

namespace _12.Desktop;

public sealed class ToolchainSettingsWindow : Window
{
    private readonly Dictionary<string, TextBox> _fields = new(StringComparer.Ordinal);

    public ToolchainSettingsWindow(ToolchainConfiguration configuration)
    {
        Title = "12 · Toolchain Settings";
        Width = 720;
        Height = 780;
        MinWidth = 560;
        MinHeight = 620;
        WindowStartupLocation = WindowStartupLocation.CenterOwner;
        Background = Brush.Parse("#10141D");

        var content = new StackPanel { Spacing = 12, Margin = new Thickness(20) };
        content.Children.Add(new TextBlock
        {
            Text = "PROJECT TOOLCHAINS",
            FontSize = 12,
            FontWeight = FontWeight.Bold,
            Foreground = Brush.Parse("#9AAAC2")
        });
        content.Children.Add(new TextBlock
        {
            Text = "Configure the SDKs and engine executables used by this project. Blank values allow 12 to use supported environment variables and PATH lookup.",
            TextWrapping = TextWrapping.Wrap,
            Foreground = Brush.Parse("#C8D4E6"),
            FontSize = 12
        });

        AddSection(content, "ANDROID");
        AddPathField(content, "Android SDK directory", "androidSdk", configuration.Android.SdkPath, true);
        AddPathField(content, "Android NDK directory (optional)", "androidNdk", configuration.Android.NdkPath, true);
        AddPathField(content, "ADB executable (optional)", "adb", configuration.Android.AdbPath, false);
        AddPathField(content, "Java JDK home directory", "javaHome", configuration.Android.JavaHome, true);
        AddPathField(content, "Gradle executable (optional)", "gradle", configuration.Android.GradlePath, false);

        AddSection(content, "UNREAL ENGINE");
        AddPathField(content, "Unreal Engine root directory", "unrealRoot", configuration.Unreal.EnginePath, true);
        AddPathField(content, "UnrealBuildTool executable (optional)", "ubt", configuration.Unreal.UnrealBuildToolPath, false);
        AddPathField(content, "RunUAT launcher (optional)", "runUat", configuration.Unreal.RunUATPath, false);

        AddSection(content, "UNITY");
        AddPathField(content, "Unity Editor executable or install directory", "unity", configuration.Unity.EditorPath, false);

        var actions = new StackPanel
        {
            Orientation = Orientation.Horizontal,
            HorizontalAlignment = HorizontalAlignment.Right,
            Spacing = 8,
            Margin = new Thickness(0, 8, 0, 0)
        };
        var cancel = new Button { Content = "Cancel", Padding = new Thickness(16, 8) };
        cancel.Click += (_, _) => Close(null);
        var save = new Button { Content = "Save toolchains", Padding = new Thickness(16, 8), Background = Brush.Parse("#526BFF"), Foreground = Brushes.White };
        save.Click += (_, _) => Close(CreateConfiguration(configuration));
        actions.Children.Add(cancel);
        actions.Children.Add(save);
        content.Children.Add(actions);

        Content = new Border
        {
            Background = Brush.Parse("#151B26"),
            BorderBrush = Brush.Parse("#2A3547"),
            BorderThickness = new Thickness(1),
            CornerRadius = new CornerRadius(10),
            Margin = new Thickness(12),
            Child = new ScrollViewer
            {
                VerticalScrollBarVisibility = Avalonia.Controls.Primitives.ScrollBarVisibility.Auto,
                Content = content
            }
        };
    }

    private static void AddSection(StackPanel parent, string title)
    {
        parent.Children.Add(new Border
        {
            BorderBrush = Brush.Parse("#2A3547"),
            BorderThickness = new Thickness(0, 0, 0, 1),
            Padding = new Thickness(0, 8, 0, 6),
            Child = new TextBlock
            {
                Text = title,
                Foreground = Brush.Parse("#8FA0BA"),
                FontSize = 11,
                FontWeight = FontWeight.Bold
            }
        });
    }

    private void AddPathField(StackPanel parent, string label, string key, string value, bool directory)
    {
        var field = new StackPanel { Spacing = 4 };
        field.Children.Add(new TextBlock
        {
            Text = label,
            Foreground = Brush.Parse("#C8D4E6"),
            FontSize = 11
        });

        var row = new Grid { ColumnDefinitions = new ColumnDefinitions("*,Auto") };
        var input = new TextBox
        {
            Text = value,
            Watermark = "Leave blank to use automatic detection",
            MinWidth = 360,
            Margin = new Thickness(0, 0, 6, 0),
            HorizontalAlignment = HorizontalAlignment.Stretch
        };
        var browse = new Button { Content = "Browse…", Padding = new Thickness(10, 5) };
        browse.Click += async (_, _) => await BrowseAsync(input, directory);
        Grid.SetColumn(browse, 1);
        row.Children.Add(input);
        row.Children.Add(browse);
        field.Children.Add(row);
        parent.Children.Add(field);
        _fields.Add(key, input);
    }

    private async Task BrowseAsync(TextBox input, bool directory)
    {
        if (directory)
        {
            var folders = await StorageProvider.OpenFolderPickerAsync(new FolderPickerOpenOptions
            {
                Title = "Select toolchain directory",
                AllowMultiple = false
            });
            var path = folders.FirstOrDefault()?.TryGetLocalPath();
            if (!string.IsNullOrWhiteSpace(path)) input.Text = path;
            return;
        }

        var files = await StorageProvider.OpenFilePickerAsync(new FilePickerOpenOptions
        {
            Title = "Select toolchain executable",
            AllowMultiple = false
        });
        var file = files.FirstOrDefault()?.TryGetLocalPath();
        if (!string.IsNullOrWhiteSpace(file)) input.Text = file;
    }

    private ToolchainConfiguration CreateConfiguration(ToolchainConfiguration original)
    {
        string Value(string key) => _fields[key].Text?.Trim() ?? string.Empty;
        return new ToolchainConfiguration
        {
            Android = original.Android with
            {
                SdkPath = Value("androidSdk"),
                NdkPath = Value("androidNdk"),
                AdbPath = Value("adb"),
                JavaHome = Value("javaHome"),
                GradlePath = Value("gradle")
            },
            Unreal = original.Unreal with
            {
                EnginePath = Value("unrealRoot"),
                UnrealBuildToolPath = Value("ubt"),
                RunUATPath = Value("runUat")
            },
            Unity = original.Unity with { EditorPath = Value("unity") }
        };
    }
}
