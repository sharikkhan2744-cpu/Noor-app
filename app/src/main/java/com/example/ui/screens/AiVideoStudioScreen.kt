package com.example.ui.screens

import android.net.Uri
import android.widget.VideoView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.FileExportHelper
import com.example.data.model.ColorShadePreset
import com.example.data.model.MediaAsset
import com.example.data.model.MediaAssetType
import com.example.data.model.OneClickVideoState
import com.example.data.model.OneClickWorkflowStep
import com.example.data.model.VideoCreativeOptions
import com.example.data.model.VideoGenerationMode
import com.example.data.model.VideoStylePreset
import com.example.data.model.VoiceProfile
import com.example.ui.components.SacredProtectionBadge
import com.example.ui.components.StatusPill
import com.example.ui.components.StudioSectionCard
import com.example.ui.viewmodel.StudioViewModel
import com.example.ui.viewmodel.UiState
import kotlinx.coroutines.delay
import java.io.File

private val EXAMPLE_TITLES = listOf(
    "جنگ صفین کا مکمل واقعہ",
    "حضرت عمار بن یاسر رضی اللہ عنہ کی شہادت",
    "اصحابِ کہف کا واقعہ",
    "Salahuddin Ayyubi ki zindagi",
    "The Story of Prophet Musa (AS)"
)

