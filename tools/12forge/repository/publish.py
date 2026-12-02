#!/usr/bin/env python3
"""Build and sign a 12Forge repository using an Ed25519 publisher key.

Requires: python -m pip install -r tools/12forge/repository/requirements.txt
The private key is read locally and is never copied into the repository output.
"""
from __future__ import annotations

import argparse
import base64
import hashlib
import json
import os
from pathlib import Path
import re
import zipfile

from cryptography.hazmat.primitives import serialization
from cryptography.hazmat.primitives.asymmetric.ed25519 import Ed25519PrivateKey

ROOT = Path(__file__).resolve().parent
DEFAULT_PACKAGES = ROOT / "packages"
DEFAULT_DIST = ROOT / "dist"


def load_private_key(path: Path) -> Ed25519PrivateKey:
    if not path.is_file():
        raise SystemExit(f"Private key not found: {path}")
    key = serialization.load_pem_private_key(path.read_bytes(), password=None)
    if not isinstance(key, Ed25519PrivateKey):
        raise SystemExit("Publisher key must be Ed25519.")
    return key


def generate_key(args: argparse.Namespace) -> None:
    private_path = args.private_key.expanduser().resolve()
    public_path = args.public_key.expanduser().resolve()
    if private_path.exists() or public_path.exists():
        raise SystemExit("Refusing to overwrite an existing key. Choose new paths or back them up yourself.")
    private_path.parent.mkdir(parents=True, exist_ok=True)
    public_path.parent.mkdir(parents=True, exist_ok=True)
    key = Ed25519PrivateKey.generate()
    private_bytes = key.private_bytes(
        serialization.Encoding.PEM,
        serialization.PrivateFormat.PKCS8,
        serialization.NoEncryption(),
    )
    public_der = key.public_key().public_bytes(
        serialization.Encoding.DER,
        serialization.PublicFormat.SubjectPublicKeyInfo,
    )
    private_path.write_bytes(private_bytes)
    try:
        os.chmod(private_path, 0o600)
    except OSError:
        pass
    public_path.write_text(base64.b64encode(public_der).decode("ascii") + "\n", encoding="ascii")
    print(f"Private signing key: {private_path}")
    print(f"Public key (paste into 12Forge): {public_path}")
    print("IMPORTANT: keep the private key offline/backed up. Never commit or upload it.")


def safe_relative_file(package_root: Path, relative: str) -> Path:
    normalized = relative.replace("\\", "/")
    rel = Path(normalized)
    if rel.is_absolute() or not normalized or any(part in ("", ".", "..") for part in normalized.split("/")):
        raise SystemExit(f"Unsafe package path: {relative!r}")
    candidate = package_root / rel
    if candidate.is_symlink() or not candidate.is_file():
        raise SystemExit(f"Package file is missing or is a symlink: {relative}")
    if package_root.resolve() not in candidate.resolve().parents:
        raise SystemExit(f"Package path escapes its root: {relative}")
    return candidate


