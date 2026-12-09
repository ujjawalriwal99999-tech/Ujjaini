package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Forest
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Water
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.domain.model.AssetCategory
import com.example.domain.model.AssetType
import com.example.domain.model.BrushFalloff
import com.example.domain.model.PlacedObject
import com.example.domain.model.TerrainBrushType
import com.example.ui.theme.CoralAlert
import com.example.ui.theme.CyanPulse
import com.example.ui.theme.EmeraldBiome
import com.example.ui.theme.GlassPanelBorder
import com.example.ui.theme.SolarAmber
import com.example.ui.theme.SpaceAbyss
import com.example.ui.theme.SpaceSlate
import com.example.ui.theme.TextSecondary
import com.example.ui.viewmodel.BuildingToolMode
import com.example.ui.viewmodel.EditorUiState
import com.example.ui.viewmodel.MiniPlanetViewModel
import com.example.ui.viewmodel.NatureToolMode

@Composable
fun TerrainEditorPanel(
    state: EditorUiState,
    viewModel: MiniPlanetViewModel
) {
    val brush = state.brushSettings
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Sculpting Brushes (Drag on Planet)", style = MaterialTheme.typography.titleMedium)
            OutlinedButton(
                onClick = { viewModel.regenerateActiveTerrainPreservingSettings() },
                modifier = Modifier.testTag("terrain_regenerate_button")
            ) {
                Icon(Icons.Filled.Refresh, contentDescription = "Regenerate", modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("New Seed")
            }
        }

        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val brushes = TerrainBrushType.entries.filter { it != TerrainBrushType.RIVER_CARVE }
            items(brushes) { type ->
                StudioChip(
                    label = type.displayName,
                    selected = brush.brushType == type,
                    onClick = { viewModel.updateBrushSettings(brush.copy(brushType = type)) },
                    modifier = Modifier.testTag("brush_${type.name.lowercase()}")
                )
            }
        }

        StudioSliderRow(
            label = "Brush Size",
            valueText = "${(brush.size * 100).toInt()}°",
            value = brush.size,
            valueRange = 0.06f..0.52f,
            onValueChange = { viewModel.updateBrushSettings(brush.copy(size = it)) }
        )

        StudioSliderRow(
            label = "Strength",
            valueText = "${(brush.strength * 100).toInt()}%",
            value = brush.strength,
            valueRange = 0.05f..1.0f,
            onValueChange = { viewModel.updateBrushSettings(brush.copy(strength = it)) }
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Falloff:", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
            BrushFalloff.entries.forEach { f ->
                StudioChip(
                    label = f.displayName,
                    selected = brush.falloff == f,
                    onClick = { viewModel.updateBrushSettings(brush.copy(falloff = f)) }
                )
            }
        }
    }
}

