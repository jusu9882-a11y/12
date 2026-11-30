using _12.Core.Projects;
using Xunit;

namespace _12.Tests;

public sealed class ProjectRequirementAnalyzerTests
{
    [Fact]
    public void DetectsAndroidWrapperAndRequiredCompileSdkPlatform()
    {
        var root = Path.Combine(Path.GetTempPath(), "12-requirements-" + Guid.NewGuid().ToString("N"));
        try
        {
            Directory.CreateDirectory(Path.Combine(root, "gradle", "wrapper"));
            Directory.CreateDirectory(Path.Combine(root, "app"));
            var launcher = OperatingSystem.IsWindows() ? "gradlew.bat" : "gradlew";
            File.WriteAllText(Path.Combine(root, launcher), "");
            File.WriteAllText(Path.Combine(root, "gradle", "wrapper", "gradle-wrapper.jar"), "");
            File.WriteAllText(Path.Combine(root, "gradle", "wrapper", "gradle-wrapper.properties"), "distributionUrl=https://services.gradle.org/distributions/gradle-8.7-bin.zip");
            File.WriteAllText(Path.Combine(root, "app", "build.gradle.kts"), "android { compileSdk = 35 }");
            var sdk = Path.Combine(root, "sdk");
            Directory.CreateDirectory(sdk);

            var checks = ProjectRequirementAnalyzer.Analyze(root, "android-native",
                new ToolchainConfiguration { Android = new AndroidToolchain { SdkPath = sdk } });

            Assert.True(checks.Single(item => item.Name == "Gradle build scripts").Available);
            Assert.True(checks.Single(item => item.Name == "Gradle Wrapper launcher").Available);
            Assert.False(checks.Single(item => item.Name == "Android compile SDK").Available);
            Directory.CreateDirectory(Path.Combine(sdk, "platforms", "android-35"));
            checks = ProjectRequirementAnalyzer.Analyze(root, "android-native",
                new ToolchainConfiguration { Android = new AndroidToolchain { SdkPath = sdk } });
            Assert.True(checks.Single(item => item.Name == "Android compile SDK").Available);
        }
        finally
        {
            if (Directory.Exists(root)) Directory.Delete(root, recursive: true);
        }
    }

    [Fact]
    public void ReadsUnityEditorVersionFromProjectSettings()
    {
        var root = Path.Combine(Path.GetTempPath(), "12-unity-version-" + Guid.NewGuid().ToString("N"));
        Directory.CreateDirectory(Path.Combine(root, "ProjectSettings"));
        try
        {
            File.WriteAllText(Path.Combine(root, "ProjectSettings", "ProjectVersion.txt"),
                "m_EditorVersion: 2022.3.21f1\nm_EditorVersionWithRevision: 2022.3.21f1 (revision)");
            var checks = ProjectRequirementAnalyzer.Analyze(root, "unity", new ToolchainConfiguration());
            Assert.Contains("2022.3.21f1", checks.Single(check => check.Name == "Unity editor version").Detail);
        }
        finally { Directory.Delete(root, recursive: true); }
    }

    [Fact]
    public void ReportsMalformedUnrealProjectDescriptor()
    {
        var root = Path.Combine(Path.GetTempPath(), "12-unreal-descriptor-" + Guid.NewGuid().ToString("N"));
        Directory.CreateDirectory(root);
        try
        {
            File.WriteAllText(Path.Combine(root, "Broken.uproject"), "{ invalid");
            var checks = ProjectRequirementAnalyzer.Analyze(root, "unreal", new ToolchainConfiguration());
            Assert.False(checks.Single(check => check.Name == "Unreal project descriptor JSON").Available);
            Assert.True(checks.Single(check => check.Name == "Unreal project descriptor JSON").Required);
        }
        finally { Directory.Delete(root, recursive: true); }
    }

    [Fact]
    public void ReportsMissingUnityProjectMarkers()
    {
        var root = Path.Combine(Path.GetTempPath(), "12-unity-requirements-" + Guid.NewGuid().ToString("N"));
        Directory.CreateDirectory(root);
        try
        {
            var checks = ProjectRequirementAnalyzer.Analyze(root, "unity", new ToolchainConfiguration());
            Assert.Equal(4, checks.Count);
            Assert.All(checks, check => Assert.False(check.Available));
            Assert.All(checks.Take(3), check => Assert.True(check.Required));
            Assert.False(checks.Single(check => check.Name == "Unity editor version").Required);
        }
        finally
        {
            Directory.Delete(root, recursive: true);
        }
    }

