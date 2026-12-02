#!/usr/bin/env bash
set -euo pipefail

VERSION="3.14.10"
ABI="aarch64"
ARCHIVE="python-${VERSION}-${ABI}-linux-android.tar.gz"
URL="https://www.python.org/ftp/python/${VERSION}/${ARCHIVE}"
SHA256="423c80b957330cf0ebb92b9b20f2294c292144a441bdb0ceb8c69d14928e569b"

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
DEST="${ROOT}/third_party/cpython"
TMP="$(mktemp -d)"
trap 'rm -rf "${TMP}"' EXIT

mkdir -p "${DEST}"
echo "Downloading official CPython ${VERSION} Android ${ABI} distribution..."
curl --fail --location --retry 3 --retry-delay 2 "${URL}" -o "${TMP}/${ARCHIVE}"
echo "${SHA256}  ${TMP}/${ARCHIVE}" | sha256sum --check --status || {
  echo "CPython archive SHA-256 verification failed." >&2
  exit 1
}

tar -xzf "${TMP}/${ARCHIVE}" -C "${TMP}"
PREFIX="${TMP}/prefix"
test -f "${PREFIX}/include/python3.14/Python.h"
test -f "${PREFIX}/lib/libpython3.14.so"
test -d "${PREFIX}/lib/python3.14"

rm -rf "${DEST}/prefix"
cp -a "${PREFIX}" "${DEST}/prefix"
printf 'CPython %s (%s) installed at %s\n' "${VERSION}" "${ABI}" "${DEST}/prefix"
