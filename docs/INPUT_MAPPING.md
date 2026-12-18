# Input Mapping & Touchscreen Camera Architecture — RE4 PAL (`SLES-53702`)

## 1. Original Resident Evil 4 (PS2 Europe PAL) Control Schemes

In the original 2005 PlayStation 2 release of *Resident Evil 4* (`SLES-53702` / `SLUS-21134`):
- **Left Analog Stick** handles **movement** (tank controls: Up/Down walk forward/back, Left/Right turn) **AND aiming** while a weapon is readied.
- **Right Analog Stick** only nudges/pans the third-person camera slightly when NOT aiming (it snaps back when moving); it does **not** aim weapons natively in any control type.
- **Types A, B, and C** remap the face and shoulder buttons:

| Action | Type A (Default) | Type B | Type C |
| --- | --- | --- | --- |
| Move / Aim | Left Stick | Left Stick | Left Stick |
| Camera Look (Nudge) | Right Stick | Right Stick | Right Stick |
| Ready Weapon (Aim) | `R1` | `L1` | `R1` |
| Ready Knife | `L1` | `R1` | `L1` |
| Fire / Action / Confirm | `X` (`CROSS`) | `R1` / `X` (action) | `Square` (fire) / `X` (action) |
| Run / Reload / Cancel | `Square` | `Square` | `X` / `Square` |
| Order Ashley / Cancel | `Circle` | `Circle` | `Circle` |
| Map | `Triangle` | `Triangle` | `Triangle` |
| Status / Inventory | `Start` | `Start` | `Start` |
| Options / Pause Menu | `Select` | `Select` | `Select` |
| Command / Quick Action | `R2` / `L2` | `R2` / `L2` | `R2` / `L2` |

## 2. ARMSX2 DualShock 2 Keycodes (`applyPadButton`)

Matches `platforms/android/app/src/main/cpp/native-lib.cpp` in ARMSX2 `3.0.4`:

| DualShock 2 Input | Keycode | Range Convention |
| --- | --- | --- |
| `PAD_UP` | `19` | `0` = full press (`1.0f`) |
| `PAD_DOWN` | `20` | `0` = full press |
| `PAD_LEFT` | `21` | `0` = full press |
| `PAD_RIGHT` | `22` | `0` = full press |
| `PAD_CROSS` (`X`) | `96` | `0` = full press |
| `PAD_CIRCLE` (`O`) | `97` | `0` = full press |
| `PAD_SQUARE` (`□`) | `99` | `0` = full press |
| `PAD_TRIANGLE` (`△`) | `100` | `0` = full press |
| `PAD_L1` | `102` | `0` = full press |
| `PAD_R1` | `103` | `0` = full press |
| `PAD_L2` | `104` | `0` = full press |
| `PAD_R2` | `105` | `0` = full press |
| `PAD_L3` | `106` | `0` = full press |
| `PAD_R3` | `107` | `0` = full press |
| `PAD_START` | `108` | `0` = full press |
| `PAD_SELECT` | `109` | `0` = full press |
| `PAD_L_UP` | `110` | `1..32767` analog magnitude |
| `PAD_L_RIGHT` | `111` | `1..32767` analog magnitude |
| `PAD_L_DOWN` | `112` | `1..32767` analog magnitude |
| `PAD_L_LEFT` | `113` | `1..32767` analog magnitude |
| `PAD_R_UP` | `120` | `1..32767` analog magnitude |
| `PAD_R_RIGHT` | `121` | `1..32767` analog magnitude |
| `PAD_R_DOWN` | `122` | `1..32767` analog magnitude |
| `PAD_R_LEFT` | `123` | `1..32767` analog magnitude |
| `PAD_ANALOG` | `200` | `0` = toggle |

## 3. Swipe-Based Camera & Aiming Design (No Right Joystick)

Instead of a static right virtual stick, the right half of the screen acts as a **Camera Gesture Zone** driven by `CameraGestureEngine`:

1. **`RE4_SMART` Mode (Default):**
   - **While Aim (`R1`) or Knife (`L1`) is active** (and left movement stick is idle): swiping anywhere in the gesture zone smoothly drives **`L_UP` / `L_DOWN` / `L_LEFT` / `L_RIGHT`**, giving natural touchscreen aiming without modifying the game ELF.
   - **While walking (not aiming):** swiping drives **`R_UP` / `R_DOWN` / `R_LEFT` / `R_RIGHT`** (authentic RE4 camera look). With **Swipe-to-Turn** enabled (and left stick idle), horizontal drags can also gently steer Leon (`L_LEFT`/`L_RIGHT`).
   - **Drag-on-Aim:** Pressing `R1` (Aim) and dragging that same finger past touch slop seamlessly aims while keeping `R1` held — enabling one-thumb aim-and-track while firing `X` with another finger.
2. **`PURE_RIGHT_STICK` Mode:**
   - Always routes gesture deltas to `R_UP` / `R_DOWN` / `R_LEFT` / `R_RIGHT` for strict original controller parity.
3. **Signal Processing:**
   - Pixel deltas normalized by screen density (`dp`).
   - Optional speed-based acceleration curve.
   - Exponential moving average (EMA) smoothing (`alpha`) to avoid jagged stepping on 120 Hz touch panels.
   - Clean decay to zero when the finger stops or lifts (`ACTION_UP` / `ACTION_POINTER_UP`).
   - Independent `invertX` and `invertY` options.

## 4. Multitouch Isolation Guarantees

`MultiTouchPointerTracker` maintains a per-`pointerId` ownership table:
- `LEFT_STICK`: owns left-zone movement pointer (floating or fixed origin).
- `CAMERA_GESTURE`: owns camera swipe pointer.
- `BUTTON(id)`: owns button press pointer (optionally feeding camera deltas if `dragOnAim` is enabled for `AIM`).

Releasing or canceling any single pointer **never** resets or cancels other active pointers. Simultaneous combinations supported:
- Move (left thumb) + Sprint (`Square`) + Camera Look (right thumb)
- Aim (`R1` toggle or hold) + Drag-Aim (right thumb) + Fire (`X`)
- Knife (`L1`) + Turn/Move (left thumb) + Camera/Slash (`X`)

## 5. Layout Presets & Editing

Built-in editable presets persisted via JSON (`ControlLayoutStore`):
- **RE4 Tactical** (default): Right-side arc centered around Aim (`R1` toggle-friendly), Fire/Action (`X`), Run/Reload (`Square`), Knife (`L1`), with generous clear right-side swipe zone.
- **Compact**: Tighter corner clustering for maximum visibility on the 20:9 screen.
- **Classic DualShock**: Traditional PS2 diamond layout with gesture camera replacing the right stick.

Users can drag buttons, resize them, adjust opacity, switch Type A/B/C remaps, and reset defaults inside the live **Controller Editor**.