@Composable
fun WaterEditorPanel(
    state: EditorUiState,
    viewModel: MiniPlanetViewModel
) {
    val water = state.snapshot.waterConfig
    val isCarvingRiver = state.brushSettings.brushType == TerrainBrushType.RIVER_CARVE
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        StudioSwitchRow(
            label = "Spherical Ocean System",
            subtitle = "Curved ocean shell & shoreline response",
            checked = water.enabled,
            onCheckedChange = { viewModel.updateWater(water.copy(enabled = it)) },
            testTag = "water_enabled_switch"
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilledTonalButton(
                onClick = {
                    val nextType = if (isCarvingRiver) TerrainBrushType.RAISE else TerrainBrushType.RIVER_CARVE
                    viewModel.updateBrushSettings(state.brushSettings.copy(brushType = nextType))
                },
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = if (isCarvingRiver) CyanPulse.copy(alpha = 0.25f) else SpaceSlate
                ),
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Filled.Water, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(if (isCarvingRiver) "River Carve Active (Drag)" else "Carve Rivers & Lakes")
            }
        }

        StudioSliderRow(
            label = "Water Level",
            valueText = String.format("%+.2f", water.waterLevel),
            value = water.waterLevel,
            valueRange = -0.22f..0.24f,
            onValueChange = { viewModel.updateWater(water.copy(waterLevel = it)) }
        )
        StudioSliderRow(
            label = "Wave Height",
            valueText = "${(water.waveHeight * 100).toInt()}%",
            value = water.waveHeight,
            valueRange = 0f..1f,
            onValueChange = { viewModel.updateWater(water.copy(waveHeight = it)) }
        )
        StudioSliderRow(
            label = "Wave Speed",
            valueText = String.format("%.1fx", water.waveSpeed),
            value = water.waveSpeed,
            valueRange = 0f..2f,
            onValueChange = { viewModel.updateWater(water.copy(waveSpeed = it)) }
        )
        StudioSliderRow(
            label = "Transparency",
            valueText = "${(water.transparency * 100).toInt()}%",
            value = water.transparency,
            valueRange = 0.1f..1f,
            onValueChange = { viewModel.updateWater(water.copy(transparency = it)) }
        )
        StudioSliderRow(
            label = "Shoreline Foam",
            valueText = "${(water.shorelineFoam * 100).toInt()}%",
            value = water.shorelineFoam,
            valueRange = 0f..1f,
            onValueChange = { viewModel.updateWater(water.copy(shorelineFoam = it)) }
        )
        StudioSliderRow(
            label = "Water Reflection",
            valueText = "${(water.reflection * 100).toInt()}%",
            value = water.reflection,
            valueRange = 0f..1f,
            onValueChange = { viewModel.updateWater(water.copy(reflection = it)) }
        )

        ColorSwatchPickerRow(
            label = "Shallow Water Tint",
            selectedHex = water.shallowColorHex,
            palette = listOf("#22D3EE", "#2DD4BF", "#34D399", "#38BDF8", "#67E8F9", "#F97316", "#5EEAD4"),
            onSelectHex = { viewModel.updateWater(water.copy(shallowColorHex = it)) }
        )
        ColorSwatchPickerRow(
            label = "Deep Ocean Color",
            selectedHex = water.deepColorHex,
            palette = listOf("#0369A1", "#0C4A6E", "#0F766E", "#1E3A8A", "#164E63", "#991B1B", "#4C1D95"),
            onSelectHex = { viewModel.updateWater(water.copy(deepColorHex = it)) }
        )
    }
}

@Composable
fun NatureEditorPanel(
    state: EditorUiState,
    viewModel: MiniPlanetViewModel,
    onOpenAssetLibrary: () -> Unit
) {
    val natureAssets = AssetType.entries.filter { it.category == AssetCategory.NATURE }
    val selectedObj = state.snapshot.objects.firstOrNull { it.id == state.selectedObjectId }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            StudioChip(
                label = "Tap Place",
                selected = state.natureMode == NatureToolMode.TAP_PLACE,
                onClick = { viewModel.setNatureMode(NatureToolMode.TAP_PLACE) }
            )
            StudioChip(
                label = "Brush Paint",
                selected = state.natureMode == NatureToolMode.BRUSH_PAINT,
                onClick = { viewModel.setNatureMode(NatureToolMode.BRUSH_PAINT) }
            )
            StudioChip(
                label = "Select/Edit",
                selected = state.natureMode == NatureToolMode.SELECT_EDIT,
                onClick = { viewModel.setNatureMode(NatureToolMode.SELECT_EDIT) }
            )
        }

        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(natureAssets) { asset ->
                AssetChipCard(
                    asset = asset,
                    selected = state.selectedNatureAsset == asset,
                    onClick = { viewModel.selectNatureAsset(asset) }
                )
            }
        }

        if (state.natureMode == NatureToolMode.BRUSH_PAINT) {
            StudioSliderRow(
                label = "Paint Density",
                valueText = "${state.vegetationPaintDensity}",
                value = state.vegetationPaintDensity.toFloat(),
                valueRange = 1f..10f,
                onValueChange = { viewModel.setVegetationPaintParams(it.toInt(), state.vegetationScaleVariance) }
            )
            StudioSliderRow(
                label = "Size Variance",
                valueText = "${(state.vegetationScaleVariance * 100).toInt()}%",
                value = state.vegetationScaleVariance,
                valueRange = 0f..0.6f,
                onValueChange = { viewModel.setVegetationPaintParams(state.vegetationPaintDensity, it) }
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = { viewModel.generateProceduralForest(36) },
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldBiome, contentColor = SpaceAbyss),
                modifier = Modifier
                    .weight(1f)
                    .testTag("generate_forest_button")
            ) {
                Icon(Icons.Filled.Forest, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Generate Forest")
            }
            OutlinedButton(onClick = onOpenAssetLibrary) {
                Text("Library")
            }
        }

        if (selectedObj != null) {
            SelectedObjectTransformCard(selectedObj, viewModel, showGroupAction = false)
        }
    }
}

