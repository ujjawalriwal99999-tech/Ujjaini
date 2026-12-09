package com.example.ui.screens

import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.db.PlanetProjectEntity
import com.example.ui.theme.CoralAlert
import com.example.ui.theme.CyanPulse
import com.example.ui.theme.SpaceAbyss
import com.example.ui.theme.SpaceElevated
import com.example.ui.theme.SpaceSlate
import com.example.ui.theme.TextSecondary
import com.example.ui.viewmodel.MiniPlanetViewModel

@Composable
fun SavedWorldsScreen(
    viewModel: MiniPlanetViewModel,
    onBack: () -> Unit,
    onOpenEditor: () -> Unit
) {
    val projects by viewModel.allProjects.collectAsStateWithLifecycle()
    var query by remember { mutableStateOf("") }
    var renamingProject by remember { mutableStateOf<PlanetProjectEntity?>(null) }
    var renameText by remember { mutableStateOf("") }
    var deletingProject by remember { mutableStateOf<PlanetProjectEntity?>(null) }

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

    val filtered = remember(projects, query) {
        if (query.isBlank()) projects
        else projects.filter { it.name.contains(query, ignoreCase = true) || it.style.contains(query, ignoreCase = true) }
    }

    if (renamingProject != null) {
        AlertDialog(
            onDismissRequest = { renamingProject = null },
            containerColor = SpaceSlate,
            title = { Text("Rename World") },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    label = { Text("World Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.renameSavedWorld(renamingProject!!.id, renameText)
                    renamingProject = null
                }) { Text("Rename") }
            },
            dismissButton = {
                TextButton(onClick = { renamingProject = null }) { Text("Cancel") }
            }
        )
    }

    if (deletingProject != null) {
        AlertDialog(
            onDismissRequest = { deletingProject = null },
            containerColor = SpaceSlate,
            title = { Text("Delete '${deletingProject!!.name}'?") },
            text = { Text("This removes the heightmap, objects, and thumbnail from local storage.", color = TextSecondary) },
            confirmButton = {
                Button(onClick = {
                    viewModel.deleteSavedWorld(deletingProject!!.id)
                    deletingProject = null
                }) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { deletingProject = null }) { Text("Cancel") }
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SpaceAbyss)
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("saved_worlds_screen")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
                Text("Saved Worlds (${projects.size})", style = MaterialTheme.typography.titleLarge)
            }
            OutlinedButton(onClick = { importLauncher.launch(arrayOf("*/*")) }) {
                Icon(Icons.Filled.UploadFile, contentDescription = "Import", modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Import")
            }
        }

        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("Search saved worlds or biomes...") },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp)
        )

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp)
                .align(Alignment.CenterHorizontally),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (filtered.isEmpty()) {
                item {
                    GlassStudioCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(Icons.Filled.Public, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(44.dp))
                            Spacer(modifier = Modifier.height(8.dp))
                            Text("No matching saved worlds", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Save a world from the 3D Studio or import a .miniplanet archive.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary
                            )
                        }
                    }
                }
            } else {
                items(filtered, key = { it.id }) { project ->
                    val thumb = remember(project.thumbnailPath) {
                        project.thumbnailPath?.let { runCatching { BitmapFactory.decodeFile(it)?.asImageBitmap() }.getOrNull() }
                    }
                    GlassStudioCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                viewModel.loadWorldIntoEditor(project.id) { onOpenEditor() }
                            }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(72.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(SpaceElevated),
                                contentAlignment = Alignment.Center
                            ) {
                                if (thumb != null) {
                                    Image(
                                        bitmap = thumb,
                                        contentDescription = project.name,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Icon(Icons.Filled.Public, contentDescription = project.name, tint = CyanPulse, modifier = Modifier.size(32.dp))
                                }
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(project.name, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "${project.style.lowercase().replace('_', ' ')} • Seed ${project.seed}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextSecondary
                                )
                                Text(
                                    "${project.objectCount} objects • ${formatBytesReadable(project.storageBytes)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = CyanPulse
                                )
                            }
                            IconButton(onClick = {
                                renameText = project.name
                                renamingProject = project
                            }) {
                                Icon(Icons.Filled.Edit, contentDescription = "Rename", tint = TextSecondary)
                            }
                            IconButton(onClick = { viewModel.duplicateSavedWorld(project.id) }) {
                                Icon(Icons.Filled.ContentCopy, contentDescription = "Duplicate", tint = CyanPulse)
                            }
                            IconButton(onClick = { deletingProject = project }) {
                                Icon(Icons.Filled.Delete, contentDescription = "Delete", tint = CoralAlert)
                            }
                        }
                    }
                }
            }
        }
    }
}
