package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.model.RenderQuality
import com.example.engine.export.ImageExportFormat
import com.example.ui.theme.CyanPulse
import com.example.ui.theme.EmeraldBiome
import com.example.ui.theme.SolarAmber
import com.example.ui.theme.SpaceAbyss
import com.example.ui.theme.SpaceObsidian
import com.example.ui.theme.TealAtmosphere
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VioletNebula
import com.example.ui.viewmodel.MiniPlanetViewModel

@Composable
fun ExportScreen(
    viewModel: MiniPlanetViewModel,
    onBack: () -> Unit
) {
    val editorState by viewModel.editorState.collectAsStateWithLifecycle()
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val previewBitmap by viewModel.capturedExportPreview.collectAsStateWithLifecycle()
    val exportStatus by viewModel.exportStatus.collectAsStateWithLifecycle()
    val isExporting by viewModel.isExporting.collectAsStateWithLifecycle()

    val safeFileBase = editorState.snapshot.name.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "mini_planet" }

    val glbLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("model/gltf-binary")
    ) { uri ->
        if (uri != null) viewModel.exportGlbToUri(uri)
    }

    val backupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        if (uri != null) viewModel.exportBackupToUri(uri)
    }

    LaunchedEffect(Unit) {
        viewModel.capturePreviewForExport()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SpaceAbyss)
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("export_screen")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("export_back_button")) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
            Column {
                Text("Export & Share Studio", style = MaterialTheme.typography.titleLarge)
                Text(editorState.snapshot.name, style = MaterialTheme.typography.bodyMedium, color = CyanPulse)
            }
        }

        if (isExporting) {
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth(),
                color = CyanPulse
            )
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp)
                .align(Alignment.CenterHorizontally),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Render Snapshot Preview
            item {
                GlassStudioCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("OpenGL Frame Preview", style = MaterialTheme.typography.titleMedium)
                        OutlinedButton(onClick = { viewModel.capturePreviewForExport() }) {
                            Icon(Icons.Filled.CameraAlt, contentDescription = "Refresh Capture", modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Refresh")
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(210.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(SpaceObsidian),
                        contentAlignment = Alignment.Center
                    ) {
                        if (previewBitmap != null) {
                            Image(
                                bitmap = previewBitmap!!.asImageBitmap(),
                                contentDescription = "Captured 3D Planet Render",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Text("Open 3D Editor first or tap Refresh to capture live frame", color = TextSecondary)
                        }
                    }
                }
            }

            if (exportStatus != null) {
                item {
                    GlassStudioCard(borderColor = TealAtmosphere.copy(alpha = 0.5f)) {
                        Text(exportStatus!!, style = MaterialTheme.typography.bodyLarge, color = TealAtmosphere)
                    }
                }
            }

            // Render Quality Selector
            item {
                GlassStudioCard {
                    Text("Export Mesh & Render Quality", style = MaterialTheme.typography.titleMedium)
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

            // Image Export (PNG & JPEG)
            item {
                GlassStudioCard {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Filled.Image, contentDescription = null, tint = CyanPulse)
                        Text("Planet Image Render", style = MaterialTheme.typography.titleMedium)
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        "Saves your edited 3D planet render directly to Pictures/MiniPlanet offline.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = { viewModel.exportImageToGallery(ImageExportFormat.PNG) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("export_png_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = CyanPulse, contentColor = SpaceAbyss)
                        ) {
                            Text("Export PNG", fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = { viewModel.exportImageToGallery(ImageExportFormat.JPEG) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("export_jpeg_button")
                        ) {
                            Text("Export JPEG")
                        }
                    }
                }
            }

            // 3D GLB Export
            item {
                GlassStudioCard(borderColor = SolarAmber.copy(alpha = 0.4f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Filled.ViewInAr, contentDescription = null, tint = SolarAmber)
                        Text("3D Model Export (.glb)", style = MaterialTheme.typography.titleMedium)
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        "Binary glTF 2.0 package containing your sculpted terrain mesh, ocean sphere, vertex colors, and all ${editorState.snapshot.objects.size} placed 3D objects.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        onClick = { glbLauncher.launch("$safeFileBase.glb") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("export_glb_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = SolarAmber, contentColor = SpaceAbyss)
                    ) {
                        Text("Export .GLB 3D Scene", fontWeight = FontWeight.Bold)
                    }
                }
            }

            // Project Backup Export
            item {
                GlassStudioCard(borderColor = VioletNebula.copy(alpha = 0.4f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Filled.Archive, contentDescription = null, tint = VioletNebula)
                        Text("Full Project Backup (.miniplanet)", style = MaterialTheme.typography.titleMedium)
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        "Portable offline archive preserving heightmap, seed, materials, water, weather, lighting, and objects.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        onClick = { backupLauncher.launch("$safeFileBase.miniplanet") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("export_backup_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldBiome, contentColor = SpaceAbyss)
                    ) {
                        Text("Export Project Backup", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
