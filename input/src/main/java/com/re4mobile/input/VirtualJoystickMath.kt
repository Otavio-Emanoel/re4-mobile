package com.re4mobile.input

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

data class AnalogAxes(val x: Float = 0f, val y: Float = 0f) {
    val magnitude: Float get() = hypot(x, y)
    val isNeutral: Boolean get() = x == 0f && y == 0f
}

/**
 * Converts touch offsets from a joystick origin into normalized DualShock 2 analog
 * axes with radial deadzone, response curve, and optional 8-direction snapping.
 */
object VirtualJoystickMath {

    fun computeAxes(
        dx: Float,
        dy: Float,
        radius: Float,
        deadzone: Float = 0.14f,
        sensitivity: Float = 1.0f,
        snapEightWay: Boolean = false,
    ): AnalogAxes {
        if (radius <= 0f) return AnalogAxes()
        val rawMag = hypot(dx, dy) / radius
        val clampedDeadzone = deadzone.coerceIn(0f, 0.75f)
        if (rawMag <= clampedDeadzone) return AnalogAxes()

        val scaled = ((rawMag - clampedDeadzone) / (1f - clampedDeadzone)) * sensitivity.coerceIn(0.2f, 2.5f)
        val normMag = min(1f, scaled)
        var angle = atan2(dy.toDouble(), dx.toDouble())
        if (snapEightWay) {
            val sector = (PI / 4.0)
            angle = Math.round(angle / sector) * sector
        }
        return AnalogAxes(
            x = (cos(angle) * normMag).toFloat().coerceIn(-1f, 1f),
            y = (sin(angle) * normMag).toFloat().coerceIn(-1f, 1f),
        )
    }

    fun axisToRange(value: Float): Int =
        (kotlin.math.abs(value).coerceIn(0f, 1f) * Ps2PadKey.ANALOG_MAX).roundToInt()

    fun emitLeftStick(sink: PadSink, axes: AnalogAxes) {
        emitPair(sink, Ps2PadKey.L_LEFT, Ps2PadKey.L_RIGHT, axes.x)
        emitPair(sink, Ps2PadKey.L_UP, Ps2PadKey.L_DOWN, axes.y)
    }

    fun emitRightStick(sink: PadSink, axes: AnalogAxes) {
        emitPair(sink, Ps2PadKey.R_LEFT, Ps2PadKey.R_RIGHT, axes.x)
        emitPair(sink, Ps2PadKey.R_UP, Ps2PadKey.R_DOWN, axes.y)
    }

    private fun emitPair(sink: PadSink, negKey: Int, posKey: Int, value: Float) {
        if (value > 0.001f) {
            sink.sendButton(negKey, 0, false)
            sink.sendButton(posKey, axisToRange(value), true)
        } else if (value < -0.001f) {
            sink.sendButton(posKey, 0, false)
            sink.sendButton(negKey, axisToRange(value), true)
        } else {
            sink.sendButton(negKey, 0, false)
            sink.sendButton(posKey, 0, false)
        }
    }
}
