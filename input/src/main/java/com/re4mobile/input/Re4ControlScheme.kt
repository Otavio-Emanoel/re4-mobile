package com.re4mobile.input

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

enum class LayoutPresetId(val displayName: String) {
    RE4_TACTICAL("RE4 Tactical"),
    COMPACT("Compact"),
    CLASSIC_DS2("Classic DualShock"),
}

data class NormalizedRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
) {
    fun contains(nx: Float, ny: Float): Boolean =
        nx in left..right && ny in top..bottom
}

data class TouchButtonPlacement(
    val action: Re4ControlAction,
    val centerX: Float,   // normalized 0..1 within safe screen width
    val centerY: Float,   // normalized 0..1 within safe screen height
    val radiusScale: Float = 1.0f, // multiplier against base dp radius
    val visible: Boolean = true,
)

data class ControlLayoutConfig(
    val presetId: LayoutPresetId = LayoutPresetId.RE4_TACTICAL,
    val controlType: Re4ControlType = Re4ControlType.TYPE_A,
    val bindings: Map<Re4ControlAction, Int> = defaultBindingsFor(Re4ControlType.TYPE_A),
    val joystickCenterX: Float = 0.14f,
    val joystickCenterY: Float = 0.72f,
    val joystickScale: Float = 1.0f,
    val joystickDynamic: Boolean = true,
    val joystickDeadzone: Float = 0.14f,
    val joystickSensitivity: Float = 1.0f,
    val joystickEightWay: Boolean = false,
    val cameraRegion: NormalizedRect = NormalizedRect(0.42f, 0.10f, 1.0f, 0.98f),
    val cameraConfig: CameraGestureConfig = CameraGestureConfig(),
    val aimToggleMode: Boolean = true,
    val dragOnAimEnabled: Boolean = true,
    val showDpad: Boolean = false,
    val opacity: Float = 0.72f,
    val buttonGlobalScale: Float = 1.0f,
    val hapticsEnabled: Boolean = true,
    val buttons: List<TouchButtonPlacement> = defaultButtonsFor(LayoutPresetId.RE4_TACTICAL),
) {
    fun ps2KeyFor(action: Re4ControlAction): Int =
        bindings[action] ?: defaultBindingsFor(controlType)[action] ?: Ps2PadKey.CROSS

    fun withButtonUpdated(updated: TouchButtonPlacement): ControlLayoutConfig {
        val next = buttons.map { if (it.action == updated.action) updated else it }
        return copy(buttons = next)
    }

    fun toJson(): JSONObject = JSONObject().apply {
        put("presetId", presetId.name)
        put("controlType", controlType.name)
        put("joystickCenterX", joystickCenterX.toDouble())
        put("joystickCenterY", joystickCenterY.toDouble())
        put("joystickScale", joystickScale.toDouble())
        put("joystickDynamic", joystickDynamic)
        put("joystickDeadzone", joystickDeadzone.toDouble())
        put("joystickSensitivity", joystickSensitivity.toDouble())
        put("joystickEightWay", joystickEightWay)
        put("cameraRegion", JSONObject().apply {
            put("left", cameraRegion.left.toDouble())
            put("top", cameraRegion.top.toDouble())
            put("right", cameraRegion.right.toDouble())
            put("bottom", cameraRegion.bottom.toDouble())
        })
        put("cameraConfig", JSONObject().apply {
            put("mode", cameraConfig.mode.name)
            put("swipeTurnWhileWalking", cameraConfig.swipeTurnWhileWalking)
            put("sensitivityPreset", cameraConfig.sensitivityPreset.name)
            put("sensitivity", cameraConfig.sensitivity.toDouble())
            put("smoothing", cameraConfig.smoothing.toDouble())
            put("accelerationEnabled", cameraConfig.accelerationEnabled)
            put("antiDeadzone", cameraConfig.antiDeadzone.toDouble())
            put("minHoldMs", cameraConfig.minHoldMs.toDouble())
            put("invertX", cameraConfig.invertX)
            put("invertY", cameraConfig.invertY)
            put("releaseDecayFactor", cameraConfig.releaseDecayFactor.toDouble())
        })
        put("aimToggleMode", aimToggleMode)
        put("dragOnAimEnabled", dragOnAimEnabled)
        put("showDpad", showDpad)
        put("opacity", opacity.toDouble())
        put("buttonGlobalScale", buttonGlobalScale.toDouble())
        put("hapticsEnabled", hapticsEnabled)
        put("bindings", JSONObject().apply {
            bindings.forEach { (action, code) -> put(action.name, code) }
        })
        put("buttons", JSONArray().apply {
            buttons.forEach { b ->
                put(JSONObject().apply {
                    put("action", b.action.name)
                    put("centerX", b.centerX.toDouble())
                    put("centerY", b.centerY.toDouble())
                    put("radiusScale", b.radiusScale.toDouble())
                    put("visible", b.visible)
                })
            }
        })
    }

    companion object {
        fun fromJson(obj: JSONObject): ControlLayoutConfig {
            val preset = runCatching {
                LayoutPresetId.valueOf(obj.optString("presetId", LayoutPresetId.RE4_TACTICAL.name))
            }.getOrDefault(LayoutPresetId.RE4_TACTICAL)
            val cType = runCatching {
                Re4ControlType.valueOf(obj.optString("controlType", Re4ControlType.TYPE_A.name))
            }.getOrDefault(Re4ControlType.TYPE_A)
            val bindings = defaultBindingsFor(cType).toMutableMap()
            obj.optJSONObject("bindings")?.let { bObj ->
                Re4ControlAction.entries.forEach { act ->
                    if (bObj.has(act.name)) bindings[act] = bObj.getInt(act.name)
                }
            }
            val camObj = obj.optJSONObject("cameraConfig")
            val camCfg = if (camObj != null) {
                CameraGestureConfig(
                    mode = runCatching {
                        CameraMode.valueOf(camObj.optString("mode", CameraMode.RE4_SMART.name))
                    }.getOrDefault(CameraMode.RE4_SMART),
                    swipeTurnWhileWalking = camObj.optBoolean("swipeTurnWhileWalking", true),
                    sensitivityPreset = runCatching {
                        CameraSensitivityPreset.valueOf(
                            camObj.optString("sensitivityPreset", CameraSensitivityPreset.NORMAL.name)
                        )
                    }.getOrDefault(CameraSensitivityPreset.NORMAL),
                    sensitivity = camObj.optDouble("sensitivity", 1.00).toFloat().coerceIn(0.30f, 3.00f),
                    smoothing = camObj.optDouble("smoothing", 0.18).toFloat().coerceIn(0f, 0.70f),
                    accelerationEnabled = camObj.optBoolean("accelerationEnabled", true),
                    antiDeadzone = camObj.optDouble("antiDeadzone", 0.26).toFloat().coerceIn(0f, 0.45f),
                    minHoldMs = camObj.optDouble("minHoldMs", 42.0).toFloat().coerceIn(16f, 120f),
                    invertX = camObj.optBoolean("invertX", false),
                    invertY = camObj.optBoolean("invertY", false),
                    releaseDecayFactor = camObj.optDouble("releaseDecayFactor", 0.0).toFloat().coerceIn(0f, 0.85f),
                )
            } else CameraGestureConfig()

            val regObj = obj.optJSONObject("cameraRegion")
            val region = if (regObj != null) {
                NormalizedRect(
                    left = regObj.optDouble("left", 0.42).toFloat(),
                    top = regObj.optDouble("top", 0.10).toFloat(),
                    right = regObj.optDouble("right", 1.0).toFloat(),
                    bottom = regObj.optDouble("bottom", 0.98).toFloat(),
                )
            } else NormalizedRect(0.42f, 0.10f, 1.0f, 0.98f)

            val parsedButtons = mutableListOf<TouchButtonPlacement>()
            obj.optJSONArray("buttons")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val item = arr.optJSONObject(i) ?: continue
                    val act = runCatching { Re4ControlAction.valueOf(item.getString("action")) }.getOrNull() ?: continue
                    parsedButtons.add(
                        TouchButtonPlacement(
                            action = act,
                            centerX = item.optDouble("centerX", 0.8).toFloat().coerceIn(0.03f, 0.97f),
                            centerY = item.optDouble("centerY", 0.5).toFloat().coerceIn(0.05f, 0.95f),
                            radiusScale = item.optDouble("radiusScale", 1.0).toFloat().coerceIn(0.55f, 1.8f),
                            visible = item.optBoolean("visible", true),
                        )
                    )
                }
            }
            val finalButtons = if (parsedButtons.size >= 8) parsedButtons else defaultButtonsFor(preset)

            return ControlLayoutConfig(
                presetId = preset,
                controlType = cType,
                bindings = bindings,
                joystickCenterX = obj.optDouble("joystickCenterX", 0.14).toFloat().coerceIn(0.06f, 0.35f),
                joystickCenterY = obj.optDouble("joystickCenterY", 0.72).toFloat().coerceIn(0.35f, 0.90f),
                joystickScale = obj.optDouble("joystickScale", 1.0).toFloat().coerceIn(0.6f, 1.6f),
                joystickDynamic = obj.optBoolean("joystickDynamic", true),
                joystickDeadzone = obj.optDouble("joystickDeadzone", 0.14).toFloat().coerceIn(0.04f, 0.45f),
                joystickSensitivity = obj.optDouble("joystickSensitivity", 1.0).toFloat().coerceIn(0.4f, 2.0f),
                joystickEightWay = obj.optBoolean("joystickEightWay", false),
                cameraRegion = region,
                cameraConfig = camCfg,
                aimToggleMode = obj.optBoolean("aimToggleMode", true),
                dragOnAimEnabled = obj.optBoolean("dragOnAimEnabled", true),
                showDpad = obj.optBoolean("showDpad", false),
                opacity = obj.optDouble("opacity", 0.72).toFloat().coerceIn(0.15f, 1.0f),
                buttonGlobalScale = obj.optDouble("buttonGlobalScale", 1.0).toFloat().coerceIn(0.7f, 1.5f),
                hapticsEnabled = obj.optBoolean("hapticsEnabled", true),
                buttons = finalButtons,
            )
        }
    }
}

