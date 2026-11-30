# Linux Compatibility and Packages

## Published package formats

The Linux CI job produces x86-64 packages using the .NET 10 self-contained deployment model:

- `12-linux-x64.deb` — Debian package for Debian/Ubuntu-family systems using dpkg/apt.
- `12-linux-x64-portable.tar.gz` — portable archive for manual extraction.
- `SHA256SUMS-linux.txt` — SHA-256 checksums for both downloads.

The package is currently x86-64 (Debian architecture `amd64`). ARM64 and other Linux architectures are not yet packaged.

## Debian/Ubuntu installation

Download the `.deb` package and install it with:

```sh
sudo apt install ./12-linux-x64.deb
```

The package declares the desktop libraries used by Avalonia as dependencies, so apt can resolve them from configured repositories. Launch **12 IDE** from the desktop application menu or run:

```sh
12
```

Remove it with:

```sh
sudo apt remove twelve-ide
```

## Portable archive

Extract the complete archive and launch the app from its extracted directory:

```sh
tar -xzf 12-linux-x64-portable.tar.gz
cd 12
./12
```

The application includes the .NET runtime, but self-contained deployment does not bundle every native Linux desktop library. A compatible X11 or Wayland desktop session and the native libraries required by Avalonia must be present.

## Verification boundaries

Linux CI restores, builds, tests, publishes the self-contained x64 application, creates both package formats, and generates checksums. A successful package job does not prove runtime behavior on every Linux distribution or desktop environment.

Still required:
- Install and launch the Debian package on clean Ubuntu and Debian hosts.
- Test the portable archive on a separate supported Linux distribution.
- Verify file dialogs, keyboard/mouse input, editor rendering, terminal, Git, and process cancellation.
- Test X11 and Wayland sessions.
- Test package upgrade/removal and confirm user workspace data is preserved.
- Add ARM64 packaging only after separate build and runtime tests pass.
