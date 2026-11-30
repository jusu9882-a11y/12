using Avalonia;
using Avalonia.Win32;

namespace _12.Desktop;

internal static class Program
{
    [STAThread]
    public static void Main(string[] args) => BuildAvaloniaApp().StartWithClassicDesktopLifetime(args);

    public static AppBuilder BuildAvaloniaApp() =>
        AppBuilder.Configure<App>()
            .UsePlatformDetect()
            // Start with the CPU renderer on Windows. The hosted Windows runner
            // previously crashed inside native graphics initialization before
            // Avalonia could fall back to another backend. Software rendering
            // avoids initializing ANGLE/WGL and keeps startup deterministic on
            // machines without a reliable GPU or virtual display.
            .With(new Win32PlatformOptions
            {
                RenderingMode = [Win32RenderingMode.Software]
            })
            .WithInterFont()
            .LogToTrace();
}
