package com.example.auth

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.ui.viewmodel.EmailAuthSubMode

@Composable
fun EmailLoginCard(
    subMode: EmailAuthSubMode,
    emailInput: String,
    passwordInput: String,
    displayNameInput: String,
    pendingEmailLinkTarget: String,
    incomingEmailLink: String,
    isLoading: Boolean,
    onSelectSubMode: (EmailAuthSubMode) -> Unit,
    onEmailChange: (String) -> Unit,
    onPasswordChange: (String) -> Unit,
    onDisplayNameChange: (String) -> Unit,
    onIncomingLinkChange: (String) -> Unit,
    onSignInWithPassword: () -> Unit,
    onSignUpWithPassword: () -> Unit,
    onSendPasswordReset: (String) -> Unit,
    onSendPasswordlessLink: () -> Unit,
    onCompletePasswordlessLink: () -> Unit,
    modifier: Modifier = Modifier
) {
    var passwordVisible by remember { mutableStateOf(false) }
    var showForgotDialog by remember { mutableStateOf(false) }
    var resetEmailDraft by remember(emailInput) { mutableStateOf(emailInput) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = subMode == EmailAuthSubMode.PASSWORD_SIGN_IN,
                onClick = { onSelectSubMode(EmailAuthSubMode.PASSWORD_SIGN_IN) },
                label = { Text("Password Sign In") },
                modifier = Modifier.testTag("email_submode_signin")
            )
            FilterChip(
                selected = subMode == EmailAuthSubMode.SIGN_UP,
                onClick = { onSelectSubMode(EmailAuthSubMode.SIGN_UP) },
                label = { Text("Create Account") },
                modifier = Modifier.testTag("email_submode_signup")
            )
            FilterChip(
                selected = subMode == EmailAuthSubMode.EMAIL_LINK_OTP,
                onClick = { onSelectSubMode(EmailAuthSubMode.EMAIL_LINK_OTP) },
                label = { Text("Email Link (OTP)") },
                modifier = Modifier.testTag("email_submode_link")
            )
        }

        if (subMode == EmailAuthSubMode.SIGN_UP) {
            OutlinedTextField(
                value = displayNameInput,
                onValueChange = onDisplayNameChange,
                label = { Text("Full Name") },
                placeholder = { Text("Creator / Researcher Name") },
                singleLine = true,
                enabled = !isLoading,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("signup_name_input")
            )
        }

        OutlinedTextField(
            value = emailInput,
            onValueChange = onEmailChange,
            label = { Text("Email Address") },
            placeholder = { Text("name@example.com") },
            singleLine = true,
            enabled = !isLoading,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("email_input")
        )

        if (subMode == EmailAuthSubMode.PASSWORD_SIGN_IN || subMode == EmailAuthSubMode.SIGN_UP) {
            OutlinedTextField(
                value = passwordInput,
                onValueChange = onPasswordChange,
                label = { Text("Password") },
                placeholder = {
                    Text(
                        if (subMode == EmailAuthSubMode.SIGN_UP) "Min 8 chars with letter & digit" else "Enter password"
                    )
                },
                singleLine = true,
                enabled = !isLoading,
                visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                trailingIcon = {
                    IconButton(onClick = { passwordVisible = !passwordVisible }) {
                        Icon(
                            imageVector = if (passwordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                            contentDescription = if (passwordVisible) "Hide password" else "Show password"
                        )
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("password_input")
            )

            Button(
                onClick = {
                    if (subMode == EmailAuthSubMode.SIGN_UP) onSignUpWithPassword() else onSignInWithPassword()
                },
                enabled = !isLoading,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp)
                    .testTag("email_submit_button"),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.secondary,
                    contentColor = MaterialTheme.colorScheme.onSecondary
                )
            ) {
                if (isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onSecondary
                    )
                } else {
                    Icon(
                        imageVector = if (subMode == EmailAuthSubMode.SIGN_UP) Icons.Default.PersonAdd else Icons.Default.Lock,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (subMode == EmailAuthSubMode.SIGN_UP) "Create Account & Verify Email" else "Sign In with Email",
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            if (subMode == EmailAuthSubMode.PASSWORD_SIGN_IN) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(
                        onClick = {
                            resetEmailDraft = emailInput
                            showForgotDialog = true
                        },
                        enabled = !isLoading,
                        modifier = Modifier.testTag("forgot_password_button")
                    ) {
                        Text("Forgot Password?")
                    }
                }
            }
        } else {
            Text(
                text = "Passwordless Email Login sends a one-time verified Firebase sign-in link to your inbox.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Button(
                onClick = onSendPasswordlessLink,
                enabled = !isLoading,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp)
                    .testTag("send_email_link_button"),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.secondary,
                    contentColor = MaterialTheme.colorScheme.onSecondary
                )
            ) {
                if (isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onSecondary
                    )
                } else {
                    Icon(Icons.Default.Email, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Send One-Time Email Link", fontWeight = FontWeight.Bold)
                }
            }

            if (pendingEmailLinkTarget.isNotBlank() || incomingEmailLink.isNotBlank()) {
                OutlinedTextField(
                    value = incomingEmailLink,
                    onValueChange = onIncomingLinkChange,
                    label = { Text("Paste Email Sign-In Link (if opened externally)") },
                    placeholder = { Text("https://gen-lang-client-0919240741.firebaseapp.com/...") },
                    singleLine = true,
                    enabled = !isLoading,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("incoming_email_link_input")
                )
                OutlinedButton(
                    onClick = onCompletePasswordlessLink,
                    enabled = !isLoading && incomingEmailLink.isNotBlank(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("complete_email_link_button"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Default.Link, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Complete Email Link Sign-In")
                }
            }
        }
    }

    if (showForgotDialog) {
        AlertDialog(
            onDismissRequest = { showForgotDialog = false },
            title = { Text("Reset Password") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Enter your registered email address to receive a Firebase password reset link.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = resetEmailDraft,
                        onValueChange = { resetEmailDraft = it },
                        label = { Text("Email Address") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showForgotDialog = false
                        onSendPasswordReset(resetEmailDraft)
                    }
                ) {
                    Text("Send Reset Email")
                }
            },
            dismissButton = {
                TextButton(onClick = { showForgotDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}
