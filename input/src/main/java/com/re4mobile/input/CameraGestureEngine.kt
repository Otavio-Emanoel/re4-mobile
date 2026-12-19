package com.re4mobile.input

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

enum class CameraMode(val displayName: String, val subtitle: String) {
    RE4_SMART(
        "RE4 Smart Aim + Look",
        "Swipe aims via Left Stick while aiming; turns camera+character smoothly while walking (vertical peeks Right Stick)."
    ),
    PURE_RIGHT_STICK(
        "Original Right Stick",
        "Swipe always maps directly to the PS2 Right Analog Stick (camera nudge only)."
    ),
}

enum class CameraSensitivityPreset(val displayName: String, val multiplier: Float) {
    LOW("Low", 0.60f),
    NORMAL("Normal", 1.00f),
    HIGH("High", 1.55f),
    CUSTOM("Custom", 1.00f),
}

data class CameraGestureConfig(
    val mode: CameraMode = CameraMode.RE4_SMART,
    val swipeTurnWhileWalking: Boolean = true,
    val sensitivityPreset: CameraSensitivityPreset = CameraSensitivityPreset.NORMAL,
    val sensitivity: Float = 1.00f,
    val smoothing: Float = 0.18f,            // 0 = raw immediate, 0.70 = very smooth
    val accelerationEnabled: Boolean = true,
    val antiDeadzone: Float = 0.26f,         // lifts intentional motion above RE4's ~22-25% stick deadzone
    val minHoldMs: Float = 42f,              // guarantees swipe impulse survives >= 1 full 30 FPS RE4 poll
    val invertX: Boolean = false,
    val invertY: Boolean = false,
    val releaseDecayFactor: Float = 0.0f,    // 0 = clean stop after hold window, >0 = gentle inertia
)

/**
 * Dual-stick analog output computed from camera swipe gestures.
 * Values are normalized in [-1f, 1f], where 0f maps to DualShock 2 neutral (127).
 */
data class CameraAxesOutput(
    val leftDeltaX: Float = 0f,
    val leftDeltaY: Float = 0f,
    val rightX: Float = 0f,
    val rightY: Float = 0f,
    val routingLabel: String = "IDLE",
) {
    val isNeutral: Boolean
        get() = leftDeltaX == 0f && leftDeltaY == 0f && rightX == 0f && rightY == 0f
}

/**
 * Diagnostic snapshot matching ARMSX2 PadDualshock2 byte representation (0..255, neutral 127).
 */
data class CameraDebugSnapshot(
    val active: Boolean = false,
    val pointerId: Int = -1,
    val rawDxPx: Float = 0f,
    val rawDyPx: Float = 0f,
    val camX: Float = 0f,
    val camY: Float = 0f,
    val finalLeftX: Float = 0f,
    val finalLeftY: Float = 0f,
    val finalRightX: Float = 0f,
    val finalRightY: Float = 0f,
    val sensitivity: Float = 1.0f,
    val presetName: String = CameraSensitivityPreset.NORMAL.displayName,
    val routingLabel: String = "IDLE",
) {
    val ds2LeftX: Int get() = axisToDs2Byte(finalLeftX)
    val ds2LeftY: Int get() = axisToDs2Byte(finalLeftY)
    val ds2RightX: Int get() = axisToDs2Byte(finalRightX)
    val ds2RightY: Int get() = axisToDs2Byte(finalRightY)

    companion object {
        /** Mirrors PadDualshock2.cpp: value*axisScale*255 merged around 127. */
        fun axisToDs2Byte(value: Float): Int {
            val clamped = value.coerceIn(-1f, 1f)
            if (abs(clamped) < 0.001f) return 127
            val scaled = (abs(clamped) * 1.33f * 255f).coerceIn(0f, 255f).roundToInt()
            return if (clamped > 0f) {
                (127 + (scaled + 1) / 2).coerceIn(0, 255)
            } else {
                (127 - scaled / 2).coerceIn(0, 255)
            }
        }
    }
}

/**
 * Resolution-independent relative displacement integrator for Resident Evil 4 PS2 camera & aiming.
 *
 * Fixes addressed vs v1:
 * - Uses normalized screen displacement (deltaPx / screenShortSidePx) instead of fragile dp velocity.
 * - Accumulates sub-frame displacement so zero movement is lost during continuous swipes.
 * - Never shrinks small movements during acceleration (only boosts fast flicks > 0.55).
 * - Applies anti-deadzone lift above RE4's ~22-25% internal DualShock 2 deadzone.
 * - Holds valid swipe impulses for at least [CameraGestureConfig.minHoldMs] (42 ms > 33.3 ms @ 30 FPS)
 *   so 120 Hz display ticks never wipe the gesture before RE4 polls padman.
 * - Immediately cancels opposite momentum on rapid direction reversals.
 */
class CameraGestureEngine(var config: CameraGestureConfig = CameraGestureConfig()) {