@Composable
fun BuildingEditorPanel(
    state: EditorUiState,
    viewModel: MiniPlanetViewModel,
    onOpenAssetLibrary: () -> Unit
) {
    val buildingAssets = AssetType.entries.filter { it.category == AssetCategory.BUILDING }
    val selectedObj = state.snapshot.objects.firstOrNull { it.id == state.selectedObjectId }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                StudioChip(
                    label = "Tap Place",
                    selected = state.buildingMode == BuildingToolMode.TAP_PLACE,
                    onClick = { viewModel.setBuildingMode(BuildingToolMode.TAP_PLACE) }
                )
                StudioChip(
                    label = "Select/Edit",
                    selected = state.buildingMode == BuildingToolMode.SELECT_EDIT,
                    onClick = { viewModel.setBuildingMode(BuildingToolMode.SELECT_EDIT) }
                )
            }
            StudioChip(
                label = if (state.gridSnapEnabled) "Grid Snap ON" else "Grid Snap OFF",
                selected = state.gridSnapEnabled,
                onClick = { viewModel.toggleGridSnap() },
                modifier = Modifier.testTag("grid_snap_chip")
            )
        }

        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(buildingAssets) { asset ->
                AssetChipCard(
                    asset = asset,
                    selected = state.selectedBuildingAsset == asset,
                    onClick = { viewModel.selectBuildingAsset(asset) }
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Objects align automatically to planet curvature",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary
            )
            OutlinedButton(onClick = onOpenAssetLibrary) {
                Text("All Assets")
            }
        }

        if (selectedObj != null) {
            SelectedObjectTransformCard(selectedObj, viewModel, showGroupAction = true)
        }
    }
}

@Composable
private fun AssetChipCard(
    asset: AssetType,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .testTag("asset_${asset.name.lowercase()}"),
        color = if (selected) CyanPulse.copy(alpha = 0.2f) else SpaceSlate,
        border = BorderStroke(1.dp, if (selected) CyanPulse else GlassPanelBorder),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)) {
            Text(
                text = asset.displayName,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) CyanPulse else MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = asset.category.displayName,
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary
            )
        }
    }
}

@Composable
fun SelectedObjectTransformCard(
    obj: PlacedObject,
    viewModel: MiniPlanetViewModel,
    showGroupAction: Boolean
) {
    GlassStudioCard(borderColor = SolarAmber.copy(alpha = 0.45f)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("Selected: ${obj.assetType.displayName}", style = MaterialTheme.typography.titleMedium, color = SolarAmber)
                if (obj.groupId != null) {
                    Text("Group: ${obj.groupId}", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                }
            }
            Row {
                if (showGroupAction) {
                    IconButton(onClick = { viewModel.groupNearbyCityObjects() }) {
                        Icon(Icons.Filled.SelectAll, contentDescription = "Group Nearby", tint = CyanPulse)
                    }
                }
                IconButton(onClick = { viewModel.duplicateSelectedObject() }) {
                    Icon(Icons.Filled.ContentCopy, contentDescription = "Duplicate", tint = CyanPulse)
                }
                IconButton(onClick = { viewModel.deleteSelectedObject() }) {
                    Icon(Icons.Filled.Delete, contentDescription = "Delete", tint = CoralAlert)
                }
            }
        }
        StudioSliderRow(
            label = "Rotate Yaw",
            valueText = "${obj.yawDeg.toInt()}°",
            value = obj.yawDeg,
            valueRange = 0f..360f,
            onValueChange = { yaw -> viewModel.updateSelectedObject { it.copy(yawDeg = yaw) } }
        )
        StudioSliderRow(
            label = "Scale",
            valueText = String.format("%.2fx", obj.scale),
            value = obj.scale,
            valueRange = 0.4f..2.6f,
            onValueChange = { sc -> viewModel.updateSelectedObject { it.copy(scale = sc) } }
        )
        StudioSliderRow(
            label = "Elevation Offset",
            valueText = String.format("%+.3f", obj.heightOffset),
            value = obj.heightOffset,
            valueRange = -0.05f..0.12f,
            onValueChange = { off -> viewModel.updateSelectedObject { it.copy(heightOffset = off) } }
        )
    }
}
