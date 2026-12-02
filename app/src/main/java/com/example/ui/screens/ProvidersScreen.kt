package com.example.ui.screens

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SettingsSuggest
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.ProviderCategory
import com.example.data.model.ProviderConnectionStatus
import com.example.data.model.ProviderStatusItem
import com.example.ui.components.FactWarningNotice
import com.example.ui.components.StatusPill
import com.example.ui.components.StudioSectionCard
import com.example.ui.theme.AmberGoldDark
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.DeepObsidianInk
import com.example.ui.theme.SacredEmeraldContainer
import com.example.ui.theme.SacredEmeraldLight
import com.example.ui.viewmodel.IslamicLibraryViewModel
import com.example.ui.viewmodel.StudioViewModel

@Composable
fun ProvidersScreen(
    studioVm: StudioViewModel,
    islamicVm: IslamicLibraryViewModel
) {
    val providers by studioVm.providersState.collectAsStateWithLifecycle()
    val externalConfigs by studioVm.externalConfigs.collectAsStateWithLifecycle()
    val resourceHealth by studioVm.resourceHealth.collectAsStateWithLifecycle()
    val downloadedSurahs by islamicVm.downloadedSurahs.collectAsStateWithLifecycle()
    val downloadedHadithBooks by islamicVm.downloadedHadithBooks.collectAsStateWithLifecycle()

    LaunchedEffect(downloadedSurahs.size, downloadedHadithBooks.size) {
        studioVm.refreshResourceHealth(downloadedSurahs.size, downloadedHadithBooks.size)
    }

    var configTarget by remember { mutableStateOf<ProviderStatusItem?>(null) }
    var endpointInput by remember { mutableStateOf("") }
    var apiKeyInput by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 980.dp),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            FactWarningNotice(
                text = "Honest Provider Status & Security: Built-in Firebase AI Logic, AlQuran.cloud, Hadith CDN, and On-Device DSP/MediaCodec work out of the box. External third-party video/lip-sync/cloning providers stay marked Setup Required until you configure your own endpoint & bearer key (stored privately in on-device DataStore, never exposed in logs or Firestore)."
            )
        }

        item {
            val report = resourceHealth
            StudioSectionCard(
                title = "Automatic Media Resource Manager",
                subtitle = if (report != null) {
                    "Device & dataset health: ${report.readyCount} of ${report.totalChecks} subsystems ready"
                } else {
                    "Auditing MediaCodec, SpeechRecognizer, fonts, TTS packs, and offline datasets..."
                },
                headerAction = {
                    OutlinedButton(onClick = {
                        studioVm.refreshResourceHealth(downloadedSurahs.size, downloadedHadithBooks.size)
                    }) {
                        Icon(Icons.Default.Refresh, contentDescription = null)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Re-Scan")
                    }
                }
            ) {
                if (report != null) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        report.items.forEach { check ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (check.available) Icons.Default.CheckCircle else Icons.Default.WarningAmber,
                                    contentDescription = null,
                                    tint = if (check.available) SacredEmeraldLight else AmberGoldDark
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("${check.name} (${check.category})", style = MaterialTheme.typography.labelLarge)
                                    Text(
                                        check.detail,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        ProviderCategory.entries.forEach { category ->
            val groupItems = providers.filter { it.category == category }
            if (groupItems.isNotEmpty()) {
                item(key = "cat_${category.name}") {
                    Text(
                        text = category.displayName,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                items(groupItems, key = { it.id }) { item ->
                    val (pillBg, pillFg, pillIcon) = when (item.status) {
                        ProviderConnectionStatus.CONNECTED,
                        ProviderConnectionStatus.AVAILABLE_ON_DEVICE -> Triple(
                            SacredEmeraldContainer,
                            SacredEmeraldLight,
                            Icons.Default.CheckCircle
                        )
                        ProviderConnectionStatus.SETUP_REQUIRED -> Triple(
                            AmberGoldDark,
                            DeepObsidianInk,
                            Icons.Default.SettingsSuggest
                        )
                        ProviderConnectionStatus.UNAVAILABLE,
                        ProviderConnectionStatus.ERROR -> Triple(
                            CrimsonContainer,
                            CrimsonError,
                            Icons.Default.ErrorOutline
                        )
                    }

                    StudioSectionCard(
                        title = item.name,
                        subtitle = item.endpointHint,
                        headerAction = {
                            StatusPill(
                                text = item.status.label,
                                containerColor = pillBg,
                                contentColor = pillFg,
                                icon = pillIcon
                            )
                        }
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Supported: ${item.supportedFunctions.joinToString(" • ")}",
                                style = MaterialTheme.typography.bodySmall
                            )
                            Text(
                                text = item.setupGuide,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (!item.lastError.isNullOrBlank()) {
                                Text(
                                    text = "Last Check: ${item.lastError}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            if (item.usageNote.isNotBlank()) {
                                Text(
                                    text = item.usageNote,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedButton(
                                    onClick = { studioVm.testProviderConnection(item) },
                                    modifier = Modifier.testTag("test_provider_${item.id}")
                                ) {
                                    Icon(Icons.Default.NetworkCheck, contentDescription = null)
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Test Connection")
                                }
                                if (!item.isBuiltIn) {
                                    Button(
                                        onClick = {
                                            val existing = externalConfigs[item.id]
                                            endpointInput = existing?.baseUrl ?: item.endpointHint
                                            apiKeyInput = ""
                                            configTarget = item
                                        },
                                        modifier = Modifier.testTag("configure_provider_${item.id}")
                                    ) {
                                        Icon(Icons.Default.Settings, contentDescription = null)
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Configure")
                                    }
                                    if (externalConfigs[item.id]?.hasApiKey == true) {
                                        OutlinedButton(onClick = { studioVm.disconnectExternalProvider(item.id) }) {
                                            Icon(Icons.Default.LinkOff, contentDescription = "Disconnect")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (configTarget != null) {
        AlertDialog(
            onDismissRequest = { configTarget = null },
            title = { Text("Configure ${configTarget!!.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Credentials are stored privately on-device in DataStore and never synced to Firestore.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = endpointInput,
                        onValueChange = { endpointInput = it },
                        label = { Text("HTTPS Endpoint URL") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = apiKeyInput,
                        onValueChange = { apiKeyInput = it },
                        label = { Text("API Key / Bearer Token") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (configTarget!!.id == "cloud_openai_gpt") {
                        val openAiModel by studioVm.openAiModelState.collectAsStateWithLifecycle()
                        var selectedModel by remember(configTarget!!.id) { mutableStateOf(openAiModel) }
                        com.example.ui.components.ChipOptionSelector(
                            label = "Default GPT Model",
                            options = com.example.data.remote.OpenAiGptService.AVAILABLE_MODELS,
                            selected = selectedModel,
                            onSelect = { selectedModel = it }
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Button(
                            onClick = {
                                studioVm.setOpenAiProviderKey(endpointInput, apiKeyInput, selectedModel)
                                configTarget = null
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Save OpenAI Key & Model") }
                    }
                }
            },
            confirmButton = {
                if (configTarget!!.id != "cloud_openai_gpt") {
                    Button(onClick = {
                        studioVm.saveExternalProvider(configTarget!!.id, endpointInput, apiKeyInput)
                        configTarget = null
                    }) { Text("Save") }
                }
            },
            dismissButton = {
                TextButton(onClick = { configTarget = null }) { Text("Cancel") }
            }
        )
    }
}
