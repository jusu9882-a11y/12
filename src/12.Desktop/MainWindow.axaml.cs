using Avalonia.Controls;
using Avalonia.Interactivity;
using Avalonia.Platform.Storage;
using _12.Core.Adapters;
using _12.Core.Processes;
using _12.Core.Projects;
using _12.Core.Workspace;
using _12.Adapters.Android;
using _12.Adapters.Unreal;
using _12.Adapters.Unity;

namespace _12.Desktop;

public sealed partial class MainWindow : Window
{
    private ProjectContext? _activeProject;
    private CancellationTokenSource? _buildCancellation;

    public MainWindow() => InitializeComponent();

    private async void OpenProject_Click(object? sender, RoutedEventArgs e)
    {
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
            ProjectConfiguration configuration;
            if (File.Exists(configPath)) configuration = ProjectConfiguration.Load(configPath);
            else
            {
                var type = target?.Target switch { ProjectTarget.AndroidNative => "android-native", ProjectTarget.Unreal => "unreal", ProjectTarget.Unity => "unity", _ => "" };
                configuration = new ProjectConfiguration { Project = new ProjectMetadata { Name = Path.GetFileName(projectRoot), Target = type, Root = "." } };
                await configuration.SaveAsync(configPath);
            }
            _activeProject = new ProjectContext(projectRoot, configuration);
            StatusText.Text = $"Workspace loaded · {configuration.Project.Name} · {configuration.Project.Target} · {projectRoot}";
            BuildOutputText.Text = $"Opened {configuration.Project.Name}{Environment.NewLine}Target: {configuration.Project.Target}{Environment.NewLine}Root: {projectRoot}{Environment.NewLine}";
            BuildButton.IsEnabled = !string.IsNullOrWhiteSpace(configuration.Project.Target);
        }
        catch (Exception ex) { StatusText.Text = $"Project open failed · {ex.Message}"; }
    }

    private async void Build_Click(object? sender, RoutedEventArgs e)
    {
        if (_activeProject is null) { StatusText.Text = "Open a supported project before building."; return; }
        var adapter = CreateAdapter(_activeProject.Configuration.Project.Target);
        if (adapter is null) { StatusText.Text = "Unsupported project target. Supported targets: android-native, unreal, unity."; return; }
        _buildCancellation?.Dispose();
        _buildCancellation = new CancellationTokenSource();
        BuildButton.IsEnabled = false; StopButton.IsEnabled = true; BuildOutputText.Text = "Starting native build...\n";
        try
        {
            var validation = await adapter.ValidateAsync(_activeProject, _buildCancellation.Token);
            foreach (var error in validation.Errors) BuildOutputText.Text += $"ERROR: {error}\n";
            foreach (var warning in validation.Warnings) BuildOutputText.Text += $"WARNING: {warning}\n";
            if (!validation.IsValid) { StatusText.Text = "Build blocked · toolchain validation failed"; return; }
            var progress = new Progress<BuildOutput>(item => BuildOutputText.Text += $"[{item.Stream}] {item.Text}\n");
            var result = await adapter.BuildAsync(new BuildRequest(_activeProject, "debug"), progress, _buildCancellation.Token);
            StatusText.Text = result.Succeeded ? $"Build succeeded · {result.Duration.TotalSeconds:F1}s" : $"Build failed · {result.Error ?? $"exit code {result.ExitCode}"}";
            BuildOutputText.Text += $"\n{StatusText.Text}\n";
            if (!string.IsNullOrWhiteSpace(result.ArtifactPath)) BuildOutputText.Text += $"Artifact: {result.ArtifactPath}\n";
        }
        catch (OperationCanceledException) { StatusText.Text = "Build cancelled."; BuildOutputText.Text += "\nBuild cancelled.\n"; }
        catch (Exception ex) { StatusText.Text = $"Build error · {ex.Message}"; BuildOutputText.Text += $"\n{ex}\n"; }
        finally { BuildButton.IsEnabled = true; StopButton.IsEnabled = false; }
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
