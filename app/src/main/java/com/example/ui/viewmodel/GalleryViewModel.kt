package com.example.ui.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.GalleryDatabase
import com.example.data.local.MediaItem
import com.example.data.repository.MediaRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface GalleryContentState {
    data object Loading : GalleryContentState
    data class Ready(
        val items: List<MediaItem>,
        val filteredItems: List<MediaItem>,
        val filterChips: List<String>
    ) : GalleryContentState
}

data class GalleryUiState(
    val content: GalleryContentState = GalleryContentState.Loading,
    val selectedFilter: String = FILTER_ALL,
    val searchQuery: String = "",
    val isSaving: Boolean = false
) {
    companion object {
        const val FILTER_ALL = "All"
        const val FILTER_FAVORITES = "Favorites"
        const val FILTER_LOCAL = "Local"
        const val FILTER_REMOTE = "URL"
    }
}

class GalleryViewModel(
    private val repository: MediaRepository
) : ViewModel() {

    private val searchQuery = MutableStateFlow("")
    private val selectedFilter = MutableStateFlow(GalleryUiState.FILTER_ALL)
    private val isSaving = MutableStateFlow(false)

    private val _snackbarEvents = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val snackbarEvents: SharedFlow<String> = _snackbarEvents.asSharedFlow()

    init {
        viewModelScope.launch {
            repository.seedSampleMediaIfEmpty()
        }
    }

    val uiState: StateFlow<GalleryUiState> = combine(
        repository.allMedia,
        selectedFilter,
        searchQuery,
        isSaving
    ) { allItems, filter, query, saving ->
        val dynamicCollections = allItems
            .map { it.collection.trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .sorted()

        val chips = buildList {
            add(GalleryUiState.FILTER_ALL)
            add(GalleryUiState.FILTER_FAVORITES)
            add(GalleryUiState.FILTER_LOCAL)
            add(GalleryUiState.FILTER_REMOTE)
            dynamicCollections.forEach { col ->
                if (!contains(col)) add(col)
            }
        }

        val normalizedQuery = query.trim().lowercase()
        val filtered = allItems.filter { item ->
            val matchesFilter = when (filter) {
                GalleryUiState.FILTER_ALL -> true
                GalleryUiState.FILTER_FAVORITES -> item.isFavorite
                GalleryUiState.FILTER_LOCAL -> item.isLocalSource
                GalleryUiState.FILTER_REMOTE -> !item.isLocalSource
                else -> item.collection.equals(filter, ignoreCase = true)
            }

            val matchesQuery = normalizedQuery.isBlank() ||
                item.title.lowercase().contains(normalizedQuery) ||
                item.collection.lowercase().contains(normalizedQuery) ||
                item.displaySource.lowercase().contains(normalizedQuery)

            matchesFilter && matchesQuery
        }

        GalleryUiState(
            content = GalleryContentState.Ready(
                items = allItems,
                filteredItems = filtered,
                filterChips = chips
            ),
            selectedFilter = filter,
            searchQuery = query,
            isSaving = saving
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = GalleryUiState()
    )

    fun observeMediaById(id: Long): Flow<MediaItem?> = repository.observeMediaById(id)

    fun updateSearchQuery(query: String) {
        searchQuery.value = query
    }

    fun selectFilter(filter: String) {
        selectedFilter.value = filter
    }

    fun addLocalImage(
        sourceUri: Uri,
        title: String,
        collection: String,
        onComplete: () -> Unit = {}
    ) {
        viewModelScope.launch {
            isSaving.value = true
            repository.addLocalImage(sourceUri, title, collection)
                .onSuccess {
                    _snackbarEvents.tryEmit("Saved local image to vault")
                    onComplete()
                }
                .onFailure { err ->
                    _snackbarEvents.tryEmit(err.message ?: "Failed to import image")
                }
            isSaving.value = false
        }
    }

    fun addRemoteImage(
        imageUrl: String,
        title: String,
        collection: String,
        aspectRatio: Float,
        onComplete: () -> Unit = {}
    ) {
        viewModelScope.launch {
            isSaving.value = true
            repository.addRemoteImage(imageUrl, title, collection, aspectRatio)
                .onSuccess {
                    _snackbarEvents.tryEmit("Added image URL to vault")
                    onComplete()
                }
                .onFailure { err ->
                    _snackbarEvents.tryEmit(err.message ?: "Invalid image URL")
                }
            isSaving.value = false
        }
    }

    fun toggleFavorite(item: MediaItem) {
        viewModelScope.launch {
            repository.toggleFavorite(item)
        }
    }

    fun deleteItem(item: MediaItem, onDeleted: () -> Unit = {}) {
        viewModelScope.launch {
            repository.deleteItem(item)
            _snackbarEvents.tryEmit("Removed \"${item.title}\"")
            onDeleted()
        }
    }

    class Factory(private val application: Application) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            val database = GalleryDatabase.getInstance(application)
            val repository = MediaRepository(application.applicationContext, database.mediaDao())
            return GalleryViewModel(repository) as T
        }
    }
}
