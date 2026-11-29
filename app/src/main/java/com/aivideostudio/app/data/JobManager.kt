package com.aivideostudio.app.data

import android.content.Context
import android.content.Intent
import com.aivideostudio.app.core.engine.AudioCommands
import com.aivideostudio.app.core.engine.CommandBuilder
import com.aivideostudio.app.core.engine.CommandStep
import com.aivideostudio.app.core.engine.ImageCommands
import com.aivideostudio.app.core.engine.TextCommands
import com.aivideostudio.app.core.engine.VideoCommands
import com.aivideostudio.app.core.model.CaptionCue
import com.aivideostudio.app.core.model.JobCancellation
import com.aivideostudio.app.core.model.JobStatus
import com.aivideostudio.app.core.model.MediaJob
import com.aivideostudio.app.core.model.MediaKind
import com.aivideostudio.app.core.model.PlatformPreset
import com.aivideostudio.app.core.model.ProjectJobSnapshot
import com.aivideostudio.app.core.model.TextStyles
import com.aivideostudio.app.core.model.TimelineTiming
import com.aivideostudio.app.core.model.ToolCatalog
import com.aivideostudio.app.engine.CaptionEngine
import com.aivideostudio.app.engine.FFmpegRunner
import com.aivideostudio.app.engine.FontManager
import com.aivideostudio.app.engine.MediaProbe
import com.aivideostudio.app.engine.SegmentationEngine
import com.aivideostudio.app.service.ProcessingService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Sequential offline job queue. Runs every tool — including the multi-step
 * on-device AI pipelines — and publishes progress through [jobs].
 */
object JobManager {

    private lateinit var context: Context
    private lateinit var media: MediaRepository
    private lateinit var settings: SettingsStore
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val queue = Channel<String>(Channel.UNLIMITED)
    private val running = ConcurrentHashMap<String, kotlinx.coroutines.Job>()

    /** The job currently being processed; only it owns the active FFmpeg session. */
    @Volatile
    private var activeJobId: String? = null
    private val json = Json { ignoreUnknownKeys = true }
    private val historyFile by lazy { File(context.filesDir, "jobs_history.json") }

    private val _jobs = MutableStateFlow<List<MediaJob>>(emptyList())
    val jobs: StateFlow<List<MediaJob>> = _jobs

    @Volatile private var autoGallery = true

    fun init(appContext: Context, mediaRepository: MediaRepository, settingsStore: SettingsStore) {
        context = appContext
        media = mediaRepository
        settings = settingsStore
        runCatching {
            if (historyFile.exists()) {
                _jobs.value = json.decodeFromString<List<MediaJob>>(historyFile.readText())
                    .map { if (it.status == JobStatus.RUNNING || it.status == JobStatus.QUEUED) it.copy(status = JobStatus.CANCELLED) else it }
            }
        }
        scope.launch { settings.settings.collect { autoGallery = it.autoSaveToGallery } }
        scope.launch {
            for (id in queue) {
                activeJobId = id
                val work = launch { processJob(id) }
                running[id] = work
                work.join()
                running.remove(id)
                activeJobId = null
            }
        }
    }

    fun enqueue(toolId: String, inputs: List<String>, params: Map<String, String>, title: String? = null): String {
        val tool = ToolCatalog.byId(toolId)
        val job = MediaJob(
            id = UUID.randomUUID().toString(),
            toolId = toolId,
            title = title ?: tool.title,
            inputPaths = inputs,
            params = params,
            createdAt = System.currentTimeMillis(),
        )
        _jobs.value = listOf(job) + _jobs.value
        persist()
        runCatching {
            context.startForegroundService(Intent(context, ProcessingService::class.java))
        }
        queue.trySend(job.id)
        return job.id
    }

