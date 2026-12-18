# Device Analysis — Xiaomi Redmi Note 13 Pro 5G (`garnet`)

All values below were collected directly from the connected device via ADB (`17d7ae0f`) on `2026-12-18`.

## Hardware & OS Profile

| Property | Measured Value |
| --- | --- |
| Manufacturer / Brand | Xiaomi / Redmi |
| Marketing Name | Redmi Note 13 Pro 5G |
| Model / Device / Product | `2312DRA50G` / `garnet` / `garnet_global` |
| Android Version / SDK | Android `16` (API `36`) |
| SoC / Platform | Qualcomm Snapdragon 7s Gen 2 (`ro.soc.model = SM7435`, `ro.board.platform = parrot`) |
| CPU Topology | Octa-core ARM64 (`arm64-v8a`, ABIs: `arm64-v8a,armeabi-v7a,armeabi`) |
| Little Cores (0–3) | 4× ARM Cortex-A55 (`CPU part 0xd05`) |
| Big Cores (4–7) | 4× ARM Cortex-A78 (`CPU part 0xd41`) |
| ARM ISA Extensions | `fp asimd evtstrm aes pmull sha1 sha2 crc32 atomics fphp asimdhp cpuid asimdrdm lrcpc dcpop asimddp` (**ARMv8.2-A + FP16 + DotProd + LSE atomics**) |
| GPU / Driver | Qualcomm Adreno 710 (`Adreno710v1`), OpenGL ES 3.2 `V@0615.99 (Date:07/25/25)`, EGL 1.5 |
| Vulkan Support | Vulkan **1.3** (`version=4198400`, `level=1`, `vulkan.compute`, `vulkan.deqp.level=132449025`) |
| OpenGL ES Features | `opengles.aep`, `GLES 3.2` (`ro.opengles.version=196610`), `QCOM_tiled_rendering`, `EXT_shader_framebuffer_fetch`, `KHR_texture_compression_astc_hdr` |
| Audio Features | `android.hardware.audio.low_latency`, `android.hardware.audio.pro` |
| Touchscreen Features | `multitouch`, `multitouch.distinct`, **`multitouch.jazzhand`** (5+ independent pointers) |
| Display | `1220 × 2712` px (20:9 aspect ratio), `480` dpi (`~445.86` actual ppi), **`120.00 Hz`** VSync, display cutout present |
| Physical RAM | `7,476,696 kB` (~7.13 GiB usable; ~2.37 GB available at idle) |
| Internal Storage | `/storage/emulated/0`: **224 GB total, 212 GB used, 12 GB free (95% used)** |
| Thermal Baseline | `ThermalHAL 2.0` connected, `Thermal Status: 0`, idle `cpuss-0`: `37.8 °C`, battery: `34.6 °C` |

## Engineering Implications

1. **Native Compiler Target:** Because all 8 cores advertise `atomics`, `fphp`, `asimdhp`, and `asimddp`, compiling ARMSX2 `libemucore.so` with `-march=armv8.2-a+fp16+dotprod` is safe and unlocks LSE atomics, FP16, and DotProd instructions natively.
2. **Graphics Backend (Vulkan First):** Adreno 710 ships a modern Vulkan 1.3 driver (`vulkan.level=1`) with compute support and `adrenotools` compatibility. Vulkan is selected as the default backend for lower CPU driver overhead and better shader caching than GLES 3.2. OpenGL ES 3.2 remains exposed as a fallback.
3. **Resolution Scaling Budget:** Native PS2 resolution (PAL `640×512`) is light for Adreno 710; `1.5x` or `2x` internal resolution targets sharp mobile visuals without thermal throttling. Higher (`3x`) is exposed as optional, not default.
4. **CPU Scheduling & ADPF:** With 4× Cortex-A78 performance cores (assigned by MIUI/HyperOS animator scheduler to cores `4-7`), enabling Android Dynamic Performance Framework (`ADPF / PerformanceHintManager`, API 33+) helps keep EE/GS threads on big cores and prevents DVFS downclocking dips.
5. **Display Aspect & Safe Areas:** The 20:9 panel with front camera punch-hole cutout and gesture nav bar requires edge-to-edge sticky immersive mode plus `WindowInsets` cutout-aware anchoring so touch buttons never clip. The 120 Hz panel divides evenly into PAL 50 Hz / 60 Hz frame pacing (`setDisplayRefreshRate(120f)` or `60f`).
6. **Low-Latency Audio:** `audio.low_latency` + `audio.pro` pairs directly with ARMSX2's **Oboe** audio backend.
7. **Critical Storage Constraint (12 GB Free):** The Resident Evil 4 PAL ISO is **4.56 GB**. The app and deployment script must **never duplicate** the ISO inside app storage or `/sdcard/`. Store exactly one copy at `/sdcard/Android/data/com.re4mobile.app/files/games/Resident_Evil_4_PAL.iso`, and verify free space before copying.
8. **Memory Management:** With ~2.37 GB free RAM at idle (and HyperOS `miui_scout` active), avoid heavy in-memory caching on the Compose UI side and keep `TouchOverlayView` as a zero-allocation custom `View`.
9. **Multitouch Confidence:** `multitouch.jazzhand` confirms hardware support for 5+ simultaneous independent pointers—ideal for left stick + aim (`R1`) + fire (`X`) + knife (`L1`) + camera swipe at the same time.

## Verified Game & BIOS Files (Host, Read-Only Source)

- Source directory: `/mnt/f6eb6e27-b381-459c-9cd6-48ddf76651d3/Jogos de Emulador/ps2/PS2/Resident Evil 4 (Europe) (EnFrDeEsIt)`
  - `Resident Evil 4 (Europe) (En,Fr,De,Es,It).iso` — `4,564,025,344` bytes (plain 2048-byte ISO 9660 + UDF, **complete dump**, 2,228,528 blocks), `BOOT2=cdrom0:\SLES_537.02;1`, Serial **`SLES-53702`**, Region **Europe (PAL)**, Version `1.01`, Boot ELF `/SLES_537.02` (`3,097,532` bytes), root entries: `SYSTEM.CNF`, `SLES_537.02`, `IOPRP.IMG`, `MODULES.DAT`, `/DATA/`.
  - `ps2-0200e-20040614-100914.zip` — `2,639,117` bytes, contains `ps2-0200e-20040614-100914.bin` (`4,194,304` bytes, Europe PAL v2.00 PS2 BIOS).
- Source files are **never modified, overwritten, committed, or bundled into the APK**.