    [Fact]
    public void ValidatesUnityPackageManifestJsonAndDependencies()
    {
        var root = Path.Combine(Path.GetTempPath(), "12-unity-manifest-" + Guid.NewGuid().ToString("N"));
        var packages = Path.Combine(root, "Packages");
        Directory.CreateDirectory(packages);
        try
        {
            var manifest = Path.Combine(packages, "manifest.json");
            File.WriteAllText(manifest, "{ invalid");
            var checks = ProjectRequirementAnalyzer.Analyze(root, "unity", new ToolchainConfiguration());
            var packageCheck = checks.Single(check => check.Name == "Unity package manifest");
            Assert.False(packageCheck.Available);
            Assert.True(packageCheck.Required);
            Assert.Contains("invalid JSON", packageCheck.Detail);

            File.WriteAllText(manifest, """{"dependencies":{"com.unity.textmeshpro":"3.0.6","com.example.package":"https://example.invalid/package.git"}}""");
            checks = ProjectRequirementAnalyzer.Analyze(root, "unity", new ToolchainConfiguration());
            packageCheck = checks.Single(check => check.Name == "Unity package manifest");
            Assert.True(packageCheck.Available);
            Assert.Contains("2 package dependencies", packageCheck.Detail);

            File.WriteAllText(manifest, """{"dependencies":{"com.example.package":42}}""");
            checks = ProjectRequirementAnalyzer.Analyze(root, "unity", new ToolchainConfiguration());
            packageCheck = checks.Single(check => check.Name == "Unity package manifest");
            Assert.False(packageCheck.Available);
            Assert.Contains("must have a string", packageCheck.Detail);
        }
        finally
        {
            Directory.Delete(root, recursive: true);
        }
    }

    [Fact]
    public void DetectsMissingAndInstalledAndroidBuildToolsVersion()
    {
        var root = Path.Combine(Path.GetTempPath(), "12-android-build-tools-" + Guid.NewGuid().ToString("N"));
        var sdk = Path.Combine(root, "sdk");
        Directory.CreateDirectory(Path.Combine(root, "app"));
        try
        {
            File.WriteAllText(Path.Combine(root, "app", "build.gradle"), "android { buildToolsVersion '35.0.0' }");
            var toolchains = new ToolchainConfiguration { Android = new AndroidToolchain { SdkPath = sdk } };
            var checks = ProjectRequirementAnalyzer.Analyze(root, "android-native", toolchains);
            var buildTools = checks.Single(check => check.Name == "Android build tools");
            Assert.False(buildTools.Available);
            Assert.True(buildTools.Required);

            Directory.CreateDirectory(Path.Combine(sdk, "build-tools", "35.0.0"));
            checks = ProjectRequirementAnalyzer.Analyze(root, "android-native", toolchains);
            Assert.True(checks.Single(check => check.Name == "Android build tools").Available);
        }
        finally
        {
            if (Directory.Exists(root)) Directory.Delete(root, recursive: true);
        }
    }

    [Fact]
    public void FindsGradleScriptsInModulesButSkipsGeneratedDirectories()
    {
        var root = Path.Combine(Path.GetTempPath(), "12-gradle-scan-" + Guid.NewGuid().ToString("N"));
        try
        {
            Directory.CreateDirectory(Path.Combine(root, "app"));
            Directory.CreateDirectory(Path.Combine(root, "build"));
            File.WriteAllText(Path.Combine(root, "app", "build.gradle.kts"), "plugins { id(\"com.android.application\") }");
            File.WriteAllText(Path.Combine(root, "build", "generated.gradle"), "generated");
            var checks = ProjectRequirementAnalyzer.Analyze(root, "android-native", new ToolchainConfiguration());
            Assert.True(checks.Single(check => check.Name == "Gradle build scripts").Available);
        }
        finally
        {
            if (Directory.Exists(root)) Directory.Delete(root, recursive: true);
        }
    }

