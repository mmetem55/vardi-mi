#!/usr/bin/env bash
# Rebuilds app/src/main/assets/seed.zip from a device that has finished its first download.
# Usage: tools/capture_seed.sh [adb serial]   (debug build installed, wait until Settings shows all routes)
set -euo pipefail
SER=${1:+-s $1}; PKG=com.mmetem55.vardimi; TMP=$(mktemp -d)
adb $SER exec-out run-as $PKG tar cf - -C files static routes > "$TMP/seed.tar"
tar xf "$TMP/seed.tar" -C "$TMP"
python3 - "$TMP" <<'PY'
import os, sys, zipfile
t = sys.argv[1]; out = "app/src/main/assets/seed.zip"
with zipfile.ZipFile(out, "w", zipfile.ZIP_DEFLATED, compresslevel=9) as z:
    for d in ("static", "routes"):
        for f in sorted(os.listdir(f"{t}/{d}")):
            if not f.endswith(".tmp"): z.write(f"{t}/{d}/{f}", f"{d}/{f}")
print(out, os.path.getsize(out), "bytes")
PY
rm -rf "$TMP"
