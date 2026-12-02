package com.example.ui.viewmodel

import android.app.Activity
import android.content.Context
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.auth.AccountSecuritySnapshot
import com.example.auth.AuthInputValidator
import com.example.auth.AuthRepository
import com.example.auth.COUNTRY_DIAL_CODES
import com.example.auth.CountryDialCode
import com.example.auth.DEFAULT_INDIA_DIAL_CODE
import com.example.auth.OtpSecurityTracker
import com.example.auth.OtpVerificationGate
import com.example.auth.PhoneOtpSendResult
import com.example.auth.RateLimitDecision
import com.example.data.local.ProviderPreferencesStore
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.PhoneAuthProvider
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class AuthLoginTab { MOBILE_OTP, EMAIL }

enum class EmailAuthSubMode { PASSWORD_SIGN_IN, SIGN_UP, EMAIL_LINK_OTP }

sealed interface SensitiveSecurityAction {
    data object LinkEmailPassword : SensitiveSecurityAction
    data object ChangeEmail : SensitiveSecurityAction
    data object LinkPhone : SensitiveSecurityAction
    data object UpdatePhone : SensitiveSecurityAction
    data object LinkGoogle : SensitiveSecurityAction
    data class UnlinkProvider(val providerId: String, val label: String) : SensitiveSecurityAction
}

data class AuthUiState(
    val activeTab: AuthLoginTab = AuthLoginTab.MOBILE_OTP,
    val emailSubMode: EmailAuthSubMode = EmailAuthSubMode.PASSWORD_SIGN_IN,
    val selectedCountry: CountryDialCode = DEFAULT_INDIA_DIAL_CODE,
    val phoneInput: String = "",
    val sentPhoneE164: String = "",
    val verificationId: String? = null,
    val resendToken: PhoneAuthProvider.ForceResendingToken? = null,
    val otpCode: String = "",
    val otpSentAtMs: Long = 0L,
    val resendSecondsRemaining: Int = 0,
    val expirySecondsRemaining: Int = 0,
    val verifyAttemptsUsed: Int = 0,
    val emailInput: String = "",
    val passwordInput: String = "",
    val displayNameInput: String = "",
    val pendingEmailLinkTarget: String = "",
    val incomingEmailLink: String = "",
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val infoMessage: String? = null
) {
    val isOtpEntryVisible: Boolean get() = verificationId != null
    val remainingOtpAttempts: Int
        get() = (OtpSecurityTracker.MAX_VERIFY_ATTEMPTS - verifyAttemptsUsed).coerceAtLeast(0)
}

data class SecurityDashboardUiState(
    val snapshot: AccountSecuritySnapshot = AccountSecuritySnapshot(),
    val isBusy: Boolean = false,
    val errorMessage: String? = null,
    val infoMessage: String? = null,
    val pendingAction: SensitiveSecurityAction? = null,
    val showReverifyDialog: Boolean = false,
    val reverifiedAction: SensitiveSecurityAction? = null,
    // Re-verification sub-state
    val reverifyPassword: String = "",
    val reverifyEmailLinkSent: Boolean = false,
    val reverifyEmailLinkUrl: String = "",
    val reverifyPhoneVerificationId: String? = null,
    val reverifyOtpCode: String = "",
    val reverifySentAtMs: Long = 0L,
    val reverifyResendSec: Int = 0,
    // Action execution form state after re-verification
    val linkCountry: CountryDialCode = DEFAULT_INDIA_DIAL_CODE,
    val linkPhoneInput: String = "",
    val linkPhoneE164: String = "",
    val linkPhoneVerificationId: String? = null,
    val linkPhoneResendToken: PhoneAuthProvider.ForceResendingToken? = null,
    val linkPhoneOtpCode: String = "",
    val linkPhoneSentAtMs: Long = 0L,
    val linkPhoneResendSec: Int = 0,
    val linkPhoneExpirySec: Int = 0,
    val linkPhoneAttemptsUsed: Int = 0,
    val linkEmailInput: String = "",
    val linkPasswordInput: String = ""
)

