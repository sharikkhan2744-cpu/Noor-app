package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.FileExportHelper
import com.example.data.model.MediaAssetType
import com.example.ui.components.ChipOptionSelector
import com.example.ui.components.FactWarningNotice
import com.example.ui.components.StudioEmptyState
import com.example.ui.components.StudioSectionCard
import com.example.ui.viewmodel.StudioViewModel
import com.example.ui.viewmodel.UiState
import java.io.File

@Composable
fun AudioStudioScreen(studioVm: StudioViewModel) {
    val context = LocalContext.current
    val mediaState by studioVm.mediaAssetsState.collectAsStateWithLifecycle()
    val isPlaying by studioVm.voiceAudioEngine.isPlayingAudio.collectAsStateWithLifecycle()
    val playingPath by studioVm.voiceAudioEngine.currentPlayingUrlOrPath.collectAsStateWithLifecycle()

    val audioAssets = (mediaState as? UiState.Success)?.data
        ?.filter { it.assetType == MediaAssetType.AUDIO.name }.orEmpty()

    var mixTitle by remember { mutableStateOf("") }
    var selectedPreset by remember { mutableStateOf("Tranquil Maqam Pad") }
    var durationSec by remember { mutableIntStateOf(15) }
    var selectedVoicePath by remember { mutableStateOf<String?>(null) }
    var voiceVolume by remember { mutableFloatStateOf(1.0f) }
    var musicVolume by remember { mutableFloatStateOf(0.45f) }
    var fadeInSec by remember { mutableFloatStateOf(1.5f) }
    var fadeOutSec by remember { mutableFloatStateOf(2.0f) }
    var trimStartSec by remember { mutableFloatStateOf(0.0f) }
    var trimEndSec by remember { mutableFloatStateOf(0.0f) }

    val presets = listOf(
        "Tranquil Maqam Pad",
        "Desert Wind Drone",
        "Dawn Horizon Ambient",
        "Contemplative Strings Drone"
    )
    val durations = listOf(10, 15, 30, 60, 120)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 980.dp),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            FactWarningNotice(
                text = "Noor WAV Mixer synthesizes royalty-free CC0 ambient harmonic beds offline and mixes them with your voiceover WAVs with real trim, fade-in, fade-out, and volume balance."
            )
        }

        item {
            StudioSectionCard(
                title = "Ambient Soundbed & Multi-Track WAV Mixer",
                subtitle = "Mix synthesized ambient soundscapes with narration voice tracks"
            ) {
                OutlinedTextField(
                    value = mixTitle,
                    onValueChange = { mixTitle = it },
                    label = { Text("Exported Mix Title") },
                    placeholder = { Text("e.g., Golden Age Intro Mix") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("audio_mix_title_input")
                )
                Spacer(modifier = Modifier.height(10.dp))
                ChipOptionSelector(
                    label = "Royalty-Free Ambient Preset (CC0)",
                    options = presets,
                    selected = selectedPreset,
                    onSelect = { selectedPreset = it }
                )
                Spacer(modifier = Modifier.height(10.dp))
                ChipOptionSelector(
                    label = "Output Duration (seconds)",
                    options = durations.map { "${it}s" },
                    selected = "${durationSec}s",
                    onSelect = { label ->
                        durationSec = label.removeSuffix("s").toIntOrNull() ?: 15
                    }
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "Optional Voiceover Track to Mix",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = selectedVoicePath == null,
                        onClick = { selectedVoicePath = null },
                        label = { Text("Music Only") }
                    )
                    audioAssets.filter { it.localPath.endsWith(".wav", ignoreCase = true) }
                        .take(3)
                        .forEach { asset ->
                            FilterChip(
                                selected = selectedVoicePath == asset.localPath,
                                onClick = { selectedVoicePath = asset.localPath },
                                label = { Text(asset.title.take(18)) }
                            )
                        }
                }

                Spacer(modifier = Modifier.height(12.dp))
                Text("Voice Track Volume: ${(voiceVolume * 100).toInt()}%", style = MaterialTheme.typography.labelLarge)
                Slider(
                    value = voiceVolume,
                    onValueChange = { voiceVolume = it },
                    valueRange = 0f..1.5f
                )
                Text("Ambient Music Volume: ${(musicVolume * 100).toInt()}%", style = MaterialTheme.typography.labelLarge)
                Slider(
                    value = musicVolume,
                    onValueChange = { musicVolume = it },
                    valueRange = 0f..1.0f
                )
                Text("Fade In: ${String.format("%.1fs", fadeInSec)} • Fade Out: ${String.format("%.1fs", fadeOutSec)}", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Slider(
                        value = fadeInSec,
                        onValueChange = { fadeInSec = it },
                        valueRange = 0f..5f,
                        modifier = Modifier.weight(1f)
                    )
                    Slider(
                        value = fadeOutSec,
                        onValueChange = { fadeOutSec = it },
                        valueRange = 0f..5f,
                        modifier = Modifier.weight(1f)
                    )
                }
                Text(
                    text = "Voice Trim Offset: Start ${String.format("%.1fs", trimStartSec)} • End ${if (trimEndSec <= trimStartSec) "Full" else String.format("%.1fs", trimEndSec)}",
                    style = MaterialTheme.typography.labelLarge
                )
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Slider(
                        value = trimStartSec,
                        onValueChange = { trimStartSec = it },
                        valueRange = 0f..durationSec.toFloat().coerceAtLeast(1f),
                        modifier = Modifier.weight(1f)
                    )
                    Slider(
                        value = trimEndSec,
                        onValueChange = { trimEndSec = it },
                        valueRange = 0f..durationSec.toFloat().coerceAtLeast(1f),
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))
                Button(
                    onClick = {
                        studioVm.mixAndExportAudio(
                            title = mixTitle,
                            presetName = selectedPreset,
                            durationSec = durationSec,
                            voiceFilePath = selectedVoicePath,
                            voiceVolume = voiceVolume,
                            musicVolume = musicVolume,
                            fadeInSec = fadeInSec,
                            fadeOutSec = fadeOutSec,
                            trimStartSec = trimStartSec,
                            trimEndSec = trimEndSec
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("export_audio_mix_button")
                ) {
                    Icon(Icons.Default.GraphicEq, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Render & Export WAV Mix")
                }
            }
        }

        item {
            StudioSectionCard(
                title = "License & Attribution Record",
                subtitle = "Safe creator distribution metadata"
            ) {
                Text(
                    text = "• Ambient Presets: Synthesized procedurally on-device by Noor DSP Mixer (CC0 Royalty-Free, commercial documentary safe).\n• External Music APIs (Suno/Udio): Optional in Provider Center; check external plan licensing before broadcast.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        item {
            Text(
                text = "Studio Audio Tracks (${audioAssets.size})",
                style = MaterialTheme.typography.titleLarge
            )
        }

        if (audioAssets.isEmpty()) {
            item {
                StudioEmptyState(
                    icon = Icons.Default.LibraryMusic,
                    title = "No Audio Tracks Yet",
                    message = "Render an ambient soundbed mix above or synthesize narration in Voice Studio."
                )
            }
        } else {
            items(audioAssets, key = { it.id }) { track ->
                val isThisPlaying = isPlaying && playingPath == track.localPath
                StudioSectionCard(
                    title = track.title,
                    subtitle = "${track.sourceProvider} • ${track.durationSec}s • ${FileExportHelper.formatBytes(track.sizeBytes)}",
                    headerAction = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = {
                                    if (isThisPlaying) studioVm.voiceAudioEngine.stopAudio()
                                    else studioVm.voiceAudioEngine.playAudio(track.localPath)
                                },
                                modifier = Modifier.testTag("play_audio_${track.id}")
                            ) {
                                Icon(
                                    if (isThisPlaying) Icons.Default.Stop else Icons.Default.PlayArrow,
                                    contentDescription = if (isThisPlaying) "Stop playback" else "Play audio"
                                )
                            }
                            OutlinedButton(
                                onClick = {
                                    val file = File(track.localPath)
                                    if (file.exists()) {
                                        FileExportHelper.shareFile(context, file, "audio/wav", "Share Audio Mix")
                                    }
                                }
                            ) {
                                Icon(Icons.Default.Share, contentDescription = "Share audio")
                            }
                        }
                    }
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "License: ${track.licenseNote}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                }
            }
        }
    }
}
