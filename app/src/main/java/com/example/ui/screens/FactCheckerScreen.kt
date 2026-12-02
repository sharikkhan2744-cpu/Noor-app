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
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.ImportContacts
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.FactCheckStatus
import com.example.ui.components.FactWarningNotice
import com.example.ui.components.StatusPill
import com.example.ui.components.StudioEmptyState
import com.example.ui.components.StudioErrorBanner
import com.example.ui.components.StudioLoadingBox
import com.example.ui.components.StudioSectionCard
import com.example.ui.theme.AmberGoldDark
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.DeepObsidianInk
import com.example.ui.theme.SacredEmeraldContainer
import com.example.ui.theme.SacredEmeraldLight
import com.example.ui.theme.WarningAmber
import com.example.ui.viewmodel.IslamicLibraryViewModel
import com.example.ui.viewmodel.StudioViewModel
import com.example.ui.viewmodel.UiState

@Composable
fun FactCheckerScreen(
    islamicVm: IslamicLibraryViewModel,
    studioVm: StudioViewModel
) {
    val factCheckState by islamicVm.factCheckState.collectAsStateWithLifecycle()
    val scriptDraft by studioVm.scriptDraft.collectAsStateWithLifecycle()

    var inputScript by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 980.dp),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            FactWarningNotice(
                text = "Strict Historical Fact Checker: Every claim is audited against 7 strict states (VERIFIED, SUPPORTED BY SOURCE, HISTORICAL REPORT, DISPUTED, WEAK OR UNCERTAIN, UNVERIFIED, SOURCE NOT FOUND). Sources are never fabricated."
            )
        }

        item {
            StudioSectionCard(
                title = "Audit Documentary Script or Claims",
                subtitle = "Paste narration or import your active Script Studio draft"
            ) {
                OutlinedTextField(
                    value = inputScript,
                    onValueChange = { inputScript = it },
                    label = { Text("Script or Historical Claims to Fact-Check") },
                    minLines = 5,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("fact_check_input")
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            if (scriptDraft.isNotBlank()) inputScript = scriptDraft
                        },
                        enabled = scriptDraft.isNotBlank(),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.ImportContacts, contentDescription = null)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Load Active Script")
                    }
                    Button(
                        onClick = { islamicVm.runFactCheck(inputScript) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("run_fact_check_button")
                    ) {
                        Icon(Icons.Default.FactCheck, contentDescription = null)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Fact Check Now")
                    }
                }
            }
        }

        when (val st = factCheckState) {
            null -> item {
                StudioEmptyState(
                    icon = Icons.Default.FactCheck,
                    title = "No Claims Audited Yet",
                    message = "Paste historical or Islamic narration above and tap Fact Check Now."
                )
            }
            is UiState.Loading -> item {
                StudioLoadingBox("Auditing claims and classifying source reliability...")
            }
            is UiState.Error -> item {
                StudioErrorBanner(
                    message = st.message,
                    onRetry = { islamicVm.runFactCheck(inputScript) }
                )
            }
            is UiState.Success -> {
                items(st.data) { claim ->
                    val (bgColor, fgColor) = when (claim.status) {
                        FactCheckStatus.VERIFIED,
                        FactCheckStatus.SUPPORTED_BY_SOURCE -> SacredEmeraldContainer to SacredEmeraldLight
                        FactCheckStatus.HISTORICAL_REPORT -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
                        FactCheckStatus.DISPUTED,
                        FactCheckStatus.WEAK_OR_UNCERTAIN -> AmberGoldDark to DeepObsidianInk
                        FactCheckStatus.UNVERIFIED,
                        FactCheckStatus.SOURCE_NOT_FOUND -> CrimsonContainer to CrimsonError
                    }

                    StudioSectionCard(
                        title = claim.claim,
                        subtitle = claim.reportType
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            StatusPill(
                                text = claim.status.label,
                                containerColor = bgColor,
                                contentColor = fgColor
                            )
                            Text("Book: ${claim.bookName.ifBlank { "Not specified" }}", style = MaterialTheme.typography.bodySmall)
                            Text("Author / Compiler: ${claim.author.ifBlank { "Not specified" }}", style = MaterialTheme.typography.bodySmall)
                            Text("Reference: ${claim.reference.ifBlank { "Source not verified" }}", style = MaterialTheme.typography.bodySmall)
                            if (claim.conflictingVersions.isNotBlank()) {
                                Text(
                                    text = "Conflicting Accounts: ${claim.conflictingVersions}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = WarningAmber
                                )
                            }
                            if (claim.warningNote.isNotBlank()) {
                                FactWarningNotice(text = claim.warningNote)
                            }
                        }
                    }
                }
            }
        }
    }
}
