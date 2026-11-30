using _12.Core.Diagnostics;
using Xunit;

namespace _12.Tests;

public sealed class DiagnosticParserTests
{
    [Fact]
    public void ParsesClangLocationAndSeverity()
    {
        var diagnostic = DiagnosticParser.Parse("clang", "Source/main.cpp:14:8: error: expected ';' after expression");
        Assert.NotNull(diagnostic);
        Assert.Equal("Source/main.cpp", diagnostic.FilePath);
        Assert.Equal(14, diagnostic.Line);
        Assert.Equal(8, diagnostic.Column);
        Assert.Equal(DiagnosticSeverity.Error, diagnostic.Severity);
    }

    [Fact]
    public void DeduplicatesRepeatedDiagnostics()
    {
        const string line = "src/Main.java:22: error: cannot find symbol";
        Assert.Single(DiagnosticParser.ParseMany("javac", [line, line]));
    }
}
