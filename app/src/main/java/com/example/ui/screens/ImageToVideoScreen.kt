package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.filled.SlowMotionVideo
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.core.FileExportHelper
import com.example.data.model.MediaAssetType
import com.example.ui.components.ChipOptionSelector
import com.example.ui.components.RenderProgressCard
import com.example.ui.components.StudioSectionCard
import com.example.ui.viewmodel.StudioViewModel
import com.example.ui.viewmodel.UiState
import java.io.File
import java.io.FileOutputStream

@Composable
fun ImageToVideoScreen(studioVm: StudioViewModel) {
    val context = LocalContext.current
    val mediaState by studioVm.mediaAssetsState.collectAsStateWithLifecycle()
    val renderState by studioVm.renderState.collectAsStateWithLifecycle()

    val savedImages = (mediaState as? UiState.Success)?.data
        ?.filter { it.assetType == MediaAssetType.IMAGE.name }.orEmpty()

    var selectedImagePath by remember(savedImages) {
        mutableStateOf(savedImages.firstOrNull()?.localPath.orEmpty())
    }
    var sceneTitle by remember { mutableStateOf("Animated Heritage Scene") }
    var motionType by remember { mutableStateOf("SLOW_ZOOM_IN") }
    var motionIntensity by remember { mutableFloatStateOf(0.65f) }
    var durationSec by remember { mutableFloatStateOf(6f) }
    var aspectRatio by remember { mutableStateOf("16:9") }
    var motionCaption by remember { mutableStateOf("") }

    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            val dest = File(FileExportHelper.mediaDir(context), "i2v_upload_${System.currentTimeMillis()}.jpg")
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(dest).use { out -> input.copyTo(out) }
            }
            selectedImagePath = dest.absolutePath
            studioVm.registerUploadedMedia(
                title = "Uploaded Scene Image",
                assetType = MediaAssetType.IMAGE,
                localPath = dest.absolutePath,
                mimeType = "image/jpeg",
                sizeBytes = dest.length()
            )
        }
    }

    val infinite = rememberInfiniteTransition(label = "ken_burns_preview")
    val animProgress by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(4000, easing = LinearEasing), RepeatMode.Reverse),
        label = "motion_t"
    )

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 980.dp),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            StudioSectionCard(
                title = "Image-to-Video & Camera Animation",
                subtitle = "Animate any uploaded or AI-generated image with live motion preview & MP4 export"
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {
                        picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }) {
                        Text("Pick Photo")
                    }
                    Text(
                        text = if (selectedImagePath.isNotBlank()) "Image ready" else "No image selected",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.align(Alignment.CenterVertically)
                    )
                }

                if (savedImages.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text("Or reuse from Media Library:", style = MaterialTheme.typography.labelLarge)
                    Spacer(modifier = Modifier.height(6.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(savedImages, key = { it.id }) { img ->
                            AsyncImage(
                                model = File(img.localPath),
                                contentDescription = img.title,
                                modifier = Modifier
                                    .size(84.dp, 60.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { selectedImagePath = img.localPath },
                                contentScale = ContentScale.Crop
                            )
                        }
                    }
                }

                if (selectedImagePath.isNotBlank()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Text("Live Motion Preview", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.height(6.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(190.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.background)
                    ) {
                        val scale = when (motionType) {
                            "SLOW_ZOOM_OUT" -> 1f + (1f - animProgress) * 0.18f * motionIntensity
                            "SLOW_ZOOM_IN", "DOLLY_FORWARD" -> 1f + animProgress * 0.22f * motionIntensity
                            else -> 1.12f
                        }
                        val tx = when (motionType) {
                            "PAN_LEFT" -> (0.5f - animProgress) * 50f * motionIntensity
                            "PAN_RIGHT" -> (animProgress - 0.5f) * 50f * motionIntensity
                            else -> 0f
                        }
                        AsyncImage(
                            model = File(selectedImagePath),
                            contentDescription = "Animated preview",
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer(scaleX = scale, scaleY = scale, translationX = tx),
                            contentScale = ContentScale.Crop
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = sceneTitle,
                    onValueChange = { sceneTitle = it },
                    label = { Text("Clip Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = motionCaption,
                    onValueChange = { motionCaption = it },
                    label = { Text("Optional On-Screen Caption / Motion Prompt Note") },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                ChipOptionSelector(
                    label = "Camera Movement",
                    options = listOf("SLOW_ZOOM_IN", "SLOW_ZOOM_OUT", "PAN_LEFT", "PAN_RIGHT", "DOLLY_FORWARD"),
                    selected = motionType,
                    onSelect = { motionType = it }
                )
                Spacer(modifier = Modifier.height(8.dp))
                ChipOptionSelector(
                    label = "Aspect Ratio",
                    options = listOf("16:9", "9:16", "1:1"),
                    selected = aspectRatio,
                    onSelect = { aspectRatio = it }
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text("Motion Intensity: ${(motionIntensity * 100).toInt()}%", style = MaterialTheme.typography.labelLarge)
                Slider(value = motionIntensity, onValueChange = { motionIntensity = it }, valueRange = 0.2f..1.0f)
                Text("Scene Duration: ${durationSec.toInt()} seconds", style = MaterialTheme.typography.labelLarge)
                Slider(value = durationSec, onValueChange = { durationSec = it }, valueRange = 3f..15f)
                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = {
                        studioVm.renderSingleImageMotionMp4(
                            title = sceneTitle,
                            imagePath = selectedImagePath,
                            motion = motionType,
                            durationSec = durationSec.toInt(),
                            aspectRatio = aspectRatio,
                            caption = motionCaption
                        )
                    },
                    enabled = selectedImagePath.isNotBlank() && !renderState.isRendering,
                    modifier = Modifier.fillMaxWidth().testTag("animate_export_mp4_button")
                ) {
                    Icon(Icons.Default.SlowMotionVideo, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Render Animated MP4")
                }
            }
        }

        item {
            RenderProgressCard(
                renderState = renderState,
                onCancel = { studioVm.cancelRender() },
                onShareFile = { path -> FileExportHelper.shareFile(context, File(path), "video/mp4", "Share Animated Video") }
            )
        }
    }
}