    private var smoothedX = 0f
    private var smoothedY = 0f
    private var rightHoldX = 0f
    private var rightHoldY = 0f
    private var holdRemainingMs = 0f
    private var pendingEndReset = false
    private var lastOutput = CameraAxesOutput()

    val currentOutput: CameraAxesOutput get() = lastOutput
    val isHoldingImpulse: Boolean get() = holdRemainingMs > 0f || !lastOutput.isNeutral

    fun onGestureStart() {
        pendingEndReset = false
    }

    /**
     * Feeds a relative swipe delta normalized by the screen's shorter side:
     * `dxNorm = dxPx / min(width, height)`.
     */
    fun onDragDelta(
        dxNorm: Float,
        dyNorm: Float,
        dtMs: Float,
        isAimingOrKnife: Boolean,
        isLeftStickHeld: Boolean = false,
    ): CameraAxesOutput {
        val rawMag = hypot(dxNorm, dyNorm)
        if (rawMag < MIN_NORM_DELTA) {
            return lastOutput
        }

        pendingEndReset = false
        val safeDt = dtMs.coerceIn(4f, 64f)
        val sens = config.sensitivity.coerceIn(0.30f, 3.00f)

        // Pure Right Stick mode accumulates relative hold offset so RE4's camera peek holds smoothly
        if (config.mode == CameraMode.PURE_RIGHT_STICK) {
            var sx = dxNorm * sens * RIGHT_STICK_HOLD_GAIN
            var sy = dyNorm * sens * RIGHT_STICK_HOLD_GAIN
            if (config.invertX) sx = -sx
            if (config.invertY) sy = -sy
            // Instant reversal snap
            if (sx * rightHoldX < 0f && abs(sx) > 0.04f) rightHoldX = 0f
            if (sy * rightHoldY < 0f && abs(sy) > 0.04f) rightHoldY = 0f
            rightHoldX += sx
            rightHoldY += sy
            val hMag = hypot(rightHoldX, rightHoldY)
            if (hMag > 1f) {
                rightHoldX /= hMag
                rightHoldY /= hMag
            }
            val (lx, ly) = applyAntiDeadzone(rightHoldX, rightHoldY)
            holdRemainingMs = config.minHoldMs
            lastOutput = CameraAxesOutput(rightX = lx, rightY = ly, routingLabel = "R-STICK")
            return lastOutput
        }

        // Convert normalized displacement into frame-rate-normalized analog drive.
        // Blend direct displacement (70%) + velocity (30%) so both slow tiny drags
        // and fast wide flicks feel proportional and responsive.
        val dispDriveX = dxNorm * sens * DISPLACEMENT_GAIN
        val dispDriveY = dyNorm * sens * DISPLACEMENT_GAIN
        val velScale = (16.6667f / safeDt).coerceIn(0.45f, 2.2f)
        var targetX = dispDriveX * (0.70f + 0.30f * velScale)
        var targetY = dispDriveY * (0.70f + 0.30f * velScale)

        if (config.invertX) targetX = -targetX
        if (config.invertY) targetY = -targetY

        // Acceleration boosts ONLY fast flicks (> 0.55) and NEVER attenuates small drags!
        if (config.accelerationEnabled) {
            val speed = hypot(targetX, targetY)
            if (speed > 0.55f) {
                val boost = (1f + (speed - 0.55f) * 0.45f).coerceAtMost(1.75f)
                targetX *= boost
                targetY *= boost
            }
        }

        // Clamp target magnitude to unit circle while preserving direction
        val tMag = hypot(targetX, targetY)
        if (tMag > 1f) {
            targetX /= tMag
            targetY /= tMag
        }

        // Instant momentum clear on rapid direction reversal
        if (targetX * smoothedX < 0f) smoothedX = 0f
        if (targetY * smoothedY < 0f) smoothedY = 0f

        // Responsive EMA smoothing (default 0.18 -> alpha 0.82)
        val alpha = (1f - config.smoothing.coerceIn(0f, 0.70f)).coerceIn(0.30f, 1f)
        smoothedX += (targetX - smoothedX) * alpha
        smoothedY += (targetY - smoothedY) * alpha

        val (outX, outY) = applyAntiDeadzone(smoothedX, smoothedY)
        holdRemainingMs = config.minHoldMs

        lastOutput = if (isAimingOrKnife) {
            // Aim / Knife: full 2D horizontal + vertical aiming on Left Stick
            rightHoldX = 0f
            rightHoldY = 0f
            CameraAxesOutput(
                leftDeltaX = outX,
                leftDeltaY = outY,
                routingLabel = if (isLeftStickHeld) "AIM+MOVE" else "AIM (L-STICK)",
            )
        } else if (config.swipeTurnWhileWalking) {
            // Walking: horizontal swipe turns Leon + camera via Left Stick X; vertical peeks Right Stick Y
            var vy = dyNorm * sens * RIGHT_STICK_HOLD_GAIN
            if (config.invertY) vy = -vy
            rightHoldY = (rightHoldY + vy).coerceIn(-1f, 1f)
            val ryOut = if (abs(rightHoldY) > 0.02f) {
                val sign = if (rightHoldY > 0f) 1f else -1f
                sign * (config.antiDeadzone + (1f - config.antiDeadzone) * abs(rightHoldY)).coerceAtMost(1f)
            } else 0f
            CameraAxesOutput(
                leftDeltaX = outX,
                leftDeltaY = 0f,
                rightX = 0f,
                rightY = ryOut,
                routingLabel = if (isLeftStickHeld) "WALK+TURN" else "TURN+PEEK",
            )
        } else {
            // Optional pure right-stick peek while walking
            var sx = dxNorm * sens * RIGHT_STICK_HOLD_GAIN
            var sy = dyNorm * sens * RIGHT_STICK_HOLD_GAIN
            if (config.invertX) sx = -sx
            if (config.invertY) sy = -sy
            rightHoldX = (rightHoldX + sx).coerceIn(-1f, 1f)
            rightHoldY = (rightHoldY + sy).coerceIn(-1f, 1f)
            val (rxOut, ryOut) = applyAntiDeadzone(rightHoldX, rightHoldY)
            CameraAxesOutput(
                rightX = rxOut,
                rightY = ryOut,
                routingLabel = "R-PEEK",
            )
        }
        return lastOutput
    }

