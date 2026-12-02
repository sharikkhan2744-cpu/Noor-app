package com.example.ui.screens

import android.net.Uri
import android.provider.OpenableColumns
import android.widget.VideoView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.rememberAsyncImagePainter
import com.example.core.FileExportHelper
import com.example.data.model.ColorGradeConfig
import com.example.data.model.ColorShadePreset
import com.example.data.model.ExportPreset
import com.example.data.model.ProjectScene
import com.example.data.model.ProjectType
import com.example.data.model.StudioProject
import com.example.data.model.SubtitleStyleConfig
import com.example.data.model.VideoStylePreset
import com.example.data.model.VoiceProfile
import com.example.media.VideoCompilerEngine
import com.example.ui.components.ChipOptionSelector
import com.example.ui.components.RenderProgressCard
import com.example.ui.components.StatusPill
import com.example.ui.components.StudioEmptyState
import com.example.ui.components.StudioSectionCard
import com.example.ui.viewmodel.RenderProgressState
import com.example.ui.viewmodel.StudioViewModel
import com.example.ui.viewmodel.UiState
import kotlinx.coroutines.delay
import java.io.File
import java.io.FileOutputStream

private val EDITOR_TABS = listOf("Clips & Tracks", "Color Grade", "Audio Mixer", "Subtitles", "Export")
private val MUSIC_PRESETS = listOf(
    "Desert Wind Drone",
    "Tranquil Maqam Pad",
    "Dawn Horizon Ambient",
    "Warm Meditation Drone",
    "Silent"
)

@Composable
fun VideoEditorScreen(
    studioVm: StudioViewModel,
    onNavigateToVideoStudio: () -> Unit
) {
    val context = LocalContext.current
    val projectsState by studioVm.projectsState.collectAsStateWithLifecycle()
    val selectedId by studioVm.selectedProjectId.collectAsStateWithLifecycle()
    val scenesState by studioVm.activeScenesState.collectAsStateWithLifecycle()
    val renderState by studioVm.renderState.collectAsStateWithLifecycle()
    val settings by studioVm.settingsState.collectAsStateWithLifecycle()
    val voiceProfiles by studioVm.voiceProfilesState.collectAsStateWithLifecycle()

    val projects = (projectsState as? UiState.Success)?.data.orEmpty()
    val activeProject = projects.firstOrNull { it.id == selectedId } ?: projects.firstOrNull()
    val scenes = (scenesState as? UiState.Success)?.data.orEmpty()

    LaunchedEffect(activeProject?.id) {
        if (activeProject != null && selectedId != activeProject.id) {
            studioVm.selectProject(activeProject.id)
        }
    }

    VideoEditorScreenContent(
        projects = projects,
        activeProject = activeProject,
        scenes = scenes,
        renderState = renderState,
        voiceProfiles = voiceProfiles,
        canUndo = studioVm.canUndo(),
        canRedo = studioVm.canRedo(),
        onSelectProject = { studioVm.selectProject(it) },
        onCreateQuickTimeline = {
            studioVm.createNewProject(
                title = "Timeline Project",
                type = ProjectType.TIMELINE,
                aspectRatio = settings.defaultAspectRatio,
                resolution = settings.defaultResolution,
                durationSec = 60L,
                fps = 30L,
                islamicMode = false,
                sacredProtection = settings.sacredProtection,
                language = settings.language
            )
        },
        onUndo = { activeProject?.let { studioVm.undoTimeline(it.id) } },
        onRedo = { activeProject?.let { studioVm.redoTimeline(it.id) } },
        onAddBlankClip = {
            activeProject?.let { proj ->
                studioVm.addOrUpdateScene(
                    proj.id,
                    ProjectScene(
                        projectId = proj.id,
                        title = "Scene ${scenes.size + 1}",
                        orderIndex = scenes.size.toLong(),
                        visualPrompt = "Golden hour desert architecture wide shot",
                        durationSec = 5L
                    )
                )
            }
        },
        onInsertUploadedMedia = { insertIdx, isVideo, localPath, title ->
            activeProject?.let { proj ->
                studioVm.insertUploadedMediaScene(proj.id, insertIdx, isVideo, localPath, title)
            }
        },
        onSaveScene = { sc -> activeProject?.let { studioVm.addOrUpdateScene(it.id, sc) } },
        onReorderScene = { fromIdx, toIdx ->
            activeProject?.let { studioVm.reorderScene(it.id, scenes, fromIdx, toIdx) }
        },
        onDuplicateScene = { sc -> activeProject?.let { studioVm.duplicateScene(it.id, sc) } },
        onSplitScene = { sc -> activeProject?.let { studioVm.splitScene(it.id, sc) } },
        onRegenerateScene = { sc ->
            activeProject?.let { proj ->
                val style = VideoStylePreset.entries.firstOrNull {
                    it.name.equals(proj.stylePreset, ignoreCase = true) ||
                        it.label.equals(proj.stylePreset, ignoreCase = true)
                } ?: VideoStylePreset.AI_AUTO
                studioVm.regenerateSingleSceneVisual(proj.id, sc, proj.aspectRatio, style)
            }
        },
        onDeleteScene = { sceneId -> activeProject?.let { studioVm.deleteScene(it.id, sceneId) } },
        onReRenderExport = { proj, sceneList, preset, grade, subStyle, vVol, mVol, musicPreset, burnSubs, intro, outro ->
            studioVm.reRenderEditedProject(
                project = proj,
                scenes = sceneList,
                exportPreset = preset,
                colorGrade = grade,
                subtitleStyle = subStyle,
                voiceVolume = vVol,
                musicVolume = mVol,
                musicPreset = musicPreset,
                burnSubtitles = burnSubs,
                includeIntro = intro,
                includeOutro = outro
            )
        },
        onReRenderWithVoice = { proj, sceneList, preset, grade, subStyle, vVol, mVol, musicPreset, burnSubs, intro, outro, voice ->
            studioVm.reRenderEditedProject(
                project = proj,
                scenes = sceneList,
                exportPreset = preset,
                colorGrade = grade,
                subtitleStyle = subStyle,
                voiceVolume = vVol,
                musicVolume = mVol,
                musicPreset = musicPreset,
                burnSubtitles = burnSubs,
                includeIntro = intro,
                includeOutro = outro,
                replacementVoiceProfile = voice
            )
        },
        onCancelRender = { studioVm.cancelRender() },
        onSaveCopyToDownloads = { path, title -> studioVm.downloadRenderedVideoToDevice(path, title) },
        onShareFile = { path ->
            FileExportHelper.shareFile(context, File(path), "video/mp4", "Share Pro Export MP4")
        },
        onNavigateToVideoStudio = onNavigateToVideoStudio
    )
}

