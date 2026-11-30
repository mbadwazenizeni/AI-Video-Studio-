package com.aivideostudio.app.data

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import com.aivideostudio.app.core.model.MediaKind
import com.aivideostudio.app.core.model.Project
import com.aivideostudio.app.core.model.WorkspaceMediaGc
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

/**
 * Imports picked media into the app workspace, exports results to the shared
 * gallery, and provides file-manager operations (cut / copy / paste / rename / delete).
 */
class MediaRepository(private val context: Context) {

    val workspaceDir: File get() = File(context.filesDir, "workspace").apply { mkdirs() }
    val exportsDir: File get() = File(context.filesDir, "exports").apply { mkdirs() }
    val workDir: File get() = File(context.cacheDir, "work").apply { mkdirs() }

    /** Copy a picked content URI into the private workspace; returns the file path. */
    suspend fun import(uri: Uri): String = withContext(Dispatchers.IO) {
        val name = displayName(uri) ?: "media_${UUID.randomUUID().toString().take(8)}"
        val safe = name.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val target = File(workspaceDir, "${UUID.randomUUID().toString().take(8)}_$safe")
        context.contentResolver.openInputStream(uri)?.use { input ->
            target.outputStream().use { input.copyTo(it) }
        } ?: error("Cannot open $uri")
        target.absolutePath
    }

    /** Copy a bundled asset (e.g. a sticker) into the workspace; returns the file path. */
    suspend fun importAsset(assetPath: String): String = withContext(Dispatchers.IO) {
        val safe = assetPath.substringAfterLast('/').replace(Regex("[^A-Za-z0-9._-]"), "_")
        val target = File(workspaceDir, "${UUID.randomUUID().toString().take(8)}_$safe")
        context.assets.open(assetPath).use { input ->
            target.outputStream().use { input.copyTo(it) }
        }
        target.absolutePath
    }

    fun displayName(uri: Uri): String? {
        if (uri.scheme == "file") return uri.lastPathSegment
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull()
    }

    fun newExportPath(baseName: String, ext: String): String {
        val safe = baseName.replace(Regex("[^A-Za-z0-9._-]"), "_").take(40)
        return File(exportsDir, "${safe}_${System.currentTimeMillis() / 1000}.$ext").absolutePath
    }

