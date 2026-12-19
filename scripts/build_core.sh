#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
ARMSX2_DIR="$ROOT_DIR/emulator/armsx2"
SRC_DIR="$ARMSX2_DIR/platforms/android/app/src/main/cpp"
BUILD_DIR="$ROOT_DIR/emulator/build-arm64"
OUT_LIBS="$ROOT_DIR/emulator/src/main/jniLibs/arm64-v8a"
OUT_ASSETS="$ROOT_DIR/emulator/src/main/assets/resources"

ANDROID_SDK="${ANDROID_HOME:-$HOME/Android/Sdk}"
NDK_DIR="${ANDROID_NDK_HOME:-$ANDROID_SDK/ndk/28.2.13676358}"
if [ ! -d "$NDK_DIR" ]; then
  if [ -d "$ANDROID_SDK/ndk/29.0.14206865" ]; then
    NDK_DIR="$ANDROID_SDK/ndk/29.0.14206865"
  else
    echo "ERROR: Android NDK not found at $NDK_DIR" >&2
    exit 1
  fi
fi

if [ ! -d "$ARMSX2_DIR/.git" ]; then
  echo "Cloning ARMSX2 v3.0.4..."
  git clone --branch 3.0.4 --depth 1 --recurse-submodules --shallow-submodules \
    https://github.com/ARMSX2/ARMSX2.git "$ARMSX2_DIR"
fi

if [ ! -d "$SRC_DIR/3rdparty/shaderc/third_party/spirv-tools" ]; then
  echo "Syncing shaderc third-party dependencies..."
  python3 "$SRC_DIR/3rdparty/shaderc/utils/git-sync-deps"
fi

echo "Configuring ARMSX2 3.0.4 (arm64-v8a) with NDK: $NDK_DIR"
cmake -S "$SRC_DIR" -B "$BUILD_DIR" -G Ninja \
  -DCMAKE_TOOLCHAIN_FILE="$NDK_DIR/build/cmake/android.toolchain.cmake" \
  -DANDROID_ABI=arm64-v8a \
  -DANDROID_PLATFORM=android-30 \
  -DANDROID_STL=c++_static \
  -DANDROID=true \
  -DCMAKE_BUILD_TYPE=Release \
  -DLTO_PCSX2_CORE=OFF \
  -DARMSX2_ENABLE_LSFG=OFF \
  -DCMAKE_C_FLAGS="-O3 -march=armv8.2-a+fp16+dotprod" \
  -DCMAKE_CXX_FLAGS="-O3 -march=armv8.2-a+fp16+dotprod"

JOBS="${BUILD_JOBS:-4}"
echo "Building emucore and adrenotools hook libs with -j$JOBS..."
cmake --build "$BUILD_DIR" --target emucore hook_impl main_hook file_redirect_hook gsl_alloc_hook -- -j"$JOBS"

echo "Staging shared libraries into $OUT_LIBS..."
mkdir -p "$OUT_LIBS"
for lib in libemucore.so libhook_impl.so libmain_hook.so libfile_redirect_hook.so libgsl_alloc_hook.so; do
  found=$(find "$BUILD_DIR" -name "$lib" -type f | head -n 1 || true)
  if [ -z "$found" ]; then
    echo "ERROR: Missing expected library $lib in $BUILD_DIR" >&2
    exit 1
  fi
  cp -f "$found" "$OUT_LIBS/$lib"
  echo "  staged: $lib ($(du -h "$OUT_LIBS/$lib" | cut -f1))"
done

echo "Staging runtime resources and GPL-3.0 license..."
cp -f "$ARMSX2_DIR/COPYING.GPLv3" "$ROOT_DIR/COPYING.GPLv3"
python3 - <<EOF
import os, shutil
src = "$ARMSX2_DIR/bin/resources"
dst = "$OUT_ASSETS"
if os.path.exists(dst):
    shutil.rmtree(dst)
for root, dirs, files in os.walk(src):
    rel = os.path.relpath(root, src)
    if rel == "shaders" or rel.startswith("shaders" + os.sep):
        dirs[:] = []
        continue
    out_dir = dst if rel == "." else os.path.join(dst, rel)
    os.makedirs(out_dir, exist_ok=True)
    for fn in files:
        if rel == "." and fn == "GameIndex.yaml":
            continue
        if rel == "fonts" and fn.startswith("Twemoji"):
            continue
        shutil.copy2(os.path.join(root, fn), os.path.join(out_dir, fn))
EOF

echo "Verifying libemucore.so ABI and JNI exports..."
file "$OUT_LIBS/libemucore.so"
nm -D "$OUT_LIBS/libemucore.so" | grep -E "NativeApp_(initialize|runVMThread|setPadButton)" | head -n 10
echo "ARMSX2 native core build COMPLETE."
