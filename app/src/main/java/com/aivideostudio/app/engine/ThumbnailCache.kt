package com.aivideostudio.app.engine

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest

/**
 * Disk-cached video poster frames keyed by path + mtime + size, so scrolling the
 * timeline / project list does not re-decode a frame per composition. The cache-key
 * and eviction logic is pure and JVM-testable; frame extraction uses Android's
 * MediaMetadataRetriever off the UI thread.
 */
object ThumbnailCache {

    private const val MAX_FILES = 200

    /** Stable cache key for a source file's identity (path + modification time + size). */
    fun cacheKey(path: String, lastModified: Long, length: Long): String =
        sha256("$path:$lastModified:$length")

    /** The cache file for a key within [cacheDir]. */
    fun cacheFile(cacheDir: File, key: String): File = File(cacheDir, "$key.jpg")

    /**
     * Keep at most [maxFiles] entries, deleting the oldest (by lastModified) first.
     * Returns the number of files deleted. Pure file logic, JVM-testable.
     */
    fun evict(cacheDir: File, maxFiles: Int): Int {
        val files = cacheDir.listFiles { f -> f.isFile && f.name.endsWith(".jpg") } ?: return 0
        if (files.size <= maxFiles) return 0
        val sorted = files.sortedBy { it.lastModified() }
        var deleted = 0
        for (i in 0 until files.size - maxFiles) {
            if (sorted[i].delete()) deleted++
        }
        return deleted
    }

    /** Return a cached poster frame for [path], generating and caching it on first use. */
    suspend fun thumbnailFor(context: Context, path: String): File? = withContext(Dispatchers.IO) {
        val source = File(path)
        if (!source.isFile) return@withContext null
        val dir = File(context.cacheDir, "thumbnails").apply { mkdirs() }
        val key = cacheKey(source.canonicalPath, source.lastModified(), source.length())
        val cached = cacheFile(dir, key)
        if (cached.isFile && cached.length() > 0) return@withContext cached

        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(path)
            val frame = retriever.getFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: return@withContext null
            val scale = minOf(360f / frame.width, 240f / frame.height, 1f)
            val scaled = if (scale < 1f) {
                Bitmap.createScaledBitmap(
                    frame,
                    (frame.width * scale).toInt().coerceAtLeast(1),
                    (frame.height * scale).toInt().coerceAtLeast(1),
                    true,
                )
            } else frame
            val tmp = File(dir, "$key.tmp.jpg")
            tmp.outputStream().use { scaled.compress(Bitmap.CompressFormat.JPEG, 85, it) }
            if (scaled !== frame) frame.recycle()
            scaled.recycle()
            if (cached.exists()) cached.delete()
            val result = if (tmp.renameTo(cached)) cached else { tmp.delete(); null }
            evict(dir, MAX_FILES)
            result
        } catch (_: Exception) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun sha256(value: String): String = MessageDigest.getInstance("SHA-256")
        .digest(value.toByteArray(Charsets.UTF_8))
        .joinToString("") { byte -> "%02x".format(byte.toInt() and 0xff) }
}