    /** Export a timeline project built in the Editor. */
    fun enqueueProjectExport(project: com.aivideostudio.app.core.model.Project): String {
        val job = MediaJob(
            id = UUID.randomUUID().toString(),
            toolId = "project_export",
            title = project.name,
            inputPaths = project.clips.map { it.path },
            params = mapOf("projectId" to project.id),
            projectSnapshot = ProjectJobSnapshot.encode(project),
            createdAt = System.currentTimeMillis(),
        )
        _jobs.value = listOf(job) + _jobs.value
        persist()
        runCatching { context.startForegroundService(Intent(context, ProcessingService::class.java)) }
        queue.trySend(job.id)
        return job.id
    }

    /** Render a lower-resolution draft of a timeline for in-editor review. */
    fun enqueueProjectPreview(project: com.aivideostudio.app.core.model.Project): String {
        val job = MediaJob(
            id = UUID.randomUUID().toString(),
            toolId = "project_preview",
            title = "${project.name} preview",
            inputPaths = project.clips.map { it.path },
            params = mapOf("projectId" to project.id),
            projectSnapshot = ProjectJobSnapshot.encode(project),
            createdAt = System.currentTimeMillis(),
        )
        _jobs.value = listOf(job) + _jobs.value
        persist()
        runCatching { context.startForegroundService(Intent(context, ProcessingService::class.java)) }
        queue.trySend(job.id)
        return job.id
    }

    fun cancel(jobId: String) {
        val job = _jobs.value.firstOrNull { it.id == jobId } ?: return
        if (job.status.isTerminal) return
        // Cancel only this job's coroutine. The shared FFmpeg session belongs to the active
        // job alone — cancelling a queued job must not interrupt the running render.
        running[jobId]?.cancel()
        if (JobCancellation.shouldCancelActiveSession(jobId, activeJobId, job.status)) {
            FFmpegRunner.cancelCurrent()
        }
        update(jobId) { it.copy(status = JobStatus.CANCELLED, finishedAt = System.currentTimeMillis()) }
    }

    fun clearFinished() {
        _jobs.value = _jobs.value.filterNot { it.status.isTerminal }
        persist()
    }

    private fun update(id: String, transform: (MediaJob) -> MediaJob) {
        var terminal = false
        _jobs.value = _jobs.value.map {
            if (it.id == id) transform(it).also { job -> terminal = job.status.isTerminal } else it
        }
        // Progress ticks throttle history writes; terminal states persist immediately.
        persist(force = terminal)
    }

    // Structural changes (enqueue/cancel/etc.) force a write; progress updates throttle.
    private val persistThrottle = PersistThrottle(2000)

    private fun persist(force: Boolean = true) {
        if (!persistThrottle.allow(System.currentTimeMillis(), force)) return
        runCatching {
            // Drop bulky project snapshots from finished jobs so history stays lean; queued
            // and running jobs keep theirs so a restart can still resolve the render.
            val lean = _jobs.value.take(60).map {
                if (it.status.isTerminal) it.copy(projectSnapshot = null) else it
            }
            historyFile.writeText(json.encodeToString(lean))
        }
    }

    // ── Processing ─────────────────────────────────────────────────────────

