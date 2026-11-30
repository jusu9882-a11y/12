using System.Text.RegularExpressions;

namespace _12.Core.Diagnostics;

public static class DiagnosticParser
{
    private static readonly Regex Msvc = new(@"^(?<file>.+?)\((?<line>\d+),(?<column>\d+)\):\s*(?<severity>error|warning)(?:\s+(?<code>[^:]+))?:\s*(?<message>.*)$", RegexOptions.IgnoreCase | RegexOptions.Compiled);
    private static readonly Regex Clang = new(@"^(?<file>.+?):(?<line>\d+):(?<column>\d+):\s*(?<severity>fatal error|error|warning|note):\s*(?<message>.*)$", RegexOptions.IgnoreCase | RegexOptions.Compiled);
    private static readonly Regex Java = new(@"^(?<file>.+?):(?<line>\d+):\s*(?<severity>error|warning):\s*(?<message>.*)$", RegexOptions.IgnoreCase | RegexOptions.Compiled);
    private static readonly Regex Kotlin = new(@"^(?<prefix>[ew]):\s*(?<file>.+?):\s*\((?<line>\d+),\s*(?<column>\d+)\):\s*(?<severity>error|warning):\s*(?<message>.*)$", RegexOptions.IgnoreCase | RegexOptions.Compiled);
    private static readonly Regex Unity = new(@"^(?<file>.+?)\((?<line>\d+),(?<column>\d+)\):\s*(?<severity>error|warning)\s*(?<code>[^:]*):\s*(?<message>.*)$", RegexOptions.IgnoreCase | RegexOptions.Compiled);

    public static Diagnostic? Parse(string source, string line)
    {
        if (string.IsNullOrWhiteSpace(line)) return null;
        var match = Msvc.Match(line);
        if (!match.Success) match = Unity.Match(line);
        if (match.Success) return Create(source, line, match, "file", "line", "column", "severity", "code", "message");
        match = Kotlin.Match(line);
        if (match.Success) return Create(source, line, match, "file", "line", "column", "severity", null, "message");
        match = Clang.Match(line);
        if (match.Success) return Create(source, line, match, "file", "line", "column", "severity", null, "message");
        match = Java.Match(line);
        if (match.Success) return Create(source, line, match, "file", "line", null, "severity", null, "message");
        return null;
    }

    public static IReadOnlyList<Diagnostic> ParseMany(string source, IEnumerable<string> lines) =>
        lines.Select(line => Parse(source, line)).Where(item => item is not null).Select(item => item!)
            .DistinctBy(item => (item.Source, item.FilePath, item.Line, item.Column, item.Code, item.Message)).ToArray();

    private static Diagnostic Create(string source, string original, Match match, string file, string line, string? column, string severity, string? code, string message)
    {
        var severityText = match.Groups[severity].Value;
        var level = severityText.Contains("error", StringComparison.OrdinalIgnoreCase)
            ? DiagnosticSeverity.Error
            : severityText.Equals("note", StringComparison.OrdinalIgnoreCase)
                ? DiagnosticSeverity.Info
                : DiagnosticSeverity.Warning;
        return new Diagnostic(source, match.Groups[file].Value,
            int.TryParse(match.Groups[line].Value, out var ln) ? ln : null,
            column is not null && int.TryParse(match.Groups[column].Value, out var col) ? col : null,
            code is null || !match.Groups[code].Success ? null : match.Groups[code].Value.Trim(),
            match.Groups[message].Value.Trim(), level, original);
    }
}