    [Fact]
    public void ResolvesAndroidSdkLevelsFromGradleVersionCatalog()
    {
        var root = Path.Combine(Path.GetTempPath(), "12-gradle-catalog-" + Guid.NewGuid().ToString("N"));
        var app = Path.Combine(root, "app");
        var catalog = Path.Combine(root, "gradle");
        var sdk = Path.Combine(root, "sdk");
        Directory.CreateDirectory(app);
        Directory.CreateDirectory(catalog);
        Directory.CreateDirectory(Path.Combine(sdk, "platforms", "android-35"));
        try
        {
            File.WriteAllText(Path.Combine(app, "build.gradle.kts"),
                "android { compileSdk = libs.versions.compileSdk.get(); defaultConfig { minSdk = libs.versions.minSdk.get(); targetSdk = libs.versions.targetSdk.get() } }");
            File.WriteAllText(Path.Combine(catalog, "libs.versions.toml"),
                "[versions]\ncompile-sdk = \"35\"\nmin-sdk = \"24\"\ntarget-sdk = \"34\"\n");
            var checks = ProjectRequirementAnalyzer.Analyze(root, "android-native",
                new ToolchainConfiguration { Android = new AndroidToolchain { SdkPath = sdk } });

            Assert.True(checks.Single(check => check.Name == "Android compile SDK").Available);
            var levels = checks.Single(check => check.Name == "Android SDK levels");
            Assert.True(levels.Available);
            Assert.Contains("minSdk 24", levels.Detail);
            Assert.Contains("targetSdk 34", levels.Detail);
            Assert.Contains("compileSdk 35", levels.Detail);
        }
        finally { Directory.Delete(root, recursive: true); }
    }

    [Fact]
    public void IgnoresCommentedOutAndroidSdkSettings()
    {
        var root = Path.Combine(Path.GetTempPath(), "12-gradle-comments-" + Guid.NewGuid().ToString("N"));
        Directory.CreateDirectory(Path.Combine(root, "app"));
        try
        {
            File.WriteAllText(Path.Combine(root, "app", "build.gradle"),
                "// compileSdkVersion 35\n/* minSdkVersion 21 */\n// targetSdkVersion 34");
            var checks = ProjectRequirementAnalyzer.Analyze(root, "android-native", new ToolchainConfiguration());
            var compile = checks.Single(check => check.Name == "Android compile SDK");
            var levels = checks.Single(check => check.Name == "Android SDK levels");
            Assert.True(compile.Available);
            Assert.False(compile.Required);
            Assert.True(levels.Available);
            Assert.Contains("not detected", levels.Detail);
        }
        finally { Directory.Delete(root, recursive: true); }
    }

    [Fact]
    public void DetectsAndroidMinAndTargetSdkLevelsAndReportsConflicts()
    {
        var root = Path.Combine(Path.GetTempPath(), "12-android-sdk-levels-" + Guid.NewGuid().ToString("N"));
        Directory.CreateDirectory(Path.Combine(root, "app"));
        try
        {
            var gradle = Path.Combine(root, "app", "build.gradle.kts");
            File.WriteAllText(gradle, "android { compileSdk = 35; defaultConfig { minSdk = 24; targetSdk = 34 } }");

            var checks = ProjectRequirementAnalyzer.Analyze(root, "android-native", new ToolchainConfiguration());
            var levels = checks.Single(check => check.Name == "Android SDK levels");
            Assert.True(levels.Available);
            Assert.Contains("minSdk 24", levels.Detail);
            Assert.Contains("targetSdk 34", levels.Detail);

            File.WriteAllText(gradle, "android { compileSdkVersion(35); defaultConfig { minSdkVersion(36); targetSdkVersion(34) } }");
            checks = ProjectRequirementAnalyzer.Analyze(root, "android-native", new ToolchainConfiguration());
            levels = checks.Single(check => check.Name == "Android SDK levels");
            Assert.False(levels.Available);
            Assert.Contains("minSdk 36", levels.Detail);
        }
        finally
        {
            Directory.Delete(root, recursive: true);
        }
    }

    [Fact]
    public void ReportsTargetSdkAboveCompileSdk()
    {
        var root = Path.Combine(Path.GetTempPath(), "12-android-target-compile-" + Guid.NewGuid().ToString("N"));
        Directory.CreateDirectory(Path.Combine(root, "app"));
        try
        {
            File.WriteAllText(Path.Combine(root, "app", "build.gradle"), "android { compileSdkVersion 33; defaultConfig { targetSdkVersion 35 } }");
            var checks = ProjectRequirementAnalyzer.Analyze(root, "android-native", new ToolchainConfiguration());
            var levels = checks.Single(check => check.Name == "Android SDK levels");
            Assert.False(levels.Available);
            Assert.Contains("targetSdk 35", levels.Detail);
            Assert.Contains("compileSdk 33", levels.Detail);
        }
        finally
        {
            Directory.Delete(root, recursive: true);
        }
    }


