# Technical Architecture — Resident Evil 4 Android

## 1. Engine Selection & Comparative Analysis

We evaluated five distinct architectures for running *Resident Evil 4 (PS2, PAL `SLES-53702`)* locally on the Xiaomi Redmi Note 13 Pro 5G (`SM7435` / Adreno 710 / Android 16):

| Strategy / Engine | Type | License | Android ARM64 | Rendering | Audio | Save States / Memcards | RE4 PAL Compatibility | Maintenance | Decision |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| **ARMSX2 v3.0.4** | Full PS2 emulator (fork of PCSX2 with native ARM64 JIT) | **GPL-3.0** | Native ARM64 JIT (EE, IOP, VU0/COP2, mVU, VU1, vtlb) | Vulkan 1.3, GLES 3.2, Software, AdrenoTools | Oboe (low-latency) | Both (`.ps2` memcards + `.p2s` slots & autosave) | High (PCSX2 20-year core + active mobile fixes) | Very active (`3.0.4` released Dec 2026) | **SELECTED** |
| **Play! (`jpd002/Play-`)** | BIOS-less HLE PS2 emulator | BSD/MIT (permissive, repo reports `NOASSERTION`) | Native ARM64 | Vulkan / OpenGL ES | OpenSL/AAudio | Basic memcard + states | Low–Medium (graphical glitches & heavy drops in RE4) | Active, slower progress | Rejected |
| **PS2Recomp (`ran-j/PS2Recomp`)** | Static MIPS-to-C++ recompiler | GPL-3.0 | Compiles C++ to ARM64 via `sse2neon` | Raylib 5.5 (no mature HW GS parity) | Basic stub/raylib | Folder `mc0` only | Incomplete/unproven for full `SLES-53702`; `ps2_android_runtime.cpp` touch overlay is a 1-line TODO; FFmpeg OFF on Android | Active, experimental | Rejected |
| **Upstream PCSX2** | Full PS2 emulator (desktop) | GPL-3.0 | Interpreter only on ARM64 (JIT is x86-64 only) | Vulkan / OpenGL / Software | Cubeb | Both | High on x86-64, too slow on ARM64 | Very active | Rejected (x86-64 JIT only) |
| **AetherSX2 / NetherSX2** | Closed-source / binary-patched Android PS2 emulator | Proprietary / patched binary | Native ARM64 | Vulkan / OpenGL ES | Oboe | Both | High | Discontinued (2023) / binary patches only | Rejected (closed source) |

### Why ARMSX2 3.0.4 Wins
- Combines **20 years of PCSX2 hardware accuracy** with a complete **native ARM64 JIT** for EE, IOP, COP2/VU0, mVU, and VU1.
- First-class **Vulkan 1.3 + AdrenoTools + Oboe + ADPF** support matching our Snapdragon 7s Gen 2 / Adreno 710 hardware.
- Optional heavy dependencies (`librashader`/Rust, `ffmpeg` DVD player, Discord SDK, LSFG) compile out cleanly when absent.
- 100% open-source under **GPL-3.0**, legally clean to integrate as long as we keep source/license notices transparent (`COPYING.GPLv3`) and never bundle BIOS or game ISOs.

## 2. Licensing & Legal Boundaries

- Core engine: **ARMSX2 v3.0.4** (`GPL-3.0`). `COPYING.GPLv3` is included at the repository root and in app assets.
- All app UI, input logic, validation, and build scripts in this repository are authored under GPL-3.0 compatible terms.
- **Zero copyrighted assets** are bundled in Git or the APK:
  - No PS2 BIOS files (user imports/selects legally dumped BIOS).
  - No RE4 ISO, ELF, textures, audio, or Capcom artwork.

## 3. Modular System Architecture

```mermaid
flowchart TD
    subgraph APP["app (Android Entry & Lifecycle)"]
        MA["MainActivity (Compose Host)"]
        GA["GameActivity (Landscape + Immersive)"]
    end

    subgraph UI["ui (Jetpack Compose Material 3)"]
        HS["HomeScreen"]
        FM["FileManagerScreen"]
        SS["SettingsScreen"]
        CE["ControllerEditorScreen"]
        SM["SaveManagerScreen"]
        PO["InGamePauseOverlay"]
    end

    subgraph INPUT["input (Zero-Alloc Custom View & Pure Kotlin)"]
        TOV["TouchOverlayView (120Hz Canvas)"]
        MTT["MultiTouchPointerTracker"]
        CGE["CameraGestureEngine (RE4 Smart / Right Stick)"]
        VJM["VirtualJoystickMath"]
        RCS["Re4ControlScheme + ControlLayoutStore"]
        PS["PadSink Interface"]
    end

    subgraph EMU["emulator (Engine Wrapper & JNI Bridge)"]
        EE["EmulatorEngine"]
        NA["kr.co.iefriends.pcsx2.NativeApp (JNI)"]
        GV["GameFileValidator"]
        SV["SaveManager (Memcards & States)"]
        PT["PerfTelemetry (FPS / CPU / GS / Thermal)"]
        ES["EmulatorSettings / SettingsStore"]
    end

    subgraph NATIVE["ARMSX2 3.0.4 Native Core (libemucore.so)"]
        CPU["ARM64 JIT (EE / IOP / VU0 / VU1 / mVU)"]
        GS["GS Renderer (Vulkan 1.3 / GLES 3.2 / SW)"]
        SPU["SPU2 -> Oboe Low-Latency Audio"]
        PAD["DualShock 2 Pad State"]
        MEM["Memcard / SaveState Engine"]
    end

    MA --> HS & FM & SS & CE & SM
    MA -->|"Launch ISO"| GA
    GA --> PO
    GA --> TOV
    GA -->|"SurfaceView"| GS
    TOV --> MTT
    MTT --> VJM & CGE
    VJM & CGE --> PS
    PS --> NA
    EE --> NA
    SV --> NA
    PT --> NA
    GV --> NA
    ES --> EE
    NA --> CPU & GS & SPU & PAD & MEM
```

