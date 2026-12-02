package com.example.media

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaPlayer
import android.media.PlaybackParams
import android.os.Build
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import com.example.core.FileExportHelper
import com.example.data.local.ProviderPreferencesStore
import com.example.data.model.VoiceProfile
import com.example.data.model.VoiceProviderType
import com.example.data.remote.ExternalProvidersService
import com.example.data.remote.OpenAiGptService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import java.util.UUID
import kotlin.coroutines.resume
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

data class TimelineAudioClip(
    val wavFile: File?,
    val startSec: Float,
    val durationSec: Float
)

data class ParsedWavData(
    val sampleRate: Int,
    val channels: Int,
    val samples: ShortArray
) {
    val durationSec: Float
        get() = if (sampleRate > 0 && channels > 0) {
            samples.size.toFloat() / (sampleRate * channels)
        } else 0f
}

class VoiceAndAudioEngine(private val context: Context) {

    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var mediaPlayer: MediaPlayer? = null

    private val _isPlayingAudio = MutableStateFlow(false)
    val isPlayingAudio: StateFlow<Boolean> = _isPlayingAudio.asStateFlow()

    private val _currentPlayingUrlOrPath = MutableStateFlow<String?>(null)
    val currentPlayingUrlOrPath: StateFlow<String?> = _currentPlayingUrlOrPath.asStateFlow()

    private fun ensureTts(onReady: (Boolean) -> Unit) {
        val current = tts
        if (current != null && ttsReady) {
            onReady(true)
            return
        }
        tts = TextToSpeech(context.applicationContext) { status ->
            ttsReady = (status == TextToSpeech.SUCCESS)
            onReady(ttsReady)
        }
    }

    private fun candidateLocalesForLanguage(lang: String): List<Locale> = when (lang.lowercase()) {
        "urdu", "ur", "ur-pk" -> listOf(
            Locale.forLanguageTag("ur-PK"),
            Locale.forLanguageTag("ur"),
            Locale.forLanguageTag("hi-IN"),
            Locale.US
        )
        "hindi", "hi", "hi-in" -> listOf(
            Locale.forLanguageTag("hi-IN"),
            Locale.forLanguageTag("hi"),
            Locale.US
        )
        "arabic", "ar", "ar-sa" -> listOf(
            Locale.forLanguageTag("ar-SA"),
            Locale.forLanguageTag("ar"),
            Locale.US
        )
        else -> listOf(Locale.US, Locale.UK, Locale.getDefault())
    }

    private fun selectSupportedLocale(engine: TextToSpeech, language: String): Locale {
        val candidates = candidateLocalesForLanguage(language)
        for (loc in candidates) {
            val avail = runCatching { engine.isLanguageAvailable(loc) }.getOrDefault(TextToSpeech.LANG_NOT_SUPPORTED)
            if (avail >= TextToSpeech.LANG_AVAILABLE) {
                engine.language = loc
                return loc
            }
        }
        val fallback = candidates.lastOrNull() ?: Locale.US
        engine.language = fallback
        return fallback
    }

    fun previewTts(text: String, language: String, speed: Float, pitch: Float) {
        ensureTts { ready ->
            if (!ready) return@ensureTts
            tts?.let { engine ->
                selectSupportedLocale(engine, language)
                engine.setSpeechRate(speed.coerceIn(0.5f, 2.0f))
                engine.setPitch(pitch.coerceIn(0.5f, 2.0f))
                val cleaned = text.replace(Regex("\\[pause\\s*\\d*s?\\]", RegexOption.IGNORE_CASE), "... ")
                engine.speak(cleaned, TextToSpeech.QUEUE_FLUSH, null, "preview_${System.currentTimeMillis()}")
            }
        }
    }

    fun stopTts() {
        tts?.stop()
    }

