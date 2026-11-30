# Unity adapter integration

Copy `Editor/BuildAutomation.cs` into the Unity project's `Assets/Editor/12Integration/BuildAutomation.cs`. The adapter intentionally does not modify native Unity settings or scenes. The build entry point uses enabled scenes from the project's existing Build Settings and Unity's own `BuildPipeline`.

The adapter invokes the installed Unity Editor in batch mode with `Twelve.Editor.BuildAutomation.PerformBuild`. Android, desktop, and iOS builds require the matching Unity platform module and host platform toolchain. The output path and target are passed as command-line arguments.
