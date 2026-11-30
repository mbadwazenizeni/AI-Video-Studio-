package com.aivideostudio.app.core.engine

import com.aivideostudio.app.core.model.MediaKind

/**
 * Editing-proxy policy (P2.5). Tall video sources are transcoded to a 540p proxy
 * for smooth editing/preview; export always uses the original. The decision and
 * command are pure and JVM-testable; the transcode itself runs through FFmpegKit.
 */
object ProxySpec {
    const val PROXY_HEIGHT = 540

    /** Only video taller than the proxy height benefits from a proxy. */
    fun needsProxy(kind: MediaKind, height: Int): Boolean =
        kind == MediaKind.VIDEO && height > PROXY_HEIGHT

    /** Cache file name for a source identity (path + mtime + size). */
    fun cacheKey(path: String, lastModified: Long, length: Long): String =
        sha256("$path:$lastModified:$length:$PROXY_HEIGHT")

    /** FFmpeg args to transcode [source] to a 540p H.264/AAC proxy at [out]. */
    fun command(source: String, out: String): List<String> = listOf(
        "-y", "-hide_banner", "-nostdin",
        "-i", source,
        "-vf", "scale=-2:$PROXY_HEIGHT",
        "-c:v", "libx264", "-crf", "28", "-preset", "veryfast",
        "-c:a", "aac", "-b:a", "128k",
        "-movflags", "+faststart",
        out,
    )

    private fun sha256(value: String): String = java.security.MessageDigest.getInstance("SHA-256")
        .digest(value.toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02x".format(it.toInt() and 0xff) }
}
