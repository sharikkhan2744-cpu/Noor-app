package com.example.ui.screens

import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.HistoryEdu
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.NoteAdd
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.data.model.NoteCategory
import com.example.ui.components.FactWarningNotice
import com.example.ui.components.StatusPill
import com.example.ui.components.StudioEmptyState
import com.example.ui.components.StudioErrorBanner
import com.example.ui.components.StudioLoadingBox
import com.example.ui.components.StudioSectionCard
import com.example.ui.navigation.StudioRoutes
import com.example.ui.viewmodel.IslamicLibraryViewModel
import com.example.ui.viewmodel.StudioViewModel
import com.example.ui.viewmodel.UiState

@Composable
fun IslamicHistoryScreen(
    islamicVm: IslamicLibraryViewModel,
    studioVm: StudioViewModel,
    onNavigate: (String) -> Unit
) {
    val topics = islamicVm.historicalTopics
    val dossierState by islamicVm.historicalDossierState.collectAsStateWithLifecycle()
    val historicalMaps by islamicVm.historicalMaps.collectAsStateWithLifecycle()
    val encyclopediaSummary by islamicVm.encyclopediaSummary.collectAsStateWithLifecycle()
    val isLoadingArchive by islamicVm.isLoadingArchive.collectAsStateWithLifecycle()

    var selectedCategory by remember { mutableStateOf("All") }
    var customTopic by remember { mutableStateOf("") }

    val categories = listOf("All", "Battles", "Treaties", "Political Fitnah", "Dynasties", "Sahaba")
    val filteredTopics = topics.filter {
        selectedCategory == "All" || it.category == selectedCategory
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 980.dp),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            FactWarningNotice(
                text = "Historiography Standard: Classical historical chronicles (Tarikh), differing scholarly viewpoints, and disputed political events (such as Jamal & Siffin) are explicitly separated from established religious rulings."
            )
        }

        item {
            StudioSectionCard(
                title = "Islamic History, Battles & Sahaba",
                subtitle = "Structured dossiers separating Date, Participants, Causes, Primary Sources & Disputed Points"
            ) {
                OutlinedTextField(
                    value = customTopic,
                    onValueChange = { customTopic = it },
                    label = { Text("Research Any Islamic Historical Event, Dynasty, or Companion") },
                    placeholder = { Text("e.g., Conquest of Makkah, Salahuddin Ayyubi, Al-Quds") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("history_custom_topic_input")
                )
                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = {
                        if (customTopic.isNotBlank()) {
                            islamicVm.analyzeHistoricalTopic(customTopic.trim())
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("analyze_history_button")
                ) {
                    Icon(Icons.Default.Search, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Generate Historical Dossier")
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    categories.forEach { cat ->
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = { selectedCategory = cat },
                            label = { Text(cat) }
                        )
                    }
                }
            }
        }

        item {
            Text("Curated Historical Timeline & Biographies", style = MaterialTheme.typography.titleMedium)
        }

        items(filteredTopics, key = { it.id }) { item ->
            StudioSectionCard(
                title = item.title,
                subtitle = "${item.eraLabel} • ${item.hijriOrYear}",
                headerAction = {
                    Button(
                        onClick = {
                            customTopic = item.title
                            islamicVm.analyzeHistoricalTopic(item.title, item.wikiTopic, item.mapQuery)
                        },
                        modifier = Modifier.testTag("inspect_history_${item.id}")
                    ) {
                        Text("Inspect")
                    }
                }
            ) {
                StatusPill(
                    text = item.category,
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(item.summary, style = MaterialTheme.typography.bodySmall)
            }
        }

        if (isLoadingArchive) {
            item { StudioLoadingBox("Fetching historical encyclopedia summary & Wikimedia maps...") }
        }

        encyclopediaSummary?.let { summary ->
            item {
                StudioSectionCard(
                    title = "Historical Archive: ${summary.title}",
                    subtitle = "Wikipedia REST API Reference"
                ) {
                    Text(summary.extract, style = MaterialTheme.typography.bodyMedium)
                    if (summary.sourceUrl.isNotBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(summary.sourceUrl, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                    }
                }
            }
        }

        if (historicalMaps.isNotEmpty()) {
            item {
                StudioSectionCard(title = "Verified Historical Maps (${historicalMaps.size})") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        historicalMaps.take(3).forEach { mapItem ->
                            AsyncImage(
                                model = mapItem.imageUrl,
                                contentDescription = mapItem.title,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(145.dp)
                                    .clip(RoundedCornerShape(12.dp)),
                                contentScale = ContentScale.Crop
                            )
                            Text(mapItem.title, style = MaterialTheme.typography.titleSmall)
                            Text("License: ${mapItem.licenseName} • ${mapItem.attribution}", style = MaterialTheme.typography.labelSmall)
                            OutlinedButton(
                                onClick = { islamicVm.downloadHistoricalMapToStudio(mapItem) },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Default.Download, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Save Map to Studio Media")
                            }
                        }
                    }
                }
            }
        }

        when (val st = dossierState) {
            null -> item {
                StudioEmptyState(
                    icon = Icons.Default.HistoryEdu,
                    title = "Select Any Event or Dynasty Above",
                    message = "Structured dossiers display confirmed historical facts separately from differing interpretations and disputed points."
                )
            }
            is UiState.Loading -> item {
                StudioLoadingBox("Synthesizing historical dossier via Gemini 3.8 Flash...")
            }
            is UiState.Error -> item {
                StudioErrorBanner(st.message)
            }
            is UiState.Success -> {
                val d = st.data
                item {
                    StudioSectionCard(
                        title = "Historical Dossier: ${d.topic}",
                        subtitle = d.dateAndEra
                    ) {
                        Text("Key Participants", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        Text(d.participants.joinToString(", ").ifBlank { "Various historical groups" }, style = MaterialTheme.typography.bodyMedium)
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("Causes & Context", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        Text(d.causesAndContext, style = MaterialTheme.typography.bodyMedium)
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("Political & Social Background", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        Text(d.politicalBackground, style = MaterialTheme.typography.bodyMedium)
                        Spacer(modifier = Modifier.height(8.dp))
                        HorizontalDivider()
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("Primary Historical Sources", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.secondary)
                        d.primarySources.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("Confirmed Historical Facts", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.secondary)
                        d.confirmedHistoricalFacts.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("Differing Scholarly / Historiographical Interpretations", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.tertiary)
                        d.differentInterpretations.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("Disputed or Uncertain Reports", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.error)
                        d.disputedOrUncertainPoints.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    islamicVm.savePersonalNote(
                                        title = d.topic,
                                        category = NoteCategory.HISTORY,
                                        referenceKey = d.dateAndEra,
                                        content = "${d.causesAndContext}\n\nSources:\n${d.primarySources.joinToString("\n")}"
                                    )
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.NoteAdd, contentDescription = null)
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Save Note")
                            }
                            Button(
                                onClick = {
                                    studioVm.updateScriptDraft("${d.topic} (${d.dateAndEra})\n\n${d.causesAndContext}\n\n${d.politicalBackground}")
                                    studioVm.generateDocumentary(
                                        topic = "${d.topic} (${d.dateAndEra})",
                                        durationMinutes = 10,
                                        language = studioVm.settingsState.value.language,
                                        islamicMode = true
                                    )
                                    onNavigate(StudioRoutes.DOCUMENTARY)
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.MovieCreation, contentDescription = null)
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Send to Documentary")
                            }
                        }
                    }
                }
            }
        }
    }
}
