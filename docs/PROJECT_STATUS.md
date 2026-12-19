# Project Status — Resident Evil 4 Android

Last updated: `2026-12-18`

## Phase Progress

- [x] **Phase A — Hardware & Game File Reconnaissance** ([DEVICE_ANALYSIS.md](DEVICE_ANALYSIS.md))
- [x] **Phase B — Engine Research & Architecture Selection** ([TECHNICAL_ARCHITECTURE.md](TECHNICAL_ARCHITECTURE.md), [INPUT_MAPPING.md](INPUT_MAPPING.md))
- [x] **Phase C — Build ARMSX2 3.0.4 Native Core (`libemucore.so`)** (`1891/1891` clean ARMv8.2-A+FP16+DotProd build, stripped to `30 MB` + 4 adrenotools hooks)
- [x] **Phase D — Modular Android Project & JNI Bridge** (`:app`, `:ui`, `:input`, `:emulator` + SDL3 Java bridge + exact `AspectRatioOption` & `createMemoryCard` signatures)
- [x] **Phase E — Real Device Deployment & RE4 Boot Verification** (Milestones 1–8 verified on Xiaomi Redmi Note 13 Pro 5G)
- [x] **Phase F — UI, Settings, Save Manager & Live Controller Editor**
- [x] **Phase G — Automated Tests & Sustained Performance Profiling** ([PERFORMANCE_REPORT.md](PERFORMANCE_REPORT.md))
- [x] **Phase H — Final Release APK (`16 MB`, R8-minified) & Documentation Delivery** ([BUILD_AND_INSTALL.md](BUILD_AND_INSTALL.md))

## Milestones (Real-Device Evidence on Xiaomi `2312DRA50G` / `garnet`)

| # | Milestone | Status | Verified Evidence |
| --- | --- | --- | --- |
| 1 | Application boot | **PASS** | Home screen rendered cleanly (`logs/screenshots/01_home_ready.png`); Release APK cold-launches in `755 ms` |
| 2 | Engine initialization (`libemucore.so`) | **PASS** | `logcat`: `PCSX2_LOAD emucore OK`, `ARMSX2 initialized`; zero R8/JNI errors in Release |
| 3 | Resident Evil 4 game boot (visible UI) | **PASS** | `SLES-53702` (`CRC 6BA2F6B9`) booted on Vulkan `1.5×`, cached `415 KB` pipelines; Language select (`02_game_boot.png`), 60 Hz prompt (`03_after_lang2.png`), Title Screen (`03e_title.png`, `59.8 FPS`) |
| 4 | Playable gameplay session | **PASS** | Opening FMV played (`04b_now.png`) and skipped into village forest with Leon, handgun & HUD (`04d_skip.png`); Release 16:9 gameplay verified (`08_release_16_9.png`) |
| 5 | Touchscreen movement & action buttons | **PASS** | Language select, 60 Hz select, MC system data creation, Title→New Game→skip FMV, Left Joystick & `AIM`/`FIRE`/`START`/`SELECT` verified live |
| 6 | Gesture-based camera (no right joystick) | **PASS** | `06a_aim_on.png` → `06b_mid_swipe.png` → `06c_after_swipe.png`: toggling `R1 AIM` raises handgun + red laser; right-side finger swipe rotates Leon & camera ~90° to tree path & crow, holding position after lift |
| 7 | Simultaneous multitouch interactions | **PASS** | Hardware `multitouch.jazzhand` verified + pure-Kotlin `MultiTouchPointerTracker` + end-to-end 3-finger aim/fire/swipe JVM unit test passing (no pointer cancellation) |
| 8 | Persistent save system (memcard + states) | **PASS** | `Mcd001.ps2` & `Mcd002.ps2` (`8.2 MB` each) created & detected; RE4 system data prompt answered Yes; Save Slot 1 wrote `SLES-53702 (6BA2F6B9).01.p2s` (`13 MB`); Load Slot 1 restored exact village frame (`07c_restored.png`, `08_release_16_9.png`) |
| 9 | Sustained gameplay performance & thermals | **PASS** | 9+ min / `27,649+` frames on Vulkan `1.5×` + ADPF: **`59.6–59.9 FPS`**, `EE 45–51%`, `GS 52–62%`, `VU 35–40%`, `GPU 70–82%`, `530 MB PSS`, battery `38.8→38.8°C`, CPU `55.2→51.8°C` |

## Acceptance Criteria Checklist

1. [x] Functional Android APK exists (`releases/re4-mobile-arm64.apk`, `16 MB`, R8-minified)
2. [x] APK installs on connected Xiaomi (`adb install -r` → `Success`, `versionCode=1`, `versionName=1.0.0`)
3. [x] PS2 engine initializes (`ARMSX2 v3.0.4` ARM64 JIT)
4. [x] Original *Resident Evil 4* (`SLES-53702`) boots cleanly
5. [x] Actual playable gameplay verified in village forest
6. [x] Character movement & action buttons work
7. [x] Action buttons mapped authentically (Type A/B/C presets + editor remapping)
8. [x] Camera movement & aiming work via touchscreen swipe gestures (no right joystick)
9. [x] Multitouch architecture implemented & unit-tested with independent pointer tracking (`multitouch.jazzhand` hardware confirmed)
10. [x] Audio pipeline active (Oboe low-latency audio enabled, user adjusted volume during FMV playback)
11. [x] Save functionality works (`.ps2` memory cards + `.p2s` save states & autosave)
12. [x] Performance measured on real hardware ([PERFORMANCE_REPORT.md](PERFORMANCE_REPORT.md))
13. [x] Known limitations documented honestly ([TECHNICAL_ARCHITECTURE.md](TECHNICAL_ARCHITECTURE.md), [PERFORMANCE_REPORT.md](PERFORMANCE_REPORT.md))

## Remaining Optional Notes / Honest Limitations
- Separate comparative benchmark runs for `OpenGL ES 1.5×` and `Vulkan 2.0×` were **not** executed (`not-run`); `Vulkan 1.5×` was kept as default based on measured `70–82%` GPU load at locked `59.9 FPS`.
- Simultaneous physical 3-finger touch feel during live combat has not been automated over ADB (ADB `input swipe` is single-pointer); multitouch isolation is verified by hardware capability + automated JVM unit tests and is ready for hands-on testing.
- Original PS2 RE4 requires holding/toggling `R1` to aim with the left stick; our `RE4_SMART` gesture mode maps swipes cleanly without invasive game memory patches.
