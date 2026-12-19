package com.re4mobile.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.re4mobile.emulator.GameFileValidator
import com.re4mobile.emulator.MemoryCardInfo
import com.re4mobile.emulator.SaveStateInfo
import com.re4mobile.input.ControlLayoutConfig
import com.re4mobile.input.LayoutPresetId
import com.re4mobile.input.Ps2PadKey
import com.re4mobile.input.Re4ControlAction
import com.re4mobile.input.TouchOverlayView
import com.re4mobile.input.defaultButtonsFor
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SaveManagerScreen(
    memoryCards: List<MemoryCardInfo>,
    saveStates: List<SaveStateInfo>,
    message: String?,
    onBackupMemcard: (MemoryCardInfo) -> Unit,
    onCreateMemcard: () -> Unit,
    onBack: () -> Unit,
) {
    val fmt = remember { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US) }
    Column(modifier = Modifier.fillMaxSize().background(Re4Colors.Obsidian)) {
        ScreenHeader(title = "Saves & Memory Cards", onBack = onBack)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            message?.let {
                Surface(
                    color = Color(0xFF1D2C1F),
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, Re4Colors.SuccessGreen),
                ) {
                    Text(it, color = Re4Colors.FogWhite, modifier = Modifier.padding(10.dp), fontSize = 13.sp)
                }
            }

            SectionCard("PS2 MEMORY CARDS (IN-GAME TYPEWRITER SAVES)") {
                Text(
                    "These store official Resident Evil 4 saves made at typewriters inside the game.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                if (memoryCards.isEmpty()) {
                    Text("No memory card found yet.", color = Re4Colors.WarnOrange, fontSize = 13.sp)
                } else {
                    memoryCards.forEach { card ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column {
                                Text(card.file.name, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "${GameFileValidator.formatBytes(card.sizeBytes)} · ${fmt.format(Date(card.lastModifiedMs))}",
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            }
                            OutlinedButton(onClick = { onBackupMemcard(card) }) {
                                Text("Backup", color = Re4Colors.Amber)
                            }
                        }
                    }
                }
                OutlinedButton(onClick = onCreateMemcard) {
                    Text("Ensure Default Card (Mcd001.ps2)", color = Re4Colors.FogWhite)
                }
            }

            SectionCard("EMULATOR SAVE STATES (INSTANT SNAPSHOTS)") {
                Text(
                    "Quick snapshots of the full PS2 RAM & GPU state. Separate from memory card saves.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                saveStates.forEach { slot ->
                    Surface(
                        color = Re4Colors.SurfaceDark,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, Re4Colors.SurfaceBorder),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (slot.thumbnail != null) {
                                Image(
                                    bitmap = slot.thumbnail!!.asImageBitmap(),
                                    contentDescription = "Slot ${slot.slot}",
                                    modifier = Modifier.size(72.dp, 42.dp),
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Slot ${slot.slot}", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    if (slot.exists) "Occupied" else "Empty",
                                    color = if (slot.exists) Re4Colors.SuccessGreen else Re4Colors.MutedGray,
                                    fontSize = 12.sp,
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                }
            }
        }
    }
}

