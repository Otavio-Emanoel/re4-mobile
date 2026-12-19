#!/usr/bin/env bash
set -euo pipefail

APP_ID="com.re4mobile.app"
DURATION="${1:-60}"
OUT_DIR="${2:-logs/profile_$(date +%Y%m%d_%H%M%S)}"
mkdir -p "$OUT_DIR"

echo "Profiling $APP_ID for ${DURATION}s -> $OUT_DIR"
adb shell "dumpsys gfxinfo $APP_ID reset" >/dev/null 2>&1 || true

read_thermals() {
  adb shell "dumpsys battery | grep -E 'temperature|level'; for z in /sys/class/thermal/thermal_zone*; do t=\$(cat \$z/type 2>/dev/null); v=\$(cat \$z/temp 2>/dev/null); case \"\$t\" in cpuss*|cpu-1-4*|gpu*) echo \"\$t=\$v\";; esac; done"
}

echo "=== START THERMALS ===" | tee "$OUT_DIR/thermals.txt"
read_thermals | tee -a "$OUT_DIR/thermals.txt"

sleep "$DURATION"

echo "=== END THERMALS ===" | tee -a "$OUT_DIR/thermals.txt"
read_thermals | tee -a "$OUT_DIR/thermals.txt"

adb shell "dumpsys gfxinfo $APP_ID" > "$OUT_DIR/gfxinfo.txt" 2>&1 || true
adb shell "dumpsys meminfo $APP_ID" > "$OUT_DIR/meminfo.txt" 2>&1 || true
adb logcat -d -t 500 -s RE4NativeApp:I RE4EmulatorEngine:I PCSX2:I ARMSX2:I > "$OUT_DIR/logcat_perf.txt" 2>&1 || true

echo "Saved profiling output in $OUT_DIR"
head -n 30 "$OUT_DIR/meminfo.txt" || true
grep -E "Total frames|Janky|percentile" "$OUT_DIR/gfxinfo.txt" || true
