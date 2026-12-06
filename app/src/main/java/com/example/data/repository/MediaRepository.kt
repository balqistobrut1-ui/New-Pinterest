package com.example.data.repository

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import android.webkit.MimeTypeMap
import com.example.R
import com.example.data.local.MediaDao
import com.example.data.local.MediaItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

class MediaRepository(
    private val context: Context,
    private val mediaDao: MediaDao
) {
    val allMedia: Flow<List<MediaItem>> = mediaDao.observeAllMedia()

    fun observeMediaById(id: Long): Flow<MediaItem?> = mediaDao.observeMediaById(id)

    suspend fun seedSampleMediaIfEmpty() = withContext(Dispatchers.IO) {
        if (mediaDao.count() > 0) return@withContext

        val now = System.currentTimeMillis()
        val mediaDir = File(context.filesDir, "gallery_media").apply { mkdirs() }

        data class BundledSeed(
            val resId: Int,
            val fileName: String,
            val title: String,
            val collection: String,
            val fallbackRatio: Float,
            val isFavorite: Boolean
        )

        val bundled = listOf(
            BundledSeed(
                resId = R.drawable.pin_art_architecture_1796542589222,
                fileName = "seed_brutalist_concrete.jpg",
                title = "Brutalist Light Study",
                collection = "Architecture",
                fallbackRatio = 0.68f,
                isFavorite = true
            ),
            BundledSeed(
                resId = R.drawable.pin_art_interior_1796542591310,
                fileName = "seed_warm_studio_loft.jpg",
                title = "Warm Studio Loft",
                collection = "Interiors",
                fallbackRatio = 1.18f,
                isFavorite = false
            ),
            BundledSeed(
                resId = R.drawable.pin_art_fashion_1796542589958,
                fileName = "seed_editorial_drape.jpg",
                title = "Monochrome Editorial Drape",
                collection = "Editorial",
                fallbackRatio = 0.65f,
                isFavorite = true
            ),
            BundledSeed(
                resId = R.drawable.pin_art_dark_gothic_1796542590554,
                fileName = "seed_nocturne_arch.jpg",
                title = "Nocturne Archway",
                collection = "Moodboard",
                fallbackRatio = 0.82f,
                isFavorite = false
            )
        )

        val items = bundled.mapIndexed { index, seed ->
            val destFile = File(mediaDir, seed.fileName)
            if (!destFile.exists()) {
                context.resources.openRawResource(seed.resId).use { input ->
                    destFile.outputStream().use { output ->
                        input.copyTo(output)
                    }
                }
            }
            val bounds = decodeImageBounds(destFile)
            val ratio = if (bounds.first > 0 && bounds.second > 0) {
                (bounds.first.toFloat() / bounds.second.toFloat()).coerceIn(0.55f, 1.65f)
            } else {
                seed.fallbackRatio
            }
            MediaItem(
                title = seed.title,
                localFilePath = destFile.absolutePath,
                collection = seed.collection,
                aspectRatio = ratio,
                widthPx = bounds.first,
                heightPx = bounds.second,
                isFavorite = seed.isFavorite,
                createdAt = now - (index * 60_000L)
            )
        } + listOf(
            MediaItem(
                title = "Bauhaus Geometric Print",
                localFilePath = "android.resource://${context.packageName}/${R.drawable.pin_vec_bauhaus}",
                collection = "Graphics",
                aspectRatio = 0.72f,
                widthPx = 800,
                heightPx = 1110,
                isFavorite = false,
                createdAt = now - 300_000L
            ),
            MediaItem(
                title = "Botanical Pressed Study",
                localFilePath = "android.resource://${context.packageName}/${R.drawable.pin_vec_botanical}",
                collection = "Graphics",
                aspectRatio = 1.0f,
                widthPx = 900,
                heightPx = 900,
                isFavorite = true,
                createdAt = now - 360_000L
            )
        )

        mediaDao.insertAll(items)
    }

    suspend fun addLocalImage(
        sourceUri: Uri,
        title: String,
        collection: String
    ): Result<MediaItem> = withContext(Dispatchers.IO) {
        runCatching {
            val mediaDir = File(context.filesDir, "gallery_media").apply { mkdirs() }
            val mimeType = context.contentResolver.getType(sourceUri)
            val extension = MimeTypeMap.getSingleton()
                .getExtensionFromMimeType(mimeType)
                ?.takeIf { it.isNotBlank() }
                ?: "jpg"

            val destFile = File(mediaDir, "media_${UUID.randomUUID()}.$extension")
            val stream = context.contentResolver.openInputStream(sourceUri)
                ?: error("Unable to read selected image")
            stream.use { input ->
                destFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            }

            val bounds = decodeImageBounds(destFile)
            val ratio = if (bounds.first > 0 && bounds.second > 0) {
                (bounds.first.toFloat() / bounds.second.toFloat()).coerceIn(0.55f, 1.65f)
            } else {
                0.75f
            }

            val cleanTitle = title.trim().ifBlank { "Local Image" }
            val cleanCollection = collection.trim().ifBlank { "Personal" }

            val item = MediaItem(
                title = cleanTitle,
                localFilePath = destFile.absolutePath,
                collection = cleanCollection,
                aspectRatio = ratio,
                widthPx = bounds.first,
                heightPx = bounds.second
            )
            val insertedId = mediaDao.insert(item)
            item.copy(id = insertedId)
        }
    }

    suspend fun addRemoteImage(
        imageUrl: String,
        title: String,
        collection: String,
        aspectRatio: Float
    ): Result<MediaItem> = withContext(Dispatchers.IO) {
        runCatching {
            val trimmedUrl = imageUrl.trim()
            require(
                trimmedUrl.startsWith("https://", ignoreCase = true) ||
                    trimmedUrl.startsWith("http://", ignoreCase = true)
            ) {
                "Enter a valid http:// or https:// image URL"
            }

            val cleanTitle = title.trim().ifBlank {
                trimmedUrl.substringAfterLast('/').substringBefore('?').ifBlank { "Remote Media" }
            }
            val cleanCollection = collection.trim().ifBlank { "Self-Hosted" }

            val item = MediaItem(
                title = cleanTitle,
                imageUrl = trimmedUrl,
                collection = cleanCollection,
                aspectRatio = aspectRatio.coerceIn(0.55f, 1.65f)
            )
            val insertedId = mediaDao.insert(item)
            item.copy(id = insertedId)
        }
    }

    suspend fun toggleFavorite(item: MediaItem) {
        mediaDao.setFavorite(item.id, !item.isFavorite)
    }

    suspend fun updateItem(item: MediaItem) {
        mediaDao.update(item)
    }

    suspend fun deleteItem(item: MediaItem) = withContext(Dispatchers.IO) {
        mediaDao.deleteById(item.id)
        val localPath = item.localFilePath
        if (!localPath.isNullOrBlank() && localPath.startsWith(context.filesDir.absolutePath)) {
            runCatching { File(localPath).delete() }
        }
    }

    private fun decodeImageBounds(file: File): Pair<Int, Int> {
        val options = BitmapFactory.Options().apply {
            inJustDecodeBounds = true
        }
        BitmapFactory.decodeFile(file.absolutePath, options)
        return options.outWidth.coerceAtLeast(0) to options.outHeight.coerceAtLeast(0)
    }
}