## 4. Pipelines

### Rendering Pipeline
1. `GameActivity` creates a landscape `SurfaceView` spanning the full display (`WindowInsetsControllerCompat` sticky immersive).
2. `SurfaceHolder.Callback` invokes `EmulatorEngine.onSurfaceCreated()` / `onSurfaceChanged(surface, w, h)` / `onSurfaceDestroyed()`.
3. `EmulatorEngine` configures `Vulkan` (default) or `OpenGL ES 3.2` via `NativeApp.renderVulkan()` / `renderOpenGL()` + `setSetting("EmuCore/GS", "upscale_multiplier", ...)` + `commitSettings()`.
4. On Adreno 710, `ARMSX2` compiles shaders via bundled `shaderc` and caches pipelines on disk inside app data.
5. `setDisplayRefreshRate(...)` informs pacing for the 120 Hz screen; `setAdpfEnabled(true)` hints Android's `PerformanceHintManager` to keep EE/GS threads on Cortex-A78 cores.

### Input Pipeline
1. `TouchOverlayView` intercepts `MotionEvent` directly on the Android view (no Compose recomposition in the hot touch path).
2. `MultiTouchPointerTracker` assigns each `pointerId` independently to `LEFT_STICK`, `CAMERA_GESTURE`, or `BUTTON(id)` (plus optional drag-on-aim when pressing `R1`).
3. `VirtualJoystickMath` computes deadzone-filtered analog deflection mapped to `1..32767` on `L_UP/DOWN/LEFT/RIGHT`.
4. `CameraGestureEngine` maps finger swipe deltas into smooth analog stick deflection:
   - **`RE4_SMART` (default):** Drives **Left Stick** while `R1` (Aim) or `L1` (Knife) is held (and left stick is idle), giving true finger-drag aiming in RE4 PS2; drives **Right Stick** when walking (plus optional horizontal turn assist).
   - **`PURE_RIGHT_STICK`:** Always drives **Right Stick**.
5. Physical Bluetooth/USB gamepads are forwarded through `GameActivity.onKeyDown/Up` and `onGenericMotionEvent` into the same `PadSink`.
6. `PadSink` calls `NativeApp.setPadButton(keycode, range, pressed)` directly into ARMSX2's DualShock 2 state.

### Audio Pipeline
- `ARMSX2` SPU2 outputs directly via **Oboe** (AAudio on Android 16, backed by `android.hardware.audio.low_latency`).
- Volume and mute controls call `NativeApp.setAudioVolume(0..100)` and `NativeApp.setAudioMuted(bool)`.

### Storage & JNI Lifecycle
- `NativeApp.initializeOnce(context)` pins `DataRoot` to `context.getExternalFilesDir(null)` (`/sdcard/Android/data/com.re4mobile.app/files`) and `BiosFolder` to `<DataRoot>/bios`.
- Runtime resources (`bin/resources` minus shaders/GameIndex/Twemoji) are extracted once from APK assets into `<DataRoot>/resources`.
- Game images live in `<DataRoot>/games/` (single copy only due to the device's 12 GB free storage) or are opened via SAF content URIs (`openContentUri` callback).
- `kr.co.iefriends.pcsx2.NativeApp`, `kr.co.iefriends.pcsx2.HttpClient`, and `com.armsx2.BiosInfo` implement the exact JNI signatures expected by `libemucore.so` (protected by ProGuard keep rules in release builds).

## 5. Known Technical Limitations

1. **PS2 Original Aiming Mechanics:** *Resident Evil 4* PS2 does not natively accept right-stick aiming; only the left stick aims when `R1` is held. Our `RE4_SMART` gesture mode solves this ergonomically without invasive game memory patches, though Leon's original tank-turn speed and stop-to-shoot design are faithfully preserved.
2. **BIOS Requirement:** Because ARMSX2 is a PCSX2-derived accurate emulator, users must supply their own legally dumped PS2 BIOS.
3. **PAL 50 Hz / 60 Hz Selector:** The Europe PAL disc (`SLES-53702`) prompts for 50 Hz vs 60 Hz at boot; selecting 60 Hz gives smoother frame pacing matching NTSC cadence.
4. **Device Storage Headroom:** With only ~12 GB free on the connected Xiaomi, users cannot keep duplicate ISO copies; avoid copying ISOs between directories.