    [Fact]
    public void VerifiesEnabledUnrealPluginDescriptorsInProjectPluginsDirectory()
    {
        var root = Path.Combine(Path.GetTempPath(), "12-unreal-plugin-check-" + Guid.NewGuid().ToString("N"));
        Directory.CreateDirectory(Path.Combine(root, "Plugins", "ExamplePlugin"));
        try
        {
            File.WriteAllText(Path.Combine(root, "Game.uproject"),
                """{"Plugins":[{"Name":"ExamplePlugin","Enabled":true}]}""");

            var checks = ProjectRequirementAnalyzer.Analyze(root, "unreal", new ToolchainConfiguration());
            var pluginCheck = checks.Single(check => check.Name == "Unreal enabled plugins");
            Assert.False(pluginCheck.Available);
            Assert.Contains("ExamplePlugin", pluginCheck.Detail);

            var pluginDescriptor = Path.Combine(root, "Plugins", "ExamplePlugin", "ExamplePlugin.uplugin");
            File.WriteAllText(pluginDescriptor, "{}");
            checks = ProjectRequirementAnalyzer.Analyze(root, "unreal", new ToolchainConfiguration());
            Assert.True(checks.Single(check => check.Name == "Unreal enabled plugins").Available);

            File.WriteAllText(pluginDescriptor, "{ invalid");
            checks = ProjectRequirementAnalyzer.Analyze(root, "unreal", new ToolchainConfiguration());
            var invalidPluginCheck = checks.Single(check => check.Name == "Unreal enabled plugins");
            Assert.False(invalidPluginCheck.Available);
            Assert.Contains("ExamplePlugin", invalidPluginCheck.Detail);
            Assert.Contains("invalid JSON", invalidPluginCheck.Detail);
        }
        finally
        {
            Directory.Delete(root, recursive: true);
        }
    }


    [Fact]
    public void ComparesUnityProjectVersionWithConfiguredEditorInstallation()
    {
        var root = Path.Combine(Path.GetTempPath(), "12-unity-editor-match-" + Guid.NewGuid().ToString("N"));
        var editorDirectory = Path.Combine(root, "Unity", "Hub", "Editor", "2022.3.21f1", "Editor");
        Directory.CreateDirectory(Path.Combine(root, "Project", "ProjectSettings"));
        Directory.CreateDirectory(editorDirectory);
        try
        {
            File.WriteAllText(Path.Combine(root, "Project", "ProjectSettings", "ProjectVersion.txt"),
                "m_EditorVersion: 2022.3.21f1");
            var editor = Path.Combine(editorDirectory, OperatingSystem.IsWindows() ? "Unity.exe" : "Unity");
            File.WriteAllText(editor, "");

            var checks = ProjectRequirementAnalyzer.Analyze(
                Path.Combine(root, "Project"), "unity",
                new ToolchainConfiguration { Unity = new UnityToolchain { EditorPath = editor } });
            var version = checks.Single(check => check.Name == "Unity editor version");
            Assert.True(version.Available);
            Assert.Contains("matches", version.Detail);

            File.WriteAllText(Path.Combine(root, "Project", "ProjectSettings", "ProjectVersion.txt"),
                "m_EditorVersion: 2021.3.45f1");
            checks = ProjectRequirementAnalyzer.Analyze(
                Path.Combine(root, "Project"), "unity",
                new ToolchainConfiguration { Unity = new UnityToolchain { EditorPath = editor } });
            version = checks.Single(check => check.Name == "Unity editor version");
            Assert.False(version.Available);
            Assert.Contains("2021.3.45f1", version.Detail);
            Assert.Contains("2022.3.21f1", version.Detail);
        }
        finally
        {
            Directory.Delete(root, recursive: true);
        }
    }