    private suspend fun processJob(id: String) {
        val job = _jobs.value.firstOrNull { it.id == id } ?: return
        if (job.status == JobStatus.CANCELLED) return
        update(id) { it.copy(status = JobStatus.RUNNING, stage = "Preparing", progress = 0.01f) }
        val gpl = com.aivideostudio.app.BuildConfig.FFMPEG_GPL
        try {
            val infos = job.inputPaths.map { MediaProbe.probe(it) }
            val workDir = File(media.workDir, id).apply { mkdirs() }
            val ext = outputExt(job)
            val outputPath = if (job.toolId == "extract_frames") File(workDir, "frames").absolutePath
            else media.newExportPath(job.title, ext)

            val outputs = when (job.toolId) {
                "project_export", "project_preview" -> {
                    val projectId = job.params["projectId"] ?: error("Missing project")
                    // Render the enqueue-time snapshot so edits made while the job was queued
                    // or running cannot change the output. Fall back to the live store only
                    // for jobs queued by older builds that carry no snapshot.
                    val live = com.aivideostudio.app.AppGraph.projectStore.byId(projectId)
                    val project = ProjectJobSnapshot.resolve(job.projectSnapshot, live) ?: error("Project not found")
                    val allPaths = (project.clips.map { it.path } + project.overlays.map { it.path }).distinct()
                    val infoMap = allPaths.associateWith { MediaProbe.probe(it) }
                    val plan = com.aivideostudio.app.core.engine.EditorRenderer.build(
                        project, infoMap, workDir.absolutePath, outputPath,
                        FontManager.fontsDir(context).absolutePath,
                        { asset -> FontManager.fontFile(context, asset) }, gpl,
                        preview = job.toolId == "project_preview",
                    )
                    runSteps(id, plan.steps, TimelineTiming.duration(project.clips), job.toolId, job.params)
                    listOf(plan.outputPath)
                }
                "auto_captions" -> runAutoCaptions(job, infos.first(), workDir, outputPath, gpl)
                "background_ai" -> runBackground(job, infos.first(), workDir, outputPath, gpl)
                "quote_video" -> runQuoteVideo(job, infos.first(), workDir, outputPath, gpl)
                "image_text" -> runImageText(job, infos.first(), outputPath)
                "add_text" -> runAddText(job, infos.first(), outputPath, gpl)
                "burn_captions" -> runBurnCaptions(job, infos.first(), workDir, outputPath, gpl)
                "extract_frames" -> runExtractFrames(job, infos.first(), workDir, outputPath)
                else -> {
                    val plan = CommandBuilder.build(job.toolId, job.inputPaths, job.params, outputPath, workDir.absolutePath, infos, gpl)
                    runSteps(id, plan.steps, infos.firstOrNull()?.durationSec ?: 0.0, job.toolId, job.params)
                    if (plan.extraOutputs.isNotEmpty()) plan.extraOutputs else listOf(plan.outputPath)
                }
            }

            if (autoGallery && job.toolId != "project_preview") {
                outputs.forEach { runCatching { media.saveToGallery(it) } }
            }
            update(id) {
                it.copy(
                    status = JobStatus.SUCCEEDED, progress = 1f, stage = "Done",
                    outputPath = outputs.firstOrNull(), outputPaths = outputs,
                    finishedAt = System.currentTimeMillis(),
                )
            }
            runCatching { workDir.deleteRecursively() }
        } catch (e: kotlinx.coroutines.CancellationException) {
            update(id) { it.copy(status = JobStatus.CANCELLED, finishedAt = System.currentTimeMillis()) }
        } catch (e: Exception) {
            update(id) {
                it.copy(status = JobStatus.FAILED, error = e.message?.take(500) ?: "Processing failed", finishedAt = System.currentTimeMillis())
            }
        }
    }

    private fun outputExt(job: MediaJob): String {
        val format = job.params["format"]
        return when {
            job.toolId == "project_export" || job.toolId == "project_preview" -> "mp4"
            job.toolId == "split_video" -> "mp4"
            job.toolId == "extract_frames" -> "zip"
            format != null && job.toolId in setOf("convert_video", "convert_audio", "extract_audio", "convert_image", "photo_effects", "compress_audio") ->
                if (format == "hevc") "mp4" else format
            else -> ToolCatalog.byId(job.toolId).outputExt
        }
    }

