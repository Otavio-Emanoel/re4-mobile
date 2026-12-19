#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
APP_ID="com.re4mobile.app"
APK_PATH="${1:-$ROOT_DIR/app/build/outputs/apk/debug/app-debug.apk}"
APP_FILES="/sdcard/Android/data/$APP_ID/files"

RE4_SOURCE_DIR="${RE4_SOURCE_DIR:-}"
if [ -z "$RE4_SOURCE_DIR" ]; then
  echo "ERROR: Set RE4_SOURCE_DIR to the folder containing your legally dumped RE4 ISO and PS2 BIOS zip." >&2
  echo "Example: RE4_SOURCE_DIR='/path/to/Resident Evil 4' ./scripts/deploy_device.sh" >&2
  exit 1
fi
ISO_SRC="$RE4_SOURCE_DIR/Resident Evil 4 (Europe) (En,Fr,De,Es,It).iso"
BIOS_ZIP="$RE4_SOURCE_DIR/ps2-0200e-20040614-100914.zip"
BIOS_NAME="ps2-0200e-20040614-100914.bin"
ISO_DST_NAME="Resident_Evil_4_PAL.iso"

if [ ! -f "$APK_PATH" ]; then
  echo "APK not found at $APK_PATH — building :app:assembleDebug..."
  (cd "$ROOT_DIR" && bash -lc "gradle :app:assembleDebug --no-daemon")
fi

echo "Checking connected ADB device..."
adb wait-for-device
adb devices -l

echo "Installing APK: $APK_PATH"
adb install -r "$APK_PATH"

echo "Verifying installed version..."
adb shell dumpsys package "$APP_ID" | grep -E "versionCode|versionName" | head -n 4

echo "Ensuring app creates storage folders with proper SELinux MCS labels..."
adb shell am start -W -n "$APP_ID/.MainActivity" >/dev/null 2>&1 || true
sleep 2
adb shell "mkdir -p '$APP_FILES/bios' '$APP_FILES/games' '$APP_FILES/memcards' '$APP_FILES/sstates'"

echo "Checking BIOS on device..."
if adb shell "[ -f '$APP_FILES/bios/$BIOS_NAME' ]" 2>/dev/null; then
  echo "  BIOS already present at $APP_FILES/bios/$BIOS_NAME"
else
  TMP_BIOS="$(mktemp -d)"
  trap 'rm -rf "$TMP_BIOS"' EXIT
  echo "  Extracting $BIOS_NAME to temp dir (source zip untouched)..."
  unzip -q "$BIOS_ZIP" "$BIOS_NAME" -d "$TMP_BIOS"
  echo "  Pushing BIOS to device..."
  adb push "$TMP_BIOS/$BIOS_NAME" "$APP_FILES/bios/$BIOS_NAME"
  rm -rf "$TMP_BIOS"
fi

echo "Checking RE4 ISO on device (single-copy constraint)..."
if adb shell "[ -f '$APP_FILES/games/$ISO_DST_NAME' ]" 2>/dev/null; then
  REMOTE_SIZE=$(adb shell "stat -c %s '$APP_FILES/games/$ISO_DST_NAME'" | tr -d '\r')
  LOCAL_SIZE=$(stat -c %s "$ISO_SRC")
  if [ "$REMOTE_SIZE" = "$LOCAL_SIZE" ]; then
    echo "  ISO already present and exact size ($REMOTE_SIZE bytes)"
  else
    echo "  WARNING: Size mismatch (remote=$REMOTE_SIZE local=$LOCAL_SIZE). Not duplicating automatically."
  fi
else
  echo "  Checking available device storage..."
  AVAIL_KB=$(adb shell "df -k /storage/emulated/0 | tail -n 1 | awk '{print \$4}'" | tr -d '\r')
  LOCAL_KB=$(( $(stat -c %s "$ISO_SRC") / 1024 ))
  REQUIRED_KB=$(( LOCAL_KB + 1048576 )) # ISO + 1 GB safety margin
  echo "  Device free: ${AVAIL_KB} KB | ISO size: ${LOCAL_KB} KB | Safety threshold: ${REQUIRED_KB} KB"
  if [ "$AVAIL_KB" -lt "$REQUIRED_KB" ]; then
    echo "ERROR: Insufficient free storage on device to push RE4 ISO safely!" >&2
    exit 1
  fi
  echo "  Pushing RE4 PAL ISO once to $APP_FILES/games/$ISO_DST_NAME..."
  adb push "$ISO_SRC" "$APP_FILES/games/$ISO_DST_NAME"
fi

echo "Deploy complete."
