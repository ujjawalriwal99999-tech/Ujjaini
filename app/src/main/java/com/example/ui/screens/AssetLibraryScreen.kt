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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Apartment
import androidx.compose.material.icons.filled.Park
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.domain.model.AssetCategory
import com.example.domain.model.AssetType
import com.example.domain.model.EditorToolTab
import com.example.engine.assets.LocalAssetMeshGenerator
import com.example.ui.theme.CyanPulse
import com.example.ui.theme.EmeraldBiome
import com.example.ui.theme.SpaceAbyss
import com.example.ui.theme.TextSecondary
import com.example.ui.viewmodel.BuildingToolMode
import com.example.ui.viewmodel.MiniPlanetViewModel
import com.example.ui.viewmodel.NatureToolMode

@Composable
fun AssetLibraryScreen(
    viewModel: MiniPlanetViewModel,
    onBack: () -> Unit,
    onEquipAndOpenEditor: () -> Unit
) {
    var filter by remember { mutableStateOf<AssetCategory?>(null) }
    val assets = remember(filter) {
        AssetType.entries.filter { filter == null || it.category == filter }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SpaceAbyss)
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("asset_library_screen")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
            Column {
                Text("Local 3D Asset Library", style = MaterialTheme.typography.titleLarge)
                Text("18 procedural offline meshes ready for placement", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            StudioChip(label = "All (${AssetType.entries.size})", selected = filter == null, onClick = { filter = null })
            StudioChip(label = "Nature", selected = filter == AssetCategory.NATURE, onClick = { filter = AssetCategory.NATURE })
            StudioChip(label = "Buildings", selected = filter == AssetCategory.BUILDING, onClick = { filter = AssetCategory.BUILDING })
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp)
                .align(Alignment.CenterHorizontally),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(assets, key = { it.name }) { asset ->
                val mesh = remember(asset) { LocalAssetMeshGenerator.getMesh(asset) }
                GlassStudioCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = if (asset.category == AssetCategory.NATURE) Icons.Filled.Park else Icons.Filled.Apartment,
                                contentDescription = asset.displayName,
                                tint = if (asset.category == AssetCategory.NATURE) EmeraldBiome else CyanPulse,
                                modifier = Modifier.size(30.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(asset.displayName, style = MaterialTheme.typography.titleMedium)
                                Text(asset.description, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                                Text(
                                    "${mesh.triangleCount} triangles • Local VBO",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = CyanPulse
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = {
                                if (asset.category == AssetCategory.NATURE) {
                                    viewModel.selectEditorTab(EditorToolTab.NATURE)
                                    viewModel.setNatureMode(NatureToolMode.TAP_PLACE)
                                    viewModel.selectNatureAsset(asset)
                                } else {
                                    viewModel.selectEditorTab(EditorToolTab.BUILDING)
                                    viewModel.setBuildingMode(BuildingToolMode.TAP_PLACE)
                                    viewModel.selectBuildingAsset(asset)
                                }
                                onEquipAndOpenEditor()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = CyanPulse, contentColor = SpaceAbyss)
                        ) {
                            Text("Equip")
                        }
                    }
                }
            }
        }
    }
}
