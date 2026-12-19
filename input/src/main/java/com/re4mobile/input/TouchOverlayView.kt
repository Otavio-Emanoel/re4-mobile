package com.re4mobile.input

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.os.Build
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.AttributeSet
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import kotlin.math.hypot
import kotlin.math.min

/**
 * Low-latency custom Android View for Resident Evil 4 PS2 touch controls.
 * - Zero Compose recomposition overhead on 120Hz touch streams.
 * - Independent multitouch pointer tracking (stick + buttons + swipe camera simultaneously).
 * - Built-in drag-and-drop live edit mode for repositioning controls.
 */
class TouchOverlayView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : View(context, attrs, defStyleAttr) {

    var padSink: PadSink? = null

    var config: ControlLayoutConfig = ControlLayoutConfig()
        set(value) {
            field = value
            cameraEngine.config = value.cameraConfig
            tracker.dragOnAimEnabled = value.dragOnAimEnabled
            if (!value.aimToggleMode && aimToggledOn) {
                aimToggledOn = false
                emitAction(Re4ControlAction.AIM, false)
            }
            invalidate()
        }

    var editMode: Boolean = false
        set(value) {
            field = value
            if (value) {
                releaseAllInputs()
            } else {
                editingAction = null
                editingJoystick = false
                selectedEditAction = null
            }
            invalidate()
        }

    var selectedEditAction: Re4ControlAction? = null
        set(value) {
            field = value
            onEditSelectionChanged?.invoke(value)
            invalidate()
        }

    var onConfigChanged: ((ControlLayoutConfig) -> Unit)? = null
    var onEditSelectionChanged: ((Re4ControlAction?) -> Unit)? = null
    var cameraDebugEnabled: Boolean = false
        set(value) {
            field = value
            if (value) emitDebugSnapshot(0f, 0f)
        }
    var onCameraDebugUpdate: ((CameraDebugSnapshot) -> Unit)? = null

    private val density = context.resources.displayMetrics.density
    private val tracker = MultiTouchPointerTracker(dragOnAimSlopPx = 10f * density)
    private val cameraEngine = CameraGestureEngine(config.cameraConfig)

    private var safeLeft = 0f
    private var safeTop = 0f
    private var safeRight = 0f
    private var safeBottom = 0f

    // Joystick state
    private var stickOriginX = 0f
    private var stickOriginY = 0f
    private var stickThumbX = 0f
    private var stickThumbY = 0f
    private var stickActive = false
    private var currentLeftAxes = AnalogAxes()
    private var currentCameraOutput = CameraAxesOutput()

    // Aim toggle state
    private var aimToggledOn = false
    private val heldActions = HashSet<Re4ControlAction>()
    private var lastFrameTickMs = 0L
    private var lastDebugLogMs = 0L
    private var lastRawDxPx = 0f
    private var lastRawDyPx = 0f

    // Edit mode drag state
    private var editingAction: Re4ControlAction? = null
    private var editingJoystick = false
    private var editLastX = 0f
    private var editLastY = 0f

    // Visual ripple hint for camera swipe zone
    private var cameraTouchActive = false
    private var cameraTrailX = 0f
    private var cameraTrailY = 0f

