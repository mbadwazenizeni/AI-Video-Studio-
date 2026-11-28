package com.aivideostudio.app.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.Segmentation
import com.google.mlkit.vision.segmentation.Segmenter
import com.google.mlkit.vision.segmentation.selfie.SelfieSegmenterOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * On-device person segmentation (ML Kit) → per-frame masks → mask video.
 * The mask video drives FFmpeg's maskedmerge for background blur/remove/replace.
 * Everything runs offline on the device.
 */
object SegmentationEngine {

    /** Extract frames at a reduced rate/size for fast segmentation. */
    fun extractFramesArgs(input: String, framesDir: String, fps: Int, width: Int): List<String> =
        listOf("-y", "-hide_banner", "-nostdin", "-i", input,
            "-vf", "fps=$fps,scale=$width:-2", "-q:v", "3", "$framesDir/f_%05d.jpg")

    /** Encode the generated mask PNGs into a grayscale mask video. */
    fun masksToVideoArgs(masksDir: String, output: String, fps: Int, gpl: Boolean): List<String> {
        val encoder = if (gpl) listOf("-c:v", "libx264", "-crf", "18") else listOf("-c:v", "h264_mediacodec", "-b:v", "2M")
        return listOf("-y", "-hide_banner", "-nostdin", "-framerate", fps.toString(),
            "-i", "$masksDir/m_%05d.png") + encoder + listOf("-pix_fmt", "yuv420p", output)
    }

    /**
     * Segment every extracted frame into a white-person / black-background mask.
     * Returns the number of masks written.
     */
    suspend fun buildMasks(
        context: Context,
        framesDir: File,
        masksDir: File,
        threshold: Float = 0.5f,
        onProgress: (Float) -> Unit,
    ): Int = withContext(Dispatchers.IO) {
        masksDir.mkdirs()
        val frames = framesDir.listFiles { f -> f.name.endsWith(".jpg") }?.sortedBy { it.name } ?: emptyList()
        if (frames.isEmpty()) return@withContext 0

        val options = SelfieSegmenterOptions.Builder()
            .setDetectorMode(SelfieSegmenterOptions.SINGLE_IMAGE_MODE)
            .enableRawSizeMask()
            .build()
        val segmenter: Segmenter = Segmentation.getClient(options)
        try {
            frames.forEachIndexed { index, frame ->
                val bitmap = BitmapFactory.decodeFile(frame.absolutePath)
                    ?: return@forEachIndexed
                val mask = segmentBitmap(segmenter, bitmap, threshold)
                val out = File(masksDir, "m_%05d.png".format(index + 1))
                FileOutputStream(out).use { mask.compress(Bitmap.CompressFormat.PNG, 100, it) }
                mask.recycle()
                bitmap.recycle()
                onProgress((index + 1).toFloat() / frames.size)
            }
        } finally {
            segmenter.close()
        }
        frames.size
    }

    private suspend fun segmentBitmap(segmenter: Segmenter, bitmap: Bitmap, threshold: Float): Bitmap =
        suspendCancellableCoroutine { cont ->
            val image = InputImage.fromBitmap(bitmap, 0)
            segmenter.process(image)
                .addOnSuccessListener { result ->
                    val w = result.width
                    val h = result.height
                    val buffer = result.buffer
                    buffer.rewind()
                    val pixels = IntArray(w * h)
                    for (i in 0 until w * h) {
                        val confidence = buffer.float
                        pixels[i] = if (confidence >= threshold) Color.WHITE else Color.BLACK
                    }
                    val mask = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                    mask.setPixels(pixels, 0, w, 0, 0, w, h)
                    if (cont.isActive) cont.resume(mask)
                }
                .addOnFailureListener { e ->
                    if (cont.isActive) cont.resumeWithException(e)
                }
        }
}
