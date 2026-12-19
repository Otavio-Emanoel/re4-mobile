package com.re4mobile.input

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private class RecordingPadSink : PadSink {
    val events = mutableListOf<Triple<Int, Int, Boolean>>()
    val state = mutableMapOf<Int, Int>()

    override fun sendButton(keyCode: Int, range: Int, pressed: Boolean) {
        events.add(Triple(keyCode, range, pressed))
        state[keyCode] = if (pressed) (if (range > 0) range else Ps2PadKey.ANALOG_MAX) else 0
    }

    override fun resetAll() {
        state.clear()
        events.clear()
    }
}

class VirtualJoystickMathTest {
    @Test
    fun insideDeadzoneReturnsNeutral() {
        val axes = VirtualJoystickMath.computeAxes(dx = 5f, dy = 5f, radius = 100f, deadzone = 0.15f)
        assertTrue(axes.isNeutral)
    }

    @Test
    fun fullRightClampsToOneAndMapsToAnalogMax() {
        val axes = VirtualJoystickMath.computeAxes(dx = 150f, dy = 0f, radius = 100f, deadzone = 0.15f)
        assertEquals(1f, axes.x, 0.01f)
        assertEquals(0f, axes.y, 0.01f)
        val sink = RecordingPadSink()
        VirtualJoystickMath.emitLeftStick(sink, axes)
        assertEquals(Ps2PadKey.ANALOG_MAX, sink.state[Ps2PadKey.L_RIGHT])
        assertEquals(0, sink.state[Ps2PadKey.L_LEFT])
    }

    @Test
    fun eightWaySnappingSnapsDiagonal() {
        val axes = VirtualJoystickMath.computeAxes(
            dx = 80f,
            dy = 55f,
            radius = 100f,
            deadzone = 0.10f,
            snapEightWay = true,
        )
        assertEquals(axes.x, axes.y, 0.02f)
    }
}

class CameraGestureEngineTest {
    @Test
    fun smartModeRoutesToLeftStickWhenAimingAndIdle() {
        val engine = CameraGestureEngine(CameraGestureConfig(mode = CameraMode.RE4_SMART, smoothing = 0f))
        val out = engine.onDragDelta(dxDp = 20f, dyDp = 0f, dtMs = 16f, isAimingOrKnife = true, isLeftStickHeld = false)
        assertEquals(CameraTargetStick.LEFT_AIM, out.target)
        assertTrue(out.axes.x > 0f)
    }

    @Test
    fun smartModeRoutesToRightStickWhenWalking() {
        val engine = CameraGestureEngine(CameraGestureConfig(mode = CameraMode.RE4_SMART, smoothing = 0f))
        val out = engine.onDragDelta(dxDp = 20f, dyDp = 0f, dtMs = 16f, isAimingOrKnife = false, isLeftStickHeld = false)
        assertEquals(CameraTargetStick.RIGHT_LOOK, out.target)
        assertTrue(out.axes.x > 0f)
    }

    @Test
    fun smartModeFallsBackToRightStickWhenLeftStickIsHeldDuringAim() {
        val engine = CameraGestureEngine(CameraGestureConfig(mode = CameraMode.RE4_SMART, smoothing = 0f))
        val out = engine.onDragDelta(dxDp = 20f, dyDp = 0f, dtMs = 16f, isAimingOrKnife = true, isLeftStickHeld = true)
        assertEquals(CameraTargetStick.RIGHT_LOOK, out.target)
    }

    @Test
    fun pureRightStickAlwaysUsesRightStick() {
        val engine = CameraGestureEngine(CameraGestureConfig(mode = CameraMode.PURE_RIGHT_STICK, smoothing = 0f))
        val out = engine.onDragDelta(dxDp = -20f, dyDp = 10f, dtMs = 16f, isAimingOrKnife = true, isLeftStickHeld = false)
        assertEquals(CameraTargetStick.RIGHT_LOOK, out.target)
        assertTrue(out.axes.x < 0f)
        assertTrue(out.axes.y > 0f)
    }

    @Test
    fun invertAxesFlipsSigns() {
        val engine = CameraGestureEngine(CameraGestureConfig(smoothing = 0f, invertX = true, invertY = true))
        val out = engine.onDragDelta(dxDp = 20f, dyDp = 15f, dtMs = 16f, isAimingOrKnife = true, isLeftStickHeld = false)
        assertTrue(out.axes.x < 0f)
        assertTrue(out.axes.y < 0f)
    }

    @Test
    fun gestureEndResetsToNeutralWhenDecayZero() {
        val engine = CameraGestureEngine(CameraGestureConfig(smoothing = 0f, releaseDecayFactor = 0f))
        engine.onDragDelta(dxDp = 25f, dyDp = 0f, dtMs = 16f, isAimingOrKnife = true, isLeftStickHeld = false)
        val ended = engine.onGestureEnd()
        assertTrue(ended.axes.isNeutral)
    }
}

