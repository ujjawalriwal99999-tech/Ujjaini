package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.domain.model.MaterialSlot
import com.example.domain.model.WeatherType
import com.example.ui.theme.TextSecondary
import com.example.ui.viewmodel.EditorUiState
import com.example.ui.viewmodel.MiniPlanetViewModel

@Composable
fun WeatherEditorPanel(
    state: EditorUiState,
    viewModel: MiniPlanetViewModel
) {
    val weather = state.snapshot.weatherConfig
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text("Local Weather & Atmosphere Simulation", style = MaterialTheme.typography.titleMedium)
        Text(
            "Visual particle & cloud simulation (non-meteorological)",
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary
        )

        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(WeatherType.entries) { type ->
                StudioChip(
                    label = type.displayName,
                    selected = weather.weatherType == type,
                    onClick = { viewModel.updateWeather(weather.copy(weatherType = type)) },
                    modifier = Modifier.testTag("weather_${type.name.lowercase()}")
                )
            }
        }

        StudioSliderRow(
            label = "Weather Intensity",
            valueText = "${(weather.intensity * 100).toInt()}%",
            value = weather.intensity,
            valueRange = 0f..1f,
            onValueChange = { viewModel.updateWeather(weather.copy(intensity = it)) }
        )
        StudioSliderRow(
            label = "Cloud Density",
            valueText = "${(weather.cloudDensity * 100).toInt()}%",
            value = weather.cloudDensity,
            valueRange = 0f..1f,
            onValueChange = { viewModel.updateWeather(weather.copy(cloudDensity = it)) }
        )
        StudioSliderRow(
            label = "Wind Speed",
            valueText = "${(weather.windSpeed * 100).toInt()}%",
            value = weather.windSpeed,
            valueRange = 0f..1f,
            onValueChange = { viewModel.updateWeather(weather.copy(windSpeed = it)) }
        )
        StudioSliderRow(
            label = "Wind Direction",
            valueText = "${weather.windDirectionDeg.toInt()}°",
            value = weather.windDirectionDeg,
            valueRange = 0f..360f,
            onValueChange = { viewModel.updateWeather(weather.copy(windDirectionDeg = it)) }
        )
        StudioSliderRow(
            label = "Atmospheric Fog",
            valueText = "${(weather.fogDensity * 100).toInt()}%",
            value = weather.fogDensity,
            valueRange = 0f..0.85f,
            onValueChange = { viewModel.updateWeather(weather.copy(fogDensity = it)) }
        )

        if (weather.weatherType == WeatherType.STORM) {
            StudioSwitchRow(
                label = "Storm Lightning Flashes",
                checked = weather.stormLightning,
                onCheckedChange = { viewModel.updateWeather(weather.copy(stormLightning = it)) }
            )
        }
    }
}

@Composable
fun LightingEditorPanel(
    state: EditorUiState,
    viewModel: MiniPlanetViewModel
) {
    val lighting = state.snapshot.lightingConfig
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StudioChip(
                label = "Sunrise",
                selected = lighting.timeOfDayHours in 5.5f..7.2f,
                onClick = { viewModel.updateLighting(lighting.copy(timeOfDayHours = 6.3f, autoCycle = false)) }
            )
            StudioChip(
                label = "Noon",
                selected = lighting.timeOfDayHours in 11f..13.5f,
                onClick = { viewModel.updateLighting(lighting.copy(timeOfDayHours = 12.0f, autoCycle = false)) }
            )
            StudioChip(
                label = "Sunset",
                selected = lighting.timeOfDayHours in 17.2f..19.2f,
                onClick = { viewModel.updateLighting(lighting.copy(timeOfDayHours = 18.2f, autoCycle = false)) }
            )
            StudioChip(
                label = "Night",
                selected = lighting.timeOfDayHours < 4.5f || lighting.timeOfDayHours > 20.5f,
                onClick = { viewModel.updateLighting(lighting.copy(timeOfDayHours = 23.0f, autoCycle = false)) }
            )
        }

        val hours = lighting.timeOfDayHours.toInt()
        val mins = ((lighting.timeOfDayHours - hours) * 60).toInt()
        StudioSliderRow(
            label = "Time of Day",
            valueText = String.format("%02d:%02d", hours, mins),
            value = lighting.timeOfDayHours,
            valueRange = 0f..24f,
            onValueChange = { viewModel.updateLighting(lighting.copy(timeOfDayHours = it)) }
        )

        StudioSwitchRow(
            label = "Auto Day / Night Cycle",
            subtitle = "Continuously orbits sunlight around the globe",
            checked = lighting.autoCycle,
            onCheckedChange = { viewModel.updateLighting(lighting.copy(autoCycle = it)) }
        )

        StudioSliderRow(
            label = "Sun Azimuth",
            valueText = "${lighting.sunAzimuthDeg.toInt()}°",
            value = lighting.sunAzimuthDeg,
            valueRange = 0f..360f,
            onValueChange = { viewModel.updateLighting(lighting.copy(sunAzimuthDeg = it)) }
        )
        StudioSliderRow(
            label = "Sunlight Intensity",
            valueText = String.format("%.2f", lighting.directionalIntensity),
            value = lighting.directionalIntensity,
            valueRange = 0.2f..2.0f,
            onValueChange = { viewModel.updateLighting(lighting.copy(directionalIntensity = it)) }
        )
        StudioSliderRow(
            label = "Ambient Light",
            valueText = String.format("%.2f", lighting.ambientIntensity),
            value = lighting.ambientIntensity,
            valueRange = 0.05f..0.9f,
            onValueChange = { viewModel.updateLighting(lighting.copy(ambientIntensity = it)) }
        )
        StudioSliderRow(
            label = "Atmospheric Glow",
            valueText = "${(lighting.atmosphereGlow * 100).toInt()}%",
            value = lighting.atmosphereGlow,
            valueRange = 0f..1.2f,
            onValueChange = { viewModel.updateLighting(lighting.copy(atmosphereGlow = it)) }
        )
        StudioSwitchRow(
            label = "Planetary Shadows",
            checked = lighting.shadowsEnabled,
            onCheckedChange = { viewModel.updateLighting(lighting.copy(shadowsEnabled = it)) }
        )

        ColorSwatchPickerRow(
            label = "Atmosphere Rim Color",
            selectedHex = lighting.atmosphereColorHex,
            palette = listOf("#38BDF8", "#2DD4BF", "#F59E0B", "#FB7185", "#C084FC", "#A5F3FC", "#34D399"),
            onSelectHex = { viewModel.updateLighting(lighting.copy(atmosphereColorHex = it)) }
        )
        ColorSwatchPickerRow(
            label = "Deep Sky Backdrop",
            selectedHex = lighting.skyColorHex,
            palette = listOf("#0B192C", "#071526", "#170C2E", "#1C0B0B", "#26140D", "#05070D"),
            onSelectHex = { viewModel.updateLighting(lighting.copy(skyColorHex = it)) }
        )
    }
}

