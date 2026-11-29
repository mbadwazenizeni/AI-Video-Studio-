package com.aivideostudio.app.ui.components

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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import coil.compose.AsyncImage
import com.aivideostudio.app.core.model.MediaKind
import com.aivideostudio.app.engine.ThumbnailCache
import java.io.File

/** Lightweight poster frame for imported local media, disk-cached for video. */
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
            val context = LocalContext.current
            val file by produceState<File?>(null, path) {
                value = ThumbnailCache.thumbnailFor(context, path)
            }
            if (file != null) {
                AsyncImage(
                    model = file,
                    contentDescription = "Video thumbnail",
                    contentScale = ContentScale.Crop,
                    modifier = modifier.background(Color(0xFF12121C)),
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
