package com.example.auth

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp

/**
 * Reusable 'Login via Mobile' & SMS OTP Verification component.
 * Defaults to India (+91) while supporting international E.164 dial codes.
 */
@Composable
fun MobileLoginCard(
    selectedCountry: CountryDialCode,
    phoneInput: String,
    otpCode: String,
    isOtpStepActive: Boolean,
    sentPhoneE164: String,
    resendSecondsRemaining: Int,
    expirySecondsRemaining: Int,
    remainingAttempts: Int,
    isLoading: Boolean,
    primaryButtonLabel: String = "Verify & Sign In",
    onSelectCountry: (CountryDialCode) -> Unit,
    onPhoneChange: (String) -> Unit,
    onSendOtp: () -> Unit,
    onOtpChange: (String) -> Unit,
    onVerifyOtp: () -> Unit,
    onResendOtp: () -> Unit,
    onChangePhoneNumber: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (!isOtpStepActive) {
            Text(
                text = "Login via Mobile Number",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.secondary
            )
            CountryCodeAndPhoneRow(
                selectedCountry = selectedCountry,
                phoneInput = phoneInput,
                enabled = !isLoading,
                onSelectCountry = onSelectCountry,
                onPhoneChange = onPhoneChange
            )
            Button(
                onClick = onSendOtp,
                enabled = !isLoading,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp)
                    .testTag("send_otp_button"),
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
                    Icon(Icons.Default.PhoneAndroid, contentDescription = "Send SMS OTP", modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Send OTP", fontWeight = FontWeight.Bold)
                }
            }
            Text(
                text = "Uses real Firebase SMS verification (international numbers supported).",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "SMS OTP sent to $sentPhoneE164",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        val mins = expirySecondsRemaining / 60
                        val secs = expirySecondsRemaining % 60
                        val expiryFormatted = "%d:%02d".format(mins, secs)
                        Text(
                            text = if (expirySecondsRemaining > 0) {
                                "Code expires in $expiryFormatted • $remainingAttempts attempts left"
                            } else {
                                "OTP expired — tap Resend OTP below"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f)
                        )
                    }
                    TextButton(
                        onClick = onChangePhoneNumber,
                        enabled = !isLoading,
                        modifier = Modifier.testTag("change_phone_button")
                    ) {
                        Icon(Icons.Default.Edit, contentDescription = "Edit mobile number", modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Edit")
                    }
                }
            }

            SixDigitOtpDisplayRow(otpCode = otpCode)

            OutlinedTextField(
                value = otpCode,
                onValueChange = onOtpChange,
                label = { Text("Enter 6-Digit OTP") },
                placeholder = { Text("6-digit SMS code") },
                singleLine = true,
                enabled = !isLoading,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("otp_code_input")
            )

            Button(
                onClick = onVerifyOtp,
                enabled = !isLoading && otpCode.length == 6 && expirySecondsRemaining > 0 && remainingAttempts > 0,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp)
                    .testTag("verify_otp_button"),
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
                    Icon(Icons.Default.VerifiedUser, contentDescription = "Verify OTP", modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(primaryButtonLabel, fontWeight = FontWeight.Bold)
                }
            }

            OutlinedButton(
                onClick = onResendOtp,
                enabled = !isLoading && resendSecondsRemaining == 0,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("resend_otp_button"),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Default.Refresh, contentDescription = "Resend OTP", modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (resendSecondsRemaining > 0) {
                        "Resend OTP in ${resendSecondsRemaining}s"
                    } else {
                        "Resend OTP"
                    }
                )
            }
        }
    }
}

@Composable
fun CountryCodeAndPhoneRow(
    selectedCountry: CountryDialCode,
    phoneInput: String,
    enabled: Boolean,
    onSelectCountry: (CountryDialCode) -> Unit,
    onPhoneChange: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier
                    .heightIn(min = 56.dp)
                    .clickable(enabled = enabled) { expanded = true }
                    .testTag("country_code_selector")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${selectedCountry.flagEmoji} ${selectedCountry.code}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(
                        imageVector = Icons.Default.ArrowDropDown,
                        contentDescription = "Select country code"
                    )
                }
            }

            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false }
            ) {
                COUNTRY_DIAL_CODES.forEach { country ->
                    DropdownMenuItem(
                        text = {
                            Text("${country.flagEmoji} ${country.name} (${country.code})")
                        },
                        onClick = {
                            onSelectCountry(country)
                            expanded = false
                        }
                    )
                }
            }
        }

        OutlinedTextField(
            value = phoneInput,
            onValueChange = onPhoneChange,
            label = { Text("Mobile Number") },
            placeholder = { Text(if (selectedCountry.code == "+91") "9876543210" else "Phone digits") },
            singleLine = true,
            enabled = enabled,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            modifier = Modifier
                .weight(1f)
                .testTag("mobile_phone_input")
        )
    }
}

@Composable
private fun SixDigitOtpDisplayRow(otpCode: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        repeat(6) { idx ->
            val char = otpCode.getOrNull(idx)?.toString() ?: ""
            val isFilled = char.isNotEmpty()
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp),
                shape = RoundedCornerShape(10.dp),
                color = if (isFilled) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(
                    width = if (isFilled) 1.5.dp else 1.dp,
                    color = if (isFilled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                )
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = char.ifEmpty { "•" },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (isFilled) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
