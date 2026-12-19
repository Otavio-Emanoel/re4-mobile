package com.re4mobile.input

import kotlin.math.hypot

sealed interface PointerRole {
    data object LeftStick : PointerRole
    data object CameraGesture : PointerRole
    data class Button(val action: Re4ControlAction) : PointerRole
}

data class ActivePointer(
    val pointerId: Int,
    val role: PointerRole,
    val downX: Float,
    val downY: Float,
    var lastX: Float,
    var lastY: Float,
    var dragCameraActive: Boolean = false,
)

/**
 * Pure Kotlin multitouch pointer state machine.
 * Guarantees each pointer ID keeps its own independent role and that releasing or
 * canceling one pointer never drops other simultaneous inputs.
 */
class MultiTouchPointerTracker(
    private val dragOnAimSlopPx: Float = 16f,
    var dragOnAimEnabled: Boolean = true,
) {
    private val pointers = LinkedHashMap<Int, ActivePointer>()

    fun activeCount(): Int = pointers.size

    fun get(pointerId: Int): ActivePointer? = pointers[pointerId]

    fun hasRole(role: PointerRole): Boolean = pointers.values.any { it.role == role }

    fun isActionHeld(action: Re4ControlAction): Boolean =
        pointers.values.any { it.role == PointerRole.Button(action) }

    fun assign(pointerId: Int, role: PointerRole, x: Float, y: Float): ActivePointer {
        val ptr = ActivePointer(
            pointerId = pointerId,
            role = role,
            downX = x,
            downY = y,
            lastX = x,
            lastY = y,
        )
        pointers[pointerId] = ptr
        return ptr
    }

    /**
     * Updates a pointer's position and returns (dx, dy) since last sample.
     * For AIM button pointers, enables simultaneous drag-camera once moved past slop.
     */
    fun move(pointerId: Int, x: Float, y: Float): Pair<Float, Float>? {
        val ptr = pointers[pointerId] ?: return null
        val dx = x - ptr.lastX
        val dy = y - ptr.lastY
        ptr.lastX = x
        ptr.lastY = y
        if (
            dragOnAimEnabled &&
            !ptr.dragCameraActive &&
            ptr.role is PointerRole.Button &&
            (ptr.role.action == Re4ControlAction.AIM || ptr.role.action == Re4ControlAction.KNIFE)
        ) {
            if (hypot(x - ptr.downX, y - ptr.downY) >= dragOnAimSlopPx) {
                ptr.dragCameraActive = true
            }
        }
        return dx to dy
    }

    fun release(pointerId: Int): ActivePointer? = pointers.remove(pointerId)

    fun clearAll(): List<ActivePointer> {
        val removed = pointers.values.toList()
        pointers.clear()
        return removed
    }

    fun snapshot(): List<ActivePointer> = pointers.values.toList()
}
