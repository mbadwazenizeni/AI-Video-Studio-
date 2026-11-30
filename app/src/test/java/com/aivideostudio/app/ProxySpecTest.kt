package com.aivideostudio.app

import com.aivideostudio.app.core.engine.ProxySpec
import com.aivideostudio.app.core.model.MediaKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** JVM tests for the P2.5 editing-proxy policy and transcode command. */
class ProxySpecTest {

    @Test fun needsProxyOnlyForTallVideo() {
        assertTrue(ProxySpec.needsProxy(MediaKind.VIDEO, 1080))
        assertTrue(ProxySpec.needsProxy(MediaKind.VIDEO, 2160))
        assertFalse(ProxySpec.needsProxy(MediaKind.VIDEO, 540))
        assertFalse(ProxySpec.needsProxy(MediaKind.VIDEO, 480))
        assertFalse(ProxySpec.needsProxy(MediaKind.IMAGE, 2160))
        assertFalse(ProxySpec.needsProxy(MediaKind.AUDIO, 0))
    }

    @Test fun cacheKeyIsDeterministicAndIdentitySensitive() {
        val base = ProxySpec.cacheKey("/v.mp4", 1000L, 5000L)
        assertEquals(base, ProxySpec.cacheKey("/v.mp4", 1000L, 5000L))
        assertNotEquals(base, ProxySpec.cacheKey("/v.mp4", 2000L, 5000L))
        assertNotEquals(base, ProxySpec.cacheKey("/v.mp4", 1000L, 6000L))
        assertNotEquals(base, ProxySpec.cacheKey("/other.mp4", 1000L, 5000L))
    }

    @Test fun commandScalesTo540pAndEncodesH264() {
        val cmd = ProxySpec.command("/in.mp4", "/out.mp4")
        assertEquals("/in.mp4", cmd[cmd.indexOf("-i") + 1])
        assertEquals("/out.mp4", cmd.last())
        assertEquals("scale=-2:540", cmd[cmd.indexOf("-vf") + 1])
        assertTrue(cmd.contains("libx264"))
        assertTrue(cmd.contains("28"))
        assertTrue(cmd.contains("aac"))
    }
}
