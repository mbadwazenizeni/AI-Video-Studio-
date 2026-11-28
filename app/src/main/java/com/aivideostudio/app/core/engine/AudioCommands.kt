package com.aivideostudio.app.core.engine

import com.aivideostudio.app.core.engine.FfmpegUtils.sec
import com.aivideostudio.app.core.model.MediaInfo
import com.aivideostudio.app.core.model.VoicePresets

/** FFmpeg builders for audio tools. Pure Kotlin. */
object AudioCommands {

    private fun base(input: String) = listOf("-y", "-hide_banner", "-nostdin", "-i", input)

    fun convert(input: String, output: String, format: String): List<String> =
        base(input) + listOf("-vn") + FfmpegUtils.audioEncoder(format) + listOf(output)

    fun compress(input: String, output: String, bitrateKbps: Int, format: String = "mp3"): List<String> =
        base(input) + listOf("-vn") + FfmpegUtils.audioEncoder(format, bitrateKbps) + listOf(output)

    fun trim(input: String, output: String, start: Double, end: Double, format: String): List<String> {
        val args = mutableListOf("-y", "-hide_banner", "-nostdin")
        if (start > 0) args.addAll(listOf("-ss", sec(start)))
        args.addAll(listOf("-i", input))
        if (end > start) args.addAll(listOf("-t", sec(end - start)))
        args.addAll(FfmpegUtils.audioEncoder(format))
        args.add(output)
        return args
    }

    fun join(infos: List<MediaInfo>, output: String, crossfade: Double, format: String): List<String> {
        val args = mutableListOf("-y", "-hide_banner", "-nostdin")
        infos.forEach { args.addAll(listOf("-i", it.path)) }
        val n = infos.size
        if (n == 1) return convert(infos[0].path, output, format)
        val fc = StringBuilder()
        for (i in 0 until n) fc.append("[$i:a]aformat=sample_rates=44100:channel_layouts=stereo[a$i];")
        if (crossfade > 0.05) {
            var prev = "a0"
            for (i in 1 until n) {
                val label = "x$i"
                fc.append("[$prev][a$i]acrossfade=d=${sec(crossfade)}:c1=tri:c2=tri[$label];")
                prev = label
            }
            args.addAll(listOf("-filter_complex", fc.toString().trimEnd(';'), "-map", "[$prev]"))
        } else {
            for (i in 0 until n) fc.append("[a$i]")
            fc.append("concat=n=$n:v=0:a=1[aout]")
            args.addAll(listOf("-filter_complex", fc.toString(), "-map", "[aout]"))
        }
        args.addAll(FfmpegUtils.audioEncoder(format))
        args.add(output)
        return args
    }

    fun volume(input: String, output: String, volume: Float, format: String): List<String> =
        base(input) + listOf("-af", "volume=${FfmpegUtils.num(volume)}") + FfmpegUtils.audioEncoder(format) + listOf(output)

    fun fade(input: String, output: String, fadeIn: Double, fadeOut: Double, duration: Double, format: String): List<String> {
        val af = buildList {
            if (fadeIn > 0) add("afade=t=in:st=0:d=${sec(fadeIn)}")
            if (fadeOut > 0 && duration > fadeOut) add("afade=t=out:st=${sec(duration - fadeOut)}:d=${sec(fadeOut)}")
        }
        val args = mutableListOf<String>().apply { addAll(base(input)) }
        if (af.isNotEmpty()) args.addAll(listOf("-af", af.joinToString(",")))
        args.addAll(FfmpegUtils.audioEncoder(format))
        args.add(output)
        return args
    }

    fun eq(input: String, output: String, bass: Float, treble: Float, echoDelayMs: Float, echoDecay: Float, format: String): List<String> {
        val chain = buildList {
            if (bass != 0f) add("bass=g=${FfmpegUtils.num(bass)}:f=110:w=0.5")
            if (treble != 0f) add("treble=g=${FfmpegUtils.num(treble)}:f=3500:w=0.5")
            if (echoDelayMs > 0) add("aecho=0.8:0.88:${echoDelayMs.toInt()}:${FfmpegUtils.num(echoDecay)}")
            add("alimiter=limit=0.95")
        }
        return base(input) + listOf("-af", chain.joinToString(",")) + FfmpegUtils.audioEncoder(format) + listOf(output)
    }