def build_package(package_root: Path, dist_packages: Path) -> dict:
    manifest_path = package_root / "package.json"
    if not manifest_path.is_file():
        raise SystemExit(f"Missing package.json: {package_root}")
    manifest = json.loads(manifest_path.read_text(encoding="utf-8"))
    name = manifest.get("name")
    version = manifest.get("version")
    description = manifest.get("description", "")
    executables = manifest.get("executables", [])
    abis = manifest.get("abis", ["any"])
    min_android_api = manifest.get("min_android_api", 26)
    if not isinstance(name, str) or not re.fullmatch(r"[a-z0-9][a-z0-9._+-]{0,63}", name):
        raise SystemExit(f"Invalid package name in {manifest_path}")
    if not isinstance(version, str) or not re.fullmatch(r"[0-9A-Za-z][0-9A-Za-z.+_-]{0,63}", version):
        raise SystemExit(f"Invalid package version for {name}")
    if not isinstance(description, str) or not isinstance(executables, list) or not all(isinstance(x, str) for x in executables):
        raise SystemExit(f"Invalid description/executables in {manifest_path}")
    allowed_abis = {"any", "armeabi-v7a", "arm64-v8a", "x86", "x86_64", "riscv64"}
    if (not isinstance(abis, list) or not abis or
            not all(isinstance(abi, str) and abi in allowed_abis for abi in abis) or
            len(set(abis)) != len(abis) or ("any" in abis and len(abis) != 1)):
        raise SystemExit(f"Invalid Android ABI list in {manifest_path}")
    if (not isinstance(min_android_api, int) or isinstance(min_android_api, bool)
            or not 26 <= min_android_api <= 100):
        raise SystemExit(f"Invalid min_android_api in {manifest_path}; expected an integer from 26 to 100")
    for item in executables:
        safe_relative_file(package_root, item)

    archive_name = f"{name}-{version}.zip"
    archive_path = dist_packages / archive_name
    dist_packages.mkdir(parents=True, exist_ok=True)
    with zipfile.ZipFile(archive_path, "w", compression=zipfile.ZIP_DEFLATED, compresslevel=9) as archive:
        for file_path in sorted(package_root.rglob("*")):
            if file_path.is_symlink():
                raise SystemExit(f"Symlinks are not allowed in packages: {file_path}")
            if file_path.is_file():
                relative = file_path.relative_to(package_root).as_posix()
                safe_relative_file(package_root, relative)
                archive.write(file_path, relative)
    digest = hashlib.sha256(archive_path.read_bytes()).hexdigest()
    return {
        "name": name,
        "version": version,
        "description": description,
        "url": f"packages/{archive_name}",
        "sha256": digest,
        "executables": executables,
        "abis": abis,
        "min_android_api": min_android_api,
    }


def publish(args: argparse.Namespace) -> None:
    base_url = args.base_url.strip()
    if not base_url.startswith("https://") or base_url.endswith("/"):
        raise SystemExit("--base-url must be an HTTPS URL without a trailing slash, pointing to hosted index.json")
    packages_dir = args.packages_dir.resolve()
    dist_dir = args.dist_dir.resolve()
    if not packages_dir.is_dir():
        raise SystemExit(f"Package source directory does not exist: {packages_dir}")
    private_key = load_private_key(args.private_key.expanduser().resolve())
    dist_dir.mkdir(parents=True, exist_ok=True)
    dist_packages = dist_dir / "packages"
    entries = []
    seen = set()
    for package_root in sorted(p for p in packages_dir.iterdir() if p.is_dir()):
        entry = build_package(package_root, dist_packages)
        if entry["name"] in seen:
            raise SystemExit(f"Duplicate package name: {entry['name']}")
        seen.add(entry["name"])
        entries.append(entry)

    index_bytes = (json.dumps({"schema": 1, "packages": entries}, ensure_ascii=False, indent=2) + "\n").encode("utf-8")
    signature = private_key.sign(index_bytes)
    (dist_dir / "index.json").write_bytes(index_bytes)
    (dist_dir / "index.json.sig").write_bytes(signature)
    print(f"Published {len(entries)} package(s) into {dist_dir}")
    print(f"Index URL: {base_url}")
    print("Upload index.json, index.json.sig, and packages/ together over HTTPS.")
    print("Do not upload the private signing key.")


def main() -> None:
    parser = argparse.ArgumentParser(description="12Forge signed repository publisher")
    sub = parser.add_subparsers(dest="command", required=True)
    keygen = sub.add_parser("keygen", help="Generate a new Ed25519 publisher keypair")
    keygen.add_argument("--private-key", type=Path, default=Path.home() / ".12forge" / "publisher-private.pem")
    keygen.add_argument("--public-key", type=Path, default=Path.home() / ".12forge" / "publisher-public.txt")
    keygen.set_defaults(func=generate_key)
    build = sub.add_parser("publish", help="Build package ZIPs and sign index.json")
    build.add_argument("--private-key", type=Path, required=True)
    build.add_argument("--packages-dir", type=Path, default=DEFAULT_PACKAGES)
    build.add_argument("--dist-dir", type=Path, default=DEFAULT_DIST)
    build.add_argument("--base-url", required=True)
    build.set_defaults(func=publish)
    args = parser.parse_args()
    args.func(args)


if __name__ == "__main__":
    main()