    /** Execute sequential FFmpeg steps with weighted progress. */
    private suspend fun runSteps(
        jobId: String,
        steps: List<CommandStep>,
        durationSec: Double,
        toolId: String,
        params: Map<String, String>,
    ) {
        val totalWeight = steps.sumOf { it.weight.toDouble() }.toFloat().coerceAtLeast(0.01f)
        var base = 0f
        for (step in steps) {
            if (step.args.firstOrNull() == "__WRITE_FILE__") {
                withContext(Dispatchers.IO) { File(step.args[1]).writeText(step.args[2]) }
                base += step.weight / totalWeight
                continue
            }
            update(jobId) { it.copy(stage = step.label) }
            val expected = when {
                toolId == "extend_video" || toolId == "extend_audio" -> params["duration"]?.toDoubleOrNull() ?: durationSec
                toolId == "speed_video" -> durationSec / (params["speed"]?.toDoubleOrNull() ?: 1.0)
                toolId == "slideshow" -> (params["per_image"]?.toDoubleOrNull() ?: 3.0) * 4
                step.args.contains("-frames:v") -> 0.0
                else -> durationSec
            }
            val weight = step.weight / totalWeight
            val result = FFmpegRunner.run(step.args, expected) { p ->
                update(jobId) { it.copy(progress = (base + p * weight).coerceIn(0f, 0.99f)) }
            }
            if (result.cancelled) throw kotlinx.coroutines.CancellationException("Cancelled")
            if (!result.success) error("${step.label} failed: ${result.logs.takeLast(280)}")
            base += weight
        }
    }

    private fun stageProgress(jobId: String, base: Float, weight: Float, label: String): (Float) -> Unit = { p ->
        update(jobId) { it.copy(stage = label, progress = (base + p * weight).coerceIn(0f, 0.99f)) }
    }

    private suspend fun runFfmpeg(jobId: String, args: List<String>, expected: Double, base: Float, weight: Float, label: String) {
        val result = FFmpegRunner.run(args, expected, stageProgress(jobId, base, weight, label))
        if (result.cancelled) throw kotlinx.coroutines.CancellationException("Cancelled")
        if (!result.success) error("$label failed: ${result.logs.takeLast(280)}")
    }

    // ── AI pipeline: auto captions ─────────────────────────────────────────

    private suspend fun runAutoCaptions(job: MediaJob, info: com.aivideostudio.app.core.model.MediaInfo, workDir: File, outputPath: String, gpl: Boolean): List<String> {
        val id = job.id
        val language = job.params["language"] ?: "en"
        val maxWords = (job.params["max_words"]?.toFloatOrNull() ?: 6f).toInt()
        val style = TextStyles.byId(job.params["style"] ?: "viral_bold")
        val position = job.params["position"] ?: "bottom"

        val pcm = File(workDir, "audio.raw").absolutePath
        runFfmpeg(id, AudioCommands.toPcm16(info.path, pcm), info.durationSec, 0f, 0.08f, "Extracting audio")

        val modelDir = CaptionEngine.ensureModel(context, language) { p, msg ->
            update(id) { it.copy(stage = msg, progress = 0.08f + p * 0.17f) }
        }
        val cues = CaptionEngine.transcribe(modelDir, pcm, maxWords) { p ->
            update(id) { it.copy(stage = "Recognizing speech (offline)", progress = 0.25f + p * 0.35f) }
        }
        check(cues.isNotEmpty()) { "No speech detected in this video" }

        val srtPath = outputPath.substringBeforeLast('.') + ".srt"
        withContext(Dispatchers.IO) { File(srtPath).writeText(TextCommands.toSrt(cues)) }

        val assFile = File(workDir, "captions.ass")
        val w = if (info.width > 0) info.width else 1080
        val h = if (info.height > 0) info.height else 1920
        withContext(Dispatchers.IO) {
            assFile.writeText(TextCommands.toAss(cues, style, w, h, position))
        }
        runFfmpeg(id, TextCommands.burnAss(info.path, assFile.absolutePath, FontManager.fontsDir(context).absolutePath, outputPath, gpl), info.durationSec, 0.6f, 0.4f, "Burning captions")
        return listOf(outputPath, srtPath)
    }

    // ── AI pipeline: background remove / blur / replace ────────────────────

