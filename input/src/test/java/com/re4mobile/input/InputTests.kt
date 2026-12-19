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
    fun shortSwipeClearsDeadzoneAndLongSwipeIsProportionallyStronger() {
        val shortEng = CameraGestureEngine(CameraGestureConfig(smoothing = 0f, accelerationEnabled = false))
        val shortOut = shortEng.onDragDelta(dxNorm = 0.015f, dyNorm = 0f, dtMs = 16.6f, isAimingOrKnife = true)
        assertTrue("Short swipe must clear RE4 deadzone (>0.26), got ${shortOut.leftDeltaX}", shortOut.leftDeltaX > 0.26f)
        assertTrue("Short swipe should not saturate to 1.0, got ${shortOut.leftDeltaX}", shortOut.leftDeltaX < 0.70f)

        val longEng = CameraGestureEngine(CameraGestureConfig(smoothing = 0f, accelerationEnabled = false))
        val longOut = longEng.onDragDelta(dxNorm = 0.12f, dyNorm = 0f, dtMs = 16.6f, isAimingOrKnife = true)
        assertTrue("Long swipe must be stronger than short swipe", longOut.leftDeltaX > shortOut.leftDeltaX)
        assertEquals(1.0f, longOut.leftDeltaX, 0.01f)
    }

    @Test
    fun walkingSwipeTurnsViaLeftStickXAndPeeksRightStickY() {
        val engine = CameraGestureEngine(CameraGestureConfig(mode = CameraMode.RE4_SMART, swipeTurnWhileWalking = true, smoothing = 0f))
        val out = engine.onDragDelta(dxNorm = 0.05f, dyNorm = -0.04f, dtMs = 16.6f, isAimingOrKnife = false)
        assertTrue("Walking horizontal swipe must drive Left Stick X", out.leftDeltaX > 0.30f)
        assertEquals("Walking swipe must not walk forward/back", 0f, out.leftDeltaY, 0.001f)
        assertTrue("Walking vertical swipe peeks Right Stick Y", out.rightY < -0.25f)
    }

    @Test
    fun aimModeRoutesFull2DToLeftStick() {
        val engine = CameraGestureEngine(CameraGestureConfig(mode = CameraMode.RE4_SMART, smoothing = 0f))
        val out = engine.onDragDelta(dxNorm = 0.04f, dyNorm = -0.04f, dtMs = 16.6f, isAimingOrKnife = true)
        assertTrue(out.leftDeltaX > 0.30f)
        assertTrue(out.leftDeltaY < -0.30f)
        assertEquals(0f, out.rightX, 0.001f)
        assertEquals(0f, out.rightY, 0.001f)
    }

    @Test
    fun impulseSurvives120HzFrameTicksFor30FpsRe4PollThenReturnsToNeutral() {
        val engine = CameraGestureEngine(CameraGestureConfig(minHoldMs = 42f, smoothing = 0f))
        val initial = engine.onDragDelta(dxNorm = 0.04f, dyNorm = 0f, dtMs = 8.3f, isAimingOrKnife = true)
        assertTrue(initial.leftDeltaX > 0.3f)

        // Finger lifts immediately after a quick flick
        val afterUp = engine.onGestureEnd()
        assertTrue("Quick flick must stay held for 30Hz poll", afterUp.leftDeltaX > 0.3f)

        // 4 ticks at 120Hz (33.2 ms) — RE4's 30 FPS poll MUST still see non-zero input
        repeat(4) {
            val tick = engine.onFrameTick(8.3f, fingerDown = false)
            assertTrue("Impulse dropped before 33.2ms @ tick ${it + 1}", tick.leftDeltaX > 0.3f)
        }

        // Advance past 42 ms hold window -> must return strictly to neutral (DS2 127)
        engine.onFrameTick(20f, fingerDown = false)
        val neutral = engine.onFrameTick(16f, fingerDown = false)
        assertTrue("Must return strictly to neutral", neutral.isNeutral)
        assertEquals(127, CameraDebugSnapshot.axisToDs2Byte(neutral.leftDeltaX))
    }

    @Test
    fun rapidDirectionReversalFlipsSignImmediately() {
        val engine = CameraGestureEngine(CameraGestureConfig(smoothing = 0.25f))
        val right = engine.onDragDelta(dxNorm = 0.06f, dyNorm = 0f, dtMs = 16f, isAimingOrKnife = true)
        assertTrue(right.leftDeltaX > 0.3f)
        val left = engine.onDragDelta(dxNorm = -0.06f, dyNorm = 0f, dtMs = 16f, isAimingOrKnife = true)
        assertTrue("Direction flip must be immediate without opposite overshoot, got ${left.leftDeltaX}", left.leftDeltaX < -0.3f)
    }

    @Test
    fun pureRightStickAlwaysUsesRightStickAndRespectsInvert() {
        val engine = CameraGestureEngine(
            CameraGestureConfig(
                mode = CameraMode.PURE_RIGHT_STICK,
                invertX = true,
                invertY = true,
            ),
        )
        val out = engine.onDragDelta(dxNorm = 0.08f, dyNorm = -0.08f, dtMs = 16f, isAimingOrKnife = true)
        assertEquals(0f, out.leftDeltaX, 0.001f)
        assertTrue(out.rightX < -0.25f)
        assertTrue(out.rightY > 0.25f)
    }

    @Test
    fun sensitivityPresetsScaleOrderAndDs2ByteMapping() {
        assertTrue(CameraSensitivityPreset.LOW.multiplier < CameraSensitivityPreset.NORMAL.multiplier)
        assertTrue(CameraSensitivityPreset.NORMAL.multiplier < CameraSensitivityPreset.HIGH.multiplier)
        assertEquals(127, CameraDebugSnapshot.axisToDs2Byte(0f))
        assertEquals(255, CameraDebugSnapshot.axisToDs2Byte(1f))
        assertEquals(0, CameraDebugSnapshot.axisToDs2Byte(-1f))
    }
}

