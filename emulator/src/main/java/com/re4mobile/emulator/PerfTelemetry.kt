package com.re4mobile.emulator

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import kr.co.iefriends.pcsx2.NativeApp
import java.io.File

data class PerfStats(
    val fps: Float = 0f,
    val internalFps: Float = 0f,
    val vps: Float = 0f,
    val speedPercent: Float = 0f,
    val frameTimeMs: Float = 0f,
    val cpuUsage: Float = 0f,
    val gsUsage: Float = 0f,
    val gpuUsage: Float = 0f,
    val cpuTempC: Float = Float.NaN,
    val batteryTempC: Float = Float.NaN,
)

object PerfTelemetry {

    fun sample(context: Context): PerfStats {
        val active = runCatching { NativeApp.hasActiveVM() }.getOrDefault(false)
        val cpuTemp = readCpuTempC()
        val battTemp = readBatteryTempC(context)

        if (!active) {
            return PerfStats(cpuTempC = cpuTemp, batteryTempC = battTemp)
        }

        val fps = runCatching { NativeApp.getFPS() }.getOrDefault(0f)
        val iFps = runCatching { NativeApp.getInternalFPS() }.getOrDefault(0f)
        val vps = runCatching { NativeApp.getVPS() }.getOrDefault(0f)
        val speed = runCatching { NativeApp.getEmuSpeedPercent() }.getOrDefault(0f)
        val frameMs = runCatching { NativeApp.getAverageFrameTime() }.getOrDefault(0f)
        val cpu = runCatching { NativeApp.getCpuThreadUsage() }.getOrDefault(0f)
        val gs = runCatching { NativeApp.getGsThreadUsage() }.getOrDefault(0f)
        val gpu = runCatching { NativeApp.getGpuUsage() }.getOrDefault(0f)

        runCatching {
            NativeApp.setThermals(
                if (cpuTemp.isNaN()) -1f else cpuTemp,
                -1f,
                if (battTemp.isNaN()) -1f else battTemp,
                false,
            )
        }

        return PerfStats(
            fps = fps,
            internalFps = iFps,
            vps = vps,
            speedPercent = speed,
            frameTimeMs = frameMs,
            cpuUsage = cpu,
            gsUsage = gs,
            gpuUsage = gpu,
            cpuTempC = cpuTemp,
            batteryTempC = battTemp,
        )
    }

    private fun readCpuTempC(): Float {
        return runCatching {
            val dir = File("/sys/class/thermal")
            val zones = dir.listFiles { f -> f.name.startsWith("thermal_zone") } ?: return Float.NaN
            for (z in zones) {
                val type = File(z, "type").takeIf { it.canRead() }?.readText()?.trim().orEmpty()
                if (type.startsWith("cpuss") || type.startsWith("cpu-1-4") || type.startsWith("soc")) {
                    val raw = File(z, "temp").takeIf { it.canRead() }?.readText()?.trim()?.toFloatOrNull()
                    if (raw != null && raw > 0f) {
                        return if (raw > 1000f) raw / 1000f else raw
                    }
                }
            }
            Float.NaN
        }.getOrDefault(Float.NaN)
    }

    private fun readBatteryTempC(context: Context): Float {
        return runCatching {
            val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            val tenths = intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -1) ?: -1
            if (tenths > 0) tenths / 10f else Float.NaN
        }.getOrDefault(Float.NaN)
    }
}
