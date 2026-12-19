package com.re4mobile.emulator

import android.content.Context
import org.json.JSONObject

enum class GraphicsBackend(val displayName: String, val pcsx2Value: Int) {
    VULKAN("Vulkan (Recommended)", 14),
    OPENGL_ES("OpenGL ES 3.2", 12),
    SOFTWARE("Software (Slow / Debug)", 13),
}

enum class AspectRatioOption(val displayName: String, val pcsx2Enum: Int) {
    STRETCH("Stretch to Screen", 0),
    AUTO("Auto (4:3 / 3:2)", 1),
    STANDARD_4_3("4:3 Original", 2),
    WIDESCREEN_16_9("16:9 Widescreen", 3),
}

data class EmulatorSettings(
    val backend: GraphicsBackend = GraphicsBackend.VULKAN,
    val upscaleMultiplier: Float = 1.5f,
    val aspectRatio: AspectRatioOption = AspectRatioOption.WIDESCREEN_16_9,
    val frameLimitEnabled: Boolean = true,
    val fpsCap: Int = 60,
    val vsyncEnabled: Boolean = false,
    val audioVolume: Int = 100,
    val audioMuted: Boolean = false,
    val adpfEnabled: Boolean = true,
    val instantVu1: Boolean = true,
    val widescreenPatchesEnabled: Boolean = true,
    val showPerfHud: Boolean = true,
    val lastGamePath: String = "",
    val lastBiosPath: String = "",
    val gameRumbleEnabled: Boolean = true,
    val showCameraDebugHud: Boolean = false,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("backend", backend.name)
        put("upscaleMultiplier", upscaleMultiplier.toDouble())
        put("aspectRatio", aspectRatio.name)
        put("frameLimitEnabled", frameLimitEnabled)
        put("fpsCap", fpsCap)
        put("vsyncEnabled", vsyncEnabled)
        put("audioVolume", audioVolume)
        put("audioMuted", audioMuted)
        put("adpfEnabled", adpfEnabled)
        put("instantVu1", instantVu1)
        put("widescreenPatchesEnabled", widescreenPatchesEnabled)
        put("showPerfHud", showPerfHud)
        put("lastGamePath", lastGamePath)
        put("lastBiosPath", lastBiosPath)
        put("gameRumbleEnabled", gameRumbleEnabled)
        put("showCameraDebugHud", showCameraDebugHud)
    }

    companion object {
        val allowedScales = listOf(1.0f, 1.5f, 2.0f, 2.5f, 3.0f)

        fun fromJson(obj: JSONObject): EmulatorSettings = EmulatorSettings(
            backend = runCatching {
                GraphicsBackend.valueOf(obj.optString("backend", GraphicsBackend.VULKAN.name))
            }.getOrDefault(GraphicsBackend.VULKAN),
            upscaleMultiplier = obj.optDouble("upscaleMultiplier", 1.5).toFloat().coerceIn(1.0f, 3.0f),
            aspectRatio = runCatching {
                AspectRatioOption.valueOf(obj.optString("aspectRatio", AspectRatioOption.WIDESCREEN_16_9.name))
            }.getOrDefault(AspectRatioOption.WIDESCREEN_16_9),
            frameLimitEnabled = obj.optBoolean("frameLimitEnabled", true),
            fpsCap = obj.optInt("fpsCap", 60).coerceIn(30, 120),
            vsyncEnabled = obj.optBoolean("vsyncEnabled", false),
            audioVolume = obj.optInt("audioVolume", 100).coerceIn(0, 100),
            audioMuted = obj.optBoolean("audioMuted", false),
            adpfEnabled = obj.optBoolean("adpfEnabled", true),
            instantVu1 = obj.optBoolean("instantVu1", true),
            widescreenPatchesEnabled = obj.optBoolean("widescreenPatchesEnabled", true),
            showPerfHud = obj.optBoolean("showPerfHud", true),
            lastGamePath = obj.optString("lastGamePath", ""),
            lastBiosPath = obj.optString("lastBiosPath", ""),
            gameRumbleEnabled = obj.optBoolean("gameRumbleEnabled", true),
            showCameraDebugHud = obj.optBoolean("showCameraDebugHud", false),
        )
    }
}

class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("re4_emulator_settings", Context.MODE_PRIVATE)

    fun load(): EmulatorSettings {
        val raw = prefs.getString("settings_json", null) ?: return EmulatorSettings()
        return runCatching { EmulatorSettings.fromJson(JSONObject(raw)) }
            .getOrDefault(EmulatorSettings())
    }

    fun save(settings: EmulatorSettings) {
        prefs.edit().putString("settings_json", settings.toJson().toString()).apply()
    }
}
