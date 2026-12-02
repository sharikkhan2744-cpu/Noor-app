package com.example.data.model

data class DocumentaryScenePlan(
    val sceneTitle: String,
    val chapterTitle: String,
    val narrationText: String,
    val visualPrompt: String,
    val cameraMotion: String,
    val durationSec: Int
)

data class DocumentaryChapterPlan(
    val chapterNumber: Int,
    val chapterTitle: String,
    val summary: String,
    val scenes: List<DocumentaryScenePlan>
)

data class DocumentaryPlan(
    val title: String,
    val introduction: String,
    val estimatedMinutes: Int,
    val chapters: List<DocumentaryChapterPlan>,
    val references: List<String>,
    val conclusion: String,
    val credits: String
)

data class IslamicResearchResult(
    val question: String,
    val verificationStatus: String,
    val quranSection: List<String>,
    val sahihHadithSection: List<String>,
    val otherHadithSection: List<String>,
    val historicalReportsSection: List<String>,
    val scholarlyOpinionsSection: List<String>,
    val unverifiedReportsSection: List<String>,
    val disputedInterpretationsSection: List<String>,
    val authenticityNotes: String
)

enum class FactCheckStatus(val label: String) {
    VERIFIED("VERIFIED"),
    SUPPORTED_BY_SOURCE("SUPPORTED BY SOURCE"),
    HISTORICAL_REPORT("HISTORICAL REPORT"),
    DISPUTED("DISPUTED"),
    WEAK_OR_UNCERTAIN("WEAK OR UNCERTAIN"),
    UNVERIFIED("UNVERIFIED"),
    SOURCE_NOT_FOUND("SOURCE NOT FOUND");

    companion object {
        fun safeParse(raw: String?): FactCheckStatus {
            val normalized = raw?.trim()?.uppercase()?.replace(' ', '_') ?: ""
            return entries.firstOrNull { it.name == normalized } ?: UNVERIFIED
        }
    }
}

data class FactCheckClaim(
    val claim: String,
    val status: FactCheckStatus,
    val bookName: String,
    val author: String,
    val reference: String,
    val reportType: String,
    val conflictingVersions: String,
    val warningNote: String
)

data class SubtitleCue(
    val id: String,
    val index: Int,
    val startMs: Long,
    val endMs: Long,
    val text: String
)

enum class ProviderCategory(val displayName: String) {
    VIDEO_GENERATION("VIDEO GENERATION"),
    IMAGE_GENERATION("IMAGE GENERATION"),
    VOICE_GENERATION("VOICE GENERATION"),
    SPEECH_RECOGNITION("SPEECH RECOGNITION"),
    MUSIC_GENERATION("MUSIC GENERATION"),
    AI_SCRIPT_WRITING("AI SCRIPT WRITING"),
    RESEARCH_AND_SEARCH("RESEARCH AND SEARCH"),
    VIDEO_PROCESSING("VIDEO PROCESSING")
}

enum class ProviderConnectionStatus(val label: String) {
    CONNECTED("Connected"),
    AVAILABLE_ON_DEVICE("On-Device Ready"),
    SETUP_REQUIRED("Setup Required"),
    UNAVAILABLE("Unavailable"),
    ERROR("Connection Error")
}

data class ProviderStatusItem(
    val id: String,
    val name: String,
    val category: ProviderCategory,
    val supportedFunctions: List<String>,
    val status: ProviderConnectionStatus,
    val isBuiltIn: Boolean,
    val setupGuide: String,
    val endpointHint: String,
    val lastError: String? = null,
    val usageNote: String = ""
)

data class OneClickSceneBlueprint(
    val sceneTitle: String,
    val narrationText: String,
    val visualPrompt: String,
    val shotType: String,
    val lightingMood: String,
    val cameraMotion: String,
    val transitionType: String,
    val durationSec: Int,
    val subtitleCue: String
)

