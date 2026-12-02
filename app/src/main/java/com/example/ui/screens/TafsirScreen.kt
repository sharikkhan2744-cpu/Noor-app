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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.NoteAdd
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.NoteCategory
import com.example.ui.components.ChipOptionSelector
import com.example.ui.components.FactWarningNotice
import com.example.ui.components.StudioEmptyState
import com.example.ui.components.StudioErrorBanner
import com.example.ui.components.StudioLoadingBox
import com.example.ui.components.StudioSectionCard
import com.example.ui.theme.AmiriArabicFontFamily
import com.example.ui.viewmodel.IslamicLibraryViewModel
import com.example.ui.viewmodel.UiState

@Composable
fun TafsirScreen(islamicVm: IslamicLibraryViewModel) {
    val surahList by islamicVm.surahList.collectAsStateWithLifecycle()
    val activeSurah by islamicVm.activeSurah.collectAsStateWithLifecycle()
    val ayahsState by islamicVm.ayahsState.collectAsStateWithLifecycle()
    val tafsirEditions by islamicVm.tafsirEditions.collectAsStateWithLifecycle()
    val selectedTafsir by islamicVm.selectedTafsir.collectAsStateWithLifecycle()

    var keywordFilter by remember { mutableStateOf("") }

    LaunchedEffect(surahList, activeSurah) {
        if (activeSurah == null && surahList.isNotEmpty()) {
            islamicVm.openSurah(surahList.first())
        }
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
                text = "Quran & Tafsir Separation: The revealed Arabic Quran text (Mushaf al-Uthmani) is always shown distinctly above classical scholarly exegesis (Tafsir Ibn Kathir, Tabari, Qurtubi, Jalalayn, Muyassar)."
            )
        }

        item {
            StudioSectionCard(
                title = "Classical Tafsir Reader",
                subtitle = "Source: ${selectedTafsir.label}"
            ) {
                ChipOptionSelector(
                    label = "Tafsir Resource",
                    options = tafsirEditions.map { it.label },
                    selected = selectedTafsir.label,
                    onSelect = { lbl ->
                        tafsirEditions.firstOrNull { it.label == lbl }
                            ?.let { islamicVm.setTafsir(it) }
                    }
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text("Select Surah", style = MaterialTheme.typography.labelLarge)
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    surahList.take(30).forEach { s ->
                        FilterChip(
                            selected = activeSurah?.number == s.number,
                            onClick = { islamicVm.openSurah(s) },
                            label = { Text("${s.number}. ${s.englishName}") }
                        )
                    }
                    if (surahList.size > 30) {
                        val restCommon = surahList.filter { it.number in listOf(36, 55, 67, 78, 87, 93, 97, 103, 108, 109, 112, 113, 114) }
                        restCommon.forEach { s ->
                            FilterChip(
                                selected = activeSurah?.number == s.number,
                                onClick = { islamicVm.openSurah(s) },
                                label = { Text("${s.number}. ${s.englishName}") }
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = keywordFilter,
                    onValueChange = { keywordFilter = it },
                    label = { Text("Filter verses or Tafsir commentary by keyword") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tafsir_keyword_filter")
                )
            }
        }

        when (val st = ayahsState) {
            is UiState.Loading -> item { StudioLoadingBox("Loading classical Tafsir commentary...") }
            is UiState.Error -> item {
                StudioErrorBanner(
                    message = st.message,
                    onRetry = { activeSurah?.let { islamicVm.openSurah(it) } }
                )
            }
            is UiState.Success -> {
                val filtered = st.data.filter { a ->
                    keywordFilter.isBlank() ||
                        a.tafsirText.contains(keywordFilter, ignoreCase = true) ||
                        a.translationText.contains(keywordFilter, ignoreCase = true) ||
                        a.numberInSurah.toString() == keywordFilter.trim()
                }
                if (filtered.isEmpty()) {
                    item {
                        StudioEmptyState(
                            icon = Icons.Default.MenuBook,
                            title = "No Tafsir Entries",
                            message = "Choose another Surah or clear the keyword filter."
                        )
                    }
                } else {
                    items(filtered, key = { "taf_${it.globalNumber}" }) { ayah ->
                        StudioSectionCard(
                            title = "${ayah.surahName} • Ayah ${ayah.surahNumber}:${ayah.numberInSurah}",
                            subtitle = "Juz ${ayah.juz} • Page ${ayah.page} • Source: ${selectedTafsir.label}",
                            headerAction = {
                                OutlinedButton(
                                    onClick = {
                                        islamicVm.savePersonalNote(
                                            title = "Tafsir ${ayah.surahNumber}:${ayah.numberInSurah}",
                                            category = NoteCategory.TAFSIR,
                                            referenceKey = "${ayah.surahNumber}:${ayah.numberInSurah}",
                                            content = "${ayah.arabicText}\n\nTafsir (${selectedTafsir.label}):\n${ayah.tafsirText}"
                                        )
                                    }
                                ) {
                                    Icon(Icons.Default.NoteAdd, contentDescription = "Save Tafsir note")
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Note")
                                }
                            }
                        ) {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                shape = MaterialTheme.shapes.medium,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(
                                        text = "ORIGINAL QURAN TEXT",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                                        Text(
                                            text = ayah.arabicText,
                                            fontFamily = AmiriArabicFontFamily,
                                            fontSize = 22.sp,
                                            lineHeight = 36.sp,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                    if (ayah.translationText.isNotBlank()) {
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(ayah.translationText, style = MaterialTheme.typography.bodyMedium)
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            HorizontalDivider()
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = "TAFSIR COMMENTARY — ${selectedTafsir.label.uppercase()}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.secondary,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            val tafText = ayah.tafsirText.ifBlank {
                                "Commentary not indexed in this concise edition for verse ${ayah.surahNumber}:${ayah.numberInSurah}; switch to Tafsir Ibn Kathir or Tabari above for verse-level notes."
                            }
                            if (selectedTafsir.language.equals("Arabic", true) || selectedTafsir.language.equals("Urdu", true)) {
                                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                                    Text(
                                        text = tafText,
                                        fontFamily = AmiriArabicFontFamily,
                                        fontSize = 18.sp,
                                        lineHeight = 30.sp,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            } else {
                                Text(tafText, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            }
        }
    }
}
