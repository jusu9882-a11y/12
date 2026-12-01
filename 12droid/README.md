# 12Droid

12Droid is the native Android development environment in the 12 project. Its goal is an AIDE-like Android IDE combined with a Termux-like development terminal. It is independent of the Termux app and does not control other apps.

## Current implementation

- Native Kotlin and Jetpack Compose application.
- Workspace folder selection through Android's Storage Access Framework.
- Persistent read/write permission for the folder explicitly selected by the user.
- A real PTY-backed Android system shell terminal (not a Linux distribution or Termux app).
- 12Forge package manager foundation: configurable HTTPS catalogue, package search, install/update/remove, SHA-256 archive verification, staged activation, and guarded ZIP extraction into app-private storage.
- Top-level project folder browsing and navigation into subfolders.
- Open text files, edit their contents, and save changes back to the selected document provider.
- Workspace permission is limited to the folder the user chooses; no broad all-files permission is requested.
- ChatGPT and Gemini are not embedded in the IDE. Optional external AI connectors are a later milestone and will be disabled by default.

The current editor is a functional plain-text editor. Syntax highlighting, tabs, Git integration, a managed Linux root filesystem, and Android build tooling are not implemented yet. 12Forge currently has no official public package repository; users must provide a compatible HTTPS repository index until the official catalogue is published.

## Requirements

- JDK 17
- Android SDK Platform 35
- Android Gradle Plugin 8.13.0 / Gradle 8.13
- Android 8.0 (API 26) or later

## Build

From this directory, with Gradle 8.13 installed:

```sh
gradle assembleDebug
```

The APK is generated at `app/build/outputs/apk/debug/app-debug.apk`.

## Roadmap

1. Finish workspace operations: create files/folders, rename, delete, search, tabs, and syntax highlighting.
2. Implement a genuine interactive terminal and independently managed development environment.
3. Add Git operations and repository status/diff/commit workflows.
4. Add Gradle/Android SDK provisioning and APK build/install workflows, with remote builds where on-device constraints require them.
5. Add opt-in ChatGPT and Gemini connectors using a secure external MCP connection. No AI chat agent will be built into 12Droid. Connector access will require explicit user enablement, scoped permissions, and revocation.
6. Test on physical Android devices, optimize for limited memory/storage, and prepare signed release builds.

## Relationship to desktop 12

The desktop app remains the full Windows/Linux IDE. 12Droid is a native Android companion sharing compatible project formats where practical; it does not attempt to run desktop Avalonia UI on Android.
