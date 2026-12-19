# Performance Report — Resident Evil 4 Android (`SLES-53702`)

**Device:** Xiaomi Redmi Note 13 Pro 5G (`2312DRA50G` / `garnet`)  
**SoC / GPU:** Qualcomm Snapdragon 7s Gen 2 (`SM7435`) · Adreno 710 (Vulkan 1.3 / GLES 3.2)  
**OS:** Android 16 (API 36), 120 Hz display (`1220×2712`)  
**Build:** Release APK (`app-release.apk` / `releases/re4-mobile-arm64.apk`, R8-minified, `16 MB`)  
**Core:** ARMSX2 v3.0.4 (`libemucore.so`, `-O3 -march=armv8.2-a+fp16+dotprod`, ADPF ON, Oboe audio)

## 1. Real-Device Measured Performance (Vulkan 1.5×, NTSC 60 Hz Mode)

All values below come directly from ARMSX2 `PerfLog` (`emulog.txt`), the in-game HUD, `dumpsys meminfo`, and `scripts/profile_device.sh` during live Resident Evil 4 gameplay (over 9 minutes, 27,649+ frames rendered).

| Scenario | FPS | Emulation Speed | EE % | GS % | VU % | GPU % |
| --- | --- | --- | --- | --- | --- | --- |
| Language Select (PAL 50 Hz) | `50.0` | `100%` | `20%` | `7%` | `1%` | `11%` |
| Video Mode Selector (60 Hz) | `59.9` | `100%` | `24%` | `7%` | `1%` | `9%` |
| Title Screen (NTSC 60 Hz) | `59.8` | `100%` | `15%` | `7%` | `1%` | `9%` |
| Opening Umbrella FMV | `59.8–60.4` | `100–101%` | `51–56%` | `11%` | `—` | `11%` |
| Village Forest Gameplay (Release 16:9, Slot 1) | `59.9` | `100%` | `49%` | `52%` | `—` | `70%` |
| Village Forest Sustained (`PerfLog` frames `22,227–27,649`) | **`58.7–59.9`** | **`~100%`** | **`45–51%`** | **`50–62%`** | **`35–40%`** | **`71–82%`** |

### App Startup & Binary Size
| Metric | Debug APK | Release APK (R8) |
| --- | --- | --- |
| APK Size | `69 MB` | **`16 MB`** |
| Cold Launch Time (`am start -W`) | `1,589 ms` | **`755 ms`** |

### Thread Placement & Scheduling (Verified from `emulog.txt`)
```text
Placement: EE 0xf0 GS 0xf0 GSBack - VU1 0xf0 IOP - helpers 0xf;
IOP thread off, GS split off, VU1 thread on; cpuset 0xff
```
- **EE, GS, and VU1** automatically pinned to the 4× **Cortex-A78** performance cores (`0xf0`).
- **Helper threads** assigned to the 4× **Cortex-A55** efficiency cores (`0x0f`).
- **Vulkan Pipeline Cache:** `415 KB` cached under `cache/` + `gs_packs/SLES-53702_6BA2F6B9/`.

### Memory Footprint (`dumpsys meminfo com.re4mobile.app`)
- **Total PSS:** `530,495 kB` (**~518 MiB**)
- **Total RSS:** `577,568 kB` (**~564 MiB**)
- **Native Heap PSS:** `101,898 kB` | **EGL mtrack:** `123,192 kB` | **Gfx dev:** `75,924 kB`

### Thermal Stability (45s Sustained Window After ~9 min Gameplay)
| Sensor | Start | End | Delta |
| --- | --- | --- | --- |
| Battery | `38.8 °C` | `38.8 °C` | `0.0 °C` |
| `cpuss-0` | `55.2 °C` | `51.8 °C` | `-3.4 °C` |
| `cpuss-1` | `54.8 °C` | `52.1 °C` | `-2.7 °C` |
| `cpu-1-4` | `52.5 °C` | `48.7 °C` | `-3.8 °C` |
| `gpuss-0` | `49.7 °C` | `48.7 °C` | `-1.0 °C` |
| `gpuss-1` | `51.4 °C` | `50.1 °C` | `-1.3 °C` |

No thermal throttling occurred during sustained village forest gameplay.

## 2. Default Preset Decision

**Recommended & Configured Default:** `Vulkan` · **`1.5x` internal resolution** · **`16:9 Widescreen`** · `ADPF ON` · `Oboe low-latency audio` · `Frame Limit ON`

**Why `1.5x` instead of `2.0x` as default:** During active 3D village forest rendering at `1.5x`, Adreno 710 GPU load already sits at **70–82%** with locked **59.9 FPS**. That leaves comfortable headroom for denser scenes (village ambush, fire effects, rain/Del Lago) without dipping below 60 FPS. Higher scales (`2.0x`, `2.5x`, `3.0x`) and `OpenGL ES 3.2` remain selectable in **Settings**.

*(Note: Separate sustained benchmark runs for `OpenGL ES 1.5x` and `Vulkan 2.0x` were not recorded in this session; they are marked as not-run rather than estimated.)*
