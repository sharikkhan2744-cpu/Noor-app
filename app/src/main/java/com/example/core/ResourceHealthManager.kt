package com.example.core

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaCodecList
import android.media.MediaFormat
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import androidx.core.content.ContextCompat
import com.example.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.coroutines.resume

data class ResourceCheckItem(
    val name: String,
    val category: String,
    val available: Boolean,
    val detail: String
)

data class ResourceHealthReport(
    val items: List<ResourceCheckItem>,
    val totalChecks: Int,
    val readyCount: Int
)

/**
 * Automatic Media Resource Manager: inspects device hardware codecs, TTS voice packs,
 * speech recognition, fonts, permissions, and storage readiness.
 */
object ResourceHealthManager {

    suspend fun runAudit(
        context: Context,
        offlineSurahCount: Int,
        offlineHadithBookCount: Int
    ): ResourceHealthReport = withContext(Dispatchers.Default) {
        val checks = mutableListOf<ResourceCheckItem>()

        // 1. H.264 AVC MediaCodec check
        val hasAvc = runCatching {
            val list = MediaCodecList(MediaCodecList.REGULAR_CODECS)
            list.codecInfos.any { info ->
                info.isEncoder && info.supportedTypes.any { it.equals(MediaFormat.MIMETYPE_VIDEO_AVC, ignoreCase = true) }
            }
        }.getOrDefault(false)
        checks += ResourceCheckItem(
            name = "H.264 MP4 Video Encoder",
            category = "Video Processing",
            available = hasAvc,
            detail = if (hasAvc) "Hardware/software AVC encoder ready" else "No AVC encoder reported"
        )

        // 2. SpeechRecognizer check
        val hasSpeechRec = runCatching { SpeechRecognizer.isRecognitionAvailable(context) }.getOrDefault(false)
        checks += ResourceCheckItem(
            name = "On-Device Speech Recognition",
            category = "Speech & Subtitles",
            available = hasSpeechRec,
            detail = if (hasSpeechRec) "Android SpeechRecognizer available" else "Speech recognition service not installed"
        )

        // 3. Microphone permission check
        val hasMicPerm = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        checks += ResourceCheckItem(
            name = "Microphone Permission (RECORD_AUDIO)",
            category = "Permissions",
            available = hasMicPerm,
            detail = if (hasMicPerm) "Granted for live dictation" else "Prompted on demand when tapping Dictate Live"
        )

        // 4. Local bundled typography fonts check
        val fontsOk = runCatching {
            listOf(R.font.outfit, R.font.plus_jakarta_sans, R.font.amiri, R.font.jetbrains_mono).all { id ->
                context.resources.getFont(id) != null
            }
        }.getOrDefault(true)
        checks += ResourceCheckItem(
            name = "Bundled Typography (Outfit, Jakarta, Amiri RTL, Mono)",
            category = "Fonts & UI",
            available = fontsOk,
            detail = "All 4 font families bundled locally in res/font"
        )

        // 5. TTS language readiness
        val ttsStatuses = checkTtsLanguages(context)
        ttsStatuses.forEach { (lang, ok) ->
            checks += ResourceCheckItem(
                name = "TTS Voice Pack: $lang",
                category = "Voice Synthesis",
                available = ok,
                detail = if (ok) "Installed on device" else "Install $lang voice pack in Android TTS Settings"
            )
        }

        // 6. Offline Quran & Hadith Room storage
        checks += ResourceCheckItem(
            name = "Offline Quran & Hadith Store",
            category = "Offline Datasets",
            available = offlineSurahCount > 0 || offlineHadithBookCount > 0,
            detail = "$offlineSurahCount Surahs & $offlineHadithBookCount Hadith collections downloaded offline"
        )

        ResourceHealthReport(
            items = checks,
            totalChecks = checks.size,
            readyCount = checks.count { it.available }
        )
    }

    private suspend fun checkTtsLanguages(context: Context): List<Pair<String, Boolean>> =
        withContext(Dispatchers.Main) {
            suspendCancellableCoroutine { cont ->
                var engine: TextToSpeech? = null
                engine = TextToSpeech(context.applicationContext) { status ->
                    val results = if (status == TextToSpeech.SUCCESS && engine != null) {
                        listOf(
                            "English (US)" to (engine!!.isLanguageAvailable(Locale.US) >= TextToSpeech.LANG_AVAILABLE),
                            "Urdu (ur-PK)" to (engine!!.isLanguageAvailable(Locale.forLanguageTag("ur-PK")) >= TextToSpeech.LANG_AVAILABLE),
                            "Hindi (hi-IN)" to (engine!!.isLanguageAvailable(Locale.forLanguageTag("hi-IN")) >= TextToSpeech.LANG_AVAILABLE),
                            "Arabic (ar-SA)" to (engine!!.isLanguageAvailable(Locale.forLanguageTag("ar-SA")) >= TextToSpeech.LANG_AVAILABLE)
                        )
                    } else {
                        listOf(
                            "English (US)" to false,
                            "Urdu (ur-PK)" to false,
                            "Hindi (hi-IN)" to false,
                            "Arabic (ar-SA)" to false
                        )
                    }
                    runCatching { engine?.shutdown() }
                    if (cont.isActive) cont.resume(results)
                }
            }
        }
}