    fun voice(input: String, output: String, voiceId: String, format: String): List<String> {
        val preset = VoicePresets.byId(voiceId)
        val args = mutableListOf<String>().apply { addAll(base(input)) }
        if (preset.filters.isNotBlank()) args.addAll(listOf("-af", preset.filters))
        args.addAll(FfmpegUtils.audioEncoder(format))
        args.add(output)
        return args
    }

    /** Voice transformation while keeping the video stream untouched. */
    fun videoVoice(input: String, output: String, voiceId: String): List<String> {
        val preset = VoicePresets.byId(voiceId)
        val args = mutableListOf<String>().apply { addAll(base(input)); addAll(listOf("-c:v", "copy")) }
        if (preset.filters.isNotBlank()) args.addAll(listOf("-af", preset.filters))
        args.addAll(FfmpegUtils.audioEncoder("mp4"))
        args.add("-movflags")
        args.add("+faststart")
        args.add(output)
        return args
    }

    fun videoEq(input: String, output: String, bass: Float, treble: Float, echoDelayMs: Float, echoDecay: Float): List<String> {
        val chain = buildList {
            if (bass != 0f) add("bass=g=${FfmpegUtils.num(bass)}:f=110:w=0.5")
            if (treble != 0f) add("treble=g=${FfmpegUtils.num(treble)}:f=3500:w=0.5")
            if (echoDelayMs > 0) add("aecho=0.8:0.88:${echoDelayMs.toInt()}:${FfmpegUtils.num(echoDecay)}")
            add("alimiter=limit=0.95")
        }
        return base(input) + listOf("-c:v", "copy", "-af", chain.joinToString(",")) +
            FfmpegUtils.audioEncoder("mp4") + listOf("-movflags", "+faststart", output)
    }

    fun normalize(input: String, output: String, lufs: Float, format: String): List<String> =
        base(input) + listOf("-af", "loudnorm=I=${FfmpegUtils.num(lufs)}:TP=-1.5:LRA=11") +
            FfmpegUtils.audioEncoder(format) + listOf(output)

    fun denoise(input: String, output: String, strength: Float, format: String): List<String> =
        base(input) + listOf("-af", "afftdn=nr=${FfmpegUtils.num(strength)}:nf=-30,highpass=f=80") +
            FfmpegUtils.audioEncoder(format) + listOf(output)

    fun removeSilence(input: String, output: String, thresholdDb: Float, format: String): List<String> {
        val t = FfmpegUtils.num(thresholdDb)
        val af = "silenceremove=start_periods=1:start_duration=0.1:start_threshold=${t}dB:stop_periods=-1:stop_duration=0.45:stop_threshold=${t}dB:detection=rms"
        return base(input) + listOf("-af", af) + FfmpegUtils.audioEncoder(format) + listOf(output)
    }

    fun mix(inputs: List<String>, output: String, preventClipping: Boolean, format: String): List<String> {
        val args = mutableListOf("-y", "-hide_banner", "-nostdin")
        inputs.forEach { args.addAll(listOf("-i", it)) }
        val n = inputs.size
        val norm = if (preventClipping) "1" else "0"
        val fc = (0 until n).joinToString("") { "[$it:a]" } + "amix=inputs=$n:duration=longest:normalize=$norm[aout]"
        args.addAll(listOf("-filter_complex", fc, "-map", "[aout]"))
        if (preventClipping) args.addAll(listOf("-af", "alimiter=limit=0.95"))
        args.addAll(FfmpegUtils.audioEncoder(format))
        args.add(output)
        return args
    }

    /** Decode any media to 16 kHz mono PCM for the offline speech recognizer. */
    fun toPcm16(input: String, outputRaw: String): List<String> =
        base(input) + listOf("-vn", "-ac", "1", "-ar", "16000", "-f", "s16le", "-acodec", "pcm_s16le", outputRaw)
}