@Composable
fun AiVideoStudioScreen(
    studioVm: StudioViewModel,
    onOpenVideoEditor: () -> Unit = {}
) {
    val settings by studioVm.settingsState.collectAsStateWithLifecycle()
    val oneClickState by studioVm.oneClickState.collectAsStateWithLifecycle()
    val mediaAssetsState by studioVm.mediaAssetsState.collectAsStateWithLifecycle()
    val voiceProfiles by studioVm.voiceProfilesState.collectAsStateWithLifecycle()

    LaunchedEffect(oneClickState.autoOpenedProjectId) {
        val readyProjId = oneClickState.autoOpenedProjectId
        if (!readyProjId.isNullOrBlank()) {
            studioVm.selectProject(readyProjId)
            studioVm.consumeAutoOpenedEditor()
            onOpenVideoEditor()
        }
    }

    val recentVideos = remember(mediaAssetsState) {
        (mediaAssetsState as? UiState.Success)?.data
            ?.filter { it.assetType == MediaAssetType.VIDEO.name && File(it.localPath).exists() }
            .orEmpty()
    }

    AiVideoStudioScreenContent(
        oneClickState = oneClickState,
        sacredProtectionEnabled = settings.sacredProtection,
        recentVideos = recentVideos,
        onCreateVideo = { title, ratio -> studioVm.startOneClickVideo(title, ratio) },
        onRetryStep = { studioVm.retryOneClickVideo() },
        onCancel = { studioVm.cancelOneClickVideo() },
        onReset = { studioVm.resetOneClickVideo() },
        onDownloadVideo = { path, title -> studioVm.downloadRenderedVideoToDevice(path, title) },
        voiceProfiles = voiceProfiles,
        onCreateVideoWithOptions = { title, ratio, opts ->
            studioVm.startOneClickVideo(title, ratio, opts)
        },
        onOpenVideoEditor = onOpenVideoEditor,
        requireVoiceConfirmationWhenUnselected = false
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AiVideoStudioScreenContent(
    oneClickState: OneClickVideoState,
    sacredProtectionEnabled: Boolean = false,
    recentVideos: List<MediaAsset>,
    onCreateVideo: (title: String, aspectRatio: String) -> Unit,
    onRetryStep: () -> Unit,
    onCancel: () -> Unit,
    onReset: () -> Unit,
    onDownloadVideo: (videoPath: String, displayTitle: String) -> Unit,
    voiceProfiles: List<VoiceProfile> = emptyList(),
    onCreateVideoWithOptions: ((title: String, aspectRatio: String, options: VideoCreativeOptions) -> Unit)? = null,
    onOpenVideoEditor: () -> Unit = {},
    requireVoiceConfirmationWhenUnselected: Boolean = false
) {
    val context = LocalContext.current

    var titleInput by rememberSaveable { mutableStateOf("") }
    var selectedRatio by rememberSaveable { mutableStateOf("16:9") }
    var previewOverridePath by rememberSaveable { mutableStateOf<String?>(null) }

    var selectedStyle by remember { mutableStateOf(VideoStylePreset.AI_AUTO) }
    var selectedShade by remember { mutableStateOf(ColorShadePreset.NATURAL) }
    var selectedGenMode by remember { mutableStateOf(VideoGenerationMode.AUTO_BEST) }
    var selectedCameraShot by rememberSaveable { mutableStateOf("Auto Mix") }
    var selectedTransition by rememberSaveable { mutableStateOf("Auto") }
    var selectedVoiceId by rememberSaveable { mutableStateOf<String?>(null) }
    var allowWithoutVoice by rememberSaveable { mutableStateOf(false) }
    var showVoiceConfirmDialog by remember { mutableStateOf(false) }

    val selectedVoiceObj = voiceProfiles.firstOrNull { it.id == selectedVoiceId }

    fun submitWithOptions(forceAllowNoVoice: Boolean = allowWithoutVoice) {
        previewOverridePath = null
        val opts = VideoCreativeOptions(
            stylePreset = selectedStyle,
            colorShade = selectedShade,
            cameraShot = selectedCameraShot,
            transitionStyle = selectedTransition,
            generationMode = selectedGenMode,
            selectedVoiceProfile = selectedVoiceObj,
            allowWithoutVoice = forceAllowNoVoice
        )
        if (onCreateVideoWithOptions != null) {
            onCreateVideoWithOptions(titleInput, selectedRatio, opts)
        } else {
            onCreateVideo(titleInput, selectedRatio)
        }
    }

    val activePreviewPath = previewOverridePath ?: oneClickState.outputVideoPath

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 960.dp)
            .testTag("one_click_video_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 1. Clean Hero Card
        item {
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.size(42.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.MovieCreation,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "One-Click Cinematic Video",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Enter a video title, pick your style, shade & voice — AI generates the story, scenes, voiceover, and opens the Pro Editor automatically.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // 2. Single Title Input + Pre-Generation Creative Selectors (Zero prompt-writing clutter)
        item {
            StudioSectionCard(
                title = "VIDEO TITLE",
                subtitle = "What video do you want to create?"
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = titleInput,
                        onValueChange = { titleInput = it },
                        enabled = !oneClickState.isRunning,
                        label = { Text("Enter video title (Urdu, English, Arabic, Hindi — add 'Anime' or 'Cartoon' anytime)") },
                        placeholder = { Text("e.g. اصحابِ کہف کا واقعہ or Anime Story of Salahuddin") },
                        minLines = 2,
                        maxLines = 3,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("one_click_title_input")
                    )

                    Text(
                        text = "Quick Example Titles",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        EXAMPLE_TITLES.forEachIndexed { idx, sample ->
                            AssistChip(
                                onClick = { if (!oneClickState.isRunning) titleInput = sample },
                                enabled = !oneClickState.isRunning,
                                label = { Text(sample, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                modifier = Modifier.testTag("example_title_chip_$idx")
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        listOf(
                            "16:9" to "16:9 YouTube",
                            "9:16" to "9:16 Reels",
                            "1:1" to "1:1 Square"
                        ).forEach { (ratio, label) ->
                            FilterChip(
                                selected = selectedRatio == ratio,
                                enabled = !oneClickState.isRunning,
                                onClick = { selectedRatio = ratio },
                                label = { Text(label) },
                                modifier = Modifier.testTag("aspect_chip_$ratio")
                            )
                        }
                    }

                    // Visual Style Selector
                    Text(
                        text = "Visual Style (explicit title style always respected)",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        VideoStylePreset.entries.forEach { preset ->
                            FilterChip(
                                selected = selectedStyle == preset,
                                enabled = !oneClickState.isRunning,
                                onClick = { selectedStyle = preset },
                                label = { Text(preset.label) },
                                modifier = Modifier.testTag("style_chip_${preset.name}")
                            )
                        }
                    }

                    // Color Shade Selector
                    Text(
                        text = "Color Shade & Atmosphere",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ColorShadePreset.entries.forEach { shade ->
                            FilterChip(
                                selected = selectedShade == shade,
                                enabled = !oneClickState.isRunning,
                                onClick = { selectedShade = shade },
                                label = { Text(shade.label) },
                                modifier = Modifier.testTag("shade_chip_${shade.name}")
                            )
                        }
                    }

                    // Camera Shot, Transition & Provider Mode
                    Text(
                        text = "Camera, Transition & Generation Mode",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        VideoGenerationMode.entries.forEach { mode ->
                            FilterChip(
                                selected = selectedGenMode == mode,
                                enabled = !oneClickState.isRunning,
                                onClick = { selectedGenMode = mode },
                                label = { Text(mode.label) },
                                modifier = Modifier.testTag("gen_mode_chip_${mode.name}")
                            )
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf("Auto Mix", "Wide Establishing", "Close-Up Detail", "Aerial Pan").forEach { shot ->
                            FilterChip(
                                selected = selectedCameraShot == shot,
                                enabled = !oneClickState.isRunning,
                                onClick = { selectedCameraShot = shot },
                                label = { Text("Shot: $shot") }
                            )
                        }
                        listOf("Auto", "Crossfade", "Dip Black", "Light Sweep").forEach { tr ->
                            FilterChip(
                                selected = selectedTransition == tr,
                                enabled = !oneClickState.isRunning,
                                onClick = { selectedTransition = tr },
                                label = { Text("Trans: $tr") }
                            )
                        }
                    }

                    // Voice Picker Strip
                    Text(
                        text = "Narration Voice",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = selectedVoiceId == null && !allowWithoutVoice,
                            enabled = !oneClickState.isRunning,
                            onClick = {
                                selectedVoiceId = null
                                allowWithoutVoice = false
                            },
                            leadingIcon = { Icon(Icons.Default.RecordVoiceOver, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            label = { Text("Not Selected") },
                            modifier = Modifier.testTag("voice_pick_unselected")
                        )
                        FilterChip(
                            selected = allowWithoutVoice && selectedVoiceId == null,
                            enabled = !oneClickState.isRunning,
                            onClick = {
                                selectedVoiceId = null
                                allowWithoutVoice = true
                            },
                            label = { Text("Without Voice (Ambient Only)") },
                            modifier = Modifier.testTag("voice_pick_silent")
                        )
                        voiceProfiles.forEach { vp ->
                            FilterChip(
                                selected = selectedVoiceId == vp.id,
                                enabled = !oneClickState.isRunning,
                                onClick = {
                                    selectedVoiceId = vp.id
                                    allowWithoutVoice = false
                                },
                                label = { Text("${vp.name} (${vp.language})") },
                                modifier = Modifier.testTag("voice_pick_${vp.id}")
                            )
                        }
                    }

                    Button(
                        onClick = {
                            if (requireVoiceConfirmationWhenUnselected && selectedVoiceId == null && !allowWithoutVoice) {
                                showVoiceConfirmDialog = true
                            } else {
                                submitWithOptions()
                            }
                        },
                        enabled = titleInput.isNotBlank() && !oneClickState.isRunning,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("create_cinematic_video_button")
                    ) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (oneClickState.isRunning) "CREATING VIDEO..." else "CREATE CINEMATIC VIDEO",
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // 3. 7-Stage Autonomous Progress Card
        val showProgress = oneClickState.isRunning || oneClickState.currentStep != null || oneClickState.errorMessage != null
        if (showProgress) {
            item {
                StudioSectionCard(
                    title = oneClickState.activeTitle.ifBlank { "Video Production Pipeline" },
                    subtitle = oneClickState.statusDetail.ifBlank { "Preparing cinematic workflow..." },
                    headerAction = {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (oneClickState.detectedLanguage.isNotBlank()) {
                                StatusPill(
                                    text = oneClickState.detectedLanguage,
                                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                            if (oneClickState.providerUsed.isNotBlank()) {
                                StatusPill(
                                    text = oneClickState.providerUsed,
                                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                    }
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("one_click_progress_card"),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        LinearProgressIndicator(
                            progress = { oneClickState.overallProgress.coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(6.dp))
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "${(oneClickState.overallProgress * 100).toInt()}% Complete",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            if (oneClickState.totalScenesCount > 0) {
                                Text(
                                    text = "Scenes: ${oneClickState.completedScenesCount} / ${oneClickState.totalScenesCount}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        OneClickWorkflowStep.entries.forEach { step ->
                            val isDone = oneClickState.completedSteps.contains(step)
                            val isCurrent = oneClickState.isRunning && oneClickState.currentStep == step
                            val isFailed = oneClickState.failedStep == step

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                when {
                                    isDone -> Icon(
                                        imageVector = Icons.Default.CheckCircle,
                                        contentDescription = "Completed",
                                        tint = MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    isFailed -> Icon(
                                        imageVector = Icons.Default.ErrorOutline,
                                        contentDescription = "Failed",
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    isCurrent -> CircularProgressIndicator(
                                        strokeWidth = 2.5.dp,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    else -> Surface(
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        modifier = Modifier.size(20.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(
                                                text = step.stepNumber.toString(),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }

                                Text(
                                    text = step.label,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (isCurrent || isDone) FontWeight.SemiBold else FontWeight.Normal,
                                    color = when {
                                        isFailed -> MaterialTheme.colorScheme.error
                                        isDone || isCurrent -> MaterialTheme.colorScheme.onSurface
                                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            }
                        }

                        if (oneClickState.historicalNote.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh
                            ) {
                                Text(
                                    text = "Historical & Source Note: ${oneClickState.historicalNote}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }

                        AnimatedVisibility(visible = oneClickState.errorMessage != null) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.errorContainer
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = oneClickState.errorMessage.orEmpty(),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onErrorContainer
                                    )
                                    Button(
                                        onClick = onRetryStep,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = MaterialTheme.colorScheme.error,
                                            contentColor = MaterialTheme.colorScheme.onError
                                        ),
                                        modifier = Modifier.testTag("one_click_retry_button")
                                    ) {
                                        Icon(Icons.Default.Refresh, contentDescription = null)
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Retry Step")
                                    }
                                }
                            }
                        }

                        if (oneClickState.isRunning) {
                            OutlinedButton(
                                onClick = onCancel,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("cancel_one_click_video_button")
                            ) {
                                Icon(Icons.Default.Cancel, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Cancel Video Creation")
                            }
                        }
                    }
                }
            }
        }

        // 4. Built-In Video Preview Player + Open in Pro Editor + Download + Share
        if (!activePreviewPath.isNullOrBlank() && File(activePreviewPath).exists()) {
            item {
                val previewFile = File(activePreviewPath)
                StudioSectionCard(
                    title = "Your Video Is Ready",
                    subtitle = oneClickState.actualResolutionLabel.ifBlank { "Rendered MP4 Ready" },
                    headerAction = {
                        if (oneClickState.audioTrackSummary.isNotBlank()) {
                            StatusPill(
                                text = oneClickState.audioTrackSummary,
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("one_click_player_card"),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        InAppVideoPreviewPlayer(
                            videoFile = previewFile,
                            aspectRatio = oneClickState.aspectRatio
                        )

                        Button(
                            onClick = onOpenVideoEditor,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("open_pro_editor_button")
                        ) {
                            Icon(Icons.Default.Edit, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Open in Pro Video Editing Studio", fontWeight = FontWeight.Bold)
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    onDownloadVideo(
                                        previewFile.absolutePath,
                                        oneClickState.activeTitle.ifBlank { previewFile.nameWithoutExtension }
                                    )
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("download_video_button")
                            ) {
                                Icon(Icons.Default.Download, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Download")
                            }

                            OutlinedButton(
                                onClick = {
                                    FileExportHelper.shareFile(
                                        context = context,
                                        file = previewFile,
                                        mimeType = "video/mp4",
                                        chooserTitle = "Share Cinematic Video"
                                    )
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("share_video_button")
                            ) {
                                Icon(Icons.Default.Share, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Share")
                            }
                        }

                        OutlinedButton(
                            onClick = {
                                previewOverridePath = null
                                titleInput = ""
                                onReset()
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("create_another_video_button")
                        ) {
                            Icon(Icons.Default.AddCircleOutline, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Create Another Video")
                        }
                    }
                }
            }
        }

        // 5. Saved Video History Strip
        if (recentVideos.isNotEmpty()) {
            item {
                Text(
                    text = "Recent Created Videos (${recentVideos.size})",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            items(recentVideos.take(10), key = { it.id }) { asset ->
                StudioSectionCard(
                    title = asset.title,
                    subtitle = "${asset.aspectRatio} • ${asset.durationSec}s • ${FileExportHelper.formatBytes(asset.sizeBytes)}"
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { previewOverridePath = asset.localPath },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Preview")
                        }
                        OutlinedButton(
                            onClick = { onDownloadVideo(asset.localPath, asset.title) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Save")
                        }
                    }
                }
            }
        }
    }

    if (showVoiceConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showVoiceConfirmDialog = false },
            title = { Text("Select Narration Voice?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "No voice profile is selected yet. Choose an option below to continue:",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    if (voiceProfiles.isNotEmpty()) {
                        Text(
                            text = "Or tap a saved voice profile:",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            voiceProfiles.forEach { vp ->
                                AssistChip(
                                    onClick = {
                                        selectedVoiceId = vp.id
                                        allowWithoutVoice = false
                                        showVoiceConfirmDialog = false
                                        submitWithOptions(forceAllowNoVoice = false)
                                    },
                                    label = { Text(vp.name) }
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showVoiceConfirmDialog = false
                        allowWithoutVoice = false
                        submitWithOptions(forceAllowNoVoice = false)
                    },
                    modifier = Modifier.testTag("dialog_use_default_voice_button")
                ) {
                    Text("Use Default Studio Voice")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showVoiceConfirmDialog = false
                        allowWithoutVoice = true
                        submitWithOptions(forceAllowNoVoice = true)
                    },
                    modifier = Modifier.testTag("dialog_create_without_voice_button")
                ) {
                    Text("Create Without Voice")
                }
            }
        )
    }
}

@Composable
private fun InAppVideoPreviewPlayer(
    videoFile: File,
    aspectRatio: String
) {
    var videoViewRef by remember { mutableStateOf<VideoView?>(null) }
    var isPlaying by remember(videoFile.absolutePath) { mutableStateOf(false) }
    var durationMs by remember(videoFile.absolutePath) { mutableIntStateOf(0) }
    var currentPosMs by remember(videoFile.absolutePath) { mutableFloatStateOf(0f) }

    val frameAspect = when (aspectRatio) {
        "9:16" -> 9f / 16f
        "1:1" -> 1f
        else -> 16f / 9f
    }

    LaunchedEffect(isPlaying, videoViewRef) {
        while (isPlaying) {
            videoViewRef?.let { vv ->
                if (vv.duration > 0) durationMs = vv.duration
                currentPosMs = vv.currentPosition.toFloat()
            }
            delay(250L)
        }
    }

    DisposableEffect(videoFile.absolutePath) {
        onDispose {
            runCatching { videoViewRef?.stopPlayback() }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (aspectRatio == "9:16") Modifier.height(340.dp) else Modifier.aspectRatio(frameAspect)
                )
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerLowest),
            contentAlignment = Alignment.Center
        ) {
            AndroidView(
                factory = { ctx ->
                    VideoView(ctx).apply {
                        setVideoURI(Uri.fromFile(videoFile))
                        setOnPreparedListener { mp ->
                            durationMs = mp.duration
                            mp.isLooping = false
                            seekTo(100)
                        }
                        setOnCompletionListener {
                            isPlaying = false
                            currentPosMs = durationMs.toFloat()
                        }
                        videoViewRef = this
                    }
                },
                update = { vv ->
                    videoViewRef = vv
                },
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
                        if (currentPosMs >= durationMs - 250f && durationMs > 0) {
                            vv.seekTo(0)
                        }
                        vv.start()
                        isPlaying = true
                    }
                },
                modifier = Modifier
                    .size(48.dp)
                    .testTag("video_preview_play_button")
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                    contentDescription = if (isPlaying) "Pause preview" else "Play preview"
                )
            }

            Slider(
                value = if (durationMs > 0) (currentPosMs / durationMs).coerceIn(0f, 1f) else 0f,
                onValueChange = { frac ->
                    val target = (frac * durationMs).toInt()
                    currentPosMs = target.toFloat()
                    videoViewRef?.seekTo(target)
                },
                modifier = Modifier.weight(1f)
            )

            Text(
                text = "${formatSeconds(currentPosMs.toInt() / 1000)} / ${formatSeconds(durationMs / 1000)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private fun formatSeconds(totalSec: Int): String {
    val safe = totalSec.coerceAtLeast(0)
    val m = safe / 60
    val s = safe % 60
    return String.format("%d:%02d", m, s)
}
