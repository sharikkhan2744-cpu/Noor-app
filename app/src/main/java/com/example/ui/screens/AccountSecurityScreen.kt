package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AddLink
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.LockReset
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.auth.signOutUser
import com.example.ui.components.StatusPill
import com.example.ui.components.StudioSectionCard
import com.example.ui.viewmodel.AuthViewModel
import com.example.ui.viewmodel.SensitiveSecurityAction
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.PhoneAuthProvider
import java.text.DateFormat
import java.util.Date

@Composable
fun AccountSecurityScreen(
    authVm: AuthViewModel,
    onSignedOut: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val state by authVm.securityUi.collectAsStateWithLifecycle()
    val snap = state.snapshot

    var editingName by remember { mutableStateOf(false) }
    var nameDraft by remember(snap.displayName) { mutableStateOf(snap.displayName) }

    LaunchedEffect(Unit) {
        authVm.refreshSecuritySnapshot()
    }

    val createdDateText = remember(snap.createdAtMillis) {
        if (snap.createdAtMillis > 0L) {
            DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
                .format(Date(snap.createdAtMillis))
        } else {
            "Unavailable"
        }
    }
    val lastSignInText = remember(snap.lastSignInMillis) {
        if (snap.lastSignInMillis > 0L) {
            DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
                .format(Date(snap.lastSignInMillis))
        } else {
            "Active session"
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 980.dp)
            .testTag("account_security_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        if (state.isBusy) {
            item { LinearProgressIndicator(modifier = Modifier.fillMaxWidth()) }
        }

        state.errorMessage?.let { err ->
            item {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = err,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }
        }

        state.infoMessage?.let { info ->
            item {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = info,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }
        }

        item {
            StudioSectionCard(
                title = "User Profile & Verified Identity",
                subtitle = "UID: ${snap.uid.take(14)}${if (snap.uid.length > 14) "…" else ""} • Preserved across all linked methods",
                headerAction = {
                    IconButton(
                        onClick = { authVm.reloadProfileFromFirebase() },
                        enabled = !state.isBusy,
                        modifier = Modifier.testTag("security_refresh_profile_button")
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh profile verification status")
                    }
                }
            ) {
                if (editingName) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = nameDraft,
                            onValueChange = { nameDraft = it },
                            label = { Text("Display Name") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = {
                                authVm.updateProfileName(nameDraft)
                                editingName = false
                            },
                            enabled = !state.isBusy
                        ) {
                            Text("Save")
                        }
                        TextButton(onClick = { editingName = false }) { Text("Cancel") }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Badge, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text("Display Name", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    text = snap.displayName.ifBlank { "Creator" },
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                        IconButton(
                            onClick = { editingName = true },
                            modifier = Modifier.testTag("security_edit_name_button")
                        ) {
                            Icon(Icons.Default.Edit, contentDescription = "Edit display name")
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Email Address", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    text = snap.email.ifBlank { "Not linked" },
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                            if (snap.email.isNotBlank()) {
                                StatusPill(
                                    text = if (snap.isEmailVerified) "Verified" else "Unverified",
                                    containerColor = if (snap.isEmailVerified) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.errorContainer,
                                    contentColor = if (snap.isEmailVerified) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onErrorContainer,
                                    icon = if (snap.isEmailVerified) Icons.Default.CheckCircle else Icons.Default.Warning
                                )
                            }
                        }

                        if (snap.email.isNotBlank() && !snap.isEmailVerified) {
                            OutlinedButton(
                                onClick = { authVm.sendAccountEmailVerification() },
                                enabled = !state.isBusy,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Default.Email, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Send Verification Email")
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Mobile Number", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    text = snap.phoneNumber.ifBlank { "Not linked" },
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                            if (snap.phoneNumber.isNotBlank()) {
                                StatusPill(
                                    text = "SMS Verified",
                                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                    icon = Icons.Default.VerifiedUser
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Account Created", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(createdDateText, style = MaterialTheme.typography.bodySmall)
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Last Sign-In", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(lastSignInText, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        }

        item {
            StudioSectionCard(
                title = "Connected Login Methods (${snap.linkedProviders.size})",
                subtitle = "All additions, updates, and unlinking trigger mandatory identity re-verification"
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    // 1. Mobile Phone OTP Method
                    LinkedMethodRow(
                        title = "Mobile Number (SMS OTP)",
                        subtitle = if (snap.hasPhone) "Linked: ${snap.phoneNumber}" else "Add +91 or international mobile OTP login",
                        isLinked = snap.hasPhone,
                        canUnlink = snap.linkedProviders.size > 1,
                        primaryTag = "security_manage_phone_button",
                        unlinkTag = "security_unlink_phone_button",
                        primaryLabel = if (snap.hasPhone) "Update Number" else "Add Mobile OTP",
                        onPrimaryAction = {
                            authVm.requestSensitiveAction(
                                if (snap.hasPhone) SensitiveSecurityAction.UpdatePhone else SensitiveSecurityAction.LinkPhone
                            )
                        },
                        onUnlink = {
                            authVm.requestSensitiveAction(
                                SensitiveSecurityAction.UnlinkProvider(PhoneAuthProvider.PROVIDER_ID, "Mobile Phone OTP")
                            )
                        }
                    )

                    // 2. Email & Password Method
                    LinkedMethodRow(
                        title = "Email & Password",
                        subtitle = if (snap.hasEmailPassword) "Linked: ${snap.email}" else "Add email + password or passwordless link login",
                        isLinked = snap.hasEmailPassword,
                        canUnlink = snap.linkedProviders.size > 1,
                        primaryTag = "security_manage_email_button",
                        unlinkTag = "security_unlink_email_button",
                        primaryLabel = if (snap.hasEmailPassword) "Change Email" else "Add Email Login",
                        onPrimaryAction = {
                            authVm.requestSensitiveAction(
                                if (snap.hasEmailPassword) SensitiveSecurityAction.ChangeEmail else SensitiveSecurityAction.LinkEmailPassword
                            )
                        },
                        onUnlink = {
                            authVm.requestSensitiveAction(
                                SensitiveSecurityAction.UnlinkProvider(EmailAuthProvider.PROVIDER_ID, "Email & Password")
                            )
                        }
                    )

                    // 3. Google Sign-In Method
                    LinkedMethodRow(
                        title = "Google Account",
                        subtitle = if (snap.hasGoogle) "Connected via Google Identity" else "Connect Google for one-tap Credential Manager login",
                        isLinked = snap.hasGoogle,
                        canUnlink = snap.linkedProviders.size > 1,
                        primaryTag = "security_manage_google_button",
                        unlinkTag = "security_unlink_google_button",
                        primaryLabel = if (snap.hasGoogle) "Linked" else "Link Google",
                        primaryEnabled = !snap.hasGoogle,
                        onPrimaryAction = {
                            authVm.requestSensitiveAction(SensitiveSecurityAction.LinkGoogle)
                        },
                        onUnlink = {
                            authVm.requestSensitiveAction(
                                SensitiveSecurityAction.UnlinkProvider(GoogleAuthProvider.PROVIDER_ID, "Google Account")
                            )
                        }
                    )
                }
            }
        }

        item {
            StudioSectionCard(
                title = "Account Security & Protections",
                subtitle = "Active safeguards for Islamic Studio AI accounts"
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Security, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "• Mandatory Re-Verification before linking, updating, or removing methods\n" +
                                "• No automatic unverified account merges (prevents data overwrite)\n" +
                                "• OTP rate limiting (60s cooldown, max 5 sends/15m, max 5 verification tries, 5m expiry)",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    if (snap.hasEmailPassword && snap.email.isNotBlank()) {
                        OutlinedButton(
                            onClick = { authVm.sendAccountPasswordReset() },
                            enabled = !state.isBusy,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("security_password_reset_button")
                        ) {
                            Icon(Icons.Default.LockReset, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Send Password Reset Email")
                        }
                    }
                    Button(
                        onClick = {
                            signOutUser(
                                credentialManager = credentialManager,
                                scope = scope,
                                onSignOutComplete = onSignedOut
                            )
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("security_sign_out_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Secure Sign Out")
                    }
                }
            }
        }
    }

    AccountSecurityDialogsHost(
        authVm = authVm,
        credentialManager = credentialManager
    )
}

@Composable
private fun LinkedMethodRow(
    title: String,
    subtitle: String,
    isLinked: Boolean,
    canUnlink: Boolean,
    primaryTag: String,
    unlinkTag: String,
    primaryLabel: String,
    primaryEnabled: Boolean = true,
    onPrimaryAction: () -> Unit,
    onUnlink: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                StatusPill(
                    text = if (isLinked) "Connected" else "Not Linked",
                    containerColor = if (isLinked) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = if (isLinked) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onPrimaryAction,
                    enabled = primaryEnabled,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag(primaryTag)
                ) {
                    Icon(
                        imageVector = if (title.contains("Mobile")) Icons.Default.PhoneAndroid else Icons.Default.AddLink,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(primaryLabel)
                }
                if (isLinked) {
                    OutlinedButton(
                        onClick = onUnlink,
                        enabled = canUnlink,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag(unlinkTag)
                    ) {
                        Icon(
                            Icons.Default.DeleteOutline,
                            contentDescription = "Remove $title",
                            tint = if (canUnlink) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
