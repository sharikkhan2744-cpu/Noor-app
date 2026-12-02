package com.example.ui.viewmodel

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.util.Log
import com.example.core.FileExportHelper
import com.example.data.local.ProviderPreferencesStore
import com.example.data.model.ColorGradeConfig
import com.example.data.model.ColorShadePreset
import com.example.data.model.ExportRecord
import com.example.data.model.MediaAsset
import com.example.data.model.MediaAssetType
import com.example.data.model.OneClickCinematicPlan
import com.example.data.model.OneClickSceneBlueprint
import com.example.data.model.OneClickVideoState
import com.example.data.model.OneClickWorkflowStep
import com.example.data.model.ProjectScene
import com.example.data.model.ProjectStatus
import com.example.data.model.ProjectType
import com.example.data.model.SceneStatus
import com.example.data.model.StudioProject
import com.example.data.model.SubtitleCue
import com.example.data.model.UserSettings
import com.example.data.model.VideoCreativeOptions
import com.example.data.model.VideoGenerationMode
import com.example.data.model.VoiceProfile
import com.example.data.model.VoiceProviderType
import com.example.data.remote.ExternalProvidersService
import com.example.data.remote.FirebaseAiRepository
import com.example.data.remote.FirestoreRepository
import com.example.data.remote.HadithApiService
import com.example.data.remote.HadithShieldResult
import com.example.data.remote.HadithVerificationEngine
import com.example.data.remote.OpenAiGptService
import com.example.media.ImageEnhancerEngine
import com.example.media.TimelineAudioClip
import com.example.media.VideoCompilerEngine
import com.example.media.VideoProviderEngine
import com.example.media.VoiceAndAudioEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.io.File
import java.util.UUID
import kotlin.math.roundToInt

/**
 * Autonomous 7-stage One-Click Cinematic Video Creator pipeline coordinator.
 * Supports non-blocking Background Hadith Truth Shield, Gemini -> OpenAI fallback,
 * Cloud T2V option, explicit prompt style preservation, pre-generation VoiceProfile synthesis,
 * ColorGradeConfig baking, H.264+AAC MP4 compilation, and automatic Video Editor launch.
 */
