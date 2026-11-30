# Windows Compatibility

12 publishes two separate Windows builds so support for older operating systems does not force the modern application onto an obsolete runtime.

## Current build tracks

| Track | Target framework | Intended Windows versions | Status |
|---|---|---|---|
| Modern | .NET 10 LTS, self-contained x64 | Windows 11; Windows 10 version 21H2 or later where the Windows edition is supported by .NET 10 | Installer and portable ZIP are built by Windows CI; actual host testing is still required |
| Legacy | .NET 6, self-contained x64 | Windows 7 SP1 and Windows 8.1; may also run on later Windows versions | Builds, tests, and publishes in Windows CI; actual Windows 7 execution still requires hardware or a Windows 7 VM test |

Windows 8.0 is not included in the legacy compatibility promise. Windows 7 means Windows 7 Service Pack 1 (SP1).

## Modern Windows installer

The modern package is an x64 self-contained application. Users do not need to install the .NET runtime separately. The installer is per-user and does not require administrator privileges. It installs under the current user's local Programs directory and provides Start menu shortcuts; a desktop shortcut is optional.

The installer currently targets Windows 10 version 21H2 (build 19044) or later. Windows 10 support in Microsoft's current .NET 10 platform matrix is limited to Enterprise and LTSC editions. Other Windows 10 editions may run the application, but are outside Microsoft's supported .NET 10 OS matrix. Windows 10 also reached general end of support on October 14, 2025; use a currently serviced Windows edition where possible.

The portable ZIP contains the published application files. Extract the complete folder before launching `12.exe`; do not move only the executable out of its folder.

## Windows 7 SP1 prerequisites

The legacy self-contained application does not require a separately installed .NET runtime, but Windows 7 SP1 needs the relevant Microsoft operating-system prerequisites:

- Windows 7 SP1 x64.
- Microsoft Visual C++ 2015–2019 Redistributable (x64).
- Windows update KB3063858.
- A current trusted root certificate store for secure HTTPS connections.

The legacy package is a compatibility build, not a security-supported release.

## Support and security limits

.NET 10 is the current LTS target for the modern build and is supported by Microsoft through November 2028, subject to supported operating-system editions and servicing levels.

.NET 6 reached end of support on November 12, 2024. The legacy build therefore receives no current .NET security servicing. Windows 7 itself is out of support, and Avalonia's legacy Windows 7 behavior is not covered by current platform bug-fix guarantees.

## Verification still required

- Install, launch, upgrade, and uninstall the modern package on Windows 10 Enterprise/LTSC and Windows 11.
- Test the portable ZIP on a clean Windows host.
- Exercise file dialogs, keyboard/mouse input, text editor rendering, terminal, Git, and process cancellation.
- Launch and close the legacy package on a real Windows 7 SP1 x64 machine or VM.
- Verify the Visual C++ and KB3063858 prerequisite behavior on a clean Windows 7 image.
- Test Windows 8.1 separately.
- Add 32-bit Windows packaging only after a separate x86 build and runtime test pass.

A successful Windows CI build on a modern runner is not proof that the application has been runtime-tested on every listed Windows release.