    /**
     * Advances internal hold/decay timers using actual elapsed milliseconds.
     * Guarantees every swipe impulse stays alive for >= [CameraGestureConfig.minHoldMs]
     * so 30 FPS RE4 always samples it, then cleanly returns to neutral (0.0f / DS2 127).
     */
    fun onFrameTick(dtMs: Float, fingerDown: Boolean): CameraAxesOutput {
        val dt = dtMs.coerceIn(0f, 100f)
        if (holdRemainingMs > 0f) {
            holdRemainingMs = (holdRemainingMs - dt).coerceAtLeast(0f)
            return lastOutput
        }

        if (pendingEndReset || !fingerDown) {
            val decay = config.releaseDecayFactor.coerceIn(0f, 0.85f)
            if (decay <= 0.001f || config.mode == CameraMode.PURE_RIGHT_STICK) {
                return reset()
            }
            smoothedX *= decay
            smoothedY *= decay
            rightHoldX = 0f
            rightHoldY = 0f
            if (abs(smoothedX) < 0.04f && abs(smoothedY) < 0.04f) {
                return reset()
            }
            lastOutput = lastOutput.copy(
                leftDeltaX = if (lastOutput.leftDeltaX != 0f) smoothedX.coerceIn(-1f, 1f) else 0f,
                leftDeltaY = if (lastOutput.leftDeltaY != 0f) smoothedY.coerceIn(-1f, 1f) else 0f,
                rightX = 0f,
                rightY = 0f,
            )
            return lastOutput
        }

        // Finger is still down and stationary: drop velocity impulse while keeping right-stick peek held
        smoothedX = 0f
        smoothedY = 0f
        if (config.mode == CameraMode.PURE_RIGHT_STICK || (!config.swipeTurnWhileWalking && !lastOutput.isNeutral)) {
            return lastOutput
        }
        if (abs(rightHoldY) > 0.02f) {
            lastOutput = lastOutput.copy(leftDeltaX = 0f, leftDeltaY = 0f, rightX = 0f)
            return lastOutput
        }
        return reset()
    }

    /**
     * Marks finger release. If an impulse is still inside its poll-safe hold window,
     * lets it finish that single window before resetting cleanly to neutral (127)
     * so rapid flicks are never swallowed by RE4's 30 Hz poll.
     */
    fun onGestureEnd(): CameraAxesOutput {
        if (holdRemainingMs > 0f && !lastOutput.isNeutral) {
            pendingEndReset = true
            return lastOutput
        }
        return reset()
    }

    fun reset(): CameraAxesOutput {
        smoothedX = 0f
        smoothedY = 0f
        rightHoldX = 0f
        rightHoldY = 0f
        holdRemainingMs = 0f
        pendingEndReset = false
        lastOutput = CameraAxesOutput()
        return lastOutput
    }

    private fun applyAntiDeadzone(x: Float, y: Float): Pair<Float, Float> {
        val mag = hypot(x, y)
        if (mag < 0.01f) return 0f to 0f
        val dz = config.antiDeadzone.coerceIn(0f, 0.45f)
        val lifted = (dz + (1f - dz) * mag.coerceIn(0f, 1f)).coerceAtMost(1f)
        val scale = lifted / mag
        return (x * scale).coerceIn(-1f, 1f) to (y * scale).coerceIn(-1f, 1f)
    }

    companion object {
        // Tuned so ~1.5% short-side swipe clears RE4 deadzone (~0.35-0.45),
        // ~6% reaches strong turn (~0.70-0.85), and ~12%+ saturates at 1.00.
        private const val DISPLACEMENT_GAIN = 14.0f
        private const val RIGHT_STICK_HOLD_GAIN = 3.8f
        private const val MIN_NORM_DELTA = 0.00045f
    }
}
