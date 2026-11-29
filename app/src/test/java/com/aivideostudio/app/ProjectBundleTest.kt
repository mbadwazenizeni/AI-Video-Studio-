package com.aivideostudio.app

import com.aivideostudio.app.core.model.MediaKind
import com.aivideostudio.app.core.model.MediaReferences
import com.aivideostudio.app.core.model.Project
import com.aivideostudio.app.core.model.TimelineAudio
import com.aivideostudio.app.core.model.TimelineClip
import com.aivideostudio.app.core.model.TimelineOverlay
import com.aivideostudio.app.data.ProjectBundle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** JVM tests for P3.2 media references and P3.6 portable project bundles. */
class ProjectBundleTest {

    @get:Rule val tmp = TemporaryFolder()

    private fun sampleProject(mediaPath: String, lutPath: String) = Project(
        id = "orig", name = "Bundle",
        clips = listOf(TimelineClip("c", mediaPath, MediaKind.VIDEO, durationSec = 5.0, lutPath = lutPath)),
        audioTracks = listOf(TimelineAudio("a", "/missing.mp3", durationSec = 3.0)),
        overlays = listOf(TimelineOverlay("o", mediaPath)),
    )

    // ── MediaReferences ──

    @Test fun referencedPathsCollectsAllMedia() {
        val p = sampleProject("/v.mp4", "/g.cube")
        val refs = MediaReferences.referencedPaths(p)
        assertTrue(refs.contains("/v.mp4"))
        assertTrue(refs.contains("/g.cube"))
        assertTrue(refs.contains("/missing.mp3"))
    }

    @Test fun referencedPathsUnionAcrossProjects() {
        val refs = MediaReferences.referencedPaths(listOf(sampleProject("/a.mp4", ""), sampleProject("/b.mp4", "")))
        assertTrue(refs.contains("/a.mp4"))
        assertTrue(refs.contains("/b.mp4"))
    }

    @Test fun unreferencedFiltersReferenced() {
        val un = MediaReferences.unreferenced(listOf("/a.mp4", "/orphan.mp4"), setOf("/a.mp4"))
        assertEquals(listOf("/orphan.mp4"), un)
    }

    // ── rewritePaths ──

    @Test fun rewritePathsMapsClipAudioOverlayLut() {
        val p = sampleProject("/old.mp4", "/old.cube")
        val rewritten = ProjectBundle.rewritePaths(p, mapOf("/old.mp4" to "/new.mp4", "/old.cube" to "/new.cube", "/missing.mp3" to "/new.mp3"))
        assertEquals("/new.mp4", rewritten.clips[0].path)
        assertEquals("/new.cube", rewritten.clips[0].lutPath)
        assertEquals("/new.mp3", rewritten.audioTracks[0].path)
        assertEquals("/new.mp4", rewritten.overlays[0].path)
    }

    @Test fun rewritePathsLeavesUnknownPaths() {
        val p = sampleProject("/old.mp4", "")
        val rewritten = ProjectBundle.rewritePaths(p, emptyMap())
        assertEquals("/old.mp4", rewritten.clips[0].path)
        assertEquals("", rewritten.clips[0].lutPath)
    }

    // ── Bundle round-trip ──

    @Test fun exportImportRoundTripRewritesPathsAndPreservesMedia() {
        val media = tmp.newFile("clip.mp4"); media.writeText("video-bytes")
        val lut = tmp.newFile("grade.cube"); lut.writeText("lut-bytes")
        val project = sampleProject(media.absolutePath, lut.absolutePath)

        val bundle = tmp.newFile("project.aivs")
        ProjectBundle.export(project, bundle) { path -> File(path).takeIf { it.isFile } }
        assertTrue(bundle.length() > 0)

        val destDir = tmp.newFolder("dest")
        var counter = 0
        val imported = ProjectBundle.import(bundle) { entry -> File(destDir, "${counter++}_${entry.substringAfterLast('/')}") }

        assertNotEquals("orig", imported.id)
        assertEquals("Bundle", imported.name)
        assertTrue(File(imported.clips[0].path).isFile)
        assertEquals("video-bytes", File(imported.clips[0].path).readText())
        assertTrue(File(imported.clips[0].lutPath).isFile)
        assertEquals("lut-bytes", File(imported.clips[0].lutPath).readText())
        // Overlay shares the clip's source file → same extracted path.
        assertEquals(imported.clips[0].path, imported.overlays[0].path)
        // Missing audio media is skipped on export, so its path is left unchanged.
        assertEquals("/missing.mp3", imported.audioTracks[0].path)
    }

    @Test fun exportSkipsMissingMedia() {
        val project = sampleProject("/does/not/exist.mp4", "")
        val bundle = tmp.newFile("empty.aivs")
        ProjectBundle.export(project, bundle) { path -> File(path).takeIf { it.isFile } }
        val destDir = tmp.newFolder("dest2")
        val imported = ProjectBundle.import(bundle) { entry -> File(destDir, entry.substringAfterLast('/')) }
        // No media extracted; original path preserved.
        assertEquals("/does/not/exist.mp4", imported.clips[0].path)
    }
}