data class OneClickCinematicPlan(
    val title: String,
    val detectedLanguage: String,
    val historicalFraming: String,
    val moodPreset: String,
    val fullScript: String,
    val references: List<String>,
    val scenes: List<OneClickSceneBlueprint>
)

enum class OneClickWorkflowStep(val stepNumber: Int, val label: String) {
    UNDERSTANDING_TOPIC(1, "Understanding your topic"),
    WRITING_STORY(2, "Writing the story"),
    CREATING_SCENES(3, "Creating cinematic scenes"),
    ENHANCING_IMAGES(4, "Enhancing images"),
    GENERATING_VOICE(5, "Generating voice"),
    RENDERING_VIDEO(6, "Rendering video"),
    VIDEO_READY(7, "Video ready")
}

data class OneClickVideoState(
    val isRunning: Boolean = false,
    val activeTitle: String = "",
    val aspectRatio: String = "16:9",
    val detectedLanguage: String = "",
    val currentStep: OneClickWorkflowStep? = null,
    val completedSteps: Set<OneClickWorkflowStep> = emptySet(),
    val overallProgress: Float = 0f,
    val statusDetail: String = "",
    val completedScenesCount: Int = 0,
    val totalScenesCount: Int = 0,
    val activeProjectId: String? = null,
    val historicalNote: String = "",
    val hadithShieldSummary: String = "",
    val providerUsed: String = "",
    val outputVideoPath: String? = null,
    val outputSrtPath: String? = null,
    val actualWidth: Int = 0,
    val actualHeight: Int = 0,
    val actualResolutionLabel: String = "",
    val audioTrackSummary: String = "",
    val durationSec: Long = 0L,
    val errorMessage: String? = null,
    val failedStep: OneClickWorkflowStep? = null,
    val autoOpenedProjectId: String? = null
)

enum class VideoGenerationMode(val label: String) {
    AUTO_BEST("Auto Best Provider"),
    AI_SCENES_VOICE("AI Scenes + Voice MP4"),
    CLOUD_TEXT_TO_VIDEO("Cloud Text-to-Video")
}

enum class VideoStylePreset(val label: String, val promptDirective: String) {
    AI_AUTO("AI Auto Style", "Match the visual style naturally to the topic atmosphere"),
    CINEMATIC("Cinematic", "cinematic film still, anamorphic lens bokeh, dramatic volumetric lighting, 35mm movie grade"),
    ANIME("Anime", "high-budget Japanese anime film art style, clean cel shading, expressive painterly backgrounds, Makoto Shinkai atmosphere"),
    CARTOON("Cartoon", "stylized 2D/3D illustrated cartoon animation aesthetic, crisp outlines, vibrant storybook colors"),
    DOCUMENTARY("Documentary", "archival historical documentary photography style, crisp authentic texture, grounded realism"),
    REALISTIC("Realistic", "photorealistic ultra-detailed photography, natural daylight physics, lifelike textures"),
    HISTORICAL("Historical", "classical historical period epic visual, ancient parchment, stone, brass, oil lamp atmosphere"),
    ISLAMIC_HISTORICAL("Islamic Historical Visuals", "dignified Islamic heritage art, geometric arabesque stone architecture, golden dawn desert horizon, calligraphy, sacred light rays")
}

enum class ColorShadePreset(val label: String, val description: String) {
    NATURAL("Natural", "Balanced neutral colors"),
    GOLDEN("Golden", "Warm golden amber highlights & honey glow"),
    BLACK_CINEMATIC("Black Cinematic", "Deep obsidian contrast, moody film shadows"),
    DARK_CINEMATIC("Dark Cinematic", "Atmospheric low-key charcoal slate tone"),
    WARM("Warm", "Inviting sunset copper warmth"),
    COOL("Cool", "Crisp sapphire & moonlight coolness"),
    VINTAGE("Vintage", "Classic warm sepia archival film grain feel"),
    DRAMATIC_LIGHTING("Dramatic Lighting", "High contrast sculptural highlights & deep shadows"),
    SOFT_LIGHTING("Soft Lighting", "Gentle luminous diffused pastel light"),
    BRIGHT("Bright", "Clean lifted airy exposure")
}

