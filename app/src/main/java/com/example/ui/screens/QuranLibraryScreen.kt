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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.NoteAdd
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.FileExportHelper
import com.example.data.model.BookmarkItemType
import com.example.data.model.NoteCategory
import com.example.data.model.QuranAyahItem
import com.example.data.model.QuranNavMode
import com.example.data.model.SurahSummary
import com.example.ui.components.ChipOptionSelector
import com.example.ui.components.StudioEmptyState
import com.example.ui.components.StudioErrorBanner
import com.example.ui.components.StudioLoadingBox
import com.example.ui.components.StudioSectionCard
import com.example.ui.theme.AmiriArabicFontFamily
import com.example.ui.viewmodel.IslamicLibraryViewModel
import com.example.ui.viewmodel.UiState

@Composable
fun QuranLibraryScreen(islamicVm: IslamicLibraryViewModel) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    val surahList by islamicVm.surahList.collectAsStateWithLifecycle()
    val activeSurah by islamicVm.activeSurah.collectAsStateWithLifecycle()
    val navMode by islamicVm.navMode.collectAsStateWithLifecycle()
    val activeDivisionNumber by islamicVm.activeDivisionNumber.collectAsStateWithLifecycle()
    val ayahsState by islamicVm.ayahsState.collectAsStateWithLifecycle()
    val searchResults by islamicVm.quranSearchResults.collectAsStateWithLifecycle()
    val selectedTranslation by islamicVm.selectedTranslation.collectAsStateWithLifecycle()
    val tafsirEditions by islamicVm.tafsirEditions.collectAsStateWithLifecycle()
    val selectedTafsir by islamicVm.selectedTafsir.collectAsStateWithLifecycle()
    val selectedReciter by islamicVm.selectedReciter.collectAsStateWithLifecycle()
    val repeatAyah by islamicVm.repeatAyah.collectAsStateWithLifecycle()
    val repeatSurah by islamicVm.repeatSurah.collectAsStateWithLifecycle()
    val repeatRange by islamicVm.repeatRange.collectAsStateWithLifecycle()
    val playbackSpeed by islamicVm.playbackSpeed.collectAsStateWithLifecycle()
    val playingAyah by islamicVm.playingAyahNumber.collectAsStateWithLifecycle()
    val isDownloading by islamicVm.isDownloadingSurah.collectAsStateWithLifecycle()
    val bookmarks by islamicVm.bookmarks.collectAsStateWithLifecycle()

    var searchQuery by remember { mutableStateOf("") }
    var divisionNumberText by remember { mutableStateOf("1") }
    var showTransliteration by remember { mutableStateOf(true) }
    var showTafsirMap by remember { mutableStateOf<Map<Int, Boolean>>(emptyMap()) }
    var viewingSurah by remember { mutableStateOf<SurahSummary?>(null) }
    var rangeFromText by remember { mutableStateOf("1") }
    var rangeToText by remember { mutableStateOf("7") }
    var noteAyahTarget by remember { mutableStateOf<QuranAyahItem?>(null) }
    var noteContentText by remember { mutableStateOf("") }

    val currentSurah = viewingSurah ?: activeSurah
    val isReaderActive = currentSurah != null || activeDivisionNumber != null

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 980.dp),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (!isReaderActive) {
            item {
                StudioSectionCard(
                    title = "Al-Quran Al-Kareem (114 Surahs)",
                    subtitle = "Surah, Juz, Manzil, Ruku & Page navigation with Transliteration, Tafsir & Audio"
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        QuranNavMode.entries.forEach { mode ->
                            FilterChip(
                                selected = navMode == mode,
                                onClick = {
                                    islamicVm.setNavMode(mode)
                                    divisionNumberText = "1"
                                },
                                label = { Text("${mode.label} (1–${mode.maxCount})") },
                                modifier = Modifier.testTag("quran_mode_${mode.name}")
                            )
                        }
                    }

                    if (navMode != QuranNavMode.SURAH) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = divisionNumberText,
                                onValueChange = { divisionNumberText = it.filter { ch -> ch.isDigit() } },
                                label = { Text("${navMode.label} # (1–${navMode.maxCount})") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.weight(1f)
                            )
                            Button(
                                onClick = {
                                    val num = divisionNumberText.toIntOrNull()?.coerceIn(1, navMode.maxCount) ?: 1
                                    islamicVm.loadDivision(navMode, num)
                                },
                                modifier = Modifier.testTag("quran_load_division_button")
                            ) {
                                Text("Open ${navMode.label}")
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            (1..minOf(15, navMode.maxCount)).forEach { n ->
                                OutlinedButton(onClick = {
                                    divisionNumberText = n.toString()
                                    islamicVm.loadDivision(navMode, n)
                                }) {
                                    Text("${navMode.label} $n")
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        label = { Text("Search Surah name, number, Arabic, or translation keyword") },
                        singleLine = true,
                        trailingIcon = {
                            IconButton(onClick = { islamicVm.searchQuran(searchQuery) }) {
                                Icon(Icons.Default.Search, contentDescription = "Search Quran")
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("quran_search_input")
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    ChipOptionSelector(
                        label = "Translation (English / Urdu / Hindi)",
                        options = islamicVm.translationEditions.map { it.label },
                        selected = selectedTranslation.label,
                        onSelect = { lbl ->
                            islamicVm.translationEditions.firstOrNull { it.label == lbl }
                                ?.let { islamicVm.setTranslation(it) }
                        }
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    ChipOptionSelector(
                        label = "Tafsir",
                        options = tafsirEditions.map { it.label },
                        selected = selectedTafsir.label,
                        onSelect = { lbl ->
                            tafsirEditions.firstOrNull { it.label == lbl }
                                ?.let { islamicVm.setTafsir(it) }
                        }
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    ChipOptionSelector(
                        label = "Reciter",
                        options = islamicVm.reciters.map { it.name },
                        selected = selectedReciter.name,
                        onSelect = { name ->
                            islamicVm.reciters.firstOrNull { it.name == name }
                                ?.let { islamicVm.setReciter(it) }
                        }
                    )
                }
            }

            if (searchQuery.isNotBlank() && searchResults.isNotEmpty()) {
                item {
                    Text("Ayah Search Matches (${searchResults.size})", style = MaterialTheme.typography.titleMedium)
                }
                items(searchResults.take(20), key = { "srch_${it.surahNumber}_${it.numberInSurah}" }) { ayah ->
                    StudioSectionCard(
                        title = "${ayah.surahName} • Ayah ${ayah.surahNumber}:${ayah.numberInSurah}",
                        subtitle = ayah.translationEdition
                    ) {
                        if (ayah.arabicText.isNotBlank()) {
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                                Text(
                                    text = ayah.arabicText,
                                    fontFamily = AmiriArabicFontFamily,
                                    fontSize = 20.sp,
                                    lineHeight = 32.sp,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                        }
                        Text(ayah.translationText, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }

            val filteredSurahs = surahList.filter {
                searchQuery.isBlank() ||
                    it.englishName.contains(searchQuery, ignoreCase = true) ||
                    it.englishNameTranslation.contains(searchQuery, ignoreCase = true) ||
                    it.arabicName.contains(searchQuery) ||
                    it.number.toString() == searchQuery.trim()
            }

            if (filteredSurahs.isEmpty()) {
                item {
                    StudioLoadingBox("Loading 114 Surahs from AlQuran.cloud...")
                }
            } else if (navMode == QuranNavMode.SURAH) {
                items(filteredSurahs, key = { it.number }) { surah ->
                    StudioSectionCard(
                        title = "${surah.number}. ${surah.englishName} (${surah.englishNameTranslation})",
                        subtitle = "${surah.revelationType} • ${surah.numberOfAyahs} Ayahs • ${if (surah.isDownloadedOffline) "Saved Offline" else "Online"}",
                        headerAction = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (surah.isDownloadedOffline) {
                                    IconButton(onClick = { islamicVm.deleteOfflineSurah(surah.number) }) {
                                        Icon(Icons.Default.DeleteOutline, contentDescription = "Delete offline Surah")
                                    }
                                } else {
                                    IconButton(
                                        onClick = { islamicVm.downloadSurahOffline(surah) },
                                        enabled = !isDownloading
                                    ) {
                                        Icon(Icons.Default.CloudDownload, contentDescription = "Download Surah offline")
                                    }
                                }
                                Button(
                                    onClick = {
                                        viewingSurah = surah
                                        islamicVm.openSurah(surah)
                                    },
                                    modifier = Modifier.testTag("open_surah_${surah.number}")
                                ) {
                                    Text("Read")
                                }
                            }
                        }
                    ) {
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                            Text(
                                text = surah.arabicName,
                                fontFamily = AmiriArabicFontFamily,
                                fontSize = 22.sp,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        } else {
            item {
                val readerTitle = if (currentSurah != null) {
                    "${currentSurah.number}. ${currentSurah.englishName}"
                } else {
                    "${navMode.label} ${activeDivisionNumber ?: 1}"
                }
                val readerSubtitle = if (currentSurah != null) {
                    "${currentSurah.revelationType} • ${currentSurah.numberOfAyahs} Ayahs • ${selectedReciter.name}"
                } else {
                    "${selectedTranslation.label} • ${selectedReciter.name}"
                }

                StudioSectionCard(
                    title = readerTitle,
                    subtitle = readerSubtitle,
                    headerAction = {
                        OutlinedButton(
                            onClick = {
                                viewingSurah = null
                                islamicVm.clearActiveQuranSelection()
                            },
                            modifier = Modifier.testTag("back_to_surah_list_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Index")
                        }
                    }
                ) {
                    if (currentSurah != null) {
                        val isPlayingFullSurah = playingAyah == -currentSurah.number
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Button(
                                onClick = {
                                    if (isPlayingFullSurah) islamicVm.stopRecitation()
                                    else islamicVm.playSurahFullRecitation(currentSurah)
                                },
                                modifier = Modifier.testTag("play_full_surah_button")
                            ) {
                                Icon(
                                    if (isPlayingFullSurah) Icons.Default.Stop else Icons.Default.PlayArrow,
                                    contentDescription = null
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (isPlayingFullSurah) "Stop Full Surah" else "Play Full Surah")
                            }
                            if (currentSurah.isDownloadedOffline) {
                                Icon(Icons.Default.CloudDone, contentDescription = "Offline available", tint = MaterialTheme.colorScheme.secondary)
                                Text("Offline Ready", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.secondary)
                            } else {
                                OutlinedButton(
                                    onClick = { islamicVm.downloadSurahOffline(currentSurah) },
                                    enabled = !isDownloading
                                ) {
                                    Icon(Icons.Default.CloudDownload, contentDescription = null)
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(if (isDownloading) "Saving..." else "Offline")
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilterChip(
                            selected = showTransliteration,
                            onClick = { showTransliteration = !showTransliteration },
                            label = { Text("Transliteration") }
                        )
                        FilterChip(
                            selected = repeatAyah,
                            onClick = { islamicVm.toggleRepeatAyah() },
                            leadingIcon = { Icon(Icons.Default.RepeatOne, contentDescription = null) },
                            label = { Text("Repeat Ayah") }
                        )
                        FilterChip(
                            selected = repeatSurah,
                            onClick = { islamicVm.toggleRepeatSurah() },
                            leadingIcon = { Icon(Icons.Default.Repeat, contentDescription = null) },
                            label = { Text("Repeat Surah") }
                        )
                    }

                    val loadedAyahs = (ayahsState as? UiState.Success)?.data.orEmpty()
                    if (loadedAyahs.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = rangeFromText,
                                onValueChange = { rangeFromText = it.filter { c -> c.isDigit() } },
                                label = { Text("From") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = rangeToText,
                                onValueChange = { rangeToText = it.filter { c -> c.isDigit() } },
                                label = { Text("To") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.weight(1f)
                            )
                            if (repeatRange != null) {
                                Button(onClick = { islamicVm.stopRecitation() }) {
                                    Text("Stop Loop")
                                }
                            } else {
                                OutlinedButton(onClick = {
                                    val from = rangeFromText.toIntOrNull() ?: 1
                                    val to = rangeToText.toIntOrNull() ?: loadedAyahs.size
                                    islamicVm.playAyahRange(from, to, loadedAyahs)
                                }) {
                                    Text("Loop Range")
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    ChipOptionSelector(
                        label = "Recitation Speed",
                        options = listOf("0.75x", "1.0x", "1.25x", "1.5x"),
                        selected = "${playbackSpeed}x",
                        onSelect = { sp ->
                            islamicVm.setPlaybackSpeed(sp.removeSuffix("x").toFloatOrNull() ?: 1.0f)
                        }
                    )
                }
            }

            when (val st = ayahsState) {
                is UiState.Loading -> item { StudioLoadingBox("Fetching Ayahs, Transliteration, Translation & Tafsir...") }
                is UiState.Error -> item {
                    StudioErrorBanner(
                        message = st.message,
                        onRetry = {
                            if (currentSurah != null) islamicVm.openSurah(currentSurah)
                            else activeDivisionNumber?.let { islamicVm.loadDivision(navMode, it) }
                        }
                    )
                }
                is UiState.Success -> {
                    val ayahs = st.data
                    if (ayahs.isEmpty()) {
                        item {
                            StudioEmptyState(
                                icon = Icons.Default.MenuBook,
                                title = "No Ayahs Loaded",
                                message = "Tap Retry to fetch verses."
                            )
                        }
                    } else {
                        items(ayahs, key = { it.globalNumber }) { ayah ->
                            val isPlayingThis = playingAyah == ayah.numberInSurah
                            val key = "${ayah.surahNumber}:${ayah.numberInSurah}"
                            val isBookmarked = bookmarks.any {
                                it.itemType == BookmarkItemType.QURAN_AYAH.name && it.referenceKey == key
                            }
                            val showTafsir = showTafsirMap[ayah.numberInSurah] == true
                            val divInfo = if (ayah.juz > 0) " • Juz ${ayah.juz} • Page ${ayah.page} • Ruku ${ayah.ruku}" else ""

                            StudioSectionCard(
                                title = "Ayah ${ayah.surahNumber}:${ayah.numberInSurah}",
                                subtitle = "${ayah.translationEdition}$divInfo",
                                headerAction = {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        IconButton(onClick = {
                                            if (isPlayingThis) islamicVm.stopRecitation()
                                            else islamicVm.playAyahRecitation(ayah, ayahs)
                                        }) {
                                            Icon(
                                                if (isPlayingThis) Icons.Default.Stop else Icons.Default.PlayArrow,
                                                contentDescription = "Play or stop Ayah recitation"
                                            )
                                        }
                                        IconButton(onClick = { islamicVm.toggleBookmarkAyah(ayah) }) {
                                            Icon(
                                                if (isBookmarked) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                                                contentDescription = "Bookmark Ayah",
                                                tint = if (isBookmarked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        IconButton(onClick = {
                                            noteAyahTarget = ayah
                                            noteContentText = "${ayah.arabicText}\n\n${ayah.translationText}"
                                        }) {
                                            Icon(Icons.Default.NoteAdd, contentDescription = "Add personal note")
                                        }
                                        IconButton(onClick = {
                                            clipboard.setText(AnnotatedString("${ayah.arabicText}\n\n${ayah.translationText} (${ayah.surahNumber}:${ayah.numberInSurah})"))
                                        }) {
                                            Icon(Icons.Default.ContentCopy, contentDescription = "Copy Ayah")
                                        }
                                        IconButton(onClick = {
                                            FileExportHelper.shareText(
                                                context,
                                                "Quran ${ayah.surahNumber}:${ayah.numberInSurah}",
                                                "${ayah.arabicText}\n\n${ayah.translationText}\n— Quran ${ayah.surahNumber}:${ayah.numberInSurah}"
                                            )
                                        }) {
                                            Icon(Icons.Default.Share, contentDescription = "Share Ayah")
                                        }
                                    }
                                }
                            ) {
                                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                                    Text(
                                        text = ayah.arabicText,
                                        fontFamily = AmiriArabicFontFamily,
                                        fontSize = 24.sp,
                                        lineHeight = 40.sp,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                                if (showTransliteration && ayah.transliterationText.isNotBlank()) {
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = ayah.transliterationText,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontStyle = FontStyle.Italic,
                                        color = MaterialTheme.colorScheme.secondary
                                    )
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = ayah.translationText,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                if (ayah.tafsirText.isNotBlank()) {
                                    Spacer(modifier = Modifier.height(8.dp))
                                    OutlinedButton(
                                        onClick = {
                                            showTafsirMap = showTafsirMap + (ayah.numberInSurah to !showTafsir)
                                        }
                                    ) {
                                        Text(if (showTafsir) "Hide Tafsir" else "Read Tafsir (${ayah.tafsirEdition})")
                                    }
                                    if (showTafsir) {
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(
                                            text = ayah.tafsirText,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            fontWeight = FontWeight.Normal
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (noteAyahTarget != null) {
        val target = noteAyahTarget!!
        AlertDialog(
            onDismissRequest = { noteAyahTarget = null },
            title = { Text("Save Note — Quran ${target.surahNumber}:${target.numberInSurah}") },
            text = {
                OutlinedTextField(
                    value = noteContentText,
                    onValueChange = { noteContentText = it },
                    label = { Text("Personal Study Note") },
                    minLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    islamicVm.savePersonalNote(
                        title = "Quran ${target.surahName} ${target.surahNumber}:${target.numberInSurah}",
                        category = NoteCategory.QURAN,
                        referenceKey = "${target.surahNumber}:${target.numberInSurah}",
                        content = noteContentText
                    )
                    noteAyahTarget = null
                }) { Text("Save Note") }
            },
            dismissButton = {
                TextButton(onClick = { noteAyahTarget = null }) { Text("Cancel") }
            }
        )
    }
}
