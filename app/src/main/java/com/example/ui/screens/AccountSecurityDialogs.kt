package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.auth.MobileLoginCard
import com.example.auth.OtpSecurityTracker
import com.example.auth.findActivity
import com.example.ui.viewmodel.AuthViewModel
import com.example.ui.viewmodel.SensitiveSecurityAction

@Composable
fun AccountSecurityDialogsHost(
    authVm: AuthViewModel,
    credentialManager: CredentialManager
) {
    val context = LocalContext.current
    val state by authVm.securityUi.collectAsStateWithLifecycle()
    val snap = state.snapshot

    // STEP 1: MANDATORY RE-VERIFICATION DIALOG BEFORE ANY SENSITIVE SECURITY CHANGE
    if (state.showReverifyDialog && state.pendingAction != null) {
        AlertDialog(
            onDismissRequest = { authVm.dismissReverifyAndActionModals() },
            icon = { Icon(Icons.Default.Security, contentDescription = "Re-verify identity") },
            title = { Text("Re-Verify Your Identity") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Before modifying or removing linked login methods, confirm your identity with an existing verified credential.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    if (state.errorMessage != null) {
                        Text(
                            text = state.errorMessage!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    if (snap.hasGoogle) {
                        Button(
                            onClick = {
                                val act = context.findActivity()
                                if (act != null) authVm.reverifyWithGoogle(act, credentialManager)
                            },
                            enabled = !state.isBusy,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("reverify_google_button")
                        ) {
                            Text("Verify with Linked Google Account")
                        }
                    }
                    if (snap.hasEmailPassword && snap.email.isNotBlank()) {
                        OutlinedTextField(
                            value = state.reverifyPassword,
                            onValueChange = authVm::updateReverifyPassword,
                            label = { Text("Current Account Password (${snap.email})") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("reverify_password_input")
                        )
                        Button(
                            onClick = { authVm.reverifyWithCurrentPassword() },
                            enabled = !state.isBusy && state.reverifyPassword.isNotBlank(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("reverify_password_button")
                        ) {
                            Text("Verify with Current Password")
                        }
                        if (!state.reverifyEmailLinkSent) {
                            OutlinedButton(
                                onClick = { authVm.sendReverifyEmailLink(context) },
                                enabled = !state.isBusy,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("reverify_send_email_link_button")
                            ) {
                                Text("Or Verify via One-Time Email Link")
                            }
                        } else {
                            OutlinedTextField(
                                value = state.reverifyEmailLinkUrl,
                                onValueChange = authVm::updateReverifyEmailLinkUrl,
                                label = { Text("Paste Email Verification Link") },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("reverify_email_link_input")
                            )
                            Button(
                                onClick = { authVm.confirmReverifyEmailLink() },
                                enabled = !state.isBusy && state.reverifyEmailLinkUrl.isNotBlank(),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("reverify_confirm_email_link_button")
                            ) {
                                Text("Confirm Email Link")
                            }
                        }
                    }
                    if (snap.hasPhone && snap.phoneNumber.isNotBlank()) {
                        if (state.reverifyPhoneVerificationId == null) {
                            OutlinedButton(
                                onClick = {
                                    val act = context.findActivity()
                                    if (act != null) authVm.sendReverifyPhoneOtp(act)
                                },
                                enabled = !state.isBusy,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("reverify_send_phone_otp_button")
                            ) {
                                Text("Send SMS OTP to ${snap.phoneNumber}")
                            }
                        } else {
                            OutlinedTextField(
                                value = state.reverifyOtpCode,
                                onValueChange = authVm::updateReverifyOtp,
                                label = { Text("6-Digit Re-Verification OTP") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("reverify_phone_otp_input")
                            )
                            Button(
                                onClick = { authVm.confirmReverifyPhoneOtp() },
                                enabled = !state.isBusy && state.reverifyOtpCode.length == 6,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("reverify_confirm_phone_otp_button")
                            ) {
                                Text("Verify SMS OTP")
                            }
                        }
                    }
                    if (state.isBusy) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(
                    onClick = { authVm.dismissReverifyAndActionModals() },
                    enabled = !state.isBusy
                ) {
                    Text("Cancel")
                }
            }
        )
    }

    // STEP 2: POST-REVERIFICATION EXECUTION MODALS
    when (val verified = state.reverifiedAction) {
        SensitiveSecurityAction.LinkPhone,
        SensitiveSecurityAction.UpdatePhone -> {
            val isUpdate = verified == SensitiveSecurityAction.UpdatePhone
            AlertDialog(
                onDismissRequest = { authVm.dismissReverifyAndActionModals() },
                title = { Text(if (isUpdate) "Update Verified Mobile Number" else "Add Mobile OTP Login") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (state.errorMessage != null) {
                            Text(
                                text = state.errorMessage!!,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                        MobileLoginCard(
                            selectedCountry = state.linkCountry,
                            phoneInput = state.linkPhoneInput,
                            otpCode = state.linkPhoneOtpCode,
                            isOtpStepActive = state.linkPhoneVerificationId != null,
                            sentPhoneE164 = state.linkPhoneE164,
                            resendSecondsRemaining = state.linkPhoneResendSec,
                            expirySecondsRemaining = state.linkPhoneExpirySec,
                            remainingAttempts = (OtpSecurityTracker.MAX_VERIFY_ATTEMPTS - state.linkPhoneAttemptsUsed).coerceAtLeast(0),
                            isLoading = state.isBusy,
                            primaryButtonLabel = if (isUpdate) "Verify & Update Number" else "Verify & Link Number",
                            onSelectCountry = authVm::updateLinkCountry,
                            onPhoneChange = authVm::updateLinkPhoneInput,
                            onSendOtp = {
                                val act = context.findActivity()
                                if (act != null) authVm.sendLinkOrUpdatePhoneOtp(act, isResend = false)
                            },
                            onOtpChange = authVm::updateLinkPhoneOtpCode,
                            onVerifyOtp = authVm::confirmLinkOrUpdatePhoneOtp,
                            onResendOtp = {
                                val act = context.findActivity()
                                if (act != null) authVm.sendLinkOrUpdatePhoneOtp(act, isResend = true)
                            },
                            onChangePhoneNumber = { authVm.resetLinkPhoneOtpStep() }
                        )
                    }
                },
                confirmButton = {},
                dismissButton = {
                    TextButton(onClick = { authVm.dismissReverifyAndActionModals() }) {
                        Text("Close")
                    }
                }
            )
        }

        SensitiveSecurityAction.LinkEmailPassword -> {
            AlertDialog(
                onDismissRequest = { authVm.dismissReverifyAndActionModals() },
                title = { Text("Add Email & Password Login") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "Link an email and password to your existing account. All your Firestore projects and library data stay preserved.",
                            style = MaterialTheme.typography.bodySmall
                        )
                        if (state.errorMessage != null) {
                            Text(state.errorMessage!!, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                        }
                        OutlinedTextField(
                            value = state.linkEmailInput,
                            onValueChange = authVm::updateLinkEmailInput,
                            label = { Text("Email Address") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                            modifier = Modifier.fillMaxWidth().testTag("link_email_input")
                        )
                        OutlinedTextField(
                            value = state.linkPasswordInput,
                            onValueChange = authVm::updateLinkPasswordInput,
                            label = { Text("Password (Min 8 chars, letters + digit)") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            modifier = Modifier.fillMaxWidth().testTag("link_password_input")
                        )
                    }
                },
                confirmButton = {
                    Button(
                        onClick = { authVm.confirmLinkEmailPassword() },
                        enabled = !state.isBusy,
                        modifier = Modifier.testTag("confirm_link_email_button")
                    ) {
                        Text("Link Email Account")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { authVm.dismissReverifyAndActionModals() }) { Text("Cancel") }
                }
            )
        }

        SensitiveSecurityAction.ChangeEmail -> {
            AlertDialog(
                onDismissRequest = { authVm.dismissReverifyAndActionModals() },
                title = { Text("Update Email Address") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "Firebase sends a verification link to your new email address before replacing your primary email.",
                            style = MaterialTheme.typography.bodySmall
                        )
                        if (state.errorMessage != null) {
                            Text(state.errorMessage!!, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                        }
                        OutlinedTextField(
                            value = state.linkEmailInput,
                            onValueChange = authVm::updateLinkEmailInput,
                            label = { Text("New Email Address") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                            modifier = Modifier.fillMaxWidth().testTag("change_email_input")
                        )
                    }
                },
                confirmButton = {
                    Button(
                        onClick = { authVm.confirmChangeEmail() },
                        enabled = !state.isBusy,
                        modifier = Modifier.testTag("confirm_change_email_button")
                    ) {
                        Text("Send Verification Link")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { authVm.dismissReverifyAndActionModals() }) { Text("Cancel") }
                }
            )
        }

        SensitiveSecurityAction.LinkGoogle -> {
            AlertDialog(
                onDismissRequest = { authVm.dismissReverifyAndActionModals() },
                title = { Text("Connect Google Account") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Tap below to choose your Google account via Android Credential Manager and link it to this UID.",
                            style = MaterialTheme.typography.bodySmall
                        )
                        if (state.errorMessage != null) {
                            Text(state.errorMessage!!, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                        }
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            val act = context.findActivity()
                            if (act != null) authVm.confirmLinkGoogle(act, credentialManager)
                        },
                        enabled = !state.isBusy,
                        modifier = Modifier.testTag("confirm_link_google_button")
                    ) {
                        Icon(Icons.Default.VerifiedUser, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Continue with Google")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { authVm.dismissReverifyAndActionModals() }) { Text("Cancel") }
                }
            )
        }

        is SensitiveSecurityAction.UnlinkProvider -> {
            AlertDialog(
                onDismissRequest = { authVm.dismissReverifyAndActionModals() },
                title = { Text("Unlink ${verified.label}?") },
                text = {
                    Text(
                        text = "You will no longer be able to sign in using ${verified.label}. Your studio projects, notes, bookmarks, and settings remain intact on your remaining login methods.",
                        style = MaterialTheme.typography.bodySmall
                    )
                },
                confirmButton = {
                    Button(
                        onClick = { authVm.confirmUnlinkProvider(verified.providerId, verified.label) },
                        enabled = !state.isBusy,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError
                        ),
                        modifier = Modifier.testTag("confirm_unlink_provider_button")
                    ) {
                        Text("Unlink Method", fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { authVm.dismissReverifyAndActionModals() }) { Text("Cancel") }
                }
            )
        }

        null -> Unit
    }
}
