#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
PROJECT="$ROOT/src/12.Desktop/12.Desktop.csproj"
OUT="$ROOT/artifacts"
CONFIGURATION="${CONFIGURATION:-Release}"
RIDS=(win-x64 linux-x64 osx-x64 osx-arm64)
mkdir -p "$OUT"
for RID in "${RIDS[@]}"; do
  echo "Publishing 12 for $RID"
  dotnet publish "$PROJECT" -c "$CONFIGURATION" -r "$RID" --self-contained false -o "$OUT/$RID"
done
echo "Published platform outputs under $OUT"
