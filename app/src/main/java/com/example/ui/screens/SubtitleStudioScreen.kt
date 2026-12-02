package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.FileExportHelper
import com.example.data.model.MediaAssetType
import com.example.ui.components.ChipOptionSelector
import com.example.ui.components.FactWarningNotice
import com.example.ui.components.StudioEmptyState
import com.example.ui.components.StudioLoadingBox
import com.example.ui.components.StudioSectionCard
import com.example.ui.viewmodel.StudioViewModel
import com.example.ui.viewmodel.UiState
import java.io.File

@Composable
fun SubtitleStudioScreen(studioVm: StudioViewModel) {
    val context = LocalContext.current
    val cues by studioVm.subtitleCues.collectAsStateWithLifecycle()
    val scriptDraft by studioVm.scriptDraft.collectAsStateWithLifecycle()
    val settings by studioVm.settingsState.collectAsStateWithLifecycle()
    val externalConfigs by studioVm.externalConfigs.collectAsStateWithLifecycle()
    val mediaState by studioVm.mediaAssetsState.collectAsStateWithLifecycle()
    val isTranscribingWhisper by studioVm.isTranscribingWhisper.collectAsStateWithLifecycle()
    val audioAssets = (mediaState as? UiState.Success)?.data
        ?.filter { it.assetType == MediaAssetType.AUDIO.name && File(it.localPath).exists() }
        .orEmpty()
    var selectedAudioId by remember { mutableStateOf("") }
    var whisperLang by remember { mutableStateOf("Auto") }

    var title by remember { mutableStateOf("Documentary Captions") }
    var rawText by remember(scriptDraft) { mutableStateOf(scriptDraft) }
    var secondsPerCue by remember { mutableIntStateOf(4) }
    var targetLanguage by remember { mutableStateOf("Urdu") }
    var fontSize by remember { mutableFloatStateOf(settings.subtitleFontSize.toFloat()) }
    var position by remember { mutableStateOf(settings.subtitlePosition) }
    var isDictating by remember { mutableStateOf(false) }
    var dictationStatus by remember { mutableStateOf<String?>(null) }

    val speechRecognizer = remember(context) {
        if (SpeechRecognizer.isRecognitionAvailable(context)) {
            SpeechRecognizer.createSpeechRecognizer(context)
        } else null
    }

    DisposableEffect(speechRecognizer) {
        onDispose {
            speechRecognizer?.destroy()
        }
    }

    fun startSpeechDictation() {
        val recognizer = speechRecognizer ?: run {
            dictationStatus = "Speech recognition service unavailable on this device."
            return
        }
        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                isDictating = true
                dictationStatus = "Listening... speak clearly into microphone."
            }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {
                isDictating = false
            }
            override fun onError(error: Int) {
                isDictating = false
                dictationStatus = "Dictation stopped (code $error)."
            }
            override fun onResults(results: Bundle?) {
                isDictating = false
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val spoken = matches?.firstOrNull().orEmpty()
                if (spoken.isNotBlank()) {
                    rawText = if (rawText.isBlank()) spoken else "$rawText\n$spoken"
                    studioVm.generateSubtitlesFromText(rawText, secondsPerCue)
                    dictationStatus = "Transcribed dictation into subtitle cues."
                }
            }
            override fun onPartialResults(partialResults: Bundle?) {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
        }
        recognizer.startListening(intent)
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            startSpeechDictation()
        } else {
            dictationStatus = "Microphone permission denied. You can still type or paste narration below."
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 980.dp),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            StudioSectionCard(
                title = "Subtitle & Caption Generator",
                subtitle = "Live microphone dictation, timed cue splitting, AI translation & SRT/VTT export"
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Caption Track Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = rawText,
                    onValueChange = { rawText = it },
                    label = { Text("Transcript / Narration Text") },
                    placeholder = { Text("Paste script or tap Dictate Live to capture speech...") },
                    minLines = 4,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("subtitle_source_input")
                )
                Spacer(modifier = Modifier.height(8.dp))
                ChipOptionSelector(
                    label = "Seconds per Auto-Split Cue",
                    options = listOf("3s", "4s", "6s", "8s"),
                    selected = "${secondsPerCue}s",
                    onSelect = { secondsPerCue = it.removeSuffix("s").toIntOrNull() ?: 4 }
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            if (isDictating) {
                                speechRecognizer?.stopListening()
                                isDictating = false
                            } else {
                                val hasPerm = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.RECORD_AUDIO
                                ) == PackageManager.PERMISSION_GRANTED
                                if (hasPerm) startSpeechDictation()
                                else micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("dictate_subtitles_button")
                    ) {
                        Icon(if (isDictating) Icons.Default.Stop else Icons.Default.Mic, contentDescription = null)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(if (isDictating) "Stop Mic" else "Dictate Live")
                    }
                    Button(
                        onClick = { studioVm.generateSubtitlesFromText(rawText, secondsPerCue) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("auto_generate_cues_button")
                    ) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Generate Cues")
                    }
                }
                if (dictationStatus != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    FactWarningNotice(text = dictationStatus!!)
                }
            }
        }

        item {
            StudioSectionCard(
                title = "Styling, Translation & Export",
                subtitle = "Customize burn-in styling and export industry-standard caption files"
            ) {
                Text("Font Size: ${fontSize.toInt()} sp", style = MaterialTheme.typography.labelLarge)
                Slider(
                    value = fontSize,
                    onValueChange = { fontSize = it },
                    valueRange = 12f..36f
                )
                ChipOptionSelector(
                    label = "Screen Position",
                    options = listOf("BOTTOM", "CENTER", "TOP"),
                    selected = position,
                    onSelect = { position = it }
                )
                Spacer(modifier = Modifier.height(8.dp))
                ChipOptionSelector(
                    label = "Translate Cues To",
                    options = listOf("Urdu", "Hindi", "Arabic", "English"),
                    selected = targetLanguage,
                    onSelect = { targetLanguage = it }
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { studioVm.translateSubtitles(targetLanguage) },
                        enabled = cues.isNotEmpty(),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("translate_subtitles_button")
                    ) {
                        Icon(Icons.Default.Translate, contentDescription = null)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Translate")
                    }
                    Button(
                        onClick = {
                            studioVm.exportSubtitles("SRT", title) { file, mime ->
                                FileExportHelper.shareFile(context, file, mime, "Export SRT Subtitles")
                            }
                        },
                        enabled = cues.isNotEmpty(),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("export_srt_button")
                    ) {
                        Icon(Icons.Default.Save, contentDescription = null)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Export .SRT")
                    }
                    OutlinedButton(
                        onClick = {
                            studioVm.exportSubtitles("VTT", title) { file, mime ->
                                FileExportHelper.shareFile(context, file, mime, "Export WebVTT")
                            }
                        },
                        enabled = cues.isNotEmpty(),
                        modifier = Modifier.testTag("export_vtt_button")
                    ) {
                        Text(".VTT")
                    }
                }
            }
        }

        item {
            val whisperCfg = externalConfigs["cloud_whisper_stt"]
            val whisperReady = whisperCfg != null && whisperCfg.baseUrl.isNotBlank() && whisperCfg.hasApiKey
            StudioSectionCard(
                title = "Cloud Batch Audio Transcription (Whisper)",
                subtitle = if (whisperReady) "Whisper REST multipart SRT ready" else "Waiting for user API key in Provider Center"
            ) {
                if (!whisperReady) {
                    Text(
                        text = "OpenAI Whisper multipart SRT adapter is built in. Add your API key in Provider Center to batch-transcribe saved WAV/MP3 files into timed subtitle cues.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else if (audioAssets.isEmpty()) {
                    Text(
                        text = "No local audio files found yet. Generate or upload audio in Voice Studio or Audio Studio first.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    val activeAudio = audioAssets.firstOrNull { it.id == selectedAudioId } ?: audioAssets.first()
                    ChipOptionSelector(
                        label = "Audio Clip",
                        options = audioAssets.take(10).map { it.title },
                        selected = activeAudio.title,
                        onSelect = { lbl ->
                            audioAssets.firstOrNull { it.title == lbl }?.let { selectedAudioId = it.id }
                        }
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    ChipOptionSelector(
                        label = "Source Language Hint",
                        options = listOf("Auto", "en", "ur", "hi", "ar"),
                        selected = whisperLang,
                        onSelect = { whisperLang = it }
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    if (isTranscribingWhisper) {
                        StudioLoadingBox("Transcribing audio to SRT via Whisper...")
                    } else {
                        Button(
                            onClick = {
                                studioVm.transcribeAudioWithWhisper(
                                    audioPath = activeAudio.localPath,
                                    languageIso = if (whisperLang == "Auto") null else whisperLang
                                )
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Transcribe Audio with Whisper")
                        }
                    }
                }
            }
        }

        item {
            Text("Subtitle Cues (${cues.size})", style = MaterialTheme.typography.titleLarge)
        }

        if (cues.isEmpty()) {
            item {
                StudioEmptyState(
                    icon = Icons.Default.ClosedCaption,
                    title = "No Subtitle Cues Yet",
                    message = "Paste a script or dictate with your microphone, then tap Generate Cues."
                )
            }
        } else {
            items(cues, key = { it.id }) { cue ->
                var cueText by remember(cue.id, cue.text) { mutableStateOf(cue.text) }
                StudioSectionCard(
                    title = "Cue #${cue.index}",
                    subtitle = "${cue.startMs / 1000.0}s → ${cue.endMs / 1000.0}s"
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = cueText,
                            onValueChange = {
                                cueText = it
                                studioVm.updateSubtitleCue(cue.id, it, cue.startMs, cue.endMs)
                            },
                            label = { Text("Caption Line") },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = {
                                    studioVm.updateSubtitleCue(
                                        cue.id,
                                        cueText,
                                        (cue.startMs - 500L).coerceAtLeast(0L),
                                        cue.endMs
                                    )
                                }
                            ) { Text("-0.5s Start") }
                            OutlinedButton(
                                onClick = {
                                    studioVm.updateSubtitleCue(
                                        cue.id,
                                        cueText,
                                        cue.startMs,
                                        cue.endMs + 1000L
                                    )
                                }
                            ) { Text("+1s End") }
                        }
                    }
                }
            }
        }
    }
}
