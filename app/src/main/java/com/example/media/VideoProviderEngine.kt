package com.example.media

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import com.example.core.SacredFigureGuard
import com.example.data.local.NoorRoomDatabase
import com.example.data.local.ProviderPreferencesStore
import com.example.data.local.VideoGenerationTaskEntity
import com.example.data.model.OneClickCinematicPlan
import com.example.data.model.VideoCreativeOptions
import com.example.data.model.VideoGenerationMode
import com.example.data.model.VideoStylePreset
import com.example.data.remote.ExternalProvidersService
import com.example.data.remote.FirebaseAiRepository
import com.example.data.remote.OpenAiGptService
import com.example.data.repository.VideoRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import java.io.File

data class ProviderPlanResult(
    val plan: OneClickCinematicPlan,
    val providerUsed: String,
    val resolvedStyle: VideoStylePreset
)

data class ProviderImageResult(
    val bitmap: Bitmap,
    val providerName: String
)

/**
 * Unified Multi-Provider Video & Image Fallback Coordinator:
 * - Preserves explicit style keywords in prompts (e.g. "Anime", "Cartoon", "Cinematic") without overriding
 * - Routes Story Planning through Firebase AI (Gemini 3.8 Flash) -> OpenAI GPT fallback
 * - Routes Image Generation through Firebase AI (Nano Banana 2.1) -> OpenAI gpt-image-1/dall-e-3 fallback
 * - Supports Cloud Text-to-Video REST provider if configured by user in Provider Center
 * - Reports exact actionable errors if all configured providers fail (never returns fake video)
 */