    /** Publish a finished file to Movies/Music/Pictures so other apps can see it. */
    suspend fun saveToGallery(path: String): String? = withContext(Dispatchers.IO) {
        val file = File(path)
        if (!file.exists()) return@withContext null
        val kind = MediaKind.fromPath(path) ?: return@withContext null
        runCatching {
            if (Build.VERSION.SDK_INT >= 29) {
                val (collection, relative) = when (kind) {
                    MediaKind.VIDEO -> MediaStore.Video.Media.EXTERNAL_CONTENT_URI to "${Environment.DIRECTORY_MOVIES}/AI Video Studio"
                    MediaKind.AUDIO -> MediaStore.Audio.Media.EXTERNAL_CONTENT_URI to "${Environment.DIRECTORY_MUSIC}/AI Video Studio"
                    MediaKind.IMAGE -> MediaStore.Images.Media.EXTERNAL_CONTENT_URI to "${Environment.DIRECTORY_PICTURES}/AI Video Studio"
                }
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, file.name)
                    put(MediaStore.MediaColumns.MIME_TYPE, mimeOf(path))
                    put(MediaStore.MediaColumns.RELATIVE_PATH, relative)
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
                val uri = context.contentResolver.insert(collection, values) ?: return@runCatching null
                context.contentResolver.openOutputStream(uri)?.use { out -> file.inputStream().use { it.copyTo(out) } }
                values.clear()
                values.put(MediaStore.MediaColumns.IS_PENDING, 0)
                context.contentResolver.update(uri, values, null, null)
                uri.toString()
            } else {
                val dir = when (kind) {
                    MediaKind.VIDEO -> Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES)
                    MediaKind.AUDIO -> Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC)
                    MediaKind.IMAGE -> Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)
                }
                val target = File(File(dir, "AI Video Studio"), file.name)
                target.parentFile?.mkdirs()
                file.copyTo(target, overwrite = true)
                Uri.fromFile(target).toString()
            }
        }.getOrNull()
    }

    fun shareIntent(path: String): Intent {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", File(path))
        return Intent(Intent.ACTION_SEND).apply {
            type = mimeOf(path)
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    // ── Workspace garbage collection (P3.2) ────────────────────────────────

    /**
     * Scan the workspace for files no project references (reference-counted across all
     * projects, canonical paths). [minAgeMillis] guards files created moments ago;
     * pass 0 when reclaiming right after an explicit project deletion. Returns a
     * summary for a confirmation dialog; nothing is deleted here.
     */
    suspend fun unreferencedWorkspaceSummary(
        projects: Collection<Project>,
        minAgeMillis: Long = WorkspaceMediaGc.DEFAULT_MIN_AGE_MILLIS,
    ): WorkspaceMediaGc.GcSummary = withContext(Dispatchers.IO) {
        WorkspaceMediaGc.summarize(projects, workspaceDir, minAgeMillis)
    }

    /** Delete unreferenced workspace media; returns files deleted + bytes freed. */
    suspend fun reclaimUnreferencedWorkspace(
        projects: Collection<Project>,
        minAgeMillis: Long = WorkspaceMediaGc.DEFAULT_MIN_AGE_MILLIS,
    ): WorkspaceMediaGc.GcResult = withContext(Dispatchers.IO) {
        WorkspaceMediaGc.reclaim(projects, workspaceDir, minAgeMillis)
    }

    // ── File manager (cut / copy / paste) ──────────────────────────────────

    data class FileClipboard(val paths: List<String>, val cut: Boolean)

    fun listFiles(dir: File): List<File> =
        dir.listFiles()?.sortedWith(compareByDescending<File> { it.isDirectory }.thenBy { it.name.lowercase() }) ?: emptyList()

    fun paste(clipboard: FileClipboard, targetDir: File): List<String> {
        targetDir.mkdirs()
        val results = mutableListOf<String>()
        for (path in clipboard.paths) {
            val src = File(path)
            if (!src.exists()) continue
            var target = File(targetDir, src.name)
            if (target.exists()) {
                target = File(targetDir, "${src.nameWithoutExtension}_${System.currentTimeMillis() % 100000}.${src.extension}")
            }
            if (clipboard.cut) src.renameTo(target) else src.copyTo(target, overwrite = false)
            results.add(target.absolutePath)
        }
        return results
    }

    fun rename(path: String, newName: String): String? {
        val src = File(path)
        val target = File(src.parentFile, newName)
        return if (src.renameTo(target)) target.absolutePath else null
    }

    fun delete(path: String): Boolean = File(path).deleteRecursively()

    fun mimeOf(path: String): String = when (path.substringAfterLast('.', "").lowercase()) {
        "mp4", "m4v" -> "video/mp4"
        "mkv" -> "video/x-matroska"
        "webm" -> "video/webm"
        "mov" -> "video/quicktime"
        "avi" -> "video/x-msvideo"
        "gif" -> "image/gif"
        "mp3" -> "audio/mpeg"
        "m4a", "aac" -> "audio/mp4"
        "wav" -> "audio/wav"
        "ogg" -> "audio/ogg"
        "opus" -> "audio/opus"
        "flac" -> "audio/flac"
        "jpg", "jpeg" -> "image/jpeg"
        "png" -> "image/png"
        "webp" -> "image/webp"
        "zip" -> "application/zip"
        "srt" -> "application/x-subrip"
        "ass" -> "text/x-ssa"
        "txt" -> "text/plain"
        else -> "application/octet-stream"
    }
}
