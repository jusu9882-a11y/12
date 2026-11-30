using Avalonia;
using Avalonia.Controls;
using Avalonia.Layout;
using Avalonia.Media;
using _12.Core.Git;

namespace _12.Desktop;

public sealed class GitHistoryWindow : Window
{
    public GitHistoryWindow(IReadOnlyList<GitCommitEntry> commits)
    {
        Title = "12 · Git Commit History";
        Width = 900;
        Height = 620;
        MinWidth = 620;
        MinHeight = 420;
        Background = Brush.Parse("#10141D");
        var list = new ListBox { Background = Brush.Parse("#151B26"), Foreground = Brush.Parse("#D7E0EF") };
        foreach (var commit in commits)
        {
            var panel = new StackPanel { Spacing = 3, Margin = new Thickness(8, 6) };
            panel.Children.Add(new TextBlock { Text = commit.Subject, FontWeight = FontWeight.SemiBold, Foreground = Brushes.White, TextWrapping = TextWrapping.Wrap });
            panel.Children.Add(new TextBlock { Text = $"{commit.Hash[..Math.Min(10, commit.Hash.Length)]}  ·  {commit.Author}  ·  {commit.Date.LocalDateTime:g}", FontSize = 11, Foreground = Brush.Parse("#9AAAC2") });
            list.Items.Add(new ListBoxItem { Content = panel, Tag = commit.Hash });
        }
        if (commits.Count == 0) list.Items.Add(new ListBoxItem { Content = "This repository has no commits yet.", IsEnabled = false });
        var detail = new TextBox { IsReadOnly = true, TextWrapping = TextWrapping.Wrap, AcceptsReturn = true, Background = Brush.Parse("#0D1118"), Foreground = Brush.Parse("#A9B9D0"), Watermark = "Select a commit to inspect its identifier." };
        list.SelectionChanged += (_, _) =>
        {
            if (list.SelectedItem is ListBoxItem item && item.Tag is string hash)
                detail.Text = hash;
        };
        var layout = new Grid { RowDefinitions = new RowDefinitions("*,Auto"), Margin = new Thickness(14), RowSpacing = 8 };
        layout.Children.Add(list);
        Grid.SetRow(detail, 1); layout.Children.Add(detail);
        Content = layout;
    }
}
