# Windows Compatibility

12 has two Windows runtime tracks so newer Windows builds do not need to be downgraded for older machines.

## Current build tracks

| Track | Target framework | Intended Windows versions | Status |
|---|---|---|---|
| Modern | .NET 8 | Windows 10 and Windows 11 | Builds and tests in Windows CI |
| Legacy | .NET 6, self-contained x64 | Windows 7 SP1 and Windows 8.1; may also run on later Windows versions | Builds, tests, and publishes in Windows CI; actual Windows 7 execution still requires hardware or a Windows 7 VM test |

Windows 8.0 is not included in the legacy compatibility promise. Windows 7 means Windows 7 Service Pack 1 (SP1).

## Windows 7 SP1 prerequisites

The legacy self-contained application does not require a separately installed .NET runtime, but Windows 7 SP1 needs the relevant Microsoft operating-system prerequisites:

- Windows 7 SP1 x64.
- Microsoft Visual C++ 2015–2019 Redistributable (x64).
- Windows update KB3063858.
- A current trusted root certificate store for secure HTTPS connections.

The installer/release package must include a prerequisite checker or clearly direct users to install these components before first launch.

## Support and security limits

.NET 6 reached end of support on November 12, 2024. The legacy build is therefore a compatibility track for older operating systems, not a runtime receiving current .NET security servicing. Windows 7 itself is out of support, and Avalonia's legacy Windows 7 behavior is not covered by current platform bug-fix guarantees.

The modern .NET 8 track remains the default for Windows 10/11 and Linux. Do not replace it with the legacy target.

## Verification still required

- Launch and close the published app on a real Windows 7 SP1 x64 machine or VM.
- Exercise file dialogs, keyboard/mouse input, text editor rendering, terminal, Git, and process cancellation.
- Verify the Visual C++ and KB3063858 prerequisite behavior on a clean Windows 7 image.
- Test Windows 8.1 separately.
- Verify installer upgrade/uninstall behavior.
- Add 32-bit Windows packaging only after a separate x86 build and runtime test pass.

A successful Windows CI build on a modern runner is not proof that Windows 7 runtime behavior works.