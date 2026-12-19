package com.re4mobile.app

import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.ComposeView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.re4mobile.emulator.EmulatorEngine
import com.re4mobile.emulator.PerfTelemetry
import com.re4mobile.input.ControlLayoutStore
import com.re4mobile.input.Ps2PadKey
import com.re4mobile.input.TouchOverlayView
import com.re4mobile.ui.InGamePauseOverlay
import com.re4mobile.ui.Re4Theme

class GameActivity : ComponentActivity(), SurfaceHolder.Callback {

    companion object {
        const val EXTRA_ISO_PATH = "iso_path"
        const val EXTRA_AUTO_LOAD = "auto_load"
        const val EXTRA_CAMERA_DEBUG = "camera_debug"
    }

    private lateinit var engine: EmulatorEngine
    private lateinit var controlStore: ControlLayoutStore
    private lateinit var surfaceView: SurfaceView
    private lateinit var touchOverlay: TouchOverlayView
    private lateinit var hudView: TextView
    private lateinit var cameraDebugView: TextView
    private lateinit var pauseButton: TextView

    private val isPausedOverlay = mutableStateOf(false)
    private val statusMessage = mutableStateOf<String?>(null)
    private val hudEnabled = mutableStateOf(true)
    private val audioMuted = mutableStateOf(false)

    private val mainHandler = Handler(Looper.getMainLooper())
    private var gameBooted = false
    private var isoPath: String = ""
    private var autoLoadState = false

    private val hudUpdater = object : Runnable {
        override fun run() {
            if (hudEnabled.value && !isPausedOverlay.value) {
                val s = PerfTelemetry.sample(this@GameActivity)
                val tempStr = if (s.cpuTempC.isNaN()) "" else " · ${s.cpuTempC.toInt()}°C"
                hudView.text = String.format(
                    "%.1f FPS · %.0f%% · %.1fms · CPU %.0f%% GS %.0f%% GPU %.0f%%%s",
                    s.fps,
                    s.speedPercent,
                    s.frameTimeMs,
                    s.cpuUsage,
                    s.gsUsage,
                    s.gpuUsage,
                    tempStr,
                )
                hudView.visibility = View.VISIBLE
            } else {
                hudView.visibility = View.GONE
            }
            mainHandler.postDelayed(this, 750L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        hideSystemBars()

        engine = EmulatorEngine.get(this)
        controlStore = ControlLayoutStore(this)
        val settings = engine.settingsStore.load()
        hudEnabled.value = settings.showPerfHud
        audioMuted.value = settings.audioMuted

        isoPath = intent.getStringExtra(EXTRA_ISO_PATH).orEmpty()
        autoLoadState = intent.getBooleanExtra(EXTRA_AUTO_LOAD, false)

        val root = FrameLayout(this).apply {
            setBackgroundColor(Color.BLACK)
        }

        // 1. Native PS2 Rendering Surface
        surfaceView = SurfaceView(this)
        surfaceView.holder.addCallback(this)
        root.addView(
            surfaceView,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
            ),
        )

        // 2. Low-latency Custom Touchscreen Overlay
        touchOverlay = TouchOverlayView(this).apply {
            padSink = engine.padSink
            config = controlStore.load()
            onConfigChanged = { updated -> controlStore.save(updated) }
        }
        root.addView(
            touchOverlay,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
            ),
        )

        // 3. Compact Performance HUD (Top-left)
        val density = resources.displayMetrics.density
        hudView = TextView(this).apply {
            setTextColor(Color.parseColor("#FFE0BA63"))
            setBackgroundColor(Color.argb(145, 10, 11, 14))
            textSize = 11f
            setPadding((10 * density).toInt(), (4 * density).toInt(), (10 * density).toInt(), (4 * density).toInt())
            text = "Booting PS2 engine…"
        }
        root.addView(
            hudView,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.TOP or Gravity.START,
            ).apply {
                setMargins((18 * density).toInt(), (10 * density).toInt(), 0, 0)
            },
        )

