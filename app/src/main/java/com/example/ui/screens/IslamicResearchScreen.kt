package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.core.FileExportHelper
import com.example.ui.components.FactWarningNotice
import com.example.ui.components.StatusPill
import com.example.ui.components.StudioEmptyState
import com.example.ui.components.StudioErrorBanner
import com.example.ui.components.StudioLoadingBox
import com.example.ui.components.StudioSectionCard
import com.example.ui.viewmodel.IslamicLibraryViewModel
import com.example.ui.viewmodel.UiState

@Composable
fun IslamicResearchScreen(islamicVm: IslamicLibraryViewModel) {
    val context = LocalContext.current
    val researchState by islamicVm.researchState.collectAsStateWithLifecycle()
    val historicalMaps by islamicVm.historicalMaps.collectAsStateWithLifecycle()
    val encyclopediaSummary by islamicVm.encyclopediaSummary.collectAsStateWithLifecycle()
    val isLoadingArchive by islamicVm.isLoadingArchive.collectAsStateWithLifecycle()
    val chatMessages by islamicVm.aiChatMessages.collectAsStateWithLifecycle()
    val isSendingChat by islamicVm.isSendingAiChat.collectAsStateWithLifecycle()

    var question by remember { mutableStateOf("") }
    var chatInput by remember { mutableStateOf("") }
    var archiveTopic by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 980.dp),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Image(
                painter = painterResource(id = R.drawable.img_islamic_archive_banner_1795355150833),
                contentDescription = "Islamic Research Archive Banner",
                modifier = Modifier
                    .fillMaxWidth()
                    .height(140.dp)
                    .clip(RoundedCornerShape(18.dp)),
                contentScale = ContentScale.Crop
            )
        }

        item {
            FactWarningNotice(
                text = "Strict Epistemic Sourcing Policy: Quran, Sahih Hadith, Other Hadith, Historical Reports, Scholarly Opinions, Unverified Reports, and Disputed Interpretations are strictly separated. Educational guidance only — not a formal fatwa."
            )
        }

        item {
            StudioSectionCard(
                title = "Interactive Islamic AI Research Assistant",
                subtitle = "Ask questions citing Quran, Sunnah, Classical Tafsir & Ikhtilaf (Educational only)"
            ) {
                if (chatMessages.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        chatMessages.takeLast(8).forEach { msg ->
                            Surface(
                                color = if (msg.isUser) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(
                                        text = if (msg.isUser) "Your Question" else "Islamic AI Research Assistant",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = if (msg.isUser) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.primary
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(msg.text, style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                }
                OutlinedTextField(
                    value = chatInput,
                    onValueChange = { chatInput = it },
                    label = { Text("Ask any Quran, Hadith, Fiqh Ikhtilaf, or Seerah question") },
                    placeholder = { Text("e.g., Compare scholarly opinions on Qunut with primary evidence") },
                    minLines = 2,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("islamic_ai_chat_input")
                )
                Spacer(modifier = Modifier.height(8.dp))
                Button(
                    onClick = {
                        islamicVm.sendIslamicAiMessage(chatInput)
                        chatInput = ""
                    },
                    enabled = !isSendingChat && chatInput.isNotBlank(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("send_islamic_ai_chat_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (isSendingChat) "Synthesizing Referenced Answer..." else "Ask Multi-Source AI Assistant")
                }
            }
        }

        item {
            StudioSectionCard(
                title = "7-Tier Structured Research Dossier",
                subtitle = "Ask a Quran, Hadith, Seerah, or Islamic history research question"
            ) {
                OutlinedTextField(
                    value = question,
                    onValueChange = { question = it },
                    label = { Text("Research Question or Topic") },
                    placeholder = { Text("e.g., What do Quran and authentic Hadith say about the Treaty of Hudaybiyyah?") },
                    minLines = 3,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("research_question_input")
                )
                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = { islamicVm.submitIslamicResearch(question) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("run_islamic_research_button")
                ) {
                    Icon(Icons.Default.Search, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Run 7-Tier Scholarly Research")
                }
            }
        }

        item {
            StudioSectionCard(
                title = "Historical Maps & Encyclopedia Archives",
                subtitle = "Verified Wikimedia Commons maps (with CC/PD licenses) & Wikipedia REST summaries"
            ) {
                OutlinedTextField(
                    value = archiveTopic,
                    onValueChange = { archiveTopic = it },
                    label = { Text("Historical Place, Dynasty, or Event") },
                    placeholder = { Text("e.g., Cordoba, Baghdad, Samarkand, Alhambra") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("historical_archive_input")
                )
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedButton(
                    onClick = {
                        islamicVm.fetchHistoricalContextAndMaps(archiveTopic.ifBlank { question })
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("fetch_historical_archives_button")
                ) {
                    Icon(Icons.Default.Public, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Fetch Historical Context & Maps")
                }
                if (isLoadingArchive) {
                    Spacer(modifier = Modifier.height(10.dp))
                    StudioLoadingBox("Querying Wikimedia Commons & Wikipedia archives...")
                }
                encyclopediaSummary?.let { summary ->
                    Spacer(modifier = Modifier.height(12.dp))
                    HorizontalDivider()
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(summary.title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(summary.extract, style = MaterialTheme.typography.bodyMedium)
                    if (summary.sourceUrl.isNotBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Source: Wikipedia REST API • ${summary.sourceUrl}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                }
                if (historicalMaps.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    HorizontalDivider()
                    Spacer(modifier = Modifier.height(10.dp))
                    Text("Historical Maps Found (${historicalMaps.size})", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(8.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        historicalMaps.forEach { mapItem ->
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                AsyncImage(
                                    model = mapItem.imageUrl,
                                    contentDescription = mapItem.title,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(150.dp)
                                        .clip(RoundedCornerShape(12.dp)),
                                    contentScale = ContentScale.Crop
                                )
                                Text(mapItem.title, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = "License: ${mapItem.licenseName} • ${mapItem.attribution}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                OutlinedButton(
                                    onClick = { islamicVm.downloadHistoricalMapToStudio(mapItem) },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Default.Download, contentDescription = null)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Save Map to Studio Media Library")
                                }
                            }
                        }
                    }
                }
            }
        }

        when (val st = researchState) {
            null -> item {
                StudioEmptyState(
                    icon = Icons.Default.Book,
                    title = "Ready for Scholarly Research",
                    message = "Results organize evidence cleanly into 7 separated verification tiers for documentary accuracy."
                )
            }
            is UiState.Loading -> item {
                StudioLoadingBox("Synthesizing 7-tier scholarly classification via Gemini 3.8 Flash...")
            }
            is UiState.Error -> item {
                StudioErrorBanner(
                    message = st.message,
                    onRetry = { islamicVm.submitIslamicResearch(question) }
                )
            }
            is UiState.Success -> {
                val res = st.data
                item {
                    StudioSectionCard(
                        title = "Verification Summary",
                        subtitle = res.question,
                        headerAction = {
                            OutlinedButton(onClick = {
                                val report = buildString {
                                    appendLine("Research Topic: ${res.question}")
                                    appendLine("Status: ${res.verificationStatus}")
                                    appendLine("\n1. Quran:\n${res.quranSection.joinToString("\n")}")
                                    appendLine("\n2. Sahih Hadith:\n${res.sahihHadithSection.joinToString("\n")}")
                                    appendLine("\n3. Other Hadith & Grades:\n${res.otherHadithSection.joinToString("\n")}")
                                    appendLine("\n4. Historical Reports:\n${res.historicalReportsSection.joinToString("\n")}")
                                    appendLine("\n5. Scholarly Opinions:\n${res.scholarlyOpinionsSection.joinToString("\n")}")
                                    appendLine("\n6. Unverified Reports:\n${res.unverifiedReportsSection.joinToString("\n")}")
                                    appendLine("\n7. Disputed Interpretations:\n${res.disputedInterpretationsSection.joinToString("\n")}")
                                    appendLine("\nNotes: ${res.authenticityNotes}")
                                }
                                FileExportHelper.shareText(context, "Islamic Research Report", report)
                            }) {
                                Icon(Icons.Default.Share, contentDescription = null)
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Share")
                            }
                        }
                    ) {
                        StatusPill(
                            text = res.verificationStatus,
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        if (res.authenticityNotes.isNotBlank()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(res.authenticityNotes, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }

                val tiers = listOf(
                    "1. Quranic Verses (Ayat)" to res.quranSection,
                    "2. Sahih Hadith (Authentic)" to res.sahihHadithSection,
                    "3. Other Hadith & Explicit Grades" to res.otherHadithSection,
                    "4. Historical Reports (Tarikh)" to res.historicalReportsSection,
                    "5. Scholarly Opinions (Fiqh / Tafsir)" to res.scholarlyOpinionsSection,
                    "6. Unverified or Weak Reports" to res.unverifiedReportsSection,
                    "7. Disputed Interpretations" to res.disputedInterpretationsSection
                )
                tiers.forEach { (tierTitle, lines) ->
                    item {
                        StudioSectionCard(title = tierTitle) {
                            if (lines.isEmpty()) {
                                Text(
                                    text = "No entries recorded in this category for this query.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    lines.forEach { entry ->
                                        Text("• $entry", style = MaterialTheme.typography.bodyMedium)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
