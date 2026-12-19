package com.re4mobile.app

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.re4mobile.emulator.EmulatorEngine
import com.re4mobile.emulator.GameFileValidator
import com.re4mobile.emulator.GameValidationResult
import com.re4mobile.input.ControlLayoutStore
import com.re4mobile.ui.ControllerEditorScreen
import com.re4mobile.ui.FileManagerScreen
import com.re4mobile.ui.HomeScreen
import com.re4mobile.ui.HomeUiState
import com.re4mobile.ui.Re4Theme
import com.re4mobile.ui.SaveManagerScreen
import com.re4mobile.ui.SettingsScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private enum class AppRoute {
    HOME,
    FILES,
    CONTROLS,
    SAVES,
    SETTINGS,
}

class MainActivity : ComponentActivity() {

    private lateinit var engine: EmulatorEngine
    private lateinit var controlStore: ControlLayoutStore

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        engine = EmulatorEngine.get(this)
        controlStore = ControlLayoutStore(this)

        hideSystemBars()

        setContent {
            Re4Theme {
                val scope = rememberCoroutineScope()
                var route by remember { mutableStateOf(AppRoute.HOME) }
                var settings by remember { mutableStateOf(engine.settingsStore.load()) }
                var controls by remember { mutableStateOf(controlStore.load()) }
                var discFiles by remember { mutableStateOf<List<File>>(emptyList()) }
                var biosFiles by remember { mutableStateOf<List<File>>(emptyList()) }
                var selectedGame by remember { mutableStateOf<File?>(null) }
                var selectedGameSerial by remember { mutableStateOf<String?>(null) }
                var statusError by remember { mutableStateOf<String?>(null) }
                var saveMessage by remember { mutableStateOf<String?>(null) }
                var freeBytes by remember { mutableStateOf(0L) }
                var hasAutosave by remember { mutableStateOf(false) }

                val engineError by engine.lastError.collectAsState()

                fun refreshFiles() {
                    scope.launch {
                        val result = withContext(Dispatchers.IO) {
                            engine.ensureInitialized()
                            val discs = engine.findDiscImages()
                            val bios = engine.findValidBiosFiles()
                            val chosen = discs.firstOrNull { it.absolutePath == settings.lastGamePath }
                                ?: discs.firstOrNull()
                            val serial = chosen?.let { f ->
                                (GameFileValidator.validateGameFile(f) as? GameValidationResult.Valid)?.serialHint
                            }
                            if (chosen != null && settings.lastGamePath != chosen.absolutePath) {
                                settings = settings.copy(lastGamePath = chosen.absolutePath)
                                engine.settingsStore.save(settings)
                            }
                            Triple(discs, bios, Triple(chosen, serial, engine.availableStorageBytes()))
                        }
                        discFiles = result.first
                        biosFiles = result.second
                        selectedGame = result.third.first
                        selectedGameSerial = result.third.second
                        freeBytes = result.third.third
                        hasAutosave = engine.saveManager.hasAutosave()
                        statusError = engineError
                    }
                }

                LaunchedEffect(Unit) { refreshFiles() }

                val biosPicker = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenDocument(),
                ) { uri: Uri? ->
                    if (uri == null) return@rememberLauncherForActivityResult
                    val name = queryDisplayName(uri) ?: "ps2_bios.bin"
                    scope.launch {
                        val res = withContext(Dispatchers.IO) { engine.importBiosFromUri(uri, name) }
                        res.onSuccess {
                            statusError = null
                            refreshFiles()
                        }.onFailure { err ->
                            statusError = err.message ?: "BIOS import failed."
                        }
                    }
                }

                fun launchGame(autoLoad: Boolean) {
                    val game = selectedGame ?: return
                    val intent = Intent(this@MainActivity, GameActivity::class.java).apply {
                        putExtra(GameActivity.EXTRA_ISO_PATH, game.absolutePath)
                        putExtra(GameActivity.EXTRA_AUTO_LOAD, autoLoad)
                    }
                    startActivity(intent)
                }

                when (route) {
                    AppRoute.HOME -> HomeScreen(
                        state = HomeUiState(
                            gameReady = selectedGame != null,
                            gameLabel = selectedGame?.name ?: "No ISO/CHD found",
                            gameSerial = selectedGameSerial,
                            biosReady = biosFiles.isNotEmpty(),
                            biosLabel = biosFiles.firstOrNull()?.name ?: "No PS2 BIOS found",
                            hasAutosave = hasAutosave,
                            freeStorageBytes = freeBytes,
                            deviceSummary = "${Build.MODEL} · Adreno 710",
                            backendLabel = settings.backend.displayName.substringBefore(" "),
                            resolutionLabel = "${settings.upscaleMultiplier}x",
                            statusError = statusError,
                        ),
                        onContinue = { launchGame(autoLoad = true) },
                        onStartGame = { launchGame(autoLoad = false) },
                        onOpenFiles = { route = AppRoute.FILES },
                        onOpenControls = { route = AppRoute.CONTROLS },
                        onOpenSaves = { route = AppRoute.SAVES },
                        onOpenSettings = { route = AppRoute.SETTINGS },
                    )

                    AppRoute.FILES -> FileManagerScreen(
                        gamesDir = engine.gamesDir,
                        biosDir = engine.biosDir,
                        discFiles = discFiles,
                        biosFiles = biosFiles,
                        selectedGamePath = selectedGame?.absolutePath.orEmpty(),
                        freeStorageBytes = freeBytes,
                        onSelectGame = { file ->
                            selectedGame = file
                            settings = settings.copy(lastGamePath = file.absolutePath)
                            engine.settingsStore.save(settings)
                            selectedGameSerial = (GameFileValidator.validateGameFile(file) as? GameValidationResult.Valid)?.serialHint
                        },
                        onImportBios = { biosPicker.launch(arrayOf("*/*")) },
                        onRefresh = { refreshFiles() },
                        onBack = { route = AppRoute.HOME },
                    )

                    AppRoute.CONTROLS -> ControllerEditorScreen(
                        config = controls,
                        onSave = { updated ->
                            controls = updated
                            controlStore.save(updated)
                            route = AppRoute.HOME
                        },
                        onBack = { route = AppRoute.HOME },
                    )

                    AppRoute.SAVES -> {
                        val cards = remember(route) { engine.saveManager.listMemoryCards() }
                        val states = remember(route) { engine.saveManager.listSaveStateSlots(10) }
                        SaveManagerScreen(
                            memoryCards = cards,
                            saveStates = states,
                            message = saveMessage,
                            onBackupMemcard = { card ->
                                val backed = engine.saveManager.backupMemoryCard(card.file)
                                saveMessage = if (backed != null) "Backed up to ${backed.name}" else "Backup failed."
                            },
                            onCreateMemcard = {
                                val ok = engine.saveManager.ensureDefaultMemoryCard()
                                saveMessage = if (ok) "Default memory card ready." else "Failed to create memory card."
                            },
                            onBack = {
                                saveMessage = null
                                route = AppRoute.HOME
                            },
                        )
                    }

                    AppRoute.SETTINGS -> SettingsScreen(
                        settings = settings,
                        controls = controls,
                        onSettingsChanged = { updated ->
                            settings = updated
                            engine.settingsStore.save(updated)
                            engine.applySettings(updated)
                        },
                        onControlsChanged = { updated ->
                            controls = updated
                            controlStore.save(updated)
                        },
                        onBack = { route = AppRoute.HOME },
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        hideSystemBars()
    }

    private fun hideSystemBars() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
    }

    private fun queryDisplayName(uri: Uri): String? =
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
}
