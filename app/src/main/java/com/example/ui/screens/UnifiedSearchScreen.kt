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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.components.StudioEmptyState
import com.example.ui.components.StudioSectionCard
import com.example.ui.navigation.StudioRoutes
import com.example.ui.theme.AmiriArabicFontFamily
import com.example.ui.viewmodel.IslamicLibraryViewModel
import com.example.ui.viewmodel.StudioViewModel
import com.example.ui.viewmodel.UiState

@Composable
fun UnifiedSearchScreen(
    islamicVm: IslamicLibraryViewModel,
    studioVm: StudioViewModel,
    onNavigate: (String) -> Unit
) {
    val surahList by islamicVm.surahList.collectAsStateWithLifecycle()
    val quranResults by islamicVm.quranSearchResults.collectAsStateWithLifecycle()
    val hadithItemsState by islamicVm.hadithItems.collectAsStateWithLifecycle()
    val bookmarks by islamicVm.bookmarks.collectAsStateWithLifecycle()
    val notes by islamicVm.personalNotes.collectAsStateWithLifecycle()
    val projectsState by studioVm.projectsState.collectAsStateWithLifecycle()

    var query by remember { mutableStateOf("") }
    var scopeFilter by remember { mutableStateOf("ALL") }

    val q = query.trim()

    val matchedSurahs = if (q.isBlank()) emptyList() else surahList.filter {
        it.englishName.contains(q, true) || it.englishNameTranslation.contains(q, true) || it.arabicName.contains(q)
    }
    val matchedHadiths = if (q.isBlank()) emptyList() else (hadithItemsState as? UiState.Success)?.data.orEmpty().filter {
        it.englishText.contains(q, true) || it.urduText.contains(q, true) || it.arabicText.contains(q) || it.referenceText.contains(q, true)
    }
    val matchedHistory = if (q.isBlank()) emptyList() else islamicVm.historicalTopics.filter {
        it.title.contains(q, true) || it.summary.contains(q, true) || it.eraLabel.contains(q, true)
    }
    val matchedBookmarks = if (q.isBlank()) emptyList() else bookmarks.filter {
        it.collectionName.contains(q, true) || it.translationText.contains(q, true) || it.referenceKey.contains(q, true)
    }
    val matchedNotes = if (q.isBlank()) emptyList() else notes.filter {
        it.title.contains(q, true) || it.content.contains(q, true) || it.referenceKey.contains(q, true)
    }
    val matchedProjects = if (q.isBlank()) emptyList() else (projectsState as? UiState.Success)?.data.orEmpty().filter {
        it.title.contains(q, true) || it.scriptText.contains(q, true)
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 980.dp),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            StudioSectionCard(
                title = "Unified Global Search",
                subtitle = "Search Quran, Tafsir, Hadith, Islamic History, Notes, Bookmarks & Projects"
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text("Enter Arabic, English, Urdu, or Hindi keyword") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("unified_search_input")
                )
                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = {
                        if (q.isNotBlank()) {
                            islamicVm.searchQuran(q)
                            islamicVm.searchHadithsLocallyOrInCurrent(q)
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("unified_search_submit_button")
                ) {
                    Icon(Icons.Default.Search, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Search Quran API & Local Workspace")
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf("ALL", "QURAN", "HADITH", "HISTORY", "NOTES", "BOOKMARKS", "PROJECTS").forEach { tag ->
                        FilterChip(
                            selected = scopeFilter == tag,
                            onClick = { scopeFilter = tag },
                            label = { Text(tag) }
                        )
                    }
                }
            }
        }

        if (q.isBlank()) {
            item {
                StudioEmptyState(
                    icon = Icons.Default.Search,
                    title = "Search Across Islamic Studio AI",
                    message = "Type a keyword (e.g., Mercy, Badr, Al-Fatihah, Intention, Cordoba) and tap Search."
                )
            }
        } else {
            if ((scopeFilter == "ALL" || scopeFilter == "QURAN") && (matchedSurahs.isNotEmpty() || quranResults.isNotEmpty())) {
                item { Text("Quran Matches (${matchedSurahs.size + quranResults.size})", style = MaterialTheme.typography.titleMedium) }
                items(matchedSurahs.take(8), key = { "qs_${it.number}" }) { surah ->
                    StudioSectionCard(
                        title = "${surah.number}. ${surah.englishName} (${surah.englishNameTranslation})",
                        subtitle = "${surah.revelationType} • ${surah.numberOfAyahs} Ayahs",
                        headerAction = {
                            OutlinedButton(onClick = {
                                islamicVm.openSurah(surah)
                                onNavigate(StudioRoutes.QURAN)
                            }) { Text("Open") }
                        }
                    ) {
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                            Text(surah.arabicName, fontFamily = AmiriArabicFontFamily, fontSize = 20.sp)
                        }
                    }
                }
                items(quranResults.take(12), key = { "qa_${it.surahNumber}_${it.numberInSurah}" }) { ayah ->
                    StudioSectionCard(
                        title = "${ayah.surahName} ${ayah.surahNumber}:${ayah.numberInSurah}",
                        subtitle = ayah.translationEdition,
                        headerAction = {
                            OutlinedButton(onClick = {
                                surahList.firstOrNull { it.number == ayah.surahNumber }?.let { islamicVm.openSurah(it) }
                                onNavigate(StudioRoutes.QURAN)
                            }) { Text("Read") }
                        }
                    ) {
                        Text(ayah.translationText, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }

            if ((scopeFilter == "ALL" || scopeFilter == "HADITH") && matchedHadiths.isNotEmpty()) {
                item { Text("Hadith Matches (${matchedHadiths.size})", style = MaterialTheme.typography.titleMedium) }
                items(matchedHadiths.take(10), key = { "qh_${it.collectionId}_${it.hadithNumber}" }) { h ->
                    StudioSectionCard(
                        title = h.referenceText,
                        subtitle = h.gradeText,
                        headerAction = {
                            OutlinedButton(onClick = { onNavigate(StudioRoutes.HADITH) }) { Text("Hadith") }
                        }
                    ) {
                        Text(h.englishText.take(240), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }

            if ((scopeFilter == "ALL" || scopeFilter == "HISTORY") && matchedHistory.isNotEmpty()) {
                item { Text("Islamic History Matches (${matchedHistory.size})", style = MaterialTheme.typography.titleMedium) }
                items(matchedHistory, key = { "his_${it.id}" }) { t ->
                    StudioSectionCard(
                        title = t.title,
                        subtitle = "${t.eraLabel} • ${t.hijriOrYear}",
                        headerAction = {
                            OutlinedButton(onClick = {
                                islamicVm.analyzeHistoricalTopic(t.title, t.wikiTopic, t.mapQuery)
                                onNavigate(StudioRoutes.HISTORY)
                            }) { Text("Explore") }
                        }
                    ) {
                        Text(t.summary, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }

            if ((scopeFilter == "ALL" || scopeFilter == "NOTES") && matchedNotes.isNotEmpty()) {
                item { Text("Personal Notes (${matchedNotes.size})", style = MaterialTheme.typography.titleMedium) }
                items(matchedNotes, key = { "note_${it.id}" }) { n ->
                    StudioSectionCard(
                        title = n.title,
                        subtitle = "${n.category} • ${n.referenceKey}",
                        headerAction = {
                            OutlinedButton(onClick = { onNavigate(StudioRoutes.PROJECTS) }) { Text("Open Notes") }
                        }
                    ) {
                        Text(n.content.take(220), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }

            if ((scopeFilter == "ALL" || scopeFilter == "BOOKMARKS") && matchedBookmarks.isNotEmpty()) {
                item { Text("Bookmarks (${matchedBookmarks.size})", style = MaterialTheme.typography.titleMedium) }
                items(matchedBookmarks, key = { "bm_${it.id}" }) { b ->
                    StudioSectionCard(
                        title = "${b.collectionName} (${b.referenceKey})",
                        subtitle = b.sourceName
                    ) {
                        Text(b.translationText.take(220), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }

            if ((scopeFilter == "ALL" || scopeFilter == "PROJECTS") && matchedProjects.isNotEmpty()) {
                item { Text("Studio Projects (${matchedProjects.size})", style = MaterialTheme.typography.titleMedium) }
                items(matchedProjects, key = { "pr_${it.id}" }) { p ->
                    StudioSectionCard(
                        title = p.title,
                        subtitle = "${p.projectType} • ${p.status}",
                        headerAction = {
                            OutlinedButton(onClick = {
                                studioVm.selectProject(p.id)
                                onNavigate(StudioRoutes.PROJECTS)
                            }) { Text("Open") }
                        }
                    ) {
                        Text(p.scriptText.take(180), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}