@Composable
fun ControllerEditorScreen(
    config: ControlLayoutConfig,
    onSave: (ControlLayoutConfig) -> Unit,
    onBack: () -> Unit,
) {
    var draft by remember { mutableStateOf(config) }
    var selectedAction by remember { mutableStateOf<Re4ControlAction?>(null) }

    Box(modifier = Modifier.fillMaxSize().background(Color(0xFF0E1014))) {
        AndroidView(
            factory = { ctx ->
                TouchOverlayView(ctx).apply {
                    editMode = true
                    this.config = draft
                    onConfigChanged = { updated -> draft = updated }
                    onEditSelectionChanged = { selectedAction = it }
                }
            },
            update = { view ->
                view.editMode = true
                if (view.config != draft) view.config = draft
            },
            modifier = Modifier.fillMaxSize(),
        )

        // Compact floating toolbar at top center
        Surface(
            color = Re4Colors.SurfaceCard.copy(alpha = 0.94f),
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, Re4Colors.Amber.copy(alpha = 0.6f)),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 10.dp),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                LayoutPresetId.entries.forEach { preset ->
                    ChipButton(
                        label = preset.displayName,
                        selected = draft.presetId == preset,
                        onClick = {
                            draft = draft.copy(
                                presetId = preset,
                                buttons = defaultButtonsFor(preset),
                            )
                        },
                    )
                }
                OutlinedButton(
                    onClick = { draft = ControlLayoutConfig() },
                    modifier = Modifier.height(34.dp),
                ) {
                    Text("Reset", fontSize = 11.sp, color = Re4Colors.MutedGray)
                }
                Button(
                    onClick = { onSave(draft) },
                    colors = ButtonDefaults.buttonColors(containerColor = Re4Colors.Crimson),
                    modifier = Modifier.height(34.dp),
                ) {
                    Text("Save", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
                OutlinedButton(onClick = onBack, modifier = Modifier.height(34.dp)) {
                    Text("Close", fontSize = 11.sp, color = Re4Colors.FogWhite)
                }
            }
        }

        // Selected button scale / remap bar at bottom
        selectedAction?.let { act ->
            val currentBtn = draft.buttons.firstOrNull { it.action == act }
            val currentKey = draft.ps2KeyFor(act)
            if (currentBtn != null) {
                Surface(
                    color = Re4Colors.SurfaceCard.copy(alpha = 0.94f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, Re4Colors.SurfaceBorder),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 12.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            "${act.defaultLabel} → ${Ps2PadKey.labelFor(currentKey)}",
                            color = Re4Colors.Amber,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                        )
                        ChipButton("−", false) {
                            draft = draft.withButtonUpdated(
                                currentBtn.copy(radiusScale = (currentBtn.radiusScale - 0.1f).coerceAtLeast(0.6f)),
                            )
                        }
                        ChipButton("+", false) {
                            draft = draft.withButtonUpdated(
                                currentBtn.copy(radiusScale = (currentBtn.radiusScale + 0.1f).coerceAtMost(1.7f)),
                            )
                        }
                        ChipButton("Cycle Key", false) {
                            val keys = Ps2PadKey.remappableButtons.map { it.first }
                            val idx = (keys.indexOf(currentKey) + 1) % keys.size
                            draft = draft.copy(bindings = draft.bindings.toMutableMap().apply { put(act, keys[idx]) })
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun InGamePauseOverlay(
    hudEnabled: Boolean,
    audioMuted: Boolean,
    statusMessage: String?,
    onResume: () -> Unit,
    onQuickSave: () -> Unit,
    onQuickLoad: () -> Unit,
    onToggleHud: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleEditLayout: () -> Unit,
    onSaveAndExit: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xB808090C)),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            color = Re4Colors.SurfaceCard,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, Re4Colors.Crimson),
            modifier = Modifier.width(380.dp),
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("PAUSED", style = MaterialTheme.typography.displaySmall, fontSize = 24.sp)
                statusMessage?.let {
                    Text(it, color = Re4Colors.Amber, fontSize = 12.sp)
                }
                Button(
                    onClick = onResume,
                    colors = ButtonDefaults.buttonColors(containerColor = Re4Colors.Crimson),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("RESUME GAME", fontWeight = FontWeight.Bold)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(onClick = onQuickSave, modifier = Modifier.weight(1f)) {
                        Text("Save Slot 1", color = Re4Colors.Amber)
                    }
                    OutlinedButton(onClick = onQuickLoad, modifier = Modifier.weight(1f)) {
                        Text("Load Slot 1", color = Re4Colors.FogWhite)
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(onClick = onToggleHud, modifier = Modifier.weight(1f)) {
                        Text(if (hudEnabled) "HUD: ON" else "HUD: OFF", color = Re4Colors.FogWhite, fontSize = 12.sp)
                    }
                    OutlinedButton(onClick = onToggleMute, modifier = Modifier.weight(1f)) {
                        Text(if (audioMuted) "Audio: MUTE" else "Audio: ON", color = Re4Colors.FogWhite, fontSize = 12.sp)
                    }
                }
                OutlinedButton(onClick = onToggleEditLayout, modifier = Modifier.fillMaxWidth()) {
                    Text("Edit Touch Layout Live", color = Re4Colors.AmberSoft)
                }
                OutlinedButton(
                    onClick = onSaveAndExit,
                    border = BorderStroke(1.dp, Re4Colors.CrimsonBright),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Autosave & Exit to Menu", color = Color(0xFFFFB4AB))
                }
            }
        }
    }
}
