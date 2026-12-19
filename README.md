# Resident Evil 4 — Native Android Gaming Experience

A modular Android application for playing the original **PlayStation 2** version of *Resident Evil 4* locally on ARM64 Android devices, powered by the open-source **ARMSX2 v3.0.4** (`GPL-3.0`) native ARM64 JIT core and a custom **swipe-based touchscreen camera & aiming interface** (no right virtual joystick).

> **Legal Notice:** This repository and its APK contain **zero copyrighted Capcom assets, zero game ISOs, and zero PS2 BIOS files**. You must provide your own legally dumped PS2 BIOS and *Resident Evil 4* PS2 disc image.

## Key Features

- **100% Local Execution:** Native ARM64 JIT (`EE`, `IOP`, `VU0/COP2`, `mVU`, `VU1`), Vulkan 1.3 renderer (with OpenGL ES 3.2 fallback), ADPF big-core scheduling, and Oboe low-latency audio.
- **Verified Performance (Xiaomi Redmi Note 13 Pro 5G / SM7435 / Adreno 710):**
  - **`59.6–59.9 FPS` (`100%` speed)** in village forest gameplay at **`1.5×` Vulkan, `16:9 Widescreen`**
  - **`16 MB`** R8-minified release APK · **`755 ms`** cold launch · **`530 MB PSS`** memory
- **Custom RE4 Touchscreen Controls (No Right Joystick):**
  - **Left Analog Joystick:** Floating (dynamic) or fixed, adjustable deadzone/sensitivity/8-way snapping.
  - **Swipe Camera & Aiming (`RE4_SMART` mode):** Toggle or hold `AIM (R1)` and swipe anywhere on the right side to aim Leon's laser sight via the left stick — or swipe while walking to nudge the camera via the right stick! Includes **Drag-on-Aim**, sensitivity, smoothing, acceleration, and invert X/Y.
  - **Pure Multitouch Isolation:** Independent per-pointer tracking supports simultaneous movement, aiming, firing, and camera swipes.
  - **Live Controller Editor:** Drag-and-drop button positioning, resizing, opacity, Type A/B/C presets, and per-button PS2 remapping.
- **Save System Separation:** Official **PS2 Memory Cards** (`.ps2` in-game typewriter saves with backups) kept strictly separate from **Emulator Save States** (Slots 1–10 + Autosave).
- **Dark RE4-Inspired Compose UI:** Home, File Manager (ISO/CHD/BIOS validation), Settings (only real wired engine controls), Save Manager, Controller Editor, and In-Game Pause Overlay.

## Architecture

| Module | Responsibility |
| --- | --- |
| `:app` | `MainActivity` (Compose host) and `GameActivity` (immersive landscape `SurfaceView` + overlay + gamepad passthrough) |
| `:ui` | Jetpack Compose Material 3 screens & dark survival-horror theme |
| `:input` | Zero-allocation `TouchOverlayView`, `MultiTouchPointerTracker`, `CameraGestureEngine`, `VirtualJoystickMath`, `Re4ControlScheme` |
| `:emulator` | ARMSX2 3.0.4 JNI bridge (`NativeApp`, `HttpClient`, `BiosInfo`, `org.libsdl.app.*`), `EmulatorEngine`, `SaveManager`, `GameFileValidator`, `PerfTelemetry` |
| `scripts/` | `build_core.sh`, `deploy_device.sh`, `profile_device.sh` |

## Documentation

- [Device Analysis](docs/DEVICE_ANALYSIS.md)
- [Technical Architecture & Engine Selection](docs/TECHNICAL_ARCHITECTURE.md)
- [Input Mapping & Swipe Camera Design](docs/INPUT_MAPPING.md)
- [Performance Report](docs/PERFORMANCE_REPORT.md)
- [Build & Install Guide](docs/BUILD_AND_INSTALL.md)
- [Project Status & Milestones](docs/PROJECT_STATUS.md)

## Quick Start

```bash
# 1. Build native ARMSX2 v3.0.4 core (arm64-v8a)
./scripts/build_core.sh

# 2. Run automated JVM unit tests
gradle :input:testDebugUnitTest :emulator:testDebugUnitTest --no-daemon

# 3. Build R8 release APK
gradle :app:assembleRelease --no-daemon

# 4. Deploy APK + user-provided BIOS/ISO to connected Android phone
./scripts/deploy_device.sh releases/re4-mobile-arm64.apk
```

## License

Core emulation engine: **ARMSX2 v3.0.4** (fork of PCSX2), licensed under **GNU GPL v3.0** — see [COPYING.GPLv3](COPYING.GPLv3).  
SDL3 Android Java bridge (`org.libsdl.app.*`): **zlib License**.  
App frontend, custom input engine, tests, and scripts: GPL-3.0 compatible.