    private suspend fun runBackground(job: MediaJob, info: com.aivideostudio.app.core.model.MediaInfo, workDir: File, outputPath: String, gpl: Boolean): List<String> {
        val id = job.id
        val mode = job.params["mode"] ?: "blur"
        val w = info.width.coerceAtLeast(640)
        val h = info.height.coerceAtLeast(360)

        val bgPath = job.params["background"]?.ifBlank { null }
        val bgIsImage = bgPath == null || MediaKind.fromPath(bgPath) == MediaKind.IMAGE

        if (mode == "chroma") {
            runFfmpeg(id, VideoCommands.chromaKey(info.path, outputPath, job.params["color"] ?: "#00FF00",
                job.params["similarity"]?.toFloatOrNull() ?: 0.25f, 0.08f,
                bgPath, job.params["color"] ?: "#00FF00", w, h, gpl, bgIsImage),
                info.durationSec, 0f, 1f, "Keying background")
            return listOf(outputPath)
        }

        val framesDir = File(workDir, "frames").apply { mkdirs() }
        val masksDir = File(workDir, "masks").apply { mkdirs() }
        val maskFps = 12
        val segWidth = 480

        runFfmpeg(id, SegmentationEngine.extractFramesArgs(info.path, framesDir.absolutePath, maskFps, segWidth), info.durationSec, 0f, 0.12f, "Extracting frames")

        val count = SegmentationEngine.buildMasks(context, framesDir, masksDir) { p ->
            update(id) { it.copy(stage = "AI segmentation (on-device)", progress = 0.12f + p * 0.5f) }
        }
        check(count > 0) { "Could not read video frames" }

        val maskVideo = File(workDir, "mask.mp4").absolutePath
        runFfmpeg(id, SegmentationEngine.masksToVideoArgs(masksDir.absolutePath, maskVideo, maskFps, gpl), count.toDouble() / maskFps, 0.62f, 0.1f, "Building mask")

        val blur = if (mode == "blur") (job.params["blur"]?.toFloatOrNull() ?: 18f) else 0f
        val bgColor = job.params["color"] ?: "#00FF00"
        runFfmpeg(id, VideoCommands.maskedBackground(info.path, maskVideo, outputPath, blur, bgPath, bgColor, w, h, info.hasAudio, gpl, bgIsImage), info.durationSec, 0.72f, 0.28f, "Compositing background")
        return listOf(outputPath)
    }

    // ── Text pipelines ─────────────────────────────────────────────────────

    private suspend fun runQuoteVideo(job: MediaJob, info: com.aivideostudio.app.core.model.MediaInfo, workDir: File, outputPath: String, gpl: Boolean): List<String> {
        val id = job.id
        val style = TextStyles.byId(job.params["style"] ?: "quote_serif")
        val text = normalizeText(job.params["text"] ?: "", style.uppercase)
        val textFile = File(workDir, "quote.txt").apply { writeText(text) }
        val card = File(workDir, "card.jpg").absolutePath
        val preset = PlatformPreset.byId(job.params["platform"] ?: "instagram_reels")
        val duration = job.params["duration"]?.toDoubleOrNull() ?: 8.0

        runFfmpeg(id, TextCommands.drawTextImage(info.path, textFile.absolutePath, FontManager.fontFile(context, style.fontAsset), style, "center", 1.1f, info.height.coerceAtLeast(1080), card), 0.0, 0f, 0.15f, "Designing quote card")
        runFfmpeg(id, VideoCommands.imageLoopToVideo(card, outputPath, duration, preset.defaultW, preset.defaultH, job.params["music"]?.ifBlank { null }, gpl), duration, 0.15f, 0.85f, "Rendering video")
        return listOf(outputPath)
    }

