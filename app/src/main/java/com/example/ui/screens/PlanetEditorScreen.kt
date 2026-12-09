package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Apartment
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.Compare
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.IosShare
import androidx.compose.material.icons.filled.Landscape
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Park
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Thunderstorm
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.model.CameraPreset
import com.example.domain.model.EditorToolTab
import com.example.engine.render.PlanetGlViewport
import com.example.ui.theme.CyanPulse
import com.example.ui.theme.EmeraldBiome
import com.example.ui.theme.GlassPanelBg
import com.example.ui.theme.GlassPanelBorder
import com.example.ui.theme.SolarAmber
import com.example.ui.theme.SpaceAbyss
import com.example.ui.theme.SpaceObsidian
import com.example.ui.theme.SpaceSlate
import com.example.ui.theme.TextSecondary
import com.example.ui.viewmodel.MiniPlanetViewModel

@Composable
fun PlanetEditorScreen(
    viewModel: MiniPlanetViewModel,
    onBack: () -> Unit,
    onOpenAssetLibrary: () -> Unit,
    onOpenExport: () -> Unit
) {
    val state by viewModel.editorState.collectAsStateWithLifecycle()
    val telemetry by viewModel.telemetry.collectAsStateWithLifecycle()
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()

    var showCameraMenu by remember { mutableStateOf(false) }
    var showSaveDialog by remember { mutableStateOf(false) }
    var saveNameInput by remember(state.snapshot.name) { mutableStateOf(state.snapshot.name) }
    var panelExpanded by remember { mutableStateOf(true) }

    if (showSaveDialog) {
        AlertDialog(
            onDismissRequest = { showSaveDialog = false },
            containerColor = SpaceSlate,
            title = { Text("Save World Locally") },
            text = {
                OutlinedTextField(
                    value = saveNameInput,
                    onValueChange = { saveNameInput = it },
                    label = { Text("World Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.saveCurrentWorld(saveNameInput)
                    showSaveDialog = false
                }) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSaveDialog = false }) { Text("Cancel") }
            }
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(SpaceAbyss)
            .testTag("planet_editor_screen")
    ) {
        // Fullscreen Real-Time OpenGL ES 3.0 3D Viewport
        PlanetGlViewport(
            renderer = viewModel.renderer,
            isInteractiveBrushMode = viewModel.isViewportBrushInteractive(),
            modifier = Modifier.fillMaxSize(),
            onTouchDownSurface = { x, y -> viewModel.onViewportTouchDown(x, y) },
            onTouchMoveSurface = { x, y -> viewModel.onViewportTouchMove(x, y) },
            onTouchUpSurface = { viewModel.onViewportTouchUp() },
            onTapSurface = { x, y -> viewModel.onViewportTap(x, y) }
        )

        // Top Minimal Glass HUD
        AnimatedVisibility(
            visible = !state.isFullscreenPreview,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(horizontal = 10.dp, vertical = 8.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Surface(
                    color = GlassPanelBg,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, GlassPanelBorder)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            IconButton(onClick = onBack, modifier = Modifier.testTag("editor_back_button")) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                            }
                            Column {
                                Text(
                                    text = state.snapshot.name + if (state.hasUnsavedChanges) " *" else "",
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (prefs.showFpsOverlay) {
                                    Text(
                                        text = "${telemetry.fps} FPS • ${telemetry.triangleCount / 1000}K tris • ${telemetry.objectCount} obj",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = CyanPulse
                                    )
                                }
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = { viewModel.undo() },
                                enabled = state.canUndo,
                                modifier = Modifier.testTag("editor_undo_button")
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Filled.Undo,
                                    contentDescription = "Undo",
                                    tint = if (state.canUndo) MaterialTheme.colorScheme.onSurface else TextSecondary.copy(alpha = 0.35f)
                                )
                            }
                            IconButton(
                                onClick = { viewModel.redo() },
                                enabled = state.canRedo,
                                modifier = Modifier.testTag("editor_redo_button")
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Filled.Redo,
                                    contentDescription = "Redo",
                                    tint = if (state.canRedo) MaterialTheme.colorScheme.onSurface else TextSecondary.copy(alpha = 0.35f)
                                )
                            }

                            Box {
                                IconButton(onClick = { showCameraMenu = true }) {
                                    Icon(Icons.Filled.Cameraswitch, contentDescription = "Camera Presets", tint = CyanPulse)
                                }
                                DropdownMenu(
                                    expanded = showCameraMenu,
                                    onDismissRequest = { showCameraMenu = false }
                                ) {
                                    CameraPreset.entries.forEach { preset ->
                                        DropdownMenuItem(
                                            text = { Text(preset.displayName) },
                                            onClick = {
                                                viewModel.applyCameraPreset(preset)
                                                showCameraMenu = false
                                            }
                                        )
                                    }
                                    DropdownMenuItem(
                                        text = { Text(if (state.isBeforeComparisonActive) "Show Edited (After)" else "Compare Before/After") },
                                        leadingIcon = { Icon(Icons.Filled.Compare, contentDescription = null) },
                                        onClick = {
                                            viewModel.toggleBeforeAfterComparison()
                                            showCameraMenu = false
                                        }
                                    )
                                }
                            }

                            IconButton(
                                onClick = { showSaveDialog = true },
                                modifier = Modifier.testTag("editor_save_button")
                            ) {
                                Icon(Icons.Filled.Save, contentDescription = "Save World", tint = EmeraldBiome)
                            }
                            IconButton(
                                onClick = onOpenExport,
                                modifier = Modifier.testTag("editor_export_button")
                            ) {
                                Icon(Icons.Filled.IosShare, contentDescription = "Export World", tint = SolarAmber)
                            }
                            IconButton(
                                onClick = { viewModel.toggleFullscreenPreview() },
                                modifier = Modifier.testTag("editor_fullscreen_button")
                            ) {
                                Icon(Icons.Filled.Fullscreen, contentDescription = "Fullscreen Preview")
                            }
                        }
                    }
                }

                // Status / Before-After Badge
                val banner = when {
                    state.isBeforeComparisonActive -> "BEFORE SNAPSHOT ACTIVE — Tap Compare to return to edits"
                    state.errorBanner != null -> state.errorBanner
                    state.statusBanner != null -> state.statusBanner
                    else -> null
                }
                if (banner != null) {
                    Surface(
                        color = SpaceObsidian.copy(alpha = 0.85f),
                        shape = CircleShape,
                        border = BorderStroke(1.dp, CyanPulse.copy(alpha = 0.4f)),
                        modifier = Modifier.clickable {
                            if (state.isBeforeComparisonActive) viewModel.toggleBeforeAfterComparison()
                            else viewModel.clearBanners()
                        }
                    ) {
                        Text(
                            text = banner,
                            style = MaterialTheme.typography.labelMedium,
                            color = CyanPulse,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }

        // Exit Fullscreen Button
        if (state.isFullscreenPreview) {
            Surface(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(14.dp),
                color = GlassPanelBg,
                shape = CircleShape,
                border = BorderStroke(1.dp, GlassPanelBorder)
            ) {
                IconButton(onClick = { viewModel.toggleFullscreenPreview() }) {
                    Icon(Icons.Filled.FullscreenExit, contentDescription = "Exit Fullscreen", tint = CyanPulse)
                }
            }
        }

        // Bottom Studio Panel + Tool Tab Bar
        AnimatedVisibility(
            visible = !state.isFullscreenPreview,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 10.dp, vertical = 8.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Active Tool Studio Sheet
                if (state.activeTab != EditorToolTab.CAMERA && panelExpanded) {
                    GlassStudioCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 265.dp)
                    ) {
                        when (state.activeTab) {
                            EditorToolTab.TERRAIN -> TerrainEditorPanel(state, viewModel)
                            EditorToolTab.WATER -> WaterEditorPanel(state, viewModel)
                            EditorToolTab.NATURE -> NatureEditorPanel(state, viewModel, onOpenAssetLibrary)
                            EditorToolTab.BUILDING -> BuildingEditorPanel(state, viewModel, onOpenAssetLibrary)
                            EditorToolTab.WEATHER -> WeatherEditorPanel(state, viewModel)
                            EditorToolTab.LIGHTING -> LightingEditorPanel(state, viewModel)
                            EditorToolTab.MATERIALS -> MaterialsEditorPanel(state, viewModel)
                            EditorToolTab.CAMERA -> {}
                        }
                    }
                } else if (state.activeTab == EditorToolTab.CAMERA) {
                    // Subtle Orbit & Camera Quick Pill
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Surface(
                            color = GlassPanelBg,
                            shape = CircleShape,
                            border = BorderStroke(1.dp, GlassPanelBorder)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    "1-Finger Orbit • Pinch Zoom • 2-Finger Pan",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary
                                )
                                TextButton(onClick = { viewModel.applyCameraPreset(CameraPreset.DEFAULT) }) {
                                    Icon(Icons.Filled.Refresh, contentDescription = "Reset Camera", modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Reset")
                                }
                            }
                        }
                    }
                }

                // Tool Switcher Dock
                Surface(
                    color = GlassPanelBg,
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, GlassPanelBorder)
                ) {
                    LazyRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(EditorToolTab.entries) { tab ->
                            val selected = state.activeTab == tab
                            val icon = iconForTab(tab)
                            Surface(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        if (selected && tab != EditorToolTab.CAMERA) {
                                            panelExpanded = !panelExpanded
                                        } else {
                                            panelExpanded = true
                                            viewModel.selectEditorTab(tab)
                                        }
                                    }
                                    .testTag("tab_${tab.name.lowercase()}"),
                                color = if (selected) CyanPulse.copy(alpha = 0.2f) else SpaceSlate.copy(alpha = 0.45f),
                                border = BorderStroke(1.dp, if (selected) CyanPulse else GlassPanelBorder),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                ) {
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = tab.label,
                                        tint = if (selected) CyanPulse else MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.size(19.dp)
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = tab.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                        color = if (selected) CyanPulse else TextSecondary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun iconForTab(tab: EditorToolTab): ImageVector = when (tab) {
    EditorToolTab.CAMERA -> Icons.Filled.Public
    EditorToolTab.TERRAIN -> Icons.Filled.Landscape
    EditorToolTab.WATER -> Icons.Filled.WaterDrop
    EditorToolTab.NATURE -> Icons.Filled.Park
    EditorToolTab.BUILDING -> Icons.Filled.Apartment
    EditorToolTab.WEATHER -> Icons.Filled.Thunderstorm
    EditorToolTab.LIGHTING -> Icons.Filled.WbSunny
    EditorToolTab.MATERIALS -> Icons.Filled.Palette
}
