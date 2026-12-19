package com.re4mobile.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Gamepad
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.re4mobile.emulator.GameFileValidator

data class HomeUiState(
    val gameReady: Boolean = false,
    val gameLabel: String = "No disc image selected",
    val gameSerial: String? = null,
    val biosReady: Boolean = false,
    val biosLabel: String = "No PS2 BIOS found",
    val hasAutosave: Boolean = false,
    val freeStorageBytes: Long = 0L,
    val deviceSummary: String = "Snapdragon 7s Gen 2 · Adreno 710",
    val backendLabel: String = "Vulkan 1.3",
    val resolutionLabel: String = "1.5x",
    val statusError: String? = null,
)

@Composable
fun HomeScreen(
    state: HomeUiState,
    onContinue: () -> Unit,
    onStartGame: () -> Unit,
    onOpenFiles: () -> Unit,
    onOpenControls: () -> Unit,
    onOpenSaves: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        Color(0xFF07080A),
                        Color(0xFF141114),
                        Color(0xFF1D0D0F),
                    ),
                ),
            ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 28.dp, vertical = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            // Left column: Title + Primary Actions
            Column(
                modifier = Modifier
                    .weight(1.15f)
                    .fillMaxHeight()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = "PLAYSTATION 2 · LOCAL ENGINE",
                    style = MaterialTheme.typography.labelMedium,
                    color = Re4Colors.Amber,
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "RESIDENT EVIL 4",
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.Bold,
                    fontSize = 36.sp,
                    letterSpacing = 4.sp,
                    color = Re4Colors.FogWhite,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Mobile Edition · Swipe-Aim & Gesture Camera · ARMSX2 ARM64 JIT",
                    style = MaterialTheme.typography.bodyMedium,
                )

                state.statusError?.let { err ->
                    Spacer(modifier = Modifier.height(12.dp))
                    Surface(
                        color = Color(0xFF331414),
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, Re4Colors.CrimsonBright),
                    ) {
                        Text(
                            text = err,
                            color = Color(0xFFFFB4AB),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(10.dp),
                        )
                    }
                }

                Spacer(modifier = Modifier.height(22.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(
                        onClick = onStartGame,
                        enabled = state.gameReady && state.biosReady,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Re4Colors.Crimson,
                            contentColor = Re4Colors.FogWhite,
                            disabledContainerColor = Color(0xFF282B33),
                            disabledContentColor = Re4Colors.MutedGray,
                        ),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.height(50.dp),
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("START GAME", fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                    }

                    if (state.hasAutosave && state.gameReady && state.biosReady) {
                        OutlinedButton(
                            onClick = onContinue,
                            border = BorderStroke(1.dp, Re4Colors.Amber),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Re4Colors.AmberSoft),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.height(50.dp),
                        ) {
                            Icon(Icons.Default.Restore, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("CONTINUE", fontWeight = FontWeight.SemiBold, letterSpacing = 1.sp)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                // Quick Navigation Grid
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    NavTile(
                        icon = Icons.Default.FolderOpen,
                        title = "Game Files",
                        subtitle = "ISO & BIOS",
                        modifier = Modifier.weight(1f),
                        onClick = onOpenFiles,
                    )
                    NavTile(
                        icon = Icons.Default.Gamepad,
                        title = "Controls",
                        subtitle = "Swipe Editor",
                        modifier = Modifier.weight(1f),
                        onClick = onOpenControls,
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    NavTile(
                        icon = Icons.Default.Save,
                        title = "Saves",
                        subtitle = "MC & States",
                        modifier = Modifier.weight(1f),
                        onClick = onOpenSaves,
                    )
                    NavTile(
                        icon = Icons.Default.Settings,
                        title = "Settings",
                        subtitle = "Graphics & Audio",
                        modifier = Modifier.weight(1f),
                        onClick = onOpenSettings,
                    )
                }
            }

            // Right column: Readiness & Device Performance Card
            Column(
                modifier = Modifier
                    .weight(0.85f)
                    .fillMaxHeight()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.Center,
            ) {
                Surface(
                    color = Re4Colors.SurfaceCard.copy(alpha = 0.90f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, Re4Colors.SurfaceBorder),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Default.Memory,
                                contentDescription = null,
                                tint = Re4Colors.Amber,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("SYSTEM STATUS", style = MaterialTheme.typography.labelMedium, color = Re4Colors.Amber)
                        }

                        StatusRow(
                            label = "Disc Image",
                            value = state.gameLabel,
                            ok = state.gameReady,
                        )
                        if (state.gameSerial != null) {
                            StatusRow("Serial / Region", "${state.gameSerial} · PAL Europe", true)
                        }
                        StatusRow(
                            label = "PS2 BIOS",
                            value = state.biosLabel,
                            ok = state.biosReady,
                        )
                        StatusRow(
                            label = "Device",
                            value = state.deviceSummary,
                            ok = true,
                        )
                        StatusRow(
                            label = "Renderer",
                            value = "${state.backendLabel} · ${state.resolutionLabel}",
                            ok = true,
                        )
                        StatusRow(
                            label = "Free Storage",
                            value = GameFileValidator.formatBytes(state.freeStorageBytes),
                            ok = state.freeStorageBytes > 2L * 1024L * 1024L * 1024L,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NavTile(
    icon: ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Surface(
        color = Re4Colors.SurfaceCard,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, Re4Colors.SurfaceBorder),
        modifier = modifier.clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, contentDescription = title, tint = Re4Colors.Amber, modifier = Modifier.size(20.dp))
            Spacer(modifier = Modifier.width(10.dp))
            Column {
                Text(title, style = MaterialTheme.typography.titleMedium, fontSize = 14.sp)
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, fontSize = 11.sp)
            }
        }
    }
}

@Composable
private fun StatusRow(label: String, value: String, ok: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Text(
            text = value,
            color = if (ok) Re4Colors.FogWhite else Re4Colors.WarnOrange,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
        )
    }
}
