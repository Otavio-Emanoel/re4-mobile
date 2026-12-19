package com.re4mobile.emulator

import android.content.Context
import android.net.Uri
import android.os.StatFs
import android.util.Log
import android.view.Surface
import com.armsx2.BiosInfo
import com.re4mobile.input.PadSink
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kr.co.iefriends.pcsx2.NativeApp
import java.io.File
import java.io.FileOutputStream

enum class EngineState {
    UNINITIALIZED,
    READY,
    BOOTING,
    RUNNING,
    PAUSED,
    STOPPING,
    ERROR,
}

/**
 * Thread-safe orchestrator wrapping ARMSX2 3.0.4 (libemucore.so).
 */
class EmulatorEngine private constructor(private val appContext: Context) {

    val dataRoot: File = appContext.getExternalFilesDir(null) ?: appContext.filesDir
    val biosDir: File = File(dataRoot, "bios")
    val gamesDir: File = File(dataRoot, "games")
    val resourcesDir: File = File(dataRoot, "resources")

    val settingsStore = SettingsStore(appContext)
    val saveManager = SaveManager(dataRoot)

    private val _state = MutableStateFlow(EngineState.UNINITIALIZED)
    val state: StateFlow<EngineState> = _state.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    private val _currentGameSerial = MutableStateFlow<String?>(null)
    val currentGameSerial: StateFlow<String?> = _currentGameSerial.asStateFlow()

    @Volatile
    private var initialized = false

    @Volatile
    private var vmThread: Thread? = null

    val padSink: PadSink = object : PadSink {
        override fun sendButton(keyCode: Int, range: Int, pressed: Boolean) {
            if (initialized && NativeApp.hasActiveVM()) {
                NativeApp.setPadButton(keyCode, range, pressed)
            }
        }

        override fun resetAll() {
            if (initialized && NativeApp.hasActiveVM()) {
                NativeApp.resetKeyStatus()
            }
        }
    }

    @Synchronized
    fun ensureInitialized(): Result<Unit> {
        if (initialized) return Result.success(Unit)
        return runCatching {
            biosDir.mkdirs()
            gamesDir.mkdirs()
            saveManager.ensureDirectories()
            extractAssetsIfNeeded()

            NativeApp.setPausedListener { paused ->
                if (_state.value != EngineState.STOPPING) {
                    _state.value = if (paused) EngineState.PAUSED else EngineState.RUNNING
                }
            }

            NativeApp.initializeOnce(appContext, dataRoot.absolutePath, biosDir.absolutePath)
            NativeApp.setFreeSoftwareNotice(false)
            initialized = true
            applySettings(settingsStore.load())
            saveManager.ensureDefaultMemoryCard()
            _lastError.value = null
            _state.value = EngineState.READY
            Log.i(TAG, "ARMSX2 initialized dataRoot=${dataRoot.absolutePath} biosDir=${biosDir.absolutePath}")
            Unit
        }.onFailure { err ->
            Log.e(TAG, "Failed to initialize ARMSX2 core", err)
            _lastError.value = err.message ?: "Failed to initialize PS2 engine."
            _state.value = EngineState.ERROR
        }
    }

