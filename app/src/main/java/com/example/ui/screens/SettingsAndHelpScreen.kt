package com.example.ui.screens

import androidx.compose.foundation.Image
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.auth.signOutUser
import com.example.ui.components.ChipOptionSelector
import com.example.ui.components.StudioSectionCard
import com.example.ui.viewmodel.StudioViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.auth

@Composable
fun SettingsScreen(
    studioVm: StudioViewModel,
    isDarkMode: Boolean,
    onToggleDarkMode: (Boolean) -> Unit,
    onOpenAccountSecurity: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }
    val settings by studioVm.settingsState.collectAsStateWithLifecycle()
    val user = Firebase.auth.currentUser

    var draft by remember { mutableStateOf(settings) }
    LaunchedEffect(settings) {
        draft = settings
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
                title = "Appearance & Theme",
                subtitle = "Switch between Midnight Gold Dark Theme and Parchment Emerald Light Theme"
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isDarkMode) "Dark Theme Mode (Active)" else "Light Theme Mode (Active)",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Switch(
                        checked = isDarkMode,
                        onCheckedChange = onToggleDarkMode,
                        modifier = Modifier.testTag("settings_dark_mode_switch")
                    )
                }
            }
        }

        item {
            StudioSectionCard(
                title = "Default Studio Preferences",
                subtitle = "Synced privately per account in Firestore"
            ) {
                ChipOptionSelector(
                    label = "Primary Studio Language",
                    options = listOf("English", "Urdu", "Hindi", "Arabic"),
                    selected = draft.language,
                    onSelect = { draft = draft.copy(language = it) }
                )
                Spacer(modifier = Modifier.height(10.dp))
                ChipOptionSelector(
                    label = "Default Aspect Ratio",
                    options = listOf("16:9", "9:16", "1:1", "4:5"),
                    selected = draft.defaultAspectRatio,
                    onSelect = { draft = draft.copy(defaultAspectRatio = it) }
                )
                Spacer(modifier = Modifier.height(10.dp))
                ChipOptionSelector(
                    label = "Default Resolution",
                    options = listOf("720p", "1080p", "4K"),
                    selected = draft.defaultResolution,
                    onSelect = { draft = draft.copy(defaultResolution = it) }
                )
                Spacer(modifier = Modifier.height(10.dp))
                ChipOptionSelector(
                    label = "Default Clip Duration",
                    options = listOf("5s", "8s", "12s", "15s", "30s"),
                    selected = "${draft.defaultDurationSec}s",
                    onSelect = { d ->
                        draft = draft.copy(defaultDurationSec = d.removeSuffix("s").toLongOrNull() ?: 8L)
                    }
                )
                Spacer(modifier = Modifier.height(10.dp))
                ChipOptionSelector(
                    label = "Subtitle Position",
                    options = listOf("BOTTOM", "CENTER", "TOP"),
                    selected = draft.subtitlePosition,
                    onSelect = { draft = draft.copy(subtitlePosition = it) }
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text("Subtitle Font Size: ${draft.subtitleFontSize} sp", style = MaterialTheme.typography.labelLarge)
                Slider(
                    value = draft.subtitleFontSize.toFloat(),
                    onValueChange = { draft = draft.copy(subtitleFontSize = it.toLong()) },
                    valueRange = 12f..36f
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Project Autosave", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = draft.autoSave, onCheckedChange = { draft = draft.copy(autoSave = it) })
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Offline Downloads Wi-Fi Only", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = draft.offlineWifiOnly, onCheckedChange = { draft = draft.copy(offlineWifiOnly = it) })
                }
                Spacer(modifier = Modifier.height(12.dp))
                Button(
                    onClick = { studioVm.saveSettings(draft) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("save_settings_button")
                ) {
                    Icon(Icons.Default.Save, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Save Preferences")
                }
            }
        }

        item {
            val identitySummary = listOfNotNull(
                user?.email?.takeIf { it.isNotBlank() },
                user?.phoneNumber?.takeIf { it.isNotBlank() },
                user?.displayName?.takeIf { it.isNotBlank() }
            ).joinToString(" • ").ifBlank { "Signed in" }
            StudioSectionCard(
                title = "Account & Security",
                subtitle = identitySummary
            ) {
                OutlinedButton(
                    onClick = onOpenAccountSecurity,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("open_account_security_button")
                ) {
                    Icon(Icons.Default.Security, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Open Account Security Dashboard")
                }
                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = {
                        signOutUser(credentialManager = credentialManager, scope = scope)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("sign_out_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Sign Out")
                }
            }
        }
    }
}

@Composable
fun HelpScreen() {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 980.dp),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            StudioSectionCard(
                title = "1. Multi-Scene Documentary Workflow (5 to 60+ Min)",
                subtitle = "How Islamic Studio AI builds long documentaries reliably"
            ) {
                Text(
                    text = "Instead of promising single-pass 60-minute AI video rendering, Islamic Studio AI generates a structured documentary blueprint (Introduction, Chapters, Scenes, References, Credits), creates scene frames with Nano Banana 2.1, synthesizes multilingual narration WAVs, and compiles scenes into MP4 using Android MediaCodec.",
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }

        item {
            StudioSectionCard(
                title = "2. Sacred Figure Visual Protection & Islamic Accuracy",
                subtitle = "Non-negotiable cultural & scholarly safeguards"
            ) {
                Text(
                    text = "• Sacred Figure Guard automatically intercepts visual prompts in Islamic Video Mode or whenever protection is enabled, replacing face depictions of Prophet Muhammad ﷺ, Ali (RA), and sacred figures with reverent light, calligraphy, architecture, and nature imagery.\n• Classical Tafsirs (Ibn Kathir, al-Tabari, al-Qurtubi, al-Jalalayn, al-Muyassar) are always kept visually separated from original Quran text.\n• 8 Hadith collections (Bukhari, Muslim, Abu Dawud, Tirmidhi, Nasa'i, Ibn Majah, Muwatta Malik, 40 Hadith Nawawi) never fabricate narrator chains or grades.\n• Islamic Research & History Dossiers separate confirmed facts, interpretations, and disputed historical reports, and clearly state educational non-fatwa AI guidance.",
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }

        item {
            StudioSectionCard(
                title = "3. External Cloud Providers & Permissions",
                subtitle = "Transparent integration architecture"
            ) {
                Text(
                    text = "• Built-in ready features: Firebase AI Logic (Gemini 3.8 Flash + Nano Banana 2.1), Firestore Personal Library (Notes, Bookmarks, History, Projects), AlQuran.cloud & Spa5k Tafsir archives, Hadith CDN, Historical Wikipedia/Wikimedia archives, On-Device TTS, SpeechRecognizer dictation (requires Microphone permission when dictating), WAV Mixer, and H.264 MP4 Compiler.\n• Optional External APIs: Cloud diffusion text-to-video, cloud lip-sync, voice cloning, generative music, and batch Whisper STT stay marked Setup Required in Provider Center until you enter your own endpoint and key.",
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }

        item {
            StudioSectionCard(
                title = "4. Audio & Archive Licensing Notes",
                subtitle = "Creator attribution"
            ) {
                Text(
                    text = "• Ambient soundbeds generated in Audio Studio are CC0 procedural DSP mixes safe for commercial documentary audio.\n• Quran texts, Surah/Juz/Page indexes & recitations are fetched from AlQuran.cloud public APIs; classical Tafsirs and Hadith collections use the public Spa5k Tafsir & fawazahmed0 Hadith archives; historical maps carry Wikimedia Commons attribution & licenses.",
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }
    }
}
