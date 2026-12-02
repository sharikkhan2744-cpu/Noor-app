package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.model.ProviderConnectionStatus
import com.example.ui.components.SacredProtectionBadge
import com.example.ui.components.StatusPill
import com.example.ui.components.StudioSectionCard
import com.example.ui.navigation.ALL_STUDIO_DESTINATIONS
import com.example.ui.navigation.StudioDestinationGroup
import com.example.ui.navigation.StudioRoutes
import com.example.ui.viewmodel.StudioViewModel
import com.example.ui.viewmodel.UiState

@Composable
fun HomeScreen(
    studioVm: StudioViewModel,
    onNavigate: (String) -> Unit
) {
    val projectsState by studioVm.projectsState.collectAsStateWithLifecycle()
    val settings by studioVm.settingsState.collectAsStateWithLifecycle()
    val providers by studioVm.providersState.collectAsStateWithLifecycle()

    val connectedCount = providers.count {
        it.status == ProviderConnectionStatus.CONNECTED || it.status == ProviderConnectionStatus.AVAILABLE_ON_DEVICE
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 980.dp),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Box(modifier = Modifier.fillMaxWidth()) {
                        Image(
                            painter = painterResource(id = R.drawable.img_studio_hero_1795355150878),
                            contentDescription = "Islamic Studio AI Production Stage",
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(165.dp)
                                .clip(RoundedCornerShape(18.dp)),
                            contentScale = ContentScale.Crop
                        )
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(12.dp)
                        ) {
                            Text(
                                text = "ISLAMIC STUDIO AI",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimary,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = "Islamic Studio AI Platform",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Quran, Tafsir, 8 Hadith collections, Islamic history, scholarly AI research, multi-scene videos, voiceovers & MP4 timelines.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = { onNavigate(StudioRoutes.AI_VIDEO) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("home_launch_video_studio")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("AI Video")
                        }
                        OutlinedButton(
                            onClick = { onNavigate(StudioRoutes.DOCUMENTARY) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("home_launch_documentary")
                        ) {
                            Text("Documentary")
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { onNavigate(StudioRoutes.SEARCH) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("home_launch_search")
                        ) {
                            Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Unified Search")
                        }
                        OutlinedButton(
                            onClick = { onNavigate(StudioRoutes.QURAN) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("home_launch_quran")
                        ) {
                            Text("Quran & Tafsir")
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Button(
                        onClick = { onNavigate(StudioRoutes.AI_ASSISTANT) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("home_launch_ai_assistant")
                    ) {
                        Icon(Icons.Default.Shield, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("ISLAMIC STUDIO AI ASSISTANT (GPT + Quran/Hadith)")
                    }
                }
            }
        }

        item {
            StudioSectionCard(
                title = "System & Provider Readiness",
                subtitle = "$connectedCount of ${providers.size} engines active on Firebase AI, Public Archives & On-Device Media",
                headerAction = {
                    OutlinedButton(
                        onClick = { onNavigate(StudioRoutes.PROVIDERS) },
                        modifier = Modifier.testTag("home_providers_button")
                    ) {
                        Text("Manage")
                    }
                }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StatusPill(
                        text = "Gemini 3.8 Flash Ready",
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        icon = Icons.Default.CheckCircle
                    )
                    StatusPill(
                        text = "MP4 + WAV On-Device",
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        icon = Icons.Default.Shield
                    )
                }
            }
        }

        item {
            val projects = (projectsState as? UiState.Success)?.data.orEmpty()
            StudioSectionCard(
                title = "Recent Projects (${projects.size})",
                subtitle = "Synced with your private Firestore workspace",
                headerAction = {
                    OutlinedButton(onClick = { onNavigate(StudioRoutes.PROJECTS) }) {
                        Text("All Projects")
                    }
                }
            ) {
                if (projects.isEmpty()) {
                    Text(
                        text = "No projects yet. Launch AI Video Studio, Script Studio, or Documentary Creator to begin.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(projects.take(6), key = { it.id }) { proj ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier
                                    .width(210.dp)
                                    .clickable {
                                        studioVm.selectProject(proj.id)
                                        val target = when (proj.projectType) {
                                            "DOCUMENTARY" -> StudioRoutes.DOCUMENTARY
                                            "SCRIPT" -> StudioRoutes.SCRIPT_STUDIO
                                            "TIMELINE" -> StudioRoutes.VIDEO_EDITOR
                                            else -> StudioRoutes.AI_VIDEO
                                        }
                                        onNavigate(target)
                                    }
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Default.Folder, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(proj.projectType, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                    }
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(proj.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${proj.aspectRatio} • ${proj.sceneCount} scenes", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
        }

        StudioDestinationGroup.entries.filter { it != StudioDestinationGroup.CORE }.forEach { group ->
            val groupItems = ALL_STUDIO_DESTINATIONS.filter { it.group == group }
            item(key = "home_group_${group.name}") {
                Text(
                    text = group.label,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            item(key = "home_grid_${group.name}") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    groupItems.chunked(2).forEach { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            pair.forEach { dest ->
                                Card(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable { onNavigate(dest.route) }
                                        .testTag("home_card_${dest.route}"),
                                    shape = RoundedCornerShape(16.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
                                ) {
                                    Column(modifier = Modifier.padding(14.dp)) {
                                        Icon(
                                            imageVector = dest.icon,
                                            contentDescription = dest.label,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(24.dp)
                                        )
                                        Spacer(modifier = Modifier.height(8.dp))
                                        Text(
                                            text = dest.label,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = dest.description,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                            if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}