class MultiTouchPointerTrackerTest {
    @Test
    fun simultaneousPointersPreserveIndependentTimestampsAndRoles() {
        val tracker = MultiTouchPointerTracker(dragOnAimSlopPx = 10f)
        tracker.assign(0, PointerRole.LeftStick, 100f, 500f, timeMs = 1000L)
        tracker.assign(1, PointerRole.Button(Re4ControlAction.AIM), 900f, 300f, timeMs = 1005L)
        tracker.assign(2, PointerRole.CameraGesture, 700f, 400f, timeMs = 1010L)

        assertEquals(3, tracker.activeCount())
        assertEquals(2, tracker.activeCameraPointerId())
        val camMove = tracker.moveWithTiming(2, 740f, 400f, timeMs = 1026L)!!
        assertEquals(16f, camMove.dtMs, 0.1f)
        assertEquals(40f, camMove.dx, 0.1f)

        tracker.release(2) // Lift camera finger
        assertEquals(2, tracker.activeCount())
        assertEquals(-1, tracker.activeCameraPointerId())
        assertTrue(tracker.hasRole(PointerRole.LeftStick))
        assertTrue(tracker.isActionHeld(Re4ControlAction.AIM))
        assertFalse(tracker.hasRole(PointerRole.CameraGesture))
    }

    @Test
    fun dragOnAimActivatesAfterSlop() {
        val tracker = MultiTouchPointerTracker(dragOnAimSlopPx = 12f, dragOnAimEnabled = true)
        tracker.assign(5, PointerRole.Button(Re4ControlAction.AIM), 800f, 300f, timeMs = 100L)
        tracker.move(5, 804f, 303f, timeMs = 116L)
        assertFalse(tracker.get(5)!!.dragCameraActive)
        tracker.move(5, 825f, 300f, timeMs = 132L)
        assertTrue(tracker.get(5)!!.dragCameraActive)
        assertEquals(5, tracker.activeCameraPointerId())
    }
}