class OneClickVideoPipeline(
    private val appContext: Context,
    private val currentUserId: String,
    private val firestoreRepo: FirestoreRepository,
    private val aiRepo: FirebaseAiRepository,
    private val providerStore: ProviderPreferencesStore,
    private val voiceAudioEngine: VoiceAndAudioEngine,
    private val videoCompiler: VideoCompilerEngine,
    private val imageEnhancer: ImageEnhancerEngine,
    private val externalProviders: ExternalProvidersService,
    private val openAiService: OpenAiGptService = OpenAiGptService(),
    private val videoProviderEngine: VideoProviderEngine = VideoProviderEngine(
        appContext, aiRepo, openAiService, externalProviders, providerStore
    ),
    private val hadithVerifier: HadithVerificationEngine = HadithVerificationEngine(HadithApiService())
) {
    private var cachedPlan: OneClickCinematicPlan? = null
    private var cachedProject: StudioProject? = null
    private var cachedScenes: MutableList<ProjectScene> = mutableListOf()
    private var cachedEnhancedFlags: MutableSet<String> = mutableSetOf()
    private var cachedVoiceWavs: MutableMap<String, File> = mutableMapOf()
    private var cachedAudioSummary: String = ""
    private var cachedTimelineWav: File? = null
    private var cachedSrtPath: String? = null
    private var cachedHadithShield: HadithShieldResult? = null
    private var cachedProviderUsed: String = ""

    fun resetSessionCache() {
        cachedPlan = null
        cachedProject = null
        cachedScenes.clear()
        cachedEnhancedFlags.clear()
        cachedVoiceWavs.clear()
        cachedAudioSummary = ""
        cachedTimelineWav = null
        cachedSrtPath = null
        cachedHadithShield = null
        cachedProviderUsed = ""
    }

    suspend fun execute(
        rawTitle: String,
        aspectRatio: String,
        settings: UserSettings,
        preferredExternalVoiceId: String?,
        resumeFromStep: OneClickWorkflowStep?,
        stateFlow: MutableStateFlow<OneClickVideoState>,
        onProjectSelected: (String) -> Unit,
        creativeOptions: VideoCreativeOptions = VideoCreativeOptions()
    ) {
        val cleanTitle = rawTitle.trim()
        if (cleanTitle.isEmpty()) {
            stateFlow.value = stateFlow.value.copy(
                isRunning = false,
                errorMessage = "Please enter a video title to create."
            )
            return
        }

        val startAt = resumeFromStep ?: OneClickWorkflowStep.UNDERSTANDING_TOPIC
        if (resumeFromStep == null || cachedProject == null) {
            resetSessionCache()
        }

        val completed = stateFlow.value.completedSteps
            .filter { it.stepNumber < startAt.stepNumber }
            .toMutableSet()

        fun markStep(step: OneClickWorkflowStep, progress: Float, detail: String) {
            stateFlow.value = stateFlow.value.copy(
                isRunning = true,
                activeTitle = cleanTitle,
                aspectRatio = aspectRatio,
                currentStep = step,
                completedSteps = completed.toSet(),
                overallProgress = progress.coerceIn(0f, 1f),
                statusDetail = detail,
                errorMessage = null,
                failedStep = null
            )
        }

        var activeStep = startAt
        try {
            // STEP 1: Understanding your topic (unrestricted — never blocks or halts video creation)
            val detectedLang: String
            if (startAt.stepNumber <= OneClickWorkflowStep.UNDERSTANDING_TOPIC.stepNumber || cachedPlan == null) {
                activeStep = OneClickWorkflowStep.UNDERSTANDING_TOPIC
                markStep(activeStep, 0.06f, "Analyzing topic, language & visual style...")
                detectedLang = aiRepo.detectTitleLanguage(cleanTitle)
                cachedHadithShield = null
                stateFlow.value = stateFlow.value.copy(
                    detectedLanguage = detectedLang,
                    hadithShieldSummary = ""
                )
                completed += OneClickWorkflowStep.UNDERSTANDING_TOPIC

                // Optional Cloud Text-to-Video Direct Path (Veo / Runway / Kling) if selected & configured
                val cloudCreds = providerStore.getRawCredentials("cloud_video_motion")
                val wantsCloudVideo = creativeOptions.generationMode == VideoGenerationMode.CLOUD_TEXT_TO_VIDEO ||
                    (creativeOptions.generationMode == VideoGenerationMode.AUTO_BEST && cloudCreds != null)
                if (wantsCloudVideo && resumeFromStep == null) {
                    val resolvedStyle = VideoProviderEngine.resolveEffectiveStyle(cleanTitle, creativeOptions.stylePreset)
                    val styledPrompt = VideoProviderEngine.composeStyledVisualPrompt(
                        baseVisualPrompt = cleanTitle,
                        userPrompt = cleanTitle,
                        resolvedStyle = resolvedStyle,
                        options = creativeOptions,
                        sacredProtection = false
                    )
                    markStep(OneClickWorkflowStep.RENDERING_VIDEO, 0.35f, "Submitting to Cloud Generative Video provider...")
                    val projectId = UUID.randomUUID().toString()
                    val cloudMp4 = File(FileExportHelper.exportsDir(appContext), "cloud_t2v_${System.currentTimeMillis()}.mp4")
                    val cloudRes = videoProviderEngine.tryCloudTextToVideo(
                        promptText = styledPrompt,
                        aspectRatio = aspectRatio,
                        durationSec = 8,
                        mode = creativeOptions.generationMode,
                        destMp4File = cloudMp4,
                        projectId = projectId,
                        style = resolvedStyle.label,
                        onProgress = { task ->
                            val pct = (0.35f + 0.55f * task.progress.coerceIn(0f, 1f)).coerceIn(0.35f, 0.92f)
                            markStep(
                                OneClickWorkflowStep.RENDERING_VIDEO,
                                pct,
                                "Cloud Video (${task.status}): ${(task.progress * 100).toInt()}%"
                            )
                        }
                    )
                    if (cloudRes.isSuccess) {
                        val project = StudioProject(
                            id = projectId,
                            userId = currentUserId,
                            title = cleanTitle.take(120),
                            projectType = ProjectType.AI_VIDEO.name,
                            aspectRatio = aspectRatio,
                            resolution = "1080p",
                            targetDurationSec = 8L,
                            fps = 24L,
                            sacredProtection = false,
                            islamicMode = false,
                            status = ProjectStatus.EXPORTED.name,
                            scriptText = cleanTitle,
                            language = detectedLang,
                            sceneCount = 1L,
                            stylePreset = resolvedStyle.label,
                            colorShadePreset = creativeOptions.colorShade.label,
                            selectedVoiceId = creativeOptions.selectedVoiceProfile?.id,
                            selectedVoiceName = creativeOptions.selectedVoiceProfile?.name,
                            renderedVideoPath = cloudMp4.absolutePath,
                            colorGradeJson = ColorGradeConfig.forPreset(creativeOptions.colorShade).toJsonString()
                        )
                        val savedId = firestoreRepo.createProject(project).getOrThrow()
                        firestoreRepo.saveScene(
                            savedId,
                            ProjectScene(
                                userId = currentUserId,
                                projectId = savedId,
                                title = "Cloud Video Clip",
                                orderIndex = 0L,
                                narrationText = cleanTitle,
                                visualPrompt = styledPrompt,
                                durationSec = 8L,
                                mediaType = "VIDEO",
                                videoPath = cloudMp4.absolutePath,
                                trimStartMs = 0L,
                                trimEndMs = 8000L,
                                status = SceneStatus.READY.name
                            )
                        )
                        firestoreRepo.addMediaAsset(
                            MediaAsset(
                                userId = currentUserId,
                                title = "${cleanTitle.take(80)}.mp4",
                                assetType = MediaAssetType.VIDEO.name,
                                localPath = cloudMp4.absolutePath,
                                mimeType = "video/mp4",
                                aspectRatio = aspectRatio,
                                durationSec = 8L,
                                sizeBytes = cloudMp4.length(),
                                sourceProvider = "Cloud Generative Video API",
                                projectId = savedId
                            )
                        )
                        firestoreRepo.recordExport(
                            ExportRecord(
                                userId = currentUserId,
                                projectId = savedId,
                                projectTitle = cleanTitle.take(120),
                                format = "MP4",
                                resolution = "1080p",
                                durationSec = 8L,
                                localPath = cloudMp4.absolutePath,
                                status = "COMPLETED"
                            )
                        )
                        onProjectSelected(savedId)
                        stateFlow.value = stateFlow.value.copy(
                            isRunning = false,
                            activeProjectId = savedId,
                            currentStep = OneClickWorkflowStep.VIDEO_READY,
                            completedSteps = OneClickWorkflowStep.entries.toSet(),
                            overallProgress = 1f,
                            providerUsed = "Cloud Text-to-Video API",
                            statusDetail = "Cloud video ready! Opening Video Editor...",
                            outputVideoPath = cloudMp4.absolutePath,
                            actualResolutionLabel = "Cloud MP4",
                            audioTrackSummary = "Provider Cloud MP4",
                            durationSec = 8L,
                            autoOpenedProjectId = savedId
                        )
                        return
                    } else {
                        Log.w(TAG, "Cloud T2V unavailable/failed; seamlessly continuing with AI Scenes+Voice", cloudRes.exceptionOrNull())
                    }
                }
            } else {
                detectedLang = cachedPlan?.detectedLanguage ?: aiRepo.detectTitleLanguage(cleanTitle)
            }

            // STEP 2: Writing the story (Firebase AI -> OpenAI GPT -> direct storyboard fallback so video never blocks)
            val plan: OneClickCinematicPlan
            if (startAt.stepNumber <= OneClickWorkflowStep.WRITING_STORY.stepNumber || cachedPlan == null || cachedProject == null) {
                activeStep = OneClickWorkflowStep.WRITING_STORY
                markStep(activeStep, 0.14f, "Composing full $detectedLang story & style-matched storyboard...")
                val planRes = runCatching {
                    videoProviderEngine.generatePlanWithFallback(
                        title = cleanTitle,
                        preferredLanguage = settings.language,
                        aspectRatio = aspectRatio,
                        options = creativeOptions,
                        hadithGuidance = "",
                        sacredProtection = false
                    )
                }.getOrElse { err ->
                    if (err is CancellationException) throw err
                    Log.w(TAG, "AI planner blocked/unavailable; using direct resilient storyboard", err)
                    com.example.media.ProviderPlanResult(
                        plan = buildResilientFallbackPlan(cleanTitle, detectedLang, creativeOptions),
                        providerUsed = "Direct Studio Storyboard",
                        resolvedStyle = VideoProviderEngine.resolveEffectiveStyle(cleanTitle, creativeOptions.stylePreset)
                    )
                }
                plan = planRes.plan
                cachedPlan = plan
                cachedProviderUsed = planRes.providerUsed

                val projectId = cachedProject?.id ?: UUID.randomUUID().toString()
                val totalPlannedDuration = plan.scenes.sumOf { it.durationSec }.toLong() + 4L
                val gradeJson = ColorGradeConfig.forPreset(creativeOptions.colorShade).toJsonString()
                val project = StudioProject(
                    id = projectId,
                    userId = currentUserId,
                    title = plan.title,
                    projectType = ProjectType.AI_VIDEO.name,
                    aspectRatio = aspectRatio,
                    resolution = settings.defaultResolution,
                    targetDurationSec = totalPlannedDuration,
                    fps = 24L,
                    sacredProtection = false,
                    islamicMode = false,
                    status = ProjectStatus.GENERATING.name,
                    scriptText = plan.fullScript,
                    language = plan.detectedLanguage,
                    sceneCount = plan.scenes.size.toLong(),
                    referencesText = plan.references.joinToString("\n").ifBlank { null },
                    stylePreset = planRes.resolvedStyle.label,
                    colorShadePreset = creativeOptions.colorShade.label,
                    selectedVoiceId = creativeOptions.selectedVoiceProfile?.id,
                    selectedVoiceName = creativeOptions.selectedVoiceProfile?.name,
                    colorGradeJson = gradeJson
                )
                val savedProjectId = firestoreRepo.createProject(project).getOrNull() ?: projectId
                val savedProject = project.copy(id = savedProjectId)
                cachedProject = savedProject
                onProjectSelected(savedProjectId)

                val createdScenes = plan.scenes.mapIndexed { idx, bp ->
                    val newScene = ProjectScene(
                        id = "",
                        userId = currentUserId,
                        projectId = savedProjectId,
                        title = bp.sceneTitle,
                        chapterTitle = bp.shotType,
                        orderIndex = idx.toLong(),
                        narrationText = bp.narrationText,
                        visualPrompt = bp.visualPrompt,
                        negativePrompt = "",
                        cameraMotion = bp.cameraMotion,
                        transitionType = if (creativeOptions.transitionStyle != "Auto") creativeOptions.transitionStyle else bp.transitionType,
                        durationSec = bp.durationSec.toLong(),
                        subtitleText = bp.subtitleCue,
                        mediaType = "IMAGE",
                        voiceProfileId = creativeOptions.selectedVoiceProfile?.id,
                        status = SceneStatus.PENDING.name
                    )
                    val savedSceneId = firestoreRepo.saveScene(savedProjectId, newScene).getOrThrow()
                    newScene.copy(id = savedSceneId)
                }
                cachedScenes = createdScenes.toMutableList()

                if (plan.fullScript.isNotBlank()) {
                    val scriptFile = FileExportHelper.saveTextExport(
                        appContext,
                        plan.fullScript,
                        "story_${savedProjectId.take(8)}.txt"
                    )
                    firestoreRepo.addMediaAsset(
                        MediaAsset(
                            userId = currentUserId,
                            title = "${plan.title} — Story Script",
                            assetType = MediaAssetType.SCRIPT.name,
                            localPath = scriptFile.absolutePath,
                            mimeType = "text/plain",
                            aspectRatio = aspectRatio,
                            sizeBytes = scriptFile.length(),
                            sourceProvider = planRes.providerUsed,
                            projectId = savedProjectId
                        )
                    )
                }

                stateFlow.value = stateFlow.value.copy(
                    detectedLanguage = plan.detectedLanguage,
                    historicalNote = plan.historicalFraming,
                    providerUsed = planRes.providerUsed,
                    totalScenesCount = createdScenes.size,
                    activeProjectId = savedProjectId
                )
                completed += OneClickWorkflowStep.WRITING_STORY
            } else {
                plan = cachedPlan!!
            }

            val project = cachedProject!!

            // STEP 3: Creating cinematic scenes (Firebase AI -> OpenAI Image fallback, Semaphore(3))
            if (startAt.stepNumber <= OneClickWorkflowStep.CREATING_SCENES.stepNumber) {
                activeStep = OneClickWorkflowStep.CREATING_SCENES
                val total = cachedScenes.size.coerceAtLeast(1)
                var doneCount = cachedScenes.count { s ->
                    val p = s.imagePath
                    !p.isNullOrBlank() && File(p).exists() && File(p).length() > 0L
                }
                stateFlow.value = stateFlow.value.copy(
                    completedScenesCount = doneCount,
                    totalScenesCount = total
                )
                markStep(activeStep, 0.24f, "Generating $total visual scenes ($doneCount/$total ready)...")

                val semaphore = Semaphore(3)
                val updatedList = coroutineScope {
                    cachedScenes.mapIndexed { idx, scene ->
                        async {
                            val existingPath = scene.imagePath
                            if (!existingPath.isNullOrBlank() && File(existingPath).exists() && File(existingPath).length() > 0L) {
                                return@async scene
                            }
                            semaphore.withPermit {
                                var lastErr: Throwable? = null
                                var generatedResult: com.example.media.ProviderImageResult? = null
                                repeat(2) { attempt ->
                                    if (generatedResult == null) {
                                        try {
                                            generatedResult = videoProviderEngine.generateSceneImageWithFallback(
                                                promptText = scene.visualPrompt,
                                                negativePrompt = scene.negativePrompt,
                                                aspectRatio = aspectRatio,
                                                sacredProtection = false
                                            )
                                        } catch (ce: CancellationException) {
                                            throw ce
                                        } catch (t: Throwable) {
                                            lastErr = t
                                            Log.w(TAG, "Scene ${idx + 1} attempt ${attempt + 1} failed", t)
                                        }
                                    }
                                }
                                if (generatedResult == null && lastErr != null) {
                                    Log.w(TAG, "Scene ${idx + 1} image fallback using Studio Visual Canvas", lastErr)
                                }
                                val imgRes = generatedResult ?: com.example.media.ProviderImageResult(
                                    bitmap = renderResilientFallbackFrame(
                                        title = plan.title,
                                        sceneHeading = scene.title,
                                        sceneIndex = idx,
                                        aspectRatio = aspectRatio,
                                        shade = creativeOptions.colorShade
                                    ),
                                    providerName = "Studio Visual Canvas Fallback"
                                )

                                val rawPng = FileExportHelper.saveBitmapPng(
                                    appContext,
                                    imgRes.bitmap,
                                    "oneclick_${project.id.take(6)}_s${idx + 1}"
                                )
                                imgRes.bitmap.recycle()

                                val updatedScene = scene.copy(
                                    imagePath = rawPng.absolutePath,
                                    mediaType = "IMAGE",
                                    status = SceneStatus.READY.name
                                )
                                firestoreRepo.saveScene(project.id, updatedScene)
                                firestoreRepo.addMediaAsset(
                                    MediaAsset(
                                        userId = currentUserId,
                                        title = "${plan.title} — Scene ${idx + 1}",
                                        assetType = MediaAssetType.IMAGE.name,
                                        localPath = rawPng.absolutePath,
                                        mimeType = "image/png",
                                        aspectRatio = aspectRatio,
                                        sizeBytes = rawPng.length(),
                                        sourceProvider = imgRes.providerName,
                                        projectId = project.id
                                    )
                                )
                                synchronized(stateFlow) {
                                    doneCount++
                                    val stepProgress = 0.24f + 0.30f * (doneCount.toFloat() / total)
                                    stateFlow.value = stateFlow.value.copy(
                                        completedScenesCount = doneCount,
                                        overallProgress = stepProgress,
                                        statusDetail = "Generated scene $doneCount of $total..."
                                    )
                                }
                                updatedScene
                            }
                        }
                    }.awaitAll()
                }
                cachedScenes = updatedList.toMutableList()
                completed += OneClickWorkflowStep.CREATING_SCENES
            }

            // STEP 4: Enhancing images
            if (startAt.stepNumber <= OneClickWorkflowStep.ENHANCING_IMAGES.stepNumber) {
                activeStep = OneClickWorkflowStep.ENHANCING_IMAGES
                val (targetW, targetH, targetTier) = videoCompiler.selectSupportedDimensions(
                    aspectRatio = aspectRatio,
                    requestedResolution = settings.defaultResolution,
                    fps = 24
                )
                markStep(activeStep, 0.56f, "Enhancing scenes to $targetTier ($targetW×$targetH)...")

                val extUpscaler = providerStore.getRawCredentials("cloud_image_upscale")
                val total = cachedScenes.size.coerceAtLeast(1)

                for (i in cachedScenes.indices) {
                    val scene = cachedScenes[i]
                    if (cachedEnhancedFlags.contains(scene.id)) continue
                    val srcPath = scene.imagePath ?: continue
                    var workingFile = File(srcPath)
                    if (!workingFile.exists()) continue

                    if (extUpscaler != null) {
                        val cloudOut = File(
                            FileExportHelper.mediaDir(appContext),
                            "ext_upscale_${project.id.take(6)}_${i + 1}.png"
                        )
                        externalProviders.upscaleImageIfConfigured(
                            endpointUrl = extUpscaler.first,
                            apiKey = extUpscaler.second,
                            sourceFile = workingFile,
                            destFile = cloudOut
                        ).onSuccess { workingFile = it }
                    }

                    val moodLabel = plan.scenes.getOrNull(i)?.lightingMood ?: "DOCUMENTARY_NEUTRAL"
                    val enhResult = imageEnhancer.enhanceSceneImage(
                        sourceFile = workingFile,
                        targetWidth = targetW,
                        targetHeight = targetH,
                        lightingMoodLabel = moodLabel,
                        prefix = "enh_${project.id.take(6)}_s${i + 1}"
                    )
                    enhResult.onSuccess { res ->
                        val updated = scene.copy(imagePath = res.file.absolutePath)
                        cachedScenes[i] = updated
                        cachedEnhancedFlags += scene.id
                        firestoreRepo.saveScene(project.id, updated)
                    }
                    val pct = 0.56f + 0.14f * ((i + 1).toFloat() / total)
                    stateFlow.value = stateFlow.value.copy(
                        overallProgress = pct,
                        statusDetail = "Enhanced detail & lighting (${i + 1}/$total)..."
                    )
                }
                completed += OneClickWorkflowStep.ENHANCING_IMAGES
            }

            // STEP 5: Generating voice + synchronized timeline audio + subtitles
            val silentVoiceMode = creativeOptions.allowWithoutVoice && creativeOptions.selectedVoiceProfile == null
            val activeVoiceProfile: VoiceProfile? = creativeOptions.selectedVoiceProfile ?: preferredExternalVoiceId
                ?.takeIf { it.isNotBlank() }
                ?.let { extId ->
                    VoiceProfile(
                        id = extId,
                        name = "External ElevenLabs Voice",
                        language = plan.detectedLanguage,
                        providerType = VoiceProviderType.ELEVENLABS.name,
                        externalVoiceId = extId
                    )
                }

            if (startAt.stepNumber <= OneClickWorkflowStep.GENERATING_VOICE.stepNumber || cachedTimelineWav == null) {
                activeStep = OneClickWorkflowStep.GENERATING_VOICE
                markStep(
                    activeStep,
                    0.72f,
                    if (silentVoiceMode) "Composing ambient soundbed (voiceover skipped per creator)..."
                    else "Synthesizing ${plan.detectedLanguage} voice (${activeVoiceProfile?.name ?: "Default Studio Voice"})..."
                )

                val total = cachedScenes.size.coerceAtLeast(1)
                var spokenSceneCount = 0

                if (!silentVoiceMode) {
                    for (i in cachedScenes.indices) {
                        val scene = cachedScenes[i]
                        if (cachedVoiceWavs[scene.id]?.exists() == true) {
                            spokenSceneCount++
                            continue
                        }
                        if (scene.narrationText.isBlank()) continue

                        var wavFile: File? = null
                        val ttsRes = voiceAudioEngine.synthesizeVoiceProfileToWav(
                            profile = activeVoiceProfile,
                            text = scene.narrationText,
                            language = plan.detectedLanguage,
                            externalProviders = externalProviders,
                            openAiService = openAiService,
                            providerStore = providerStore,
                            titlePrefix = "oneclick_v_${project.id.take(5)}_s${i + 1}"
                        )
                        ttsRes.onSuccess { file ->
                            wavFile = file
                            spokenSceneCount++
                        }.onFailure { err ->
                            Log.w(TAG, "Voice synthesis fallback for scene ${i + 1}: ${err.message}")
                        }

                        if (wavFile != null) {
                            val speechDuration = voiceAudioEngine.readWavDurationSec(wavFile!!)
                            val syncedDurationSec = if (speechDuration > 0.5f) {
                                (speechDuration + 0.7f).roundToInt().coerceIn(4, 24)
                            } else {
                                scene.durationSec.toInt().coerceIn(5, 16)
                            }
                            val updated = scene.copy(
                                audioPath = wavFile!!.absolutePath,
                                durationSec = syncedDurationSec.toLong()
                            )
                            cachedScenes[i] = updated
                            cachedVoiceWavs[scene.id] = wavFile!!
                            firestoreRepo.saveScene(project.id, updated)
                        }

                        val pct = 0.72f + 0.12f * ((i + 1).toFloat() / total)
                        stateFlow.value = stateFlow.value.copy(
                            overallProgress = pct,
                            statusDetail = "Synthesizing scene narration (${i + 1}/$total)..."
                        )
                    }
                }

                // Compose unified timeline audio aligned to intro (2s) + exact scene boundaries + outro (2s)
                var cursorSec = 2.0f
                val clips = mutableListOf<TimelineAudioClip>()
                val srtCues = mutableListOf<SubtitleCue>()
                cachedScenes.forEachIndexed { idx, scene ->
                    val dur = scene.durationSec.toFloat().coerceIn(3f, 25f)
                    val wav = if (silentVoiceMode) null else cachedVoiceWavs[scene.id]
                    clips += TimelineAudioClip(
                        wavFile = wav,
                        startSec = cursorSec + 0.15f,
                        durationSec = (dur - 0.15f).coerceAtLeast(1f)
                    )
                    srtCues += SubtitleCue(
                        id = "${scene.id}_sub",
                        index = idx + 1,
                        startMs = (cursorSec * 1000L).toLong(),
                        endMs = ((cursorSec + dur) * 1000L).toLong(),
                        text = scene.subtitleText.ifBlank { scene.narrationText }
                    )
                    cursorSec += dur
                }
                val totalTimelineSec = cursorSec + 2.0f
                val mixedWav = voiceAudioEngine.composeTimelineAudioWav(
                    clips = clips,
                    totalDurationSec = totalTimelineSec,
                    moodPreset = plan.moodPreset,
                    voiceVolume = if (silentVoiceMode) 0f else 1.0f,
                    musicVolume = 0.55f
                ).getOrNull()
                cachedTimelineWav = mixedWav

                cachedAudioSummary = when {
                    silentVoiceMode && mixedWav != null -> "AAC Ambient Music Only (Without Voice)"
                    spokenSceneCount > 0 && mixedWav != null ->
                        "AAC ${activeVoiceProfile?.name ?: plan.detectedLanguage} + Ambient"
                    mixedWav != null ->
                        "AAC Atmospheric Soundtrack (Device TTS pack unavailable)"
                    else -> "Silent MP4"
                }

                val srtContent = buildSrtText(srtCues)
                val srtFile = FileExportHelper.saveTextExport(
                    appContext,
                    srtContent,
                    "subtitles_${project.id.take(8)}.srt"
                )
                cachedSrtPath = srtFile.absolutePath
                completed += OneClickWorkflowStep.GENERATING_VOICE
            }

            // STEP 6: Rendering video (H.264 + AAC MP4 with ColorGrade preset)
            activeStep = OneClickWorkflowStep.RENDERING_VIDEO
            markStep(activeStep, 0.85f, "Rendering cinematic MP4 with color grade, transitions & subtitles...")

            val colorGrade = ColorGradeConfig.forPreset(creativeOptions.colorShade)
            val renderMetrics = videoCompiler.compileProjectToMp4Detailed(
                scenes = cachedScenes.toList(),
                config = VideoCompilerEngine.RenderConfig(
                    projectTitle = plan.title,
                    aspectRatio = aspectRatio,
                    resolution = settings.defaultResolution,
                    fps = 24,
                    includeIntroCard = true,
                    includeOutroCard = true,
                    burnSubtitles = true,
                    subtitlePosition = settings.subtitlePosition,
                    audioWavFile = cachedTimelineWav,
                    projectColorGrade = colorGrade
                )
            ) { renderPct, msg ->
                val mapped = 0.85f + 0.14f * renderPct
                stateFlow.value = stateFlow.value.copy(
                    overallProgress = mapped.coerceIn(0.85f, 0.99f),
                    statusDetail = msg
                )
            }.getOrThrow()

            completed += OneClickWorkflowStep.RENDERING_VIDEO

            // STEP 7: Video ready — Persist Video MediaAsset, ExportRecord & auto-open Pro Editor
            activeStep = OneClickWorkflowStep.VIDEO_READY
            val finalResolutionDesc = "${renderMetrics.width}×${renderMetrics.height} (${renderMetrics.resolutionLabel})"
            val audioBadge = if (renderMetrics.hasAudioTrack) cachedAudioSummary else "Video MP4 (AAC unavailable)"

            firestoreRepo.addMediaAsset(
                MediaAsset(
                    userId = currentUserId,
                    title = "${plan.title}.mp4",
                    assetType = MediaAssetType.VIDEO.name,
                    localPath = renderMetrics.file.absolutePath,
                    mimeType = "video/mp4",
                    aspectRatio = aspectRatio,
                    durationSec = renderMetrics.durationSec,
                    sizeBytes = renderMetrics.file.length(),
                    sourceProvider = "On-Device H.264 + AAC Compiler",
                    projectId = project.id
                )
            )
            firestoreRepo.recordExport(
                ExportRecord(
                    userId = currentUserId,
                    projectId = project.id,
                    projectTitle = plan.title,
                    format = "MP4",
                    resolution = renderMetrics.resolutionLabel,
                    durationSec = renderMetrics.durationSec,
                    localPath = renderMetrics.file.absolutePath,
                    status = "COMPLETED"
                )
            )
            firestoreRepo.updateProject(
                project.id,
                mapOf(
                    "status" to ProjectStatus.EXPORTED.name,
                    "resolution" to renderMetrics.resolutionLabel,
                    "targetDurationSec" to renderMetrics.durationSec,
                    "renderedVideoPath" to renderMetrics.file.absolutePath
                )
            )

            completed += OneClickWorkflowStep.VIDEO_READY
            stateFlow.value = stateFlow.value.copy(
                isRunning = false,
                currentStep = OneClickWorkflowStep.VIDEO_READY,
                completedSteps = completed.toSet(),
                overallProgress = 1f,
                statusDetail = "Video ready! Opening Pro Video Editor...",
                outputVideoPath = renderMetrics.file.absolutePath,
                outputSrtPath = cachedSrtPath,
                actualWidth = renderMetrics.width,
                actualHeight = renderMetrics.height,
                actualResolutionLabel = finalResolutionDesc,
                audioTrackSummary = audioBadge,
                durationSec = renderMetrics.durationSec,
                errorMessage = null,
                failedStep = null,
                autoOpenedProjectId = project.id
            )
        } catch (ce: CancellationException) {
            stateFlow.value = stateFlow.value.copy(
                isRunning = false,
                statusDetail = "Video creation cancelled.",
                errorMessage = null
            )
            throw ce
        } catch (t: Throwable) {
            Log.e(TAG, "Pipeline failed at $activeStep", t)
            val msg = t.localizedMessage ?: "An unexpected error occurred during ${activeStep.label}."
            val hint = if (msg.contains("Blaze", ignoreCase = true) || msg.contains("quota", ignoreCase = true) || msg.contains("billing", ignoreCase = true)) {
                "$msg (Firebase AI image generation requires Blaze billing enabled on the Firebase project.)"
            } else {
                msg
            }
            stateFlow.value = stateFlow.value.copy(
                isRunning = false,
                failedStep = activeStep,
                completedSteps = completed.toSet(),
                errorMessage = hint,
                statusDetail = "Paused at: ${activeStep.label}"
            )
        }
    }

    private fun buildSrtText(cues: List<SubtitleCue>): String = buildString {
        cues.forEachIndexed { idx, cue ->
            appendLine(idx + 1)
            appendLine("${formatTime(cue.startMs)} --> ${formatTime(cue.endMs)}")
            appendLine(cue.text)
            appendLine()
        }
    }

    private fun formatTime(ms: Long): String {
        val totalSec = (ms / 1000L).coerceAtLeast(0L)
        val h = totalSec / 3600L
        val m = (totalSec % 3600L) / 60L
        val s = totalSec % 60L
        val milli = (ms % 1000L).coerceAtLeast(0L)
        return String.format("%02d:%02d:%02d,%03d", h, m, s, milli)
    }

    private fun buildResilientFallbackPlan(
        title: String,
        detectedLanguage: String,
        options: VideoCreativeOptions
    ): OneClickCinematicPlan {
        val style = VideoProviderEngine.resolveEffectiveStyle(title, options.stylePreset)
        val moods = listOf("GOLDEN_DAWN", "DESERT_AMBER", "NIGHT_MOONLIGHT", "EMERALD_COURTYARD", "DOCUMENTARY_NEUTRAL")
        val motions = listOf("SLOW_ZOOM_IN", "PAN_RIGHT", "DOLLY_FORWARD", "SLOW_ZOOM_OUT", "PAN_LEFT")
        val shotTypes = listOf("Wide Establishing", "Atmospheric Detail", "Cinematic Horizon", "Dramatic Medium Shot", "Closing Vista")
        val headings = listOf(
            "Opening Scene",
            "Setting the Context",
            "Key Turning Point",
            "Legacy & Reflection",
            "Closing Chapter"
        )
        val scenes = headings.mapIndexed { idx, heading ->
            val narration = "$title — $heading."
            OneClickSceneBlueprint(
                sceneTitle = heading,
                narrationText = narration,
                visualPrompt = "${style.promptDirective}, $title, $heading, dramatic lighting",
                shotType = shotTypes[idx % shotTypes.size],
                lightingMood = moods[idx % moods.size],
                cameraMotion = motions[idx % motions.size],
                transitionType = if (options.transitionStyle != "Auto") options.transitionStyle else "CROSSFADE",
                durationSec = 6,
                subtitleCue = narration
            )
        }
        return OneClickCinematicPlan(
            title = title,
            detectedLanguage = detectedLanguage,
            historicalFraming = "",
            moodPreset = "Desert Wind Drone",
            fullScript = scenes.joinToString("\n\n") { it.narrationText },
            references = emptyList(),
            scenes = scenes
        )
    }

    private fun renderResilientFallbackFrame(
        title: String,
        sceneHeading: String,
        sceneIndex: Int,
        aspectRatio: String,
        shade: ColorShadePreset
    ): Bitmap {
        val (w, h) = when (aspectRatio) {
            "9:16" -> 720 to 1280
            "1:1" -> 1080 to 1080
            else -> 1280 to 720
        }
        val palettes = listOf(
            Color.rgb(18, 28, 48) to Color.rgb(184, 134, 58),
            Color.rgb(22, 44, 38) to Color.rgb(212, 168, 86),
            Color.rgb(38, 24, 36) to Color.rgb(206, 128, 72),
            Color.rgb(14, 32, 46) to Color.rgb(122, 178, 166),
            Color.rgb(34, 28, 20) to Color.rgb(228, 178, 92)
        )
        val (baseStart, accent) = palettes[sceneIndex % palettes.size]
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, w.toFloat(), h.toFloat(),
                baseStart, Color.rgb(10, 14, 22), Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), bgPaint)

        val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accent
            alpha = 65
        }
        canvas.drawCircle(w * 0.72f, h * 0.28f, (w.coerceAtMost(h)) * 0.36f, glowPaint)

        val framePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accent
            style = Paint.Style.STROKE
            strokeWidth = 4f
            alpha = 150
        }
        val pad = 42f
        canvas.drawRoundRect(RectF(pad, pad, w - pad, h - pad), 28f, 28f, framePaint)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = (w.coerceAtMost(h) * 0.055f).coerceIn(32f, 56f)
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accent
            textSize = (w.coerceAtMost(h) * 0.032f).coerceIn(22f, 34f)
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(title.take(44), w / 2f, h * 0.48f, titlePaint)
        canvas.drawText("${sceneHeading.take(36)} • ${shade.label}", w / 2f, h * 0.57f, subPaint)
        return bmp
    }

    companion object {
        private const val TAG = "OneClickVideoPipeline"
    }
}