class MultiTouchPointerTrackerTest {
    @Test
    fun simultaneousPointersDoNotCancelEachOther() {
        val tracker = MultiTouchPointerTracker(dragOnAimSlopPx = 10f)
        tracker.assign(0, PointerRole.LeftStick, 100f, 500f)
        tracker.assign(1, PointerRole.Button(Re4ControlAction.AIM), 900f, 300f)
        tracker.assign(2, PointerRole.CameraGesture, 700f, 400f)

        assertEquals(3, tracker.activeCount())
        tracker.release(2) // Lift camera finger
        assertEquals(2, tracker.activeCount())
        assertTrue(tracker.hasRole(PointerRole.LeftStick))
        assertTrue(tracker.isActionHeld(Re4ControlAction.AIM))
        assertFalse(tracker.hasRole(PointerRole.CameraGesture))
    }

    @Test
    fun dragOnAimActivatesAfterSlop() {
        val tracker = MultiTouchPointerTracker(dragOnAimSlopPx = 12f, dragOnAimEnabled = true)
        tracker.assign(5, PointerRole.Button(Re4ControlAction.AIM), 800f, 300f)
        tracker.move(5, 804f, 303f)
        assertFalse(tracker.get(5)!!.dragCameraActive)
        tracker.move(5, 825f, 300f)
        assertTrue(tracker.get(5)!!.dragCameraActive)
    }
}

class Re4ControlSchemeTest {
    @Test
    fun jsonRoundTripPreservesSettingsAndBindings() {
        val original = ControlLayoutConfig(
            presetId = LayoutPresetId.COMPACT,
            controlType = Re4ControlType.TYPE_B,
            bindings = defaultBindingsFor(Re4ControlType.TYPE_B),
            cameraConfig = CameraGestureConfig(
                mode = CameraMode.PURE_RIGHT_STICK,
                sensitivity = 1.9f,
                invertY = true,
            ),
            opacity = 0.55f,
            buttons = defaultButtonsFor(LayoutPresetId.COMPACT),
        )
        val restored = ControlLayoutConfig.fromJson(original.toJson())
        assertEquals(original.presetId, restored.presetId)
        assertEquals(original.controlType, restored.controlType)
        assertEquals(Ps2PadKey.L1, restored.ps2KeyFor(Re4ControlAction.AIM))
        assertEquals(CameraMode.PURE_RIGHT_STICK, restored.cameraConfig.mode)
        assertEquals(1.9f, restored.cameraConfig.sensitivity, 0.001f)
        assertTrue(restored.cameraConfig.invertY)
        assertEquals(0.55f, restored.opacity, 0.001f)
    }

    @Test
    fun endToEndMultitouchAimSwipeAndFireWithoutCancellation() {
        val tracker = MultiTouchPointerTracker(dragOnAimSlopPx = 8f, dragOnAimEnabled = true)
        val camera = CameraGestureEngine(CameraGestureConfig(mode = CameraMode.RE4_SMART, smoothing = 0f))
        val sink = RecordingPadSink()

        // Pointer 0 holds AIM (R1)
        tracker.assign(0, PointerRole.Button(Re4ControlAction.AIM), 900f, 320f)
        sink.sendButton(Ps2PadKey.R1, 0, true)

        // Pointer 1 presses FIRE (X) simultaneously
        tracker.assign(1, PointerRole.Button(Re4ControlAction.FIRE), 960f, 520f)
        sink.sendButton(Ps2PadKey.CROSS, 0, true)

        // Pointer 2 swipes camera gesture zone while AIM and FIRE are held
        tracker.assign(2, PointerRole.CameraGesture, 680f, 400f)
        val delta = tracker.move(2, 710f, 388f)!!
        val camOut = camera.onDragDelta(
            dxDp = delta.first,
            dyDp = delta.second,
            dtMs = 16f,
            isAimingOrKnife = tracker.isActionHeld(Re4ControlAction.AIM),
            isLeftStickHeld = tracker.hasRole(PointerRole.LeftStick),
        )
        assertEquals(CameraTargetStick.LEFT_AIM, camOut.target)
        VirtualJoystickMath.emitLeftStick(sink, camOut.axes)
        assertTrue((sink.state[Ps2PadKey.L_RIGHT] ?: 0) > 0)
        assertTrue((sink.state[Ps2PadKey.L_UP] ?: 0) > 0)

        // Release FIRE (pointer 1) — AIM (0) and Camera (2) must remain untouched!
        tracker.release(1)
        sink.sendButton(Ps2PadKey.CROSS, 0, false)
        assertTrue(tracker.isActionHeld(Re4ControlAction.AIM))
        assertTrue(tracker.hasRole(PointerRole.CameraGesture))
        assertEquals(Ps2PadKey.ANALOG_MAX, sink.state[Ps2PadKey.R1])
        assertEquals(0, sink.state[Ps2PadKey.CROSS])

        // Release Camera (pointer 2) — resets aim deflection, AIM (0) still held!
        tracker.release(2)
        val endOut = camera.onGestureEnd()
        VirtualJoystickMath.emitLeftStick(sink, endOut.axes)
        assertTrue(tracker.isActionHeld(Re4ControlAction.AIM))
        assertEquals(0, sink.state[Ps2PadKey.L_RIGHT])
        assertEquals(Ps2PadKey.ANALOG_MAX, sink.state[Ps2PadKey.R1])
    }
}