    suspend fun synthesizeToWav(
        text: String,
        language: String,
        speed: Float,
        pitch: Float,
        titlePrefix: String = "voice"
    ): Result<File> = withContext(Dispatchers.Main) {
        val outFile = File(FileExportHelper.mediaDir(context), "${titlePrefix}_${System.currentTimeMillis()}.wav")
        val timedResult = withTimeoutOrNull(25_000L) {
            suspendCancellableCoroutine { cont ->
                ensureTts { ready ->
                    if (!ready) {
                        if (cont.isActive) {
                            cont.resume(
                                Result.failure(
                                    IllegalStateException("Device TextToSpeech engine unavailable. Install Google Speech Services or configure ElevenLabs/OpenAI TTS.")
                                )
                            )
                        }
                        return@ensureTts
                    }
                    val engine = tts ?: run {
                        if (cont.isActive) cont.resume(Result.failure(IllegalStateException("TTS not initialized.")))
                        return@ensureTts
                    }
                    selectSupportedLocale(engine, language)
                    engine.setSpeechRate(speed.coerceIn(0.5f, 2.0f))
                    engine.setPitch(pitch.coerceIn(0.5f, 2.0f))
                    val utteranceId = UUID.randomUUID().toString()
                    engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(id: String?) {}
                        override fun onDone(id: String?) {
                            if (id == utteranceId && cont.isActive) {
                                if (outFile.exists() && outFile.length() > 44L) {
                                    cont.resume(Result.success(outFile))
                                } else {
                                    cont.resume(Result.failure(IllegalStateException("TTS synthesized empty audio file.")))
                                }
                            }
                        }

                        @Deprecated("Deprecated in Java")
                        override fun onError(id: String?) {
                            if (id == utteranceId && cont.isActive) {
                                cont.resume(Result.failure(IllegalStateException("TTS synthesis failed for language $language.")))
                            }
                        }

                        override fun onError(id: String?, errorCode: Int) {
                            if (id == utteranceId && cont.isActive) {
                                cont.resume(Result.failure(IllegalStateException("TTS error code $errorCode for $language.")))
                            }
                        }
                    })
                    val cleaned = text.replace(Regex("\\[pause\\s*\\d*s?\\]", RegexOption.IGNORE_CASE), "... ")
                    val res = engine.synthesizeToFile(cleaned, Bundle(), outFile, utteranceId)
                    if (res != TextToSpeech.SUCCESS && cont.isActive) {
                        cont.resume(Result.failure(IllegalStateException("Failed to enqueue TTS synthesis ($language).")))
                    }
                }
            }
        }
        timedResult ?: Result.failure(IllegalStateException("TTS synthesis timed out after 25s."))
    }

    /**
     * Synthesizes a spoken clip honoring the selected VoiceProfile (User Upload, ElevenLabs, OpenAI TTS, or On-Device TTS).
     */
    suspend fun synthesizeVoiceProfileToWav(
        profile: VoiceProfile?,
        text: String,
        language: String,
        externalProviders: ExternalProvidersService,
        openAiService: OpenAiGptService,
        providerStore: ProviderPreferencesStore,
        titlePrefix: String = "scene_voice"
    ): Result<File> {
        val cleanedText = text.replace(Regex("\\[pause\\s*\\d*s?\\]", RegexOption.IGNORE_CASE), "... ").trim()
        if (cleanedText.isBlank()) {
            return Result.failure(IllegalArgumentException("Narration text is empty."))
        }
        if (profile == null) {
            return synthesizeToWav(cleanedText, language, 1.0f, 1.0f, titlePrefix)
        }

        val effectiveLang = profile.language.takeIf { it.isNotBlank() && !it.equals("Multi", true) } ?: language
        return when (VoiceProviderType.safeParse(profile.providerType)) {
            VoiceProviderType.USER_UPLOAD -> {
                val sample = File(profile.sampleAudioPath)
                if (sample.exists() && sample.length() > 64L) {
                    val dest = File(FileExportHelper.mediaDir(context), "${titlePrefix}_upload_${System.currentTimeMillis()}.wav")
                    decodeAudioFileToWav(sample, dest)
                } else {
                    synthesizeToWav(cleanedText, effectiveLang, profile.speed.toFloat(), profile.pitch.toFloat(), titlePrefix)
                }
            }
            VoiceProviderType.ELEVENLABS -> {
                val creds = providerStore.getRawCredentials("cloud_voice_clone")
                val voiceId = profile.externalVoiceId.trim()
                if (creds != null && voiceId.isNotBlank()) {
                    val mp3File = File(FileExportHelper.mediaDir(context), "${titlePrefix}_el_${System.currentTimeMillis()}.mp3")
                    val wavFile = File(FileExportHelper.mediaDir(context), "${titlePrefix}_el_${System.currentTimeMillis()}.wav")
                    val elRes = externalProviders.synthesizeElevenLabs(creds.first, creds.second, voiceId, cleanedText, mp3File)
                    if (elRes.isSuccess) {
                        val dec = decodeAudioFileToWav(mp3File, wavFile)
                        mp3File.delete()
                        if (dec.isSuccess) return dec
                    }
                }
                synthesizeToWav(cleanedText, effectiveLang, profile.speed.toFloat(), profile.pitch.toFloat(), titlePrefix)
            }
            VoiceProviderType.OPENAI_TTS -> {
                val creds = providerStore.getOpenAiCredentials()
                val voiceName = profile.externalVoiceId.ifBlank { "onyx" }
                if (creds != null) {
                    val mp3File = File(FileExportHelper.mediaDir(context), "${titlePrefix}_oai_${System.currentTimeMillis()}.mp3")
                    val wavFile = File(FileExportHelper.mediaDir(context), "${titlePrefix}_oai_${System.currentTimeMillis()}.wav")
                    val ttsRes = openAiService.synthesizeSpeechMp3(creds.first, creds.second, voiceName, cleanedText, mp3File)
                    if (ttsRes.isSuccess) {
                        val dec = decodeAudioFileToWav(mp3File, wavFile)
                        mp3File.delete()
                        if (dec.isSuccess) return dec
                    }
                }
                synthesizeToWav(cleanedText, effectiveLang, profile.speed.toFloat(), profile.pitch.toFloat(), titlePrefix)
            }
            VoiceProviderType.ON_DEVICE_TTS -> {
                synthesizeToWav(
                    text = cleanedText,
                    language = effectiveLang,
                    speed = profile.speed.toFloat().coerceIn(0.5f, 2.0f),
                    pitch = profile.pitch.toFloat().coerceIn(0.5f, 2.0f),
                    titlePrefix = titlePrefix
                )
            }
        }
    }

    /**
     * Decodes MP3/M4A/AAC/OGG/WAV audio files into canonical 44.1kHz Mono PCM-16 WAV using Android MediaExtractor + MediaCodec.
     */
    suspend fun decodeAudioFileToWav(inputFile: File, destWavFile: File): Result<File> = withContext(Dispatchers.IO) {
        if (!inputFile.exists() || inputFile.length() <= 44L) {
            return@withContext Result.failure(IllegalArgumentException("Audio file missing or empty."))
        }
        // Fast path if already RIFF/WAVE
        val header = ByteArray(4)
        inputFile.inputStream().use { it.read(header) }
        if (String(header, Charsets.US_ASCII) == "RIFF") {
            val parsed = parseWavPcm16(inputFile)
            if (parsed.samples.isNotEmpty()) {
                val mono = downmixToMono(parsed.samples, parsed.channels)
                val resampled = resampleLinear(mono, parsed.sampleRate, 44100)
                val shorts = ShortArray(resampled.size) { resampled[it].roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort() }
                writeWavPcm16(destWavFile, shorts, 44100)
                return@withContext Result.success(destWavFile)
            }
        }

        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(inputFile.absolutePath)
            var audioTrackIdx = -1
            var trackFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("audio/")) {
                    audioTrackIdx = i
                    trackFormat = fmt
                    break
                }
            }
            if (audioTrackIdx < 0 || trackFormat == null) {
                return@withContext Result.failure(IllegalStateException("No audio track found in ${inputFile.name}."))
            }
            extractor.selectTrack(audioTrackIdx)
            val mime = trackFormat.getString(MediaFormat.KEY_MIME).orEmpty()
            var sampleRate = trackFormat.getIntegerOrDefault(MediaFormat.KEY_SAMPLE_RATE, 44100)
            var channels = trackFormat.getIntegerOrDefault(MediaFormat.KEY_CHANNEL_COUNT, 1).coerceIn(1, 2)
            var pcmEncoding = AudioFormat.ENCODING_PCM_16BIT

            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(trackFormat, null, null, 0)
            codec.start()

            val pcmBytes = ByteArrayOutputStream()
            val outInfo = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            var loops = 0

            while (!outputDone && loops < 30_000) {
                loops++
                if (!inputDone) {
                    val inIdx = codec.dequeueInputBuffer(5_000)
                    if (inIdx >= 0) {
                        val inBuf = codec.getInputBuffer(inIdx)!!
                        val sampleSize = extractor.readSampleData(inBuf, 0)
                        if (sampleSize < 0) {
                            codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            codec.queueInputBuffer(inIdx, 0, sampleSize, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }
                val outIdx = codec.dequeueOutputBuffer(outInfo, 5_000)
                when {
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val outFmt = codec.outputFormat
                        sampleRate = outFmt.getIntegerOrDefault(MediaFormat.KEY_SAMPLE_RATE, sampleRate)
                        channels = outFmt.getIntegerOrDefault(MediaFormat.KEY_CHANNEL_COUNT, channels).coerceIn(1, 2)
                        pcmEncoding = outFmt.getIntegerOrDefault(MediaFormat.KEY_PCM_ENCODING, AudioFormat.ENCODING_PCM_16BIT)
                    }
                    outIdx >= 0 -> {
                        val outBuf = codec.getOutputBuffer(outIdx)
                        if (outBuf != null && outInfo.size > 0) {
                            val chunk = ByteArray(outInfo.size)
                            outBuf.position(outInfo.offset)
                            outBuf.get(chunk)
                            pcmBytes.write(chunk)
                        }
                        codec.releaseOutputBuffer(outIdx, false)
                        if ((outInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            outputDone = true
                        }
                    }
                }
            }

            val rawPcm = pcmBytes.toByteArray()
            if (rawPcm.size < 4) {
                return@withContext Result.failure(IllegalStateException("Decoded audio stream contained no PCM samples."))
            }

            val rawShorts: ShortArray = if (pcmEncoding == AudioFormat.ENCODING_PCM_FLOAT) {
                val fb = ByteBuffer.wrap(rawPcm).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer()
                ShortArray(fb.remaining()) { (fb.get() * 32767f).roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort() }
            } else {
                val sb = ByteBuffer.wrap(rawPcm).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                val arr = ShortArray(sb.remaining())
                sb.get(arr)
                arr
            }

            val mono = downmixToMono(rawShorts, channels)
            val resampled = resampleLinear(mono, sampleRate, 44100)
            val finalShorts = ShortArray(resampled.size) {
                resampled[it].roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            }
            writeWavPcm16(destWavFile, finalShorts, 44100)
            Result.success(destWavFile)
        } catch (e: Exception) {
            Log.e("VoiceAndAudioEngine", "decodeAudioFileToWav failed", e)
            destWavFile.delete()
            Result.failure(e)
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
    }

    private fun MediaFormat.getIntegerOrDefault(key: String, defaultVal: Int): Int =
        if (containsKey(key)) runCatching { getInteger(key) }.getOrDefault(defaultVal) else defaultVal

    fun playAudio(
        source: String,
        speed: Float = 1.0f,
        onCompletion: (() -> Unit)? = null,
        onError: ((String) -> Unit)? = null
    ) {
        stopAudio()
        if (source.isBlank()) {
            onError?.invoke("Audio source URL/path is empty.")
            return
        }
        try {
            val player = MediaPlayer().apply {
                setDataSource(source)
                setOnPreparedListener { mp ->
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                        runCatching {
                            mp.playbackParams = PlaybackParams().setSpeed(speed.coerceIn(0.5f, 2.0f))
                        }
                    }
                    mp.start()
                    _isPlayingAudio.value = true
                    _currentPlayingUrlOrPath.value = source
                }
                setOnCompletionListener {
                    _isPlayingAudio.value = false
                    _currentPlayingUrlOrPath.value = null
                    onCompletion?.invoke()
                }
                setOnErrorListener { _, what, extra ->
                    _isPlayingAudio.value = false
                    _currentPlayingUrlOrPath.value = null
                    onError?.invoke("Playback error ($what/$extra)")
                    true
                }
                prepareAsync()
            }
            mediaPlayer = player
        } catch (e: Exception) {
            Log.e("VoiceAndAudioEngine", "Failed to play audio", e)
            _isPlayingAudio.value = false
            _currentPlayingUrlOrPath.value = null
            onError?.invoke(e.localizedMessage ?: "Playback failed")
        }
    }

    fun stopAudio() {
        runCatching {
            mediaPlayer?.stop()
            mediaPlayer?.release()
        }
        mediaPlayer = null
        _isPlayingAudio.value = false
        _currentPlayingUrlOrPath.value = null
    }

    /**
     * Generates a genuine royalty-free ambient music bed WAV file (synthesized harmonic pad / desert wind)
     * and optionally mixes it with an existing WAV voiceover with volume, trim, fade-in, and fade-out.
     */
    suspend fun generateAmbientMusicOrMix(
        presetName: String,
        durationSec: Int,
        voiceFilePath: String?,
        voiceVolume: Float,
        musicVolume: Float,
        fadeInSec: Float,
        fadeOutSec: Float,
        trimStartSec: Float,
        trimEndSec: Float
    ): Result<File> = withContext(Dispatchers.IO) {
        try {
            val sampleRate = 22050
            val totalSamples = (durationSec.coerceIn(3, 180) * sampleRate)
            val baseFreq = when (presetName) {
                "Desert Wind Drone" -> 110.0
                "Tranquil Maqam Pad" -> 146.83
                "Dawn Horizon Ambient" -> 174.61
                else -> 130.81
            }

            val voiceSamples: ShortArray? = voiceFilePath?.let { path ->
                val f = File(path)
                if (f.exists() && f.length() > 44L) readWavPcm16(f) else null
            }

            val outSamples = ShortArray(totalSamples)
            val fadeInSamples = (fadeInSec * sampleRate).toInt().coerceAtLeast(1)
            val fadeOutSamples = (fadeOutSec * sampleRate).toInt().coerceAtLeast(1)
            val trimStartSamples = (trimStartSec * sampleRate).toInt().coerceAtLeast(0)
            val trimEndLimit = if (trimEndSec > trimStartSec) (trimEndSec * sampleRate).toInt() else totalSamples

            for (i in 0 until totalSamples) {
                val t = i.toDouble() / sampleRate
                val pad = (
                    0.50 * sin(2.0 * PI * baseFreq * t) +
                    0.30 * sin(2.0 * PI * (baseFreq * 1.5) * t) +
                    0.20 * sin(2.0 * PI * (baseFreq * 2.0) * t)
                ) * (0.7 + 0.3 * sin(2.0 * PI * 0.15 * t))

                var env = 1.0
                if (i < fadeInSamples) env *= i.toDouble() / fadeInSamples
                if (i > totalSamples - fadeOutSamples) env *= ((totalSamples - i).toDouble() / fadeOutSamples).coerceAtLeast(0.0)

                val musicSample = pad * 9000.0 * musicVolume.toDouble() * env

                var voiceSample = 0.0
                if (voiceSamples != null && i >= trimStartSamples && i < trimEndLimit) {
                    val vIdx = i - trimStartSamples
                    if (vIdx < voiceSamples.size) {
                        voiceSample = voiceSamples[vIdx].toDouble() * voiceVolume.toDouble()
                    }
                }

                val mixed = (musicSample + voiceSample).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                outSamples[i] = mixed.toShort()
            }

            val outFile = File(FileExportHelper.mediaDir(context), "mix_${System.currentTimeMillis()}.wav")
            writeWavPcm16(outFile, outSamples, sampleRate)
            Result.success(outFile)
        } catch (e: Exception) {
            Log.e("VoiceAndAudioEngine", "WAV generation/mix failed", e)
            Result.failure(e)
        }
    }

    fun readWavDurationSec(file: File): Float {
        if (!file.exists() || file.length() <= 44L) return 0f
        return runCatching { parseWavPcm16(file).durationSec }.getOrDefault(0f)
    }

    /**
     * Composes a unified 44100Hz mono PCM-16 WAV soundtrack combining all per-scene narration WAVs
     * at their exact timeline offsets underneath a softly ducked atmospheric ambient pad.
     */
    suspend fun composeTimelineAudioWav(
        clips: List<TimelineAudioClip>,
        totalDurationSec: Float,
        moodPreset: String = "Desert Wind Drone",
        voiceVolume: Float = 1.0f,
        musicVolume: Float = 0.55f
    ): Result<File> = withContext(Dispatchers.IO) {
        try {
            val targetSampleRate = 44100
            val safeDuration = totalDurationSec.coerceIn(3f, 600f)
            val totalSamples = (safeDuration * targetSampleRate).roundToInt().coerceAtLeast(targetSampleRate)

            val voiceTrack = FloatArray(totalSamples)
            val speechMask = BooleanArray(totalSamples)

            clips.forEach { clip ->
                val wavFile = clip.wavFile ?: return@forEach
                if (!wavFile.exists() || wavFile.length() <= 44L) return@forEach
                val parsed = parseWavPcm16(wavFile)
                if (parsed.samples.isEmpty() || parsed.sampleRate <= 0) return@forEach

                val monoSrc = downmixToMono(parsed.samples, parsed.channels)
                val resampled = resampleLinear(monoSrc, parsed.sampleRate, targetSampleRate)
                val startSample = (clip.startSec * targetSampleRate).roundToInt().coerceAtLeast(0)
                val endCap = ((clip.startSec + clip.durationSec) * targetSampleRate).roundToInt()
                    .coerceIn(startSample, totalSamples)

                for (i in resampled.indices) {
                    val dstIdx = startSample + i
                    if (dstIdx >= endCap || dstIdx >= totalSamples) break
                    val sampleVal = resampled[i]
                    voiceTrack[dstIdx] += sampleVal
                    if (abs(sampleVal) > 120f) {
                        speechMask[dstIdx] = true
                    }
                }
            }

            val baseFreq = when (moodPreset) {
                "Desert Wind Drone" -> 110.0
                "Tranquil Maqam Pad" -> 146.83
                "Dawn Horizon Ambient" -> 174.61
                else -> 130.81
            }

            val fadeInSamples = (1.5f * targetSampleRate).roundToInt().coerceAtLeast(1)
            val fadeOutSamples = (2.0f * targetSampleRate).roundToInt().coerceAtLeast(1)
            val outSamples = ShortArray(totalSamples)
            val safeVoiceGain = voiceVolume.coerceIn(0f, 1.8f)
            val safeMusicGain = musicVolume.coerceIn(0f, 1.5f)

            var duckGain = 1.0f
            for (i in 0 until totalSamples) {
                val targetDuck = if (speechMask[i]) 0.18f else 0.55f
                duckGain += (targetDuck - duckGain) * 0.002f

                val t = i.toDouble() / targetSampleRate
                val pad = (
                    0.50 * sin(2.0 * PI * baseFreq * t) +
                    0.30 * sin(2.0 * PI * (baseFreq * 1.5) * t) +
                    0.20 * sin(2.0 * PI * (baseFreq * 2.0) * t)
                ) * (0.75 + 0.25 * sin(2.0 * PI * 0.14 * t))

                var env = 1.0
                if (i < fadeInSamples) env *= i.toDouble() / fadeInSamples
                if (i > totalSamples - fadeOutSamples) {
                    env *= ((totalSamples - i).toDouble() / fadeOutSamples).coerceAtLeast(0.0)
                }

                val music = pad * 4200.0 * env * duckGain.toDouble() * (safeMusicGain / 0.55f)
                val mixed = (voiceTrack[i] * 1.08f * safeVoiceGain + music).roundToInt()
                    .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                outSamples[i] = mixed.toShort()
            }

            val outFile = File(
                FileExportHelper.mediaDir(context),
                "timeline_audio_${System.currentTimeMillis()}.wav"
            )
            writeWavPcm16(outFile, outSamples, targetSampleRate)
            Result.success(outFile)
        } catch (e: Exception) {
            Log.e("VoiceAndAudioEngine", "Timeline audio composition failed", e)
            Result.failure(e)
        }
    }

    fun parseWavPcm16(file: File): ParsedWavData {
        val bytes = file.readBytes()
        if (bytes.size <= 44) return ParsedWavData(22050, 1, ShortArray(0))
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)

        var sampleRate = 22050
        var channels = 1
        var dataOffset = 44
        var dataSize = bytes.size - 44

        // Parse standard RIFF/WAVE subchunks cleanly instead of assuming static 44-byte offset
        if (bytes.size >= 12 &&
            bytes[0] == 'R'.code.toByte() && bytes[1] == 'I'.code.toByte() &&
            bytes[2] == 'F'.code.toByte() && bytes[3] == 'F'.code.toByte()
        ) {
            var pos = 12
            while (pos + 8 <= bytes.size) {
                val id = String(bytes, pos, 4, Charsets.US_ASCII)
                val chunkSize = buf.getInt(pos + 4).coerceAtLeast(0)
                val bodyStart = pos + 8
                if (id == "fmt " && bodyStart + 16 <= bytes.size) {
                    channels = buf.getShort(bodyStart + 2).toInt().coerceIn(1, 2)
                    sampleRate = buf.getInt(bodyStart + 4).coerceIn(8000, 96000)
                } else if (id == "data") {
                    dataOffset = bodyStart
                    dataSize = chunkSize.coerceAtMost((bytes.size - bodyStart).coerceAtLeast(0))
                    break
                }
                val next = bodyStart + chunkSize + (chunkSize and 1)
                if (next <= pos) break
                pos = next
            }
        }

        val count = (dataSize / 2).coerceAtLeast(0)
        val shorts = ShortArray(count)
        if (count > 0 && dataOffset + count * 2 <= bytes.size) {
            ByteBuffer.wrap(bytes, dataOffset, count * 2)
                .order(ByteOrder.LITTLE_ENDIAN)
                .asShortBuffer()
                .get(shorts)
        }
        return ParsedWavData(sampleRate = sampleRate, channels = channels, samples = shorts)
    }

    private fun downmixToMono(samples: ShortArray, channels: Int): FloatArray {
        if (channels <= 1) {
            return FloatArray(samples.size) { samples[it].toFloat() }
        }
        val frameCount = samples.size / channels
        return FloatArray(frameCount) { idx ->
            var sum = 0f
            for (c in 0 until channels) {
                sum += samples[idx * channels + c].toFloat()
            }
            sum / channels
        }
    }

    private fun resampleLinear(input: FloatArray, srcRate: Int, dstRate: Int): FloatArray {
        if (input.isEmpty() || srcRate == dstRate) return input
        val ratio = srcRate.toDouble() / dstRate.toDouble()
        val outLen = (input.size / ratio).roundToInt().coerceAtLeast(1)
        val out = FloatArray(outLen)
        for (i in 0 until outLen) {
            val srcPos = i * ratio
            val idx0 = srcPos.toInt().coerceIn(0, input.lastIndex)
            val idx1 = (idx0 + 1).coerceIn(0, input.lastIndex)
            val frac = (srcPos - idx0).toFloat()
            out[i] = input[idx0] * (1f - frac) + input[idx1] * frac
        }
        return out
    }

    private fun readWavPcm16(file: File): ShortArray = parseWavPcm16(file).samples

    private fun writeWavPcm16(file: File, samples: ShortArray, sampleRate: Int) {
        val dataSize = samples.size * 2
        val totalSize = 36 + dataSize
        FileOutputStream(file).use { out ->
            val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
                put("RIFF".toByteArray(Charsets.US_ASCII))
                putInt(totalSize)
                put("WAVE".toByteArray(Charsets.US_ASCII))
                put("fmt ".toByteArray(Charsets.US_ASCII))
                putInt(16)
                putShort(1) // PCM
                putShort(1) // Mono
                putInt(sampleRate)
                putInt(sampleRate * 2)
                putShort(2)
                putShort(16)
                put("data".toByteArray(Charsets.US_ASCII))
                putInt(dataSize)
            }
            out.write(header.array())
            val pcmBuf = ByteBuffer.allocate(dataSize).order(ByteOrder.LITTLE_ENDIAN)
            for (s in samples) pcmBuf.putShort(s)
            out.write(pcmBuf.array())
        }
    }

    fun release() {
        stopAudio()
        tts?.stop()
        tts?.shutdown()
        tts = null
        ttsReady = false
    }
}
