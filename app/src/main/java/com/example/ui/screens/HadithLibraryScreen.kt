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
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.LibraryBooks
import androidx.compose.material.icons.filled.NoteAdd
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Tag
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.FileExportHelper
import com.example.data.model.BookmarkItemType
import com.example.data.model.HadithItem
import com.example.data.model.NoteCategory
import com.example.ui.components.FactWarningNotice
import com.example.ui.components.StatusPill
import com.example.ui.components.StudioEmptyState
import com.example.ui.components.StudioErrorBanner
import com.example.ui.components.StudioLoadingBox
import com.example.ui.components.StudioSectionCard
import com.example.ui.theme.AmiriArabicFontFamily
import com.example.ui.viewmodel.IslamicLibraryViewModel
import com.example.ui.viewmodel.UiState

@Composable
fun HadithLibraryScreen(islamicVm: IslamicLibraryViewModel) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    val collections = islamicVm.hadithCollections
    val selectedCollection by islamicVm.selectedCollection.collectAsStateWithLifecycle()
    val sectionsState by islamicVm.hadithSections.collectAsStateWithLifecycle()
    val itemsState by islamicVm.hadithItems.collectAsStateWithLifecycle()
    val hindiOverrides by islamicVm.hadithHindiOverrides.collectAsStateWithLifecycle()
    val translatingKey by islamicVm.translatingHadithKey.collectAsStateWithLifecycle()
    val downloadedBookIds by islamicVm.downloadedHadithBookIds.collectAsStateWithLifecycle()
    val isDownloading by islamicVm.isDownloadingHadith.collectAsStateWithLifecycle()
    val bookmarks by islamicVm.bookmarks.collectAsStateWithLifecycle()

    var selectedSectionNum by remember(selectedCollection.id) { mutableStateOf("1") }
    var searchQuery by remember { mutableStateOf("") }
    var directNumberQuery by remember { mutableStateOf("") }
    var noteHadithTarget by remember { mutableStateOf<HadithItem?>(null) }
    var noteContentText by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 980.dp),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            FactWarningNotice(
                text = "Authentic Hadith Archive (9 Collections — Six Major Books + Musnad Ahmad + Muwatta Malik + 40 Nawawi): Grades come strictly from verified source editions. Musnad Ahmad serves classical Arabic text from api.hadith.gading.dev."
            )
        }

        item {
            StudioSectionCard(
                title = "Select Hadith Collection",
                subtitle = "Direct # Lookup, Hindi keyword assist (e.g. नमाज़ -> prayer) & TTS audio"
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    collections.forEach { col ->
                        FilterChip(
                            selected = selectedCollection.id == col.id,
                            onClick = { islamicVm.selectHadithCollection(col) },
                            label = {
                                Text(
                                    if (col.id in downloadedBookIds) "${col.title} (Offline)"
                                    else col.title
                                )
                            },
                            modifier = Modifier.testTag("hadith_col_${col.id}")
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = directNumberQuery,
                        onValueChange = { directNumberQuery = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Direct # in ${selectedCollection.title}") },
                        placeholder = { Text("e.g. 2812") },
                        singleLine = true,
                        leadingIcon = { Icon(Icons.Default.Tag, contentDescription = null) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("hadith_direct_number_input")
                    )
                    Button(
                        onClick = {
                            val num = directNumberQuery.toIntOrNull() ?: 0
                            islamicVm.lookupHadithByNumber(selectedCollection.id, num)
                        },
                        enabled = directNumberQuery.isNotBlank(),
                        modifier = Modifier.testTag("hadith_direct_lookup_button")
                    ) {
                        Text("Lookup")
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    label = { Text("Search keyword, Hindi term (नमाज़, रोज़ा), or 'Bukhari 2812'") },
                    singleLine = true,
                    trailingIcon = {
                        IconButton(onClick = { islamicVm.searchHadithsLocallyOrInCurrent(searchQuery) }) {
                            Icon(Icons.Default.Search, contentDescription = "Search Hadiths")
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("hadith_search_input")
                )

                when (val secSt = sectionsState) {
                    is UiState.Loading -> {
                        Spacer(modifier = Modifier.height(8.dp))
                        StudioLoadingBox("Loading chapters for ${selectedCollection.title}...")
                    }
                    is UiState.Error -> {
                        Spacer(modifier = Modifier.height(8.dp))
                        StudioErrorBanner(
                            message = secSt.message,
                            onRetry = { islamicVm.selectHadithCollection(selectedCollection) }
                        )
                    }
                    is UiState.Success -> {
                        if (secSt.data.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Text("Chapters / Books", style = MaterialTheme.typography.labelLarge)
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                secSt.data.take(40).forEach { sec ->
                                    FilterChip(
                                        selected = selectedSectionNum == sec.sectionNumber,
                                        onClick = {
                                            selectedSectionNum = sec.sectionNumber
                                            islamicVm.loadHadithSection(selectedCollection, sec.sectionNumber)
                                        },
                                        label = { Text("${sec.sectionNumber}. ${sec.title.take(26)}") }
                                    )
                                }
                            }
                        }
                    }
                }

                val currentItems = (itemsState as? UiState.Success)?.data.orEmpty()
                if (currentItems.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = { islamicVm.downloadCurrentHadithsOffline(selectedCollection, currentItems) },
                        enabled = !isDownloading,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("download_hadith_section_button")
                    ) {
                        Icon(Icons.Default.CloudDownload, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isDownloading) "Saving Offline..." else "Save Loaded Chapter Offline (${currentItems.size} Hadiths)")
                    }
                }
            }
        }

        when (val st = itemsState) {
            is UiState.Loading -> item { StudioLoadingBox("Loading Hadiths (Arabic, English, Urdu)...") }
            is UiState.Error -> item {
                StudioErrorBanner(
                    message = st.message,
                    onRetry = { islamicVm.loadHadithSection(selectedCollection, selectedSectionNum) }
                )
            }
            is UiState.Success -> {
                if (st.data.isEmpty()) {
                    item {
                        StudioEmptyState(
                            icon = Icons.Default.LibraryBooks,
                            title = "No Hadiths Displayed",
                            message = "Choose a chapter above or clear search filters."
                        )
                    }
                } else {
                    items(st.data, key = { "${it.collectionId}_${it.hadithNumber}" }) { hadith ->
                        val bmKey = "${hadith.collectionId}_${hadith.hadithNumber}"
                        val hindiKey = "${hadith.collectionId}:${hadith.hadithNumber}"
                        val hindiText = hindiOverrides[hindiKey] ?: hadith.hindiStudyText
                        val isTranslatingThis = translatingKey == hindiKey
                        val isBookmarked = bookmarks.any {
                            it.itemType == BookmarkItemType.HADITH.name && it.referenceKey == bmKey
                        }
                        StudioSectionCard(
                            title = hadith.referenceText,
                            subtitle = hadith.chapterTitle.ifBlank { hadith.collectionTitle },
                            headerAction = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(onClick = {
                                        islamicVm.audioEngine.previewTts(
                                            hadith.englishText.ifBlank { hadith.arabicText },
                                            if (hadith.englishText.isNotBlank()) "English" else "Arabic",
                                            1.0f,
                                            1.0f
                                        )
                                    }) {
                                        Icon(Icons.Default.RecordVoiceOver, contentDescription = "Read Hadith aloud")
                                    }
                                    IconButton(onClick = { islamicVm.toggleBookmarkHadith(hadith) }) {
                                        Icon(
                                            if (isBookmarked) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                                            contentDescription = "Bookmark Hadith",
                                            tint = if (isBookmarked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    IconButton(onClick = {
                                        noteHadithTarget = hadith
                                        noteContentText = "${hadith.referenceText}\n\n${hadith.englishText}\nGrade: ${hadith.gradeText}"
                                    }) {
                                        Icon(Icons.Default.NoteAdd, contentDescription = "Add Hadith note")
                                    }
                                    IconButton(onClick = {
                                        clipboard.setText(
                                            AnnotatedString("${hadith.referenceText}\n\n${hadith.arabicText}\n\n${hadith.englishText}\n\nGrade: ${hadith.gradeText}")
                                        )
                                    }) {
                                        Icon(Icons.Default.ContentCopy, contentDescription = "Copy Hadith")
                                    }
                                    IconButton(onClick = {
                                        FileExportHelper.shareText(
                                            context,
                                            hadith.referenceText,
                                            "${hadith.referenceText}\n\n${hadith.arabicText}\n\n${hadith.englishText}\n\nGrade: ${hadith.gradeText}"
                                        )
                                    }) {
                                        Icon(Icons.Default.Share, contentDescription = "Share Hadith")
                                    }
                                }
                            }
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                StatusPill(
                                    text = hadith.gradeText,
                                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                                if (hadith.arabicText.isNotBlank()) {
                                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                                        Text(
                                            text = hadith.arabicText,
                                            fontFamily = AmiriArabicFontFamily,
                                            fontSize = 21.sp,
                                            lineHeight = 35.sp,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                }
                                if (hadith.englishText.isNotBlank()) {
                                    Text(hadith.englishText, style = MaterialTheme.typography.bodyLarge)
                                }
                                if (hadith.urduText.isNotBlank()) {
                                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                                        Text(
                                            text = hadith.urduText,
                                            fontFamily = AmiriArabicFontFamily,
                                            fontSize = 18.sp,
                                            lineHeight = 30.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                }
                                if (hindiText.isNotBlank()) {
                                    Surface(
                                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        shape = MaterialTheme.shapes.medium,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(12.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Text(
                                                text = "Hindi Study Translation (AI rendered from Arabic/English — not a classical edition):",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.secondary
                                            )
                                            Text(hindiText, style = MaterialTheme.typography.bodyMedium)
                                            Spacer(modifier = Modifier.height(6.dp))
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                OutlinedButton(
                                                    onClick = { islamicVm.speakHadithText(hindiText, "Hindi") }
                                                ) {
                                                    Icon(Icons.Default.RecordVoiceOver, contentDescription = null)
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Text("Listen (Hindi)")
                                                }
                                                TextButton(
                                                    onClick = { islamicVm.stopSpeakingHadith() }
                                                ) {
                                                    Icon(Icons.Default.Stop, contentDescription = null)
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Text("Stop")
                                                }
                                            }
                                        }
                                    }
                                } else {
                                    OutlinedButton(
                                        onClick = { islamicVm.translateHadithToHindiOnDemand(hadith) },
                                        enabled = !isTranslatingThis
                                    ) {
                                        Icon(Icons.Default.Translate, contentDescription = null)
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(if (isTranslatingThis) "Translating to Hindi..." else "Translate to Hindi (Study)")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (noteHadithTarget != null) {
        val target = noteHadithTarget!!
        AlertDialog(
            onDismissRequest = { noteHadithTarget = null },
            title = { Text("Save Note — ${target.referenceText}") },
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
                        title = target.referenceText,
                        category = NoteCategory.HADITH,
                        referenceKey = "${target.collectionId}_${target.hadithNumber}",
                        content = noteContentText
                    )
                    noteHadithTarget = null
                }) { Text("Save Note") }
            },
            dismissButton = {
                TextButton(onClick = { noteHadithTarget = null }) { Text("Cancel") }
            }
        )
    }
}
