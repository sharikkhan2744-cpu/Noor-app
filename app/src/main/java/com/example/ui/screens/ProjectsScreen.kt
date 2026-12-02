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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.NoteAdd
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.FileExportHelper
import com.example.data.model.NoteCategory
import com.example.data.model.PersonalNote
import com.example.data.model.ProjectType
import com.example.data.model.StudioProject
import com.example.ui.components.ChipOptionSelector
import com.example.ui.components.StudioEmptyState
import com.example.ui.components.StudioErrorBanner
import com.example.ui.components.StudioLoadingBox
import com.example.ui.components.StudioSectionCard
import com.example.ui.theme.AmiriArabicFontFamily
import com.example.ui.viewmodel.IslamicLibraryViewModel
import com.example.ui.viewmodel.StudioViewModel
import com.example.ui.viewmodel.UiState

@Composable
fun ProjectsScreen(
    studioVm: StudioViewModel,
    islamicVm: IslamicLibraryViewModel,
    onOpenProjectInVideoStudio: () -> Unit,
    onOpenProjectInEditor: () -> Unit
) {
    val context = LocalContext.current
    val projectsState by studioVm.projectsState.collectAsStateWithLifecycle()
    val settings by studioVm.settingsState.collectAsStateWithLifecycle()
    val notes by islamicVm.personalNotes.collectAsStateWithLifecycle()
    val bookmarks by islamicVm.bookmarks.collectAsStateWithLifecycle()
    val researchHistory by islamicVm.researchHistory.collectAsStateWithLifecycle()

    var selectedTab by remember { mutableIntStateOf(0) }
    var searchQuery by remember { mutableStateOf("") }
    var filterMode by remember { mutableStateOf("ALL") }
    var showCreateDialog by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<StudioProject?>(null) }
    var renameText by remember { mutableStateOf("") }
    var deleteTarget by remember { mutableStateOf<StudioProject?>(null) }

    var editingNote by remember { mutableStateOf<PersonalNote?>(null) }
    var showNoteDialog by remember { mutableStateOf(false) }
    var noteTitle by remember { mutableStateOf("") }
    var noteCategory by remember { mutableStateOf(NoteCategory.GENERAL) }
    var noteRefKey by remember { mutableStateOf("") }
    var noteContent by remember { mutableStateOf("") }

    var newTitle by remember { mutableStateOf("") }
    var newType by remember { mutableStateOf(ProjectType.AI_VIDEO) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 980.dp)
    ) {
        TabRow(selectedTabIndex = selectedTab) {
            listOf("Projects", "Notes (${notes.size})", "Bookmarks (${bookmarks.size})", "History (${researchHistory.size})").forEachIndexed { idx, label ->
                Tab(
                    selected = selectedTab == idx,
                    onClick = { selectedTab = idx },
                    text = { Text(label, maxLines = 1) },
                    modifier = Modifier.testTag("personal_lib_tab_$idx")
                )
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            when (selectedTab) {
                0 -> {
                    item {
                        StudioSectionCard(
                            title = "Studio Project Library",
                            subtitle = "Cloud-synced Firestore workspace with autosave, duplicate & delete confirmation",
                            headerAction = {
                                Button(
                                    onClick = { showCreateDialog = true },
                                    modifier = Modifier.testTag("new_project_dialog_button")
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = null)
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("New")
                                }
                            }
                        ) {
                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                label = { Text("Search projects") },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("projects_search_input")
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                listOf("ALL", "FAVORITES", "AI_VIDEO", "DOCUMENTARY", "SCRIPT", "AVATAR", "TIMELINE").forEach { mode ->
                                    FilterChip(
                                        selected = filterMode == mode,
                                        onClick = { filterMode = mode },
                                        label = { Text(mode.replace('_', ' ')) }
                                    )
                                }
                            }
                        }
                    }

                    when (val st = projectsState) {
                        is UiState.Loading -> item { StudioLoadingBox("Syncing projects from Firestore...") }
                        is UiState.Error -> item { StudioErrorBanner(st.message) }
                        is UiState.Success -> {
                            val filtered = st.data.filter { p ->
                                val matchesText = searchQuery.isBlank() || p.title.contains(searchQuery, ignoreCase = true)
                                val matchesFilter = when (filterMode) {
                                    "ALL" -> true
                                    "FAVORITES" -> p.favorite
                                    else -> p.projectType == filterMode
                                }
                                matchesText && matchesFilter
                            }

                            if (filtered.isEmpty()) {
                                item {
                                    StudioEmptyState(
                                        icon = Icons.Default.Folder,
                                        title = "No Matching Projects",
                                        message = "Create a new studio project or clear your filters.",
                                        actionLabel = "Create Project",
                                        onAction = { showCreateDialog = true }
                                    )
                                }
                            } else {
                                items(filtered, key = { it.id }) { proj ->
                                    StudioSectionCard(
                                        title = proj.title,
                                        subtitle = "${proj.projectType.replace('_', ' ')} • ${proj.aspectRatio} • ${proj.resolution} • ${proj.status}",
                                        headerAction = {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                IconButton(onClick = {
                                                    studioVm.updateProjectFields(proj.id, mapOf("favorite" to !proj.favorite))
                                                }) {
                                                    Icon(
                                                        if (proj.favorite) Icons.Default.Star else Icons.Default.StarBorder,
                                                        contentDescription = "Toggle favorite",
                                                        tint = if (proj.favorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                                IconButton(onClick = {
                                                    renameTarget = proj
                                                    renameText = proj.title
                                                }) {
                                                    Icon(Icons.Default.Edit, contentDescription = "Rename project")
                                                }
                                                IconButton(onClick = { studioVm.duplicateProject(proj) }) {
                                                    Icon(Icons.Default.ContentCopy, contentDescription = "Duplicate project")
                                                }
                                                IconButton(onClick = { deleteTarget = proj }) {
                                                    Icon(Icons.Default.Delete, contentDescription = "Delete project", tint = MaterialTheme.colorScheme.error)
                                                }
                                            }
                                        }
                                    ) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Button(
                                                onClick = {
                                                    studioVm.selectProject(proj.id)
                                                    onOpenProjectInVideoStudio()
                                                }
                                            ) { Text("Open Studio") }
                                            OutlinedButton(
                                                onClick = {
                                                    studioVm.selectProject(proj.id)
                                                    onOpenProjectInEditor()
                                                }
                                            ) { Text("Open Timeline") }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                1 -> {
                    item {
                        StudioSectionCard(
                            title = "Personal Study Notes",
                            subtitle = "Private cloud-synced notes across Quran, Tafsir, Hadith & History",
                            headerAction = {
                                Button(
                                    onClick = {
                                        editingNote = null
                                        noteTitle = ""
                                        noteCategory = NoteCategory.GENERAL
                                        noteRefKey = ""
                                        noteContent = ""
                                        showNoteDialog = true
                                    },
                                    modifier = Modifier.testTag("add_personal_note_button")
                                ) {
                                    Icon(Icons.Default.NoteAdd, contentDescription = null)
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("New Note")
                                }
                            }
                        ) {}
                    }
                    if (notes.isEmpty()) {
                        item {
                            StudioEmptyState(
                                icon = Icons.Default.NoteAdd,
                                title = "No Personal Notes Yet",
                                message = "Save notes from Quran, Tafsir, Hadith, History, or create a custom note above."
                            )
                        }
                    } else {
                        items(notes, key = { it.id }) { note ->
                            StudioSectionCard(
                                title = note.title,
                                subtitle = "${note.category}${if (note.referenceKey.isNotBlank()) " • ${note.referenceKey}" else ""}",
                                headerAction = {
                                    Row {
                                        IconButton(onClick = {
                                            editingNote = note
                                            noteTitle = note.title
                                            noteCategory = NoteCategory.safeParse(note.category)
                                            noteRefKey = note.referenceKey
                                            noteContent = note.content
                                            showNoteDialog = true
                                        }) { Icon(Icons.Default.Edit, contentDescription = "Edit note") }
                                        IconButton(onClick = {
                                            FileExportHelper.shareText(context, note.title, "${note.title} (${note.referenceKey})\n\n${note.content}")
                                        }) { Icon(Icons.Default.Share, contentDescription = "Share note") }
                                        IconButton(onClick = { islamicVm.deletePersonalNote(note.id) }) {
                                            Icon(Icons.Default.Delete, contentDescription = "Delete note", tint = MaterialTheme.colorScheme.error)
                                        }
                                    }
                                }
                            ) {
                                Text(note.content, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }

                2 -> {
                    if (bookmarks.isEmpty()) {
                        item {
                            StudioEmptyState(
                                icon = Icons.Default.Bookmark,
                                title = "No Bookmarks Saved",
                                message = "Tap the Bookmark icon on any Quran verse or Hadith to save it here."
                            )
                        }
                    } else {
                        items(bookmarks, key = { it.id }) { bm ->
                            StudioSectionCard(
                                title = "${bm.collectionName} • ${bm.referenceKey}",
                                subtitle = bm.sourceName,
                                headerAction = {
                                    IconButton(onClick = {
                                        FileExportHelper.shareText(context, bm.collectionName, "${bm.arabicText}\n\n${bm.translationText}\n— ${bm.sourceName}")
                                    }) { Icon(Icons.Default.Share, contentDescription = "Share bookmark") }
                                }
                            ) {
                                if (bm.arabicText.isNotBlank()) {
                                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                                        Text(bm.arabicText, fontFamily = AmiriArabicFontFamily, fontSize = 20.sp, modifier = Modifier.fillMaxWidth())
                                    }
                                    Spacer(modifier = Modifier.height(6.dp))
                                }
                                Text(bm.translationText, style = MaterialTheme.typography.bodyMedium)
                                if (!bm.gradeNote.isNullOrBlank()) {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text("Grade: ${bm.gradeNote}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                                }
                            }
                        }
                    }
                }

                3 -> {
                    if (researchHistory.isEmpty()) {
                        item {
                            StudioEmptyState(
                                icon = Icons.Default.History,
                                title = "No Research History Yet",
                                message = "Queries run in Islamic Research, History, and Fact Checker are saved here automatically."
                            )
                        }
                    } else {
                        items(researchHistory, key = { it.id }) { entry ->
                            StudioSectionCard(
                                title = entry.query,
                                subtitle = "${entry.entryType.replace('_', ' ')} • ${entry.sourcesText.take(80)}",
                                headerAction = {
                                    IconButton(onClick = { islamicVm.deleteResearchHistoryEntry(entry.id) }) {
                                        Icon(Icons.Default.Delete, contentDescription = "Delete history entry", tint = MaterialTheme.colorScheme.error)
                                    }
                                }
                            ) {
                                Text(entry.summaryText, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showNoteDialog) {
        AlertDialog(
            onDismissRequest = { showNoteDialog = false },
            title = { Text(if (editingNote == null) "Create Personal Note" else "Edit Note") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = noteTitle,
                        onValueChange = { noteTitle = it },
                        label = { Text("Note Title") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    ChipOptionSelector(
                        label = "Category",
                        options = NoteCategory.entries.map { it.name },
                        selected = noteCategory.name,
                        onSelect = { noteCategory = NoteCategory.safeParse(it) }
                    )
                    OutlinedTextField(
                        value = noteRefKey,
                        onValueChange = { noteRefKey = it },
                        label = { Text("Reference (optional, e.g., 2:255)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = noteContent,
                        onValueChange = { noteContent = it },
                        label = { Text("Content") },
                        minLines = 4,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    islamicVm.savePersonalNote(
                        id = editingNote?.id.orEmpty(),
                        title = noteTitle,
                        category = noteCategory,
                        referenceKey = noteRefKey,
                        content = noteContent
                    )
                    showNoteDialog = false
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showNoteDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showCreateDialog) {
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            title = { Text("Create Studio Project") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = newTitle,
                        onValueChange = { newTitle = it },
                        label = { Text("Project Title") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    ChipOptionSelector(
                        label = "Workflow Type",
                        options = ProjectType.entries.map { it.name },
                        selected = newType.name,
                        onSelect = { newType = ProjectType.safeParse(it) }
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    studioVm.createNewProject(
                        title = newTitle.ifBlank { "New Studio Project" },
                        type = newType,
                        aspectRatio = settings.defaultAspectRatio,
                        resolution = settings.defaultResolution,
                        durationSec = settings.defaultDurationSec,
                        fps = 30L,
                        islamicMode = false,
                        sacredProtection = settings.sacredProtection,
                        language = settings.language
                    )
                    newTitle = ""
                    showCreateDialog = false
                }) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (renameTarget != null) {
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("Rename Project") },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    label = { Text("Project Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    studioVm.updateProjectFields(renameTarget!!.id, mapOf("title" to renameText.trim()))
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
            title = { Text("Delete Project?") },
            text = { Text("Permanently delete \"${deleteTarget!!.title}\" and all its scenes from Firestore?") },
            confirmButton = {
                Button(onClick = {
                    studioVm.deleteProject(deleteTarget!!.id)
                    deleteTarget = null
                }) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) { Text("Cancel") }
            }
        )
    }
}