    fun applySettings(settings: EmulatorSettings) {
        if (!initialized) return
        NativeApp.sRumbleEnabled = settings.gameRumbleEnabled
        NativeApp.setPadVibration(settings.gameRumbleEnabled)

        NativeApp.setSetting("EmuCore/GS", "Renderer", "int", settings.backend.pcsx2Value.toString())
        when (settings.backend) {
            GraphicsBackend.VULKAN -> NativeApp.renderVulkan()
            GraphicsBackend.OPENGL_ES -> NativeApp.renderOpenGL()
            GraphicsBackend.SOFTWARE -> NativeApp.renderSoftware()
        }

        NativeApp.setSetting("EmuCore/GS", "upscale_multiplier", "float", settings.upscaleMultiplier.toString())
        NativeApp.renderUpscalemultiplier(settings.upscaleMultiplier)
        NativeApp.setAspectRatio(settings.aspectRatio.pcsx2Enum)
        NativeApp.setFmvAspectRatio(0)
        NativeApp.setSetting("EmuCore/GS", "VsyncEnable", "bool", settings.vsyncEnabled.toString())
        NativeApp.setSetting("EmuCore", "EnablePatches", "bool", settings.widescreenPatchesEnabled.toString())
        NativeApp.setSetting("EmuCore/GS", "FrameLimitEnable", "bool", settings.frameLimitEnabled.toString())
        NativeApp.speedhackLimitermode(if (settings.frameLimitEnabled) 0 else 1)
        NativeApp.setFpsCap(settings.fpsCap)
        NativeApp.setInstantVU1(settings.instantVu1)
        NativeApp.setAudioVolume(settings.audioVolume)
        NativeApp.setAudioMuted(settings.audioMuted)
        NativeApp.setAdpfEnabled(settings.adpfEnabled)
        NativeApp.commitSettings()
    }

    fun onSurfaceCreated() {
        if (initialized) NativeApp.onNativeSurfaceCreated()
    }

    fun onSurfaceChanged(surface: Surface, width: Int, height: Int, refreshRateHz: Float) {
        if (!initialized) return
        NativeApp.setDisplayRefreshRate(refreshRateHz)
        NativeApp.onNativeSurfaceChanged(surface, width, height)
    }

    fun onSurfaceDestroyed() {
        if (initialized) NativeApp.onNativeSurfaceDestroyed()
    }

    fun bootGame(isoPath: String, autoLoadState: Boolean = false): Result<Unit> {
        ensureInitialized().getOrElse { return Result.failure(it) }
        val file = File(isoPath)
        when (val validation = GameFileValidator.validateGameFile(file)) {
            is GameValidationResult.Invalid -> {
                _lastError.value = validation.reason
                return Result.failure(IllegalArgumentException(validation.reason))
            }
            is GameValidationResult.Valid -> {
                if (findValidBiosFiles().isEmpty()) {
                    val msg = "No valid PS2 BIOS found in ${biosDir.absolutePath}. Import a legally dumped BIOS first."
                    _lastError.value = msg
                    return Result.failure(IllegalStateException(msg))
                }
            }
        }

        if (NativeApp.hasActiveVM()) {
            stopGame()
        }

        applySettings(settingsStore.load())
        _lastError.value = null
        _state.value = EngineState.BOOTING

        val t = Thread({
            Log.i(TAG, "Starting VM thread for $isoPath (autoLoad=$autoLoadState)")
            val ok = runCatching { NativeApp.runVMThread(isoPath) }.getOrElse { err ->
                Log.e(TAG, "runVMThread threw", err)
                false
            }
            Log.i(TAG, "VM thread exited ok=$ok")
            if (!ok && _state.value == EngineState.BOOTING) {
                _lastError.value = "PS2 VM failed to boot $isoPath. Check BIOS and image integrity."
                _state.value = EngineState.ERROR
            } else if (_state.value != EngineState.ERROR) {
                _state.value = EngineState.READY
            }
            _currentGameSerial.value = null
        }, "re4-ps2-vm")
        vmThread = t
        t.start()

        // Background metadata poller to detect serial once VM initializes
        Thread({
            for (i in 0 until 40) {
                Thread.sleep(250)
                if (!NativeApp.hasActiveVM()) continue
                val serial = runCatching { NativeApp.getGameSerial() }.getOrNull()
                if (!serial.isNullOrBlank()) {
                    _currentGameSerial.value = serial
                    if (_state.value == EngineState.BOOTING) {
                        _state.value = EngineState.RUNNING
                    }
                    if (autoLoadState && runCatching { NativeApp.hasAutosaveState() }.getOrDefault(false)) {
                        Thread.sleep(600)
                        saveManager.loadAutosave()
                    }
                    break
                }
            }
        }, "re4-vm-meta").start()

        return Result.success(Unit)
    }

    fun pauseGame() {
        if (initialized && NativeApp.hasActiveVM()) {
            NativeApp.pause()
            _state.value = EngineState.PAUSED
        }
    }

