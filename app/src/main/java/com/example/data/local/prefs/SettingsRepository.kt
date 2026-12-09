package com.example.data.local.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.model.RenderQuality
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "mini_planet_settings")

data class AppPreferences(
    val renderQuality: RenderQuality = RenderQuality.MEDIUM,
    val autoSaveEnabled: Boolean = true,
    val autoSaveIntervalSec: Int = 25,
    val showFpsOverlay: Boolean = true,
    val defaultGridSnap: Boolean = false,
    val hapticFeedback: Boolean = true
)

class SettingsRepository(private val context: Context) {

    private object Keys {
        val RENDER_QUALITY = stringPreferencesKey("render_quality")
        val AUTO_SAVE_ENABLED = booleanPreferencesKey("auto_save_enabled")
        val AUTO_SAVE_INTERVAL = intPreferencesKey("auto_save_interval")
        val SHOW_FPS = booleanPreferencesKey("show_fps")
        val GRID_SNAP = booleanPreferencesKey("grid_snap")
        val HAPTICS = booleanPreferencesKey("haptics")
    }

    val preferencesFlow: Flow<AppPreferences> = context.settingsDataStore.data.map { prefs ->
        val quality = prefs[Keys.RENDER_QUALITY]?.let { name ->
            RenderQuality.entries.firstOrNull { it.name == name }
        } ?: RenderQuality.MEDIUM
        AppPreferences(
            renderQuality = quality,
            autoSaveEnabled = prefs[Keys.AUTO_SAVE_ENABLED] ?: true,
            autoSaveIntervalSec = prefs[Keys.AUTO_SAVE_INTERVAL] ?: 25,
            showFpsOverlay = prefs[Keys.SHOW_FPS] ?: true,
            defaultGridSnap = prefs[Keys.GRID_SNAP] ?: false,
            hapticFeedback = prefs[Keys.HAPTICS] ?: true
        )
    }

    suspend fun setRenderQuality(quality: RenderQuality) {
        context.settingsDataStore.edit { it[Keys.RENDER_QUALITY] = quality.name }
    }

    suspend fun setAutoSaveEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.AUTO_SAVE_ENABLED] = enabled }
    }

    suspend fun setAutoSaveInterval(seconds: Int) {
        context.settingsDataStore.edit { it[Keys.AUTO_SAVE_INTERVAL] = seconds.coerceIn(10, 120) }
    }

    suspend fun setShowFpsOverlay(show: Boolean) {
        context.settingsDataStore.edit { it[Keys.SHOW_FPS] = show }
    }

    suspend fun setDefaultGridSnap(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.GRID_SNAP] = enabled }
    }

    suspend fun setHapticFeedback(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.HAPTICS] = enabled }
    }
}
