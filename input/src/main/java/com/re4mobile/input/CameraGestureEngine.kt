package com.re4mobile.input

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.pow

enum class CameraMode(val displayName: String, val subtitle: String) {
    RE4_SMART(
        "RE4 Smart Aim + Look",
        "Swipe aims via Left Stick while holding/toggling Aim or Knife; pans Right Stick while walking."
    ),
    PURE_RIGHT_STICK(
        "Original Right Stick",
        "Swipe always maps directly to the PS2 Right Analog Stick (camera nudge only)."
    ),
}

data class CameraGestureConfig(
    val mode: CameraMode = CameraMode.RE4_SMART,
    val swipeTurnWhileWalking: Boolean = false,
    val sensitivity: Float = 1.25f,
    val smoothing: Float = 0.35f,          // 0 = raw immediate, 0.85 = very smooth
    val accelerationEnabled: Boolean = true,
    val invertX: Boolean = false,
    val invertY: Boolean = false,
    val pixelsPerFullDeflection: Float = 26f, // dp per full stick velocity unit
    val releaseDecayFactor: Float = 0.0f,  // 0 = instant stop on lift, higher = gentle inertia
)

enum class CameraTargetStick {
    NONE,
    LEFT_AIM,
    RIGHT_LOOK,
}

data class CameraOutput(
    val target: CameraTargetStick,
    val axes: AnalogAxes,
)

/**
 * Pure Kotlin gesture-to-analog engine.
 * Converts swipe deltas (in dp) and frame delta times into smooth DualShock 2 analog
 * stick deflection with optional speed acceleration, EMA smoothing, and RE4-aware routing.
 */
class CameraGestureEngine(var config: CameraGestureConfig = CameraGestureConfig()) {

    private var smoothedX = 0f
    private var smoothedY = 0f
    private var currentTarget = CameraTargetStick.NONE
    private var msSinceLastDelta = 0f

    fun onGestureStart() {
        msSinceLastDelta = 0f
    }

    fun onDragDelta(
        dxDp: Float,
        dyDp: Float,
        dtMs: Float,
        isAimingOrKnife: Boolean,
        isLeftStickHeld: Boolean,
    ): CameraOutput {
        val safeDt = dtMs.coerceIn(1f, 64f)
        msSinceLastDelta = 0f

        val baseScale = config.sensitivity.coerceIn(0.2f, 3.0f) / config.pixelsPerFullDeflection.coerceAtLeast(4f)
        var rawVx = (dxDp * baseScale) * (16.6667f / safeDt)
        var rawVy = (dyDp * baseScale) * (16.6667f / safeDt)

        if (config.accelerationEnabled) {
            val speed = hypot(rawVx, rawVy)
            if (speed > 0.01f) {
                val accelFactor = speed.pow(0.22f).coerceIn(0.75f, 1.85f)
                rawVx *= accelFactor
                rawVy *= accelFactor
            }
        }

        if (config.invertX) rawVx = -rawVx
        if (config.invertY) rawVy = -rawVy

        val mag = hypot(rawVx, rawVy)
        if (mag > 1f) {
            rawVx /= mag
            rawVy /= mag
        }

        // Exponential moving average smoothing (higher smoothing = lower alpha)
        val alpha = (1f - config.smoothing.coerceIn(0f, 0.85f)).coerceIn(0.15f, 1f)
        smoothedX += (rawVx - smoothedX) * alpha
        smoothedY += (rawVy - smoothedY) * alpha

        val target = resolveTarget(isAimingOrKnife, isLeftStickHeld)
        currentTarget = target

        val outAxes = when {
            target == CameraTargetStick.NONE -> AnalogAxes()
            target == CameraTargetStick.LEFT_AIM && !isAimingOrKnife && config.swipeTurnWhileWalking ->
                AnalogAxes(x = smoothedX.coerceIn(-1f, 1f), y = 0f)
            else -> AnalogAxes(
                x = smoothedX.coerceIn(-1f, 1f),
                y = smoothedY.coerceIn(-1f, 1f),
            )
        }
        return CameraOutput(target, outAxes)
    }

    /**
     * Call each display frame when the finger is stationary or after lift so the virtual
     * analog stick recenters cleanly instead of staying stuck at the last swipe vector.
     */
    fun onTickIdle(dtMs: Float): CameraOutput {
        msSinceLastDelta += dtMs.coerceAtLeast(0f)
        if (msSinceLastDelta < 14f && (abs(smoothedX) > 0.01f || abs(smoothedY) > 0.01f)) {
            return CameraOutput(currentTarget, AnalogAxes(smoothedX, smoothedY))
        }
        val decay = config.releaseDecayFactor.coerceIn(0f, 0.9f)
        if (decay <= 0.001f) {
            return reset()
        }
        smoothedX *= decay
        smoothedY *= decay
        if (abs(smoothedX) < 0.02f && abs(smoothedY) < 0.02f) {
            return reset()
        }
        return CameraOutput(currentTarget, AnalogAxes(smoothedX, smoothedY))
    }

    fun onGestureEnd(): CameraOutput {
        val decay = config.releaseDecayFactor.coerceIn(0f, 0.9f)
        if (decay <= 0.001f) {
            return reset()
        }
        smoothedX *= decay
        smoothedY *= decay
        return CameraOutput(currentTarget, AnalogAxes(smoothedX, smoothedY))
    }

    fun reset(): CameraOutput {
        val prev = currentTarget
        smoothedX = 0f
        smoothedY = 0f
        currentTarget = CameraTargetStick.NONE
        msSinceLastDelta = 0f
        return CameraOutput(prev, AnalogAxes())
    }

    private fun resolveTarget(isAimingOrKnife: Boolean, isLeftStickHeld: Boolean): CameraTargetStick {
        return when (config.mode) {
            CameraMode.PURE_RIGHT_STICK -> CameraTargetStick.RIGHT_LOOK
            CameraMode.RE4_SMART -> {
                if (isAimingOrKnife && !isLeftStickHeld) {
                    CameraTargetStick.LEFT_AIM
                } else if (!isAimingOrKnife && config.swipeTurnWhileWalking && !isLeftStickHeld) {
                    CameraTargetStick.LEFT_AIM
                } else {
                    CameraTargetStick.RIGHT_LOOK
                }
            }
        }
    }
}
