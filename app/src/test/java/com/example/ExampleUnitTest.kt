package com.example

import com.example.data.local.MediaItem
import com.example.ui.viewmodel.GalleryUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ExampleUnitTest {

    @Test
    fun localFilePathResolvesToFileAndMarksLocalSource() {
        val item = MediaItem(
            id = 1L,
            title = "Studio Sketch",
            localFilePath = "/data/user/0/com.example/files/gallery_media/sample.jpg"
        )
        assertTrue(item.isLocalSource)
        assertTrue(item.resolveCoilModel() is File)
        assertEquals("/data/user/0/com.example/files/gallery_media/sample.jpg", item.displaySource)
    }

    @Test
    fun remoteImageUrlResolvesToStringAndMarksRemoteSource() {
        val item = MediaItem(
            id = 2L,
            title = "Self-Hosted Photo",
            imageUrl = "https://nas.local/photos/sunset.jpg"
        )
        assertFalse(item.isLocalSource)
        assertEquals("https://nas.local/photos/sunset.jpg", item.resolveCoilModel())
        assertEquals("https://nas.local/photos/sunset.jpg", item.displaySource)
    }

    @Test
    fun defaultGalleryUiStateStartsWithAllFilter() {
        val state = GalleryUiState()
        assertEquals(GalleryUiState.FILTER_ALL, state.selectedFilter)
        assertEquals("", state.searchQuery)
        assertFalse(state.isSaving)
    }
}
