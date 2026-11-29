package com.aivideostudio.app

import com.aivideostudio.app.core.engine.EditorRenderer
import com.aivideostudio.app.core.engine.FfmpegUtils
import com.aivideostudio.app.core.model.MediaInfo
import com.aivideostudio.app.core.model.MediaKind
import com.aivideostudio.app.core.model.Project
import com.aivideostudio.app.core.model.TimelineClip
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** JVM tests for P2.1 manual color grade + LUT. */
class ColorGradeTest {

    @Test fun neutralGradeEmitsNothing() {
        assertTrue(FfmpegUtils.colorGrade(0f, 1f, 1f, 0f, "").isEmpty())
    }

    @Test fun brightnessEmitsEq() {
        val f = FfmpegUtils.colorGrade(0.2f, 1f, 1f, 0f, "")
        assertEquals(1, f.size)
        assertTrue(f[0].startsWith("eq="))
        assertTrue(f[0].contains("brightness=0.20"))
    }

    @Test fun contrastAndSaturationEmitted() {
        val f = FfmpegUtils.colorGrade(0f, 1.5f, 2f, 0f, "")
        assertTrue(f[0].contains("contrast=1.50"))
        assertTrue(f[0].contains("saturation=2.00"))
    }

    @Test fun temperatureEmitsColorBalance() {
        val f = FfmpegUtils.colorGrade(0f, 1f, 1f, 0.5f, "")
        assertEquals(1, f.size)
        assertTrue(f[0].startsWith("colorbalance="))
        assertTrue(f[0].contains("rm=0.25"))
        assertTrue(f[0].contains("bm=-0.25"))
    }

    @Test fun lutEmitsLut3d() {
        val f = FfmpegUtils.colorGrade(0f, 1f, 1f, 0f, "/luts/teal.cube")
        assertEquals(1, f.size)
        assertEquals("lut3d=file=/luts/teal.cube", f[0])
    }

    @Test fun combinedGradeOrder() {
        val f = FfmpegUtils.colorGrade(0.1f, 1.2f, 1.3f, -0.4f, "/luts/film.cube")
        assertEquals(3, f.size)
        assertTrue(f[0].startsWith("eq="))
        assertTrue(f[1].startsWith("colorbalance="))
        assertTrue(f[2].startsWith("lut3d="))
    }

    @Test fun hasColorGradeFlag() {
        assertFalse(TimelineClip("c", "/in.mp4").hasColorGrade)
        assertTrue(TimelineClip("c", "/in.mp4", brightness = 0.1f).hasColorGrade)
        assertTrue(TimelineClip("c", "/in.mp4", temperature = 0.2f).hasColorGrade)
    }

    @Test fun rendererAppliesGradeInNormalize() {
        val project = Project(
            id = "cg", name = "Color",
            clips = listOf(TimelineClip("c", "/in.mp4", MediaKind.VIDEO, durationSec = 5.0, saturation = 2f, lutPath = "/luts/x.cube")),
            platformId = "tiktok",
        )
        val plan = EditorRenderer.build(
            project, mapOf("/in.mp4" to MediaInfo("/in.mp4", MediaKind.VIDEO, durationSec = 5.0, width = 1080, height = 1920)),
            "/tmp/work", "/out.mp4", "/fonts", { null }, true,
        )
        val args = plan.steps.first { it.label.startsWith("Rendering clip 1") }.args
        val fc = args[args.indexOf("-filter_complex") + 1]
        assertTrue(fc.contains("saturation=2.00"))
        assertTrue(fc.contains("lut3d=file=/luts/x.cube"))
    }
}
