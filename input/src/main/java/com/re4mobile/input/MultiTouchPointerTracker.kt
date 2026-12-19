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
    var lastTimeMs: Long = 0L,
    var dragCameraActive: Boolean = false,
)

data class PointerMoveResult(
    val dx: Float,
    val dy: Float,
    val dtMs: Float,
)

/**
 * Pure Kotlin multitouch pointer state machine.
 * Guarantees each pointer ID keeps its own independent role and timestamp, and that
 * releasing or canceling one pointer never drops other simultaneous inputs.
 */
class MultiTouchPointerTracker(
    private val dragOnAimSlopPx: Float = 16f,
    var dragOnAimEnabled: Boolean = true,
) {
    private val pointers = LinkedHashMap<Int, ActivePointer>()

    fun activeCount(): Int = pointers.size

    fun get(pointerId: Int): ActivePointer? = pointers[pointerId]

    fun hasRole(role: PointerRole): Boolean = pointers.values.any { it.role == role }

    fun activeCameraPointerId(): Int =
        pointers.values.firstOrNull {
            it.role == PointerRole.CameraGesture || (it.role is PointerRole.Button && it.dragCameraActive)
        }?.pointerId ?: -1

    fun hasActiveCameraPointer(): Boolean = activeCameraPointerId() >= 0

    fun isActionHeld(action: Re4ControlAction): Boolean =
        pointers.values.any { it.role == PointerRole.Button(action) }

    fun assign(pointerId: Int, role: PointerRole, x: Float, y: Float, timeMs: Long = 0L): ActivePointer {
        val ptr = ActivePointer(
            pointerId = pointerId,
            role = role,
            downX = x,
            downY = y,
            lastX = x,
            lastY = y,
            lastTimeMs = timeMs,
        )
        pointers[pointerId] = ptr
        return ptr
    }

    /**
     * Updates a pointer's position and returns per-pointer (dx, dy, dtMs).
     * For AIM/KNIFE button pointers, enables simultaneous drag-camera once moved past slop.
     */
    fun move(pointerId: Int, x: Float, y: Float, timeMs: Long = 0L): Pair<Float, Float>? {
        val ptr = pointers[pointerId] ?: return null
        val dx = x - ptr.lastX
        val dy = y - ptr.lastY
        ptr.lastX = x
        ptr.lastY = y
        if (timeMs > 0L) ptr.lastTimeMs = timeMs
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

    fun moveWithTiming(pointerId: Int, x: Float, y: Float, timeMs: Long): PointerMoveResult? {
        val ptr = pointers[pointerId] ?: return null
        val dt = if (ptr.lastTimeMs in 1..timeMs) (timeMs - ptr.lastTimeMs).toFloat() else 16.6667f
        val delta = move(pointerId, x, y, timeMs) ?: return null
        return PointerMoveResult(delta.first, delta.second, dt)
    }

    fun release(pointerId: Int): ActivePointer? = pointers.remove(pointerId)

    fun clearAll(): List<ActivePointer> {
        val removed = pointers.values.toList()
        pointers.clear()
        return removed
    }

    fun snapshot(): List<ActivePointer> = pointers.values.toList()
}
