package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.OpenableColumns
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AddComment
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.BuildConfig
import com.example.data.model.AiChatConversation
import com.example.data.model.AiChatMessageDoc
import com.example.data.remote.OpenAiGptService
import com.example.ui.components.StatusPill
import com.example.ui.navigation.StudioRoutes
import com.example.ui.viewmodel.StudioViewModel

@Composable
fun IslamicAiAssistantScreen(
    studioVm: StudioViewModel,
    onNavigate: (String) -> Unit
) {
    val context = LocalContext.current
    val selectedModel by studioVm.openAiModelState.collectAsStateWithLifecycle()
    val conversations by studioVm.conversationsState.collectAsStateWithLifecycle()
    val activeConvId by studioVm.activeConversationId.collectAsStateWithLifecycle()
    val messages by studioVm.chatMessagesState.collectAsStateWithLifecycle()
    val isSending by studioVm.isSendingGptChat.collectAsStateWithLifecycle()
    val externalConfigs by studioVm.externalConfigs.collectAsStateWithLifecycle()

    val openAiCfg = externalConfigs["cloud_openai_gpt"]
    val isOpenAiConnected = (openAiCfg != null && openAiCfg.hasApiKey) ||
        runCatching { com.example.data.local.ProviderPreferencesStore.isRealApiKey(BuildConfig.OPENAI_API_KEY) }.getOrDefault(false)

    var isListening by remember { mutableStateOf(false) }
    var voiceTargetUpdater by remember { mutableStateOf<((String) -> Unit)?>(null) }

    val recognizer = remember {
        if (SpeechRecognizer.isRecognitionAvailable(context)) {
            SpeechRecognizer.createSpeechRecognizer(context)
        } else null
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { recognizer?.destroy() }
        }
    }

    fun startSpeechDictation(onResultText: (String) -> Unit) {
        if (recognizer == null) return
        voiceTargetUpdater = onResultText
        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) { isListening = true }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() { isListening = false }
            override fun onError(error: Int) { isListening = false }
            override fun onResults(results: Bundle?) {
                isListening = false
                val spoken = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull().orEmpty()
                if (spoken.isNotBlank()) voiceTargetUpdater?.invoke(spoken)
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

    val micPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            voiceTargetUpdater?.let { startSpeechDictation(it) }
        }
    }

    IslamicAiAssistantScreenContent(
        selectedModel = selectedModel,
        isOpenAiConnected = isOpenAiConnected,
        conversations = conversations,
        activeConversationId = activeConvId,
        messages = messages,
        isSending = isSending,
        isListening = isListening,
        onSelectModel = { studioVm.setOpenAiModel(it) },
        onNewChat = { studioVm.createNewAiConversation() },
        onSelectConversation = { studioVm.selectAiConversation(it) },
        onDeleteConversation = { studioVm.deleteAiConversation(it) },
        onClearChat = { studioVm.clearActiveConversationAndStartFresh() },
        onSendMessage = { prompt, attachName, attachExcerpt ->
            studioVm.sendGptAssistantMessage(prompt, attachName, attachExcerpt)
        },
        onSpeakMessage = { text ->
            studioVm.voiceAudioEngine.previewTts(text.take(900), "English", 1.0f, 1.0f)
        },
        onOpenProviders = { onNavigate(StudioRoutes.PROVIDERS) },
        onRequestDictation = { onSpoken ->
            voiceTargetUpdater = onSpoken
            val hasPerm = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            if (hasPerm) {
                startSpeechDictation(onSpoken)
            } else {
                micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun IslamicAiAssistantScreenContent(
    selectedModel: String,
    isOpenAiConnected: Boolean,
    conversations: List<AiChatConversation>,
    activeConversationId: String?,
    messages: List<AiChatMessageDoc>,
    isSending: Boolean,
    isListening: Boolean,
    onSelectModel: (String) -> Unit,
    onNewChat: () -> Unit,
    onSelectConversation: (String) -> Unit,
    onDeleteConversation: (String) -> Unit,
    onClearChat: () -> Unit,
    onSendMessage: (prompt: String, attachmentName: String?, attachmentExcerpt: String?) -> Unit,
    onSpeakMessage: (String) -> Unit,
    onOpenProviders: () -> Unit,
    onRequestDictation: ((String) -> Unit) -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    var promptInput by remember { mutableStateOf("") }
    var attachedFileName by remember { mutableStateOf<String?>(null) }
    var attachedFileExcerpt by remember { mutableStateOf<String?>(null) }
    var showHistorySheet by remember { mutableStateOf(false) }
    var historyQuery by remember { mutableStateOf("") }

    val docPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            var displayName = "attached_document.txt"
            context.contentResolver.query(uri, null, null, null, null)?.use { c ->
                val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0 && c.moveToFirst()) displayName = c.getString(idx)
            }
            val textContent = runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { reader ->
                    reader.readText().take(3500)
                }
            }.getOrNull().orEmpty()
            attachedFileName = displayName
            attachedFileExcerpt = textContent.ifBlank {
                "Binary or unreadable file attached ($displayName). Respond based on filename/context."
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 980.dp)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Header + Model Selector + New Chat + History
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Default.SmartToy,
                            contentDescription = "Islamic Studio AI Assistant",
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Column {
                            Text(
                                text = "ISLAMIC STUDIO AI ASSISTANT",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Quran, Hadith, History & Creator Prompts",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        IconButton(
                            onClick = { showHistorySheet = true },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("ai_history_button")
                        ) {
                            Icon(Icons.Default.History, contentDescription = "Conversation history")
                        }
                        IconButton(
                            onClick = onNewChat,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("ai_new_chat_button")
                        ) {
                            Icon(Icons.Default.AddComment, contentDescription = "Start new conversation")
                        }
                    }
                }

                // Model selector & OpenAI status
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OpenAiGptService.AVAILABLE_MODELS.forEach { modelId ->
                        FilterChip(
                            selected = selectedModel == modelId,
                            onClick = { onSelectModel(modelId) },
                            label = { Text(modelId) },
                            modifier = Modifier.testTag("ai_model_chip_$modelId")
                        )
                    }
                    if (!isOpenAiConnected) {
                        AssistChip(
                            onClick = onOpenProviders,
                            leadingIcon = {
                                Icon(Icons.Default.Hub, contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                            label = { Text("Add OpenAI Key") },
                            modifier = Modifier.testTag("ai_connect_openai_chip")
                        )
                    } else {
                        StatusPill(
                            text = "OpenAI Connected",
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
            }
        }

        // Messages stream
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .testTag("ai_messages_list"),
            contentPadding = PaddingValues(vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (messages.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Assalamu Alaikum — Ask anything in English, Urdu, Hindi, or Arabic",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Mention references like 'Bukhari 2812' or 'Quran 2:255' to attach live-verified archives into your GPT / Firebase AI answer.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf(
                                    "Explain Bukhari 2812 & context",
                                    "Compare Tafsir of Ayat al-Kursi (Quran 2:255)",
                                    "Write a 60s Hindi Islamic Reel script on Sabr"
                                ).forEach { starter ->
                                    AssistChip(
                                        onClick = { promptInput = starter },
                                        label = { Text(starter) }
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                items(messages, key = { it.id.ifBlank { "${it.role}_${it.content.hashCode()}" } }) { msg ->
                    val isUser = msg.role.equals("USER", ignoreCase = true)
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = if (isUser) Alignment.CenterEnd else Alignment.CenterStart
                    ) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = if (isUser) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.widthIn(max = 680.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (isUser) "You" else msg.modelUsed.ifBlank { "Islamic Studio AI" },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Bold
                                    )
                                    if (!isUser) {
                                        Row {
                                            IconButton(
                                                onClick = { onSpeakMessage(msg.content) },
                                                modifier = Modifier.size(48.dp)
                                            ) {
                                                Icon(Icons.Default.RecordVoiceOver, contentDescription = "Read response aloud")
                                            }
                                            IconButton(
                                                onClick = { clipboard.setText(AnnotatedString(msg.content)) },
                                                modifier = Modifier.size(48.dp)
                                            ) {
                                                Icon(Icons.Default.ContentCopy, contentDescription = "Copy response")
                                            }
                                        }
                                    }
                                }

                                if (!msg.attachmentName.isNullOrBlank()) {
                                    StatusPill(
                                        text = "Attached: ${msg.attachmentName}",
                                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                }

                                Text(
                                    text = msg.content,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (isUser) MaterialTheme.colorScheme.onPrimaryContainer
                                    else MaterialTheme.colorScheme.onSurface
                                )

                                if (msg.citationsText.isNotBlank()) {
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        msg.citationsText.split("|")
                                            .map { it.trim() }
                                            .filter { it.isNotBlank() }
                                            .forEach { badge ->
                                                StatusPill(
                                                    text = badge,
                                                    containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                                    contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                                                )
                                            }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (isSending) {
                item {
                    Row(
                        modifier = Modifier.padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Text(
                            text = "Retrieving live Quran/Hadith references & generating answer...",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Attachment chip preview if present
        if (attachedFileName != null) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.secondaryContainer
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Attached: $attachedFileName",
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = {
                            attachedFileName = null
                            attachedFileExcerpt = null
                        },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Remove attachment")
                    }
                }
            }
        }

        // Composer Row (Attach, Mic, Clear, Input, Send)
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surfaceContainer
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = promptInput,
                    onValueChange = { promptInput = it },
                    placeholder = { Text("Ask a question, paste text, or cite Hadith/Ayah...") },
                    minLines = 1,
                    maxLines = 4,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ai_prompt_input")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        IconButton(
                            onClick = { docPicker.launch(arrayOf("text/*", "application/json", "application/pdf")) },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("ai_attach_file_button")
                        ) {
                            Icon(Icons.Default.AttachFile, contentDescription = "Attach text or script file")
                        }
                        IconButton(
                            onClick = {
                                onRequestDictation { spoken ->
                                    promptInput = if (promptInput.isBlank()) spoken else "$promptInput $spoken"
                                }
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("ai_mic_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Mic,
                                contentDescription = if (isListening) "Listening to voice" else "Voice input",
                                tint = if (isListening) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                            )
                        }
                        IconButton(
                            onClick = onClearChat,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("ai_clear_chat_button")
                        ) {
                            Icon(Icons.Default.DeleteSweep, contentDescription = "Clear chat and start fresh")
                        }
                    }

                    IconButton(
                        onClick = {
                            if (promptInput.isNotBlank() && !isSending) {
                                val text = promptInput
                                val fName = attachedFileName
                                val fExcerpt = attachedFileExcerpt
                                promptInput = ""
                                attachedFileName = null
                                attachedFileExcerpt = null
                                onSendMessage(text, fName, fExcerpt)
                            }
                        },
                        enabled = promptInput.isNotBlank() && !isSending,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("ai_send_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = "Send prompt to Islamic Studio AI",
                            tint = if (promptInput.isNotBlank() && !isSending) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }

    if (showHistorySheet) {
        val filteredHistory = conversations.filter {
            historyQuery.isBlank() ||
                it.title.contains(historyQuery, ignoreCase = true) ||
                it.lastMessagePreview.contains(historyQuery, ignoreCase = true)
        }
        ModalBottomSheet(onDismissRequest = { showHistorySheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Chat History (${conversations.size})",
                        style = MaterialTheme.typography.titleLarge
                    )
                    OutlinedButton(onClick = {
                        onNewChat()
                        showHistorySheet = false
                    }) {
                        Text("New Chat")
                    }
                }

                OutlinedTextField(
                    value = historyQuery,
                    onValueChange = { historyQuery = it },
                    label = { Text("Search conversations") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(340.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (filteredHistory.isEmpty()) {
                        item {
                            Text(
                                text = "No saved conversations match your filter.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        items(filteredHistory, key = { it.id }) { conv ->
                            val isSelected = conv.id == activeConversationId
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (isSelected) MaterialTheme.colorScheme.primaryContainer
                                else MaterialTheme.colorScheme.surfaceContainerHigh,
                                onClick = {
                                    onSelectConversation(conv.id)
                                    showHistorySheet = false
                                }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = conv.title.ifBlank { "Conversation" },
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${conv.modelId} • ${conv.lastMessagePreview}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    IconButton(
                                        onClick = { onDeleteConversation(conv.id) },
                                        modifier = Modifier.size(48.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.Delete,
                                            contentDescription = "Delete conversation",
                                            tint = MaterialTheme.colorScheme.error
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                TextButton(
                    onClick = { showHistorySheet = false },
                    modifier = Modifier.align(Alignment.End)
                ) {
                    Text("Close")
                }
            }
        }
    }
}