    fun resumeGame() {
        if (initialized && NativeApp.hasActiveVM()) {
            NativeApp.resume()
            _state.value = EngineState.RUNNING
        }
    }

    fun setAppBackgrounded(backgrounded: Boolean) {
        if (initialized) NativeApp.setAppBackgrounded(backgrounded)
    }

    fun stopGame(saveAutoFirst: Boolean = false) {
        if (!initialized || !NativeApp.hasActiveVM()) return
        _state.value = EngineState.STOPPING
        if (saveAutoFirst) {
            runCatching { saveManager.saveAutosave() }
        }
        runCatching { NativeApp.shutdown() }
        vmThread?.let { t ->
            runCatching { t.join(4000) }
        }
        vmThread = null
        _state.value = EngineState.READY
    }

    fun findDiscImages(): List<File> {
        if (!gamesDir.isDirectory) return emptyList()
        return gamesDir.listFiles()
            ?.filter {
                it.isFile && (it.extension.equals("iso", true) || it.extension.equals("chd", true))
            }
            ?.sortedBy { it.name }
            .orEmpty()
    }

    fun findValidBiosFiles(): List<File> {
        if (!biosDir.isDirectory) return emptyList()
        return biosDir.listFiles()
            ?.filter {
                it.isFile && (it.extension.equals("bin", true) || it.extension.equals("rom", true)) &&
                    GameFileValidator.validateBiosFile(it) is BiosValidationResult.Valid
            }
            ?.sortedBy { it.name }
            .orEmpty()
    }

    fun inspectBiosFile(file: File): BiosInfo? {
        if (!initialized) return null
        return runCatching {
            val pfd = appContext.contentResolver.openFileDescriptor(Uri.fromFile(file), "r") ?: return null
            val fd = pfd.detachFd()
            if (NativeApp.isPs1BiosFromFd(fd)) {
                return null
            }
            val pfd2 = appContext.contentResolver.openFileDescriptor(Uri.fromFile(file), "r") ?: return null
            NativeApp.getBiosInfoFromFd(pfd2.detachFd())
        }.getOrNull()
    }

    fun importBiosFromUri(uri: Uri, targetName: String): Result<File> {
        biosDir.mkdirs()
        val safeName = targetName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val dest = File(biosDir, safeName)
        return runCatching {
            appContext.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(dest).use { output -> input.copyTo(output) }
            } ?: error("Cannot open selected BIOS file.")
            val check = GameFileValidator.validateBiosFile(dest)
            if (check is BiosValidationResult.Invalid) {
                dest.delete()
                error(check.reason)
            }
            settingsStore.save(settingsStore.load().copy(lastBiosPath = dest.absolutePath))
            dest
        }
    }

    fun availableStorageBytes(): Long {
        return runCatching {
            val stat = StatFs(dataRoot.absolutePath)
            stat.availableBytes
        }.getOrDefault(0L)
    }

    private fun extractAssetsIfNeeded() {
        val marker = File(resourcesDir, ".extracted_v304")
        if (marker.exists()) return
        resourcesDir.mkdirs()
        copyAssetFolder("resources", resourcesDir)
        marker.writeText("ARMSX2-3.0.4")
    }

    private fun copyAssetFolder(assetPath: String, outDir: File) {
        val entries = appContext.assets.list(assetPath) ?: return
        if (entries.isEmpty()) {
            outDir.parentFile?.mkdirs()
            appContext.assets.open(assetPath).use { input ->
                FileOutputStream(outDir).use { output -> input.copyTo(output) }
            }
        } else {
            outDir.mkdirs()
            for (name in entries) {
                copyAssetFolder("$assetPath/$name", File(outDir, name))
            }
        }
    }

    companion object {
        private const val TAG = "RE4EmulatorEngine"

        @Volatile
        private var instance: EmulatorEngine? = null

        fun get(context: Context): EmulatorEngine =
            instance ?: synchronized(this) {
                instance ?: EmulatorEngine(context.applicationContext).also { instance = it }
            }
    }
}