class AuthViewModel(
    private val appContext: Context,
    private val authRepo: AuthRepository = AuthRepository(context = appContext),
    private val prefsStore: ProviderPreferencesStore = ProviderPreferencesStore(appContext),
    private val otpTracker: OtpSecurityTracker = OtpSecurityTracker()
) : ViewModel() {

    private val _authUi = MutableStateFlow(AuthUiState())
    val authUi: StateFlow<AuthUiState> = _authUi.asStateFlow()

    private val _securityUi = MutableStateFlow(SecurityDashboardUiState())
    val securityUi: StateFlow<SecurityDashboardUiState> = _securityUi.asStateFlow()

    private var loginTimerJob: Job? = null
    private var securityTimerJob: Job? = null

    init {
        viewModelScope.launch {
            val pending = prefsStore.getPendingEmailForLink()
            if (pending.isNotBlank()) {
                _authUi.update { it.copy(pendingEmailLinkTarget = pending, emailInput = pending) }
            }
        }
        refreshSecuritySnapshot()
    }

    fun resetOnSignOut() {
        loginTimerJob?.cancel()
        securityTimerJob?.cancel()
        val preservedIncomingLink = _authUi.value.incomingEmailLink
        val preservedPendingTarget = _authUi.value.pendingEmailLinkTarget
        _authUi.value = AuthUiState(
            incomingEmailLink = preservedIncomingLink,
            pendingEmailLinkTarget = preservedPendingTarget
        )
        _securityUi.value = SecurityDashboardUiState()
    }

    // --- AUTH SCREEN STATE MUTATIONS ---
    fun selectTab(tab: AuthLoginTab) {
        _authUi.update { it.copy(activeTab = tab, errorMessage = null, infoMessage = null) }
    }

    fun selectEmailSubMode(mode: EmailAuthSubMode) {
        _authUi.update { it.copy(emailSubMode = mode, errorMessage = null, infoMessage = null) }
    }

    fun selectCountry(country: CountryDialCode) {
        _authUi.update { it.copy(selectedCountry = country, errorMessage = null) }
    }

    fun updatePhoneInput(raw: String) {
        val cleaned = raw.filter { it.isDigit() || it == ' ' || it == '-' }.take(16)
        _authUi.update { it.copy(phoneInput = cleaned, errorMessage = null) }
    }

    fun updateOtpCode(raw: String) {
        val digits = raw.filter { it.isDigit() }.take(6)
        _authUi.update { it.copy(otpCode = digits, errorMessage = null) }
    }

    fun updateEmailInput(value: String) {
        _authUi.update { it.copy(emailInput = value, errorMessage = null) }
    }

    fun updatePasswordInput(value: String) {
        _authUi.update { it.copy(passwordInput = value, errorMessage = null) }
    }

    fun updateDisplayNameInput(value: String) {
        _authUi.update { it.copy(displayNameInput = value, errorMessage = null) }
    }

    fun updateIncomingEmailLink(value: String) {
        _authUi.update { it.copy(incomingEmailLink = value, errorMessage = null) }
    }

    fun resetPhoneStep() {
        loginTimerJob?.cancel()
        _authUi.update {
            it.copy(
                verificationId = null,
                resendToken = null,
                otpCode = "",
                otpSentAtMs = 0L,
                resendSecondsRemaining = 0,
                expirySecondsRemaining = 0,
                verifyAttemptsUsed = 0,
                errorMessage = null,
                infoMessage = null
            )
        }
    }

    // --- 1. MOBILE OTP LOGIN FLOW ---
    fun sendLoginOtp(activity: Activity, isResend: Boolean = false) {
        val state = _authUi.value
        val phoneResult = if (isResend && state.sentPhoneE164.isNotBlank()) {
            Result.success(state.sentPhoneE164)
        } else {
            AuthInputValidator.normalizePhoneToE164(state.selectedCountry, state.phoneInput)
        }

        val e164 = phoneResult.getOrElse { err ->
            _authUi.update { it.copy(errorMessage = err.message) }
            return
        }

        val now = System.currentTimeMillis()
        when (val decision = otpTracker.canSendOtp(e164, now)) {
            is RateLimitDecision.ResendCooldown -> {
                _authUi.update {
                    it.copy(errorMessage = "Please wait ${decision.secondsRemaining}s before requesting another OTP.")
                }
                return
            }
            is RateLimitDecision.TooManyRequests -> {
                _authUi.update {
                    it.copy(errorMessage = "Too many OTP requests for $e164. Please wait ~${decision.minutesRemaining} min.")
                }
                return
            }
            RateLimitDecision.Allowed -> Unit
        }

        _authUi.update { it.copy(isLoading = true, errorMessage = null, infoMessage = null) }
        authRepo.startPhoneVerification(
            activity = activity,
            phoneNumberE164 = e164,
            resendToken = if (isResend) state.resendToken else null,
            onEvent = { event ->
                when (event) {
                    is PhoneOtpSendResult.AutoVerified -> {
                        viewModelScope.launch {
                            val signInRes = authRepo.signInWithCredential(event.credential)
                            if (signInRes.isSuccess) {
                                _authUi.update { it.copy(isLoading = false, infoMessage = "Mobile number verified automatically.") }
                            } else {
                                val msg = AuthInputValidator.mapFirebaseAuthError(signInRes.exceptionOrNull()!!)
                                _authUi.update { it.copy(isLoading = false, errorMessage = msg) }
                            }
                        }
                    }
                    is PhoneOtpSendResult.CodeSent -> {
                        val sentNow = System.currentTimeMillis()
                        otpTracker.recordOtpSent(e164, sentNow)
                        _authUi.update {
                            it.copy(
                                isLoading = false,
                                sentPhoneE164 = e164,
                                verificationId = event.verificationId,
                                resendToken = event.forceResendingToken,
                                otpCode = "",
                                otpSentAtMs = sentNow,
                                resendSecondsRemaining = OtpSecurityTracker.RESEND_COOLDOWN_SEC,
                                expirySecondsRemaining = OtpSecurityTracker.OTP_EXPIRY_SEC,
                                verifyAttemptsUsed = 0,
                                errorMessage = null,
                                infoMessage = "6-digit SMS OTP sent to $e164."
                            )
                        }
                        startLoginOtpCountdown(e164, sentNow)
                    }
                    is PhoneOtpSendResult.Failed -> {
                        val msg = AuthInputValidator.mapFirebaseAuthError(event.error)
                        _authUi.update { it.copy(isLoading = false, errorMessage = msg) }
                    }
                }
            }
        )
    }

    fun verifyLoginOtp() {
        val state = _authUi.value
        val verId = state.verificationId
        if (verId.isNullOrBlank()) {
            _authUi.update { it.copy(errorMessage = "Request a verification code first.") }
            return
        }
        val now = System.currentTimeMillis()
        when (otpTracker.canAttemptVerification(state.otpSentAtMs, state.verifyAttemptsUsed, now)) {
            OtpVerificationGate.TooManyFailedAttempts -> {
                _authUi.update {
                    it.copy(errorMessage = "Too many incorrect OTP attempts. Request a new code to continue.")
                }
                return
            }
            OtpVerificationGate.Expired -> {
                _authUi.update {
                    it.copy(errorMessage = "OTP session expired after 5 minutes. Tap Resend OTP.")
                }
                return
            }
            OtpVerificationGate.Allowed -> Unit
        }
        if (!AuthInputValidator.isValidSixDigitOtp(state.otpCode)) {
            _authUi.update { it.copy(errorMessage = "Enter the full 6-digit numeric OTP.") }
            return
        }

        _authUi.update { it.copy(isLoading = true, errorMessage = null, infoMessage = null) }
        viewModelScope.launch {
            val cred = authRepo.buildPhoneCredential(verId, state.otpCode)
            val result = authRepo.signInWithCredential(cred)
            if (result.isSuccess) {
                loginTimerJob?.cancel()
                _authUi.update {
                    it.copy(
                        isLoading = false,
                        otpCode = "",
                        verificationId = null,
                        infoMessage = "Verified & signed in!"
                    )
                }
            } else {
                val nextAttempts = state.verifyAttemptsUsed + 1
                val left = (OtpSecurityTracker.MAX_VERIFY_ATTEMPTS - nextAttempts).coerceAtLeast(0)
                val baseMsg = AuthInputValidator.mapFirebaseAuthError(result.exceptionOrNull()!!)
                val attemptMsg = if (left > 0) "$baseMsg ($left attempts left)" else "Too many wrong attempts. Tap Resend OTP."
                _authUi.update {
                    it.copy(
                        isLoading = false,
                        verifyAttemptsUsed = nextAttempts,
                        errorMessage = attemptMsg
                    )
                }
            }
        }
    }

    private fun startLoginOtpCountdown(target: String, sentAtMs: Long) {
        loginTimerJob?.cancel()
        loginTimerJob = viewModelScope.launch {
            while (true) {
                val now = System.currentTimeMillis()
                val resendLeft = otpTracker.remainingCooldownSeconds(target, now)
                val expiryLeft = otpTracker.remainingExpirySeconds(sentAtMs, now)
                _authUi.update {
                    it.copy(
                        resendSecondsRemaining = resendLeft,
                        expirySecondsRemaining = expiryLeft
                    )
                }
                if (resendLeft == 0 && expiryLeft == 0) break
                delay(1000L)
            }
        }
    }

    // --- 2. EMAIL & PASSWORD / SIGNUP / PASSWORD RESET / EMAIL LINK OTP ---
    fun submitEmailPasswordSignIn() {
        val state = _authUi.value
        if (!AuthInputValidator.isValidEmail(state.emailInput)) {
            _authUi.update { it.copy(errorMessage = "Enter a valid email address.") }
            return
        }
        if (state.passwordInput.isBlank()) {
            _authUi.update { it.copy(errorMessage = "Enter your password.") }
            return
        }
        _authUi.update { it.copy(isLoading = true, errorMessage = null, infoMessage = null) }
        viewModelScope.launch {
            val res = authRepo.signInWithEmailPassword(state.emailInput, state.passwordInput)
            if (res.isSuccess) {
                _authUi.update { it.copy(isLoading = false, passwordInput = "") }
            } else {
                _authUi.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = AuthInputValidator.mapFirebaseAuthError(res.exceptionOrNull()!!)
                    )
                }
            }
        }
    }

    fun submitEmailSignUp() {
        val state = _authUi.value
        if (state.displayNameInput.trim().isEmpty()) {
            _authUi.update { it.copy(errorMessage = "Enter your display name.") }
            return
        }
        if (!AuthInputValidator.isValidEmail(state.emailInput)) {
            _authUi.update { it.copy(errorMessage = "Enter a valid email address.") }
            return
        }
        AuthInputValidator.validatePassword(state.passwordInput)?.let { err ->
            _authUi.update { it.copy(errorMessage = err) }
            return
        }
        _authUi.update { it.copy(isLoading = true, errorMessage = null, infoMessage = null) }
        viewModelScope.launch {
            val res = authRepo.signUpWithEmailPassword(
                displayName = state.displayNameInput,
                email = state.emailInput,
                password = state.passwordInput
            )
            if (res.isSuccess) {
                _authUi.update {
                    it.copy(
                        isLoading = false,
                        passwordInput = "",
                        infoMessage = "Account created! Verification link sent to ${state.emailInput.trim()}."
                    )
                }
            } else {
                _authUi.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = AuthInputValidator.mapFirebaseAuthError(res.exceptionOrNull()!!)
                    )
                }
            }
        }
    }

    fun sendPasswordResetEmail(targetEmail: String) {
        if (!AuthInputValidator.isValidEmail(targetEmail)) {
            _authUi.update { it.copy(errorMessage = "Enter a valid email address for password reset.") }
            return
        }
        _authUi.update { it.copy(isLoading = true, errorMessage = null, infoMessage = null) }
        viewModelScope.launch {
            val res = authRepo.sendPasswordReset(targetEmail)
            if (res.isSuccess) {
                _authUi.update {
                    it.copy(isLoading = false, infoMessage = "Password reset link sent to ${targetEmail.trim()}.")
                }
            } else {
                _authUi.update {
                    it.copy(isLoading = false, errorMessage = AuthInputValidator.mapFirebaseAuthError(res.exceptionOrNull()!!))
                }
            }
        }
    }

    fun sendPasswordlessEmailLink(context: Context) {
        val email = _authUi.value.emailInput.trim()
        if (!AuthInputValidator.isValidEmail(email)) {
            _authUi.update { it.copy(errorMessage = "Enter a valid email address to receive a sign-in link.") }
            return
        }
        val now = System.currentTimeMillis()
        when (val decision = otpTracker.canSendOtp(email, now)) {
            is RateLimitDecision.ResendCooldown -> {
                _authUi.update { it.copy(errorMessage = "Please wait ${decision.secondsRemaining}s before sending another link.") }
                return
            }
            is RateLimitDecision.TooManyRequests -> {
                _authUi.update { it.copy(errorMessage = "Too many sign-in link requests. Wait ~${decision.minutesRemaining} min.") }
                return
            }
            RateLimitDecision.Allowed -> Unit
        }
        _authUi.update { it.copy(isLoading = true, errorMessage = null, infoMessage = null) }
        viewModelScope.launch {
            val res = authRepo.sendPasswordlessEmailLink(context.applicationContext, email)
            if (res.isSuccess) {
                otpTracker.recordOtpSent(email, System.currentTimeMillis())
                prefsStore.setPendingEmailForLink(email)
                _authUi.update {
                    it.copy(
                        isLoading = false,
                        pendingEmailLinkTarget = email,
                        infoMessage = "Sign-in link dispatched to $email. Open it on this device or paste the link URL below."
                    )
                }
            } else {
                _authUi.update {
                    it.copy(isLoading = false, errorMessage = AuthInputValidator.mapFirebaseAuthError(res.exceptionOrNull()!!))
                }
            }
        }
    }

    fun handleIncomingEmailLink(rawLink: String?) {
        if (rawLink.isNullOrBlank() || !authRepo.isSignInWithEmailLink(rawLink)) return
        viewModelScope.launch {
            if (authRepo.currentUser != null && _securityUi.value.showReverifyDialog) {
                _securityUi.update {
                    it.copy(
                        reverifyEmailLinkUrl = rawLink,
                        reverifyEmailLinkSent = true,
                        infoMessage = "Verification link captured from email."
                    )
                }
                confirmReverifyEmailLink()
                return@launch
            }
            val rememberedEmail = prefsStore.getPendingEmailForLink()
                .ifBlank { _authUi.value.emailInput.trim() }
            if (AuthInputValidator.isValidEmail(rememberedEmail) && authRepo.currentUser == null) {
                completePasswordlessEmailSignIn(rememberedEmail, rawLink)
            } else {
                _authUi.update {
                    it.copy(
                        activeTab = AuthLoginTab.EMAIL,
                        emailSubMode = EmailAuthSubMode.EMAIL_LINK_OTP,
                        incomingEmailLink = rawLink,
                        infoMessage = "Email sign-in link detected. Confirm your email address and tap Complete Sign-In."
                    )
                }
            }
        }
    }

    fun completePasswordlessEmailSignIn(emailOverride: String? = null, linkOverride: String? = null) {
        val state = _authUi.value
        val email = (emailOverride ?: state.emailInput).trim()
        val link = (linkOverride ?: state.incomingEmailLink).trim()
        if (!AuthInputValidator.isValidEmail(email)) {
            _authUi.update { it.copy(errorMessage = "Confirm the email address used to request the sign-in link.") }
            return
        }
        if (!authRepo.isSignInWithEmailLink(link)) {
            _authUi.update { it.copy(errorMessage = "Paste a valid Firebase sign-in link URL from your inbox.") }
            return
        }
        _authUi.update { it.copy(isLoading = true, errorMessage = null, infoMessage = null) }
        viewModelScope.launch {
            val res = authRepo.signInWithEmailLink(email, link)
            if (res.isSuccess) {
                prefsStore.setPendingEmailForLink(null)
                _authUi.update {
                    it.copy(
                        isLoading = false,
                        incomingEmailLink = "",
                        pendingEmailLinkTarget = "",
                        infoMessage = "Signed in securely via Email Link!"
                    )
                }
            } else {
                _authUi.update {
                    it.copy(isLoading = false, errorMessage = AuthInputValidator.mapFirebaseAuthError(res.exceptionOrNull()!!))
                }
            }
        }
    }

    // --- 3. ACCOUNT SECURITY DASHBOARD, MANDATORY RE-VERIFICATION & LINKING ---
    fun refreshSecuritySnapshot() {
        val snap = authRepo.buildAccountSnapshot()
        _securityUi.update { it.copy(snapshot = snap) }
    }

    fun reloadProfileFromFirebase() {
        _securityUi.update { it.copy(isBusy = true, errorMessage = null, infoMessage = null) }
        viewModelScope.launch {
            val res = authRepo.reloadCurrentUser()
            if (res.isSuccess) {
                _securityUi.update {
                    it.copy(
                        isBusy = false,
                        snapshot = res.getOrThrow(),
                        infoMessage = "Profile & verification status refreshed."
                    )
                }
            } else {
                _securityUi.update {
                    it.copy(isBusy = false, errorMessage = AuthInputValidator.mapFirebaseAuthError(res.exceptionOrNull()!!))
                }
            }
        }
    }

    fun updateProfileName(newName: String) {
        _securityUi.update { it.copy(isBusy = true, errorMessage = null, infoMessage = null) }
        viewModelScope.launch {
            val res = authRepo.updateDisplayName(newName)
            if (res.isSuccess) {
                _securityUi.update {
                    it.copy(isBusy = false, snapshot = res.getOrThrow(), infoMessage = "Display name updated.")
                }
            } else {
                _securityUi.update {
                    it.copy(isBusy = false, errorMessage = AuthInputValidator.mapFirebaseAuthError(res.exceptionOrNull()!!))
                }
            }
        }
    }

    fun sendAccountEmailVerification() {
        _securityUi.update { it.copy(isBusy = true, errorMessage = null, infoMessage = null) }
        viewModelScope.launch {
            val res = authRepo.sendCurrentUserEmailVerification()
            if (res.isSuccess) {
                _securityUi.update {
                    it.copy(isBusy = false, infoMessage = "Verification email sent. Check your inbox and tap Refresh.")
                }
            } else {
                _securityUi.update {
                    it.copy(isBusy = false, errorMessage = AuthInputValidator.mapFirebaseAuthError(res.exceptionOrNull()!!))
                }
            }
        }
    }

    fun sendAccountPasswordReset() {
        val email = _securityUi.value.snapshot.email
        if (!AuthInputValidator.isValidEmail(email)) {
            _securityUi.update { it.copy(errorMessage = "Add and verify an email address first.") }
            return
        }
        _securityUi.update { it.copy(isBusy = true, errorMessage = null, infoMessage = null) }
        viewModelScope.launch {
            val res = authRepo.sendPasswordReset(email)
            if (res.isSuccess) {
                _securityUi.update { it.copy(isBusy = false, infoMessage = "Password reset link sent to $email.") }
            } else {
                _securityUi.update { it.copy(isBusy = false, errorMessage = AuthInputValidator.mapFirebaseAuthError(res.exceptionOrNull()!!)) }
            }
        }
    }

    /**
     * Enforces mandatory re-verification for EVERY sensitive account security modification.
     */
    fun requestSensitiveAction(action: SensitiveSecurityAction) {
        if (action is SensitiveSecurityAction.UnlinkProvider &&
            _securityUi.value.snapshot.linkedProviders.size <= 1
        ) {
            _securityUi.update {
                it.copy(errorMessage = "Cannot remove your only login method. Link a second method first.")
            }
            return
        }
        refreshSecuritySnapshot()
        _securityUi.update {
            it.copy(
                pendingAction = action,
                showReverifyDialog = true,
                reverifiedAction = null,
                reverifyPassword = "",
                reverifyEmailLinkSent = false,
                reverifyEmailLinkUrl = "",
                reverifyPhoneVerificationId = null,
                reverifyOtpCode = "",
                errorMessage = null,
                infoMessage = null
            )
        }
    }

    fun dismissReverifyAndActionModals() {
        securityTimerJob?.cancel()
        _securityUi.update {
            it.copy(
                pendingAction = null,
                showReverifyDialog = false,
                reverifiedAction = null,
                reverifyPassword = "",
                reverifyEmailLinkSent = false,
                reverifyEmailLinkUrl = "",
                reverifyPhoneVerificationId = null,
                reverifyOtpCode = "",
                linkPhoneInput = "",
                linkPhoneVerificationId = null,
                linkPhoneOtpCode = "",
                linkEmailInput = "",
                linkPasswordInput = ""
            )
        }
    }

    fun updateReverifyPassword(pw: String) {
        _securityUi.update { it.copy(reverifyPassword = pw, errorMessage = null) }
    }

    fun updateReverifyOtp(otp: String) {
        _securityUi.update { it.copy(reverifyOtpCode = otp.filter { ch -> ch.isDigit() }.take(6), errorMessage = null) }
    }

    fun reverifyWithCurrentPassword() {
        val snap = _securityUi.value.snapshot
        val pw = _securityUi.value.reverifyPassword
        if (!AuthInputValidator.isValidEmail(snap.email) || pw.isBlank()) {
            _securityUi.update { it.copy(errorMessage = "Enter your current account password.") }
            return
        }
        _securityUi.update { it.copy(isBusy = true, errorMessage = null) }
        viewModelScope.launch {
            val res = authRepo.reauthenticate(EmailAuthProvider.getCredential(snap.email, pw))
            if (res.isSuccess) {
                onReverificationPassed()
            } else {
                _securityUi.update { it.copy(isBusy = false, errorMessage = AuthInputValidator.mapFirebaseAuthError(res.exceptionOrNull()!!)) }
            }
        }
    }

    fun reverifyWithGoogle(activity: Activity, credentialManager: CredentialManager) {
        _securityUi.update { it.copy(isBusy = true, errorMessage = null) }
        viewModelScope.launch {
            val credRes = authRepo.fetchGoogleAuthCredential(activity, credentialManager)
            if (credRes.isFailure) {
                _securityUi.update {
                    it.copy(isBusy = false, errorMessage = credRes.exceptionOrNull()?.localizedMessage ?: "Google verification cancelled.")
                }
                return@launch
            }
            val res = authRepo.reauthenticate(credRes.getOrThrow())
            if (res.isSuccess) {
                onReverificationPassed()
            } else {
                _securityUi.update { it.copy(isBusy = false, errorMessage = AuthInputValidator.mapFirebaseAuthError(res.exceptionOrNull()!!)) }
            }
        }
    }

    fun sendReverifyPhoneOtp(activity: Activity) {
        val phone = _securityUi.value.snapshot.phoneNumber
        if (phone.isBlank()) {
            _securityUi.update { it.copy(errorMessage = "No verified mobile number is attached to re-verify.") }
            return
        }
        _securityUi.update { it.copy(isBusy = true, errorMessage = null) }
        authRepo.startPhoneVerification(
            activity = activity,
            phoneNumberE164 = phone,
            resendToken = null,
            onEvent = { event ->
                when (event) {
                    is PhoneOtpSendResult.AutoVerified -> {
                        viewModelScope.launch {
                            val res = authRepo.reauthenticate(event.credential)
                            if (res.isSuccess) onReverificationPassed()
                            else _securityUi.update { it.copy(isBusy = false, errorMessage = AuthInputValidator.mapFirebaseAuthError(res.exceptionOrNull()!!)) }
                        }
                    }
                    is PhoneOtpSendResult.CodeSent -> {
                        _securityUi.update {
                            it.copy(
                                isBusy = false,
                                reverifyPhoneVerificationId = event.verificationId,
                                reverifyOtpCode = "",
                                reverifySentAtMs = System.currentTimeMillis(),
                                infoMessage = "Verification OTP sent to $phone."
                            )
                        }
                    }
                    is PhoneOtpSendResult.Failed -> {
                        _securityUi.update { it.copy(isBusy = false, errorMessage = AuthInputValidator.mapFirebaseAuthError(event.error)) }
                    }
                }
            }
        )
    }

    fun confirmReverifyPhoneOtp() {
        val verId = _securityUi.value.reverifyPhoneVerificationId ?: return
        val otp = _securityUi.value.reverifyOtpCode
        if (!AuthInputValidator.isValidSixDigitOtp(otp)) {
            _securityUi.update { it.copy(errorMessage = "Enter the 6-digit OTP code.") }
            return
        }
        _securityUi.update { it.copy(isBusy = true, errorMessage = null) }
        viewModelScope.launch {
            val res = authRepo.reauthenticate(authRepo.buildPhoneCredential(verId, otp))
            if (res.isSuccess) onReverificationPassed()
            else _securityUi.update { it.copy(isBusy = false, errorMessage = AuthInputValidator.mapFirebaseAuthError(res.exceptionOrNull()!!)) }
        }
    }

    fun updateReverifyEmailLinkUrl(url: String) {
        _securityUi.update { it.copy(reverifyEmailLinkUrl = url, errorMessage = null) }
    }

    fun sendReverifyEmailLink(context: Context) {
        val email = _securityUi.value.snapshot.email.trim()
        if (!AuthInputValidator.isValidEmail(email)) {
            _securityUi.update { it.copy(errorMessage = "No valid email address is attached to this account.") }
            return
        }
        _securityUi.update { it.copy(isBusy = true, errorMessage = null) }
        viewModelScope.launch {
            val res = authRepo.sendPasswordlessEmailLink(context.applicationContext, email)
            if (res.isSuccess) {
                prefsStore.setPendingEmailForLink(email)
                _securityUi.update {
                    it.copy(
                        isBusy = false,
                        reverifyEmailLinkSent = true,
                        infoMessage = "Verification link sent to $email. Tap it in your email or paste the URL below."
                    )
                }
            } else {
                _securityUi.update {
                    it.copy(isBusy = false, errorMessage = AuthInputValidator.mapFirebaseAuthError(res.exceptionOrNull()!!))
                }
            }
        }
    }

    fun confirmReverifyEmailLink() {
        val email = _securityUi.value.snapshot.email.trim()
        val link = _securityUi.value.reverifyEmailLinkUrl.trim()
        if (!AuthInputValidator.isValidEmail(email)) {
            _securityUi.update { it.copy(errorMessage = "No valid email address is attached to this account.") }
            return
        }
        if (!authRepo.isSignInWithEmailLink(link)) {
            _securityUi.update { it.copy(errorMessage = "Paste a valid Firebase sign-in link URL from your email.") }
            return
        }
        _securityUi.update { it.copy(isBusy = true, errorMessage = null) }
        viewModelScope.launch {
            val res = authRepo.reauthenticate(authRepo.buildEmailLinkCredential(email, link))
            if (res.isSuccess) {
                prefsStore.setPendingEmailForLink(null)
                onReverificationPassed()
            } else {
                _securityUi.update {
                    it.copy(isBusy = false, errorMessage = AuthInputValidator.mapFirebaseAuthError(res.exceptionOrNull()!!))
                }
            }
        }
    }

    private fun onReverificationPassed() {
        val action = _securityUi.value.pendingAction
        _securityUi.update {
            it.copy(
                isBusy = false,
                showReverifyDialog = false,
                pendingAction = null,
                reverifiedAction = action,
                reverifyPassword = "",
                reverifyEmailLinkSent = false,
                reverifyEmailLinkUrl = "",
                reverifyPhoneVerificationId = null,
                reverifyOtpCode = "",
                infoMessage = "Identity re-verified. You may now complete your security change."
            )
        }
    }

    // --- POST-REVERIFICATION SENSITIVE ACTIONS ---
    fun updateLinkCountry(c: CountryDialCode) {
        _securityUi.update { it.copy(linkCountry = c, errorMessage = null) }
    }

    fun updateLinkPhoneInput(raw: String) {
        _securityUi.update { it.copy(linkPhoneInput = raw.filter { ch -> ch.isDigit() || ch == ' ' || ch == '-' }.take(16), errorMessage = null) }
    }

    fun updateLinkPhoneOtpCode(raw: String) {
        _securityUi.update { it.copy(linkPhoneOtpCode = raw.filter { ch -> ch.isDigit() }.take(6), errorMessage = null) }
    }

    fun updateLinkEmailInput(v: String) {
        _securityUi.update { it.copy(linkEmailInput = v, errorMessage = null) }
    }

    fun updateLinkPasswordInput(v: String) {
        _securityUi.update { it.copy(linkPasswordInput = v, errorMessage = null) }
    }

    fun resetLinkPhoneOtpStep() {
        securityTimerJob?.cancel()
        _securityUi.update {
            it.copy(
                linkPhoneVerificationId = null,
                linkPhoneResendToken = null,
                linkPhoneOtpCode = "",
                linkPhoneSentAtMs = 0L,
                linkPhoneResendSec = 0,
                linkPhoneExpirySec = 0,
                linkPhoneAttemptsUsed = 0,
                errorMessage = null
            )
        }
    }

    fun sendLinkOrUpdatePhoneOtp(activity: Activity, isResend: Boolean = false) {
        val st = _securityUi.value
        val e164 = if (isResend && st.linkPhoneE164.isNotBlank()) {
            st.linkPhoneE164
        } else {
            AuthInputValidator.normalizePhoneToE164(st.linkCountry, st.linkPhoneInput).getOrElse { err ->
                _securityUi.update { it.copy(errorMessage = err.message) }
                return
            }
        }
        val now = System.currentTimeMillis()
        when (val dec = otpTracker.canSendOtp(e164, now)) {
            is RateLimitDecision.ResendCooldown -> {
                _securityUi.update { it.copy(errorMessage = "Wait ${dec.secondsRemaining}s before resending OTP.") }
                return
            }
            is RateLimitDecision.TooManyRequests -> {
                _securityUi.update { it.copy(errorMessage = "Too many OTP requests for $e164. Wait ~${dec.minutesRemaining} min.") }
                return
            }
            RateLimitDecision.Allowed -> Unit
        }

        _securityUi.update { it.copy(isBusy = true, errorMessage = null, infoMessage = null) }
        authRepo.startPhoneVerification(
            activity = activity,
            phoneNumberE164 = e164,
            resendToken = if (isResend) st.linkPhoneResendToken else null,
            onEvent = { ev ->
                when (ev) {
                    is PhoneOtpSendResult.AutoVerified -> {
                        viewModelScope.launch {
                            val isUpdate = _securityUi.value.reverifiedAction == SensitiveSecurityAction.UpdatePhone
                            val res = if (isUpdate) authRepo.updatePhoneCredential(ev.credential) else authRepo.linkCredential(ev.credential)
                            if (res.isSuccess) {
                                _securityUi.update {
                                    it.copy(
                                        isBusy = false,
                                        snapshot = res.getOrThrow(),
                                        reverifiedAction = null,
                                        infoMessage = "Mobile number verified and linked to your account."
                                    )
                                }
                            } else {
                                _securityUi.update { it.copy(isBusy = false, errorMessage = AuthInputValidator.mapFirebaseAuthError(res.exceptionOrNull()!!)) }
                            }
                        }
                    }
                    is PhoneOtpSendResult.CodeSent -> {
                        val sentNow = System.currentTimeMillis()
                        otpTracker.recordOtpSent(e164, sentNow)
                        _securityUi.update {
                            it.copy(
                                isBusy = false,
                                linkPhoneE164 = e164,
                                linkPhoneVerificationId = ev.verificationId,
                                linkPhoneResendToken = ev.forceResendingToken,
                                linkPhoneOtpCode = "",
                                linkPhoneSentAtMs = sentNow,
                                linkPhoneResendSec = OtpSecurityTracker.RESEND_COOLDOWN_SEC,
                                linkPhoneExpirySec = OtpSecurityTracker.OTP_EXPIRY_SEC,
                                linkPhoneAttemptsUsed = 0,
                                infoMessage = "6-digit SMS OTP sent to $e164."
                            )
                        }
                        startSecurityPhoneCountdown(e164, sentNow)
                    }
                    is PhoneOtpSendResult.Failed -> {
                        _securityUi.update { it.copy(isBusy = false, errorMessage = AuthInputValidator.mapFirebaseAuthError(ev.error)) }
                    }
                }
            }
        )
    }

    fun confirmLinkOrUpdatePhoneOtp() {
        val st = _securityUi.value
        val verId = st.linkPhoneVerificationId ?: return
        val now = System.currentTimeMillis()
        when (otpTracker.canAttemptVerification(st.linkPhoneSentAtMs, st.linkPhoneAttemptsUsed, now)) {
            OtpVerificationGate.TooManyFailedAttempts -> {
                _securityUi.update { it.copy(errorMessage = "Too many wrong OTP attempts. Request a new code.") }
                return
            }
            OtpVerificationGate.Expired -> {
                _securityUi.update { it.copy(errorMessage = "OTP expired. Tap Resend OTP.") }
                return
            }
            OtpVerificationGate.Allowed -> Unit
        }
        if (!AuthInputValidator.isValidSixDigitOtp(st.linkPhoneOtpCode)) {
            _securityUi.update { it.copy(errorMessage = "Enter the 6-digit OTP code.") }
            return
        }
        _securityUi.update { it.copy(isBusy = true, errorMessage = null) }
        viewModelScope.launch {
            val cred = authRepo.buildPhoneCredential(verId, st.linkPhoneOtpCode)
            val isUpdate = st.reverifiedAction == SensitiveSecurityAction.UpdatePhone
            val res = if (isUpdate) authRepo.updatePhoneCredential(cred) else authRepo.linkCredential(cred)
            if (res.isSuccess) {
                securityTimerJob?.cancel()
                _securityUi.update {
                    it.copy(
                        isBusy = false,
                        snapshot = res.getOrThrow(),
                        reverifiedAction = null,
                        linkPhoneVerificationId = null,
                        linkPhoneOtpCode = "",
                        linkPhoneInput = "",
                        infoMessage = if (isUpdate) "Mobile number updated securely." else "Mobile number linked to your account."
                    )
                }
            } else {
                val next = st.linkPhoneAttemptsUsed + 1
                _securityUi.update {
                    it.copy(
                        isBusy = false,
                        linkPhoneAttemptsUsed = next,
                        errorMessage = AuthInputValidator.mapFirebaseAuthError(res.exceptionOrNull()!!)
                    )
                }
            }
        }
    }

    private fun startSecurityPhoneCountdown(target: String, sentAtMs: Long) {
        securityTimerJob?.cancel()
        securityTimerJob = viewModelScope.launch {
            while (true) {
                val now = System.currentTimeMillis()
                val resendLeft = otpTracker.remainingCooldownSeconds(target, now)
                val expiryLeft = otpTracker.remainingExpirySeconds(sentAtMs, now)
                _securityUi.update { it.copy(linkPhoneResendSec = resendLeft, linkPhoneExpirySec = expiryLeft) }
                if (resendLeft == 0 && expiryLeft == 0) break
                delay(1000L)
            }
        }
    }

    fun confirmLinkEmailPassword() {
        val st = _securityUi.value
        if (!AuthInputValidator.isValidEmail(st.linkEmailInput)) {
            _securityUi.update { it.copy(errorMessage = "Enter a valid email address.") }
            return
        }
        AuthInputValidator.validatePassword(st.linkPasswordInput)?.let { err ->
            _securityUi.update { it.copy(errorMessage = err) }
            return
        }
        _securityUi.update { it.copy(isBusy = true, errorMessage = null) }
        viewModelScope.launch {
            val cred = EmailAuthProvider.getCredential(st.linkEmailInput.trim(), st.linkPasswordInput)
            val res = authRepo.linkCredential(cred)
            if (res.isSuccess) {
                runCatching { authRepo.sendCurrentUserEmailVerification() }
                _securityUi.update {
                    it.copy(
                        isBusy = false,
                        snapshot = res.getOrThrow(),
                        reverifiedAction = null,
                        linkEmailInput = "",
                        linkPasswordInput = "",
                        infoMessage = "Email linked & verification email sent to ${st.linkEmailInput.trim()}."
                    )
                }
            } else {
                _securityUi.update { it.copy(isBusy = false, errorMessage = AuthInputValidator.mapFirebaseAuthError(res.exceptionOrNull()!!)) }
            }
        }
    }

    fun confirmChangeEmail() {
        val st = _securityUi.value
        if (!AuthInputValidator.isValidEmail(st.linkEmailInput)) {
            _securityUi.update { it.copy(errorMessage = "Enter a valid new email address.") }
            return
        }
        _securityUi.update { it.copy(isBusy = true, errorMessage = null) }
        viewModelScope.launch {
            val res = authRepo.requestEmailChange(st.linkEmailInput)
            if (res.isSuccess) {
                _securityUi.update {
                    it.copy(
                        isBusy = false,
                        reverifiedAction = null,
                        linkEmailInput = "",
                        infoMessage = "Verification link sent to ${st.linkEmailInput.trim()}. Email updates once you click the link."
                    )
                }
            } else {
                _securityUi.update { it.copy(isBusy = false, errorMessage = AuthInputValidator.mapFirebaseAuthError(res.exceptionOrNull()!!)) }
            }
        }
    }

    fun confirmLinkGoogle(activity: Activity, credentialManager: CredentialManager) {
        _securityUi.update { it.copy(isBusy = true, errorMessage = null) }
        viewModelScope.launch {
            val credRes = authRepo.fetchGoogleAuthCredential(activity, credentialManager)
            if (credRes.isFailure) {
                _securityUi.update {
                    it.copy(isBusy = false, errorMessage = credRes.exceptionOrNull()?.localizedMessage ?: "Google selection cancelled.")
                }
                return@launch
            }
            val res = authRepo.linkCredential(credRes.getOrThrow())
            if (res.isSuccess) {
                _securityUi.update {
                    it.copy(
                        isBusy = false,
                        snapshot = res.getOrThrow(),
                        reverifiedAction = null,
                        infoMessage = "Google account linked cleanly with all data preserved."
                    )
                }
            } else {
                _securityUi.update { it.copy(isBusy = false, errorMessage = AuthInputValidator.mapFirebaseAuthError(res.exceptionOrNull()!!)) }
            }
        }
    }

    fun confirmUnlinkProvider(providerId: String, label: String) {
        _securityUi.update { it.copy(isBusy = true, errorMessage = null) }
        viewModelScope.launch {
            val res = authRepo.unlinkProvider(providerId)
            if (res.isSuccess) {
                _securityUi.update {
                    it.copy(
                        isBusy = false,
                        snapshot = res.getOrThrow(),
                        reverifiedAction = null,
                        infoMessage = "$label unlinked from your account."
                    )
                }
            } else {
                _securityUi.update { it.copy(isBusy = false, errorMessage = AuthInputValidator.mapFirebaseAuthError(res.exceptionOrNull()!!)) }
            }
        }
    }

    companion object {
        fun provideFactory(appContext: Context): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return AuthViewModel(appContext.applicationContext) as T
                }
            }
    }
}