data class ColorGradeConfig(
    val presetName: String = "Natural",
    val brightness: Float = 0f,     // -0.5f..0.5f
    val contrast: Float = 1.0f,     // 0.5f..1.8f
    val saturation: Float = 1.0f,   // 0f..2.0f
    val exposure: Float = 0f,       // -1.0f..1.0f stops
    val temperature: Float = 0f,    // -1.0f (cool)..1.0f (warm)
    val highlights: Float = 0f,     // -0.5f..0.5f
    val shadows: Float = 0f,        // -0.5f..0.5f
    val tint: Float = 0f,           // -0.5f..0.5f (green..magenta)
    val sharpness: Float = 0f       // 0f..1.0f
) {
    fun toJsonString(): String = org.json.JSONObject().apply {
        put("presetName", presetName)
        put("brightness", brightness.toDouble())
        put("contrast", contrast.toDouble())
        put("saturation", saturation.toDouble())
        put("exposure", exposure.toDouble())
        put("temperature", temperature.toDouble())
        put("highlights", highlights.toDouble())
        put("shadows", shadows.toDouble())
        put("tint", tint.toDouble())
        put("sharpness", sharpness.toDouble())
    }.toString()

    companion object {
        fun fromJson(raw: String?): ColorGradeConfig {
            if (raw.isNullOrBlank()) return ColorGradeConfig()
            return runCatching {
                val j = org.json.JSONObject(raw)
                ColorGradeConfig(
                    presetName = j.optString("presetName", "Natural"),
                    brightness = j.optDouble("brightness", 0.0).toFloat(),
                    contrast = j.optDouble("contrast", 1.0).toFloat(),
                    saturation = j.optDouble("saturation", 1.0).toFloat(),
                    exposure = j.optDouble("exposure", 0.0).toFloat(),
                    temperature = j.optDouble("temperature", 0.0).toFloat(),
                    highlights = j.optDouble("highlights", 0.0).toFloat(),
                    shadows = j.optDouble("shadows", 0.0).toFloat(),
                    tint = j.optDouble("tint", 0.0).toFloat(),
                    sharpness = j.optDouble("sharpness", 0.0).toFloat()
                )
            }.getOrDefault(ColorGradeConfig())
        }

        fun forPreset(preset: ColorShadePreset): ColorGradeConfig = when (preset) {
            ColorShadePreset.NATURAL -> ColorGradeConfig(presetName = preset.label)
            ColorShadePreset.GOLDEN -> ColorGradeConfig(
                presetName = preset.label, brightness = 0.03f, contrast = 1.12f,
                saturation = 1.18f, exposure = 0.08f, temperature = 0.42f, highlights = 0.10f
            )
            ColorShadePreset.BLACK_CINEMATIC -> ColorGradeConfig(
                presetName = preset.label, brightness = -0.06f, contrast = 1.32f,
                saturation = 0.85f, exposure = -0.15f, shadows = -0.22f
            )
            ColorShadePreset.DARK_CINEMATIC -> ColorGradeConfig(
                presetName = preset.label, brightness = -0.04f, contrast = 1.24f,
                saturation = 0.90f, exposure = -0.10f, temperature = -0.12f, shadows = -0.15f
            )
            ColorShadePreset.WARM -> ColorGradeConfig(
                presetName = preset.label, brightness = 0.02f, contrast = 1.06f,
                saturation = 1.15f, temperature = 0.35f
            )
            ColorShadePreset.COOL -> ColorGradeConfig(
                presetName = preset.label, brightness = 0.0f, contrast = 1.08f,
                saturation = 0.95f, temperature = -0.38f, tint = -0.04f
            )
            ColorShadePreset.VINTAGE -> ColorGradeConfig(
                presetName = preset.label, brightness = 0.02f, contrast = 0.94f,
                saturation = 0.68f, temperature = 0.28f, shadows = 0.12f
            )
            ColorShadePreset.DRAMATIC_LIGHTING -> ColorGradeConfig(
                presetName = preset.label, brightness = -0.03f, contrast = 1.36f,
                saturation = 1.08f, highlights = 0.22f, shadows = -0.20f, sharpness = 0.35f
            )
            ColorShadePreset.SOFT_LIGHTING -> ColorGradeConfig(
                presetName = preset.label, brightness = 0.05f, contrast = 0.90f,
                saturation = 0.96f, exposure = 0.12f, shadows = 0.15f
            )
            ColorShadePreset.BRIGHT -> ColorGradeConfig(
                presetName = preset.label, brightness = 0.10f, contrast = 1.05f,
                saturation = 1.08f, exposure = 0.24f, highlights = 0.12f
            )
        }
    }
}

