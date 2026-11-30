namespace _12.Core.Diagnostics;

public enum DiagnosticSeverity { Info, Warning, Error }
public sealed record Diagnostic(string Source, string? FilePath, int? Line, int? Column, string? Code, string Message, DiagnosticSeverity Severity, string OriginalText);
