package com.example.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.ProjectType
import com.example.ui.components.ChipOptionSelector
import com.example.ui.components.StudioErrorBanner
import com.example.ui.components.StudioLoadingBox
import com.example.ui.components.StudioSectionCard
import com.example.ui.navigation.StudioRoutes
import com.example.ui.viewmodel.IslamicLibraryViewModel
import com.example.ui.viewmodel.StudioViewModel

@Composable
fun ScriptStudioScreen(
    studioVm: StudioViewModel,
    islamicVm: IslamicLibraryViewModel,
    onNavigate: (String) -> Unit
) {
    val draft by studioVm.scriptDraft.collectAsStateWithLifecycle()
    val isGenerating by studioVm.isGeneratingScript.collectAsStateWithLifecycle()
    val scriptError by studioVm.scriptError.collectAsStateWithLifecycle()
    val settings by studioVm.settingsState.collectAsStateWithLifecycle()

    var topic by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("Islamic Documentary") }
    var language by remember(settings.language) { mutableStateOf(settings.language) }
    var style by remember { mutableStateOf("Cinematic Narration") }
    var tone by remember { mutableStateOf("Respectful & Inspiring") }
    var lengthLabel by remember { mutableStateOf("Medium (3-5 min)") }
    var audience by remember { mutableStateOf("General Learners") }
    var depth by remember { mutableStateOf("Scholarly & Referenced") }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 980.dp),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            StudioSectionCard(
                title = "AI Script Writing Studio",
                subtitle = "Streaming generation in English, Urdu, Hindi & Arabic with live editing & transforms"
            ) {
                OutlinedTextField(
                    value = topic,
                    onValueChange = { topic = it },
                    label = { Text("Topic, Story Premise, or Prompt") },
                    placeholder = { Text("e.g., The Architectural Legacy of Al-Qarawiyyin University") },
                    modifier = Modifier.fillMaxWidth().testTag("script_topic_input"),
                    minLines = 2
                )
                Spacer(modifier = Modifier.height(10.dp))
                ChipOptionSelector(
                    label = "Script Category",
                    options = listOf("Islamic Documentary", "Historical", "Educational", "Story", "YouTube", "Short-Form", "Long-Form", "Dialogue"),
                    selected = category,
                    onSelect = { category = it }
                )
                Spacer(modifier = Modifier.height(8.dp))
                ChipOptionSelector(
                    label = "Language",
                    options = listOf("English", "Urdu", "Hindi", "Arabic"),
                    selected = language,
                    onSelect = { language = it }
                )
                Spacer(modifier = Modifier.height(8.dp))
                ChipOptionSelector(
                    label = "Style",
                    options = listOf("Cinematic Narration", "Storytelling", "Academic Lecture", "Conversational"),
                    selected = style,
                    onSelect = { style = it }
                )
                Spacer(modifier = Modifier.height(8.dp))
                ChipOptionSelector(
                    label = "Tone & Length",
                    options = listOf("Respectful & Inspiring", "Reflective", "Dramatic", "Neutral Documentary"),
                    selected = tone,
                    onSelect = { tone = it }
                )
                Spacer(modifier = Modifier.height(8.dp))
                ChipOptionSelector(
                    label = "Length & Depth",
                    options = listOf("Short (60s)", "Medium (3-5 min)", "Long (15+ min)"),
                    selected = lengthLabel,
                    onSelect = { lengthLabel = it }
                )
                Spacer(modifier = Modifier.height(8.dp))
                ChipOptionSelector(
                    label = "Target Audience & Depth",
                    options = listOf("General Learners", "Youth", "Scholars & Students", "Beginner Intro"),
                    selected = audience,
                    onSelect = { audience = it }
                )
                Spacer(modifier = Modifier.height(12.dp))
                Button(
                    onClick = {
                        studioVm.generateScript(topic, category, language, style, tone, lengthLabel, audience, depth)
                    },
                    enabled = !isGenerating,
                    modifier = Modifier.fillMaxWidth().testTag("generate_script_button")
                ) {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Generate Script with Gemini 3.8 Flash")
                }
                if (isGenerating) {
                    Spacer(modifier = Modifier.height(8.dp))
                    StudioLoadingBox("Streaming script...")
                }
                if (scriptError != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    StudioErrorBanner(scriptError!!)
                }
            }
        }

        item {
            StudioSectionCard(
                title = "Editable Script Workbench",
                subtitle = "Edit directly, rewrite, expand, shorten, fix grammar, or translate before production"
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(onClick = { studioVm.transformScript("REWRITE") }, enabled = !isGenerating) { Text("Rewrite") }
                    OutlinedButton(onClick = { studioVm.transformScript("EXPAND") }, enabled = !isGenerating) { Text("Expand") }
                    OutlinedButton(onClick = { studioVm.transformScript("SHORTEN") }, enabled = !isGenerating) { Text("Shorten") }
                    OutlinedButton(onClick = { studioVm.transformScript("GRAMMAR") }, enabled = !isGenerating) { Text("Grammar") }
                    OutlinedButton(onClick = { studioVm.transformScript("TRANSLATE", "Urdu") }, enabled = !isGenerating) { Text("-> Urdu") }
                    OutlinedButton(onClick = { studioVm.transformScript("TRANSLATE", "Hindi") }, enabled = !isGenerating) { Text("-> Hindi") }
                    OutlinedButton(onClick = { studioVm.transformScript("TRANSLATE", "Arabic") }, enabled = !isGenerating) { Text("-> Arabic") }
                    OutlinedButton(onClick = { studioVm.transformScript("TRANSLATE", "English") }, enabled = !isGenerating) { Text("-> English") }
                }
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = draft,
                    onValueChange = { studioVm.updateScriptDraft(it) },
                    label = { Text("Script Draft") },
                    modifier = Modifier.fillMaxWidth().testTag("script_editor_textfield"),
                    minLines = 10
                )
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { studioVm.saveScriptAsAsset(topic.ifBlank { "Script Draft" }) },
                        enabled = draft.isNotBlank(),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Save, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Save Asset")
                    }
                    OutlinedButton(
                        onClick = {
                            islamicVm.runFactCheck(draft)
                            onNavigate(StudioRoutes.FACT_CHECKER)
                        },
                        enabled = draft.isNotBlank(),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.FactCheck, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Fact Check")
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Button(
                    onClick = {
                        studioVm.createNewProject(
                            title = topic.ifBlank { "Script Video Project" },
                            type = ProjectType.AI_VIDEO,
                            aspectRatio = settings.defaultAspectRatio,
                            resolution = settings.defaultResolution,
                            durationSec = 180L,
                            fps = 24L,
                            islamicMode = category.contains("Islamic", ignoreCase = true),
                            sacredProtection = settings.sacredProtection,
                            language = language,
                            scriptText = draft
                        ) {
                            onNavigate(StudioRoutes.AI_VIDEO)
                        }
                    },
                    enabled = draft.isNotBlank(),
                    modifier = Modifier.fillMaxWidth().testTag("send_script_to_video_button")
                ) {
                    Icon(Icons.Default.MovieCreation, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Create Video Project from Script")
                }
            }
        }
    }
}
