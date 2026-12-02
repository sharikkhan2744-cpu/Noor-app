package com.example.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.util.Log
import com.example.core.FileExportHelper
import com.example.data.model.ColorGradeConfig
import com.example.data.model.ProjectScene
import com.example.data.model.SubtitleStyleConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.coroutines.coroutineContext
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

data class RenderOutputMetrics(
    val file: File,
    val width: Int,
    val height: Int,
    val resolutionLabel: String,
    val hasAudioTrack: Boolean,
    val durationSec: Long
)

/**
 * On-device H.264 + AAC MP4 compiler using Android MediaCodec Surface/ByteBuffer encoders + MediaMuxer.
 * Supports true codec-verified 1080p/2K/720p rendering, real Video + Photo clip compositing,
 * 9-axis ColorMatrix color grading, Ken Burns & parallax easing motion,
 * crossfade / light-sweep / fade-black transitions, custom styled RTL subtitles & text overlays,
 * and synchronized AAC voiceover + ambient soundtrack muxing.
 */
class VideoCompilerEngine(private val context: Context) {

    data class RenderConfig(
        val projectTitle: String,
        val aspectRatio: String = "16:9",
        val resolution: String = "1080p",
        val fps: Int = 24,
        val includeIntroCard: Boolean = true,
        val includeOutroCard: Boolean = true,
        val burnSubtitles: Boolean = true,
        val subtitlePosition: String = "BOTTOM",
        val audioWavFile: File? = null,
        val projectColorGrade: ColorGradeConfig = ColorGradeConfig(),
        val subtitleStyle: SubtitleStyleConfig = SubtitleStyleConfig()
    )

    private data class EncodedAudioPacket(
        val data: ByteArray,
        val presentationTimeUs: Long,
        val flags: Int
    )

    private data class PreEncodedAudioTrack(
        val format: MediaFormat,
        val packets: List<EncodedAudioPacket>
    )

    suspend fun compileProjectToMp4(
        scenes: List<ProjectScene>,
        config: RenderConfig,
        onProgress: (Float, String) -> Unit
    ): Result<File> = compileProjectToMp4Detailed(scenes, config, onProgress).map { it.file }

    suspend fun compileProjectToMp4Detailed(
        scenes: List<ProjectScene>,
        config: RenderConfig,
        onProgress: (Float, String) -> Unit
    ): Result<RenderOutputMetrics> = withContext(Dispatchers.Default) {
        if (scenes.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("No scenes available to render."))
        }

        val fps = config.fps.coerceIn(15, 30)
        val (width, height, resLabel) = selectSupportedDimensions(config.aspectRatio, config.resolution, fps)
        val safeTitle = config.projectTitle
            .replace(Regex("[^a-zA-Z0-9_-]"), "_")
            .trim('_')
            .ifBlank { "islamic_studio_video" }
            .take(40)
        val outputFile = File(FileExportHelper.exportsDir(context), "${safeTitle}_${System.currentTimeMillis()}.mp4")

        val totalSceneSec = scenes.sumOf { it.durationSec.toInt().coerceIn(2, 25) }
        val introSec = if (config.includeIntroCard) 2 else 0
        val outroSec = if (config.includeOutroCard) 2 else 0
        val totalSec = introSec + totalSceneSec + outroSec
        val totalFrames = totalSec * fps

        // Pre-encode AAC audio track deterministically if WAV provided so muxing starts with t=0 alignment
        val preEncodedAudio: PreEncodedAudioTrack? = config.audioWavFile?.let { wavFile ->
            if (wavFile.exists() && wavFile.length() > 44L) {
                onProgress(0.03f, "Encoding AAC narration & soundtrack...")
                runCatching { encodeWavToAac(wavFile, totalSec) }.getOrNull()
            } else null
        }

        var encoder: MediaCodec? = null
        var muxer: MediaMuxer? = null
        var muxerStarted = false

        try {
            val bitrate = when {
                maxOf(width, height) >= 2560 -> 8_500_000
                maxOf(width, height) >= 1920 -> 5_500_000
                maxOf(width, height) >= 1280 -> 3_000_000
                else -> 1_800_000
            }

            val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                setInteger(MediaFormat.KEY_BIT_RATE, bitrate)
                setInteger(MediaFormat.KEY_FRAME_RATE, fps)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            }

            encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
            encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            val inputSurface = encoder.createInputSurface()
            encoder.start()

            muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            var videoTrackIndex = -1
            var audioTrackIndex = -1
            var audioPacketCursor = 0
            val bufferInfo = MediaCodec.BufferInfo()
            var firstVideoRawPtsUs = -1L
            var lastWrittenVideoPtsUs = -1L

            // Preload still bitmaps and open MediaMetadataRetrievers for inserted VIDEO clips
            val sceneBitmaps = scenes.map { scene ->
                if (!scene.mediaType.equals("VIDEO", ignoreCase = true)) {
                    scene.imagePath?.let { path ->
                        val f = File(path)
                        if (f.exists()) BitmapFactory.decodeFile(f.absolutePath) else null
                    }
                } else null
            }
            val videoRetrievers = mutableMapOf<Int, Pair<MediaMetadataRetriever, Long>>()
            scenes.forEachIndexed { idx, scene ->
                if (scene.mediaType.equals("VIDEO", ignoreCase = true) && !scene.videoPath.isNullOrBlank()) {
                    val f = File(scene.videoPath)
                    if (f.exists()) {
                        runCatching {
                            val r = MediaMetadataRetriever()
                            r.setDataSource(f.absolutePath)
                            val durMs = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 6000L
                            videoRetrievers[idx] = r to durMs.coerceAtLeast(500L)
                        }
                    }
                }
            }

            fun writeAudioPacketsUpTo(targetPtsUs: Long) {
                val track = preEncodedAudio ?: return
                if (!muxerStarted || audioTrackIndex < 0) return
                val audioBufInfo = MediaCodec.BufferInfo()
                while (audioPacketCursor < track.packets.size) {
                    val pkt = track.packets[audioPacketCursor]
                    if (pkt.presentationTimeUs > targetPtsUs) break
                    val buf = ByteBuffer.wrap(pkt.data)
                    audioBufInfo.set(0, pkt.data.size, pkt.presentationTimeUs, pkt.flags)
                    muxer.writeSampleData(audioTrackIndex, buf, audioBufInfo)
                    audioPacketCursor++
                }
            }