    [Fact]
    public void ComparesUnrealProjectEngineAssociationWithConfiguredEngineVersion()
    {
        var root = Path.Combine(Path.GetTempPath(), "12-unreal-engine-version-" + Guid.NewGuid().ToString("N"));
        var engine = Path.Combine(root, "EngineInstall");
        Directory.CreateDirectory(Path.Combine(root, "Project"));
        Directory.CreateDirectory(Path.Combine(engine, "Engine", "Build"));
        try
        {
            File.WriteAllText(Path.Combine(root, "Project", "Game.uproject"),
                """{"EngineAssociation":"5.4"}""");
            File.WriteAllText(Path.Combine(engine, "Engine", "Build", "Build.version"),
                """{"MajorVersion":5,"MinorVersion":4,"PatchVersion":3}""");

            var checks = ProjectRequirementAnalyzer.Analyze(
                Path.Combine(root, "Project"), "unreal",
                new ToolchainConfiguration { Unreal = new UnrealToolchain { EnginePath = engine } });
            var version = checks.Single(check => check.Name == "Unreal engine version");
            Assert.True(version.Available);
            Assert.Contains("5.4.3", version.Detail);

            File.WriteAllText(Path.Combine(root, "Project", "Game.uproject"),
                """{"EngineAssociation":"5.3"}""");
            checks = ProjectRequirementAnalyzer.Analyze(
                Path.Combine(root, "Project"), "unreal",
                new ToolchainConfiguration { Unreal = new UnrealToolchain { EnginePath = engine } });
            version = checks.Single(check => check.Name == "Unreal engine version");
            Assert.False(version.Available);
            Assert.Contains("5.3", version.Detail);
            Assert.Contains("5.4.3", version.Detail);
        }
        finally
        {
            Directory.Delete(root, recursive: true);
        }
    }


    [Fact]
    public void LeavesDynamicAndroidSdkValuesUnverifiedInsteadOfGuessing()
    {
        var root = Path.Combine(Path.GetTempPath(), "12-gradle-dynamic-values-" + Guid.NewGuid().ToString("N"));
        Directory.CreateDirectory(Path.Combine(root, "app"));
        Directory.CreateDirectory(Path.Combine(root, "gradle"));
        try
        {
            File.WriteAllText(Path.Combine(root, "app", "build.gradle.kts"),
                "android { compileSdk = libs.versions.compileSdk.get(); defaultConfig { minSdk = providers.gradleProperty(\"minSdk\").get().toInt(); targetSdk = libs.versions.targetSdk.get().toInt() } }");
            File.WriteAllText(Path.Combine(root, "gradle", "libs.versions.toml"),
                "[versions]\ncompileSdk = \"35.+\"\ntargetSdk = \"34.0\"\n");

            var checks = ProjectRequirementAnalyzer.Analyze(root, "android-native", new ToolchainConfiguration());
            var compile = checks.Single(check => check.Name == "Android compile SDK");
            var levels = checks.Single(check => check.Name == "Android SDK levels");

            Assert.True(compile.Available);
            Assert.False(compile.Required);
            Assert.Contains("not detected", compile.Detail);
            Assert.True(levels.Available);
            Assert.Contains("not detected", levels.Detail);
        }
        finally
        {
            Directory.Delete(root, recursive: true);
        }
    }


    [Fact]
    public void DetectsExplicitAndroidNdkVersionInSdkAndConfiguredNdkPath()
    {
        var root = Path.Combine(Path.GetTempPath(), "12-android-ndk-" + Guid.NewGuid().ToString("N"));
        var app = Path.Combine(root, "app");
        var sdk = Path.Combine(root, "sdk");
        var configuredNdk = Path.Combine(root, "custom-ndk");
        Directory.CreateDirectory(app);
        try
        {
            File.WriteAllText(Path.Combine(app, "build.gradle.kts"),
                "android { ndkVersion = \"26.1.10909125\" }");
            var toolchains = new ToolchainConfiguration
            {
                Android = new AndroidToolchain { SdkPath = sdk }
            };

            var checks = ProjectRequirementAnalyzer.Analyze(root, "android-native", toolchains);
            var ndk = checks.Single(check => check.Name == "Android NDK");
            Assert.False(ndk.Available);
            Assert.True(ndk.Required);
            Assert.Contains("26.1.10909125", ndk.Detail);

            Directory.CreateDirectory(Path.Combine(sdk, "ndk", "26.1.10909125"));
            checks = ProjectRequirementAnalyzer.Analyze(root, "android-native", toolchains);
            Assert.True(checks.Single(check => check.Name == "Android NDK").Available);

            Directory.CreateDirectory(configuredNdk);
            File.WriteAllText(Path.Combine(configuredNdk, "source.properties"),
                "Pkg.Desc = Android NDK\nPkg.Revision = 26.1.10909125\n");
            checks = ProjectRequirementAnalyzer.Analyze(root, "android-native",
                new ToolchainConfiguration
                {
                    Android = new AndroidToolchain { NdkPath = configuredNdk }
                });
            Assert.True(checks.Single(check => check.Name == "Android NDK").Available);
        }
        finally
        {
            if (Directory.Exists(root)) Directory.Delete(root, recursive: true);
        }
    }

}
