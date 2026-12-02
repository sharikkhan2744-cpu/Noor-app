package com.example.ui.screens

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.components.ChipOptionSelector
import com.example.ui.components.SacredProtectionBadge
import com.example.ui.components.StudioErrorBanner
import com.example.ui.components.StudioLoadingBox
import com.example.ui.components.StudioSectionCard
import com.example.ui.navigation.StudioRoutes
import com.example.ui.viewmodel.StudioViewModel

@Composable
fun DocumentaryCreatorScreen(
    studioVm: StudioViewModel,
    onNavigate: (String) -> Unit
) {
    val docPlan by studioVm.docPlan.collectAsStateWithLifecycle()
    val isPlanning by studioVm.isPlanningDoc.collectAsStateWithLifecycle()
    val docError by studioVm.docError.collectAsStateWithLifecycle()
    val settings by studioVm.settingsState.collectAsStateWithLifecycle()

    var topic by remember { mutableStateOf("") }
    var durationPreset by remember { mutableStateOf("10 min") }
    var customMinutes by remember { mutableStateOf("15") }
    var language by remember(settings.language) { mutableStateOf(settings.language) }
    var islamicMode by remember { mutableStateOf(false) }

    val durationMinutes = when (durationPreset) {
        "5 min" -> 5
        "10 min" -> 10
        "20 min" -> 20
        "30 min" -> 30
        "45 min" -> 45
        "60 min" -> 60
        else -> customMinutes.toIntOrNull()?.coerceIn(1, 120) ?: 15
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 980.dp),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            StudioSectionCard(
                title = "Long-Form Documentary Architect",
                subtitle = "Generates Title, Introduction, Chapters, Scenes, Narration Timing, Visual Prompts, References & Credits"
            ) {
                OutlinedTextField(
                    value = topic,
                    onValueChange = { topic = it },
                    label = { Text("Documentary Topic / Historical Subject") },
                    placeholder = { Text("e.g., Bayt al-Hikmah & The House of Wisdom in Baghdad") },
                    modifier = Modifier.fillMaxWidth().testTag("doc_topic_input"),
                    minLines = 2
                )
                Spacer(modifier = Modifier.height(10.dp))
                ChipOptionSelector(
                    label = "Target Duration",
                    options = listOf("5 min", "10 min", "20 min", "30 min", "45 min", "60 min", "Custom"),
                    selected = durationPreset,
                    onSelect = { durationPreset = it }
                )
                if (durationPreset == "Custom") {
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = customMinutes,
                        onValueChange = { customMinutes = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Custom Duration (Minutes)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                ChipOptionSelector(
                    label = "Documentary Language",
                    options = listOf("English", "Urdu", "Hindi", "Arabic"),
                    selected = language,
                    onSelect = { language = it }
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Islamic Documentary Mode", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = islamicMode, onCheckedChange = { islamicMode = it })
                }
                Spacer(modifier = Modifier.height(12.dp))
                Button(
                    onClick = { studioVm.generateDocumentary(topic, durationMinutes, language, islamicMode) },
                    enabled = !isPlanning,
                    modifier = Modifier.fillMaxWidth().testTag("generate_doc_plan_button")
                ) {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Architect $durationMinutes-Minute Documentary")
                }

                if (isPlanning) {
                    Spacer(modifier = Modifier.height(8.dp))
                    StudioLoadingBox("Structuring chapters, scenes, references & narration...")
                }
                if (docError != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    StudioErrorBanner(docError!!)
                }
            }
        }

        val plan = docPlan
        if (plan != null) {
            item {
                StudioSectionCard(
                    title = plan.title,
                    subtitle = "Estimated ~${plan.estimatedMinutes} min • ${plan.chapters.size} chapters • ${plan.chapters.sumOf { it.scenes.size }} scenes"
                ) {
                    Text("Introduction", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    Text(plan.introduction, style = MaterialTheme.typography.bodySmall)
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                studioVm.commitDocumentaryToProject(plan, language, islamicMode) {
                                    onNavigate(StudioRoutes.AI_VIDEO)
                                }
                            },
                            modifier = Modifier.weight(1f).testTag("commit_doc_project_button")
                        ) {
                            Icon(Icons.Default.Save, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Save & Open in Video Studio")
                        }
                        OutlinedButton(
                            onClick = {
                                studioVm.commitDocumentaryToProject(plan, language, islamicMode) {
                                    onNavigate(StudioRoutes.VIDEO_EDITOR)
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.MovieCreation, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Open Timeline")
                        }
                    }
                }
            }

            items(plan.chapters, key = { it.chapterNumber }) { chapter ->
                StudioSectionCard(
                    title = "Chapter ${chapter.chapterNumber}: ${chapter.chapterTitle}",
                    subtitle = chapter.summary
                ) {
                    chapter.scenes.forEachIndexed { idx, sc ->
                        Column(modifier = Modifier.padding(vertical = 6.dp)) {
                            Text(
                                text = "Scene ${idx + 1}: ${sc.sceneTitle} (${sc.durationSec}s • ${sc.cameraMotion})",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text("Narration: ${sc.narrationText}", style = MaterialTheme.typography.bodySmall)
                            Text("Visual Prompt: ${sc.visualPrompt}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }

            item {
                StudioSectionCard(title = "References, Conclusion & Credits") {
                    Text("Conclusion", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    Text(plan.conclusion, style = MaterialTheme.typography.bodySmall)
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("References", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    plan.references.forEach { ref ->
                        Text("• $ref", style = MaterialTheme.typography.bodySmall)
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("Credits", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    Text(plan.credits, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}
