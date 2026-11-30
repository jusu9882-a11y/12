using Avalonia;
using Avalonia.Controls;
using Avalonia.Layout;
using Avalonia.Media;

namespace _12.Desktop;

public sealed class CleanConfirmationWindow : Window
{
    public CleanConfirmationWindow(string target, string description)
    {
        Title = "12 — Clean Project";
        Width = 520;
        SizeToContent = SizeToContent.Height;
        CanResize = false;
        WindowStartupLocation = WindowStartupLocation.CenterOwner;
        Background = Brush.Parse("#10141D");

        var cancel = new Button { Content = "Cancel", MinWidth = 92 };
        var clean = new Button { Content = "Clean Project", MinWidth = 112 };
        cancel.Click += (_, _) => Close(false);
        clean.Click += (_, _) => Close(true);

        Content = new Border
        {
            Padding = new Thickness(22),
            Child = new StackPanel
            {
                Spacing = 14,
                Children =
                {
                    new TextBlock { Text = "CLEAN PROJECT", Foreground = Brush.Parse("#8FA0BA"), FontSize = 11, FontWeight = FontWeight.Bold },
                    new TextBlock { Text = $"Target: {target}", Foreground = Brush.Parse("#D7E0EF"), FontSize = 16, FontWeight = FontWeight.SemiBold },
                    new TextBlock { Text = description, Foreground = Brush.Parse("#AEBBD0"), TextWrapping = TextWrapping.Wrap },
                    new TextBlock { Text = "This operation cannot be undone. Review the clean scope before continuing.", Foreground = Brush.Parse("#E2B77A"), TextWrapping = TextWrapping.Wrap },
                    new StackPanel { Orientation = Orientation.Horizontal, HorizontalAlignment = HorizontalAlignment.Right, Spacing = 8, Children = { cancel, clean } }
                }
            }
        };
    }
}