            fun drainEncoder(endOfStream: Boolean) {
                if (endOfStream) encoder.signalEndOfInputStream()
                while (true) {
                    val outIdx = encoder.dequeueOutputBuffer(bufferInfo, 10_000)
                    when {
                        outIdx == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                            if (!endOfStream) break
                        }
                        outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            if (muxerStarted) throw IllegalStateException("Muxer format changed twice")
                            videoTrackIndex = muxer.addTrack(encoder.outputFormat)
                            if (preEncodedAudio != null) {
                                audioTrackIndex = muxer.addTrack(preEncodedAudio.format)
                            }
                            muxer.start()
                            muxerStarted = true
                        }
                        outIdx >= 0 -> {
                            val encodedBuf = encoder.getOutputBuffer(outIdx)
                                ?: throw IllegalStateException("Null encoder output buffer")
                            if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0) {
                                bufferInfo.size = 0
                            }
                            if (bufferInfo.size != 0 && muxerStarted) {
                                if (firstVideoRawPtsUs < 0L) {
                                    firstVideoRawPtsUs = bufferInfo.presentationTimeUs
                                }
                                val relPts = (bufferInfo.presentationTimeUs - firstVideoRawPtsUs)
                                    .coerceAtLeast(lastWrittenVideoPtsUs + 1L)
                                lastWrittenVideoPtsUs = relPts
                                bufferInfo.presentationTimeUs = relPts

                                encodedBuf.position(bufferInfo.offset)
                                encodedBuf.limit(bufferInfo.offset + bufferInfo.size)
                                muxer.writeSampleData(videoTrackIndex, encodedBuf, bufferInfo)

                                writeAudioPacketsUpTo(relPts)
                            }
                            encoder.releaseOutputBuffer(outIdx, false)
                            if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                                break
                            }
                        }
                    }
                }
                if (endOfStream && muxerStarted && audioTrackIndex >= 0 && preEncodedAudio != null) {
                    val tailCapUs = totalSec * 1_000_000L + 500_000L
                    writeAudioPacketsUpTo(tailCapUs)
                }
            }

            var frameCounter = 0
            fun renderFrame(drawBlock: (Canvas) -> Unit) {
                val canvas = inputSurface.lockCanvas(null)
                try {
                    drawBlock(canvas)
                } finally {
                    inputSurface.unlockCanvasAndPost(canvas)
                }
                drainEncoder(false)
                frameCounter++
                if (frameCounter % 4 == 0 || frameCounter == totalFrames) {
                    val pct = (0.05f + 0.93f * (frameCounter.toFloat() / totalFrames.coerceAtLeast(1)))
                        .coerceIn(0.05f, 0.98f)
                    onProgress(pct, "Rendering ${resLabel} frame $frameCounter / $totalFrames")
                }
            }

            if (config.includeIntroCard) {
                val frames = introSec * fps
                for (f in 0 until frames) {
                    coroutineContext.ensureActive()
                    val t = f.toFloat() / (frames - 1).coerceAtLeast(1)
                    val alpha = (smoothstep(t) * 255).toInt().coerceIn(50, 255)
                    renderFrame { canvas ->
                        drawTitleCard(
                            canvas = canvas,
                            width = width,
                            height = height,
                            headline = config.projectTitle,
                            subtitle = "ISLAMIC STUDIO AI CINEMATIC",
                            alpha = alpha
                        )
                    }
                }
            }

            val transitionFrames = (fps * 0.45f).roundToInt().coerceIn(4, 16)
            scenes.forEachIndexed { idx, scene ->
                val retrieverPair = videoRetrievers[idx]
                val stillBmp = sceneBitmaps[idx]
                val prevBmp = if (idx > 0) sceneBitmaps[idx - 1] else null
                val sec = scene.durationSec.toInt().coerceIn(2, 25)
                val frames = sec * fps
                val sceneGrade = scene.colorGradeJson?.takeIf { it.isNotBlank() }?.let {
                    ColorGradeConfig.fromJson(it)
                } ?: config.projectColorGrade
                val sceneColorMatrix = buildColorMatrixArray(sceneGrade)

                // Sample video frames at ~12fps cadence for crisp yet fast on-device decoding
                var lastVideoStepIdx = -1
                var cachedVideoBmp: Bitmap? = null

                for (f in 0 until frames) {
                    coroutineContext.ensureActive()
                    val t = f.toFloat() / (frames - 1).coerceAtLeast(1)
                    val transFactor = if (f < transitionFrames) {
                        f.toFloat() / transitionFrames.toFloat()
                    } else 1f

                    val frameBitmap: Bitmap? = if (retrieverPair != null) {
                        val stepIdx = (t * (sec * 12)).roundToInt()
                        if (stepIdx != lastVideoStepIdx || cachedVideoBmp == null) {
                            lastVideoStepIdx = stepIdx
                            val (retriever, clipDurMs) = retrieverPair
                            val trimStart = (scene.trimStartMs ?: 0L).coerceIn(0L, clipDurMs - 200L)
                            val trimEnd = (scene.trimEndMs ?: clipDurMs).coerceIn(trimStart + 200L, clipDurMs)
                            val sampleTimeUs = (trimStart + ((trimEnd - trimStart) * t).toLong()) * 1000L
                            val extracted = runCatching {
                                retriever.getFrameAtTime(sampleTimeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                            }.getOrNull()
                            if (extracted != null) {
                                cachedVideoBmp?.recycle()
                                cachedVideoBmp = extracted
                            }
                        }
                        cachedVideoBmp ?: stillBmp
                    } else stillBmp

                    renderFrame { canvas ->
                        drawSceneFrame(
                            canvas = canvas,
                            width = width,
                            height = height,
                            bitmap = frameBitmap,
                            prevBitmap = prevBmp,
                            scene = scene,
                            progress = t,
                            transitionFactor = transFactor,
                            globalFrameIdx = frameCounter,
                            burnSubtitles = config.burnSubtitles,
                            subtitlePosition = config.subtitlePosition,
                            colorMatrixArray = sceneColorMatrix,
                            subtitleStyle = config.subtitleStyle
                        )
                    }
                }
                cachedVideoBmp?.recycle()
            }

            if (config.includeOutroCard) {
                val frames = outroSec * fps
                for (f in 0 until frames) {
                    coroutineContext.ensureActive()
                    val t = f.toFloat() / (frames - 1).coerceAtLeast(1)
                    val fade = ((1f - t * 0.35f) * 255).toInt().coerceIn(140, 255)
                    renderFrame { canvas ->
                        drawTitleCard(
                            canvas = canvas,
                            width = width,
                            height = height,
                            headline = config.projectTitle,
                            subtitle = "Islamic Studio AI",
                            alpha = fade
                        )
                    }
                }
            }

            drainEncoder(true)
            sceneBitmaps.forEach { it?.recycle() }
            videoRetrievers.values.forEach { (r, _) -> runCatching { r.release() } }
            onProgress(1f, "Video ready ($resLabel MP4)")

            Result.success(
                RenderOutputMetrics(
                    file = outputFile,
                    width = width,
                    height = height,
                    resolutionLabel = resLabel,
                    hasAudioTrack = audioTrackIndex >= 0,
                    durationSec = totalSec.toLong()
                )
            )
        } catch (e: CancellationException) {
            outputFile.delete()
            throw e
        } catch (e: Exception) {
            Log.e("VideoCompilerEngine", "MP4 compilation failed", e)
            outputFile.delete()
            Result.failure(e)
        } finally {
            runCatching { encoder?.stop() }
            runCatching { encoder?.release() }
            if (muxerStarted) {
                runCatching { muxer?.stop() }
            }
            runCatching { muxer?.release() }
        }
    }

    private fun encodeWavToAac(wavFile: File, maxDurationSec: Int): PreEncodedAudioTrack? {
        val voiceEngine = VoiceAndAudioEngine(context)
        val parsed = voiceEngine.parseWavPcm16(wavFile)
        if (parsed.samples.isEmpty()) return null

        // Convert to mono PCM-16 at parsed.sampleRate (composeTimelineAudioWav produces 44100Hz mono)
        val monoSamples = if (parsed.channels > 1) {
            val frames = parsed.samples.size / parsed.channels
            ShortArray(frames) { idx ->
                var acc = 0
                for (c in 0 until parsed.channels) acc += parsed.samples[idx * parsed.channels + c]
                (acc / parsed.channels).toShort()
            }
        } else {
            parsed.samples
        }

        val sampleRate = parsed.sampleRate
        val audioFmt = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, sampleRate, 1).apply {
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            setInteger(MediaFormat.KEY_BIT_RATE, 96_000)
            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16_384)
        }

        var audioCodec: MediaCodec? = null
        return try {
            audioCodec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
            audioCodec.configure(audioFmt, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            audioCodec.start()

            val packets = ArrayList<EncodedAudioPacket>()
            var outputFormat: MediaFormat? = null
            val outInfo = MediaCodec.BufferInfo()
            val maxSamples = (maxDurationSec * sampleRate).coerceAtMost(monoSamples.size)
            var sampleCursor = 0
            var inputDone = false
            var outputDone = false
            val chunkSamples = 1024

            while (!outputDone) {
                if (!inputDone) {
                    val inIdx = audioCodec.dequeueInputBuffer(5_000)
                    if (inIdx >= 0) {
                        val inBuf = audioCodec.getInputBuffer(inIdx)!!
                        inBuf.clear()
                        if (sampleCursor >= maxSamples) {
                            val ptsUs = (sampleCursor * 1_000_000L) / sampleRate
                            audioCodec.queueInputBuffer(inIdx, 0, 0, ptsUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            val maxCapSamples = inBuf.remaining() / 2
                            val count = minOf(chunkSamples, maxCapSamples, maxSamples - sampleCursor)
                            inBuf.order(ByteOrder.LITTLE_ENDIAN)
                            for (i in 0 until count) {
                                inBuf.putShort(monoSamples[sampleCursor + i])
                            }
                            val ptsUs = (sampleCursor * 1_000_000L) / sampleRate
                            sampleCursor += count
                            audioCodec.queueInputBuffer(inIdx, 0, count * 2, ptsUs, 0)
                        }
                    }
                }

                val outIdx = audioCodec.dequeueOutputBuffer(outInfo, 5_000)
                when {
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        outputFormat = audioCodec.outputFormat
                    }
                    outIdx >= 0 -> {
                        val outBuf = audioCodec.getOutputBuffer(outIdx)!!
                        if ((outInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 && outInfo.size > 0) {
                            val copy = ByteArray(outInfo.size)
                            outBuf.position(outInfo.offset)
                            outBuf.get(copy)
                            packets.add(
                                EncodedAudioPacket(
                                    data = copy,
                                    presentationTimeUs = outInfo.presentationTimeUs.coerceAtLeast(0L),
                                    flags = outInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM.inv()
                                )
                            )
                        }
                        audioCodec.releaseOutputBuffer(outIdx, false)
                        if ((outInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            outputDone = true
                        }
                    }
                }
            }

            if (outputFormat != null && packets.isNotEmpty()) {
                PreEncodedAudioTrack(outputFormat, packets)
            } else null
        } catch (e: Exception) {
            Log.w("VideoCompilerEngine", "AAC audio encoding unavailable; proceeding video-only", e)
            null
        } finally {
            runCatching { audioCodec?.stop() }
            runCatching { audioCodec?.release() }
        }
    }

    /**
     * Queries hardware/software AVC capabilities cleanly and selects true achievable resolution
     * without making dishonest 8K/4K claims if hardware caps at 1080p or 720p.
     */
    fun selectSupportedDimensions(
        aspectRatio: String,
        requestedResolution: String,
        fps: Int = 24
    ): Triple<Int, Int, String> {
        val candidates: List<Triple<Int, Int, String>> = when (requestedResolution.uppercase()) {
            "2K", "1440P", "4K" -> listOf(
                dimsForRatio(aspectRatio, 2560, 1440, "2K"),
                dimsForRatio(aspectRatio, 1920, 1080, "1080p"),
                dimsForRatio(aspectRatio, 1280, 720, "720p")
            )
            "1080P" -> listOf(
                dimsForRatio(aspectRatio, 1920, 1080, "1080p"),
                dimsForRatio(aspectRatio, 1280, 720, "720p")
            )
            else -> listOf(
                dimsForRatio(aspectRatio, 1280, 720, "720p"),
                dimsForRatio(aspectRatio, 854, 480, "480p")
            )
        }

        val caps = findAvcVideoCapabilities()
        if (caps != null) {
            for ((w, h, label) in candidates) {
                val alignedW = (w / 16) * 16
                val alignedH = (h / 16) * 16
                if (runCatching { caps.areSizeAndRateSupported(w, h, fps.toDouble()) }.getOrDefault(false)) {
                    return Triple(w, h, label)
                }
                if (runCatching { caps.areSizeAndRateSupported(alignedW, alignedH, fps.toDouble()) }.getOrDefault(false)) {
                    return Triple(alignedW, alignedH, label)
                }
            }
        }
        return dimsForRatio(aspectRatio, 1280, 720, "720p")
    }

    private fun dimsForRatio(aspectRatio: String, longSide: Int, shortSide: Int, label: String): Triple<Int, Int, String> {
        return when (aspectRatio) {
            "9:16" -> Triple(shortSide, longSide, label)
            "1:1" -> Triple(shortSide, shortSide, label)
            "4:5" -> Triple(shortSide, ((shortSide * 5f) / 4f).roundToInt(), label)
            else -> Triple(longSide, shortSide, label)
        }
    }

    private fun findAvcVideoCapabilities(): MediaCodecInfo.VideoCapabilities? =
        runCatching {
            MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos
                .firstOrNull { info ->
                    info.isEncoder && info.supportedTypes.any { it.equals(MediaFormat.MIMETYPE_VIDEO_AVC, ignoreCase = true) }
                }
                ?.getCapabilitiesForType(MediaFormat.MIMETYPE_VIDEO_AVC)
                ?.videoCapabilities
        }.getOrNull()

    private fun smoothstep(x: Float): Float {
        val t = x.coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    private fun drawTitleCard(
        canvas: Canvas,
        width: Int,
        height: Int,
        headline: String,
        subtitle: String,
        alpha: Int
    ) {
        val bgPaint = Paint().apply {
            shader = LinearGradient(
                0f, 0f, width.toFloat(), height.toFloat(),
                intArrayOf(Color.rgb(9, 16, 28), Color.rgb(20, 35, 56), Color.rgb(12, 54, 46)),
                null,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)

        // Subtle golden radial glow
        val glow = Paint().apply {
            shader = RadialGradient(
                width / 2f, height * 0.45f, width * 0.5f,
                intArrayOf(Color.argb((alpha * 0.22f).toInt(), 245, 176, 65), Color.TRANSPARENT),
                null,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), glow)

        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(alpha, 245, 176, 65)
            textSize = (width * 0.048f).coerceIn(28f, 76f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val pad = (width * 0.1f).toInt()
        val maxW = (width - pad * 2).coerceAtLeast(120)
        val layout = StaticLayout.Builder.obtain(headline.take(80), 0, minOf(headline.length, 80), titlePaint, maxW)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setMaxLines(2)
            .build()
        canvas.save()
        canvas.translate(pad.toFloat(), height * 0.43f - layout.height / 2f)
        layout.draw(canvas)
        canvas.restore()

        val subPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(alpha, 232, 236, 242)
            textSize = (width * 0.022f).coerceIn(16f, 34f)
            textAlign = Paint.Align.CENTER
            letterSpacing = 0.08f
        }
        canvas.drawText(subtitle.take(60), width / 2f, height * 0.59f, subPaint)
    }

    private fun drawSceneBitmapTransformed(
        canvas: Canvas,
        width: Int,
        height: Int,
        bitmap: Bitmap,
        cameraMotion: String,
        progress: Float,
        alpha: Int,
        rotationDeg: Int = 0,
        userScale: Float = 1.0f,
        colorMatrixArray: FloatArray? = null
    ) {
        val eased = smoothstep(progress)
        val scaleBase = maxOf(width.toFloat() / bitmap.width, height.toFloat() / bitmap.height)
        val (zoom, panX, panY) = when (cameraMotion) {
            "SLOW_ZOOM_OUT" -> Triple(1.18f - 0.16f * eased, 0f, 0f)
            "PAN_LEFT" -> Triple(1.14f, (0.5f - eased) * width * 0.10f, 0f)
            "PAN_RIGHT" -> Triple(1.14f, (eased - 0.5f) * width * 0.10f, 0f)
            "DOLLY_FORWARD" -> Triple(1.02f + 0.22f * eased, 0f, -eased * height * 0.035f)
            "TILT_UP" -> Triple(1.14f, 0f, (0.5f - eased) * height * 0.08f)
            "PARALLAX_DRIFT" -> Triple(
                1.12f + 0.06f * eased,
                (eased - 0.5f) * width * 0.07f,
                sin(eased * PI).toFloat() * height * 0.02f
            )
            "STATIC" -> Triple(1.0f, 0f, 0f)
            else -> Triple(1.02f + 0.16f * eased, 0f, 0f)
        }
        val finalScale = scaleBase * zoom * userScale.coerceIn(0.5f, 2.5f)
        val drawW = bitmap.width * finalScale
        val drawH = bitmap.height * finalScale
        val left = (width - drawW) / 2f + panX
        val top = (height - drawH) / 2f + panY
        val dst = RectF(left, top, left + drawW, top + drawH)
        val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG).apply {
            this.alpha = alpha
            if (colorMatrixArray != null) {
                colorFilter = ColorMatrixColorFilter(ColorMatrix(colorMatrixArray))
            }
        }
        if (rotationDeg != 0) {
            canvas.save()
            canvas.rotate(rotationDeg.toFloat(), width / 2f, height / 2f)
            canvas.drawBitmap(bitmap, Rect(0, 0, bitmap.width, bitmap.height), dst, paint)
            canvas.restore()
        } else {
            canvas.drawBitmap(bitmap, Rect(0, 0, bitmap.width, bitmap.height), dst, paint)
        }
    }

    private fun drawSceneFrame(
        canvas: Canvas,
        width: Int,
        height: Int,
        bitmap: Bitmap?,
        prevBitmap: Bitmap?,
        scene: ProjectScene,
        progress: Float,
        transitionFactor: Float,
        globalFrameIdx: Int,
        burnSubtitles: Boolean,
        subtitlePosition: String,
        colorMatrixArray: FloatArray,
        subtitleStyle: SubtitleStyleConfig
    ) {
        canvas.drawColor(Color.rgb(9, 15, 25))
        val rot = (scene.rotationDeg ?: 0L).toInt()
        val scale = (scene.scaleFactor ?: 1.0).toFloat()

        val transType = scene.transitionType.uppercase()
        if (transitionFactor < 1f && transType == "CROSSFADE" && prevBitmap != null && bitmap != null) {
            drawSceneBitmapTransformed(
                canvas, width, height, prevBitmap, "SLOW_ZOOM_IN", 1f,
                ((1f - transitionFactor) * 255).toInt(), 0, 1.0f, colorMatrixArray
            )
            drawSceneBitmapTransformed(
                canvas, width, height, bitmap, scene.cameraMotion, progress,
                (transitionFactor * 255).toInt(), rot, scale, colorMatrixArray
            )
        } else if (bitmap != null) {
            val alpha = if (transitionFactor < 1f && transType == "FADE_BLACK") {
                (transitionFactor * 255).toInt().coerceIn(0, 255)
            } else 255
            drawSceneBitmapTransformed(
                canvas, width, height, bitmap, scene.cameraMotion, progress,
                alpha, rot, scale, colorMatrixArray
            )
            if (transitionFactor < 1f && transType == "LIGHT_SWEEP") {
                val sweepAlpha = ((1f - transitionFactor) * 110).toInt().coerceIn(0, 120)
                val sweepPaint = Paint().apply {
                    shader = LinearGradient(
                        0f, 0f, width.toFloat(), height.toFloat(),
                        intArrayOf(Color.TRANSPARENT, Color.argb(sweepAlpha, 245, 190, 95), Color.TRANSPARENT),
                        null,
                        Shader.TileMode.CLAMP
                    )
                }
                canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), sweepPaint)
            }
        } else {
            val bg = Paint().apply {
                shader = LinearGradient(
                    0f, 0f, width.toFloat(), height.toFloat(),
                    intArrayOf(Color.rgb(17, 28, 45), Color.rgb(32, 50, 77)),
                    null,
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bg)
        }

        // Subtle atmospheric drifting light/dust motes
        val particlePaint = Paint(Paint.ANTI_ALIAS_FLAG)
        for (p in 0 until 12) {
            val phase = globalFrameIdx * 0.025f + p * 1.13f
            val px = ((p * 0.083f + 0.04f + 0.03f * sin(phase * 0.7f)) * width).coerceIn(0f, width.toFloat())
            val py = (((1f - ((globalFrameIdx * 0.004f + p * 0.09f) % 1f))) * height)
            val radius = (width * 0.0022f).coerceIn(1.5f, 4.5f)
            particlePaint.color = Color.argb(26 + (p % 3) * 12, 245, 208, 130)
            canvas.drawCircle(px, py, radius, particlePaint)
        }

        // Cinematic vignette gradient
        val vignettePaint = Paint().apply {
            shader = LinearGradient(
                0f, 0f, 0f, height.toFloat(),
                intArrayOf(Color.argb(85, 8, 12, 20), Color.TRANSPARENT, Color.TRANSPARENT, Color.argb(145, 8, 12, 20)),
                floatArrayOf(0f, 0.20f, 0.70f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), vignettePaint)

        // Optional custom top text overlay from Video Editor
        val overlayTxt = scene.textOverlay?.trim().orEmpty().take(90)
        if (overlayTxt.isNotBlank()) {
            val ovPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(245, 198, 96)
                textSize = (width * 0.028f).coerceIn(20f, 46f)
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                setShadowLayer(4f, 0f, 2f, Color.BLACK)
            }
            val padX = (width * 0.08f).toInt()
            val maxW = (width - padX * 2).coerceAtLeast(100)
            val ovLayout = StaticLayout.Builder.obtain(overlayTxt, 0, overlayTxt.length, ovPaint, maxW)
                .setAlignment(Layout.Alignment.ALIGN_CENTER)
                .setMaxLines(2)
                .build()
            val ovBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(140, 12, 18, 28) }
            val topY = height * 0.06f
            canvas.drawRoundRect(
                RectF(padX - 20f, topY - 10f, width - padX + 20f, topY + ovLayout.height + 10f),
                14f, 14f, ovBg
            )
            canvas.save()
            canvas.translate(padX.toFloat(), topY)
            ovLayout.draw(canvas)
            canvas.restore()
        }

        // Styled RTL-capable subtitle pill using SubtitleStyleConfig
        val caption = scene.subtitleText.ifBlank { scene.narrationText }.take(180)
        if (burnSubtitles && caption.isNotBlank()) {
            val baseTypeface = when (subtitleStyle.fontFamily.uppercase()) {
                "SERIF" -> Typeface.SERIF
                "MONOSPACE" -> Typeface.MONOSPACE
                else -> Typeface.SANS_SERIF
            }
            val scaledSize = (width * (subtitleStyle.fontSizeSp / 920f)).coerceIn(16f, 54f)
            val boxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = subtitleStyle.bgColorArgb }
            val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = subtitleStyle.textColorArgb
                textSize = scaledSize
                typeface = Typeface.create(baseTypeface, Typeface.BOLD)
                if (subtitleStyle.shadowEnabled) {
                    setShadowLayer(4f, 1.5f, 2f, Color.argb(200, 0, 0, 0))
                }
            }
            val padX = (width * 0.09f).toInt()
            val maxTextWidth = (width - padX * 2).coerceAtLeast(100)
            val layout = StaticLayout.Builder.obtain(caption, 0, caption.length, textPaint, maxTextWidth)
                .setAlignment(Layout.Alignment.ALIGN_CENTER)
                .setMaxLines(3)
                .build()
            val pos = subtitleStyle.position.ifBlank { subtitlePosition }.uppercase()
            val boxTop = when (pos) {
                "TOP" -> height * 0.06f
                "CENTER" -> (height - layout.height) / 2f - 16f
                else -> height - layout.height - height * 0.075f
            }
            if (Color.alpha(subtitleStyle.bgColorArgb) > 8) {
                canvas.drawRoundRect(
                    RectF(padX - 24f, boxTop - 14f, width - padX + 24f, boxTop + layout.height + 14f),
                    18f, 18f, boxPaint
                )
            }
            if (subtitleStyle.outlineEnabled) {
                val strokePaint = TextPaint(textPaint).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = (scaledSize * 0.10f).coerceIn(2f, 5f)
                    color = Color.argb(220, 0, 0, 0)
                }
                val strokeLayout = StaticLayout.Builder.obtain(caption, 0, caption.length, strokePaint, maxTextWidth)
                    .setAlignment(Layout.Alignment.ALIGN_CENTER)
                    .setMaxLines(3)
                    .build()
                canvas.save()
                canvas.translate(padX.toFloat(), boxTop)
                strokeLayout.draw(canvas)
                canvas.restore()
            }
            canvas.save()
            canvas.translate(padX.toFloat(), boxTop)
            layout.draw(canvas)
            canvas.restore()
        }
    }

    companion object {
        /**
         * Builds a 4x5 Android ColorMatrix FloatArray implementing Exposure, Contrast, Brightness,
         * Saturation, Warm/Cool Temperature, Tint, Highlights & Shadows. Pure JVM testable.
         */
        fun buildColorMatrixArray(grade: ColorGradeConfig): FloatArray {
            val expFactor = 2.0.pow(grade.exposure.coerceIn(-1f, 1f).toDouble()).toFloat()
            val contrast = (grade.contrast * expFactor).coerceIn(0.35f, 2.5f)
            val translateC = 128f * (1f - contrast)
            val brightShift = (grade.brightness * 180f) + (grade.shadows * 38f) + (grade.highlights * 28f)
            val sat = grade.saturation.coerceIn(0f, 2.2f)
            val invSat = 1f - sat
            val rw = 0.2126f * invSat
            val gw = 0.7152f * invSat
            val bw = 0.0722f * invSat

            val temp = grade.temperature.coerceIn(-1f, 1f)
            val tint = grade.tint.coerceIn(-0.5f, 0.5f)
            val rScale = (1f + temp * 0.16f + tint * 0.10f).coerceIn(0.6f, 1.4f)
            val gScale = (1f - tint * 0.14f + temp * 0.02f).coerceIn(0.6f, 1.4f)
            val bScale = (1f - temp * 0.18f + tint * 0.10f).coerceIn(0.6f, 1.4f)

            return floatArrayOf(
                (rw + sat) * contrast * rScale, gw * contrast * rScale, bw * contrast * rScale, 0f, translateC + brightShift + temp * 12f,
                rw * contrast * gScale, (gw + sat) * contrast * gScale, bw * contrast * gScale, 0f, translateC + brightShift,
                rw * contrast * bScale, gw * contrast * bScale, (bw + sat) * contrast * bScale, 0f, translateC + brightShift - temp * 12f,
                0f, 0f, 0f, 1f, 0f
            )
        }
    }
}
