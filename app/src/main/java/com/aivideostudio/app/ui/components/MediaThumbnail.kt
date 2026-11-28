package com.aivideostudio.app.ui.components

import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import coil.compose.AsyncImage
import com.aivideostudio.app.core.model.MediaKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Lightweight poster frame for imported local media, generated off the UI thread. */
@Composable
fun MediaThumbnail(path: String, kind: MediaKind, modifier: Modifier = Modifier) {
    when {
        kind == MediaKind.IMAGE -> AsyncImage(
            model = File(path),
            contentDescription = "Media thumbnail",
            contentScale = ContentScale.Crop,
            modifier = modifier.background(Color(0xFF12121C)),
        )
        kind == MediaKind.VIDEO -> {
            val bitmap by produceState<Bitmap?>(initialValue = null, path) {
                value = withContext(Dispatchers.IO) {
                    if (!File(path).exists()) return@withContext null
                    val retriever = MediaMetadataRetriever()
                    try {
                        retriever.setDataSource(path)
                        val frame = retriever.getFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                        if (frame != null && (frame.width > 360 || frame.height > 240)) {
                            val scale = minOf(360f / frame.width, 240f / frame.height, 1f)
                            Bitmap.createScaledBitmap(
                                frame,
                                (frame.width * scale).toInt().coerceAtLeast(1),
                                (frame.height * scale).toInt().coerceAtLeast(1),
                                true,
                            ).also { if (it !== frame) frame.recycle() }
                        } else frame
                    } catch (_: Exception) {
                        null
                    } finally {
                        runCatching { retriever.release() }
                    }
                }
            }
            if (bitmap != null) {
                Image(
                    bitmap = bitmap!!.asImageBitmap(),
                    contentDescription = "Video thumbnail",
                    contentScale = ContentScale.Crop,
                    modifier = modifier,
                )
            } else {
                Box(modifier.background(Color(0xFF12121C)), contentAlignment = Alignment.Center) {
                    Icon(Icons.Outlined.Movie, contentDescription = null, tint = Color(0xFF8A8A9A))
                }
            }
        }
        else -> Box(modifier.background(Color(0xFF12121C)), contentAlignment = Alignment.Center) {
            Icon(Icons.Outlined.Movie, contentDescription = null, tint = Color(0xFF8A8A9A))
        }
    }
}
