# Build & Install Guide — Resident Evil 4 Android

## Prerequisites (Host Linux)
- Git, Python 3.8+, CMake 3.21+, Ninja
- **Temurin JDK 17** (`JAVA_HOME`)
- **Gradle 8.9**
- **Android SDK** (`ANDROID_HOME`) with:
  - `platforms;android-35`
  - `ndk;28.2.13676358`
  - `platform-tools` (`adb`)
- USB-connected ARM64 Android device (tested on Xiaomi Redmi Note 13 Pro 5G, Android 16)

## 1. Build Native PS2 Core (`libemucore.so`)

```bash
./scripts/build_core.sh
```

This script:
1. Shallow-clones **ARMSX2 v3.0.4** (`GPL-3.0`) into `emulator/armsx2/`.
2. Syncs `shaderc` third-party dependencies (`spirv-tools`, `glslang`, etc.).
3. Compiles `emucore` and the 4 `adrenotools` hook `.so`s for `arm64-v8a` with `-O3 -march=armv8.2-a+fp16+dotprod` (`-j4` to protect host RAM).
4. Stages the shared libraries into `emulator/src/main/jniLibs/arm64-v8a/` and runtime resources into `emulator/src/main/assets/resources/`.
5. Copies `COPYING.GPLv3` into the repository root.

*(Optional)* Strip debug symbols to shrink APK size from ~395 MB unstripped to ~30 MB:
```bash
"$ANDROID_HOME/ndk/28.2.13676358/toolchains/llvm/prebuilt/linux-x86_64/bin/llvm-strip" \
  --strip-unneeded emulator/src/main/jniLibs/arm64-v8a/*.so
```

## 2. Build Android APK

### Run Unit Tests
```bash
gradle :input:testDebugUnitTest :emulator:testDebugUnitTest --no-daemon
```

### Build R8-Minified Release APK (Recommended)
```bash
gradle :app:assembleRelease --no-daemon
# Output: app/build/outputs/apk/release/app-release.apk (~16 MB)
```
Copy to the delivery folder:
```bash
mkdir -p releases
cp -f app/build/outputs/apk/release/app-release.apk releases/re4-mobile-arm64.apk
```

### Build Debug APK
```bash
gradle :app:assembleDebug --no-daemon
# Output: app/build/outputs/apk/debug/app-debug.apk
```

## 3. Install & Stage Legal User-Provided Files

> **Important (No Copyrighted Content Included):** The APK contains **no PS2 BIOS** and **no game files**. You must supply your own legally dumped PS2 BIOS and Resident Evil 4 ISO/CHD.

### Automated Deploy (USB / ADB)
```bash
./scripts/deploy_device.sh releases/re4-mobile-arm64.apk
```

### Manual Install & File Placement
1. Install the APK and launch **RE4 Mobile** **once** first:
   ```bash
   adb install -r releases/re4-mobile-arm64.apk
   adb shell am start -W -n com.re4mobile.app/.MainActivity
   ```
   > **Android 16 / Scoped Storage Note:** Launching once lets the app UID create `bios/`, `games/`, `memcards/`, and `sstates/` with proper SELinux MCS labels. Do **not** run `adb shell mkdir` before the app creates those folders, or Android 16 may deny the app read access.
2. Push your PS2 BIOS (`.bin`, 4 MB) to:
   `/sdcard/Android/data/com.re4mobile.app/files/bios/`
   (or use the **Import BIOS (.bin)** button inside **Game Files**).
3. Push a **single copy** of your PS2 ISO/CHD to:
   `/sdcard/Android/data/com.re4mobile.app/files/games/`
4. Tap **Refresh** in **Game Files** (or relaunch the app) and tap **START GAME**.

## 4. Verify Installation
```bash
adb shell dumpsys package com.re4mobile.app | grep -E "versionCode|versionName"
```

## 5. Profiling Script
While actively playing RE4:
```bash
./scripts/profile_device.sh 60 logs/profile_run
```
Collects `dumpsys meminfo`, `dumpsys gfxinfo`, start/end CPU/GPU/battery temperatures, and `logcat`.