    private suspend fun runImageText(job: MediaJob, info: com.aivideostudio.app.core.model.MediaInfo, outputPath: String): List<String> {
        val style = TextStyles.byId(job.params["style"] ?: "meme_impact")
        val text = normalizeText(job.params["text"] ?: "", style.uppercase)
        val textFile = File(media.workDir, "${job.id}_text.txt").apply { writeText(text) }
        runFfmpeg(job.id, TextCommands.drawTextImage(info.path, textFile.absolutePath, FontManager.fontFile(context, style.fontAsset), style, job.params["position"] ?: "bottom", 1f, info.height.coerceAtLeast(720), outputPath), 0.0, 0f, 1f, "Adding text")
        return listOf(outputPath)
    }

    private suspend fun runAddText(job: MediaJob, info: com.aivideostudio.app.core.model.MediaInfo, outputPath: String, gpl: Boolean): List<String> {
        val style = TextStyles.byId(job.params["style"] ?: "beast_pop")
        val text = normalizeText(job.params["text"] ?: "", style.uppercase)
        val textFile = File(media.workDir, "${job.id}_text.txt").apply { writeText(text) }
        runFfmpeg(job.id, TextCommands.drawTextVideo(info.path, textFile.absolutePath, FontManager.fontFile(context, style.fontAsset), style,
            job.params["position"] ?: "top", job.params["size"]?.toFloatOrNull() ?: 1f,
            job.params["start"]?.toDoubleOrNull() ?: 0.0, job.params["end"]?.toDoubleOrNull() ?: 0.0,
            info.height.coerceAtLeast(720), outputPath, gpl), info.durationSec, 0f, 1f, "Adding text")
        return listOf(outputPath)
    }

    private suspend fun runBurnCaptions(job: MediaJob, info: com.aivideostudio.app.core.model.MediaInfo, workDir: File, outputPath: String, gpl: Boolean): List<String> {
        val captionsPath = job.params["captions"] ?: error("Pick a captions file (.srt or .ass)")
        val styleId = job.params["style"] ?: "keep"
        val assFile = File(workDir, "burn.ass")
        val content = File(captionsPath).readText()
        if (styleId == "keep" && captionsPath.endsWith(".ass")) {
            assFile.writeText(content)
        } else {
            val cues: List<CaptionCue> = TextCommands.parseSrt(content)
            check(cues.isNotEmpty()) { "Could not parse captions file" }
            val style = if (styleId == "keep") TextStyles.byId("minimal") else TextStyles.byId(styleId)
            val w = if (info.width > 0) info.width else 1080
            val h = if (info.height > 0) info.height else 1920
            assFile.writeText(TextCommands.toAss(cues, style, w, h))
        }
        runFfmpeg(job.id, TextCommands.burnAss(info.path, assFile.absolutePath, FontManager.fontsDir(context).absolutePath, outputPath, gpl), info.durationSec, 0f, 1f, "Burning captions")
        return listOf(outputPath)
    }

    private suspend fun runExtractFrames(job: MediaJob, info: com.aivideostudio.app.core.model.MediaInfo, workDir: File, framesDir: String): List<String> {
        File(framesDir).mkdirs()
        runFfmpeg(job.id, VideoCommands.extractFrames(info.path, framesDir, job.params["every"]?.toDoubleOrNull() ?: 1.0), info.durationSec, 0f, 0.8f, "Extracting frames")
        val zipPath = media.newExportPath(job.title, "zip")
        withContext(Dispatchers.IO) {
            update(job.id) { it.copy(stage = "Packing ZIP", progress = 0.85f) }
            ZipOutputStream(File(zipPath).outputStream().buffered()).use { zos ->
                File(framesDir).listFiles()?.sortedBy { it.name }?.forEach { f ->
                    zos.putNextEntry(ZipEntry(f.name))
                    f.inputStream().use { it.copyTo(zos) }
                    zos.closeEntry()
                }
            }
        }
        return listOf(zipPath)
    }

    private fun normalizeText(text: String, uppercase: Boolean): String {
        val t = text.replace("\r\n", "\n").trim()
        return if (uppercase) t.uppercase() else t
    }
}
