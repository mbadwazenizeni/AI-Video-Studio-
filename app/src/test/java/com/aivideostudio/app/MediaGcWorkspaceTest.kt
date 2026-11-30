package com.aivideostudio.app

import com.aivideostudio.app.core.model.MediaGc
import com.aivideostudio.app.core.model.MediaKind
import com.aivideostudio.app.core.model.Project
import com.aivideostudio.app.core.model.TimelineAudio
import com.aivideostudio.app.core.model.TimelineClip
import com.aivideostudio.app.core.model.TimelineOverlay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * Filesystem-level JVM tests for the unified MediaGc workspace scan (P3.2 hardening):
 * reference counting across all projects, canonical-path comparison, age gating and
 * best-effort reclamation. Policy-only tests live in MediaGcTest.
 */
class MediaGcWorkspaceTest {

    @get:Rule val tmp = TemporaryFolder()

    private fun ws(): File = File(tmp.root, "workspace").apply { mkdirs() }

    private fun mediaFile(dir: File, name: String, size: Int = 100): File =
        File(dir, name).apply { writeBytes(ByteArray(size) { 1 }) }

    private fun project(
        id: String,
        clip: String? = null,
        lut: String = "",
        audio: String? = null,
        overlay: String? = null,
        proxy: String = "",
    ) = Project(
        id = id, name = id,
        clips = listOfNotNull(clip?.let { TimelineClip("c_$id", it, MediaKind.VIDEO, durationSec = 5.0, lutPath = lut, proxyPath = proxy) }),
        audioTracks = listOfNotNull(audio?.let { TimelineAudio("a_$id", it, durationSec = 3.0) }),
        overlays = listOfNotNull(overlay?.let { TimelineOverlay("o_$id", it, MediaKind.IMAGE) }),
    )

    private fun canonical(path: String) = File(path).canonicalPath

    @Test fun referencedKeepSetCollectsClipsAudioOverlaysLutsAndProxies() {
        val dir = ws()
        val clip = mediaFile(dir, "clip.mp4")
        val lut = mediaFile(dir, "look.cube")
        val audio = mediaFile(dir, "music.mp3")
        val overlay = mediaFile(dir, "sticker.png")
        val proxy = mediaFile(dir, "proxy.mp4")
        val p = project("p", clip = clip.path, lut = lut.path, audio = audio.path, overlay = overlay.path, proxy = proxy.path)
        val keep = MediaGc.referencedKeepSet(listOf(p))
        listOf(clip, lut, audio, overlay, proxy).forEach { assertTrue("missing $it", canonical(it.path) in keep) }
    }

    @Test fun blankLutAndBlankProxyAreNotReferenced() {
        val p = project("p", clip = "/clip.mp4")
        assertEquals(setOf(canonical("/clip.mp4")), MediaGc.referencedKeepSet(listOf(p)))
    }

    @Test fun unreferencedFilesReportsOnlyOrphansAndKeepsFilesSharedAcrossProjects() {
        val dir = ws()
        val onlyA = mediaFile(dir, "only_a.mp4")
        val shared = mediaFile(dir, "shared.mp4")
        val orphan = mediaFile(dir, "orphan.mp4")
        val now = System.currentTimeMillis()
        listOf(onlyA, shared, orphan).forEach { it.setLastModified(now - 60_000) }
        val projects = listOf(
            project("a", clip = onlyA.path, overlay = shared.path),
            project("b", audio = shared.path),
        )
        val orphans = MediaGc.unreferencedWorkspaceFiles(projects, dir, minAgeMillis = 0, nowMillis = now)
        assertEquals(listOf(canonical(orphan.path)), orphans.map { canonical(it.path) })
    }

    @Test fun referencedPathWithRedundantSegmentsIsStillKept() {
        val dir = ws()
        val ref = mediaFile(dir, "keep.mp4")
        val weird = File(dir, "./sub/../keep.mp4").path
        val now = System.currentTimeMillis()
        ref.setLastModified(now - 60_000)
        assertTrue(MediaGc.unreferencedWorkspaceFiles(listOf(project("p", clip = weird)), dir, 0, now).isEmpty())
    }

    @Test fun freshFilesAreAgeGatedUnlessMinAgeIsZero() {
        val dir = ws()
        val fresh = mediaFile(dir, "fresh.mp4") // lastModified defaults to now
        val now = System.currentTimeMillis()
        assertTrue(MediaGc.unreferencedWorkspaceFiles(emptyList(), dir, MediaGc.DEFAULT_MIN_AGE_MILLIS, now).isEmpty())
        assertEquals(listOf(canonical(fresh.path)), MediaGc.unreferencedWorkspaceFiles(emptyList(), dir, 0, now).map { canonical(it.path) })
    }

    @Test fun reclaimDeletesOrphansReportsBytesAndLeavesReferencedUntouched() {
        val dir = ws()
        val keep = mediaFile(dir, "keep.mp4", 40)
        val orphan = mediaFile(dir, "orphan.mp4", 120)
        val now = System.currentTimeMillis()
        listOf(keep, orphan).forEach { it.setLastModified(now - 60_000) }
        val result = MediaGc.reclaim(listOf(project("p", clip = keep.path)), dir, 0, now)
        assertEquals(1, result.filesDeleted)
        assertEquals(120L, result.bytesFreed)
        assertTrue(keep.exists())
        assertFalse(orphan.exists())
    }

    @Test fun deleteProjectFlowSimulatesReferenceCounting() {
        val dir = ws()
        val shared = mediaFile(dir, "shared.mp4", 10).path
        val mine = mediaFile(dir, "mine.mp4", 20).path
        val now = System.currentTimeMillis()
        listOf(shared, mine).forEach { File(it).setLastModified(now - 60_000) }
        val p1 = project("p1", clip = shared)
        val p2 = project("p2", clip = shared, overlay = mine)
        // p2 still references both → nothing collected
        assertEquals(0, MediaGc.reclaim(listOf(p2), dir, 0, now).filesDeleted)
        assertTrue(File(shared).exists() && File(mine).exists())
        // p2 gone too → both collected
        val result = MediaGc.reclaim(emptyList(), dir, 0, now)
        assertEquals(2, result.filesDeleted)
        assertEquals(30L, result.bytesFreed)
    }

    @Test fun emptyOrMissingWorkspaceYieldsNothing() {
        assertTrue(MediaGc.unreferencedWorkspaceFiles(emptyList(), File(tmp.root, "does-not-exist")).isEmpty())
    }

    @Test fun nestedOrphansAreCollectedDirectoriesAreNot() {
        val dir = ws()
        val nested = File(dir, "sub/dir").apply { mkdirs() }
        mediaFile(nested, "nested_orphan.mp4", 50).setLastModified(System.currentTimeMillis() - 60_000)
        val now = System.currentTimeMillis()
        val orphans = MediaGc.unreferencedWorkspaceFiles(emptyList(), dir, 0, now)
        assertEquals(1, orphans.size)
        assertTrue(nested.isDirectory) // directories are never delete targets
    }

    @Test fun summarizeCountsAndSizesWithoutDeleting() {
        val dir = ws()
        mediaFile(dir, "a.mp4", 30).setLastModified(System.currentTimeMillis() - 60_000)
        mediaFile(dir, "b.mp4", 60).setLastModified(System.currentTimeMillis() - 60_000)
        val now = System.currentTimeMillis()
        val summary = MediaGc.summarize(emptyList(), dir, 0, now)
        assertEquals(2, summary.fileCount)
        assertEquals(90L, summary.bytes)
        assertEquals(2, dir.listFiles()?.size) // nothing deleted
    }
}
