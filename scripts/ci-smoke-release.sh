#!/usr/bin/env bash
# Dipanggil: script: bash scripts/ci-smoke-release.sh <apk> <out-dir>
# android-emulator-runner menjalankan tiap baris `script:` di shell terpisah, jadi logika harus ada di berkas ini.
set -euo pipefail

PKG="com.aistudio.simlabtkj.wzqpfx"
APK="${1:-app/build/outputs/apk/release/app-release.apk}"
OUT="${2:-dist-smoke}"
WAIT_SECONDS="${SMOKE_WAIT_SECONDS:-25}"

mkdir -p "$OUT"
adb logcat -c
adb install -r "$APK"
adb shell am start -W -n "$PKG/com.example.MainActivity"
sleep "$WAIT_SECONDS"

PID="$(adb shell pidof "$PKG" | tr -d '\r\n' || true)"
adb logcat -d -b crash > "$OUT/crash.txt" || true
adb logcat -d -v time > "$OUT/logcat.txt" || true
echo "SIMLAB release PID after ${WAIT_SECONDS}s: '${PID}'"

if [ -z "$PID" ]; then
  echo "::error::Proses $PKG tidak aktif setelah ${WAIT_SECONDS} detik (force close?)"
  exit 1
fi

# Buffer crash bisa memuat proses sistem lain di emulator -> hanya hitung yang menyebut package SIMLAB.
if grep -q "$PKG" "$OUT/crash.txt"; then
  echo "::error::Buffer crash logcat memuat crash $PKG setelah peluncuran APK rilis"
  cat "$OUT/crash.txt"
  exit 1
fi

python3 - "$OUT/logcat.txt" "$PKG" <<'PY'
import sys
path, pkg = sys.argv[1], sys.argv[2]
with open(path, "r", encoding="utf-8", errors="replace") as f:
    lines = f.readlines()
for idx, line in enumerate(lines):
    if "FATAL EXCEPTION" in line:
        window = "".join(lines[idx:idx + 8])
        if pkg in window:
            print("::error::FATAL EXCEPTION untuk package SIMLAB ditemukan di logcat:")
            print(window)
            sys.exit(1)
print("Smoke test emulator APK rilis lulus: proses hidup & bebas FATAL EXCEPTION.")
PY
