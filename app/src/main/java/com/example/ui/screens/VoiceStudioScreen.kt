package com.example.ui.screens

import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.FileExportHelper
import com.example.data.model.MediaAsset
import com.example.data.model.MediaAssetType
import com.example.data.model.VoiceProfile
import com.example.data.model.VoiceProviderType
import com.example.data.remote.ExternalVoiceProfile
import com.example.ui.components.ChipOptionSelector
import com.example.ui.components.FactWarningNotice
import com.example.ui.components.StatusPill
import com.example.ui.components.StudioEmptyState
import com.example.ui.components.StudioSectionCard
import com.example.ui.viewmodel.StudioViewModel
import com.example.ui.viewmodel.UiState
import java.io.File
import java.io.FileOutputStream

private val VOICE_LANGUAGES = listOf("English", "Urdu", "Hindi", "Arabic", "Turkish", "Indonesian")
private val VOICE_CATEGORIES = listOf("Documentary", "Storyteller", "Arabic Classical", "Podcast", "Custom Upload")
private val OPENAI_TTS_VOICES = listOf("onyx", "alloy", "nova", "fable", "echo", "shimmer")

@Composable
fun VoiceStudioScreen(studioVm: StudioViewModel) {
    val context = LocalContext.current
    val mediaState by studioVm.mediaAssetsState.collectAsStateWithLifecycle()
    val voiceProfiles by studioVm.voiceProfilesState.collectAsStateWithLifecycle()
    val isPlaying by studioVm.voiceAudioEngine.isPlayingAudio.collectAsStateWithLifecycle()
    val externalConfigs by studioVm.externalConfigs.collectAsStateWithLifecycle()
    val externalVoices by studioVm.externalVoices.collectAsStateWithLifecycle()

    val voiceAssets = (mediaState as? UiState.Success)?.data
        ?.filter { it.assetType == MediaAssetType.AUDIO.name }.orEmpty()

    val elevenCfg = externalConfigs["cloud_voice_clone"]
    val isElevenConfigured = elevenCfg != null && elevenCfg.baseUrl.isNotBlank() && elevenCfg.hasApiKey

    VoiceStudioScreenContent(
        voiceProfiles = voiceProfiles,
        voiceAssets = voiceAssets,
        isPlayingAudio = isPlaying,
        isElevenConfigured = isElevenConfigured,
        externalVoices = externalVoices,
        onSaveVoiceProfile = { studioVm.saveVoiceProfile(it) },
        onRenameVoiceProfile = { prof, newName -> studioVm.renameVoiceProfile(prof, newName) },
        onDeleteVoiceProfile = { studioVm.deleteVoiceProfile(it) },
        onPreviewVoiceProfile = { prof, sample -> studioVm.previewVoiceProfile(prof, sample) },
        onPreviewTts = { text, lang, spd, pch -> studioVm.previewVoice(text, lang, spd, pch) },
        onSynthesizeAndSaveWav = { title, text, lang, spd, pch ->
            studioVm.synthesizeAndSaveVoice(title, text, lang, spd, pch)
        },
        onRegisterUploadedAudio = { fileName, path, size ->
            studioVm.registerUploadedMedia(
                title = fileName,
                assetType = MediaAssetType.AUDIO,
                localPath = path,
                mimeType = "audio/*",
                sizeBytes = size
            )
        },
        onLoadElevenLabsVoices = { studioVm.loadElevenLabsVoices() },
        onSynthesizeExternalVoice = { title, voiceId, text ->
            studioVm.synthesizeExternalVoice(title, voiceId, text)
        },
        onToggleAudioPlayback = { path ->
            if (isPlaying) studioVm.voiceAudioEngine.stopAudio()
            else studioVm.voiceAudioEngine.playAudio(path)
        },
        onShareFile = { path ->
            FileExportHelper.shareFile(context, File(path), "audio/wav", "Share Audio")
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VoiceStudioScreenContent(
    voiceProfiles: List<VoiceProfile>,
    voiceAssets: List<MediaAsset>,
    isPlayingAudio: Boolean,
    isElevenConfigured: Boolean,
    externalVoices: List<ExternalVoiceProfile>,
    onSaveVoiceProfile: (VoiceProfile) -> Unit,
    onRenameVoiceProfile: (VoiceProfile, String) -> Unit,
    onDeleteVoiceProfile: (String) -> Unit,
    onPreviewVoiceProfile: (VoiceProfile, String) -> Unit,
    onPreviewTts: (String, String, Float, Float) -> Unit,
    onSynthesizeAndSaveWav: (String, String, String, Float, Float) -> Unit,
    onRegisterUploadedAudio: (String, String, Long) -> Unit,
    onLoadElevenLabsVoices: () -> Unit,
    onSynthesizeExternalVoice: (String, String, String) -> Unit,
    onToggleAudioPlayback: (String) -> Unit,
    onShareFile: (String) -> Unit
) {
    val context = LocalContext.current

    // Unlimited Voice Library Search / Sort / Dialog state
    var librarySearch by remember { mutableStateOf("") }
    var librarySort by remember { mutableStateOf("Newest") }
    var showCreateDialog by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<VoiceProfile?>(null) }
    var renameText by remember { mutableStateOf("") }

    // Create Voice Dialog fields
    var newVoiceName by remember { mutableStateOf("") }
    var newVoiceLang by remember { mutableStateOf("English") }
    var newVoiceCategory by remember { mutableStateOf("Documentary") }
    var newVoiceProvider by remember { mutableStateOf(VoiceProviderType.ON_DEVICE_TTS) }
    var newVoiceDesc by remember { mutableStateOf("") }
    var newVoiceSamplePath by remember { mutableStateOf("") }
    var newVoiceExternalId by remember { mutableStateOf("onyx") }
    var newVoicePitch by remember { mutableFloatStateOf(1.0f) }
    var newVoiceSpeed by remember { mutableFloatStateOf(1.0f) }

    // Direct Synthesis Studio state
    var title by remember { mutableStateOf("") }
    var selectedExternalVoiceId by remember { mutableStateOf("") }
    var text by remember { mutableStateOf("") }
    var language by remember { mutableStateOf("English") }
    var voiceGender by remember { mutableStateOf("Male Narrator") }
    var emotion by remember { mutableStateOf("Calm Documentary") }
    var speed by remember { mutableFloatStateOf(1.0f) }
    var pitch by remember { mutableFloatStateOf(1.0f) }

    fun copyPickedAudioToMediaDir(uri: android.net.Uri): Pair<String, File> {
        var fileName = "voice_sample_${System.currentTimeMillis()}.wav"
        context.contentResolver.query(uri, null, null, null, null)?.use { c ->
            val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && c.moveToFirst()) fileName = c.getString(idx)
        }
        val dest = File(FileExportHelper.mediaDir(context), "${System.currentTimeMillis()}_$fileName")
        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(dest).use { out -> input.copyTo(out) }
        }
        return fileName to dest
    }

    val sampleAudioPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val (fileName, dest) = copyPickedAudioToMediaDir(uri)
            newVoiceSamplePath = dest.absolutePath
            newVoiceProvider = VoiceProviderType.USER_UPLOAD
            if (newVoiceName.isBlank()) newVoiceName = fileName.substringBeforeLast('.')
        }
    }

    val audioUploadPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val (fileName, dest) = copyPickedAudioToMediaDir(uri)
            onRegisterUploadedAudio(fileName, dest.absolutePath, dest.length())
        }
    }

    // Filter + Sort without any artificial size limit!
    val displayedVoices = remember(voiceProfiles, librarySearch, librarySort) {
        val q = librarySearch.trim()
        val filtered = if (q.isBlank()) {
            voiceProfiles
        } else {
            voiceProfiles.filter {
                it.name.contains(q, ignoreCase = true) ||
                    it.language.contains(q, ignoreCase = true) ||
                    it.category.contains(q, ignoreCase = true) ||
                    it.description.contains(q, ignoreCase = true)
            }
        }
        when (librarySort) {
            "Name A-Z" -> filtered.sortedWith(compareByDescending<VoiceProfile> { it.favorite }.thenBy { it.name.lowercase() })
            "Language" -> filtered.sortedWith(compareByDescending<VoiceProfile> { it.favorite }.thenBy { it.language.lowercase() })
            else -> filtered.sortedByDescending { it.favorite }
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 980.dp)
            .testTag("voice_studio_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            FactWarningNotice(
                text = "Unlimited Voice Library & Synthesis: Save, upload, search, organize, and preview unlimited reusable voice profiles synced to Firestore — selectable before or after video generation."
            )
        }

        // Section 1: Unlimited Voice Library Header + Search + Sort
        item {
            StudioSectionCard(
                title = "Voice Library (${voiceProfiles.size} Saved • Unlimited)",
                subtitle = "On-device neural, uploaded audio samples, ElevenLabs & OpenAI TTS voices",
                headerAction = {
                    Button(
                        onClick = {
                            newVoiceName = ""
                            newVoiceDesc = ""
                            newVoiceSamplePath = ""
                            showCreateDialog = true
                        },
                        modifier = Modifier.testTag("voice_add_profile_button")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("New Voice")
                    }
                }
            ) {
                OutlinedTextField(
                    value = librarySearch,
                    onValueChange = { librarySearch = it },
                    label = { Text("Search saved voices by name, language, or style") },
                    singleLine = true,
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("voice_search_input")
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf("Newest", "Name A-Z", "Language").forEach { sortOpt ->
                        FilterChip(
                            selected = librarySort == sortOpt,
                            onClick = { librarySort = sortOpt },
                            label = { Text("Sort: $sortOpt") },
                            modifier = Modifier.testTag("voice_sort_${sortOpt.lowercase().replace(' ', '_')}")
                        )
                    }
                }
            }
        }

        if (displayedVoices.isEmpty()) {
            item {
                StudioEmptyState(
                    icon = Icons.Default.RecordVoiceOver,
                    title = if (voiceProfiles.isEmpty()) "No Custom Voices Yet" else "No Matching Voices",
                    message = if (voiceProfiles.isEmpty()) {
                        "Tap 'New Voice' to save an Urdu, Hindi, Arabic, English, OpenAI, or uploaded voice profile. There is no limit on how many voices you can store."
                    } else {
                        "Clear search filters to display all ${voiceProfiles.size} saved voices."
                    },
                    actionLabel = if (voiceProfiles.isEmpty()) "+ Create Voice Profile" else "Clear Search",
                    onAction = {
                        if (voiceProfiles.isEmpty()) showCreateDialog = true
                        else librarySearch = ""
                    }
                )
            }
        } else {
            // Uncapped list of all VoiceProfiles
            items(displayedVoices, key = { it.id }) { prof ->
                StudioSectionCard(
                    title = prof.name,
                    subtitle = "${prof.language} • ${prof.category} • ${prof.providerType}",
                    headerAction = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = {
                                    onSaveVoiceProfile(prof.copy(favorite = !prof.favorite))
                                },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = if (prof.favorite) Icons.Default.Star else Icons.Default.StarBorder,
                                    contentDescription = "Favorite voice",
                                    tint = if (prof.favorite) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(
                                onClick = {
                                    onPreviewVoiceProfile(
                                        prof,
                                        text.ifBlank { "Assalamu Alaikum. Previewing ${prof.name} for Islamic Studio AI." }
                                    )
                                },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("voice_preview_profile_${prof.id}")
                            ) {
                                Icon(Icons.Default.PlayArrow, contentDescription = "Preview voice")
                            }
                            IconButton(
                                onClick = {
                                    renameTarget = prof
                                    renameText = prof.name
                                },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(Icons.Default.Edit, contentDescription = "Rename voice")
                            }
                            IconButton(
                                onClick = { onDeleteVoiceProfile(prof.id) },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("voice_delete_${prof.id}")
                            ) {
                                Icon(
                                    Icons.Default.Delete,
                                    contentDescription = "Delete voice",
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (prof.description.isNotBlank()) {
                            Text(
                                text = prof.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StatusPill(
                                text = "Speed ${String.format("%.2fx", prof.speed)}",
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            StatusPill(
                                text = "Pitch ${String.format("%.2fx", prof.pitch)}",
                                containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                            if (prof.sampleAudioPath.isNotBlank()) {
                                StatusPill(
                                    text = "Audio Sample Attached",
                                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                    }
                }
            }
        }

        // Section 2: Quick Voice Synthesis Studio
        item {
            StudioSectionCard(
                title = "Voice Synthesis Studio",
                subtitle = "Preview live speech, export real WAV narration, or save directly as a Voice Profile"
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Voice Clip / Profile Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text("Narration Text (supports [pause 1s] cues)") },
                    minLines = 3,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("voice_text_input")
                )
                Spacer(modifier = Modifier.height(8.dp))
                ChipOptionSelector(
                    label = "Language",
                    options = listOf("English", "Urdu", "Hindi", "Arabic"),
                    selected = language,
                    onSelect = { language = it }
                )
                Spacer(modifier = Modifier.height(8.dp))
                ChipOptionSelector(
                    label = "Voice Tone Preset",
                    options = listOf("Male Narrator", "Female Narrator", "Deep Documentary", "Warm Storyteller"),
                    selected = voiceGender,
                    onSelect = {
                        voiceGender = it
                        pitch = when (it) {
                            "Female Narrator" -> 1.15f
                            "Deep Documentary" -> 0.85f
                            else -> 1.0f
                        }
                    }
                )
                Spacer(modifier = Modifier.height(8.dp))
                ChipOptionSelector(
                    label = "Emotion & Narration Style",
                    options = listOf("Calm Documentary", "Reflective", "Educational Clear", "Dramatic"),
                    selected = emotion,
                    onSelect = { emotion = it }
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text("Speed: ${String.format("%.2fx", speed)}", style = MaterialTheme.typography.labelLarge)
                Slider(value = speed, onValueChange = { speed = it }, valueRange = 0.6f..1.6f)
                Text("Pitch: ${String.format("%.2fx", pitch)}", style = MaterialTheme.typography.labelLarge)
                Slider(value = pitch, onValueChange = { pitch = it }, valueRange = 0.6f..1.5f)
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { if (text.isNotBlank()) onPreviewTts(text, language, speed, pitch) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("voice_preview_button")
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Preview")
                    }
                    Button(
                        onClick = { onSynthesizeAndSaveWav(title, text, language, speed, pitch) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("voice_export_wav_button")
                    ) {
                        Icon(Icons.Default.Save, contentDescription = null)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Save WAV")
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            onSaveVoiceProfile(
                                VoiceProfile(
                                    name = title.ifBlank { "$language $voiceGender" },
                                    language = language,
                                    category = emotion,
                                    description = "Saved from Synthesis Studio ($voiceGender)",
                                    providerType = VoiceProviderType.ON_DEVICE_TTS.name,
                                    pitch = pitch.toDouble(),
                                    speed = speed.toDouble()
                                )
                            )
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.BookmarkAdd, contentDescription = null)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Save to Library")
                    }
                    OutlinedButton(
                        onClick = { audioUploadPicker.launch(arrayOf("audio/*")) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.UploadFile, contentDescription = null)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Upload Audio")
                    }
                }
            }
        }

        // Section 3: OpenAI & ElevenLabs Cloud Voices (Uncapped)
        item {
            val resolvedVoiceId = selectedExternalVoiceId.ifBlank { externalVoices.firstOrNull()?.voiceId.orEmpty() }
            StudioSectionCard(
                title = "Cloud Voice Providers (OpenAI TTS + ElevenLabs REST v1)",
                subtitle = if (isElevenConfigured) "ElevenLabs ready — all ${externalVoices.size} voices unlocked (uncapped)"
                else "OpenAI TTS ready when OpenAI Key is connected; configure ElevenLabs in Provider Center"
            ) {
                Text("Quick Save OpenAI Neural Voices to Library:", style = MaterialTheme.typography.labelLarge)
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OPENAI_TTS_VOICES.forEach { oaiVoice ->
                        OutlinedButton(onClick = {
                            onSaveVoiceProfile(
                                VoiceProfile(
                                    name = "OpenAI ${oaiVoice.replaceFirstChar { it.uppercase() }}",
                                    language = "English",
                                    category = "OpenAI Neural TTS",
                                    description = "OpenAI gpt-4o-mini-tts ($oaiVoice)",
                                    providerType = VoiceProviderType.OPENAI_TTS.name,
                                    externalVoiceId = oaiVoice
                                )
                            )
                        }) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(oaiVoice.replaceFirstChar { it.uppercase() })
                        }
                    }
                }

                if (isElevenConfigured) {
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedButton(
                        onClick = onLoadElevenLabsVoices,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.CloudQueue, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Load All ElevenLabs Voices (${externalVoices.size})")
                    }
                    if (externalVoices.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        val currentVoiceObj = externalVoices.firstOrNull { it.voiceId == resolvedVoiceId }
                            ?: externalVoices.first()
                        ChipOptionSelector(
                            label = "All ElevenLabs Voices (${externalVoices.size})",
                            options = externalVoices.map { "${it.name} (${it.category})" },
                            selected = "${currentVoiceObj.name} (${currentVoiceObj.category})",
                            onSelect = { label ->
                                externalVoices.firstOrNull { "${it.name} (${it.category})" == label }?.let {
                                    selectedExternalVoiceId = it.voiceId
                                }
                            }
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { onSynthesizeExternalVoice(title, resolvedVoiceId, text) },
                                enabled = text.isNotBlank() && resolvedVoiceId.isNotBlank(),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Generate MP3")
                            }
                            OutlinedButton(
                                onClick = {
                                    onSaveVoiceProfile(
                                        VoiceProfile(
                                            name = currentVoiceObj.name,
                                            language = "Multilingual",
                                            category = currentVoiceObj.category,
                                            description = "ElevenLabs voice (${currentVoiceObj.voiceId})",
                                            providerType = VoiceProviderType.ELEVENLABS.name,
                                            externalVoiceId = currentVoiceObj.voiceId
                                        )
                                    )
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Save to Library")
                            }
                        }
                    }
                }
            }
        }

        // Section 4: Audio Asset History
        item {
            Text("Voice & Audio File History (${voiceAssets.size})", style = MaterialTheme.typography.titleLarge)
        }

        items(voiceAssets, key = { it.id }) { audio ->
            StudioSectionCard(
                title = audio.title,
                subtitle = "${audio.sourceProvider} • ${FileExportHelper.formatBytes(audio.sizeBytes)}",
                headerAction = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { onToggleAudioPlayback(audio.localPath) },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                if (isPlayingAudio) Icons.Default.Stop else Icons.Default.PlayArrow,
                                contentDescription = "Play or stop audio"
                            )
                        }
                        OutlinedButton(onClick = { onShareFile(audio.localPath) }) {
                            Text("Share")
                        }
                    }
                }
            ) {
                Text(
                    audio.licenseNote,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    if (showCreateDialog) {
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            title = { Text("Add New Voice Profile") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = newVoiceName,
                        onValueChange = { newVoiceName = it },
                        label = { Text("Voice Name") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("dialog_voice_name_input")
                    )
                    ChipOptionSelector(
                        label = "Language",
                        options = VOICE_LANGUAGES,
                        selected = newVoiceLang,
                        onSelect = { newVoiceLang = it }
                    )
                    ChipOptionSelector(
                        label = "Category",
                        options = VOICE_CATEGORIES,
                        selected = newVoiceCategory,
                        onSelect = { newVoiceCategory = it }
                    )
                    OutlinedTextField(
                        value = newVoiceDesc,
                        onValueChange = { newVoiceDesc = it },
                        label = { Text("Voice Notes / Style Description") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedButton(
                        onClick = { sampleAudioPicker.launch(arrayOf("audio/*")) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.UploadFile, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            if (newVoiceSamplePath.isNotBlank()) "Audio Attached: ${File(newVoiceSamplePath).name}"
                            else "Upload Custom Voice Audio (MP3/WAV/M4A)"
                        )
                    }
                    if (newVoiceSamplePath.isBlank()) {
                        ChipOptionSelector(
                            label = "Engine Type",
                            options = listOf("ON_DEVICE_TTS", "OPENAI_TTS"),
                            selected = newVoiceProvider.name,
                            onSelect = { newVoiceProvider = VoiceProviderType.safeParse(it) }
                        )
                        if (newVoiceProvider == VoiceProviderType.OPENAI_TTS) {
                            ChipOptionSelector(
                                label = "OpenAI Voice",
                                options = OPENAI_TTS_VOICES,
                                selected = newVoiceExternalId,
                                onSelect = { newVoiceExternalId = it }
                            )
                        }
                    }
                    Text("Speed: ${String.format("%.2fx", newVoiceSpeed)} • Pitch: ${String.format("%.2fx", newVoicePitch)}")
                    Slider(value = newVoiceSpeed, onValueChange = { newVoiceSpeed = it }, valueRange = 0.6f..1.6f)
                    Slider(value = newVoicePitch, onValueChange = { newVoicePitch = it }, valueRange = 0.6f..1.5f)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (newVoiceName.isNotBlank()) {
                            onSaveVoiceProfile(
                                VoiceProfile(
                                    name = newVoiceName.trim(),
                                    language = newVoiceLang,
                                    category = newVoiceCategory,
                                    description = newVoiceDesc.trim(),
                                    sampleAudioPath = newVoiceSamplePath,
                                    providerType = if (newVoiceSamplePath.isNotBlank()) VoiceProviderType.USER_UPLOAD.name else newVoiceProvider.name,
                                    externalVoiceId = if (newVoiceProvider == VoiceProviderType.OPENAI_TTS) newVoiceExternalId else "",
                                    pitch = newVoicePitch.toDouble(),
                                    speed = newVoiceSpeed.toDouble()
                                )
                            )
                            showCreateDialog = false
                        }
                    },
                    enabled = newVoiceName.isNotBlank(),
                    modifier = Modifier.testTag("dialog_save_voice_button")
                ) {
                    Text("Save Voice")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (renameTarget != null) {
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("Rename Voice Profile") },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    label = { Text("New Voice Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRenameVoiceProfile(renameTarget!!, renameText)
                        renameTarget = null
                    },
                    enabled = renameText.isNotBlank()
                ) { Text("Rename") }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text("Cancel") }
            }
        )
    }
}
