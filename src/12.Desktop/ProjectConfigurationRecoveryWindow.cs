using Avalonia;
using Avalonia.Controls;
using Avalonia.Layout;
using Avalonia.Media;

namespace _12.Desktop;

public sealed class ProjectConfigurationRecoveryWindow : Window
{
    public ProjectConfigurationRecoveryWindow(string configurationPath, string reason)
    {
        Title = "12 · Project Configuration Recovery";
        Width = 560;
        SizeToContent = SizeToContent.Height;
        MinWidth = 480;
        CanResize = false;
        WindowStartupLocation = WindowStartupLocation.CenterOwner;
        Background = Brush.Parse("#10141D");

        var content = new StackPanel { Spacing = 12, Margin = new Thickness(20) };
        content.Children.Add(new TextBlock
        {
            Text = "PROJECT CONFIGURATION NEEDS RECOVERY",
            Foreground = Brush.Parse("#E6B86A"),
            FontSize = 12,
            FontWeight = FontWeight.Bold
        });
        content.Children.Add(new TextBlock
        {
            Text = "12 could not safely use this workspace configuration. You can cancel and repair it yourself, or let 12 preserve the original file as a timestamped backup and create a fresh configuration for the detected project type.",
            Foreground = Brush.Parse("#D4DEED"),
            FontSize = 13,
            TextWrapping = TextWrapping.Wrap
        });
        content.Children.Add(new TextBlock
        {
            Text = $"File: {configurationPath}",
            Foreground = Brush.Parse("#9AAAC2"),
            FontSize = 11,
            TextWrapping = TextWrapping.Wrap
        });
        content.Children.Add(new TextBlock
        {
            Text = $"Reason: {reason}",
            Foreground = Brush.Parse("#E2A0A0"),
            FontSize = 11,
            TextWrapping = TextWrapping.Wrap
        });
        content.Children.Add(new TextBlock
        {
            Text = "The existing file will not be discarded. Recovery is explicit and creates a separate backup before writing new defaults. Custom build profiles, toolchain paths, deployment preferences, and language-server settings will need to be restored from that backup if you choose recovery.",
            Foreground = Brush.Parse("#C8D4E6"),
            FontSize = 11,
            TextWrapping = TextWrapping.Wrap
        });

        var actions = new StackPanel { Orientation = Orientation.Horizontal, HorizontalAlignment = HorizontalAlignment.Right, Spacing = 8 };
        var cancel = new Button { Content = "Cancel · keep original", Padding = new Thickness(14, 8) };
        var recover = new Button { Content = "Back up and recover", Padding = new Thickness(14, 8), Background = Brush.Parse("#526BFF"), Foreground = Brushes.White };
        cancel.Click += (_, _) => Close(false);
        recover.Click += (_, _) => Close(true);
        actions.Children.Add(cancel);
        actions.Children.Add(recover);
        content.Children.Add(actions);

        Content = new Border
        {
            Background = Brush.Parse("#151B26"),
            BorderBrush = Brush.Parse("#2A3547"),
            BorderThickness = new Thickness(1),
            CornerRadius = new CornerRadius(10),
            Margin = new Thickness(12),
            Child = new ScrollViewer { VerticalScrollBarVisibility = Avalonia.Controls.Primitives.ScrollBarVisibility.Auto, Content = content }
        };
    }
}
