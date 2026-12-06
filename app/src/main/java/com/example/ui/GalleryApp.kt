package com.example.ui

import android.app.Application
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.ui.screens.GalleryGridScreen
import com.example.ui.screens.MediaDetailScreen
import com.example.ui.theme.PinVaultTheme
import com.example.ui.viewmodel.GalleryViewModel

object GalleryRoutes {
    const val GRID = "gallery_grid"
    const val DETAIL = "media_detail/{mediaId}"

    fun detail(mediaId: Long): String = "media_detail/$mediaId"
}

@Composable
fun GalleryApp() {
    val context = LocalContext.current
    val application = context.applicationContext as Application
    val viewModel: GalleryViewModel = viewModel(
        factory = GalleryViewModel.Factory(application)
    )

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val navController = rememberNavController()

    LaunchedEffect(Unit) {
        viewModel.snackbarEvents.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    PinVaultTheme {
        NavHost(
            navController = navController,
            startDestination = GalleryRoutes.GRID
        ) {
            composable(GalleryRoutes.GRID) {
                GalleryGridScreen(
                    uiState = uiState,
                    snackbarHostState = snackbarHostState,
                    onSearchQueryChange = viewModel::updateSearchQuery,
                    onSelectFilter = viewModel::selectFilter,
                    onMediaClick = { item ->
                        navController.navigate(GalleryRoutes.detail(item.id))
                    },
                    onToggleFavorite = viewModel::toggleFavorite,
                    onAddLocalImage = viewModel::addLocalImage,
                    onAddRemoteImage = viewModel::addRemoteImage
                )
            }

            composable(
                route = GalleryRoutes.DETAIL,
                arguments = listOf(navArgument("mediaId") { type = NavType.LongType })
            ) { backStackEntry ->
                val mediaId = backStackEntry.arguments?.getLong("mediaId") ?: -1L
                val mediaItem by viewModel.observeMediaById(mediaId)
                    .collectAsStateWithLifecycle(initialValue = null)

                MediaDetailScreen(
                    mediaItem = mediaItem,
                    onBack = { navController.popBackStack() },
                    onToggleFavorite = viewModel::toggleFavorite,
                    onDeleteItem = { item ->
                        viewModel.deleteItem(item) {
                            navController.popBackStack()
                        }
                    }
                )
            }
        }
    }
}
