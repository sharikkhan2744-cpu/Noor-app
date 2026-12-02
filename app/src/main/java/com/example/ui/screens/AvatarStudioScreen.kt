package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.filled.AccountBox
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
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
import com.example.data.model.MediaAssetType
import com.example.data.model.ProviderConnectionStatus
import com.example.ui.components.ChipOptionSelector
import com.example.ui.components.FactWarningNotice
import com.example.ui.components.RenderProgressCard
import com.example.ui.components.StudioSectionCard
import com.example.ui.navigation.StudioRoutes
import com.example.ui.viewmodel.StudioViewModel
import java.io.File
import java.io.FileOutputStream

@Composable
fun AvatarStudioScreen(
    studioVm: StudioViewModel,
    onNavigate: (String) -> Unit
) {
    val context = LocalContext.current
    val providers by studioVm.providersState.collectAsStateWithLifecycle()
    val renderState by studioVm.renderState.collectAsStateWithLifecycle()

    val lipSyncProvider = providers.firstOrNull { it.id == "cloud_avatar_lipsync" }
    val cloudLipSyncConnected = lipSyncProvider?.status == ProviderConnectionStatus.CONNECTED

    var consentConfirmed by remember { mutableStateOf(false) }
    var presenterPhotoPath by remember { mutableStateOf("") }
    var avatarTitle by remember { mutableStateOf("Presenter Segment") }
    var narration by remember { mutableStateOf("") }
    var language by remember { mutableStateOf("English") }
    var backgroundStyle by remember { mutableStateOf("Studio Dark Slate") }

    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            val dest = File(FileExportHelper.mediaDir(context), "avatar_${System.currentTimeMillis()}.jpg")
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(dest).use { out -> input.copyTo(out) }
            }
            presenterPhotoPath = dest.absolutePath
            studioVm.registerUploadedMedia(
                title = "Permitted Presenter Photo",
                assetType = MediaAssetType.IMAGE,
                localPath = dest.absolutePath,
                mimeType = "image/jpeg",
                sizeBytes = dest.length()
            )
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 980.dp),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            FactWarningNotice(
                text = if (cloudLipSyncConnected) {
                    "Cloud Lip-Sync Provider connected (${lipSyncProvider?.endpointHint}). Consent verification required."
                } else {
                    "Neural Lip-Sync requires an external provider (HeyGen/D-ID) in Provider Center. On-device Presenter Motion + Synthesized Narration Video is ready right now."
                }
            )
        }

        item {
            StudioSectionCard(
                title = "Ethics, Consent & Authorization Gate",
                subtitle = "Unauthorized impersonation or cloning of real individuals is strictly prohibited"
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Checkbox(
                        checked = consentConfirmed,
                        onCheckedChange = { consentConfirmed = it },
                        modifier = Modifier.testTag("avatar_consent_checkbox")
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "I confirm I hold explicit consent and rights to use this presenter photo and voice in this production.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                if (!cloudLipSyncConnected) {
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(onClick = { onNavigate(StudioRoutes.PROVIDERS) }) {
                        Text("Configure External Lip-Sync Provider")
                    }
                }
            }
        }

        item {
            StudioSectionCard(
                title = "Presenter & Talking Photo Builder",
                subtitle = "Combine an authorized presenter image with synthesized voice & presenter motion"
            ) {
                OutlinedButton(
                    onClick = {
                        picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    enabled = consentConfirmed
                ) {
                    Icon(Icons.Default.AccountBox, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Upload Permitted Presenter Photo")
                }

                if (presenterPhotoPath.isNotBlank()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    AsyncImage(
                        model = File(presenterPhotoPath),
                        contentDescription = "Permitted presenter photo",
                        modifier = Modifier
                            .size(160.dp)
                            .clip(RoundedCornerShape(16.dp)),
                        contentScale = ContentScale.Crop
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = avatarTitle,
                    onValueChange = { avatarTitle = it },
                    label = { Text("Avatar Scene Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = narration,
                    onValueChange = { narration = it },
                    label = { Text("Presenter Narration Script") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                ChipOptionSelector(
                    label = "Presenter Language",
                    options = listOf("English", "Urdu", "Hindi", "Arabic"),
                    selected = language,
                    onSelect = { language = it }
                )
                Spacer(modifier = Modifier.height(8.dp))
                ChipOptionSelector(
                    label = "Background Mode",
                    options = listOf("Studio Dark Slate", "Archival Library", "Minimalist Light"),
                    selected = backgroundStyle,
                    onSelect = { backgroundStyle = it }
                )
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            studioVm.synthesizeAndSaveVoice(avatarTitle, narration, language, 1.0f, 1.0f)
                        },
                        enabled = consentConfirmed && narration.isNotBlank(),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.RecordVoiceOver, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Synth Voice")
                    }
                    Button(
                        onClick = {
                            studioVm.renderSingleImageMotionMp4(
                                title = avatarTitle,
                                imagePath = presenterPhotoPath,
                                motion = "DOLLY_FORWARD",
                                durationSec = 8,
                                aspectRatio = "16:9",
                                caption = narration
                            )
                        },
                        enabled = consentConfirmed && presenterPhotoPath.isNotBlank() && !renderState.isRendering,
                        modifier = Modifier.weight(1f).testTag("render_avatar_button")
                    ) {
                        Text("Render Presenter MP4")
                    }
                }
            }
        }

        item {
            RenderProgressCard(
                renderState = renderState,
                onCancel = { studioVm.cancelRender() },
                onShareFile = { path -> FileExportHelper.shareFile(context, File(path), "video/mp4", "Share Presenter Video") }
            )
        }
    }
}
