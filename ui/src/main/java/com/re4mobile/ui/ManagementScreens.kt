package com.re4mobile.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.re4mobile.emulator.AspectRatioOption
import com.re4mobile.emulator.EmulatorSettings
import com.re4mobile.emulator.GameFileValidator
import com.re4mobile.emulator.GraphicsBackend
import com.re4mobile.input.CameraMode
import com.re4mobile.input.CameraSensitivityPreset
import com.re4mobile.input.ControlLayoutConfig
import com.re4mobile.input.Re4ControlType
import java.io.File

@Composable
fun ScreenHeader(title: String, onBack: () -> Unit, trailing: @Composable (() -> Unit)? = null) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Re4Colors.SurfaceDark)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Re4Colors.FogWhite)
        }
        Spacer(modifier = Modifier.width(6.dp))
        Text(title, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
        trailing?.invoke()
    }
}

@Composable
fun FileManagerScreen(
    gamesDir: File,
    biosDir: File,
    discFiles: List<File>,
    biosFiles: List<File>,
    selectedGamePath: String,
    freeStorageBytes: Long,
    onSelectGame: (File) -> Unit,
    onImportBios: () -> Unit,
    onRefresh: () -> Unit,
    onBack: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize().background(Re4Colors.Obsidian)) {
        ScreenHeader(
            title = "Game Files & BIOS",
            onBack = onBack,
            trailing = {
                OutlinedButton(onClick = onRefresh) { Text("Refresh", color = Re4Colors.Amber) }
            },
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Surface(
                color = Re4Colors.SurfaceCard,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, Re4Colors.SurfaceBorder),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("STORAGE & PATHS", style = MaterialTheme.typography.labelMedium, color = Re4Colors.Amber)
                    Text("Games folder: ${gamesDir.absolutePath}", style = MaterialTheme.typography.bodyMedium)
                    Text("BIOS folder: ${biosDir.absolutePath}", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        "Free space: ${GameFileValidator.formatBytes(freeStorageBytes)} (single ISO copy recommended)",
                        color = if (freeStorageBytes > 2L * 1024 * 1024 * 1024) Re4Colors.SuccessGreen else Re4Colors.WarnOrange,
                        fontSize = 12.sp,
                    )
                }
            }

            SectionCard("PS2 DISC IMAGES (.iso / .chd)") {
                if (discFiles.isEmpty()) {
                    Text(
                        "No ISO/CHD found. Push your legally dumped Resident Evil 4 ISO into the games folder above via USB/ADB.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                } else {
                    discFiles.forEach { file ->
                        val selected = file.absolutePath == selectedGamePath
                        Surface(
                            color = if (selected) Color(0xFF2B181A) else Re4Colors.SurfaceDark,
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, if (selected) Re4Colors.CrimsonBright else Re4Colors.SurfaceBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectGame(file) },
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(file.name, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        GameFileValidator.formatBytes(file.length()),
                                        style = MaterialTheme.typography.bodyMedium,
                                    )
                                }
                                Text(
                                    if (selected) "SELECTED" else "USE",
                                    color = if (selected) Re4Colors.Amber else Re4Colors.MutedGray,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                    }
                }
            }

            SectionCard("PS2 BIOS (USER-PROVIDED)") {
                if (biosFiles.isEmpty()) {
                    Text(
                        "No valid PS2 BIOS found. Import a legally dumped 4 MB PS2 BIOS (.bin).",
                        color = Re4Colors.WarnOrange,
                        fontSize = 13.sp,
                    )
                } else {
                    biosFiles.forEach { f ->
                        Text(
                            "• ${f.name} (${GameFileValidator.formatBytes(f.length())})",
                            color = Re4Colors.FogWhite,
                            fontSize = 13.sp,
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Button(
                    onClick = onImportBios,
                    colors = ButtonDefaults.buttonColors(containerColor = Re4Colors.Crimson),
                ) {
                    Text("Import BIOS (.bin)")
                }
            }
        }
    }
}

@Composable
fun SettingsScreen(
    settings: EmulatorSettings,
    controls: ControlLayoutConfig,
    onSettingsChanged: (EmulatorSettings) -> Unit,
    onControlsChanged: (ControlLayoutConfig) -> Unit,
    onBack: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize().background(Re4Colors.Obsidian)) {
        ScreenHeader(title = "Settings", onBack = onBack)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            SectionCard("GRAPHICS (ARMSX2)") {
                Text("Graphics Backend", style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GraphicsBackend.entries.forEach { backend ->
                        ChipButton(
                            label = when (backend) {
                                GraphicsBackend.VULKAN -> "Vulkan"
                                GraphicsBackend.OPENGL_ES -> "OpenGL ES"
                                GraphicsBackend.SOFTWARE -> "Software"
                            },
                            selected = settings.backend == backend,
                            onClick = { onSettingsChanged(settings.copy(backend = backend)) },
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text("Internal Resolution", style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    EmulatorSettings.allowedScales.forEach { scale ->
                        ChipButton(
                            label = "${scale}x",
                            selected = kotlin.math.abs(settings.upscaleMultiplier - scale) < 0.05f,
                            onClick = { onSettingsChanged(settings.copy(upscaleMultiplier = scale)) },
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text("Aspect Ratio", style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AspectRatioOption.entries.forEach { ar ->
                        ChipButton(
                            label = ar.displayName,
                            selected = settings.aspectRatio == ar,
                            onClick = { onSettingsChanged(settings.copy(aspectRatio = ar)) },
                        )
                    }
                }
                ToggleRow(
                    "Frame Rate Limiter",
                    settings.frameLimitEnabled,
                    { onSettingsChanged(settings.copy(frameLimitEnabled = it)) },
                )
                ToggleRow(
                    "V-Sync",
                    settings.vsyncEnabled,
                    { onSettingsChanged(settings.copy(vsyncEnabled = it)) },
                )
                ToggleRow(
                    "ADPF Performance Hints (Snapdragon Big Cores)",
                    settings.adpfEnabled,
                    { onSettingsChanged(settings.copy(adpfEnabled = it)) },
                )
                ToggleRow(
                    "Show Performance HUD",
                    settings.showPerfHud,
                    { onSettingsChanged(settings.copy(showPerfHud = it)) },
                )
            }

            SectionCard("AUDIO (OBOE LOW-LATENCY)") {
                SliderRow(
                    label = "Master Volume (${settings.audioVolume}%)",
                    value = settings.audioVolume.toFloat(),
                    range = 0f..100f,
                    onChange = { onSettingsChanged(settings.copy(audioVolume = it.toInt())) },
                )
                ToggleRow(
                    "Mute Audio",
                    settings.audioMuted,
                    { onSettingsChanged(settings.copy(audioMuted = it)) },
                )
            }

            SectionCard("CAMERA GESTURES & TOUCH CONTROLS") {
                Text("Camera Mode", style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CameraMode.entries.forEach { mode ->
                        ChipButton(
                            label = mode.displayName,
                            selected = controls.cameraConfig.mode == mode,
                            onClick = {
                                onControlsChanged(controls.copy(cameraConfig = controls.cameraConfig.copy(mode = mode)))
                            },
                        )
                    }
                }
                Text(controls.cameraConfig.mode.subtitle, style = MaterialTheme.typography.bodyMedium)
                ToggleRow(
                    "Swipe-to-Turn While Walking (Left Stick Idle)",
                    controls.cameraConfig.swipeTurnWhileWalking,
                    {
                        onControlsChanged(controls.copy(cameraConfig = controls.cameraConfig.copy(swipeTurnWhileWalking = it)))
                    },
                )
                ToggleRow(
                    "Aim Button Toggle Mode (Tap R1 to Lock Aim)",
                    controls.aimToggleMode,
                    { onControlsChanged(controls.copy(aimToggleMode = it)) },
                )
                ToggleRow(
                    "Drag-on-Aim (Slide R1/L1 Finger to Aim)",
                    controls.dragOnAimEnabled,
                    { onControlsChanged(controls.copy(dragOnAimEnabled = it)) },
                )
                Text("Camera Sensitivity Preset", style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CameraSensitivityPreset.entries.forEach { preset ->
                        ChipButton(
                            label = preset.displayName,
                            selected = controls.cameraConfig.sensitivityPreset == preset,
                            onClick = {
                                val nextSens = if (preset == CameraSensitivityPreset.CUSTOM) {
                                    controls.cameraConfig.sensitivity
                                } else {
                                    preset.multiplier
                                }
                                onControlsChanged(
                                    controls.copy(
                                        cameraConfig = controls.cameraConfig.copy(
                                            sensitivityPreset = preset,
                                            sensitivity = nextSens,
                                        ),
                                    ),
                                )
                            },
                        )
                    }
                }
                SliderRow(
                    label = "Camera Sensitivity (${String.format("%.2f", controls.cameraConfig.sensitivity)}x · ${controls.cameraConfig.sensitivityPreset.displayName})",
                    value = controls.cameraConfig.sensitivity,
                    range = 0.30f..3.00f,
                    onChange = {
                        onControlsChanged(
                            controls.copy(
                                cameraConfig = controls.cameraConfig.copy(
                                    sensitivityPreset = CameraSensitivityPreset.CUSTOM,
                                    sensitivity = it,
                                ),
                            ),
                        )
                    },
                )
                SliderRow(
                    label = "Camera Smoothing (${(controls.cameraConfig.smoothing * 100).toInt()}%)",
                    value = controls.cameraConfig.smoothing,
                    range = 0f..0.70f,
                    onChange = {
                        onControlsChanged(controls.copy(cameraConfig = controls.cameraConfig.copy(smoothing = it)))
                    },
                )
                ToggleRow(
                    "Camera Acceleration (Fast Flicks Only)",
                    controls.cameraConfig.accelerationEnabled,
                    {
                        onControlsChanged(controls.copy(cameraConfig = controls.cameraConfig.copy(accelerationEnabled = it)))
                    },
                )
                ToggleRow(
                    "Invert Camera X",
                    controls.cameraConfig.invertX,
                    {
                        onControlsChanged(controls.copy(cameraConfig = controls.cameraConfig.copy(invertX = it)))
                    },
                )
                ToggleRow(
                    "Invert Camera Y",
                    controls.cameraConfig.invertY,
                    {
                        onControlsChanged(controls.copy(cameraConfig = controls.cameraConfig.copy(invertY = it)))
                    },
                )
                ToggleRow(
                    "Show Camera Debug Overlay",
                    settings.showCameraDebugHud,
                    { onSettingsChanged(settings.copy(showCameraDebugHud = it)) },
                )
                SliderRow(
                    label = "Left Joystick Deadzone (${(controls.joystickDeadzone * 100).toInt()}%)",
                    value = controls.joystickDeadzone,
                    range = 0.05f..0.40f,
                    onChange = { onControlsChanged(controls.copy(joystickDeadzone = it)) },
                )
                ToggleRow(
                    "Dynamic Floating Left Joystick",
                    controls.joystickDynamic,
                    { onControlsChanged(controls.copy(joystickDynamic = it)) },
                )
                SliderRow(
                    label = "Touch Opacity (${(controls.opacity * 100).toInt()}%)",
                    value = controls.opacity,
                    range = 0.2f..1.0f,
                    onChange = { onControlsChanged(controls.copy(opacity = it)) },
                )
                SliderRow(
                    label = "Button Size (${String.format("%.2f", controls.buttonGlobalScale)}x)",
                    value = controls.buttonGlobalScale,
                    range = 0.7f..1.4f,
                    onChange = { onControlsChanged(controls.copy(buttonGlobalScale = it)) },
                )
                ToggleRow(
                    "Haptic Feedback",
                    controls.hapticsEnabled,
                    { onControlsChanged(controls.copy(hapticsEnabled = it)) },
                )
                Text("RE4 PS2 Control Preset", style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Re4ControlType.entries.forEach { t ->
                        ChipButton(
                            label = t.displayName,
                            selected = controls.controlType == t,
                            onClick = {
                                onControlsChanged(
                                    controls.copy(
                                        controlType = t,
                                        bindings = com.re4mobile.input.defaultBindingsFor(t),
                                    ),
                                )
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun SectionCard(title: String, content: @Composable () -> Unit) {
    Surface(
        color = Re4Colors.SurfaceCard,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, Re4Colors.SurfaceBorder),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(title, style = MaterialTheme.typography.labelMedium, color = Re4Colors.Amber)
            content()
        }
    }
}

@Composable
internal fun ChipButton(label: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        color = if (selected) Re4Colors.Crimson else Re4Colors.SurfaceDark,
        shape = RoundedCornerShape(6.dp),
        border = BorderStroke(1.dp, if (selected) Re4Colors.CrimsonBright else Re4Colors.SurfaceBorder),
        modifier = Modifier.clickable(onClick = onClick),
    ) {
        Text(
            text = label,
            color = if (selected) Re4Colors.FogWhite else Re4Colors.MutedGray,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
        )
    }
}

@Composable
internal fun ToggleRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.titleMedium, fontSize = 14.sp)
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Re4Colors.FogWhite,
                checkedTrackColor = Re4Colors.Crimson,
            ),
        )
    }
}

@Composable
internal fun SliderRow(label: String, value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit) {
    Column {
        Text(label, style = MaterialTheme.typography.titleMedium, fontSize = 14.sp)
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = Re4Colors.Amber,
                activeTrackColor = Re4Colors.CrimsonBright,
            ),
        )
    }
}
