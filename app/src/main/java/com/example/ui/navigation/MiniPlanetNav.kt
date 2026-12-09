package com.example.ui.navigation

import androidx.compose.runtime.Composable
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.ui.screens.AssetLibraryScreen
import com.example.ui.screens.ExportScreen
import com.example.ui.screens.HomeDashboardScreen
import com.example.ui.screens.PlanetCreationScreen
import com.example.ui.screens.PlanetEditorScreen
import com.example.ui.screens.SavedWorldsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SplashScreen
import com.example.ui.viewmodel.MiniPlanetViewModel

object MiniPlanetRoutes {
    const val SPLASH = "splash"
    const val HOME = "home"
    const val CREATE = "create"
    const val EDITOR = "editor"
    const val ASSETS = "assets"
    const val EXPORT = "export"
    const val SAVED = "saved"
    const val SETTINGS = "settings"
}

@Composable
fun MiniPlanetNavHost(
    viewModel: MiniPlanetViewModel = viewModel()
) {
    val navController = rememberNavController()

    NavHost(
        navController = navController,
        startDestination = MiniPlanetRoutes.SPLASH
    ) {
        composable(MiniPlanetRoutes.SPLASH) {
            SplashScreen(
                onFinished = {
                    navController.navigate(MiniPlanetRoutes.HOME) {
                        popUpTo(MiniPlanetRoutes.SPLASH) { inclusive = true }
                    }
                }
            )
        }

        composable(MiniPlanetRoutes.HOME) {
            HomeDashboardScreen(
                viewModel = viewModel,
                onCreateNewPlanet = { navController.navigate(MiniPlanetRoutes.CREATE) },
                onOpenEditor = { navController.navigate(MiniPlanetRoutes.EDITOR) },
                onOpenSavedWorlds = { navController.navigate(MiniPlanetRoutes.SAVED) },
                onOpenAssetLibrary = { navController.navigate(MiniPlanetRoutes.ASSETS) },
                onOpenExport = { navController.navigate(MiniPlanetRoutes.EXPORT) },
                onOpenSettings = { navController.navigate(MiniPlanetRoutes.SETTINGS) },
                onSelectTemplate = { style ->
                    viewModel.applyStyleTemplateToCreation(style)
                    navController.navigate(MiniPlanetRoutes.CREATE)
                }
            )
        }

        composable(MiniPlanetRoutes.CREATE) {
            PlanetCreationScreen(
                viewModel = viewModel,
                onBack = { navController.popBackStack() },
                onEnterEditor = {
                    navController.navigate(MiniPlanetRoutes.EDITOR) {
                        popUpTo(MiniPlanetRoutes.HOME)
                    }
                }
            )
        }

        composable(MiniPlanetRoutes.EDITOR) {
            PlanetEditorScreen(
                viewModel = viewModel,
                onBack = { navController.popBackStack() },
                onOpenAssetLibrary = { navController.navigate(MiniPlanetRoutes.ASSETS) },
                onOpenExport = { navController.navigate(MiniPlanetRoutes.EXPORT) }
            )
        }

        composable(MiniPlanetRoutes.ASSETS) {
            AssetLibraryScreen(
                viewModel = viewModel,
                onBack = { navController.popBackStack() },
                onEquipAndOpenEditor = {
                    navController.navigate(MiniPlanetRoutes.EDITOR) {
                        popUpTo(MiniPlanetRoutes.HOME)
                    }
                }
            )
        }

        composable(MiniPlanetRoutes.EXPORT) {
            ExportScreen(
                viewModel = viewModel,
                onBack = { navController.popBackStack() }
            )
        }

        composable(MiniPlanetRoutes.SAVED) {
            SavedWorldsScreen(
                viewModel = viewModel,
                onBack = { navController.popBackStack() },
                onOpenEditor = {
                    navController.navigate(MiniPlanetRoutes.EDITOR) {
                        popUpTo(MiniPlanetRoutes.HOME)
                    }
                }
            )
        }

        composable(MiniPlanetRoutes.SETTINGS) {
            SettingsScreen(
                viewModel = viewModel,
                onBack = { navController.popBackStack() }
            )
        }
    }
}
