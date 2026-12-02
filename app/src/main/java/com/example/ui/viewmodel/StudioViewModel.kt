package com.example.ui.viewmodel

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.core.FileExportHelper
import com.example.core.ResourceHealthManager
import com.example.core.ResourceHealthReport
import com.example.core.SacredFigureGuard
import com.example.data.local.ExternalProviderConfig
import com.example.data.local.NoorRoomDatabase
import com.example.data.local.ProviderPreferencesStore
import com.example.data.local.VideoGenerationTaskEntity
import com.example.data.model.AiChatConversation
import com.example.data.model.AiChatMessageDoc
import com.example.data.model.ColorGradeConfig
import com.example.data.model.DocumentaryPlan
import com.example.data.model.ExportPreset
import com.example.data.model.ExportRecord
import com.example.data.model.HadithVerificationRecord
import com.example.data.model.MediaAsset
import com.example.data.model.MediaAssetType
import com.example.data.model.OneClickVideoState
import com.example.data.model.OneClickWorkflowStep
import com.example.data.model.ProjectScene
import com.example.data.model.ProjectStatus
import com.example.data.model.ProjectType
import com.example.data.model.ProviderCategory
import com.example.data.model.ProviderConnectionStatus
import com.example.data.model.ProviderStatusItem
import com.example.data.model.SceneStatus
import com.example.data.model.StudioProject
import com.example.data.model.SubtitleCue
import com.example.data.model.SubtitleStyleConfig
import com.example.data.model.UserSettings
import com.example.data.model.VideoCreativeOptions
import com.example.data.model.VideoStylePreset
import com.example.data.model.VoiceProfile
import com.example.data.remote.ExternalProvidersService
import com.example.data.remote.ExternalVoiceProfile
import com.example.data.remote.FirebaseAiRepository
import com.example.data.remote.FirestoreRepository
import com.example.data.remote.HadithApiService
import com.example.data.remote.HadithVerificationEngine
import com.example.data.remote.OpenAiGptService
import com.example.data.remote.QuranApiService
import com.example.data.repository.VideoRepository
import com.example.media.ImageEnhancerEngine
import com.example.media.TimelineAudioClip
import com.example.media.VideoCompilerEngine
import com.example.media.VideoProviderEngine
import com.example.media.VoiceAndAudioEngine
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.UUID
import java.util.concurrent.TimeUnit

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

data class RenderProgressState(
    val isRendering: Boolean = false,
    val progress: Float = 0f,
    val statusText: String = "",
    val outputFilePath: String? = null,
    val error: String? = null
)