class Re4ControlSchemeTest {
    @Test
    fun jsonRoundTripPreservesNewCameraSettingsAndBindings() {
        val original = ControlLayoutConfig(
            presetId = LayoutPresetId.COMPACT,
            controlType = Re4ControlType.TYPE_B,
            bindings = defaultBindingsFor(Re4ControlType.TYPE_B),
            cameraConfig = CameraGestureConfig(
                mode = CameraMode.PURE_RIGHT_STICK,
                swipeTurnWhileWalking = false,
                sensitivityPreset = CameraSensitivityPreset.HIGH,
                sensitivity = 1.55f,
                antiDeadzone = 0.30f,
                minHoldMs = 50f,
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
        assertEquals(CameraSensitivityPreset.HIGH, restored.cameraConfig.sensitivityPreset)
        assertEquals(1.55f, restored.cameraConfig.sensitivity, 0.001f)
        assertEquals(0.30f, restored.cameraConfig.antiDeadzone, 0.001f)
        assertEquals(50f, restored.cameraConfig.minHoldMs, 0.01f)
        assertTrue(restored.cameraConfig.invertY)
        assertEquals(0.55f, restored.opacity, 0.001f)
    }

    @Test
    fun endToEndWalkPlusSwipeTurnAndAimFireWithoutCancellation() {
        val tracker = MultiTouchPointerTracker(dragOnAimSlopPx = 8f, dragOnAimEnabled = true)
        val camera = CameraGestureEngine(CameraGestureConfig(mode = CameraMode.RE4_SMART, swipeTurnWhileWalking = true, smoothing = 0f))
        val sink = RecordingPadSink()

        // 1. Walk forward with Left Thumb (LX=0, LY=-1) AND turn camera right with Right Thumb
        tracker.assign(0, PointerRole.LeftStick, 200f, 800f, timeMs = 0L)
        tracker.assign(1, PointerRole.CameraGesture, 1600f, 500f, timeMs = 0L)
        val leftStick = AnalogAxes(0f, -1f)
        val move1 = tracker.moveWithTiming(1, 1660f, 500f, timeMs = 16L)!!
        val cam1 = camera.onDragDelta(move1.dx / 1080f, move1.dy / 1080f, move1.dtMs, isAimingOrKnife = false, isLeftStickHeld = true)
        VirtualJoystickMath.emitLeftStick(
            sink,
            AnalogAxes(
                (leftStick.x + cam1.leftDeltaX).coerceIn(-1f, 1f),
                (leftStick.y + cam1.leftDeltaY).coerceIn(-1f, 1f),
            ),
        )
        assertTrue("Simultaneous walk+turn must deflect LX right", (sink.state[Ps2PadKey.L_RIGHT] ?: 0) > 8000)
        assertEquals("Must preserve full forward walk LY", Ps2PadKey.ANALOG_MAX, sink.state[Ps2PadKey.L_UP])

        // 2. Now Aim (R1) + Fire (X) + Swipe Camera simultaneously, then release Fire only
        tracker.release(0)
        tracker.assign(2, PointerRole.Button(Re4ControlAction.AIM), 900f, 320f, timeMs = 20L)
        sink.sendButton(Ps2PadKey.R1, 0, true)
        tracker.assign(3, PointerRole.Button(Re4ControlAction.FIRE), 960f, 520f, timeMs = 20L)
        sink.sendButton(Ps2PadKey.CROSS, 0, true)
        val move2 = tracker.moveWithTiming(1, 1720f, 440f, timeMs = 32L)!!
        val cam2 = camera.onDragDelta(move2.dx / 1080f, move2.dy / 1080f, move2.dtMs, isAimingOrKnife = true)
        VirtualJoystickMath.emitLeftStick(sink, AnalogAxes(cam2.leftDeltaX, cam2.leftDeltaY))
        assertTrue((sink.state[Ps2PadKey.L_RIGHT] ?: 0) > 8000)
        assertTrue((sink.state[Ps2PadKey.L_UP] ?: 0) > 8000)

        tracker.release(3)
        sink.sendButton(Ps2PadKey.CROSS, 0, false)
        assertTrue(tracker.isActionHeld(Re4ControlAction.AIM))
        assertTrue(tracker.hasRole(PointerRole.CameraGesture))
        assertEquals(Ps2PadKey.ANALOG_MAX, sink.state[Ps2PadKey.R1])
        assertEquals(0, sink.state[Ps2PadKey.CROSS])
    }
}
