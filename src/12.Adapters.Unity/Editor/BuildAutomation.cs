#if UNITY_EDITOR
using System;
using System.Linq;
using UnityEditor;
using UnityEditor.Build.Reporting;
using UnityEngine;

namespace Twelve.Editor
{
    public static class BuildAutomation
    {
        public static void PerformBuild()
        {
            try
            {
                var args = Environment.GetCommandLineArgs();
                string Value(string key, string fallback) { var index = Array.IndexOf(args, key); return index >= 0 && index + 1 < args.Length ? args[index + 1] : fallback; }
                var targetName = Value("-12BuildTarget", "StandaloneWindows64");
                var output = Value("-12OutputPath", "Builds/12Build");
                var configuration = Value("-12Configuration", "Release");
                if (!Enum.TryParse(targetName, true, out BuildTarget target)) throw new ArgumentException($"Unsupported Unity build target: {targetName}");
                var scenes = EditorBuildSettings.scenes.Where(scene => scene.enabled).Select(scene => scene.path).ToArray();
                if (scenes.Length == 0) throw new InvalidOperationException("No enabled scenes are configured in Build Settings.");
                EditorUserBuildSettings.development = string.Equals(configuration, "Debug", StringComparison.OrdinalIgnoreCase) || string.Equals(configuration, "Development", StringComparison.OrdinalIgnoreCase);
                var report = BuildPipeline.BuildPlayer(new BuildPlayerOptions { scenes = scenes, locationPathName = output, target = target, options = EditorUserBuildSettings.development ? BuildOptions.Development : BuildOptions.None });
                if (report.summary.result != BuildResult.Succeeded) throw new InvalidOperationException($"Unity build ended with {report.summary.result}: {report.summary.totalErrors} errors.");
                Debug.Log($"12_BUILD_SUCCESS artifact={report.summary.outputPath} size={report.summary.totalSize} duration={report.summary.totalTime}");
                EditorApplication.Exit(0);
            }
            catch (Exception exception)
            {
                Debug.LogError($"12_BUILD_FAILED {exception}");
                EditorApplication.Exit(1);
            }
        }
    }
}
#endif
