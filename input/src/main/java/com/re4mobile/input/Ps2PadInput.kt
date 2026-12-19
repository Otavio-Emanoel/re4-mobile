package com.re4mobile.input

/**
 * Exact DualShock 2 keycodes expected by ARMSX2 3.0.4's
 * Java_kr_co_iefriends_pcsx2_NativeApp_setPadButton().
 */
object Ps2PadKey {
    const val DPAD_UP = 19
    const val DPAD_DOWN = 20
    const val DPAD_LEFT = 21
    const val DPAD_RIGHT = 22

    const val CROSS = 96
    const val CIRCLE = 97
    const val SQUARE = 99
    const val TRIANGLE = 100

    const val L1 = 102
    const val R1 = 103
    const val L2 = 104
    const val R2 = 105
    const val L3 = 106
    const val R3 = 107

    const val START = 108
    const val SELECT = 109

    const val L_UP = 110
    const val L_RIGHT = 111
    const val L_DOWN = 112
    const val L_LEFT = 113

    const val R_UP = 120
    const val R_RIGHT = 121
    const val R_DOWN = 122
    const val R_LEFT = 123

    const val ANALOG = 200

    const val ANALOG_MAX = 32767

    fun labelFor(code: Int): String = when (code) {
        DPAD_UP -> "↑"
        DPAD_DOWN -> "↓"
        DPAD_LEFT -> "←"
        DPAD_RIGHT -> "→"
        CROSS -> "✕"
        CIRCLE -> "○"
        SQUARE -> "□"
        TRIANGLE -> "△"
        L1 -> "L1"
        R1 -> "R1"
        L2 -> "L2"
        R2 -> "R2"
        L3 -> "L3"
        R3 -> "R3"
        START -> "START"
        SELECT -> "SELECT"
        else -> "BTN"
    }

    val remappableButtons: List<Pair<Int, String>> = listOf(
        CROSS to "Cross (✕)",
        SQUARE to "Square (□)",
        TRIANGLE to "Triangle (△)",
        CIRCLE to "Circle (○)",
        R1 to "R1",
        L1 to "L1",
        R2 to "R2",
        L2 to "L2",
        L3 to "L3",
        R3 to "R3",
        START to "Start",
        SELECT to "Select",
        DPAD_UP to "D-Pad Up",
        DPAD_DOWN to "D-Pad Down",
        DPAD_LEFT to "D-Pad Left",
        DPAD_RIGHT to "D-Pad Right",
    )
}

/**
 * Abstraction over the native DualShock 2 pad receiver so all input math,
 * gesture logic, and multitouch tracking can be unit-tested cleanly on the JVM.
 */
interface PadSink {
    fun sendButton(keyCode: Int, range: Int, pressed: Boolean)
    fun resetAll()
}

enum class Re4ControlAction(val defaultLabel: String) {
    AIM("AIM"),
    FIRE("FIRE"),
    RUN_RELOAD("RUN"),
    KNIFE("KNIFE"),
    MAP("MAP"),
    COMMAND("CMD"),
    L2("L2"),
    R2("R2"),
    INVENTORY("INV"),
    OPTIONS("OPT"),
    DPAD_UP("↑"),
    DPAD_DOWN("↓"),
    DPAD_LEFT("←"),
    DPAD_RIGHT("→"),
}

/**
 * Authentic Resident Evil 4 (Europe PAL SLES-53702) Control Type A / B / C presets.
 */
enum class Re4ControlType(val displayName: String) {
    TYPE_A("Type A (Default)"),
    TYPE_B("Type B"),
    TYPE_C("Type C"),
}

fun defaultBindingsFor(type: Re4ControlType): Map<Re4ControlAction, Int> {
    val base = mutableMapOf(
        Re4ControlAction.AIM to Ps2PadKey.R1,
        Re4ControlAction.KNIFE to Ps2PadKey.L1,
        Re4ControlAction.FIRE to Ps2PadKey.CROSS,
        Re4ControlAction.RUN_RELOAD to Ps2PadKey.SQUARE,
        Re4ControlAction.MAP to Ps2PadKey.TRIANGLE,
        Re4ControlAction.COMMAND to Ps2PadKey.CIRCLE,
        Re4ControlAction.L2 to Ps2PadKey.L2,
        Re4ControlAction.R2 to Ps2PadKey.R2,
        Re4ControlAction.INVENTORY to Ps2PadKey.START,
        Re4ControlAction.OPTIONS to Ps2PadKey.SELECT,
        Re4ControlAction.DPAD_UP to Ps2PadKey.DPAD_UP,
        Re4ControlAction.DPAD_DOWN to Ps2PadKey.DPAD_DOWN,
        Re4ControlAction.DPAD_LEFT to Ps2PadKey.DPAD_LEFT,
        Re4ControlAction.DPAD_RIGHT to Ps2PadKey.DPAD_RIGHT,
    )
    return when (type) {
        Re4ControlType.TYPE_A -> base
        Re4ControlType.TYPE_B -> base.apply {
            put(Re4ControlAction.AIM, Ps2PadKey.L1)
            put(Re4ControlAction.KNIFE, Ps2PadKey.R1)
        }
        Re4ControlType.TYPE_C -> base.apply {
            put(Re4ControlAction.FIRE, Ps2PadKey.SQUARE)
            put(Re4ControlAction.RUN_RELOAD, Ps2PadKey.CROSS)
        }
    }
}
