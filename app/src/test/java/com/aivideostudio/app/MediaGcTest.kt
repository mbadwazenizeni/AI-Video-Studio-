package com.aivideostudio.app

import com.aivideostudio.app.core.model.MediaGc
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** JVM tests for the P3.2 user-confirmed media-cleanup policy. */
class MediaGcTest {

    @Test fun candidatesExcludeReferencedAndDeduplicate() {
        val files = listOf("/w/a.mp4", "/w/b.mp3", "/w/c.png", "/w/a.mp4")
        val referenced = setOf("/w/a.mp4")
        assertEquals(listOf("/w/b.mp3", "/w/c.png"), MediaGc.candidates(files, referenced))
    }

    @Test fun allReferencedYieldsNoCandidates() {
        val files = listOf("/w/a.mp4", "/w/b.mp3")
        assertTrue(MediaGc.candidates(files, files.toSet()).isEmpty())
    }

    @Test fun emptyWorkspaceYieldsNoCandidates() {
        assertTrue(MediaGc.candidates(emptyList(), setOf("/w/a.mp4")).isEmpty())
    }

    @Test fun reclaimableBytesSumsAndClamps() {
        val sizes = mapOf("/w/a.mp4" to 1000L, "/w/b.mp3" to 2000L, "/w/missing" to -5L)
        assertEquals(3000L, MediaGc.reclaimableBytes(listOf("/w/a.mp4", "/w/b.mp3", "/w/missing")) { sizes[it] ?: 0L })
        assertEquals(0L, MediaGc.reclaimableBytes(emptyList()) { 0L })
    }

    @Test fun formatBytesHumanReadable() {
        assertEquals("500 B", MediaGc.formatBytes(500))
        assertEquals("1.5 KB", MediaGc.formatBytes(1_500))
        assertEquals("2.0 MB", MediaGc.formatBytes(2_000_000))
        assertEquals("1.50 GB", MediaGc.formatBytes(1_500_000_000))
    }
}