data class SubtitleStyleConfig(
    val fontFamily: String = "SANS_SERIF", // SANS_SERIF, SERIF, MONOSPACE
    val fontSizeSp: Float = 24f,
    val textColorArgb: Int = android.graphics.Color.rgb(248, 244, 236),
    val bgColorArgb: Int = android.graphics.Color.argb(185, 10, 17, 28),
    val position: String = "BOTTOM",       // TOP, CENTER, BOTTOM
    val outlineEnabled: Boolean = true,
    val shadowEnabled: Boolean = true
) {
    fun toJsonString(): String = org.json.JSONObject().apply {
        put("fontFamily", fontFamily)
        put("fontSizeSp", fontSizeSp.toDouble())
        put("textColorArgb", textColorArgb)
        put("bgColorArgb", bgColorArgb)
        put("position", position)
        put("outlineEnabled", outlineEnabled)
        put("shadowEnabled", shadowEnabled)
    }.toString()

    companion object {
        fun fromJson(raw: String?): SubtitleStyleConfig {
            if (raw.isNullOrBlank()) return SubtitleStyleConfig()
            return runCatching {
                val j = org.json.JSONObject(raw)
                SubtitleStyleConfig(
                    fontFamily = j.optString("fontFamily", "SANS_SERIF"),
                    fontSizeSp = j.optDouble("fontSizeSp", 24.0).toFloat(),
                    textColorArgb = j.optInt("textColorArgb", android.graphics.Color.rgb(248, 244, 236)),
                    bgColorArgb = j.optInt("bgColorArgb", android.graphics.Color.argb(185, 10, 17, 28)),
                    position = j.optString("position", "BOTTOM"),
                    outlineEnabled = j.optBoolean("outlineEnabled", true),
                    shadowEnabled = j.optBoolean("shadowEnabled", true)
                )
            }.getOrDefault(SubtitleStyleConfig())
        }
    }
}

enum class ExportPreset(
    val label: String,
    val aspectRatio: String,
    val resolution: String,
    val fps: Int
) {
    YOUTUBE_1080P("YouTube Standard (16:9 1080p)", "16:9", "1080p", 30),
    YOUTUBE_SHORTS("YouTube Shorts (9:16 1080p)", "9:16", "1080p", 30),
    INSTAGRAM_REELS("Instagram Reels (9:16 1080p)", "9:16", "1080p", 30),
    FAST_720P("Fast HD (720p)", "16:9", "720p", 24),
    SQUARE_1080("Square Feed (1:1 1080p)", "1:1", "1080p", 30)
}

data class VideoCreativeOptions(
    val stylePreset: VideoStylePreset = VideoStylePreset.AI_AUTO,
    val colorShade: ColorShadePreset = ColorShadePreset.NATURAL,
    val cameraShot: String = "Auto Mix",
    val transitionStyle: String = "Auto",
    val generationMode: VideoGenerationMode = VideoGenerationMode.AUTO_BEST,
    val selectedVoiceProfile: VoiceProfile? = null,
    val allowWithoutVoice: Boolean = false
)