class VideoProviderEngine(
    private val context: Context,
    private val aiRepo: FirebaseAiRepository,
    private val openAiService: OpenAiGptService,
    private val externalProviders: ExternalProvidersService,
    private val providerStore: ProviderPreferencesStore,
    private val videoRepository: VideoRepository? = runCatching {
        VideoRepository(
            taskDao = NoorRoomDatabase.getInstance(context).videoGenerationTaskDao(),
            providerStore = providerStore
        )
    }.getOrNull()
) {

    suspend fun generatePlanWithFallback(
        title: String,
        preferredLanguage: String,
        aspectRatio: String,
        options: VideoCreativeOptions,
        hadithGuidance: String,
        sacredProtection: Boolean
    ): ProviderPlanResult {
        val resolvedStyle = resolveEffectiveStyle(title, options.stylePreset)
        val styleDirective = buildStyleAndLightingDirective(resolvedStyle, options)
        val detectedLang = aiRepo.detectTitleLanguage(title)

        val geminiResult = runCatching {
            aiRepo.generateOneClickCinematicPlan(
                title = title,
                preferredLanguage = preferredLanguage,
                aspectRatio = aspectRatio,
                sacredProtection = sacredProtection
            )
        }

        if (geminiResult.isSuccess) {
            val rawPlan = geminiResult.getOrThrow()
            val stylizedScenes = rawPlan.scenes.map { sc ->
                sc.copy(
                    visualPrompt = composeStyledVisualPrompt(
                        baseVisualPrompt = sc.visualPrompt,
                        userPrompt = title,
                        resolvedStyle = resolvedStyle,
                        options = options,
                        sacredProtection = sacredProtection
                    ),
                    transitionType = if (options.transitionStyle != "Auto") options.transitionStyle else sc.transitionType
                )
            }
            return ProviderPlanResult(
                plan = rawPlan.copy(scenes = stylizedScenes),
                providerUsed = "Firebase AI (Gemini 3.8 Flash)",
                resolvedStyle = resolvedStyle
            )
        }

        val primaryErr = geminiResult.exceptionOrNull()
        if (primaryErr is CancellationException) throw primaryErr
        Log.w(TAG, "Firebase AI plan failed, checking OpenAI GPT fallback", primaryErr)

        val openAiCreds = providerStore.getOpenAiCredentials()
        if (openAiCreds != null) {
            val modelId = providerStore.observeOpenAiModel().first()
            val gptResult = openAiService.generateOneClickPlanWithGpt(
                baseUrl = openAiCreds.first,
                apiKey = openAiCreds.second,
                modelId = modelId,
                title = title,
                detectedLanguage = detectedLang,
                aspectRatio = aspectRatio,
                styleDirective = styleDirective,
                hadithGuidance = hadithGuidance,
                sacredProtection = sacredProtection
            )
            if (gptResult.isSuccess) {
                val gptPlan = gptResult.getOrThrow()
                val stylizedScenes = gptPlan.scenes.map { sc ->
                    sc.copy(
                        visualPrompt = composeStyledVisualPrompt(
                            baseVisualPrompt = sc.visualPrompt,
                            userPrompt = title,
                            resolvedStyle = resolvedStyle,
                            options = options,
                            sacredProtection = sacredProtection
                        )
                    )
                }
                return ProviderPlanResult(
                    plan = gptPlan.copy(scenes = stylizedScenes),
                    providerUsed = "OpenAI ($modelId Fallback)",
                    resolvedStyle = resolvedStyle
                )
            }
            val gptErr = gptResult.exceptionOrNull()
            throw IllegalStateException(
                "Story planning failed on Firebase AI (${primaryErr?.localizedMessage}) and OpenAI fallback (${gptErr?.localizedMessage})."
            )
        }

        throw IllegalStateException(
            "Story planning failed: ${primaryErr?.localizedMessage ?: "Unknown AI error"}. Configure OpenAI GPT in Provider Center as an automatic fallback or check network/App Check."
        )
    }

    suspend fun generateSceneImageWithFallback(
        promptText: String,
        negativePrompt: String,
        aspectRatio: String,
        sacredProtection: Boolean
    ): ProviderImageResult {
        val firebaseAttempt = runCatching {
            aiRepo.generateImage(
                promptText = promptText,
                negativePrompt = negativePrompt,
                aspectRatio = aspectRatio,
                resolution = "1K",
                sacredProtection = sacredProtection
            )
        }
        if (firebaseAttempt.isSuccess) {
            return ProviderImageResult(firebaseAttempt.getOrThrow(), "Firebase AI (Nano Banana 2.1)")
        }

        val fbErr = firebaseAttempt.exceptionOrNull()
        if (fbErr is CancellationException) throw fbErr
        Log.w(TAG, "Firebase image failed, checking OpenAI Image fallback", fbErr)

        val openAiCreds = providerStore.getOpenAiCredentials()
        if (openAiCreds != null) {
            val gptImg = openAiService.generateImageFallback(
                baseUrl = openAiCreds.first,
                apiKey = openAiCreds.second,
                promptText = promptText,
                aspectRatio = aspectRatio,
                sacredProtection = sacredProtection
            )
            if (gptImg.isSuccess) {
                return ProviderImageResult(gptImg.getOrThrow(), "OpenAI Image Fallback")
            }
            val oaiErr = gptImg.exceptionOrNull()
            throw IllegalStateException(
                "Image generation failed on Firebase (${fbErr?.localizedMessage}) and OpenAI (${oaiErr?.localizedMessage})."
            )
        }

        val fbMsg = fbErr?.localizedMessage ?: "Firebase Image API error"
        throw IllegalStateException(
            "$fbMsg. Tip: Connect an OpenAI API key in Provider Center or verify Firebase Blaze billing for image generation."
        )
    }

    suspend fun tryCloudTextToVideo(
        promptText: String,
        aspectRatio: String,
        durationSec: Int,
        mode: VideoGenerationMode,
        destMp4File: File,
        projectId: String = "cloud_${System.currentTimeMillis()}",
        style: String? = null,
        referenceImageFile: File? = null,
        onProgress: ((VideoGenerationTaskEntity) -> Unit)? = null
    ): Result<File> {
        if (mode == VideoGenerationMode.AI_SCENES_VOICE) {
            return Result.failure(IllegalStateException("AI_SCENES_VOICE mode selected"))
        }
        val repo = videoRepository
        if (repo != null) {
            return repo.generateAndDownloadVideo(
                projectId = projectId,
                prompt = promptText,
                aspectRatio = aspectRatio,
                durationSec = durationSec,
                resolution = "1080p",
                style = style,
                referenceImageFile = referenceImageFile,
                destMp4File = destMp4File,
                onProgress = onProgress
            )
        }
        val cloudCreds = providerStore.getRawCredentials("cloud_video_motion")
            ?: return Result.failure(
                IllegalStateException("Cloud Video Generation (Veo / Runway / Kling) is not configured in Provider Center.")
            )
        return externalProviders.generateCloudTextOrImageVideo(
            endpointUrl = cloudCreds.first,
            apiKey = cloudCreds.second,
            promptText = promptText,
            aspectRatio = aspectRatio,
            durationSec = durationSec,
            referenceImageFile = referenceImageFile,
            destMp4File = destMp4File
        )
    }

    companion object {
        private const val TAG = "VideoProviderEngine"

        /**
         * Detects explicit style keywords directly inside the user prompt so they are NEVER overridden.
         */
        fun detectExplicitStyleKeywords(prompt: String): VideoStylePreset? {
            val lower = prompt.lowercase()
            return when {
                lower.contains("anime") || lower.contains("manga") || lower.contains("cel shaded") -> VideoStylePreset.ANIME
                lower.contains("cartoon") || lower.contains("pixar") || lower.contains("2d animation") -> VideoStylePreset.CARTOON
                lower.contains("documentary") || lower.contains("archival") -> VideoStylePreset.DOCUMENTARY
                lower.contains("islamic historical") || lower.contains("arabesque") -> VideoStylePreset.ISLAMIC_HISTORICAL
                lower.contains("photorealistic") || lower.contains("realistic") || lower.contains("live action") -> VideoStylePreset.REALISTIC
                lower.contains("historical") -> VideoStylePreset.HISTORICAL
                lower.contains("cinematic") -> VideoStylePreset.CINEMATIC
                else -> null
            }
        }

        fun resolveEffectiveStyle(prompt: String, selectedPreset: VideoStylePreset): VideoStylePreset {
            val explicit = detectExplicitStyleKeywords(prompt)
            return explicit ?: selectedPreset
        }

        fun buildStyleAndLightingDirective(
            resolvedStyle: VideoStylePreset,
            options: VideoCreativeOptions
        ): String = buildString {
            append(resolvedStyle.promptDirective)
            append(", ")
            append(options.colorShade.label)
            append(" color palette (")
            append(options.colorShade.description)
            append(")")
            if (options.cameraShot != "Auto Mix") {
                append(", framing: ").append(options.cameraShot)
            }
        }

        fun composeStyledVisualPrompt(
            baseVisualPrompt: String,
            userPrompt: String,
            resolvedStyle: VideoStylePreset,
            options: VideoCreativeOptions,
            sacredProtection: Boolean
        ): String {
            val guard = SacredFigureGuard.enforce(baseVisualPrompt, "", sacredProtection)
            val directive = buildStyleAndLightingDirective(resolvedStyle, options)
            // Keep explicit user keywords visibly reinforced and prevent generic defaults from overwriting Anime/Cartoon
            val styleTag = if (resolvedStyle == VideoStylePreset.ANIME || resolvedStyle == VideoStylePreset.CARTOON) {
                "STRICT VISUAL STYLE: ${resolvedStyle.label} (${resolvedStyle.promptDirective}). Do NOT switch to live-action photo."
            } else {
                "Visual Style: $directive."
            }
            val cleanedBase = guard.sanitizedPrompt.trim()
            return buildString {
                append(styleTag).append(" ")
                append(cleanedBase)
                if (userPrompt.contains("anime", ignoreCase = true) && !cleanedBase.contains("anime", ignoreCase = true)) {
                    append(", authentic anime artwork style")
                }
                if (guard.negativeAdditions.isNotBlank()) {
                    append(". Avoid: ").append(guard.negativeAdditions)
                }
            }.take(3900)
        }
    }
}
