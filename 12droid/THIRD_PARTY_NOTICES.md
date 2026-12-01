# Third-party notices — 12Droid

## Termux Terminal Emulator libraries

12Droid uses the following separately published libraries from the Termux project:

- `com.termux.termux-app:terminal-view:0.118.0`
- `com.termux.termux-app:terminal-emulator:0.118.0`

The upstream Termux project identifies the terminal-view and terminal-emulator modules as Apache License 2.0 components. The Termux application itself is GPL-3.0-only; 12Droid does not incorporate the Termux application or its GPL-only application modules.

Copyright notices and license terms for the reused modules remain those of their upstream authors and contributors. See https://github.com/termux/termux-app and https://www.apache.org/licenses/LICENSE-2.0.

The terminal emulator's native PTY backend is included by the terminal-emulator library. 12Droid launches the Android system shell in its own app-private directory; this does not install Termux or grant root access.
