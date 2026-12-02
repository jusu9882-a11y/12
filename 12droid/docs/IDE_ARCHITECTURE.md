# 12Droid — complete IDE architecture

12Droid is a complete Android development environment. It is not a terminal-only app, a shell wrapper, or an app-control agent. The editor, project workspace, terminal, runtimes, build tools, debugger, device tools, and package manager must work together as one IDE.

## Product modules

| Module | Responsibility | Integration contract |
|---|---|---|
| Workspace and project manager | Create/open projects, project metadata, file tree, templates, recent projects | Owns project roots and project configuration; editor, terminal and build tools use the selected project root |
| Code editor | Editing, syntax highlighting, diagnostics, navigation, completion and formatting | Uses language adapters and workspace files; never owns a separate copy of project files |
| Language services | Parsing, completion, diagnostics, formatting and symbol navigation | Per-language adapters; unavailable capabilities must be shown honestly |
| Integrated terminal | Real interactive shell sessions, tabs, environment, command execution and output | Starts in the selected project directory and inherits installed runtime/tool paths |
| 12Forge | Signed package catalogue, ABI/API checks, install/update/remove and package metadata | Installs tools into managed private storage and publishes their executable/library paths to the IDE |
| Runtime manager | Python, Node.js and future language runtimes | Registers runtime versions, launchers, libraries and project-level selection with the workspace and terminal |
| Build/run system | Language-specific build adapters, task output, diagnostics and run configurations | Uses real toolchains; reports commands, exit status and generated artifacts |
| Debugger | Breakpoints, stepping, variables, call stack and attach/launch where supported | Uses each runtime's actual debug protocol; no simulated debugger states |
| Device manager | Connected-device discovery, deployment, logs and device information | Uses supported Android platform tools and explicit device permissions |
| Source control | Git status, diff, branch, commit, fetch and push | Operates on the selected project repository and surfaces conflicts/errors |
| Settings and integrations | SDK paths, toolchains, themes, optional external connectors | Connectors remain opt-in and cannot silently access project content |

## Shared IDE services

- **Project context:** one active project root, working directory, environment and target configuration shared by editor, terminal and build tasks.
- **Tool registry:** installed tools expose executable paths, versions, capabilities, supported ABIs and licenses.
- **Task execution:** long-running builds and installs expose live output, cancellation, exit code and retained logs.
- **Diagnostics:** compiler and language-server messages map back to project files and source ranges.
- **Device/target model:** build and package adapters declare target OS, ABI and minimum platform API before execution.
- **Persistence:** projects, sessions, tool settings and run configurations survive app restarts.

## Runtime and package safety

12Forge packages are Android packages, not desktop Linux archives. Native payloads must target Android/Bionic and declare supported ABIs and minimum Android API. Installation must reject incompatible packages before downloading or activating them. Package indexes are signed; archives are checksum-verified and extracted into app-private storage. Runtime packages must include required native dependencies and license notices.

### Python runtime integration

Python on Android must run embedded inside the 12Droid app process. Android does not provide a system-wide Python executable or a normal console process model. The official CPython Android distribution supplies a prefix containing the interpreter library and standard library; integration requires the matching `libpython` and external native libraries, extraction of the standard-library assets to app-private storage, and a C/JNI bridge using the CPython embedding API.

Therefore:
- 12Forge installs and versions the Android runtime payload; it must not treat a desktop Linux `python` binary as an executable.
- A native JNI bridge initializes the embedded interpreter with its extracted Python home and provides script, module and command execution.
- The terminal's `python` launcher connects to a persistent runtime session so the interactive REPL retains interpreter state. It must not fake a REPL by evaluating each line in a fresh process.
- Standard output, standard error, exit status, working directory, arguments and cancellation are routed through the IDE task/session layer.
- Python package installation must accept Android-compatible wheels for the device ABI and API level; Linux wheels are not compatible. Native extensions require Android builds and their dependencies.

A runtime is not considered available merely because a catalogue entry exists. It is ready only after its real interpreter/compiler, launcher, libraries, terminal integration and representative execution tests pass on the target ABI.

The first CPython integration targets ARM64 and uses the official CPython 3.14.10 Android embeddable distribution. The app packages its native `libpython` and external JNI libraries; `12forge install python` stages the standard library into private runtime storage. The terminal launcher forwards commands to a persistent in-process CPython console. This implementation is not considered verified until the native Android build succeeds and a physical ARM64 device passes REPL and script-execution tests. Python `pip` and Android wheel support remain future work.

## Implementation status at this point

Already present in the current codebase:
- A Compose-based Android application shell.
- A real interactive terminal session using the Termux terminal emulator library.
- Terminal tabs and device-command integration.
- A 12Forge signed-index/package engine and terminal command bridge.
- A repository publisher that builds ZIP packages and signs indexes.
- Initial embedded CPython ARM64 source integration: verified upstream bootstrap script, native JNI bridge, standard-library activation, and terminal REPL/script launcher (build and device execution verification pending).

Still required for a complete development workflow:
- A cohesive project/workspace model shared by editor, terminal and build tasks.
- CI and physical-device verification of the initial embedded CPython integration, followed by Python Android wheel support.
- Node.js runtime installation and execution proven with a real Android-compatible payload.
- Runtime-aware package installation (including Python Android wheel compatibility).
- Build/run adapters and diagnostics for each supported language and project type.
- Integrated debugging, Git workflows, SDK/toolchain management and device deployment.
- End-to-end tests on physical Android devices for supported ABIs.

## Delivery rule

Do not label a language, build target or IDE feature as supported until the actual toolchain is integrated and tested. CI proves the code builds and its automated tests pass; it does not replace physical-device validation.
