# 12Forge repository publisher

This tool creates the signed repository format consumed by 12Droid's ForgeEngine. It does not invent or bundle Python, Node.js, OpenCV, or other runtime packages. Only reviewed Android-compatible payloads placed under the packages directory are published.

## 1. Install the publisher dependency

    python -m pip install -r tools/12forge/repository/requirements.txt

## 2. Generate the repository signing key once

    python tools/12forge/repository/publish.py keygen

Default output:
- ~/.12forge/publisher-private.pem — secret signing key; keep it offline and back it up securely.
- ~/.12forge/publisher-public.txt — Base64 X.509 Ed25519 public key.

Paste the public key into 12Droid's 12Forge screen. Never commit, email, or upload the private key. The tool refuses to overwrite existing key files.

## 3. Prepare a package directory

Each package is a directory under tools/12forge/repository/packages/<package-name>/. It must contain package.json and its actual payload files.

Example manifest:

    {
      "name": "example-tool",
      "version": "1.0.0",
      "description": "Example Android command-line tool",
      "abis": ["arm64-v8a"],
      "min_android_api": 26,
      "executables": ["bin/example-tool"]
    }

Every executable path must name a real file inside the package directory. Paths that escape the package directory and symlinks are rejected. Executable files are marked executable by the Android installer.

Compatibility is enforced before installation. Set `abis` to one or more of `arm64-v8a`, `armeabi-v7a`, `x86`, `x86_64`, or `riscv64`; use only `["any"]` for architecture-independent content. Set `min_android_api` to the minimum Android API level (26 or newer). Older manifests default to `["any"]` and API 26 for backward compatibility. Native binaries must be built for Android/Bionic and every declared ABI, and tested on matching devices. Do not upload desktop Linux binaries as Android packages. Include required runtime libraries and document licenses/notices.

## 4. Build and sign the repository

Use the final HTTPS URL where index.json will be hosted:

    python tools/12forge/repository/publish.py publish \
      --private-key ~/.12forge/publisher-private.pem \
      --base-url https://YOUR-HOST/12forge/index.json

The output directory tools/12forge/repository/dist/ contains:
- index.json
- index.json.sig (raw 64-byte Ed25519 signature over the exact index bytes)
- packages/*.zip (SHA-256 values are recorded in the signed index)

Upload the index, signature, and package directory together to the HTTPS host. Configure the exact index URL and public key in 12Droid. The app verifies the signature before trusting package metadata and verifies each ZIP checksum before installation.

## 5. Current package status

The publishing tool is ready for real payloads. The catalogue intentionally starts empty: Python, Node.js, and OpenCV are not installable yet until Android-compatible builds, dependencies, licenses, and device tests are supplied. No placeholder packages are published.
