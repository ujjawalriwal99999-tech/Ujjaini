package com.example.ui.screens

import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.IosShare
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.db.PlanetProjectEntity
import com.example.domain.model.PlanetStyle
import com.example.domain.model.RenderQuality
import com.example.engine.render.PlanetGlViewport
import com.example.ui.theme.CyanPulse
import com.example.ui.theme.EmeraldBiome
import com.example.ui.theme.GlassPanelBorder
import com.example.ui.theme.SolarAmber
import com.example.ui.theme.SpaceAbyss
import com.example.ui.theme.SpaceElevated
import com.example.ui.theme.SpaceObsidian
import com.example.ui.theme.SpaceSlate
import com.example.ui.theme.TealAtmosphere
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VioletNebula
import com.example.ui.viewmodel.MiniPlanetViewModel

@Composable
fun HomeDashboardScreen(
    viewModel: MiniPlanetViewModel,
    onCreateNewPlanet: () -> Unit,
    onOpenEditor: () -> Unit,
    onOpenSavedWorlds: () -> Unit,
    onOpenAssetLibrary: () -> Unit,
    onOpenExport: () -> Unit,
    onOpenSettings: () -> Unit,
    onSelectTemplate: (PlanetStyle) -> Unit
) {
    val recentProjects by viewModel.recentProjects.collectAsStateWithLifecycle()
    val allProjects by viewModel.allProjects.collectAsStateWithLifecycle()
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val storage by viewModel.storageOverview.collectAsStateWithLifecycle()
    val crashCandidate by viewModel.crashRecoveryCandidate.collectAsStateWithLifecycle()
    val exportStatus by viewModel.exportStatus.collectAsStateWithLifecycle()

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importBackupFromUri(uri) { importedId ->
                viewModel.loadWorldIntoEditor(importedId, preferAutosave = false) {
                    onOpenEditor()
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        viewModel.refreshStorageOverview()
        viewModel.toggleAutoSpin(true)
    }

    if (crashCandidate != null) {
        AlertDialog(
            onDismissRequest = { viewModel.dismissCrashRecovery(false) },
            containerColor = SpaceSlate,
            title = { Text("Recover Unsaved World?") },
            text = {
                Text(
                    "An autosaved session for '${crashCandidate!!.name}' was found. Would you like to restore it?",
                    color = TextSecondary
                )
            },
            confirmButton = {
                Button(onClick = { viewModel.recoverCrashSession(onOpenEditor) }) {
                    Text("Recover Session")
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.dismissCrashRecovery(true) }) {
                    Text("Discard")
                }
            }
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF0E1B33), SpaceObsidian, SpaceAbyss)
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp)
                .align(Alignment.TopCenter),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Top Studio Header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Mini Planet",
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Surface(
                                color = EmeraldBiome.copy(alpha = 0.16f),
                                shape = CircleShape,
                                border = BorderStroke(1.dp, EmeraldBiome.copy(alpha = 0.4f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.CloudOff,
                                        contentDescription = "Offline Mode Active",
                                        tint = EmeraldBiome,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Text(
                                        text = "OFFLINE",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = EmeraldBiome
                                    )
                                }
                            }
                        }
                        Text(
                            text = "3D Procedural World Studio",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        IconButton(
                            onClick = onOpenAssetLibrary,
                            modifier = Modifier.testTag("home_assets_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.GridView,
                                contentDescription = "Asset Library",
                                tint = CyanPulse
                            )
                        }
                        IconButton(
                            onClick = onOpenSettings,
                            modifier = Modifier.testTag("home_settings_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Settings,
                                contentDescription = "Settings",
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            // Live 3D Interactive Hero Showcase + Create New Planet CTA
            item {
                GlassStudioCard(
                    modifier = Modifier.fillMaxWidth(),
                    borderColor = CyanPulse.copy(alpha = 0.35f)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(210.dp)
                            .clip(RoundedCornerShape(14.dp))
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
                                text = "LIVE 3D PREVIEW • DRAG TO ORBIT",
                                style = MaterialTheme.typography.labelSmall,
                                color = CyanPulse,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                        FilledTonalButton(
                            onClick = {
                                viewModel.toggleAutoSpin(false)
                                onOpenEditor()
                            },
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(10.dp)
                                .testTag("resume_active_editor_button")
                        ) {
                            Text("Open Studio")
                            Spacer(modifier = Modifier.width(4.dp))
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = "Open Studio",
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = {
                                viewModel.toggleAutoSpin(false)
                                onCreateNewPlanet()
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp)
                                .testTag("create_new_planet_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = CyanPulse, contentColor = SpaceAbyss)
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Create New Planet", fontWeight = FontWeight.Bold)
                        }

                        OutlinedButton(
                            onClick = onOpenSavedWorlds,
                            modifier = Modifier
                                .height(50.dp)
                                .testTag("my_projects_button"),
                            border = BorderStroke(1.dp, GlassPanelBorder)
                        ) {
                            Icon(Icons.Filled.FolderOpen, contentDescription = "My Projects", tint = CyanPulse)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("My Projects (${allProjects.size})")
                        }
                    }
                }
            }

            if (exportStatus != null) {
                item {
                    GlassStudioCard(borderColor = TealAtmosphere.copy(alpha = 0.5f)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = exportStatus!!,
                                style = MaterialTheme.typography.bodyMedium,
                                color = TealAtmosphere,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = { viewModel.clearBanners() }) {
                                Text("Dismiss")
                            }
                        }
                    }
                }
            }

            // Preset Planet Templates
            item {
                SectionTitleRow(title = "Preset Planet Templates", subtitle = "Tap to customize & generate")
                Spacer(modifier = Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(PlanetStyle.entries) { style ->
                        TemplatePresetCard(
                            style = style,
                            onClick = {
                                viewModel.toggleAutoSpin(false)
                                onSelectTemplate(style)
                            }
                        )
                    }
                }
            }

            // Recent Worlds
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SectionTitleRow(title = "Recent Worlds", subtitle = "${allProjects.size} saved locally")
                    TextButton(onClick = onOpenSavedWorlds) {
                        Text("View All")
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                if (recentProjects.isEmpty()) {
                    GlassStudioCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Public,
                                contentDescription = "No saved worlds",
                                tint = TextSecondary,
                                modifier = Modifier.size(32.dp)
                            )
                            Column {
                                Text("No Saved Worlds Yet", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "Create a new planet or pick a template above, sculpt terrain, and save it offline.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextSecondary
                                )
                            }
                        }
                    }
                } else {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(recentProjects, key = { it.id }) { project ->
                            RecentWorldCard(
                                project = project,
                                onClick = {
                                    viewModel.toggleAutoSpin(false)
                                    viewModel.loadWorldIntoEditor(project.id) { onOpenEditor() }
                                }
                            )
                        }
                    }
                }
            }

            // Import & Export + Rendering Quality + Storage Info
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    GlassStudioCard(
                        modifier = Modifier
                            .weight(1f)
                            .clickable { importLauncher.launch(arrayOf("*/*")) }
                            .testTag("home_import_button")
                    ) {
                        Icon(Icons.Filled.UploadFile, contentDescription = "Import Backup", tint = VioletNebula)
                        Spacer(modifier = Modifier.height(6.dp))
                        Text("Import Backup", style = MaterialTheme.typography.titleMedium)
                        Text("Load .miniplanet", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                    }

                    GlassStudioCard(
                        modifier = Modifier
                            .weight(1f)
                            .clickable {
                                viewModel.toggleAutoSpin(false)
                                onOpenExport()
                            }
                            .testTag("home_export_button")
                    ) {
                        Icon(Icons.Filled.IosShare, contentDescription = "Export Studio", tint = SolarAmber)
                        Spacer(modifier = Modifier.height(6.dp))
                        Text("Export World", style = MaterialTheme.typography.titleMedium)
                        Text("PNG, JPEG, GLB", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                    }
                }
            }

            // Rendering Quality Quick Selector
            item {
                GlassStudioCard(modifier = Modifier.fillMaxWidth()) {
                    Text("Rendering Quality", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        RenderQuality.entries.forEach { quality ->
                            StudioChip(
                                label = quality.name.lowercase().replaceFirstChar { it.uppercase() },
                                selected = prefs.renderQuality == quality,
                                onClick = { viewModel.setRenderQuality(quality) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            // Storage Information
            item {
                GlassStudioCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Filled.Storage, contentDescription = "Device Storage", tint = CyanPulse)
                            Text("Local Device Storage", style = MaterialTheme.typography.titleMedium)
                        }
                        Text(
                            text = "${formatBytesReadable(storage.availableDeviceBytes)} free",
                            style = MaterialTheme.typography.labelMedium,
                            color = TealAtmosphere
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    val usedFraction = if (storage.totalDeviceBytes > 0) {
                        ((storage.totalDeviceBytes - storage.availableDeviceBytes).toFloat() / storage.totalDeviceBytes.toFloat())
                            .coerceIn(0.02f, 1f)
                    } else 0.1f
                    LinearProgressIndicator(
                        progress = { usedFraction },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(CircleShape),
                        color = CyanPulse,
                        trackColor = SpaceElevated
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Worlds: ${formatBytesReadable(storage.usedByWorldsBytes)} • Exports Cache: ${formatBytesReadable(storage.exportsBytes)}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                }
            }
        }
    }
}

@Composable
private fun SectionTitleRow(title: String, subtitle: String) {
    Column {
        Text(text = title, style = MaterialTheme.typography.titleLarge)
        Text(text = subtitle, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
    }
}

@Composable
private fun TemplatePresetCard(style: PlanetStyle, onClick: () -> Unit) {
    val accent = parseComposeHex(style.defaultAtmosphereHex)
    Surface(
        modifier = Modifier
            .width(156.dp)
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .testTag("template_${style.name.lowercase()}"),
        color = SpaceSlate,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
        shape = MaterialTheme.shapes.medium
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            listOf(
                                parseComposeHex(style.defaultWaterShallowHex),
                                accent,
                                parseComposeHex(style.defaultSkyHex)
                            )
                        )
                    )
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = style.displayName,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = style.subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun RecentWorldCard(project: PlanetProjectEntity, onClick: () -> Unit) {
    val thumbBitmap = remember(project.thumbnailPath) {
        project.thumbnailPath?.let { path ->
            runCatching { BitmapFactory.decodeFile(path)?.asImageBitmap() }.getOrNull()
        }
    }
    Surface(
        modifier = Modifier
            .width(168.dp)
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick),
        color = SpaceSlate,
        border = BorderStroke(1.dp, GlassPanelBorder),
        shape = MaterialTheme.shapes.medium
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(92.dp)
                    .background(SpaceElevated),
                contentAlignment = Alignment.Center
            ) {
                if (thumbBitmap != null) {
                    Image(
                        bitmap = thumbBitmap,
                        contentDescription = project.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = Icons.Filled.Public,
                        contentDescription = project.name,
                        tint = CyanPulse,
                        modifier = Modifier.size(38.dp)
                    )
                }
            }
            Column(modifier = Modifier.padding(10.dp)) {
                Text(
                    text = project.name,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${project.style.lowercase().replace('_', ' ')} • ${project.objectCount} obj",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
                    maxLines = 1
                )
            }
        }
    }
}