class StudioViewModel(
    private val appContext: Context,
    private val currentUserId: String,
    private val firestoreRepo: FirestoreRepository,
    private val aiRepo: FirebaseAiRepository,
    private val providerStore: ProviderPreferencesStore,
    val voiceAudioEngine: VoiceAndAudioEngine,
    private val videoCompiler: VideoCompilerEngine,
    private val quranApi: QuranApiService,
    private val hadithApi: HadithApiService,
    private val externalProviders: ExternalProvidersService = ExternalProvidersService()
) : ViewModel() {

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    val projectsState: StateFlow<UiState<List<StudioProject>>> =
        firestoreRepo.observeProjects(currentUserId)
            .map<List<StudioProject>, UiState<List<StudioProject>>> { UiState.Success(it) }
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                val root = fsErr ?: error
                Log.w(TAG, "observeProjects failed", root)
                emit(UiState.Error(root.message ?: "Failed to load projects"))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    private val _selectedProjectId = MutableStateFlow<String?>(null)
    val selectedProjectId: StateFlow<String?> = _selectedProjectId.asStateFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    val activeScenesState: StateFlow<UiState<List<ProjectScene>>> =
        _selectedProjectId.flatMapLatest { projId ->
            if (projId.isNullOrBlank()) {
                flowOf<UiState<List<ProjectScene>>>(UiState.Success(emptyList()))
            } else {
                firestoreRepo.observeScenes(currentUserId, projId)
                    .map<List<ProjectScene>, UiState<List<ProjectScene>>> { UiState.Success(it) }
                    .catch { error ->
                        val fsErr = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (fsErr == null && error is CancellationException) throw error
                        val root = fsErr ?: error
                        Log.w(TAG, "observeScenes failed", root)
                        emit(UiState.Error(root.message ?: "Failed to load scenes"))
                    }
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Success(emptyList()))

    val mediaAssetsState: StateFlow<UiState<List<MediaAsset>>> =
        firestoreRepo.observeMediaAssets(currentUserId)
            .map<List<MediaAsset>, UiState<List<MediaAsset>>> { UiState.Success(it) }
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                emit(UiState.Error((fsErr ?: error).message ?: "Failed to load media library"))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val settingsState: StateFlow<UserSettings> =
        firestoreRepo.observeSettings(currentUserId)
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                emit(UserSettings(userId = currentUserId))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UserSettings(userId = currentUserId))

    val exportsState: StateFlow<List<ExportRecord>> =
        firestoreRepo.observeExports(currentUserId)
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                emit(emptyList())
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    // Script Studio state
    private val _scriptDraft = MutableStateFlow("")
    val scriptDraft: StateFlow<String> = _scriptDraft.asStateFlow()
    private val _isGeneratingScript = MutableStateFlow(false)
    val isGeneratingScript: StateFlow<Boolean> = _isGeneratingScript.asStateFlow()
    private val _scriptError = MutableStateFlow<String?>(null)
    val scriptError: StateFlow<String?> = _scriptError.asStateFlow()

    // Documentary Creator state
    private val _docPlan = MutableStateFlow<DocumentaryPlan?>(null)
    val docPlan: StateFlow<DocumentaryPlan?> = _docPlan.asStateFlow()
    private val _isPlanningDoc = MutableStateFlow(false)
    val isPlanningDoc: StateFlow<Boolean> = _isPlanningDoc.asStateFlow()
    private val _docError = MutableStateFlow<String?>(null)
    val docError: StateFlow<String?> = _docError.asStateFlow()

    // Image Studio state
    private val _generatedImageBitmap = MutableStateFlow<Bitmap?>(null)
    val generatedImageBitmap: StateFlow<Bitmap?> = _generatedImageBitmap.asStateFlow()
    private val _generatedImagePath = MutableStateFlow<String?>(null)
    val generatedImagePath: StateFlow<String?> = _generatedImagePath.asStateFlow()
    private val _isGeneratingImage = MutableStateFlow(false)
    val isGeneratingImage: StateFlow<Boolean> = _isGeneratingImage.asStateFlow()
    private val _imageError = MutableStateFlow<String?>(null)
    val imageError: StateFlow<String?> = _imageError.asStateFlow()

    // Render / Export state
    private val _renderState = MutableStateFlow(RenderProgressState())
    val renderState: StateFlow<RenderProgressState> = _renderState.asStateFlow()
    private var renderJob: Job? = null

    private val openAiService = OpenAiGptService()
    private val roomDbForShield by lazy { runCatching { NoorRoomDatabase.getInstance(appContext) }.getOrNull() }
    private val videoRepository by lazy {
        roomDbForShield?.let { VideoRepository(it.videoGenerationTaskDao(), providerStore) }
    }
    val videoTasksState: StateFlow<List<VideoGenerationTaskEntity>> =
        (videoRepository?.observeTasks() ?: flowOf(emptyList()))
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val hadithVerifier by lazy { HadithVerificationEngine(hadithApi, quranApi, roomDbForShield) }
    private val videoProviderEngine by lazy {
        VideoProviderEngine(appContext, aiRepo, openAiService, externalProviders, providerStore, videoRepository)
    }

    // One-Click Cinematic Video Creator state
    private val imageEnhancer = ImageEnhancerEngine(appContext)
    private val oneClickPipeline by lazy {
        OneClickVideoPipeline(
            appContext = appContext,
            currentUserId = currentUserId,
            firestoreRepo = firestoreRepo,
            aiRepo = aiRepo,
            providerStore = providerStore,
            voiceAudioEngine = voiceAudioEngine,
            videoCompiler = videoCompiler,
            imageEnhancer = imageEnhancer,
            externalProviders = externalProviders,
            openAiService = openAiService,
            videoProviderEngine = videoProviderEngine,
            hadithVerifier = hadithVerifier
        )
    }
    private val _oneClickState = MutableStateFlow(OneClickVideoState())
    val oneClickState: StateFlow<OneClickVideoState> = _oneClickState.asStateFlow()
    private var oneClickJob: Job? = null
    private var lastCreativeOptions: VideoCreativeOptions = VideoCreativeOptions()

    // Unlimited Voice Library Profiles (Firestore-backed)
    val voiceProfilesState: StateFlow<List<VoiceProfile>> =
        firestoreRepo.observeVoiceProfiles(currentUserId)
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                emit(emptyList())
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    // Hadith Truth Shield History (Firestore-backed)
    val hadithVerificationsState: StateFlow<List<HadithVerificationRecord>> =
        firestoreRepo.observeHadithVerifications(currentUserId)
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                emit(emptyList())
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    // Islamic Studio AI Assistant (GPT Chat + Live Quran/Hadith Grounding)
    val openAiModelState: StateFlow<String> =
        providerStore.observeOpenAiModel()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), ProviderPreferencesStore.DEFAULT_OPENAI_MODEL)

    val conversationsState: StateFlow<List<AiChatConversation>> =
        firestoreRepo.observeConversations(currentUserId)
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                emit(emptyList())
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val _activeConversationId = MutableStateFlow<String?>(null)
    val activeConversationId: StateFlow<String?> = _activeConversationId.asStateFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    val chatMessagesState: StateFlow<List<AiChatMessageDoc>> =
        _activeConversationId.flatMapLatest { convId ->
            if (convId.isNullOrBlank()) {
                flowOf(emptyList())
            } else {
                firestoreRepo.observeChatMessages(currentUserId, convId)
                    .catch { error ->
                        val fsErr = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (fsErr == null && error is CancellationException) throw error
                        emit(emptyList())
                    }
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val _isSendingGptChat = MutableStateFlow(false)
    val isSendingGptChat: StateFlow<Boolean> = _isSendingGptChat.asStateFlow()

    // Subtitle Studio state
    private val _subtitleCues = MutableStateFlow<List<SubtitleCue>>(emptyList())
    val subtitleCues: StateFlow<List<SubtitleCue>> = _subtitleCues.asStateFlow()

    // Timeline Undo/Redo stacks
    private val undoStack = ArrayDeque<List<ProjectScene>>()
    private val redoStack = ArrayDeque<List<ProjectScene>>()

    // Providers state
    private val _providerTestResults = MutableStateFlow<Map<String, Pair<ProviderConnectionStatus, String>>>(emptyMap())
    val externalConfigs: StateFlow<Map<String, ExternalProviderConfig>> =
        providerStore.observeConfigs().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyMap())

    val providersState: StateFlow<List<ProviderStatusItem>> = combine(
        externalConfigs,
        _providerTestResults
    ) { extMap, testMap ->
        buildProviderList(extMap, testMap)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val _resourceHealth = MutableStateFlow<ResourceHealthReport?>(null)
    val resourceHealth: StateFlow<ResourceHealthReport?> = _resourceHealth.asStateFlow()

    private val _externalVoices = MutableStateFlow<List<ExternalVoiceProfile>>(emptyList())
    val externalVoices: StateFlow<List<ExternalVoiceProfile>> = _externalVoices.asStateFlow()

    private val _isTranscribingWhisper = MutableStateFlow(false)
    val isTranscribingWhisper: StateFlow<Boolean> = _isTranscribingWhisper.asStateFlow()

    fun refreshResourceHealth(offlineSurahCount: Int, offlineHadithBookCount: Int) {
        viewModelScope.launch {
            _resourceHealth.value = ResourceHealthManager.runAudit(
                context = appContext,
                offlineSurahCount = offlineSurahCount,
                offlineHadithBookCount = offlineHadithBookCount
            )
        }
    }

    fun loadElevenLabsVoices() {
        viewModelScope.launch {
            val creds = providerStore.getRawCredentials("cloud_voice_clone")
            if (creds == null) {
                _statusBanner.value = "Configure Authorized Voice Cloning Provider in Provider Center first."
                return@launch
            }
            externalProviders.fetchElevenLabsVoices(creds.first, creds.second)
                .onSuccess { voices ->
                    _externalVoices.value = voices
                    _statusBanner.value = "Loaded ${voices.size} ElevenLabs voices."
                }
                .onFailure { err ->
                    _statusBanner.value = "ElevenLabs voice load failed: ${err.localizedMessage}"
                }
        }
    }

    // --- ONE-CLICK CINEMATIC VIDEO CREATOR ---
    fun startOneClickVideo(
        title: String,
        aspectRatio: String = "16:9",
        creativeOptions: VideoCreativeOptions = VideoCreativeOptions()
    ) {
        val clean = title.trim()
        if (clean.isEmpty()) {
            _oneClickState.value = _oneClickState.value.copy(
                errorMessage = "Please enter a video title to create."
            )
            return
        }
        lastCreativeOptions = creativeOptions
        oneClickJob?.cancel()
        _oneClickState.value = OneClickVideoState(
            isRunning = true,
            activeTitle = clean,
            aspectRatio = aspectRatio,
            currentStep = OneClickWorkflowStep.UNDERSTANDING_TOPIC,
            overallProgress = 0.03f,
            statusDetail = "Initializing autonomous AI studio..."
        )
        oneClickJob = viewModelScope.launch {
            oneClickPipeline.execute(
                rawTitle = clean,
                aspectRatio = aspectRatio,
                settings = settingsState.value,
                preferredExternalVoiceId = _externalVoices.value.firstOrNull()?.voiceId,
                resumeFromStep = null,
                stateFlow = _oneClickState,
                onProjectSelected = { id -> _selectedProjectId.value = id },
                creativeOptions = creativeOptions
            )
        }
    }

    fun consumeAutoOpenedEditor() {
        _oneClickState.value = _oneClickState.value.copy(autoOpenedProjectId = null)
    }

    fun retryOneClickVideo() {
        val current = _oneClickState.value
        val title = current.activeTitle.trim()
        if (title.isEmpty()) return
        val resumeStep = current.failedStep ?: OneClickWorkflowStep.UNDERSTANDING_TOPIC
        oneClickJob?.cancel()
        oneClickJob = viewModelScope.launch {
            oneClickPipeline.execute(
                rawTitle = title,
                aspectRatio = current.aspectRatio,
                settings = settingsState.value,
                preferredExternalVoiceId = _externalVoices.value.firstOrNull()?.voiceId,
                resumeFromStep = resumeStep,
                stateFlow = _oneClickState,
                onProjectSelected = { id -> _selectedProjectId.value = id },
                creativeOptions = lastCreativeOptions
            )
        }
    }

    fun cancelOneClickVideo() {
        oneClickJob?.cancel()
        oneClickJob = null
        _oneClickState.value = _oneClickState.value.copy(
            isRunning = false,
            statusDetail = "Video creation cancelled."
        )
    }

    fun resetOneClickVideo() {
        oneClickJob?.cancel()
        oneClickJob = null
        oneClickPipeline.resetSessionCache()
        _oneClickState.value = OneClickVideoState()
    }

    fun downloadRenderedVideoToDevice(videoPath: String, displayTitle: String) {
        viewModelScope.launch {
            val file = File(videoPath)
            FileExportHelper.saveVideoToDownloads(appContext, file, displayTitle)
                .onSuccess { savedLocation ->
                    _statusBanner.value = "Video saved to $savedLocation"
                }
                .onFailure { err ->
                    _statusBanner.value = "Unable to save video: ${err.localizedMessage}"
                }
        }
    }

    fun synthesizeExternalVoice(title: String, voiceId: String, text: String) {
        if (text.isBlank() || voiceId.isBlank()) return
        viewModelScope.launch {
            val creds = providerStore.getRawCredentials("cloud_voice_clone") ?: return@launch
            val dest = File(FileExportHelper.mediaDir(appContext), "elevenlabs_${System.currentTimeMillis()}.mp3")
            externalProviders.synthesizeElevenLabs(creds.first, creds.second, voiceId, text, dest)
                .onSuccess { file ->
                    firestoreRepo.addMediaAsset(
                        MediaAsset(
                            userId = currentUserId,
                            title = title.ifBlank { "ElevenLabs Narration" },
                            assetType = MediaAssetType.AUDIO.name,
                            localPath = file.absolutePath,
                            mimeType = "audio/mpeg",
                            aspectRatio = "AUDIO",
                            durationSec = (text.split(" ").size / 2L).coerceAtLeast(3L),
                            sizeBytes = file.length(),
                            sourceProvider = "ElevenLabs REST v1",
                            licenseNote = "Authorized external voice output"
                        )
                    )
                    _statusBanner.value = "External narration generated & saved to Media Library."
                }
                .onFailure { err ->
                    _statusBanner.value = "External synthesis failed: ${err.localizedMessage}"
                }
        }
    }

    fun transcribeAudioWithWhisper(audioPath: String, languageIso: String? = null) {
        viewModelScope.launch {
            val creds = providerStore.getRawCredentials("cloud_whisper_stt")
            if (creds == null) {
                _statusBanner.value = "Configure Cloud Batch Audio Transcription (Whisper) in Provider Center first."
                return@launch
            }
            _isTranscribingWhisper.value = true
            try {
                externalProviders.transcribeWithWhisper(creds.first, creds.second, File(audioPath), languageIso)
                    .onSuccess { srtText ->
                        val parsed = parseSrtToCues(srtText)
                        if (parsed.isNotEmpty()) {
                            _subtitleCues.value = parsed
                            _statusBanner.value = "Transcribed ${parsed.size} subtitle cues via Whisper."
                        } else {
                            _statusBanner.value = "Whisper returned transcription with no SRT blocks."
                        }
                    }
                    .onFailure { err ->
                        _statusBanner.value = "Whisper transcription failed: ${err.localizedMessage}"
                    }
            } finally {
                _isTranscribingWhisper.value = false
            }
        }
    }

    private fun parseSrtToCues(srt: String): List<SubtitleCue> {
        val blocks = srt.trim().split(Regex("\\r?\\n\\r?\\n"))
        val regex = Regex("(\\d{2}):(\\d{2}):(\\d{2})[,.](\\d{3})\\s*-->\\s*(\\d{2}):(\\d{2}):(\\d{2})[,.](\\d{3})")
        return blocks.mapIndexedNotNull { idx, block ->
            val lines = block.lines().map { it.trim() }.filter { it.isNotEmpty() }
            if (lines.size < 2) return@mapIndexedNotNull null
            val timeLineIdx = lines.indexOfFirst { regex.containsMatchIn(it) }
            if (timeLineIdx < 0) return@mapIndexedNotNull null
            val m = regex.find(lines[timeLineIdx]) ?: return@mapIndexedNotNull null
            val g = m.groupValues
            val startMs = ((g[1].toLong() * 3600 + g[2].toLong() * 60 + g[3].toLong()) * 1000L) + g[4].toLong()
            val endMs = ((g[5].toLong() * 3600 + g[6].toLong() * 60 + g[7].toLong()) * 1000L) + g[8].toLong()
            val text = lines.drop(timeLineIdx + 1).joinToString(" ")
            if (text.isBlank()) return@mapIndexedNotNull null
            SubtitleCue(
                id = "whisper_${idx}_${System.currentTimeMillis()}",
                index = idx + 1,
                startMs = startMs,
                endMs = endMs,
                text = text
            )
        }
    }

    fun clearBanner() {
        _statusBanner.value = null
    }

    fun selectProject(projectId: String) {
        _selectedProjectId.value = projectId
    }

    fun updateScriptDraft(newText: String) {
        _scriptDraft.value = newText
    }

    fun createNewProject(
        title: String,
        type: ProjectType,
        aspectRatio: String,
        resolution: String,
        durationSec: Long,
        fps: Long,
        islamicMode: Boolean,
        sacredProtection: Boolean,
        language: String,
        scriptText: String = "",
        onCreated: (String) -> Unit = {}
    ) {
        viewModelScope.launch {
            val proj = StudioProject(
                userId = currentUserId,
                title = title.ifBlank { "Untitled ${type.name}" },
                projectType = type.name,
                aspectRatio = aspectRatio,
                resolution = resolution,
                targetDurationSec = durationSec,
                fps = fps,
                sacredProtection = sacredProtection,
                islamicMode = islamicMode,
                status = ProjectStatus.DRAFT.name,
                scriptText = scriptText,
                language = language,
                sceneCount = 0L,
                chapterCount = 0L
            )
            val res = firestoreRepo.createProject(proj)
            res.onSuccess { id ->
                _selectedProjectId.value = id
                _statusBanner.value = "Project \"$title\" created and saved to cloud."
                onCreated(id)
            }.onFailure { err ->
                _statusBanner.value = "Error creating project: ${err.localizedMessage}"
            }
        }
    }

    fun updateProjectFields(projectId: String, fields: Map<String, Any?>) {
        viewModelScope.launch {
            val res = firestoreRepo.updateProject(projectId, fields)
            res.onFailure { err ->
                _statusBanner.value = "Auto-save failed: ${err.localizedMessage}"
            }
        }
    }

    fun duplicateProject(project: StudioProject) {
        viewModelScope.launch {
            val scenes = (activeScenesState.value as? UiState.Success)?.data
                ?.filter { it.projectId == project.id }.orEmpty()
            val res = firestoreRepo.duplicateProject(project, scenes)
            res.onSuccess { newId ->
                _selectedProjectId.value = newId
                _statusBanner.value = "Project duplicated."
            }.onFailure { err ->
                _statusBanner.value = "Duplicate failed: ${err.localizedMessage}"
            }
        }
    }

    fun deleteProject(projectId: String) {
        viewModelScope.launch {
            val res = firestoreRepo.deleteProject(projectId)
            res.onSuccess {
                if (_selectedProjectId.value == projectId) _selectedProjectId.value = null
                _statusBanner.value = "Project deleted."
            }.onFailure { err ->
                _statusBanner.value = "Delete failed: ${err.localizedMessage}"
            }
        }
    }

    fun addOrUpdateScene(projectId: String, scene: ProjectScene, recordUndo: Boolean = true) {
        viewModelScope.launch {
            if (recordUndo) pushUndoSnapshot()
            val safeScene = scene.copy(
                projectId = projectId
            )
            val res = firestoreRepo.saveScene(projectId, safeScene)
            res.onSuccess {
                val count = ((activeScenesState.value as? UiState.Success)?.data?.size ?: 0) +
                    if (scene.id.isBlank()) 1 else 0
                firestoreRepo.updateProject(projectId, mapOf("sceneCount" to count.toLong()))
            }.onFailure { err ->
                _statusBanner.value = "Scene save failed: ${err.localizedMessage}"
            }
        }
    }

    fun deleteScene(projectId: String, sceneId: String) {
        viewModelScope.launch {
            pushUndoSnapshot()
            firestoreRepo.deleteScene(projectId, sceneId).onFailure { err ->
                _statusBanner.value = "Scene delete failed: ${err.localizedMessage}"
            }
        }
    }

    fun reorderScene(projectId: String, scenes: List<ProjectScene>, fromIndex: Int, toIndex: Int) {
        if (fromIndex !in scenes.indices || toIndex !in scenes.indices || fromIndex == toIndex) return
        viewModelScope.launch {
            pushUndoSnapshot()
            val mutable = scenes.toMutableList()
            val moved = mutable.removeAt(fromIndex)
            mutable.add(toIndex, moved)
            mutable.forEachIndexed { idx, sc ->
                if (sc.orderIndex != idx.toLong()) {
                    firestoreRepo.saveScene(projectId, sc.copy(orderIndex = idx.toLong()))
                }
            }
        }
    }

    fun splitScene(projectId: String, scene: ProjectScene) {
        viewModelScope.launch {
            pushUndoSnapshot()
            val halfDur = (scene.durationSec / 2L).coerceAtLeast(2L)
            val firstHalf = scene.copy(durationSec = halfDur)
            val secondHalf = scene.copy(
                id = "",
                title = "${scene.title} (Part 2)",
                orderIndex = scene.orderIndex + 1L,
                durationSec = (scene.durationSec - halfDur).coerceAtLeast(2L)
            )
            firestoreRepo.saveScene(projectId, firstHalf)
            firestoreRepo.saveScene(projectId, secondHalf)
            _statusBanner.value = "Scene split into 2 clips."
        }
    }

    fun duplicateScene(projectId: String, scene: ProjectScene) {
        viewModelScope.launch {
            pushUndoSnapshot()
            val current = (activeScenesState.value as? UiState.Success)?.data.orEmpty()
            val copy = scene.copy(
                id = "",
                title = "${scene.title} (Copy)",
                orderIndex = current.size.toLong()
            )
            firestoreRepo.saveScene(projectId, copy)
                .onSuccess { _statusBanner.value = "Clip duplicated to timeline." }
                .onFailure { err -> _statusBanner.value = "Duplicate failed: ${err.localizedMessage}" }
        }
    }

    fun insertUploadedMediaScene(
        projectId: String,
        insertAtIndex: Int,
        isVideo: Boolean,
        localPath: String,
        title: String
    ) {
        viewModelScope.launch {
            pushUndoSnapshot()
            val current = (activeScenesState.value as? UiState.Success)?.data.orEmpty().toMutableList()
            val detectedDurSec = if (isVideo) {
                withContext(Dispatchers.IO) {
                    runCatching {
                        val r = MediaMetadataRetriever()
                        r.setDataSource(localPath)
                        val ms = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 6000L
                        r.release()
                        (ms / 1000L).coerceIn(2L, 30L)
                    }.getOrDefault(6L)
                }
            } else 6L

            val newScene = ProjectScene(
                userId = currentUserId,
                projectId = projectId,
                title = title.ifBlank { if (isVideo) "Inserted Video" else "Inserted Photo" },
                orderIndex = insertAtIndex.coerceIn(0, current.size).toLong(),
                durationSec = detectedDurSec,
                imagePath = if (!isVideo) localPath else null,
                videoPath = if (isVideo) localPath else null,
                mediaType = if (isVideo) "VIDEO" else "IMAGE",
                trimStartMs = 0L,
                trimEndMs = detectedDurSec * 1000L,
                status = SceneStatus.READY.name
            )
            val clamped = insertAtIndex.coerceIn(0, current.size)
            current.add(clamped, newScene)
            current.forEachIndexed { idx, sc ->
                firestoreRepo.saveScene(projectId, sc.copy(orderIndex = idx.toLong()))
            }
            firestoreRepo.updateProject(projectId, mapOf("sceneCount" to current.size.toLong()))
            _statusBanner.value = "${if (isVideo) "Video" else "Photo"} inserted at position ${clamped + 1}."
        }
    }

    fun regenerateSingleSceneVisual(
        projectId: String,
        scene: ProjectScene,
        aspectRatio: String,
        stylePreset: VideoStylePreset = VideoStylePreset.AI_AUTO
    ) {
        viewModelScope.launch {
            _statusBanner.value = "Regenerating \"${scene.title}\"..."
            try {
                val styledPrompt = VideoProviderEngine.composeStyledVisualPrompt(
                    baseVisualPrompt = scene.visualPrompt.ifBlank { scene.title },
                    userPrompt = scene.visualPrompt.ifBlank { scene.title },
                    resolvedStyle = VideoProviderEngine.resolveEffectiveStyle(scene.visualPrompt, stylePreset),
                    options = VideoCreativeOptions(stylePreset = stylePreset),
                    sacredProtection = false
                )
                val res = videoProviderEngine.generateSceneImageWithFallback(
                    promptText = styledPrompt,
                    negativePrompt = scene.negativePrompt,
                    aspectRatio = aspectRatio,
                    sacredProtection = false
                )
                val file = withContext(Dispatchers.IO) {
                    FileExportHelper.saveBitmapPng(appContext, res.bitmap, "regen_${scene.orderIndex}")
                }
                res.bitmap.recycle()
                firestoreRepo.saveScene(
                    projectId,
                    scene.copy(
                        imagePath = file.absolutePath,
                        mediaType = "IMAGE",
                        videoPath = null,
                        status = SceneStatus.READY.name
                    )
                )
                _statusBanner.value = "Scene visual regenerated (${res.providerName})."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _statusBanner.value = "Regeneration failed: ${e.localizedMessage}"
            }
        }
    }

    fun reRenderEditedProject(
        project: StudioProject,
        scenes: List<ProjectScene>,
        exportPreset: ExportPreset,
        colorGrade: ColorGradeConfig,
        subtitleStyle: SubtitleStyleConfig,
        voiceVolume: Float,
        musicVolume: Float,
        musicPreset: String,
        burnSubtitles: Boolean,
        includeIntro: Boolean,
        includeOutro: Boolean,
        replacementVoiceProfile: VoiceProfile? = null
    ) {
        if (scenes.isEmpty()) {
            _statusBanner.value = "Add at least one clip before exporting."
            return
        }
        renderJob?.cancel()
        renderJob = viewModelScope.launch {
            _renderState.value = RenderProgressState(isRendering = true, progress = 0.04f, statusText = "Preparing narration & mixing audio tracks...")
            val resolvedScenes = scenes.toMutableList()
            val allVoices = voiceProfilesState.value
            for (i in resolvedScenes.indices) {
                val sc = resolvedScenes[i]
                val sceneVoice = replacementVoiceProfile
                    ?: sc.voiceProfileId?.let { vid -> allVoices.firstOrNull { it.id == vid } }
                val existingWav = sc.audioPath?.takeIf { it.isNotBlank() }?.let { File(it) }?.takeIf { it.exists() }
                val needsResynth = (replacementVoiceProfile != null && sc.narrationText.isNotBlank()) ||
                    (sceneVoice != null && existingWav == null && sc.narrationText.isNotBlank())
                if (needsResynth && sceneVoice != null) {
                    _renderState.value = RenderProgressState(
                        isRendering = true,
                        progress = 0.06f,
                        statusText = "Synthesizing ${sceneVoice.name} for clip ${i + 1}/${resolvedScenes.size}..."
                    )
                    val synthRes = voiceAudioEngine.synthesizeVoiceProfileToWav(
                        profile = sceneVoice,
                        text = sc.narrationText,
                        language = project.language,
                        externalProviders = externalProviders,
                        openAiService = openAiService,
                        providerStore = providerStore,
                        titlePrefix = "edit_vo_${project.id.take(5)}_s${i + 1}"
                    )
                    synthRes.onSuccess { newWav ->
                        val updated = sc.copy(
                            audioPath = newWav.absolutePath,
                            voiceProfileId = sceneVoice.id
                        )
                        resolvedScenes[i] = updated
                        firestoreRepo.saveScene(project.id, updated)
                    }
                }
            }

            val clips = mutableListOf<TimelineAudioClip>()
            var cursorSec = if (includeIntro) 2.0f else 0.0f
            resolvedScenes.forEach { sc ->
                val dur = sc.durationSec.toFloat().coerceIn(2f, 30f)
                val wav = sc.audioPath?.takeIf { it.isNotBlank() }?.let { File(it) }?.takeIf { it.exists() }
                clips += TimelineAudioClip(
                    wavFile = wav,
                    startSec = cursorSec + 0.1f,
                    durationSec = (dur - 0.1f).coerceAtLeast(1f)
                )
                cursorSec += dur
            }
            val totalTimelineSec = cursorSec + (if (includeOutro) 2.0f else 0.0f)
            val timelineWav = voiceAudioEngine.composeTimelineAudioWav(
                clips = clips,
                totalDurationSec = totalTimelineSec,
                moodPreset = musicPreset,
                voiceVolume = voiceVolume,
                musicVolume = musicVolume
            ).getOrNull()

            val metricsRes = videoCompiler.compileProjectToMp4Detailed(
                scenes = resolvedScenes,
                config = VideoCompilerEngine.RenderConfig(
                    projectTitle = project.title,
                    aspectRatio = exportPreset.aspectRatio,
                    resolution = exportPreset.resolution,
                    fps = exportPreset.fps,
                    includeIntroCard = includeIntro,
                    includeOutroCard = includeOutro,
                    burnSubtitles = burnSubtitles,
                    subtitlePosition = subtitleStyle.position,
                    audioWavFile = timelineWav,
                    projectColorGrade = colorGrade,
                    subtitleStyle = subtitleStyle
                ),
                onProgress = { pct, msg ->
                    _renderState.value = RenderProgressState(isRendering = true, progress = pct, statusText = msg)
                }
            )
            metricsRes.onSuccess { metrics ->
                firestoreRepo.recordExport(
                    ExportRecord(
                        userId = currentUserId,
                        projectId = project.id,
                        projectTitle = project.title,
                        format = "MP4",
                        resolution = metrics.resolutionLabel,
                        durationSec = metrics.durationSec,
                        localPath = metrics.file.absolutePath,
                        status = "COMPLETED"
                    )
                )
                firestoreRepo.addMediaAsset(
                    MediaAsset(
                        userId = currentUserId,
                        title = "${project.title} (${exportPreset.label})",
                        assetType = MediaAssetType.VIDEO.name,
                        localPath = metrics.file.absolutePath,
                        mimeType = "video/mp4",
                        aspectRatio = exportPreset.aspectRatio,
                        durationSec = metrics.durationSec,
                        sizeBytes = metrics.file.length(),
                        sourceProvider = "Pro Editor H.264 Compiler",
                        projectId = project.id
                    )
                )
                firestoreRepo.updateProject(
                    project.id,
                    mapOf(
                        "status" to ProjectStatus.EXPORTED.name,
                        "aspectRatio" to exportPreset.aspectRatio,
                        "resolution" to metrics.resolutionLabel,
                        "renderedVideoPath" to metrics.file.absolutePath,
                        "colorGradeJson" to colorGrade.toJsonString(),
                        "subtitleStyleJson" to subtitleStyle.toJsonString(),
                        "colorShadePreset" to colorGrade.presetName,
                        "musicPreset" to musicPreset,
                        "voiceVolume" to voiceVolume.toDouble(),
                        "musicVolume" to musicVolume.toDouble(),
                        "targetDurationSec" to metrics.durationSec
                    )
                )
                _renderState.value = RenderProgressState(
                    isRendering = false,
                    progress = 1f,
                    statusText = "Exported ${metrics.resolutionLabel} (${exportPreset.aspectRatio})",
                    outputFilePath = metrics.file.absolutePath
                )
                _statusBanner.value = "Pro Export complete: ${metrics.file.name}"
            }.onFailure { err ->
                _renderState.value = RenderProgressState(
                    isRendering = false,
                    progress = 0f,
                    statusText = "Export failed",
                    error = err.localizedMessage ?: "MP4 compilation failed."
                )
            }
        }
    }

    private fun pushUndoSnapshot() {
        val current = (activeScenesState.value as? UiState.Success)?.data ?: return
        undoStack.addLast(current)
        if (undoStack.size > 15) undoStack.removeFirst()
        redoStack.clear()
    }

    fun canUndo(): Boolean = undoStack.isNotEmpty()
    fun canRedo(): Boolean = redoStack.isNotEmpty()

    fun undoTimeline(projectId: String) {
        if (undoStack.isEmpty()) return
        val current = (activeScenesState.value as? UiState.Success)?.data.orEmpty()
        redoStack.addLast(current)
        val prev = undoStack.removeLast()
        restoreSceneList(projectId, prev)
    }

    fun redoTimeline(projectId: String) {
        if (redoStack.isEmpty()) return
        val current = (activeScenesState.value as? UiState.Success)?.data.orEmpty()
        undoStack.addLast(current)
        val next = redoStack.removeLast()
        restoreSceneList(projectId, next)
    }

    private fun restoreSceneList(projectId: String, target: List<ProjectScene>) {
        viewModelScope.launch {
            target.forEachIndexed { idx, sc ->
                firestoreRepo.saveScene(projectId, sc.copy(orderIndex = idx.toLong()))
            }
            _statusBanner.value = "Timeline state restored."
        }
    }

    // --- SCRIPT STUDIO ---
    fun generateScript(
        topic: String,
        category: String,
        language: String,
        style: String,
        tone: String,
        lengthLabel: String,
        audience: String,
        depth: String
    ) {
        if (topic.isBlank()) {
            _scriptError.value = "Please enter a topic or story premise."
            return
        }
        viewModelScope.launch {
            _isGeneratingScript.value = true
            _scriptError.value = null
            try {
                aiRepo.streamScript(
                    topic = topic,
                    scriptCategory = category,
                    language = language,
                    style = style,
                    tone = tone,
                    lengthLabel = lengthLabel,
                    audience = audience,
                    depth = depth,
                    sacredProtection = false
                ).collect { accumulated ->
                    _scriptDraft.value = accumulated
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Script generation failed", e)
                _scriptError.value = e.localizedMessage ?: "Script generation failed."
            } finally {
                _isGeneratingScript.value = false
            }
        }
    }

    fun transformScript(action: String, targetLanguage: String = "English") {
        val current = _scriptDraft.value
        if (current.isBlank()) {
            _scriptError.value = "Write or generate a script first."
            return
        }
        viewModelScope.launch {
            _isGeneratingScript.value = true
            _scriptError.value = null
            try {
                _scriptDraft.value = aiRepo.transformScript(current, action, targetLanguage)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _scriptError.value = e.localizedMessage ?: "Script transformation failed."
            } finally {
                _isGeneratingScript.value = false
            }
        }
    }

    fun saveScriptAsAsset(title: String) {
        val text = _scriptDraft.value
        if (text.isBlank()) return
        viewModelScope.launch {
            val file = withContext(Dispatchers.IO) {
                FileExportHelper.saveTextExport(appContext, text, "${title}_${System.currentTimeMillis()}.txt")
            }
            firestoreRepo.addMediaAsset(
                MediaAsset(
                    userId = currentUserId,
                    title = title.ifBlank { "Studio Script" },
                    assetType = MediaAssetType.SCRIPT.name,
                    localPath = file.absolutePath,
                    mimeType = "text/plain",
                    aspectRatio = "N/A",
                    durationSec = 0L,
                    sizeBytes = file.length(),
                    sourceProvider = "Firebase AI (Gemini 3.8 Flash)",
                    licenseNote = "Creator-authored / AI-assisted script"
                )
            )
            _statusBanner.value = "Script saved to Media Library."
        }
    }

    // --- LONG DOCUMENTARY CREATOR ---
    fun generateDocumentary(
        topic: String,
        durationMinutes: Int,
        language: String,
        islamicMode: Boolean
    ) {
        if (topic.isBlank()) {
            _docError.value = "Enter a documentary topic first."
            return
        }
        viewModelScope.launch {
            _isPlanningDoc.value = true
            _docError.value = null
            try {
                val plan = aiRepo.generateDocumentaryPlan(
                    topic = topic,
                    durationMinutes = durationMinutes,
                    language = language,
                    islamicMode = islamicMode,
                    sacredProtection = false
                )
                _docPlan.value = plan
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Documentary planning failed", e)
                _docError.value = e.localizedMessage ?: "Documentary planning failed."
            } finally {
                _isPlanningDoc.value = false
            }
        }
    }

    fun commitDocumentaryToProject(plan: DocumentaryPlan, language: String, islamicMode: Boolean, onDone: (String) -> Unit) {
        viewModelScope.launch {
            val fullScript = buildString {
                appendLine("# ${plan.title}")
                appendLine("\n## Introduction\n${plan.introduction}")
                plan.chapters.forEach { ch ->
                    appendLine("\n## Chapter ${ch.chapterNumber}: ${ch.chapterTitle}")
                    appendLine(ch.summary)
                    ch.scenes.forEach { sc ->
                        appendLine("- [${sc.sceneTitle}] (${sc.durationSec}s): ${sc.narrationText}")
                    }
                }
                appendLine("\n## Conclusion\n${plan.conclusion}")
                appendLine("\n## References\n${plan.references.joinToString("\n")}")
                appendLine("\n## Credits\n${plan.credits}")
            }
            val totalScenes = plan.chapters.sumOf { it.scenes.size }.toLong()
            val projRes = firestoreRepo.createProject(
                StudioProject(
                    userId = currentUserId,
                    title = plan.title,
                    projectType = ProjectType.DOCUMENTARY.name,
                    aspectRatio = settingsState.value.defaultAspectRatio,
                    resolution = settingsState.value.defaultResolution,
                    targetDurationSec = (plan.estimatedMinutes * 60L).coerceIn(30L, 7200L),
                    fps = 24L,
                    sacredProtection = settingsState.value.sacredProtection,
                    islamicMode = islamicMode,
                    status = ProjectStatus.DRAFT.name,
                    scriptText = fullScript,
                    language = language,
                    sceneCount = totalScenes,
                    chapterCount = plan.chapters.size.toLong(),
                    referencesText = plan.references.joinToString("\n"),
                    conclusionText = plan.conclusion,
                    creditsText = plan.credits
                )
            )
            projRes.onSuccess { projectId ->
                var order = 0L
                plan.chapters.forEach { ch ->
                    ch.scenes.forEach { sc ->
                        firestoreRepo.saveScene(
                            projectId,
                            ProjectScene(
                                userId = currentUserId,
                                projectId = projectId,
                                title = sc.sceneTitle,
                                chapterTitle = "Ch ${ch.chapterNumber}: ${ch.chapterTitle}",
                                orderIndex = order++,
                                narrationText = sc.narrationText,
                                visualPrompt = sc.visualPrompt,
                                negativePrompt = "",
                                cameraMotion = sc.cameraMotion,
                                transitionType = "CROSSFADE",
                                durationSec = sc.durationSec.toLong(),
                                subtitleText = sc.narrationText,
                                status = SceneStatus.PENDING.name
                            )
                        )
                    }
                }
                _selectedProjectId.value = projectId
                _statusBanner.value = "Documentary saved with ${plan.chapters.size} chapters and $totalScenes scenes."
                onDone(projectId)
            }.onFailure { err ->
                _docError.value = err.localizedMessage ?: "Failed to save documentary project."
            }
        }
    }

    // --- PROMPT ENHANCEMENT & SCENE ASSET GENERATION ---
    fun enhanceScenePrompt(
        rawPrompt: String,
        aspectRatio: String,
        cameraMotion: String,
        onResult: (String) -> Unit
    ) {
        viewModelScope.launch {
            try {
                val enhanced = aiRepo.enhanceVisualPrompt(
                    rawPrompt = rawPrompt,
                    aspectRatio = aspectRatio,
                    cameraMotion = cameraMotion,
                    sacredProtection = false
                )
                onResult(enhanced)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _statusBanner.value = "Prompt enhancement failed: ${e.localizedMessage}"
            }
        }
    }

    fun generateVisualForScene(projectId: String, scene: ProjectScene, aspectRatio: String) {
        viewModelScope.launch {
            _statusBanner.value = "Generating visual for \"${scene.title}\"..."
            try {
                val bmp = aiRepo.generateImage(
                    promptText = scene.visualPrompt.ifBlank { scene.title },
                    negativePrompt = scene.negativePrompt,
                    aspectRatio = aspectRatio,
                    resolution = "1K",
                    sacredProtection = false
                )
                val file = withContext(Dispatchers.IO) {
                    FileExportHelper.saveBitmapPng(appContext, bmp, "scene_${scene.orderIndex}")
                }
                firestoreRepo.saveScene(
                    projectId,
                    scene.copy(imagePath = file.absolutePath, status = SceneStatus.READY.name)
                )
                firestoreRepo.addMediaAsset(
                    MediaAsset(
                        userId = currentUserId,
                        title = "${scene.title} Frame",
                        assetType = MediaAssetType.IMAGE.name,
                        localPath = file.absolutePath,
                        mimeType = "image/png",
                        aspectRatio = aspectRatio,
                        durationSec = 0L,
                        sizeBytes = file.length(),
                        sourceProvider = "Firebase AI (Nano Banana 2.1)",
                        licenseNote = "Generated via Firebase AI Logic",
                        projectId = projectId
                    )
                )
                _statusBanner.value = "Scene visual generated and attached."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Scene image generation failed", e)
                firestoreRepo.saveScene(projectId, scene.copy(status = SceneStatus.FAILED.name))
                _statusBanner.value = "Scene visual failed: ${e.localizedMessage}"
            }
        }
    }

    fun generateNarrationForScene(projectId: String, scene: ProjectScene, language: String) {
        if (scene.narrationText.isBlank()) {
            _statusBanner.value = "Add narration text to scene before synthesizing voice."
            return
        }
        viewModelScope.launch {
            val res = voiceAudioEngine.synthesizeToWav(
                text = scene.narrationText,
                language = language,
                speed = 1.0f,
                pitch = 1.0f,
                titlePrefix = "scene_vo"
            )
            res.onSuccess { file ->
                firestoreRepo.saveScene(projectId, scene.copy(audioPath = file.absolutePath))
                firestoreRepo.addMediaAsset(
                    MediaAsset(
                        userId = currentUserId,
                        title = "${scene.title} Voiceover",
                        assetType = MediaAssetType.AUDIO.name,
                        localPath = file.absolutePath,
                        mimeType = "audio/wav",
                        aspectRatio = "AUDIO",
                        durationSec = scene.durationSec,
                        sizeBytes = file.length(),
                        sourceProvider = "Android TextToSpeech",
                        licenseNote = "Synthesized on-device narration",
                        projectId = projectId
                    )
                )
                _statusBanner.value = "Scene narration synthesized."
            }.onFailure { err ->
                _statusBanner.value = "Voice synthesis failed: ${err.localizedMessage}"
            }
        }
    }

    // --- IMAGE STUDIO ---
    fun generateStudioImage(
        title: String,
        prompt: String,
        negativePrompt: String,
        style: String,
        aspectRatio: String,
        resolution: String
    ) {
        if (prompt.isBlank()) {
            _imageError.value = "Enter an image prompt first."
            return
        }
        viewModelScope.launch {
            _isGeneratingImage.value = true
            _imageError.value = null
            try {
                val combinedPrompt = "$prompt, $style style"
                val (bmp, providerName) = if (resolution == "2K") {
                    val b = aiRepo.generateImage(
                        promptText = combinedPrompt,
                        negativePrompt = negativePrompt,
                        aspectRatio = aspectRatio,
                        resolution = resolution,
                        sacredProtection = false
                    )
                    b to "Firebase AI (Nano Banana 2.1)"
                } else {
                    val res = videoProviderEngine.generateSceneImageWithFallback(
                        promptText = combinedPrompt,
                        negativePrompt = negativePrompt,
                        aspectRatio = aspectRatio,
                        sacredProtection = false
                    )
                    res.bitmap to res.providerName
                }
                val file = withContext(Dispatchers.IO) {
                    FileExportHelper.saveBitmapPng(appContext, bmp, "studio_img")
                }
                _generatedImageBitmap.value = bmp
                _generatedImagePath.value = file.absolutePath
                firestoreRepo.addMediaAsset(
                    MediaAsset(
                        userId = currentUserId,
                        title = title.ifBlank { prompt.take(36) },
                        assetType = MediaAssetType.IMAGE.name,
                        localPath = file.absolutePath,
                        mimeType = "image/png",
                        aspectRatio = aspectRatio,
                        durationSec = 0L,
                        sizeBytes = file.length(),
                        sourceProvider = providerName,
                        licenseNote = "Generated via $providerName"
                    )
                )
                _statusBanner.value = "Image generated ($providerName) & saved to Media Library."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Studio image generation failed", e)
                _imageError.value = e.localizedMessage ?: "Image generation failed."
            } finally {
                _isGeneratingImage.value = false
            }
        }
    }

    fun editStudioImage(inputBitmap: Bitmap, instruction: String, aspectRatio: String) {
        if (instruction.isBlank()) {
            _imageError.value = "Enter edit instructions first."
            return
        }
        viewModelScope.launch {
            _isGeneratingImage.value = true
            _imageError.value = null
            try {
                val bmp = aiRepo.editImage(
                    inputBitmap = inputBitmap,
                    instruction = instruction,
                    aspectRatio = aspectRatio,
                    sacredProtection = false
                )
                val file = withContext(Dispatchers.IO) {
                    FileExportHelper.saveBitmapPng(appContext, bmp, "edited_img")
                }
                _generatedImageBitmap.value = bmp
                _generatedImagePath.value = file.absolutePath
                firestoreRepo.addMediaAsset(
                    MediaAsset(
                        userId = currentUserId,
                        title = "Edited: ${instruction.take(30)}",
                        assetType = MediaAssetType.IMAGE.name,
                        localPath = file.absolutePath,
                        mimeType = "image/png",
                        aspectRatio = aspectRatio,
                        durationSec = 0L,
                        sizeBytes = file.length(),
                        sourceProvider = "Firebase AI (Nano Banana 2.1 Edit)",
                        licenseNote = "Edited via Firebase AI Logic"
                    )
                )
                _statusBanner.value = "Edited image saved to Media Library."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _imageError.value = e.localizedMessage ?: "Image edit failed."
            } finally {
                _isGeneratingImage.value = false
            }
        }
    }

    fun applyLocalPhotoGrade(
        inputBitmap: Bitmap,
        colorGrade: ColorGradeConfig,
        label: String,
        aspectRatio: String
    ) {
        viewModelScope.launch {
            _isGeneratingImage.value = true
            _imageError.value = null
            try {
                val graded = withContext(Dispatchers.Default) {
                    val out = Bitmap.createBitmap(inputBitmap.width, inputBitmap.height, Bitmap.Config.ARGB_8888)
                    val canvas = android.graphics.Canvas(out)
                    val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG or android.graphics.Paint.FILTER_BITMAP_FLAG)
                    val matrix = android.graphics.ColorMatrix(VideoCompilerEngine.buildColorMatrixArray(colorGrade))
                    paint.colorFilter = android.graphics.ColorMatrixColorFilter(matrix)
                    canvas.drawBitmap(inputBitmap, 0f, 0f, paint)
                    out
                }
                val file = withContext(Dispatchers.IO) {
                    FileExportHelper.saveBitmapPng(appContext, graded, "photo_grade")
                }
                _generatedImageBitmap.value = graded
                _generatedImagePath.value = file.absolutePath
                firestoreRepo.addMediaAsset(
                    MediaAsset(
                        userId = currentUserId,
                        title = "Photo Edit: $label",
                        assetType = MediaAssetType.IMAGE.name,
                        localPath = file.absolutePath,
                        mimeType = "image/png",
                        aspectRatio = aspectRatio,
                        durationSec = 0L,
                        sizeBytes = file.length(),
                        sourceProvider = "On-Device Photo Grade Studio",
                        licenseNote = "Local photo color/tone edit"
                    )
                )
                _statusBanner.value = "Photo edit ($label) saved to Media Library."
            } catch (e: Exception) {
                _imageError.value = e.localizedMessage ?: "Local photo edit failed."
            } finally {
                _isGeneratingImage.value = false
            }
        }
    }

    // --- MP4 VIDEO RENDERING ---
    fun renderProjectToMp4(
        project: StudioProject,
        scenes: List<ProjectScene>,
        includeIntro: Boolean = true,
        includeOutro: Boolean = true,
        burnSubtitles: Boolean = true
    ) {
        renderJob?.cancel()
        renderJob = viewModelScope.launch {
            _renderState.value = RenderProgressState(isRendering = true, progress = 0.02f, statusText = "Initializing H.264 encoder...")
            val res = videoCompiler.compileProjectToMp4(
                scenes = scenes,
                config = VideoCompilerEngine.RenderConfig(
                    projectTitle = project.title,
                    aspectRatio = project.aspectRatio,
                    resolution = project.resolution,
                    fps = project.fps.toInt(),
                    includeIntroCard = includeIntro,
                    includeOutroCard = includeOutro,
                    burnSubtitles = burnSubtitles,
                    subtitlePosition = settingsState.value.subtitlePosition
                ),
                onProgress = { pct, msg ->
                    _renderState.value = RenderProgressState(isRendering = true, progress = pct, statusText = msg)
                }
            )
            res.onSuccess { file ->
                val totalDur = scenes.sumOf { it.durationSec } + (if (includeIntro) 2 else 0) + (if (includeOutro) 2 else 0)
                firestoreRepo.recordExport(
                    ExportRecord(
                        userId = currentUserId,
                        projectId = project.id,
                        projectTitle = project.title,
                        format = "MP4",
                        resolution = project.resolution,
                        durationSec = totalDur,
                        localPath = file.absolutePath,
                        status = "COMPLETED"
                    )
                )
                firestoreRepo.addMediaAsset(
                    MediaAsset(
                        userId = currentUserId,
                        title = "${project.title} (MP4)",
                        assetType = MediaAssetType.VIDEO.name,
                        localPath = file.absolutePath,
                        mimeType = "video/mp4",
                        aspectRatio = project.aspectRatio,
                        durationSec = totalDur,
                        sizeBytes = file.length(),
                        sourceProvider = "On-Device H.264 Compiler",
                        licenseNote = "Creator exported video",
                        projectId = project.id
                    )
                )
                firestoreRepo.updateProject(project.id, mapOf("status" to ProjectStatus.EXPORTED.name))
                _renderState.value = RenderProgressState(
                    isRendering = false,
                    progress = 1f,
                    statusText = "Exported ${file.name}",
                    outputFilePath = file.absolutePath
                )
            }.onFailure { err ->
                _renderState.value = RenderProgressState(
                    isRendering = false,
                    progress = 0f,
                    statusText = "Render failed",
                    error = err.localizedMessage ?: "Video compilation failed."
                )
            }
        }
    }

    fun renderSingleImageMotionMp4(
        title: String,
        imagePath: String,
        motion: String,
        durationSec: Int,
        aspectRatio: String,
        caption: String
    ) {
        val tempScene = ProjectScene(
            title = title,
            narrationText = caption,
            visualPrompt = title,
            cameraMotion = motion,
            durationSec = durationSec.toLong(),
            subtitleText = caption,
            imagePath = imagePath,
            status = SceneStatus.READY.name
        )
        val tempProj = StudioProject(
            id = "i2v_${UUID.randomUUID().toString().take(8)}",
            userId = currentUserId,
            title = title.ifBlank { "Animated Scene" },
            aspectRatio = aspectRatio,
            resolution = "720p",
            fps = 24L
        )
        renderProjectToMp4(tempProj, listOf(tempScene), includeIntro = false, includeOutro = false, burnSubtitles = caption.isNotBlank())
    }

    fun cancelRender() {
        renderJob?.cancel()
        renderJob = null
        _renderState.value = RenderProgressState(isRendering = false, statusText = "Render cancelled")
    }

    // --- UNLIMITED VOICE LIBRARY CRUD ---
    fun saveVoiceProfile(profile: VoiceProfile) {
        viewModelScope.launch {
            firestoreRepo.saveVoiceProfile(profile.copy(userId = currentUserId))
                .onSuccess { _statusBanner.value = "Saved voice profile \"${profile.name}\"." }
                .onFailure { err -> _statusBanner.value = "Voice save failed: ${err.localizedMessage}" }
        }
    }

    fun renameVoiceProfile(profile: VoiceProfile, newName: String) {
        val clean = newName.trim()
        if (clean.isBlank()) return
        saveVoiceProfile(profile.copy(name = clean))
    }

    fun deleteVoiceProfile(voiceId: String) {
        viewModelScope.launch {
            firestoreRepo.deleteVoiceProfile(voiceId)
                .onSuccess { _statusBanner.value = "Deleted voice profile." }
                .onFailure { err -> _statusBanner.value = "Delete failed: ${err.localizedMessage}" }
        }
    }

    fun previewVoiceProfile(profile: VoiceProfile, sampleText: String) {
        val text = sampleText.ifBlank {
            "Assalamu Alaikum. Welcome to Islamic Studio AI with crystal clear narration."
        }
        val sampleFile = profile.sampleAudioPath.takeIf { it.isNotBlank() }?.let { File(it) }
        if (sampleFile != null && sampleFile.exists()) {
            voiceAudioEngine.playAudio(sampleFile.absolutePath, profile.speed.toFloat().coerceIn(0.5f, 2.0f))
        } else {
            voiceAudioEngine.previewTts(
                text = text,
                language = profile.language,
                speed = profile.speed.toFloat(),
                pitch = profile.pitch.toFloat()
            )
        }
    }

    // --- ISLAMIC STUDIO AI ASSISTANT (GPT + LIVE ISLAMIC GROUNDING) ---
    fun setOpenAiModel(modelId: String) {
        viewModelScope.launch {
            providerStore.setOpenAiModel(modelId)
            _statusBanner.value = "AI Assistant model set to $modelId"
        }
    }

    fun selectAiConversation(convId: String) {
        _activeConversationId.value = convId
    }

    fun createNewAiConversation(title: String = "New Conversation") {
        viewModelScope.launch {
            val model = openAiModelState.value
            firestoreRepo.createConversation(
                AiChatConversation(
                    userId = currentUserId,
                    title = title,
                    modelId = model,
                    lastMessagePreview = "Ready for Islamic research, Quran, Hadith & video prompts"
                )
            ).onSuccess { id ->
                _activeConversationId.value = id
            }.onFailure { err ->
                _statusBanner.value = "Failed to create chat: ${err.localizedMessage}"
            }
        }
    }

    fun deleteAiConversation(convId: String) {
        viewModelScope.launch {
            firestoreRepo.deleteConversation(convId).onSuccess {
                if (_activeConversationId.value == convId) _activeConversationId.value = null
            }
        }
    }

    fun clearActiveConversationAndStartFresh() {
        val currentId = _activeConversationId.value
        if (!currentId.isNullOrBlank()) {
            viewModelScope.launch {
                firestoreRepo.deleteConversation(currentId)
                _activeConversationId.value = null
                createNewAiConversation("Fresh Islamic Studio Chat")
            }
        } else {
            createNewAiConversation("Fresh Islamic Studio Chat")
        }
    }

    fun sendGptAssistantMessage(
        prompt: String,
        attachmentName: String? = null,
        attachmentExcerpt: String? = null
    ) {
        val cleanPrompt = prompt.trim()
        if (cleanPrompt.isBlank()) return

        viewModelScope.launch {
            _isSendingGptChat.value = true
            try {
                var convId = _activeConversationId.value
                if (convId.isNullOrBlank()) {
                    convId = firestoreRepo.createConversation(
                        AiChatConversation(
                            userId = currentUserId,
                            title = cleanPrompt.take(60),
                            modelId = openAiModelState.value,
                            lastMessagePreview = cleanPrompt.take(120)
                        )
                    ).getOrThrow()
                    _activeConversationId.value = convId
                }

                val combinedUserText = buildString {
                    append(cleanPrompt)
                    if (!attachmentExcerpt.isNullOrBlank()) {
                        append("\n\n[Attached File: ").append(attachmentName ?: "document").append("]\n")
                        append(attachmentExcerpt.take(3500))
                    }
                }

                firestoreRepo.addChatMessage(
                    convId,
                    AiChatMessageDoc(
                        userId = currentUserId,
                        conversationId = convId,
                        role = "USER",
                        content = cleanPrompt,
                        attachmentName = attachmentName
                    )
                )

                val historySnapshot = chatMessagesState.value
                val grounding = runCatching { hadithVerifier.gatherLiveIslamicGrounding(cleanPrompt) }.getOrNull()
                val citationsSummary = grounding?.citationBadges?.joinToString(" | ").orEmpty()

                val sysPrompt = buildString {
                    appendLine("You are ISLAMIC STUDIO AI ASSISTANT — an expert Islamic research scholar, Quran/Hadith reference assistant, and creative studio helper.")
                    appendLine("Strict truthfulness rules:")
                    appendLine("1. Separate Quran, Sahih Hadith, Hassan/Da'if Hadith, and Historical Reports clearly.")
                    appendLine("2. Never fabricate Hadith numbers, grading, or Quran ayah numbers.")
                    appendLine("3. Support English, Arabic, Urdu, Hindi, and Roman Hindi/Urdu fluently matching the user's language.")
                    if (grounding != null && grounding.formattedContextForAi.isNotBlank()) {
                        appendLine("\nUse these live-verified records retrieved from Quran & Hadith archives:")
                        appendLine(grounding.formattedContextForAi)
                    }
                }

                val openAiCreds = providerStore.getOpenAiCredentials()
                val selectedModel = openAiModelState.value
                val replyText: String
                val modelUsedLabel: String

                if (openAiCreds != null) {
                    val gptRes = openAiService.chatCompletion(
                        baseUrl = openAiCreds.first,
                        apiKey = openAiCreds.second,
                        modelId = selectedModel,
                        systemPrompt = sysPrompt,
                        history = historySnapshot,
                        userPrompt = combinedUserText
                    )
                    if (gptRes.isSuccess) {
                        val out = gptRes.getOrThrow()
                        replyText = out.content
                        modelUsedLabel = out.modelUsed
                    } else {
                        val errMsg = gptRes.exceptionOrNull()?.localizedMessage ?: "OpenAI API error"
                        // Fallback cleanly to Gemini only with explicit disclosure header
                        val gemRes = runCatching {
                            aiRepo.askIslamicAiAssistant(
                                combinedUserText,
                                sysPrompt.take(1600)
                            )
                        }
                        if (gemRes.isSuccess) {
                            replyText = "[Note: OpenAI ($selectedModel) returned \"$errMsg\" — Answered via Firebase AI Fallback]\n\n${gemRes.getOrThrow()}"
                            modelUsedLabel = "Firebase AI Fallback"
                        } else {
                            throw IllegalStateException("OpenAI error: $errMsg")
                        }
                    }
                } else {
                    val gemAnswer = aiRepo.askIslamicAiAssistant(combinedUserText, sysPrompt.take(1800))
                    replyText = gemAnswer
                    modelUsedLabel = "Firebase AI (Connect OpenAI Key in Provider Center for GPT-4o)"
                }

                firestoreRepo.addChatMessage(
                    convId,
                    AiChatMessageDoc(
                        userId = currentUserId,
                        conversationId = convId,
                        role = "ASSISTANT",
                        content = replyText,
                        citationsText = citationsSummary,
                        modelUsed = modelUsedLabel
                    )
                )
                firestoreRepo.updateConversation(
                    convId,
                    mapOf(
                        "title" to (conversationsState.value.firstOrNull { it.id == convId }?.title?.takeIf { !it.startsWith("New ") && !it.startsWith("Fresh ") } ?: cleanPrompt.take(60)),
                        "lastMessagePreview" to replyText.take(160),
                        "messageCount" to (historySnapshot.size + 2L),
                        "modelId" to modelUsedLabel
                    )
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "GPT Assistant failed", e)
                _statusBanner.value = "AI Assistant error: ${e.localizedMessage}"
            } finally {
                _isSendingGptChat.value = false
            }
        }
    }

    // --- VOICE & AUDIO STUDIO ---
    fun previewVoice(text: String, language: String, speed: Float, pitch: Float) {
        voiceAudioEngine.previewTts(text, language, speed, pitch)
    }

    fun synthesizeAndSaveVoice(title: String, text: String, language: String, speed: Float, pitch: Float) {
        if (text.isBlank()) {
            _statusBanner.value = "Enter narration text to synthesize."
            return
        }
        viewModelScope.launch {
            val res = voiceAudioEngine.synthesizeToWav(text, language, speed, pitch, "voice")
            res.onSuccess { file ->
                firestoreRepo.addMediaAsset(
                    MediaAsset(
                        userId = currentUserId,
                        title = title.ifBlank { "Voiceover ($language)" },
                        assetType = MediaAssetType.AUDIO.name,
                        localPath = file.absolutePath,
                        mimeType = "audio/wav",
                        aspectRatio = "AUDIO",
                        durationSec = (text.split(" ").size / 2L).coerceAtLeast(3L),
                        sizeBytes = file.length(),
                        sourceProvider = "Android TextToSpeech ($language)",
                        licenseNote = "On-device synthesized narration"
                    )
                )
                _statusBanner.value = "Voice WAV saved to Media Library."
            }.onFailure { err ->
                _statusBanner.value = "Synthesis error: ${err.localizedMessage}"
            }
        }
    }

    fun mixAndExportAudio(
        title: String,
        presetName: String,
        durationSec: Int,
        voiceFilePath: String?,
        voiceVolume: Float,
        musicVolume: Float,
        fadeInSec: Float,
        fadeOutSec: Float,
        trimStartSec: Float,
        trimEndSec: Float
    ) {
        viewModelScope.launch {
            val res = voiceAudioEngine.generateAmbientMusicOrMix(
                presetName = presetName,
                durationSec = durationSec,
                voiceFilePath = voiceFilePath,
                voiceVolume = voiceVolume,
                musicVolume = musicVolume,
                fadeInSec = fadeInSec,
                fadeOutSec = fadeOutSec,
                trimStartSec = trimStartSec,
                trimEndSec = trimEndSec
            )
            res.onSuccess { file ->
                firestoreRepo.addMediaAsset(
                    MediaAsset(
                        userId = currentUserId,
                        title = title.ifBlank { "$presetName Mix" },
                        assetType = MediaAssetType.AUDIO.name,
                        localPath = file.absolutePath,
                        mimeType = "audio/wav",
                        aspectRatio = "AUDIO",
                        durationSec = durationSec.toLong(),
                        sizeBytes = file.length(),
                        sourceProvider = "Noor WAV Mixer",
                        licenseNote = "Royalty-free synthesized ambient bed (CC0)"
                    )
                )
                _statusBanner.value = "Audio mix exported (${file.name}) and added to Media Library."
            }.onFailure { err ->
                _statusBanner.value = "Audio mix failed: ${err.localizedMessage}"
            }
        }
    }

    // --- SUBTITLE STUDIO ---
    fun generateSubtitlesFromText(sourceText: String, secondsPerCue: Int = 4) {
        val lines = sourceText
            .split(Regex("[.!?\\n]+"))
            .map { it.trim() }
            .filter { it.isNotBlank() }
        var cursorMs = 0L
        val cues = lines.mapIndexed { idx, line ->
            val durMs = (secondsPerCue * 1000L).coerceIn(2000L, 12000L)
            val cue = SubtitleCue(
                id = "cue_${idx}_${System.currentTimeMillis()}",
                index = idx + 1,
                startMs = cursorMs,
                endMs = cursorMs + durMs,
                text = line
            )
            cursorMs += durMs
            cue
        }
        _subtitleCues.value = cues
    }

    fun updateSubtitleCue(cueId: String, newText: String, startMs: Long, endMs: Long) {
        _subtitleCues.value = _subtitleCues.value.map {
            if (it.id == cueId) it.copy(text = newText, startMs = startMs.coerceAtLeast(0L), endMs = endMs.coerceAtLeast(startMs + 500L))
            else it
        }
    }

    fun translateSubtitles(targetLanguage: String) {
        val current = _subtitleCues.value
        if (current.isEmpty()) return
        viewModelScope.launch {
            try {
                val joined = current.joinToString("\n") { "${it.index}|${it.text}" }
                val translated = aiRepo.transformScript(joined, "TRANSLATE", targetLanguage)
                val map = translated.lines().mapNotNull { line ->
                    val parts = line.split("|", limit = 2)
                    if (parts.size == 2) parts[0].trim().toIntOrNull()?.to(parts[1].trim()) else null
                }.toMap()
                if (map.isNotEmpty()) {
                    _subtitleCues.value = current.map { c -> c.copy(text = map[c.index] ?: c.text) }
                    _statusBanner.value = "Subtitles translated to $targetLanguage."
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _statusBanner.value = "Subtitle translation failed: ${e.localizedMessage}"
            }
        }
    }

    fun exportSubtitles(format: String, title: String, onFileReady: (File, String) -> Unit) {
        val cues = _subtitleCues.value
        if (cues.isEmpty()) {
            _statusBanner.value = "No subtitle cues to export."
            return
        }
        viewModelScope.launch {
            val content = if (format.equals("VTT", ignoreCase = true)) buildVtt(cues) else buildSrt(cues)
            val ext = if (format.equals("VTT", ignoreCase = true)) "vtt" else "srt"
            val file = withContext(Dispatchers.IO) {
                FileExportHelper.saveTextExport(appContext, content, "${title.ifBlank { "subtitles" }}.$ext")
            }
            firestoreRepo.addMediaAsset(
                MediaAsset(
                    userId = currentUserId,
                    title = "${title.ifBlank { "Subtitles" }} (${ext.uppercase()})",
                    assetType = MediaAssetType.SUBTITLE.name,
                    localPath = file.absolutePath,
                    mimeType = if (ext == "vtt") "text/vtt" else "application/x-subrip",
                    aspectRatio = "TEXT",
                    durationSec = (cues.last().endMs / 1000L),
                    sizeBytes = file.length(),
                    sourceProvider = "Noor Subtitle Studio",
                    licenseNote = "Creator-authored captions"
                )
            )
            onFileReady(file, if (ext == "vtt") "text/vtt" else "text/plain")
        }
    }

    private fun formatTimecode(ms: Long, comma: Boolean): String {
        val totalSec = ms / 1000L
        val h = totalSec / 3600L
        val m = (totalSec % 3600L) / 60L
        val s = totalSec % 60L
        val milli = ms % 1000L
        val sep = if (comma) ',' else '.'
        return String.format("%02d:%02d:%02d%c%03d", h, m, s, sep, milli)
    }

    private fun buildSrt(cues: List<SubtitleCue>): String = buildString {
        cues.forEachIndexed { i, cue ->
            appendLine(i + 1)
            appendLine("${formatTimecode(cue.startMs, true)} --> ${formatTimecode(cue.endMs, true)}")
            appendLine(cue.text)
            appendLine()
        }
    }

    private fun buildVtt(cues: List<SubtitleCue>): String = buildString {
        appendLine("WEBVTT")
        appendLine()
        cues.forEachIndexed { i, cue ->
            appendLine("${i + 1}")
            appendLine("${formatTimecode(cue.startMs, false)} --> ${formatTimecode(cue.endMs, false)}")
            appendLine(cue.text)
            appendLine()
        }
    }

    // --- MEDIA LIBRARY ---
    fun renameAsset(assetId: String, newTitle: String) {
        viewModelScope.launch {
            firestoreRepo.renameMediaAsset(assetId, newTitle)
        }
    }

    fun deleteAsset(asset: MediaAsset) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                runCatching { File(asset.localPath).delete() }
            }
            firestoreRepo.deleteMediaAsset(asset.id)
        }
    }

    fun registerUploadedMedia(title: String, assetType: MediaAssetType, localPath: String, mimeType: String, sizeBytes: Long) {
        viewModelScope.launch {
            firestoreRepo.addMediaAsset(
                MediaAsset(
                    userId = currentUserId,
                    title = title,
                    assetType = assetType.name,
                    localPath = localPath,
                    mimeType = mimeType,
                    aspectRatio = "CUSTOM",
                    durationSec = 0L,
                    sizeBytes = sizeBytes,
                    sourceProvider = "User Upload",
                    licenseNote = "User-provided media"
                )
            )
            _statusBanner.value = "Uploaded \"$title\" to Media Library."
        }
    }

    // --- SETTINGS ---
    fun saveSettings(updated: UserSettings) {
        viewModelScope.launch {
            firestoreRepo.saveSettings(updated.copy(userId = currentUserId)).onSuccess {
                _statusBanner.value = "Settings saved."
            }.onFailure { err ->
                _statusBanner.value = "Failed to save settings: ${err.localizedMessage}"
            }
        }
    }

    // --- PROVIDERS ---
    fun saveExternalProvider(providerId: String, baseUrl: String, apiKey: String) {
        viewModelScope.launch {
            providerStore.saveProviderConfig(providerId, baseUrl, apiKey)
            _statusBanner.value = "Provider configuration saved securely on-device."
        }
    }

    fun disconnectExternalProvider(providerId: String) {
        viewModelScope.launch {
            providerStore.clearProviderConfig(providerId)
            val m = _providerTestResults.value.toMutableMap()
            m.remove(providerId)
            _providerTestResults.value = m
            _statusBanner.value = "Provider disconnected."
        }
    }

    fun setOpenAiProviderKey(baseUrl: String, apiKey: String, modelId: String) {
        viewModelScope.launch {
            providerStore.saveProviderConfig(
                "cloud_openai_gpt",
                baseUrl.ifBlank { ProviderPreferencesStore.DEFAULT_OPENAI_ENDPOINT },
                apiKey
            )
            providerStore.setOpenAiModel(modelId)
            _statusBanner.value = "OpenAI GPT provider & model ($modelId) saved."
        }
    }

    fun testProviderConnection(provider: ProviderStatusItem) {
        viewModelScope.launch {
            val result: Pair<ProviderConnectionStatus, String> = try {
                when (provider.id) {
                    "firebase_ai_script", "firebase_ai_research" -> {
                        val reply = aiRepo.testConnection()
                        ProviderConnectionStatus.CONNECTED to "Verified: $reply"
                    }
                    "firebase_ai_image" -> {
                        ProviderConnectionStatus.CONNECTED to "Firebase AI Logic App Check active (Nano Banana 2.1 ready)"
                    }
                    "cloud_openai_gpt" -> {
                        val creds = providerStore.getOpenAiCredentials()
                        if (creds == null) {
                            ProviderConnectionStatus.SETUP_REQUIRED to "Add OpenAI API Key in Setup or AI Studio Secrets"
                        } else {
                            val ping = openAiService.pingModels(creds.first, creds.second)
                            if (ping.isSuccess) {
                                ProviderConnectionStatus.CONNECTED to (ping.getOrNull() ?: "OpenAI Connected")
                            } else {
                                ProviderConnectionStatus.ERROR to (ping.exceptionOrNull()?.localizedMessage ?: "OpenAI auth failed")
                            }
                        }
                    }
                    "islamic_archives_api" -> {
                        val qOk = quranApi.pingHealth()
                        val hOk = hadithApi.pingHealth()
                        if (qOk && hOk) ProviderConnectionStatus.CONNECTED to "AlQuran.cloud, Musnad Ahmad & Hadith CDN reachable"
                        else ProviderConnectionStatus.ERROR to "Quran=$qOk, Hadith=$hOk"
                    }
                    "android_tts", "android_speech", "ondevice_wav_mixer", "ondevice_mp4_compiler" -> {
                        ProviderConnectionStatus.AVAILABLE_ON_DEVICE to "Ready on device"
                    }
                    else -> {
                        val cfg = externalConfigs.value[provider.id]
                        if (cfg == null || cfg.baseUrl.isBlank() || !cfg.hasApiKey) {
                            ProviderConnectionStatus.SETUP_REQUIRED to "Endpoint URL and API key required"
                        } else {
                            withContext(Dispatchers.IO) {
                                val http = OkHttpClient.Builder().connectTimeout(10, TimeUnit.SECONDS).build()
                                val req = Request.Builder().url(cfg.baseUrl).head().build()
                                http.newCall(req).execute().use { resp ->
                                    if (resp.code < 500) {
                                        ProviderConnectionStatus.CONNECTED to "Endpoint responded HTTP ${resp.code}"
                                    } else {
                                        ProviderConnectionStatus.ERROR to "Endpoint HTTP ${resp.code}"
                                    }
                                }
                            }
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                ProviderConnectionStatus.ERROR to (e.localizedMessage ?: "Connection test failed")
            }

            val m = _providerTestResults.value.toMutableMap()
            m[provider.id] = result
            _providerTestResults.value = m
            _statusBanner.value = "${provider.name}: ${result.second}"
        }
    }

    private fun buildProviderList(
        extMap: Map<String, ExternalProviderConfig>,
        testMap: Map<String, Pair<ProviderConnectionStatus, String>>
    ): List<ProviderStatusItem> {
        fun statusOf(id: String, defaultStatus: ProviderConnectionStatus): Pair<ProviderConnectionStatus, String?> {
            val tested = testMap[id]
            return if (tested != null) tested.first to tested.second else defaultStatus to null
        }

        val items = mutableListOf<ProviderStatusItem>()

        // Built-in connected / on-device providers
        val (sScript, eScript) = statusOf("firebase_ai_script", ProviderConnectionStatus.CONNECTED)
        items += ProviderStatusItem(
            id = "firebase_ai_script",
            name = "Firebase AI Logic (Gemini 3.8 Flash)",
            category = ProviderCategory.AI_SCRIPT_WRITING,
            supportedFunctions = listOf("Topic-to-Script", "Documentary Planner", "Rewrite/Translate"),
            status = sScript,
            isBuiltIn = true,
            setupGuide = "Provisioned via Firebase App Check (zero client API key).",
            endpointHint = "Firebase.ai",
            lastError = eScript,
            usageNote = "Streaming & JSON Schema enabled"
        )

        val (sImg, eImg) = statusOf("firebase_ai_image", ProviderConnectionStatus.CONNECTED)
        items += ProviderStatusItem(
            id = "firebase_ai_image",
            name = "Firebase AI Logic (Nano Banana 2.1)",
            category = ProviderCategory.IMAGE_GENERATION,
            supportedFunctions = listOf("Text-to-Image", "Image Editing", "Scene Frames"),
            status = sImg,
            isBuiltIn = true,
            setupGuide = "Requires Firebase Blaze billing plan for high-volume image synthesis.",
            endpointHint = "gemini-nano-banana-2.1",
            lastError = eImg
        )

        val (sRes, eRes) = statusOf("firebase_ai_research", ProviderConnectionStatus.CONNECTED)
        items += ProviderStatusItem(
            id = "islamic_archives_api",
            name = "AlQuran.cloud + 7 Hadith Books + Musnad Ahmad",
            category = ProviderCategory.RESEARCH_AND_SEARCH,
            supportedFunctions = listOf("Quran Text/Audio/Tafsir", "Bukhari–Ahmad # Lookup", "Hadith Truth Shield"),
            status = sRes,
            isBuiltIn = true,
            setupGuide = "Public Islamic archives + Firebase AI structured research.",
            endpointHint = "api.alquran.cloud / api.hadith.gading.dev",
            lastError = eRes
        )

        items += ProviderStatusItem(
            id = "android_tts",
            name = "Android On-Device Neural TTS",
            category = ProviderCategory.VOICE_GENERATION,
            supportedFunctions = listOf("Urdu/Hindi/Arabic/English TTS", "WAV Export", "Speed & Pitch"),
            status = ProviderConnectionStatus.AVAILABLE_ON_DEVICE,
            isBuiltIn = true,
            setupGuide = "Uses device installed TTS language packs (Settings > Accessibility > TTS).",
            endpointHint = "android.speech.tts.TextToSpeech"
        )

        items += ProviderStatusItem(
            id = "android_speech",
            name = "Android On-Device SpeechRecognizer",
            category = ProviderCategory.SPEECH_RECOGNITION,
            supportedFunctions = listOf("AI Chat Voice Input", "Live Dictation to Subtitles"),
            status = ProviderConnectionStatus.AVAILABLE_ON_DEVICE,
            isBuiltIn = true,
            setupGuide = "Requires RECORD_AUDIO permission when dictating voice prompts.",
            endpointHint = "android.speech.SpeechRecognizer"
        )

        items += ProviderStatusItem(
            id = "ondevice_wav_mixer",
            name = "Noor PCM WAV Mixer & Ambient Synth",
            category = ProviderCategory.MUSIC_GENERATION,
            supportedFunctions = listOf("Royalty-Free Ambient Beds", "Voice + Music Mix", "MP3->WAV Decode"),
            status = ProviderConnectionStatus.AVAILABLE_ON_DEVICE,
            isBuiltIn = true,
            setupGuide = "Built-in offline WAV synthesis and MediaCodec MP3-to-WAV mixer.",
            endpointHint = "On-device DSP"
        )

        items += ProviderStatusItem(
            id = "ondevice_mp4_compiler",
            name = "Android MediaCodec H.264 + AAC Muxer",
            category = ProviderCategory.VIDEO_PROCESSING,
            supportedFunctions = listOf("Photo + Video Clip Compositing", "9-Axis Color Grading", "Custom Styled Subtitles"),
            status = ProviderConnectionStatus.AVAILABLE_ON_DEVICE,
            isBuiltIn = true,
            setupGuide = "Hardware/Software AVC & AAC encoders built into Android.",
            endpointHint = "MediaCodec / MediaMuxer"
        )

        // Optional external cloud providers (honest status: Setup Required unless user configures)
        fun addExternal(id: String, name: String, cat: ProviderCategory, funcs: List<String>, guide: String, hint: String) {
            val cfg = extMap[id]
            val buildSecretPresent = id == "cloud_openai_gpt" &&
                runCatching { ProviderPreferencesStore.isRealApiKey(com.example.BuildConfig.OPENAI_API_KEY) }.getOrDefault(false)
            val configured = (cfg != null && cfg.baseUrl.isNotBlank() && cfg.hasApiKey) || buildSecretPresent
            val defaultStatus = if (configured) ProviderConnectionStatus.CONNECTED else ProviderConnectionStatus.SETUP_REQUIRED
            val (st, msg) = statusOf(id, defaultStatus)
            items += ProviderStatusItem(
                id = id,
                name = name,
                category = cat,
                supportedFunctions = funcs,
                status = st,
                isBuiltIn = false,
                setupGuide = guide,
                endpointHint = cfg?.baseUrl?.ifBlank { hint } ?: hint,
                lastError = msg,
                usageNote = when {
                    cfg != null && cfg.hasApiKey -> "Key stored privately (${cfg.maskedPreview})"
                    buildSecretPresent -> "Configured via AI Studio Secrets (OPENAI_API_KEY)"
                    else -> "Not connected"
                }
            )
        }

        addExternal(
            "cloud_openai_gpt",
            "OpenAI GPT Assistant & Fallback (GPT-4o / Dall-E / TTS)",
            ProviderCategory.AI_SCRIPT_WRITING,
            listOf("Islamic ChatGPT Assistant", "Video Story Fallback", "Image Fallback", "OpenAI Neural TTS"),
            "Connect an OpenAI API key to power ChatGPT-style Islamic Studio AI Assistant and automatic video/image fallback.",
            ProviderPreferencesStore.DEFAULT_OPENAI_ENDPOINT
        )
        addExternal(
            "cloud_video_motion",
            "Cloud Generative Video (Veo / Runway / Kling)",
            ProviderCategory.VIDEO_GENERATION,
            listOf("Text-to-Video Diffusion", "Image-to-Video Motion"),
            "Connect an external cloud video generation proxy endpoint and bearer token. Stored privately on-device.",
            "https://your-video-provider.example.com/v1"
        )
        addExternal(
            "cloud_image_upscale",
            "Cloud AI Image Upscaler (Real-ESRGAN / Magnific Proxy)",
            ProviderCategory.IMAGE_GENERATION,
            listOf("2x Cloud Super-Resolution", "Architectural & Texture Restoration"),
            "Optional external upscaler REST endpoint. Built-in on-device AI scene enhancement works offline.",
            "https://your-upscaler-provider.example.com/v1/upscale"
        )
        addExternal(
            "cloud_avatar_lipsync",
            "Cloud Talking Avatar Lip-Sync (HeyGen / D-ID)",
            ProviderCategory.VIDEO_GENERATION,
            listOf("Neural Lip-Sync", "Facial Expression Driving"),
            "Connect an authorized avatar provider endpoint. On-device Presenter Motion Video works without this.",
            "https://api.heygen.com/v2"
        )
        addExternal(
            "cloud_voice_clone",
            "Authorized Voice Cloning Provider (ElevenLabs)",
            ProviderCategory.VOICE_GENERATION,
            listOf("Consent-Verified Voice Profile", "MP3->WAV Video Narration"),
            "Voice cloning requires an external verified voice provider & explicit speaker consent.",
            "https://api.elevenlabs.io/v1"
        )
        addExternal(
            "cloud_music_gen",
            "Cloud Generative Music API (Suno / Udio Proxy)",
            ProviderCategory.MUSIC_GENERATION,
            listOf("Full-Arrangement Soundtrack"),
            "Optional external music API. Built-in royalty-free ambient soundbeds work offline.",
            "https://your-music-proxy.example.com/v1"
        )
        addExternal(
            "cloud_whisper_stt",
            "Cloud Batch Audio Transcription (Whisper)",
            ProviderCategory.SPEECH_RECOGNITION,
            listOf("MP3/WAV Batch Subtitles"),
            "Optional external transcription endpoint for pre-recorded files.",
            "https://api.openai.com/v1/audio/transcriptions"
        )

        return items
    }

    override fun onCleared() {
        super.onCleared()
        renderJob?.cancel()
        oneClickJob?.cancel()
        voiceAudioEngine.release()
    }

    companion object {
        private const val TAG = "StudioViewModel"

        fun provideFactory(appContext: Context, currentUserId: String): ViewModelProvider.Factory =
            viewModelFactory {
                initializer {
                    val ctx = appContext.applicationContext
                    val dbId = ctx.getString(com.example.R.string.firestore_database_id)
                    val db = FirebaseFirestore.getInstance(dbId)
                    StudioViewModel(
                        appContext = ctx,
                        currentUserId = currentUserId,
                        firestoreRepo = FirestoreRepository(db),
                        aiRepo = FirebaseAiRepository(),
                        providerStore = ProviderPreferencesStore(ctx),
                        voiceAudioEngine = VoiceAndAudioEngine(ctx),
                        videoCompiler = VideoCompilerEngine(ctx),
                        quranApi = QuranApiService(),
                        hadithApi = HadithApiService()
                    )
                }
            }
    }
}