        // 3b. Optional Camera Gesture Debug Overlay (off by default; toggle in Settings)
        val camDebugOn = settings.showCameraDebugHud || intent.getBooleanExtra(EXTRA_CAMERA_DEBUG, false)
        cameraDebugView = TextView(this).apply {
            setTextColor(Color.parseColor("#FF9BE7A8"))
            setBackgroundColor(Color.argb(170, 8, 12, 10))
            textSize = 9.5f
            setPadding((8 * density).toInt(), (4 * density).toInt(), (8 * density).toInt(), (4 * density).toInt())
            visibility = if (camDebugOn) View.VISIBLE else View.GONE
            text = "CAM IDLE | L=(127,127) R=(127,127)"
        }
        root.addView(
            cameraDebugView,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.TOP or Gravity.END,
            ).apply {
                setMargins(0, (10 * density).toInt(), (18 * density).toInt(), 0)
            },
        )
        touchOverlay.cameraDebugEnabled = camDebugOn
        touchOverlay.onCameraDebugUpdate = { snap ->
            if (camDebugOn) {
                cameraDebugView.text = String.format(
                    "CAM %s pid=%d | d=(%.0f,%.0f) | %.2fx %s\n%s | cam=(%.2f,%.2f) | L=%d,%d R=%d,%d",
                    if (snap.active) "ACT" else "IDLE",
                    snap.pointerId,
                    snap.rawDxPx,
                    snap.rawDyPx,
                    snap.sensitivity,
                    snap.presetName,
                    snap.routingLabel,
                    snap.camX,
                    snap.camY,
                    snap.ds2LeftX,
                    snap.ds2LeftY,
                    snap.ds2RightX,
                    snap.ds2RightY,
                )
            }
        }

        // 4. Compact Pause / Done Edit Trigger (Top-center/right)
        pauseButton = TextView(this).apply {
            text = "❚❚"
            setTextColor(Color.parseColor("#FFECEEF2"))
            setBackgroundColor(Color.argb(165, 22, 24, 30))
            textSize = 13f
            gravity = Gravity.CENTER
            val pad = (12 * density).toInt()
            setPadding(pad, (6 * density).toInt(), pad, (6 * density).toInt())
            setOnClickListener {
                if (touchOverlay.editMode) {
                    touchOverlay.editMode = false
                    controlStore.save(touchOverlay.config)
                    text = "❚❚"
                } else {
                    openPauseMenu()
                }
            }
        }
        root.addView(
            pauseButton,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.TOP or Gravity.CENTER_HORIZONTAL,
            ).apply {
                setMargins(0, (10 * density).toInt(), 0, 0)
            },
        )

        // 5. Compose Pause Overlay (hidden unless paused)
        val composePause = ComposeView(this).apply {
            setContent {
                Re4Theme {
                    if (isPausedOverlay.value) {
                        InGamePauseOverlay(
                            hudEnabled = hudEnabled.value,
                            audioMuted = audioMuted.value,
                            statusMessage = statusMessage.value,
                            onResume = { closePauseMenu() },
                            onQuickSave = {
                                val res = engine.saveManager.saveToSlot(1)
                                statusMessage.value = if (res.isSuccess) "Saved to Slot 1" else res.exceptionOrNull()?.message
                            },
                            onQuickLoad = {
                                val res = engine.saveManager.loadFromSlot(1)
                                statusMessage.value = if (res.isSuccess) "Loaded Slot 1" else res.exceptionOrNull()?.message
                                if (res.isSuccess) closePauseMenu()
                            },
                            onToggleHud = {
                                hudEnabled.value = !hudEnabled.value
                                val updated = engine.settingsStore.load().copy(showPerfHud = hudEnabled.value)
                                engine.settingsStore.save(updated)
                            },
                            onToggleMute = {
                                audioMuted.value = !audioMuted.value
                                val updated = engine.settingsStore.load().copy(audioMuted = audioMuted.value)
                                engine.settingsStore.save(updated)
                                engine.applySettings(updated)
                            },
                            onToggleEditLayout = {
                                closePauseMenu()
                                touchOverlay.editMode = true
                                pauseButton.text = "DONE"
                            },
                            onSaveAndExit = {
                                engine.stopGame(saveAutoFirst = true)
                                finish()
                            },
                        )
                    }
                }
            }
        }
        root.addView(
            composePause,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
            ),
        )

        setContentView(root)
        engine.ensureInitialized()
        mainHandler.post(hudUpdater)
    }

    private fun openPauseMenu() {
        touchOverlay.releaseAllInputs()
        engine.pauseGame()
        statusMessage.value = null
        isPausedOverlay.value = true
    }

    private fun closePauseMenu() {
        isPausedOverlay.value = false
        statusMessage.value = null
        engine.resumeGame()
        hideSystemBars()
    }

    override fun surfaceCreated(holder: SurfaceHolder) {
        engine.onSurfaceCreated()
    }

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
        val refreshRate = display?.refreshRate ?: 60f
        engine.onSurfaceChanged(holder.surface, width, height, refreshRate)
        if (!gameBooted && isoPath.isNotBlank()) {
            gameBooted = true
            val res = engine.bootGame(isoPath, autoLoadState = autoLoadState)
            res.onFailure { err ->
                statusMessage.value = err.message ?: "Failed to boot game."
                isPausedOverlay.value = true
            }
        }
    }

    override fun surfaceDestroyed(holder: SurfaceHolder) {
        engine.onSurfaceDestroyed()
    }

    override fun onPause() {
        super.onPause()
        touchOverlay.releaseAllInputs()
        engine.setAppBackgrounded(true)
        engine.pauseGame()
    }

    override fun onResume() {
        super.onResume()
        hideSystemBars()
        engine.setAppBackgrounded(false)
        if (!isPausedOverlay.value) {
            engine.resumeGame()
        }
    }

    override fun onDestroy() {
        mainHandler.removeCallbacks(hudUpdater)
        touchOverlay.releaseAllInputs()
        if (isFinishing) {
            engine.stopGame(saveAutoFirst = true)
        }
        super.onDestroy()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (touchOverlay.editMode) {
            touchOverlay.editMode = false
            controlStore.save(touchOverlay.config)
            pauseButton.text = "❚❚"
        } else if (isPausedOverlay.value) {
            closePauseMenu()
        } else {
            openPauseMenu()
        }
    }

    // --- Physical Gamepad Passthrough ---
    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        val ps2Key = mapAndroidGamepadKey(keyCode) ?: return super.onKeyDown(keyCode, event)
        if (event.repeatCount == 0) engine.padSink.sendButton(ps2Key, 0, true)
        return true
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean {
        val ps2Key = mapAndroidGamepadKey(keyCode) ?: return super.onKeyUp(keyCode, event)
        engine.padSink.sendButton(ps2Key, 0, false)
        return true
    }

    override fun onGenericMotionEvent(event: MotionEvent): Boolean {
        if ((event.source and InputDevice.SOURCE_JOYSTICK) != InputDevice.SOURCE_JOYSTICK) {
            return super.onGenericMotionEvent(event)
        }
        if (event.action == MotionEvent.ACTION_MOVE) {
            val lx = event.getAxisValue(MotionEvent.AXIS_X)
            val ly = event.getAxisValue(MotionEvent.AXIS_Y)
            val rx = event.getAxisValue(MotionEvent.AXIS_Z)
            val ry = event.getAxisValue(MotionEvent.AXIS_RZ)
            com.re4mobile.input.VirtualJoystickMath.emitLeftStick(
                engine.padSink,
                com.re4mobile.input.AnalogAxes(deadzoneFilter(lx), deadzoneFilter(ly)),
            )
            com.re4mobile.input.VirtualJoystickMath.emitRightStick(
                engine.padSink,
                com.re4mobile.input.AnalogAxes(deadzoneFilter(rx), deadzoneFilter(ry)),
            )
            return true
        }
        return super.onGenericMotionEvent(event)
    }

    private fun deadzoneFilter(v: Float): Float = if (kotlin.math.abs(v) < 0.12f) 0f else v

    private fun mapAndroidGamepadKey(keyCode: Int): Int? = when (keyCode) {
        KeyEvent.KEYCODE_BUTTON_A -> Ps2PadKey.CROSS
        KeyEvent.KEYCODE_BUTTON_B -> Ps2PadKey.CIRCLE
        KeyEvent.KEYCODE_BUTTON_X -> Ps2PadKey.SQUARE
        KeyEvent.KEYCODE_BUTTON_Y -> Ps2PadKey.TRIANGLE
        KeyEvent.KEYCODE_BUTTON_L1 -> Ps2PadKey.L1
        KeyEvent.KEYCODE_BUTTON_R1 -> Ps2PadKey.R1
        KeyEvent.KEYCODE_BUTTON_L2 -> Ps2PadKey.L2
        KeyEvent.KEYCODE_BUTTON_R2 -> Ps2PadKey.R2
        KeyEvent.KEYCODE_BUTTON_THUMBL -> Ps2PadKey.L3
        KeyEvent.KEYCODE_BUTTON_THUMBR -> Ps2PadKey.R3
        KeyEvent.KEYCODE_BUTTON_START -> Ps2PadKey.START
        KeyEvent.KEYCODE_BUTTON_SELECT -> Ps2PadKey.SELECT
        KeyEvent.KEYCODE_DPAD_UP -> Ps2PadKey.DPAD_UP
        KeyEvent.KEYCODE_DPAD_DOWN -> Ps2PadKey.DPAD_DOWN
        KeyEvent.KEYCODE_DPAD_LEFT -> Ps2PadKey.DPAD_LEFT
        KeyEvent.KEYCODE_DPAD_RIGHT -> Ps2PadKey.DPAD_RIGHT
        else -> null
    }

    private fun hideSystemBars() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
    }
}
