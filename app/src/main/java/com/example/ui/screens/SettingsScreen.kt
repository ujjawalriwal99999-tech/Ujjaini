package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.model.RenderQuality
import com.example.ui.theme.CyanPulse
import com.example.ui.theme.EmeraldBiome
import com.example.ui.theme.SpaceAbyss
import com.example.ui.theme.TealAtmosphere
import com.example.ui.theme.TextSecondary
import com.example.ui.viewmodel.MiniPlanetViewModel
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    viewModel: MiniPlanetViewModel,
    onBack: () -> Unit
) {
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val storage by viewModel.storageOverview.collectAsStateWithLifecycle()
    val exportStatus by viewModel.exportStatus.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SpaceAbyss)
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("settings_screen")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("settings_back_button")) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
            Text("Studio Settings", style = MaterialTheme.typography.titleLarge)
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp)
                .align(Alignment.CenterHorizontally),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                GlassStudioCard {
                    Text("3D Rendering Quality", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Adjusts cube-sphere LOD vertex density and GPU particle budgets.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        RenderQuality.entries.forEach { q ->
                            StudioChip(
                                label = q.name.lowercase().replaceFirstChar { it.uppercase() },
                                selected = prefs.renderQuality == q,
                                onClick = { viewModel.setRenderQuality(q) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            item {
                GlassStudioCard {
                    Text("Editor & Persistence", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(6.dp))
                    StudioSwitchRow(
                        label = "Automatic Background Autosave",
                        subtitle = "Creates atomic crash-recovery checkpoints every ${prefs.autoSaveIntervalSec}s",
                        checked = prefs.autoSaveEnabled,
                        onCheckedChange = { scope.launch { viewModel.settingsRepo.setAutoSaveEnabled(it) } }
                    )
                    StudioSliderRow(
                        label = "Autosave Interval",
                        valueText = "${prefs.autoSaveIntervalSec}s",
                        value = prefs.autoSaveIntervalSec.toFloat(),
                        valueRange = 10f..90f,
                        onValueChange = { scope.launch { viewModel.settingsRepo.setAutoSaveInterval(it.toInt()) } }
                    )
                    StudioSwitchRow(
                        label = "Show FPS & Mesh Telemetry",
                        subtitle = "Displays real-time framerate, triangles & object count",
                        checked = prefs.showFpsOverlay,
                        onCheckedChange = { scope.launch { viewModel.settingsRepo.setShowFpsOverlay(it) } }
                    )
                    StudioSwitchRow(
                        label = "Default City Grid Snapping",
                        subtitle = "Aligns placed buildings to spherical lat/lon grid",
                        checked = prefs.defaultGridSnap,
                        onCheckedChange = { scope.launch { viewModel.settingsRepo.setDefaultGridSnap(it) } }
                    )
                    StudioSwitchRow(
                        label = "Tactile Haptic Feedback",
                        checked = prefs.hapticFeedback,
                        onCheckedChange = { scope.launch { viewModel.settingsRepo.setHapticFeedback(it) } }
                    )
                }
            }

            item {
                GlassStudioCard {
                    Text("Local Storage Management", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        "Saved Worlds: ${storage.worldsCount} (${formatBytesReadable(storage.usedByWorldsBytes)})\n" +
                            "Export Cache: ${formatBytesReadable(storage.exportsBytes)}\n" +
                            "Device Free Space: ${formatBytesReadable(storage.availableDeviceBytes)}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                    if (exportStatus != null) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(exportStatus!!, style = MaterialTheme.typography.bodyMedium, color = TealAtmosphere)
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedButton(onClick = { viewModel.clearExportsCache() }) {
                        Text("Clear Temporary Export Cache")
                    }
                }
            }

            item {
                GlassStudioCard(borderColor = EmeraldBiome.copy(alpha = 0.4f)) {
                    Text("Offline Engine & Simulation Notes", style = MaterialTheme.typography.titleMedium, color = EmeraldBiome)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        "• 100% Offline: Zero cloud services, API keys, or network calls.\n" +
                            "• Rendering: OpenGL ES 3.0 cube-sphere procedural terrain, animated spherical ocean shell, Fresnel atmospheric scattering rim, and GPU weather particle systems.\n" +
                            "• Limitations: Weather and erosion tools are real-time visual/artistic simulations rather than scientific atmospheric fluid-dynamics models; shadows use horizon terminator shading rather than full shadow-map cascades for mobile battery efficiency.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                }
            }
        }
    }
}