    // Reusable Paints (zero allocations in onDraw)
    private val stickBasePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val stickRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.2f * density
    }
    private val stickThumbPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val btnFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val btnStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f * density
    }
    private val btnTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }
    private val btnSubPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
    }
    private val zonePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val zoneStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.5f * density
    }
    private val cameraReticlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f * density
    }
    private val zoneRect = RectF()

    private val vibrator: Vibrator? = run {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }

    // Real-time frame tick loop so swipe impulses survive >= 1 full 30 FPS RE4 poll
    // on 120 Hz screens, then return cleanly to neutral (DS2 127).
    private val idleDecayRunnable = object : Runnable {
        override fun run() {
            val nowMs = SystemClock.uptimeMillis()
            val dtMs = if (lastFrameTickMs in 1..nowMs) (nowMs - lastFrameTickMs).toFloat() else 16.6667f
            lastFrameTickMs = nowMs

            if (cameraEngine.isHoldingImpulse || tracker.hasActiveCameraPointer()) {
                val out = cameraEngine.onFrameTick(dtMs, fingerDown = tracker.hasActiveCameraPointer())
                applyCameraOutput(out)
                emitDebugSnapshot(lastRawDxPx, lastRawDyPx)
                lastRawDxPx = 0f
                lastRawDyPx = 0f
                if (cameraEngine.isHoldingImpulse || tracker.hasActiveCameraPointer()) {
                    postOnAnimation(this)
                } else {
                    cameraDecayScheduled = false
                }
            } else {
                cameraDecayScheduled = false
            }
        }
    }
    private var cameraDecayScheduled = false

    init {
        isClickable = true
        isFocusable = false
        setOnApplyWindowInsetsListener { _, insets ->
            val cutout = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) insets.displayCutout else null
            safeLeft = (cutout?.safeInsetLeft ?: 0).toFloat()
            safeTop = (cutout?.safeInsetTop ?: 0).toFloat()
            safeRight = (cutout?.safeInsetRight ?: 0).toFloat()
            safeBottom = (cutout?.safeInsetBottom ?: 0).toFloat()
            invalidate()
            insets
        }
    }

    private fun safeWidth(): Float = (width - safeLeft - safeRight).coerceAtLeast(1f)
    private fun safeHeight(): Float = (height - safeTop - safeBottom).coerceAtLeast(1f)
    private fun toScreenX(normX: Float): Float = safeLeft + normX * safeWidth()
    private fun toScreenY(normY: Float): Float = safeTop + normY * safeHeight()
    private fun toNormX(screenX: Float): Float = ((screenX - safeLeft) / safeWidth()).coerceIn(0.03f, 0.97f)
    private fun toNormY(screenY: Float): Float = ((screenY - safeTop) / safeHeight()).coerceIn(0.05f, 0.95f)
    private fun stickRadiusPx(): Float = 58f * density * config.joystickScale
    private fun buttonRadiusPx(placement: TouchButtonPlacement): Float =
        28f * density * placement.radiusScale * config.buttonGlobalScale

    private fun isDpadAction(action: Re4ControlAction): Boolean = when (action) {
        Re4ControlAction.DPAD_UP,
        Re4ControlAction.DPAD_DOWN,
        Re4ControlAction.DPAD_LEFT,
        Re4ControlAction.DPAD_RIGHT -> true
        else -> false
    }

    private fun visibleButtons(): List<TouchButtonPlacement> =
        config.buttons.filter { it.visible && (config.showDpad || !isDpadAction(it.action)) }

    private fun scheduleCameraDecay() {
        if (!cameraDecayScheduled) {
            cameraDecayScheduled = true
            lastFrameTickMs = SystemClock.uptimeMillis()
            postOnAnimation(idleDecayRunnable)
        }
    }

    private fun triggerHaptic(strong: Boolean = false) {
        if (!config.hapticsEnabled) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && vibrator?.hasVibrator() == true) {
            val effect = if (strong) {
                VibrationEffect.EFFECT_CLICK
            } else {
                VibrationEffect.EFFECT_TICK
            }
            runCatching { vibrator?.vibrate(VibrationEffect.createPredefined(effect)) }
        } else {
            performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
        }
    }

    fun releaseAllInputs() {
        tracker.clearAll()
        stickActive = false
        cameraTouchActive = false
        aimToggledOn = false
        currentLeftAxes = AnalogAxes()
        heldActions.clear()
        applyCameraOutput(cameraEngine.reset())
        padSink?.resetAll()
        invalidate()
    }

    private fun hitTestButton(x: Float, y: Float): TouchButtonPlacement? {
        var best: TouchButtonPlacement? = null
        var bestDist = Float.MAX_VALUE
        for (btn in visibleButtons()) {
            val bx = toScreenX(btn.centerX)
            val by = toScreenY(btn.centerY)
            val hitRadius = buttonRadiusPx(btn) * 1.18f
            val dist = hypot(x - bx, y - by)
            if (dist <= hitRadius && dist < bestDist) {
                best = btn
                bestDist = dist
            }
        }
        return best
    }

    private fun isInCameraRegion(x: Float, y: Float): Boolean {
        val nx = (x - safeLeft) / safeWidth()
        val ny = (y - safeTop) / safeHeight()
        return config.cameraRegion.contains(nx, ny)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (editMode) return handleEditTouch(event)

        val nowMs = event.eventTime.takeIf { it > 0 } ?: SystemClock.uptimeMillis()

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                val idx = event.actionIndex
                val pid = event.getPointerId(idx)
                val x = event.getX(idx)
                val y = event.getY(idx)
                handlePointerDown(pid, x, y, nowMs)
            }

            MotionEvent.ACTION_MOVE -> {
                for (i in 0 until event.pointerCount) {
                    val pid = event.getPointerId(i)
                    val x = event.getX(i)
                    val y = event.getY(i)
                    handlePointerMove(pid, x, y, nowMs)
                }
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                val idx = event.actionIndex
                val pid = event.getPointerId(idx)
                handlePointerUp(pid)
            }

            MotionEvent.ACTION_CANCEL -> {
                releaseAllInputs()
            }
        }
        invalidate()
        return true
    }

    private fun handlePointerDown(pointerId: Int, x: Float, y: Float, timeMs: Long) {
        // 1. Buttons have highest hit priority so tapping Fire/Aim inside right region works crisply
        hitTestButton(x, y)?.let { btn ->
            tracker.assign(pointerId, PointerRole.Button(btn.action), x, y, timeMs)
            triggerHaptic(btn.action == Re4ControlAction.FIRE || btn.action == Re4ControlAction.AIM)
            if (btn.action == Re4ControlAction.AIM && config.aimToggleMode) {
                aimToggledOn = !aimToggledOn
                emitAction(Re4ControlAction.AIM, aimToggledOn)
            } else {
                heldActions.add(btn.action)
                emitAction(btn.action, true)
            }
            return
        }

        // 2. Camera gesture region (right half)
        if (isInCameraRegion(x, y) && !tracker.hasRole(PointerRole.CameraGesture)) {
            tracker.assign(pointerId, PointerRole.CameraGesture, x, y, timeMs)
            cameraTouchActive = true
            cameraTrailX = x
            cameraTrailY = y
            cameraEngine.onGestureStart()
            scheduleCameraDecay()
            emitDebugSnapshot(0f, 0f)
            return
        }

        // 3. Left movement joystick (fixed or floating within left zone)
        val normX = (x - safeLeft) / safeWidth()
        if (normX < 0.48f && !tracker.hasRole(PointerRole.LeftStick)) {
            tracker.assign(pointerId, PointerRole.LeftStick, x, y, timeMs)
            val defaultX = toScreenX(config.joystickCenterX)
            val defaultY = toScreenY(config.joystickCenterY)
            if (config.joystickDynamic) {
                stickOriginX = x
                stickOriginY = y
            } else {
                stickOriginX = defaultX
                stickOriginY = defaultY
            }
            stickThumbX = x
            stickThumbY = y
            stickActive = true
            updateLeftStick(x, y)
        }
    }

    private fun handlePointerMove(pointerId: Int, x: Float, y: Float, timeMs: Long) {
        val move = tracker.moveWithTiming(pointerId, x, y, timeMs) ?: return
        val ptr = tracker.get(pointerId) ?: return
        when (val role = ptr.role) {
            PointerRole.LeftStick -> {
                updateLeftStick(x, y)
            }
            PointerRole.CameraGesture -> {
                cameraTrailX = x
                cameraTrailY = y
                feedCameraDelta(move.dx, move.dy, move.dtMs)
            }
            is PointerRole.Button -> {
                // Drag-on-Aim: slide while holding Aim/Knife button to track targets
                if (ptr.dragCameraActive) {
                    cameraTouchActive = true
                    cameraTrailX = x
                    cameraTrailY = y
                    feedCameraDelta(move.dx, move.dy, move.dtMs)
                }
            }
        }
    }

    private fun handlePointerUp(pointerId: Int) {
        val ptr = tracker.release(pointerId) ?: return
        when (val role = ptr.role) {
            PointerRole.LeftStick -> {
                stickActive = false
                currentLeftAxes = AnalogAxes()
                emitCombinedSticks()
            }
            PointerRole.CameraGesture -> {
                cameraTouchActive = false
                val out = cameraEngine.onGestureEnd()
                applyCameraOutput(out)
                if (cameraEngine.isHoldingImpulse) scheduleCameraDecay()
                emitDebugSnapshot(0f, 0f)
            }
            is PointerRole.Button -> {
                if (ptr.dragCameraActive) {
                    cameraTouchActive = false
                    val out = cameraEngine.onGestureEnd()
                    applyCameraOutput(out)
                    if (cameraEngine.isHoldingImpulse) scheduleCameraDecay()
                    emitDebugSnapshot(0f, 0f)
                }
                if (!(role.action == Re4ControlAction.AIM && config.aimToggleMode)) {
                    heldActions.remove(role.action)
                    // Only release if no other pointer is holding the same action
                    if (!tracker.isActionHeld(role.action)) {
                        emitAction(role.action, false)
                    }
                }
            }
        }
    }

    private fun updateLeftStick(x: Float, y: Float) {
        val radius = stickRadiusPx()
        val dx = x - stickOriginX
        val dy = y - stickOriginY
        val dist = hypot(dx, dy)
        if (dist > radius) {
            stickThumbX = stickOriginX + dx / dist * radius
            stickThumbY = stickOriginY + dy / dist * radius
        } else {
            stickThumbX = x
            stickThumbY = y
        }
        currentLeftAxes = VirtualJoystickMath.computeAxes(
            dx = dx,
            dy = dy,
            radius = radius,
            deadzone = config.joystickDeadzone,
            sensitivity = config.joystickSensitivity,
            snapEightWay = config.joystickEightWay,
        )
        emitCombinedSticks()
    }

    private fun feedCameraDelta(dxPx: Float, dyPx: Float, dtMs: Float) {
        val shortSide = min(safeWidth(), safeHeight()).coerceAtLeast(1f)
        val dxNorm = dxPx / shortSide
        val dyNorm = dyPx / shortSide
        lastRawDxPx = dxPx
        lastRawDyPx = dyPx
        val aiming = aimToggledOn ||
            tracker.isActionHeld(Re4ControlAction.AIM) ||
            tracker.isActionHeld(Re4ControlAction.KNIFE)
        val out = cameraEngine.onDragDelta(
            dxNorm = dxNorm,
            dyNorm = dyNorm,
            dtMs = dtMs,
            isAimingOrKnife = aiming,
            isLeftStickHeld = stickActive && !currentLeftAxes.isNeutral,
        )
        applyCameraOutput(out)
        scheduleCameraDecay()
        emitDebugSnapshot(dxPx, dyPx)
    }

    private fun applyCameraOutput(out: CameraAxesOutput) {
        currentCameraOutput = out
        emitCombinedSticks()
    }

    private fun emitCombinedSticks() {
        val sink = padSink ?: return
        val finalLX = (currentLeftAxes.x + currentCameraOutput.leftDeltaX).coerceIn(-1f, 1f)
        val finalLY = (currentLeftAxes.y + currentCameraOutput.leftDeltaY).coerceIn(-1f, 1f)
        val finalRX = currentCameraOutput.rightX.coerceIn(-1f, 1f)
        val finalRY = currentCameraOutput.rightY.coerceIn(-1f, 1f)
        VirtualJoystickMath.emitLeftStick(sink, AnalogAxes(finalLX, finalLY))
        VirtualJoystickMath.emitRightStick(sink, AnalogAxes(finalRX, finalRY))
    }

    private fun emitDebugSnapshot(dxPx: Float, dyPx: Float) {
        if (!cameraDebugEnabled && onCameraDebugUpdate == null) return
        val finalLX = (currentLeftAxes.x + currentCameraOutput.leftDeltaX).coerceIn(-1f, 1f)
        val finalLY = (currentLeftAxes.y + currentCameraOutput.leftDeltaY).coerceIn(-1f, 1f)
        val finalRX = currentCameraOutput.rightX.coerceIn(-1f, 1f)
        val finalRY = currentCameraOutput.rightY.coerceIn(-1f, 1f)
        val snap = CameraDebugSnapshot(
            active = cameraTouchActive || !currentCameraOutput.isNeutral,
            pointerId = tracker.activeCameraPointerId(),
            rawDxPx = dxPx,
            rawDyPx = dyPx,
            camX = currentCameraOutput.leftDeltaX.takeIf { it != 0f } ?: currentCameraOutput.rightX,
            camY = currentCameraOutput.leftDeltaY.takeIf { it != 0f } ?: currentCameraOutput.rightY,
            finalLeftX = finalLX,
            finalLeftY = finalLY,
            finalRightX = finalRX,
            finalRightY = finalRY,
            sensitivity = config.cameraConfig.sensitivity,
            presetName = config.cameraConfig.sensitivityPreset.displayName,
            routingLabel = currentCameraOutput.routingLabel,
        )
        onCameraDebugUpdate?.invoke(snap)
        val now = SystemClock.uptimeMillis()
        if (cameraDebugEnabled && (now - lastDebugLogMs >= 32L || !snap.active)) {
            lastDebugLogMs = now
            android.util.Log.d(
                "RE4CamDebug",
                String.format(
                    "active=%s pid=%d d=(%.1f,%.1f) sens=%.2f(%s) route=%s cam=(%.2f,%.2f) L=(%.2f,%.2f->%d,%d) R=(%.2f,%.2f->%d,%d)",
                    snap.active, snap.pointerId, snap.rawDxPx, snap.rawDyPx,
                    snap.sensitivity, snap.presetName, snap.routingLabel,
                    snap.camX, snap.camY,
                    snap.finalLeftX, snap.finalLeftY, snap.ds2LeftX, snap.ds2LeftY,
                    snap.finalRightX, snap.finalRightY, snap.ds2RightX, snap.ds2RightY,
                ),
            )
        }
    }

    private fun emitAction(action: Re4ControlAction, pressed: Boolean) {
        val keyCode = config.ps2KeyFor(action)
        padSink?.sendButton(keyCode, 0, pressed)
    }

    private fun handleEditTouch(event: MotionEvent): Boolean {
        val x = event.x
        val y = event.y
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val hitBtn = hitTestButton(x, y)
                if (hitBtn != null) {
                    editingAction = hitBtn.action
                    editingJoystick = false
                    selectedEditAction = hitBtn.action
                } else {
                    val jx = toScreenX(config.joystickCenterX)
                    val jy = toScreenY(config.joystickCenterY)
                    if (hypot(x - jx, y - jy) <= stickRadiusPx() * 1.15f) {
                        editingJoystick = true
                        editingAction = null
                        selectedEditAction = null
                    }
                }
                editLastX = x
                editLastY = y
            }

            MotionEvent.ACTION_MOVE -> {
                val dx = x - editLastX
                val dy = y - editLastY
                editLastX = x
                editLastY = y
                val act = editingAction
                if (act != null) {
                    val current = config.buttons.firstOrNull { it.action == act } ?: return true
                    val nx = toNormX(toScreenX(current.centerX) + dx)
                    val ny = toNormY(toScreenY(current.centerY) + dy)
                    config = config.withButtonUpdated(current.copy(centerX = nx, centerY = ny))
                    onConfigChanged?.invoke(config)
                } else if (editingJoystick) {
                    val nx = toNormX(toScreenX(config.joystickCenterX) + dx).coerceIn(0.06f, 0.35f)
                    val ny = toNormY(toScreenY(config.joystickCenterY) + dy).coerceIn(0.35f, 0.90f)
                    config = config.copy(joystickCenterX = nx, joystickCenterY = ny)
                    onConfigChanged?.invoke(config)
                }
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                editingAction = null
                editingJoystick = false
            }
        }
        invalidate()
        return true
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val alpha = (config.opacity.coerceIn(0.15f, 1f) * 255).toInt()

        // 1. Camera gesture zone visualization (subtle in play, clear in edit mode)
        zoneRect.set(
            toScreenX(config.cameraRegion.left),
            toScreenY(config.cameraRegion.top),
            toScreenX(config.cameraRegion.right),
            toScreenY(config.cameraRegion.bottom),
        )
        if (editMode) {
            zonePaint.color = Color.argb(38, 200, 155, 60)
            zoneStrokePaint.color = Color.argb(170, 200, 155, 60)
            canvas.drawRoundRect(zoneRect, 14f * density, 14f * density, zonePaint)
            canvas.drawRoundRect(zoneRect, 14f * density, 14f * density, zoneStrokePaint)
            btnSubPaint.color = Color.argb(220, 230, 195, 110)
            btnSubPaint.textSize = 12f * density
            canvas.drawText(
                "SWIPE CAMERA ZONE",
                zoneRect.centerX(),
                zoneRect.top + 22f * density,
                btnSubPaint,
            )
        } else if (cameraTouchActive) {
            cameraReticlePaint.color = Color.argb((alpha * 0.45f).toInt(), 200, 155, 60)
            canvas.drawCircle(cameraTrailX, cameraTrailY, 20f * density, cameraReticlePaint)
        }

        // 2. Left movement joystick
        val jBaseX = if (stickActive && config.joystickDynamic) stickOriginX else toScreenX(config.joystickCenterX)
        val jBaseY = if (stickActive && config.joystickDynamic) stickOriginY else toScreenY(config.joystickCenterY)
        val jThumbX = if (stickActive) stickThumbX else jBaseX
        val jThumbY = if (stickActive) stickThumbY else jBaseY
        val jRadius = stickRadiusPx()
        val jAlpha = if (stickActive || editMode) alpha else (alpha * 0.65f).toInt()

        stickBasePaint.color = Color.argb((jAlpha * 0.35f).toInt(), 12, 14, 18)
        stickRingPaint.color = if (editMode) {
            Color.argb(210, 200, 155, 60)
        } else {
            Color.argb(jAlpha, 210, 214, 220)
        }
        stickThumbPaint.color = if (stickActive) {
            Color.argb((jAlpha * 0.9f).toInt(), 180, 42, 42)
        } else {
            Color.argb((jAlpha * 0.72f).toInt(), 185, 190, 198)
        }
        canvas.drawCircle(jBaseX, jBaseY, jRadius, stickBasePaint)
        canvas.drawCircle(jBaseX, jBaseY, jRadius, stickRingPaint)
        canvas.drawCircle(jThumbX, jThumbY, jRadius * 0.42f, stickThumbPaint)

        // 3. Action buttons
        for (btn in visibleButtons()) {
            val bx = toScreenX(btn.centerX)
            val by = toScreenY(btn.centerY)
            val br = buttonRadiusPx(btn)
            val isActive = heldActions.contains(btn.action) ||
                (btn.action == Re4ControlAction.AIM && aimToggledOn)
            val isSelected = editMode && selectedEditAction == btn.action

            val isAccent = btn.action == Re4ControlAction.FIRE || btn.action == Re4ControlAction.AIM
            val bAlpha = if (isActive || editMode) min(255, (alpha * 1.25f).toInt()) else alpha

            btnFillPaint.color = when {
                isActive && btn.action == Re4ControlAction.FIRE -> Color.argb(bAlpha, 178, 30, 30)
                isActive && btn.action == Re4ControlAction.AIM -> Color.argb(bAlpha, 200, 148, 36)
                isActive -> Color.argb(bAlpha, 158, 27, 27)
                isAccent -> Color.argb((bAlpha * 0.50f).toInt(), 32, 18, 18)
                else -> Color.argb((bAlpha * 0.40f).toInt(), 14, 16, 20)
            }
            btnStrokePaint.color = when {
                isSelected -> Color.argb(255, 255, 214, 102)
                isActive && btn.action == Re4ControlAction.AIM -> Color.argb(255, 240, 195, 85)
                isAccent -> Color.argb(bAlpha, 205, 65, 65)
                else -> Color.argb((bAlpha * 0.9f).toInt(), 210, 214, 222)
            }
            canvas.drawCircle(bx, by, br, btnFillPaint)
            canvas.drawCircle(bx, by, br, btnStrokePaint)

            btnTextPaint.color = Color.argb(min(255, (bAlpha * 1.2f).toInt()), 242, 244, 248)
            btnTextPaint.textSize = (if (btn.action.defaultLabel.length >= 4) 10.5f else 13f) * density *
                (btn.radiusScale.coerceIn(0.75f, 1.3f))
            val textY = by - ((btnTextPaint.descent() + btnTextPaint.ascent()) / 2f) -
                if (br > 24f * density) 3f * density else 0f
            canvas.drawText(btn.action.defaultLabel, bx, textY, btnTextPaint)

            if (br > 24f * density) {
                btnSubPaint.color = Color.argb((bAlpha * 0.8f).toInt(), 200, 155, 60)
                btnSubPaint.textSize = 8.5f * density
                canvas.drawText(
                    Ps2PadKey.labelFor(config.ps2KeyFor(btn.action)),
                    bx,
                    by + br * 0.50f,
                    btnSubPaint,
                )
            }
        }
    }
}
