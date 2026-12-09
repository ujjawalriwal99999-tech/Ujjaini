package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.model.PlanetShape
import com.example.domain.model.PlanetStyle
import com.example.domain.model.SurfaceType
import com.example.engine.render.PlanetGlViewport
import com.example.ui.theme.CyanPulse
import com.example.ui.theme.SpaceAbyss
import com.example.ui.theme.SpaceObsidian
import com.example.ui.theme.TextSecondary
import com.example.ui.viewmodel.MiniPlanetViewModel
import kotlin.random.Random

@Composable
fun PlanetCreationScreen(
    viewModel: MiniPlanetViewModel,
    onBack: () -> Unit,
    onEnterEditor: () -> Unit
) {
    val config by viewModel.creationConfig.collectAsStateWithLifecycle()
    val name by viewModel.creationName.collectAsStateWithLifecycle()
    val editorState by viewModel.editorState.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        viewModel.previewCreationConfigLive()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SpaceAbyss)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Top Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("creation_back_button")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
                Text("Planet Generator", style = MaterialTheme.typography.titleLarge)
            }
            OutlinedButton(
                onClick = { viewModel.previewCreationConfigLive() },
                modifier = Modifier.testTag("creation_regenerate_preview")
            ) {
                Icon(Icons.Filled.Refresh, contentDescription = "Regenerate Preview", modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Preview")
            }
        }

        // Live 3D Interactive Planet Preview Viewport
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(240.dp)
                .padding(horizontal = 14.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(SpaceObsidian)
        ) {
            PlanetGlViewport(
                renderer = viewModel.renderer,
                isInteractiveBrushMode = false,
                modifier = Modifier.fillMaxSize()
            )
            Surface(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(10.dp),
                color = SpaceAbyss.copy(alpha = 0.72f),
                shape = CircleShape
            ) {
                Text(
                    text = "SEED ${config.seed} • ${config.style.displayName.uppercase()}",
                    style = MaterialTheme.typography.labelSmall,
                    color = CyanPulse,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }
            if (editorState.isGenerating) {
                CircularProgressIndicator(
                    modifier = Modifier.align(Alignment.Center),
                    color = CyanPulse
                )
            }
        }

        // Generator Controls
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .widthIn(max = 760.dp)
                .align(Alignment.CenterHorizontally),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                GlassStudioCard {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { viewModel.setCreationName(it) },
                        label = { Text("Planet Name") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("planet_name_input")
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("Random Seed", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                            Text("${config.seed}", style = MaterialTheme.typography.titleMedium, color = CyanPulse)
                        }
                        OutlinedButton(
                            onClick = {
                                viewModel.setCreationConfig(config.copy(seed = Random.nextLong(10000L, 999999L)))
                                viewModel.previewCreationConfigLive()
                            },
                            modifier = Modifier.testTag("randomize_seed_button")
                        ) {
                            Icon(Icons.Filled.Casino, contentDescription = "Randomize Seed", modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("New Seed")
                        }
                    }
                }
            }

            item {
                GlassStudioCard {
                    Text("Planet Style", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(8.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(PlanetStyle.entries) { style ->
                            StudioChip(
                                label = style.displayName,
                                selected = config.style == style,
                                onClick = { viewModel.applyStyleTemplateToCreation(style) }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    Text("Planet Shape", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(8.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(PlanetShape.entries) { shape ->
                            StudioChip(
                                label = shape.displayName,
                                selected = config.shape == shape,
                                onClick = {
                                    viewModel.setCreationConfig(config.copy(shape = shape))
                                    viewModel.previewCreationConfigLive()
                                }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    Text("Surface Type", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(8.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(SurfaceType.entries) { surface ->
                            StudioChip(
                                label = surface.displayName,
                                selected = config.surfaceType == surface,
                                onClick = {
                                    viewModel.setCreationConfig(config.copy(surfaceType = surface))
                                    viewModel.previewCreationConfigLive()
                                }
                            )
                        }
                    }
                }
            }

            item {
                GlassStudioCard {
                    Text("Procedural Geometry Parameters", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(8.dp))

                    StudioSliderRow(
                        label = "Planet Size",
                        valueText = String.format("%.2fx", config.planetSize),
                        value = config.planetSize,
                        valueRange = 0.7f..1.35f,
                        onValueChange = { viewModel.setCreationConfig(config.copy(planetSize = it)) }
                    )
                    StudioSliderRow(
                        label = "Terrain Density",
                        valueText = "${(config.terrainDensity * 100).toInt()}%",
                        value = config.terrainDensity,
                        valueRange = 0.2f..1.0f,
                        onValueChange = { viewModel.setCreationConfig(config.copy(terrainDensity = it)) }
                    )
                    StudioSliderRow(
                        label = "Terrain Height",
                        valueText = "${(config.terrainHeight * 100).toInt()}%",
                        value = config.terrainHeight,
                        valueRange = 0.08f..0.44f,
                        onValueChange = { viewModel.setCreationConfig(config.copy(terrainHeight = it)) }
                    )
                    StudioSliderRow(
                        label = "Mountain Distribution",
                        valueText = "${(config.mountainDistribution * 100).toInt()}%",
                        value = config.mountainDistribution,
                        valueRange = 0.0f..1.0f,
                        onValueChange = { viewModel.setCreationConfig(config.copy(mountainDistribution = it)) }
                    )
                    StudioSliderRow(
                        label = "Island Generation",
                        valueText = "${(config.islandGeneration * 100).toInt()}%",
                        value = config.islandGeneration,
                        valueRange = 0.0f..1.0f,
                        onValueChange = { viewModel.setCreationConfig(config.copy(islandGeneration = it)) }
                    )
                    StudioSliderRow(
                        label = "Land / Ocean Ratio",
                        valueText = "${(config.landOceanRatio * 100).toInt()}% Land",
                        value = config.landOceanRatio,
                        valueRange = 0.15f..0.85f,
                        onValueChange = { viewModel.setCreationConfig(config.copy(landOceanRatio = it)) }
                    )
                }
            }
        }

        // Bottom Generate Action
        Surface(color = SpaceObsidian, tonalElevation = 6.dp) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = { viewModel.previewCreationConfigLive() },
                    modifier = Modifier.height(50.dp)
                ) {
                    Text("Apply & Preview")
                }
                Button(
                    onClick = { viewModel.createNewPlanetAndEnterEditor(onReady = onEnterEditor) },
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("launch_3d_editor_button"),
                    colors = ButtonDefaults.buttonColors(containerColor = CyanPulse, contentColor = SpaceAbyss)
                ) {
                    Icon(Icons.Filled.Check, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Enter 3D Studio", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
