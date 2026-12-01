# 12Droid

12Droid is the native Android companion to the 12 desktop IDE. It is a separate Android application module in this repository and does not replace the desktop application.

## Current status

The initial Android application shell uses Kotlin, Jetpack Compose, Material 3, and AndroidX. It includes Workspace, Editor, and Assistant navigation surfaces.

The current editor is a scratch editor only. Workspace browsing, persistent file editing, Git operations, build execution, and the live ChatGPT API connection are not implemented yet. The Assistant screen is an explicit placeholder and does not pretend to call an AI service.

## Requirements

- JDK 17
- Android SDK Platform 35
- Android Gradle Plugin 8.13.0 / Gradle 8.13
- Android device or emulator running Android 8.0 (API 26) or later

## Build

From this directory, with Gradle 8.13 installed:

```sh
gradle assembleDebug
```

The APK is generated at `app/build/outputs/apk/debug/app-debug.apk`.

## Planned milestones

1. Native project picker and safe workspace file access using Android Storage Access Framework.
2. Persistent editor with syntax highlighting, tabs, search, and file save.
3. Git status, diff, commit, branches, and safe repository operations.
4. Project-aware ChatGPT API client with secure key storage, scoped file context, reviewed diffs, and explicit write/command approvals.
5. Android build integration and remote build jobs for toolchains that cannot reasonably run on-device.
6. Physical-device testing, accessibility, performance, and release signing.

## Relationship to desktop 12

The desktop app remains the full Windows/Linux IDE. 12Droid is designed for mobile workflows and will share project configuration and compatible core contracts where practical, without trying to run desktop Avalonia UI on Android.