@Composable
fun VideoEditorScreenContent(
    projects: List<StudioProject>,
    activeProject: StudioProject?,
    scenes: List<ProjectScene>,
    renderState: RenderProgressState,
    voiceProfiles: List<VoiceProfile>,
    canUndo: Boolean,
    canRedo: Boolean,
    onSelectProject: (String) -> Unit,
    onCreateQuickTimeline: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onAddBlankClip: () -> Unit,
    onInsertUploadedMedia: (insertAtIndex: Int, isVideo: Boolean, localPath: String, title: String) -> Unit,
    onSaveScene: (ProjectScene) -> Unit,
    onReorderScene: (Int, Int) -> Unit,
    onDuplicateScene: (ProjectScene) -> Unit,
    onSplitScene: (ProjectScene) -> Unit,
    onRegenerateScene: (ProjectScene) -> Unit,
    onDeleteScene: (String) -> Unit,
    onReRenderExport: (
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
        includeOutro: Boolean
    ) -> Unit,
    onCancelRender: () -> Unit,
    onSaveCopyToDownloads: (String, String) -> Unit,
    onShareFile: (String) -> Unit,
    onNavigateToVideoStudio: () -> Unit,
    onReRenderWithVoice: ((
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
        replacementVoice: VoiceProfile?
    ) -> Unit)? = null
) {
    val context = LocalContext.current

    var selectedTabIndex by remember { mutableIntStateOf(0) }
    var editingScene by remember { mutableStateOf<ProjectScene?>(null) }
    var selectedPreviewClipIndex by remember(activeProject?.id) { mutableIntStateOf(0) }
    var insertPositionMode by remember { mutableStateOf("END") } // START, AFTER_SELECTED, END
    var showFullscreenPlayer by remember { mutableStateOf(false) }

    // Persistent Editor Controls synced with Active Project
    var colorGrade by remember(activeProject?.id, activeProject?.colorGradeJson) {
        mutableStateOf(ColorGradeConfig.fromJson(activeProject?.colorGradeJson))
    }
    var subtitleStyle by remember(activeProject?.id, activeProject?.subtitleStyleJson) {
        mutableStateOf(SubtitleStyleConfig.fromJson(activeProject?.subtitleStyleJson))
    }
    var musicPreset by remember(activeProject?.id, activeProject?.musicPreset) {
        mutableStateOf(activeProject?.musicPreset?.takeIf { it.isNotBlank() } ?: "Desert Wind Drone")
    }
    var voiceVolume by remember(activeProject?.id, activeProject?.voiceVolume) {
        mutableFloatStateOf((activeProject?.voiceVolume ?: 1.0).toFloat())
    }
    var musicVolume by remember(activeProject?.id, activeProject?.musicVolume) {
        mutableFloatStateOf((activeProject?.musicVolume ?: 0.25).toFloat())
    }
    var selectedExportPreset by remember(activeProject?.id) {
        mutableStateOf(
            when (activeProject?.aspectRatio) {
                "9:16" -> ExportPreset.YOUTUBE_SHORTS
                "1:1" -> ExportPreset.SQUARE_1080
                else -> ExportPreset.YOUTUBE_1080P
            }
        )
    }
    var includeIntro by remember { mutableStateOf(true) }
    var includeOutro by remember { mutableStateOf(true) }
    var burnSubtitles by remember { mutableStateOf(true) }
    var replacementVoice by remember(activeProject?.id) { mutableStateOf<VoiceProfile?>(null) }

    val mediaPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null && activeProject != null) {
            val mime = context.contentResolver.getType(uri).orEmpty()
            val isVideo = mime.startsWith("video/")
            var displayName = if (isVideo) "inserted_clip.mp4" else "inserted_photo.jpg"
            context.contentResolver.query(uri, null, null, null, null)?.use { c ->
                val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0 && c.moveToFirst()) displayName = c.getString(idx)
            }
            val dest = File(FileExportHelper.mediaDir(context), "ed_${System.currentTimeMillis()}_$displayName")
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(dest).use { out -> input.copyTo(out) }
            }
            val targetIdx = when (insertPositionMode) {
                "START" -> 0
                "AFTER_SELECTED" -> (selectedPreviewClipIndex + 1).coerceIn(0, scenes.size)
                else -> scenes.size
            }
            onInsertUploadedMedia(targetIdx, isVideo, dest.absolutePath, displayName.substringBeforeLast('.'))
        }
    }

    val renderedMp4Path = (renderState.outputFilePath ?: activeProject?.renderedVideoPath)
        ?.takeIf { it.isNotBlank() && File(it).exists() }

    val liveColorMatrix = remember(colorGrade) {
        ColorMatrix(VideoCompilerEngine.buildColorMatrixArray(colorGrade))
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 980.dp)
            .testTag("pro_video_editor_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Project Header & Toolbar
        item {
            StudioSectionCard(
                title = "Pro Video Editing Studio",
                subtitle = if (activeProject != null) "${activeProject.title} • ${scenes.size} clips • Grade: ${colorGrade.presetName}"
                else "Select a generated video or create a quick timeline"
            ) {
                if (projects.isEmpty()) {
                    StudioEmptyState(
                        icon = Icons.Default.MovieCreation,
                        title = "No Timeline Project",
                        message = "Create a video in AI Video Studio or start a quick timeline below.",
                        actionLabel = "Create Quick Timeline",
                        onAction = onCreateQuickTimeline
                    )
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        projects.forEach { proj ->
                            FilterChip(
                                selected = activeProject?.id == proj.id,
                                onClick = { onSelectProject(proj.id) },
                                label = { Text(proj.title.take(24)) }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = onUndo,
                            enabled = canUndo,
                            modifier = Modifier.testTag("timeline_undo_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo")
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Undo")
                        }
                        OutlinedButton(
                            onClick = onRedo,
                            enabled = canRedo,
                            modifier = Modifier.testTag("timeline_redo_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = "Redo")
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Redo")
                        }
                        Button(
                            onClick = {
                                mediaPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                                )
                            },
                            modifier = Modifier.testTag("editor_insert_media_button")
                        ) {
                            Icon(Icons.Default.AddPhotoAlternate, contentDescription = null)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Insert Photo / Video")
                        }
                        OutlinedButton(
                            onClick = onAddBlankClip,
                            modifier = Modifier.testTag("add_timeline_clip_button")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Blank Clip")
                        }
                    }

                    if (scenes.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Insert Media At:", style = MaterialTheme.typography.labelMedium)
                            listOf(
                                "START" to "Start",
                                "AFTER_SELECTED" to "After Clip #${selectedPreviewClipIndex.coerceIn(0, scenes.lastIndex) + 1}",
                                "END" to "End"
                            ).forEach { (key, label) ->
                                FilterChip(
                                    selected = insertPositionMode == key,
                                    onClick = { insertPositionMode = key },
                                    label = { Text(label) }
                                )
                            }
                        }
                    }
                }
            }
        }

        // 2. Live Graded Preview + Rendered MP4 Player
        if (activeProject != null && scenes.isNotEmpty()) {
            val previewClip = scenes.getOrNull(selectedPreviewClipIndex.coerceIn(0, scenes.lastIndex))
            item {
                StudioSectionCard(
                    title = "Live Preview Stage",
                    subtitle = previewClip?.let { "Selected Clip #${scenes.indexOf(it) + 1}: ${it.title} (${it.durationSec}s)" }.orEmpty(),
                    headerAction = {
                        if (renderedMp4Path != null) {
                            IconButton(
                                onClick = { showFullscreenPlayer = true },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(Icons.Default.Fullscreen, contentDescription = "Fullscreen Video Preview")
                            }
                        }
                    }
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        // Graded live frame preview of selected scene (image or video clip)
                        val imgPath = previewClip?.imagePath?.takeIf { File(it).exists() }
                        val clipVideoPath = previewClip?.videoPath?.takeIf { File(it).exists() }
                        if (imgPath != null) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(210.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainerLowest),
                                contentAlignment = Alignment.Center
                            ) {
                                Image(
                                    painter = rememberAsyncImagePainter(File(imgPath)),
                                    contentDescription = "Live Color-Graded Clip Preview",
                                    colorFilter = ColorFilter.colorMatrix(liveColorMatrix),
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                                if (!previewClip.textOverlay.isNullOrBlank()) {
                                    Surface(
                                        color = Color.Black.copy(alpha = 0.6f),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier
                                            .align(Alignment.TopCenter)
                                            .padding(10.dp)
                                    ) {
                                        Text(
                                            text = previewClip.textOverlay!!,
                                            color = Color.White,
                                            style = MaterialTheme.typography.labelLarge,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                                val sub = previewClip.subtitleText.ifBlank { previewClip.narrationText }
                                if (burnSubtitles && sub.isNotBlank()) {
                                    Surface(
                                        color = Color(subtitleStyle.bgColorArgb),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier
                                            .align(
                                                when (subtitleStyle.position) {
                                                    "TOP" -> Alignment.TopCenter
                                                    "CENTER" -> Alignment.Center
                                                    else -> Alignment.BottomCenter
                                                }
                                            )
                                            .padding(10.dp)
                                    ) {
                                        Text(
                                            text = sub.take(90),
                                            color = Color(subtitleStyle.textColorArgb),
                                            style = MaterialTheme.typography.bodySmall,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                        )
                                    }
                                }
                            }
                        } else if (clipVideoPath != null && clipVideoPath != renderedMp4Path) {
                            androidx.compose.runtime.key(clipVideoPath) {
                                EditorVideoPlayer(videoFile = File(clipVideoPath))
                            }
                        }

                        // Built-in MP4 playback strip when a rendered MP4 exists
                        if (renderedMp4Path != null) {
                            androidx.compose.runtime.key(renderedMp4Path) {
                                EditorVideoPlayer(videoFile = File(renderedMp4Path))
                            }
                        }
                    }
                }
            }

            // 3. Pro Editor Workspace Tabs
            item {
                TabRow(selectedTabIndex = selectedTabIndex) {
                    EDITOR_TABS.forEachIndexed { idx, label ->
                        Tab(
                            selected = selectedTabIndex == idx,
                            onClick = { selectedTabIndex = idx },
                            text = { Text(label, maxLines = 1) },
                            modifier = Modifier.testTag("editor_tab_$idx")
                        )
                    }
                }
            }

            when (selectedTabIndex) {
                0 -> {
                    // Tab 0: 7-Track Multi-Track Strip + Full Clip Controls
                    item {
                        StudioSectionCard(
                            title = "7-Track Studio Timeline",
                            subtitle = "Total: ${scenes.sumOf { it.durationSec }}s • ${scenes.size} clips • Audio: $musicPreset"
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("1. VIDEO / PHOTO CLIPS", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    scenes.forEachIndexed { idx, sc ->
                                        val isSelected = idx == selectedPreviewClipIndex
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = if (isSelected) MaterialTheme.colorScheme.primaryContainer
                                            else MaterialTheme.colorScheme.surfaceContainerHigh,
                                            border = BorderStroke(
                                                width = if (isSelected) 2.dp else 1.dp,
                                                color = MaterialTheme.colorScheme.primary
                                            ),
                                            onClick = { selectedPreviewClipIndex = idx }
                                        ) {
                                            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                                                Text("${idx + 1}. ${sc.title.take(16)}", style = MaterialTheme.typography.labelLarge)
                                                Text("${sc.mediaType ?: "IMAGE"} • ${sc.durationSec}s", style = MaterialTheme.typography.labelSmall)
                                            }
                                        }
                                    }
                                }

                                Text("2. OVERLAY & 3. SUBTITLES", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.tertiary)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    scenes.forEachIndexed { idx, sc ->
                                        StatusPill(
                                            text = "#${idx + 1}: ${sc.textOverlay?.take(12) ?: sc.subtitleText.take(18).ifBlank { "No text" }}",
                                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                            contentColor = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }

                                Text("4. VOICE WAV & 5. MUSIC ($musicPreset)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    StatusPill(
                                        text = "Voice Vol ${(voiceVolume * 100).toInt()}%",
                                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                    StatusPill(
                                        text = "Music ${(musicVolume * 100).toInt()}%",
                                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                    StatusPill(
                                        text = "6. LUT: ${colorGrade.presetName}",
                                        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                                    )
                                    StatusPill(
                                        text = "7. Transitions: Auto",
                                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                            }
                        }
                    }

                    itemsIndexed(scenes, key = { _, s -> s.id }) { idx, scene ->
                        val isEditing = editingScene?.id == scene.id
                        val draft = if (isEditing) editingScene!! else scene
                        StudioSectionCard(
                            title = "Clip ${idx + 1}: ${scene.title}",
                            subtitle = "${scene.mediaType ?: "IMAGE"} • ${scene.durationSec}s • ${scene.transitionType} • Rot ${scene.rotationDeg ?: 0}°",
                            headerAction = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(
                                        onClick = { onReorderScene(idx, idx - 1) },
                                        enabled = idx > 0
                                    ) { Icon(Icons.Default.ArrowUpward, contentDescription = "Move earlier") }
                                    IconButton(
                                        onClick = { onReorderScene(idx, idx + 1) },
                                        enabled = idx < scenes.lastIndex
                                    ) { Icon(Icons.Default.ArrowDownward, contentDescription = "Move later") }
                                    IconButton(
                                        onClick = { onDuplicateScene(scene) },
                                        modifier = Modifier.testTag("duplicate_scene_${idx}")
                                    ) { Icon(Icons.Default.ContentCopy, contentDescription = "Duplicate clip") }
                                    IconButton(
                                        onClick = { onSplitScene(scene) },
                                        modifier = Modifier.testTag("split_scene_${idx}")
                                    ) { Icon(Icons.Default.ContentCut, contentDescription = "Split clip") }
                                    IconButton(
                                        onClick = { onRegenerateScene(scene) },
                                        modifier = Modifier.testTag("regen_scene_${idx}")
                                    ) { Icon(Icons.Default.AutoAwesome, contentDescription = "Regenerate AI visual") }
                                    IconButton(
                                        onClick = { onDeleteScene(scene.id) }
                                    ) {
                                        Icon(Icons.Default.Delete, contentDescription = "Delete clip", tint = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                        ) {
                            if (isEditing) {
                                OutlinedTextField(
                                    value = draft.title,
                                    onValueChange = { editingScene = draft.copy(title = it) },
                                    label = { Text("Clip Title") },
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                OutlinedTextField(
                                    value = draft.textOverlay.orEmpty(),
                                    onValueChange = { editingScene = draft.copy(textOverlay = it.ifBlank { null }) },
                                    label = { Text("Top Banner Text Overlay (optional)") },
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                OutlinedTextField(
                                    value = draft.subtitleText,
                                    onValueChange = { editingScene = draft.copy(subtitleText = it) },
                                    label = { Text("Subtitle / Caption") },
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                ChipOptionSelector(
                                    label = "Duration",
                                    options = listOf("3s", "5s", "8s", "12s", "20s"),
                                    selected = "${draft.durationSec}s",
                                    onSelect = { d ->
                                        editingScene = draft.copy(durationSec = d.removeSuffix("s").toLongOrNull() ?: 6L)
                                    }
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                ChipOptionSelector(
                                    label = "Transition",
                                    options = listOf("CUT", "CROSSFADE", "DIP_BLACK", "SLIDE"),
                                    selected = draft.transitionType,
                                    onSelect = { editingScene = draft.copy(transitionType = it) }
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                ChipOptionSelector(
                                    label = "Rotation",
                                    options = listOf("0°", "90°", "180°", "270°"),
                                    selected = "${draft.rotationDeg ?: 0}°",
                                    onSelect = { r ->
                                        editingScene = draft.copy(rotationDeg = r.removeSuffix("°").toLongOrNull() ?: 0L)
                                    }
                                )
                                val currentScale = (draft.scaleFactor ?: 1.0).toFloat()
                                Text("Scale / Crop Zoom: ${String.format("%.2fx", currentScale)}", style = MaterialTheme.typography.labelMedium)
                                Slider(
                                    value = currentScale,
                                    onValueChange = { editingScene = draft.copy(scaleFactor = it.toDouble()) },
                                    valueRange = 0.7f..1.8f
                                )
                                if (draft.mediaType == "VIDEO") {
                                    val trimStartSec = (draft.trimStartMs ?: 0L) / 1000f
                                    Text("Video Trim Start: ${String.format("%.1fs", trimStartSec)}", style = MaterialTheme.typography.labelMedium)
                                    Slider(
                                        value = trimStartSec,
                                        onValueChange = { s ->
                                            val startMs = (s * 1000f).toLong()
                                            editingScene = draft.copy(trimStartMs = startMs, trimEndMs = startMs + draft.durationSec * 1000L)
                                        },
                                        valueRange = 0f..20f
                                    )
                                }
                                if (voiceProfiles.isNotEmpty()) {
                                    ChipOptionSelector(
                                        label = "Assign Voice Profile",
                                        options = listOf("Project Default") + voiceProfiles.map { it.name },
                                        selected = voiceProfiles.firstOrNull { it.id == draft.voiceProfileId }?.name ?: "Project Default",
                                        onSelect = { chosen ->
                                            val id = voiceProfiles.firstOrNull { it.name == chosen }?.id
                                            editingScene = draft.copy(voiceProfileId = id)
                                        }
                                    )
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(onClick = {
                                        onSaveScene(draft)
                                        editingScene = null
                                    }) { Text("Save Clip") }
                                    OutlinedButton(onClick = { editingScene = null }) { Text("Cancel") }
                                }
                            } else {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = scene.subtitleText.ifBlank { scene.narrationText }.ifBlank { scene.visualPrompt }.take(95),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    OutlinedButton(onClick = {
                                        selectedPreviewClipIndex = idx
                                        editingScene = scene
                                    }) { Text("Edit") }
                                }
                            }
                        }
                    }
                }

                1 -> {
                    // Tab 1: Color Grading (10 Shade Presets + 9 Real Sliders synced to Live Preview & MP4 Bake)
                    item {
                        StudioSectionCard(
                            title = "Color Shade Presets & 9-Axis Grading",
                            subtitle = "Active Shade: ${colorGrade.presetName} (updates live preview & bakes into final MP4)"
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                ColorShadePreset.entries.forEach { preset ->
                                    FilterChip(
                                        selected = colorGrade.presetName == preset.label,
                                        onClick = { colorGrade = ColorGradeConfig.forPreset(preset) },
                                        label = { Text(preset.label) },
                                        modifier = Modifier.testTag("editor_shade_${preset.name}")
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            GradeSlider("Brightness", colorGrade.brightness, -0.5f..0.5f) {
                                colorGrade = colorGrade.copy(presetName = "Custom", brightness = it)
                            }
                            GradeSlider("Contrast", colorGrade.contrast, 0.5f..1.8f) {
                                colorGrade = colorGrade.copy(presetName = "Custom", contrast = it)
                            }
                            GradeSlider("Saturation", colorGrade.saturation, 0f..2.0f) {
                                colorGrade = colorGrade.copy(presetName = "Custom", saturation = it)
                            }
                            GradeSlider("Exposure", colorGrade.exposure, -1.0f..1.0f) {
                                colorGrade = colorGrade.copy(presetName = "Custom", exposure = it)
                            }
                            GradeSlider("Temperature (Cool ↔ Warm)", colorGrade.temperature, -1.0f..1.0f) {
                                colorGrade = colorGrade.copy(presetName = "Custom", temperature = it)
                            }
                            GradeSlider("Highlights", colorGrade.highlights, -0.5f..0.5f) {
                                colorGrade = colorGrade.copy(presetName = "Custom", highlights = it)
                            }
                            GradeSlider("Shadows", colorGrade.shadows, -0.5f..0.5f) {
                                colorGrade = colorGrade.copy(presetName = "Custom", shadows = it)
                            }
                            GradeSlider("Tint (Green ↔ Magenta)", colorGrade.tint, -0.5f..0.5f) {
                                colorGrade = colorGrade.copy(presetName = "Custom", tint = it)
                            }
                            GradeSlider("Sharpness", colorGrade.sharpness, 0f..1.0f) {
                                colorGrade = colorGrade.copy(presetName = "Custom", sharpness = it)
                            }
                            OutlinedButton(
                                onClick = { colorGrade = ColorGradeConfig() },
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("Reset to Natural Color") }
                        }
                    }
                }

                2 -> {
                    // Tab 2: Audio & Voice Mixer
                    item {
                        StudioSectionCard(
                            title = "Voice & Ambient Audio Mixer",
                            subtitle = "Adjust custom voice/music volume or swap narrator without regenerating scenes"
                        ) {
                            if (voiceProfiles.isNotEmpty()) {
                                ChipOptionSelector(
                                    label = "Replace Narration Voice (All Clips)",
                                    options = listOf("Keep Original") + voiceProfiles.map { it.name },
                                    selected = replacementVoice?.name ?: "Keep Original",
                                    onSelect = { chosen ->
                                        replacementVoice = voiceProfiles.firstOrNull { it.name == chosen }
                                    }
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                            }
                            ChipOptionSelector(
                                label = "Ambient Music Preset",
                                options = MUSIC_PRESETS,
                                selected = musicPreset,
                                onSelect = { musicPreset = it }
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Text("Voice Narration Volume: ${(voiceVolume * 100).toInt()}%", style = MaterialTheme.typography.labelLarge)
                            Slider(value = voiceVolume, onValueChange = { voiceVolume = it }, valueRange = 0f..2.0f)
                            Text("Background Music Volume: ${(musicVolume * 100).toInt()}%", style = MaterialTheme.typography.labelLarge)
                            Slider(value = musicVolume, onValueChange = { musicVolume = it }, valueRange = 0f..1.5f)
                        }
                    }
                }

                3 -> {
                    // Tab 3: Subtitle Style Editor
                    item {
                        StudioSectionCard(
                            title = "Subtitle & Caption Styling",
                            subtitle = "Applied to live preview and burned into exported MP4"
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Burn Subtitles into Exported MP4", style = MaterialTheme.typography.bodyMedium)
                                Switch(checked = burnSubtitles, onCheckedChange = { burnSubtitles = it })
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            ChipOptionSelector(
                                label = "Font Family",
                                options = listOf("SANS_SERIF", "SERIF", "MONOSPACE"),
                                selected = subtitleStyle.fontFamily,
                                onSelect = { subtitleStyle = subtitleStyle.copy(fontFamily = it) }
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            ChipOptionSelector(
                                label = "Subtitle Position",
                                options = listOf("TOP", "CENTER", "BOTTOM"),
                                selected = subtitleStyle.position,
                                onSelect = { subtitleStyle = subtitleStyle.copy(position = it) }
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text("Font Size: ${subtitleStyle.fontSizeSp.toInt()}sp", style = MaterialTheme.typography.labelLarge)
                            Slider(
                                value = subtitleStyle.fontSizeSp,
                                onValueChange = { subtitleStyle = subtitleStyle.copy(fontSizeSp = it) },
                                valueRange = 16f..42f
                            )
                            ChipOptionSelector(
                                label = "Text Color",
                                options = listOf("Ivory White", "Amber Gold", "Pure White", "Emerald Mist"),
                                selected = when (subtitleStyle.textColorArgb) {
                                    android.graphics.Color.rgb(255, 215, 110) -> "Amber Gold"
                                    android.graphics.Color.WHITE -> "Pure White"
                                    android.graphics.Color.rgb(180, 245, 210) -> "Emerald Mist"
                                    else -> "Ivory White"
                                },
                                onSelect = { name ->
                                    val c = when (name) {
                                        "Amber Gold" -> android.graphics.Color.rgb(255, 215, 110)
                                        "Pure White" -> android.graphics.Color.WHITE
                                        "Emerald Mist" -> android.graphics.Color.rgb(180, 245, 210)
                                        else -> android.graphics.Color.rgb(248, 244, 236)
                                    }
                                    subtitleStyle = subtitleStyle.copy(textColorArgb = c)
                                }
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Dark Outline Stroke", style = MaterialTheme.typography.bodyMedium)
                                Switch(
                                    checked = subtitleStyle.outlineEnabled,
                                    onCheckedChange = { subtitleStyle = subtitleStyle.copy(outlineEnabled = it) }
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Drop Shadow", style = MaterialTheme.typography.bodyMedium)
                                Switch(
                                    checked = subtitleStyle.shadowEnabled,
                                    onCheckedChange = { subtitleStyle = subtitleStyle.copy(shadowEnabled = it) }
                                )
                            }
                        }
                    }
                }

                4 -> {
                    // Tab 4: Export Presets, Re-Render MP4, Save Copy, Share
                    item {
                        StudioSectionCard(
                            title = "Export Presets & Pro MP4 Compiler",
                            subtitle = "${selectedExportPreset.label} • ${selectedExportPreset.fps} FPS"
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                ExportPreset.entries.forEach { preset ->
                                    FilterChip(
                                        selected = selectedExportPreset == preset,
                                        onClick = { selectedExportPreset = preset },
                                        label = { Text(preset.label) },
                                        modifier = Modifier.testTag("export_preset_${preset.name}")
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Include Title Intro Card (2s)", style = MaterialTheme.typography.bodyMedium)
                                Switch(checked = includeIntro, onCheckedChange = { includeIntro = it })
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Include Outro Credits Card (2s)", style = MaterialTheme.typography.bodyMedium)
                                Switch(checked = includeOutro, onCheckedChange = { includeOutro = it })
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            Button(
                                onClick = {
                                    if (onReRenderWithVoice != null) {
                                        onReRenderWithVoice.invoke(
                                            activeProject,
                                            scenes,
                                            selectedExportPreset,
                                            colorGrade,
                                            subtitleStyle,
                                            voiceVolume,
                                            musicVolume,
                                            musicPreset,
                                            burnSubtitles,
                                            includeIntro,
                                            includeOutro,
                                            replacementVoice
                                        )
                                    } else {
                                        onReRenderExport(
                                            activeProject,
                                            scenes,
                                            selectedExportPreset,
                                            colorGrade,
                                            subtitleStyle,
                                            voiceVolume,
                                            musicVolume,
                                            musicPreset,
                                            burnSubtitles,
                                            includeIntro,
                                            includeOutro
                                        )
                                    }
                                },
                                enabled = !renderState.isRendering,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("editor_export_mp4_button")
                            ) {
                                Text(
                                    text = if (renderState.isRendering) "Exporting Graded MP4..." else "Compile & Export Graded MP4",
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            if (renderedMp4Path != null) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = { onSaveCopyToDownloads(renderedMp4Path, activeProject.title) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("editor_save_copy_button")
                                    ) {
                                        Icon(Icons.Default.Download, contentDescription = null)
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Save Copy")
                                    }
                                    OutlinedButton(
                                        onClick = { onShareFile(renderedMp4Path) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("editor_share_mp4_button")
                                    ) {
                                        Icon(Icons.Default.Share, contentDescription = null)
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Share MP4")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else if (activeProject != null) {
            item {
                StudioEmptyState(
                    icon = Icons.Default.MovieCreation,
                    title = "No Clips in Timeline",
                    message = "Create a video in AI Video Studio or tap Insert Photo / Video above.",
                    actionLabel = "Open AI Video Studio",
                    onAction = onNavigateToVideoStudio
                )
            }
        }

        item {
            RenderProgressCard(
                renderState = renderState,
                onCancel = onCancelRender,
                onShareFile = onShareFile
            )
        }
    }

    if (showFullscreenPlayer && renderedMp4Path != null) {
        Dialog(
            onDismissRequest = { showFullscreenPlayer = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = Color.Black
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.Center
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(onClick = { showFullscreenPlayer = false }) {
                            Text("Exit Fullscreen", color = Color.White)
                        }
                    }
                    EditorVideoPlayer(videoFile = File(renderedMp4Path))
                }
            }
        }
    }
}

@Composable
private fun GradeSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, style = MaterialTheme.typography.labelMedium)
            Text(String.format("%.2f", value), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        }
        Slider(value = value, onValueChange = onValueChange, valueRange = range)
    }
}

@Composable
private fun EditorVideoPlayer(videoFile: File) {
    var videoViewRef by remember { mutableStateOf<VideoView?>(null) }
    var mediaPlayerRef by remember { mutableStateOf<android.media.MediaPlayer?>(null) }
    var isPlaying by remember(videoFile.absolutePath) { mutableStateOf(false) }
    var durationMs by remember(videoFile.absolutePath) { mutableIntStateOf(0) }
    var posMs by remember(videoFile.absolutePath) { mutableFloatStateOf(0f) }
    var playerVolume by remember { mutableFloatStateOf(1.0f) }
    var playbackSpeed by remember { mutableFloatStateOf(1.0f) }

    LaunchedEffect(isPlaying, videoViewRef) {
        while (isPlaying) {
            videoViewRef?.let { vv ->
                if (vv.duration > 0) durationMs = vv.duration
                posMs = vv.currentPosition.toFloat()
            }
            delay(250L)
        }
    }

    LaunchedEffect(playerVolume, mediaPlayerRef) {
        runCatching { mediaPlayerRef?.setVolume(playerVolume, playerVolume) }
    }

    LaunchedEffect(playbackSpeed, mediaPlayerRef, isPlaying) {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M && isPlaying) {
            runCatching {
                mediaPlayerRef?.let { mp ->
                    mp.playbackParams = mp.playbackParams.setSpeed(playbackSpeed)
                }
            }
        }
    }

    DisposableEffect(videoFile.absolutePath) {
        onDispose { runCatching { videoViewRef?.stopPlayback() } }
    }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(14.dp))
                .background(Color.Black),
            contentAlignment = Alignment.Center
        ) {
            AndroidView(
                factory = { ctx ->
                    VideoView(ctx).apply {
                        setVideoURI(Uri.fromFile(videoFile))
                        setOnPreparedListener { mp ->
                            mediaPlayerRef = mp
                            mp.setVolume(playerVolume, playerVolume)
                            durationMs = mp.duration
                            seekTo(100)
                        }
                        setOnCompletionListener {
                            isPlaying = false
                            posMs = durationMs.toFloat()
                        }
                        videoViewRef = this
                    }
                },
                update = { vv -> videoViewRef = vv },
                modifier = Modifier.fillMaxSize()
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            IconButton(
                onClick = {
                    val vv = videoViewRef ?: return@IconButton
                    if (isPlaying) {
                        vv.pause()
                        isPlaying = false
                    } else {
                        if (posMs >= durationMs - 250f && durationMs > 0) vv.seekTo(0)
                        vv.start()
                        isPlaying = true
                    }
                },
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                    contentDescription = if (isPlaying) "Pause MP4" else "Play MP4"
                )
            }
            Slider(
                value = if (durationMs > 0) (posMs / durationMs).coerceIn(0f, 1f) else 0f,
                onValueChange = { frac ->
                    val target = (frac * durationMs).toInt()
                    posMs = target.toFloat()
                    videoViewRef?.seekTo(target)
                },
                modifier = Modifier.weight(1f)
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("Vol ${(playerVolume * 100).toInt()}%", style = MaterialTheme.typography.labelSmall)
            Slider(
                value = playerVolume,
                onValueChange = { playerVolume = it },
                valueRange = 0f..1f,
                modifier = Modifier.width(120.dp)
            )
            listOf(0.75f, 1.0f, 1.25f, 1.5f).forEach { spd ->
                FilterChip(
                    selected = playbackSpeed == spd,
                    onClick = { playbackSpeed = spd },
                    label = { Text("${spd}x") }
                )
            }
        }
    }
}
