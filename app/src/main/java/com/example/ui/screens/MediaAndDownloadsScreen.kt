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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PermMedia
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.core.FileExportHelper
import com.example.data.model.MediaAsset
import com.example.data.model.MediaAssetType
import com.example.ui.components.FactWarningNotice
import com.example.ui.components.StudioEmptyState
import com.example.ui.components.StudioErrorBanner
import com.example.ui.components.StudioLoadingBox
import com.example.ui.components.StudioSectionCard
import com.example.ui.viewmodel.IslamicLibraryViewModel
import com.example.ui.viewmodel.StudioViewModel
import com.example.ui.viewmodel.UiState
import java.io.File

@Composable
fun MediaLibraryScreen(studioVm: StudioViewModel) {
    val context = LocalContext.current
    val mediaState by studioVm.mediaAssetsState.collectAsStateWithLifecycle()
    val exports by studioVm.exportsState.collectAsStateWithLifecycle()

    var filterType by remember { mutableStateOf("ALL") }
    var searchQuery by remember { mutableStateOf("") }
    var renameTarget by remember { mutableStateOf<MediaAsset?>(null) }
    var renameText by remember { mutableStateOf("") }
    var deleteTarget by remember { mutableStateOf<MediaAsset?>(null) }

    val localBytes = remember(mediaState) { FileExportHelper.calculateLocalStorageBytes(context) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 980.dp),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            StudioSectionCard(
                title = "Media & Export Library",
                subtitle = "On-device media usage: ${FileExportHelper.formatBytes(localBytes)} • ${exports.size} completed exports"
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    label = { Text("Search assets by title or provider") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("media_search_input")
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    (listOf("ALL") + MediaAssetType.entries.map { it.name }).forEach { type ->
                        FilterChip(
                            selected = filterType == type,
                            onClick = { filterType = type },
                            label = { Text(type) }
                        )
                    }
                }
            }
        }

        when (val st = mediaState) {
            is UiState.Loading -> item { StudioLoadingBox("Loading Media Library...") }
            is UiState.Error -> item { StudioErrorBanner(st.message) }
            is UiState.Success -> {
                val filtered = st.data.filter { asset ->
                    val matchesType = filterType == "ALL" || asset.assetType == filterType
                    val matchesSearch = searchQuery.isBlank() ||
                        asset.title.contains(searchQuery, ignoreCase = true) ||
                        asset.sourceProvider.contains(searchQuery, ignoreCase = true)
                    matchesType && matchesSearch
                }
                if (filtered.isEmpty()) {
                    item {
                        StudioEmptyState(
                            icon = Icons.Default.PermMedia,
                            title = "No Media Assets Found",
                            message = "Generated images, MP4 renders, voiceovers, mixes, scripts, and SRT/VTT captions appear here automatically."
                        )
                    }
                } else {
                    items(filtered, key = { it.id }) { asset ->
                        val localFile = File(asset.localPath)
                        StudioSectionCard(
                            title = asset.title,
                            subtitle = "${asset.assetType} • ${asset.sourceProvider} • ${FileExportHelper.formatBytes(asset.sizeBytes)}",
                            headerAction = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(onClick = {
                                        renameTarget = asset
                                        renameText = asset.title
                                    }) {
                                        Icon(Icons.Default.Edit, contentDescription = "Rename asset")
                                    }
                                    if (localFile.exists()) {
                                        IconButton(onClick = {
                                            FileExportHelper.shareFile(context, localFile, asset.mimeType, "Share ${asset.title}")
                                        }) {
                                            Icon(Icons.Default.Share, contentDescription = "Export or share file")
                                        }
                                    }
                                    IconButton(onClick = { deleteTarget = asset }) {
                                        Icon(Icons.Default.Delete, contentDescription = "Delete asset", tint = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                if (asset.assetType == MediaAssetType.IMAGE.name && localFile.exists()) {
                                    AsyncImage(
                                        model = localFile,
                                        contentDescription = asset.title,
                                        modifier = Modifier
                                            .size(72.dp)
                                            .clip(RoundedCornerShape(12.dp)),
                                        contentScale = ContentScale.Crop
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (localFile.exists()) "Local File Ready (${localFile.name})" else "Metadata synced (local file not present on this device)",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = "License: ${asset.licenseNote}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.secondary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (renameTarget != null) {
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("Rename Asset") },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    label = { Text("Asset Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    studioVm.renameAsset(renameTarget!!.id, renameText)
                    renameTarget = null
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text("Cancel") }
            }
        )
    }

    if (deleteTarget != null) {
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Delete Media Asset?") },
            text = { Text("Delete \"${deleteTarget!!.title}\" from your local disk and Firestore index?") },
            confirmButton = {
                Button(onClick = {
                    studioVm.deleteAsset(deleteTarget!!)
                    deleteTarget = null
                }) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
fun DownloadsOfflineScreen(
    islamicVm: IslamicLibraryViewModel,
    studioVm: StudioViewModel
) {
    val context = LocalContext.current
    val downloadedSurahs by islamicVm.downloadedSurahs.collectAsStateWithLifecycle()
    val downloadedHadithBooks by islamicVm.downloadedHadithBooks.collectAsStateWithLifecycle()
    val mediaState by studioVm.mediaAssetsState.collectAsStateWithLifecycle()
    val localBytes = remember(downloadedSurahs, downloadedHadithBooks, mediaState) {
        FileExportHelper.calculateLocalStorageBytes(context)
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
                text = "Offline Storage Manager: Downloaded Surahs, Hadith books, local TTS/WAV mixes, MP4 renders, and Firestore cached bookmarks work offline. Gemini AI Script, Image generation, Fact-Checker, and online API searches require internet."
            )
        }

        item {
            StudioSectionCard(
                title = "Offline Capability Matrix",
                subtitle = "Local Studio Media Storage: ${FileExportHelper.formatBytes(localBytes)}"
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.CloudDone, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Offline-Ready: Saved Surahs (${downloadedSurahs.size}), Saved Hadith Books (${downloadedHadithBooks.size}), On-Device TTS, WAV Mixer, H.264 MP4 Editor", style = MaterialTheme.typography.bodySmall)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.WifiOff, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Online-Required: Gemini 3.8 Flash Scripts/Docs/Research, Nano Banana Image Generation, Live Quran/Hadith Cloud Fetch", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }

        item {
            Text("Downloaded Quran Surahs (${downloadedSurahs.size})", style = MaterialTheme.typography.titleLarge)
        }
        if (downloadedSurahs.isEmpty()) {
            item {
                Text(
                    text = "No Surahs downloaded yet. Open Quran Library and tap the download icon next to any Surah.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            items(downloadedSurahs, key = { "dl_surah_${it.number}" }) { surah ->
                StudioSectionCard(
                    title = "${surah.number}. ${surah.englishName} (${surah.arabicName})",
                    subtitle = "${surah.numberOfAyahs} Ayahs saved in Room",
                    headerAction = {
                        IconButton(onClick = { islamicVm.deleteOfflineSurah(surah.number) }) {
                            Icon(Icons.Default.Delete, contentDescription = "Remove offline Surah", tint = MaterialTheme.colorScheme.error)
                        }
                    }
                ) {}
            }
        }

        item {
            Text("Downloaded Hadith Books (${downloadedHadithBooks.size})", style = MaterialTheme.typography.titleLarge)
        }
        if (downloadedHadithBooks.isEmpty()) {
            item {
                Text(
                    text = "No Hadith chapters downloaded yet. Open Hadith Library and tap Save Loaded Chapter Offline.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            items(downloadedHadithBooks, key = { "dl_hadith_${it.collectionId}" }) { book ->
                StudioSectionCard(
                    title = "${book.title} (${book.arabicTitle})",
                    subtitle = "${book.hadithCount} Hadiths stored locally • ${book.compiler}",
                    headerAction = {
                        IconButton(onClick = { islamicVm.deleteOfflineHadithBook(book.collectionId) }) {
                            Icon(Icons.Default.Delete, contentDescription = "Remove offline Hadith book", tint = MaterialTheme.colorScheme.error)
                        }
                    }
                ) {}
            }
        }
    }
}
