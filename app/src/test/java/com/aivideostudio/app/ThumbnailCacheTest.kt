package com.aivideostudio.app

import com.aivideostudio.app.engine.ThumbnailCache
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** JVM tests for P2.5 thumbnail disk-cache key + eviction logic. */
class ThumbnailCacheTest {

    @get:Rule val tmp = TemporaryFolder()

    @Test fun cacheKeyIsDeterministic() {
        assertEquals(
            ThumbnailCache.cacheKey("/v.mp4", 1000L, 5000L),
            ThumbnailCache.cacheKey("/v.mp4", 1000L, 5000L),
        )
    }

    @Test fun cacheKeyChangesWithIdentity() {
        val base = ThumbnailCache.cacheKey("/v.mp4", 1000L, 5000L)
        assertNotEquals(base, ThumbnailCache.cacheKey("/v.mp4", 2000L, 5000L)) // mtime
        assertNotEquals(base, ThumbnailCache.cacheKey("/v.mp4", 1000L, 6000L)) // size
        assertNotEquals(base, ThumbnailCache.cacheKey("/other.mp4", 1000L, 5000L)) // path
    }

    @Test fun cacheFileUsesKeyAndJpg() {
        val dir = tmp.newFolder()
        val f = ThumbnailCache.cacheFile(dir, "abc123")
        assertEquals("abc123.jpg", f.name)
        assertEquals(dir, f.parentFile)
    }

    @Test fun evictDeletesOldestBeyondLimit() {
        val dir = tmp.newFolder()
        val now = System.currentTimeMillis()
        // Create 5 files with ascending mtimes.
        val files = (1..5).map { i ->
            val f = ThumbnailCache.cacheFile(dir, "k$i")
            f.writeText("x")
            f.setLastModified(now + i * 1000L)
            f
        }
        val deleted = ThumbnailCache.evict(dir, 3)
        assertEquals(2, deleted)
        // The two oldest (k1, k2) are gone; the three newest remain.
        assertTrue(!files[0].exists())
        assertTrue(!files[1].exists())
        assertTrue(files[2].exists())
        assertTrue(files[3].exists())
        assertTrue(files[4].exists())
    }

    @Test fun evictNoOpUnderLimit() {
        val dir = tmp.newFolder()
        ThumbnailCache.cacheFile(dir, "a").writeText("x")
        ThumbnailCache.cacheFile(dir, "b").writeText("x")
        assertEquals(0, ThumbnailCache.evict(dir, 5))
    }

    @Test fun evictIgnoresNonJpgFiles() {
        val dir = tmp.newFolder()
        ThumbnailCache.cacheFile(dir, "a").writeText("x")
        java.io.File(dir, "notes.txt").writeText("keep")
        assertEquals(0, ThumbnailCache.evict(dir, 1))
        assertTrue(java.io.File(dir, "notes.txt").exists())
    }
}