@Composable
fun MaterialsEditorPanel(
    state: EditorUiState,
    viewModel: MiniPlanetViewModel
) {
    val activeSlot = state.selectedMaterialSlot
    val activeMat = state.snapshot.materials.firstOrNull { it.slot == activeSlot }
        ?: state.snapshot.materials.first()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Surface Material Studio", style = MaterialTheme.typography.titleMedium)
            OutlinedButton(onClick = { viewModel.resetMaterialsToStyle() }) {
                Icon(Icons.Filled.Refresh, contentDescription = "Reset Materials", modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Reset")
            }
        }

        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(MaterialSlot.entries) { slot ->
                StudioChip(
                    label = slot.displayName,
                    selected = activeSlot == slot,
                    onClick = { viewModel.selectMaterialSlot(slot) }
                )
            }
        }

        Spacer(modifier = Modifier.height(2.dp))
        ColorSwatchPickerRow(
            label = "${activeSlot.displayName} Albedo Color",
            selectedHex = activeMat.colorHex,
            palette = listOf(
                "#3B9E4B", "#22C55E", "#2DD4BF", "#E3C888", "#E8A85C",
                "#6D7682", "#475569", "#F1F5F9", "#A5F3FC", "#0284C7",
                "#F97316", "#EF4444", "#7C583B", "#6D28D9", "#EC4899"
            ),
            onSelectHex = { viewModel.updateMaterial(activeMat.copy(colorHex = it)) }
        )

        StudioSliderRow(
            label = "Roughness",
            valueText = "${(activeMat.roughness * 100).toInt()}%",
            value = activeMat.roughness,
            valueRange = 0.05f..1f,
            onValueChange = { viewModel.updateMaterial(activeMat.copy(roughness = it)) }
        )
        StudioSliderRow(
            label = "Metallic",
            valueText = "${(activeMat.metallic * 100).toInt()}%",
            value = activeMat.metallic,
            valueRange = 0f..1f,
            onValueChange = { viewModel.updateMaterial(activeMat.copy(metallic = it)) }
        )
        StudioSliderRow(
            label = "Reflection",
            valueText = "${(activeMat.reflection * 100).toInt()}%",
            value = activeMat.reflection,
            valueRange = 0f..1f,
            onValueChange = { viewModel.updateMaterial(activeMat.copy(reflection = it)) }
        )
        StudioSliderRow(
            label = "Procedural Texture Scale",
            valueText = String.format("%.1fx", activeMat.textureScale),
            value = activeMat.textureScale,
            valueRange = 0.5f..5.0f,
            onValueChange = { viewModel.updateMaterial(activeMat.copy(textureScale = it)) }
        )
        StudioSliderRow(
            label = "Normal Micro-Detail",
            valueText = "${(activeMat.normalDetail * 100).toInt()}%",
            value = activeMat.normalDetail,
            valueRange = 0f..1f,
            onValueChange = { viewModel.updateMaterial(activeMat.copy(normalDetail = it)) }
        )
    }
}
