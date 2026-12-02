package com.example.ui.screens

import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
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
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Slider
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.core.FileExportHelper
import com.example.data.model.ColorGradeConfig
import com.example.data.model.ColorShadePreset
import com.example.data.model.MediaAssetType
import com.example.media.VideoCompilerEngine
import com.example.ui.components.ChipOptionSelector
import com.example.ui.components.SacredProtectionBadge
import com.example.ui.components.StudioErrorBanner
import com.example.ui.components.StudioLoadingBox
import com.example.ui.components.StudioSectionCard
import com.example.ui.viewmodel.StudioViewModel
import com.example.ui.viewmodel.UiState
import java.io.File

@Composable
fun ImageStudioScreen(studioVm: StudioViewModel) {
    val context = LocalContext.current
    val generatedBitmap by studioVm.generatedImageBitmap.collectAsStateWithLifecycle()
    val generatedPath by studioVm.generatedImagePath.collectAsStateWithLifecycle()
    val isGenerating by studioVm.isGeneratingImage.collectAsStateWithLifecycle()
    val imageError by studioVm.imageError.collectAsStateWithLifecycle()
    val mediaState by studioVm.mediaAssetsState.collectAsStateWithLifecycle()
    val settings by studioVm.settingsState.collectAsStateWithLifecycle()

    var title by remember { mutableStateOf("") }
    var prompt by remember { mutableStateOf("") }
    var negativePrompt by remember { mutableStateOf("watermark, text overlay, distorted") }
    var category by remember { mutableStateOf("Historical Architecture") }
    var style by remember { mutableStateOf("Cinematic") }
    var aspectRatio by remember { mutableStateOf("16:9") }
    var resolution by remember { mutableStateOf("1K") }
    var editInstruction by remember { mutableStateOf("") }

    var pickedEditBitmap by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    var photoGrade by remember { mutableStateOf(ColorGradeConfig()) }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            context.contentResolver.openInputStream(uri)?.use { input ->
                pickedEditBitmap = BitmapFactory.decodeStream(input)
            }
        }
    }

    val imageHistory = (mediaState as? UiState.Success)?.data
        ?.filter { it.assetType == MediaAssetType.IMAGE.name }.orEmpty()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 980.dp),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            StudioSectionCard(
                title = "AI Image Generation Studio (Nano Banana 2.1)",
                subtitle = "Generate, enhance, edit, and reuse high-res visuals in your video projects"
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Asset Title") },
                    placeholder = { Text("e.g., Andalusia Courtyard Sunlight") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = prompt,
                    onValueChange = { prompt = it },
                    label = { Text("Visual Prompt") },
                    placeholder = { Text("Describe scene, lighting, architecture, mood, and composition") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth().testTag("image_prompt_input")
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = negativePrompt,
                    onValueChange = { negativePrompt = it },
                    label = { Text("Negative Prompt") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                ChipOptionSelector(
                    label = "Subject Category",
                    options = listOf(
                        "Historical Architecture",
                        "Islamic Poster",
                        "YouTube Thumbnail",
                        "Arabic Calligraphy",
                        "Social Media Graphic",
                        "Environment",
                        "Character Silhouette"
                    ),
                    selected = category,
                    onSelect = { category = it }
                )
                Spacer(modifier = Modifier.height(8.dp))
                ChipOptionSelector(
                    label = "Visual Style",
                    options = listOf("Cinematic", "Realistic", "Historical", "Geometric Art", "Artistic Watercolor", "Minimalist"),
                    selected = style,
                    onSelect = { style = it }
                )
                Spacer(modifier = Modifier.height(8.dp))
                ChipOptionSelector(
                    label = "Aspect Ratio",
                    options = listOf("16:9", "9:16", "1:1", "4:3", "3:4"),
                    selected = aspectRatio,
                    onSelect = { aspectRatio = it }
                )
                Spacer(modifier = Modifier.height(8.dp))
                ChipOptionSelector(
                    label = "Output Resolution",
                    options = listOf("1K", "2K"),
                    selected = resolution,
                    onSelect = { resolution = it }
                )
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            if (prompt.isNotBlank()) {
                                studioVm.enhanceScenePrompt("$category: $prompt", aspectRatio, "STATIC") {
                                    prompt = it
                                }
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Enhance")
                    }
                    Button(
                        onClick = {
                            studioVm.generateStudioImage(title, "$category ($style): $prompt", negativePrompt, style, aspectRatio, resolution)
                        },
                        enabled = !isGenerating,
                        modifier = Modifier.weight(1f).testTag("generate_image_button")
                    ) {
                        Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Generate")
                    }
                }
                if (isGenerating) {
                    Spacer(modifier = Modifier.height(8.dp))
                    StudioLoadingBox("Synthesizing image via Nano Banana 2.1 (30-60s)...")
                }
                if (imageError != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    StudioErrorBanner(imageError!!)
                }
            }
        }

        if (generatedBitmap != null) {
            item {
                StudioSectionCard(
                    title = "Generated Output",
                    subtitle = "Saved automatically to Media Library",
                    headerAction = if (generatedPath != null) {
                        {
                            OutlinedButton(onClick = {
                                FileExportHelper.shareFile(context, File(generatedPath!!), "image/png", "Share Image")
                            }) {
                                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Share")
                            }
                        }
                    } else null
                ) {
                    Image(
                        bitmap = generatedBitmap!!.asImageBitmap(),
                        contentDescription = "Generated studio image",
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(230.dp)
                            .clip(RoundedCornerShape(14.dp)),
                        contentScale = ContentScale.Fit
                    )
                }
            }
        }

        item {
            StudioSectionCard(
                title = "Image Editing, Background Removal & Variations",
                subtitle = "Select a photo via Android Photo Picker or edit your latest generated image"
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {
                        photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }) {
                        Text("Pick Photo")
                    }
                    if (generatedBitmap != null) {
                        OutlinedButton(onClick = { pickedEditBitmap = generatedBitmap }) {
                            Text("Use Latest Generated")
                        }
                    }
                }
                if (pickedEditBitmap != null) {
                    val liveFilter = remember(photoGrade) {
                        ColorFilter.colorMatrix(ColorMatrix(VideoCompilerEngine.buildColorMatrixArray(photoGrade)))
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Image(
                        bitmap = pickedEditBitmap!!.asImageBitmap(),
                        contentDescription = "Reference image for edit",
                        colorFilter = liveFilter,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(170.dp)
                            .clip(RoundedCornerShape(12.dp)),
                        contentScale = ContentScale.Crop
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("On-Device Color & Tone Grade (${photoGrade.presetName})", style = MaterialTheme.typography.labelLarge)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ColorShadePreset.entries.forEach { preset ->
                            FilterChip(
                                selected = photoGrade.presetName == preset.label,
                                onClick = { photoGrade = ColorGradeConfig.forPreset(preset) },
                                label = { Text(preset.label) }
                            )
                        }
                    }
                    Text("Brightness ${String.format("%.2f", photoGrade.brightness)} • Contrast ${String.format("%.2f", photoGrade.contrast)} • Saturation ${String.format("%.2f", photoGrade.saturation)}", style = MaterialTheme.typography.labelSmall)
                    Slider(
                        value = photoGrade.brightness,
                        onValueChange = { photoGrade = photoGrade.copy(presetName = "Custom", brightness = it) },
                        valueRange = -0.4f..0.4f
                    )
                    Slider(
                        value = photoGrade.contrast,
                        onValueChange = { photoGrade = photoGrade.copy(presetName = "Custom", contrast = it) },
                        valueRange = 0.6f..1.8f
                    )
                    Slider(
                        value = photoGrade.saturation,
                        onValueChange = { photoGrade = photoGrade.copy(presetName = "Custom", saturation = it) },
                        valueRange = 0f..2.0f
                    )
                    OutlinedButton(
                        onClick = {
                            studioVm.applyLocalPhotoGrade(
                                inputBitmap = pickedEditBitmap!!,
                                colorGrade = photoGrade,
                                label = photoGrade.presetName,
                                aspectRatio = aspectRatio
                            )
                        },
                        enabled = !isGenerating,
                        modifier = Modifier.fillMaxWidth().testTag("save_local_photo_edit_button")
                    ) {
                        Text("Save On-Device Photo Edit (Works Offline)")
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = editInstruction,
                        onValueChange = { editInstruction = it },
                        label = { Text("AI Edit / Variation Instruction") },
                        placeholder = { Text("e.g., Shift lighting to golden sunset and add warm mist") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                studioVm.editStudioImage(
                                    pickedEditBitmap!!,
                                    "Isolate the main foreground subject cleanly against a solid pure white backdrop, removing the existing background.",
                                    aspectRatio
                                )
                            },
                            enabled = !isGenerating,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Remove BG")
                        }
                        Button(
                            onClick = {
                                studioVm.editStudioImage(pickedEditBitmap!!, editInstruction, aspectRatio)
                            },
                            enabled = !isGenerating,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Edit, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Apply AI Edit")
                        }
                    }
                }
            }
        }

        if (imageHistory.isNotEmpty()) {
            item {
                StudioSectionCard(title = "Saved Image History (${imageHistory.size})") {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(imageHistory, key = { it.id }) { asset ->
                            Column(modifier = Modifier.width(130.dp)) {
                                AsyncImage(
                                    model = File(asset.localPath),
                                    contentDescription = asset.title,
                                    modifier = Modifier
                                        .size(130.dp, 90.dp)
                                        .clip(RoundedCornerShape(10.dp)),
                                    contentScale = ContentScale.Crop
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(asset.title, style = MaterialTheme.typography.bodySmall, maxLines = 1)
                            }
                        }
                    }
                }
            }
        }
    }
}