fun defaultButtonsFor(preset: LayoutPresetId): List<TouchButtonPlacement> = when (preset) {
    LayoutPresetId.RE4_TACTICAL -> listOf(
        TouchButtonPlacement(Re4ControlAction.FIRE, 0.89f, 0.70f, 1.25f),
        TouchButtonPlacement(Re4ControlAction.AIM, 0.87f, 0.43f, 1.15f),
        TouchButtonPlacement(Re4ControlAction.RUN_RELOAD, 0.77f, 0.80f, 1.00f),
        TouchButtonPlacement(Re4ControlAction.KNIFE, 0.76f, 0.56f, 0.95f),
        TouchButtonPlacement(Re4ControlAction.COMMAND, 0.91f, 0.21f, 0.78f),
        TouchButtonPlacement(Re4ControlAction.MAP, 0.80f, 0.18f, 0.76f),
        TouchButtonPlacement(Re4ControlAction.L2, 0.08f, 0.30f, 0.82f),
        TouchButtonPlacement(Re4ControlAction.R2, 0.18f, 0.30f, 0.82f),
        TouchButtonPlacement(Re4ControlAction.INVENTORY, 0.57f, 0.90f, 0.76f),
        TouchButtonPlacement(Re4ControlAction.OPTIONS, 0.43f, 0.90f, 0.76f),
        TouchButtonPlacement(Re4ControlAction.DPAD_UP, 0.24f, 0.50f, 0.72f),
        TouchButtonPlacement(Re4ControlAction.DPAD_DOWN, 0.24f, 0.70f, 0.72f),
        TouchButtonPlacement(Re4ControlAction.DPAD_LEFT, 0.18f, 0.60f, 0.72f),
        TouchButtonPlacement(Re4ControlAction.DPAD_RIGHT, 0.30f, 0.60f, 0.72f),
    )

    LayoutPresetId.COMPACT -> listOf(
        TouchButtonPlacement(Re4ControlAction.FIRE, 0.91f, 0.76f, 1.10f),
        TouchButtonPlacement(Re4ControlAction.AIM, 0.91f, 0.52f, 1.00f),
        TouchButtonPlacement(Re4ControlAction.RUN_RELOAD, 0.82f, 0.85f, 0.90f),
        TouchButtonPlacement(Re4ControlAction.KNIFE, 0.82f, 0.63f, 0.88f),
        TouchButtonPlacement(Re4ControlAction.COMMAND, 0.93f, 0.28f, 0.70f),
        TouchButtonPlacement(Re4ControlAction.MAP, 0.84f, 0.28f, 0.70f),
        TouchButtonPlacement(Re4ControlAction.L2, 0.07f, 0.36f, 0.72f),
        TouchButtonPlacement(Re4ControlAction.R2, 0.16f, 0.36f, 0.72f),
        TouchButtonPlacement(Re4ControlAction.INVENTORY, 0.56f, 0.92f, 0.68f),
        TouchButtonPlacement(Re4ControlAction.OPTIONS, 0.44f, 0.92f, 0.68f),
        TouchButtonPlacement(Re4ControlAction.DPAD_UP, 0.22f, 0.52f, 0.65f),
        TouchButtonPlacement(Re4ControlAction.DPAD_DOWN, 0.22f, 0.70f, 0.65f),
        TouchButtonPlacement(Re4ControlAction.DPAD_LEFT, 0.16f, 0.61f, 0.65f),
        TouchButtonPlacement(Re4ControlAction.DPAD_RIGHT, 0.28f, 0.61f, 0.65f),
    )

    LayoutPresetId.CLASSIC_DS2 -> listOf(
        TouchButtonPlacement(Re4ControlAction.FIRE, 0.84f, 0.80f, 1.00f),
        TouchButtonPlacement(Re4ControlAction.RUN_RELOAD, 0.76f, 0.66f, 1.00f),
        TouchButtonPlacement(Re4ControlAction.MAP, 0.84f, 0.52f, 1.00f),
        TouchButtonPlacement(Re4ControlAction.COMMAND, 0.92f, 0.66f, 1.00f),
        TouchButtonPlacement(Re4ControlAction.AIM, 0.88f, 0.27f, 0.96f),
        TouchButtonPlacement(Re4ControlAction.R2, 0.77f, 0.27f, 0.88f),
        TouchButtonPlacement(Re4ControlAction.KNIFE, 0.12f, 0.27f, 0.96f),
        TouchButtonPlacement(Re4ControlAction.L2, 0.23f, 0.27f, 0.88f),
        TouchButtonPlacement(Re4ControlAction.INVENTORY, 0.57f, 0.90f, 0.74f),
        TouchButtonPlacement(Re4ControlAction.OPTIONS, 0.43f, 0.90f, 0.74f),
        TouchButtonPlacement(Re4ControlAction.DPAD_UP, 0.14f, 0.46f, 0.74f),
        TouchButtonPlacement(Re4ControlAction.DPAD_DOWN, 0.14f, 0.66f, 0.74f),
        TouchButtonPlacement(Re4ControlAction.DPAD_LEFT, 0.08f, 0.56f, 0.74f),
        TouchButtonPlacement(Re4ControlAction.DPAD_RIGHT, 0.20f, 0.56f, 0.74f),
    )
}

class ControlLayoutStore(context: Context) {
    private val prefs = context.getSharedPreferences("re4_controls", Context.MODE_PRIVATE)

    fun load(): ControlLayoutConfig {
        val raw = prefs.getString("layout_json", null) ?: return ControlLayoutConfig()
        return runCatching { ControlLayoutConfig.fromJson(JSONObject(raw)) }
            .getOrDefault(ControlLayoutConfig())
    }

    fun save(config: ControlLayoutConfig) {
        prefs.edit().putString("layout_json", config.toJson().toString()).apply()
    }

    fun reset(): ControlLayoutConfig {
        val defaults = ControlLayoutConfig()
        save(defaults)
        return defaults
    }
}
