package com.example.data.local

import android.net.Uri
import androidx.room.Entity
import androidx.room.PrimaryKey
import java.io.File

@Entity(tableName = "media_items")
data class MediaItem(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val title: String,
    val imageUrl: String? = null,
    val localFilePath: String? = null,
    val collection: String = "Personal",
    val aspectRatio: Float = 0.75f,
    val widthPx: Int = 0,
    val heightPx: Int = 0,
    val isFavorite: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
) {
    val isLocalSource: Boolean
        get() = !localFilePath.isNullOrBlank()

    val displaySource: String
        get() = localFilePath?.takeIf { it.isNotBlank() }
            ?: imageUrl?.takeIf { it.isNotBlank() }
            ?: "Unknown source"

    fun resolveCoilModel(): Any? {
        val local = localFilePath?.takeIf { it.isNotBlank() }
        if (local != null) {
            return if (
                local.startsWith("android.resource://") ||
                local.startsWith("content://") ||
                local.startsWith("file://")
            ) {
                Uri.parse(local)
            } else {
                File(local)
            }
        }
        return imageUrl?.takeIf { it.isNotBlank() }
    }
}
