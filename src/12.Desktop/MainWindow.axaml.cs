using Avalonia.Controls;
using Avalonia.Interactivity;
using Avalonia.Platform.Storage;
using _12.Core.Projects;
using _12.Core.Workspace;

namespace _12.Desktop;

public sealed partial class MainWindow : Window
{
    public MainWindow() => InitializeComponent();

    private async void OpenProject_Click(object? sender, RoutedEventArgs e)
    {
        var folders = await StorageProvider.OpenFolderPickerAsync(new FolderPickerOpenOptions { Title = "Open native project", AllowMultiple = false });
        if (folders.Count == 0 || !folders[0].TryGetLocalPath(out var path) || path is null) return;
        try
        {
            var discovered = ProjectDiscovery.Discover(path);
            var target = discovered.FirstOrDefault(p => string.Equals(Path.GetFullPath(p.RootPath), Path.GetFullPath(path), OperatingSystem.IsWindows() ? StringComparison.OrdinalIgnoreCase : StringComparison.Ordinal));
            var projectRoot = target?.RootPath ?? path;
            var configPath = Path.Combine(projectRoot, "12.project.json");
            ProjectConfiguration configuration;
            if (File.Exists(configPath)) configuration = ProjectConfiguration.Load(configPath);
            else
            {
                var type = target?.Target switch { ProjectTarget.AndroidNative => "android-native", ProjectTarget.Unreal => "unreal", ProjectTarget.Unity => "unity", _ => "" };
                configuration = new ProjectConfiguration { Project = new ProjectMetadata { Name = Path.GetFileName(projectRoot), Target = type, Root = "." } };
                await configuration.SaveAsync(configPath);
            }
            StatusText.Text = $"Workspace loaded · {configuration.Project.Name} · {configuration.Project.Target}";
            await new ContentDialog { Title = "Project opened", Content = $"Project: {configuration.Project.Name}\nTarget: {(string.IsNullOrWhiteSpace(configuration.Project.Target) ? "Not detected" : configuration.Project.Target)}\nRoot: {projectRoot}\n\n12.project.json is stored alongside the native project files.", CloseButtonText = "OK" }.ShowAsync(new Window());
        }
        catch (Exception ex)
        {
            StatusText.Text = "Project open failed";
            await new ContentDialog { Title = "Unable to open project", Content = ex.Message, CloseButtonText = "Close" }.ShowAsync(this);
        }
    }

    private void InitializeComponent() => Avalonia.Markup.Xaml.AvaloniaXamlLoader.Load(this);
}
