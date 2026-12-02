package com.example.auth

import android.app.Activity
import android.content.Context
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseException
import com.google.firebase.auth.ActionCodeSettings
import com.google.firebase.auth.AuthCredential
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.PhoneAuthCredential
import com.google.firebase.auth.PhoneAuthOptions
import com.google.firebase.auth.PhoneAuthProvider
import com.google.firebase.auth.UserProfileChangeRequest
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

data class LinkedProviderSummary(
    val providerId: String,
    val displayLabel: String,
    val identifier: String?
)

data class AccountSecuritySnapshot(
    val uid: String = "",
    val displayName: String = "",
    val email: String = "",
    val isEmailVerified: Boolean = false,
    val phoneNumber: String = "",
    val createdAtMillis: Long = 0L,
    val lastSignInMillis: Long = 0L,
    val linkedProviders: List<LinkedProviderSummary> = emptyList(),
    val hasGoogle: Boolean = false,
    val hasEmailPassword: Boolean = false,
    val hasPhone: Boolean = false
)

sealed interface PhoneOtpSendResult {
    data class CodeSent(
        val verificationId: String,
        val forceResendingToken: PhoneAuthProvider.ForceResendingToken
    ) : PhoneOtpSendResult

    data class AutoVerified(val credential: PhoneAuthCredential) : PhoneOtpSendResult
    data class Failed(val error: Exception) : PhoneOtpSendResult
}

class AuthRepository(
    private val context: Context? = null,
    private val injectedAuth: FirebaseAuth? = null
) {
    private val auth: FirebaseAuth by lazy {
        injectedAuth ?: run {
            if (context != null && FirebaseApp.getApps(context).isEmpty()) {
                FirebaseApp.initializeApp(context)
            }
            Firebase.auth
        }
    }

    val currentUser: FirebaseUser?
        get() = try {
            auth.currentUser
        } catch (_: Exception) {
            null
        }

    fun buildAccountSnapshot(user: FirebaseUser? = currentUser): AccountSecuritySnapshot {
        if (user == null) return AccountSecuritySnapshot()
        val distinct = user.providerData
            .filter { it.providerId != "firebase" }
            .distinctBy { it.providerId }
        val summaries = distinct.map { info ->
            val label = when (info.providerId) {
                GoogleAuthProvider.PROVIDER_ID -> "Google"
                EmailAuthProvider.PROVIDER_ID -> "Email / Password / Link"
                PhoneAuthProvider.PROVIDER_ID -> "Mobile Phone OTP"
                else -> info.providerId
            }
            val identifier = info.email ?: info.phoneNumber ?: info.displayName
            LinkedProviderSummary(
                providerId = info.providerId,
                displayLabel = label,
                identifier = identifier
            )
        }
        return AccountSecuritySnapshot(
            uid = user.uid,
            displayName = user.displayName.orEmpty(),
            email = user.email.orEmpty(),
            isEmailVerified = user.isEmailVerified,
            phoneNumber = user.phoneNumber.orEmpty(),
            createdAtMillis = user.metadata?.creationTimestamp ?: 0L,
            lastSignInMillis = user.metadata?.lastSignInTimestamp ?: 0L,
            linkedProviders = summaries,
            hasGoogle = summaries.any { it.providerId == GoogleAuthProvider.PROVIDER_ID },
            hasEmailPassword = summaries.any { it.providerId == EmailAuthProvider.PROVIDER_ID },
            hasPhone = summaries.any { it.providerId == PhoneAuthProvider.PROVIDER_ID }
        )
    }

    suspend fun reloadCurrentUser(): Result<AccountSecuritySnapshot> = runAuthCall {
        val user = requireUser()
        user.reload().await()
        buildAccountSnapshot(auth.currentUser)
    }

    // --- EMAIL & PASSWORD ---
    suspend fun signInWithEmailPassword(email: String, password: String): Result<FirebaseUser> = runAuthCall {
        val res = auth.signInWithEmailAndPassword(email.trim(), password).await()
        res.user ?: throw IllegalStateException("Authentication succeeded but user profile was missing.")
    }

    suspend fun signUpWithEmailPassword(
        displayName: String,
        email: String,
        password: String
    ): Result<FirebaseUser> = runAuthCall {
        val res = auth.createUserWithEmailAndPassword(email.trim(), password).await()
        val user = res.user ?: throw IllegalStateException("Account creation failed.")
        val cleanName = displayName.trim()
        if (cleanName.isNotEmpty()) {
            user.updateProfile(UserProfileChangeRequest.Builder().setDisplayName(cleanName).build()).await()
        }
        try {
            user.sendEmailVerification().await()
        } catch (e: Exception) {
            Log.w(TAG, "Verification email dispatch deferred: ${e.message}")
        }
        user
    }

    suspend fun sendPasswordReset(email: String): Result<Unit> = runAuthCall {
        auth.sendPasswordResetEmail(email.trim()).await()
    }

    suspend fun sendCurrentUserEmailVerification(): Result<Unit> = runAuthCall {
        requireUser().sendEmailVerification().await()
    }

    // --- PASSWORDLESS EMAIL LINK (EMAIL OTP LINK) ---
    suspend fun sendPasswordlessEmailLink(context: Context, email: String): Result<Unit> = runAuthCall {
        val projectDomain = "https://gen-lang-client-0919240741.firebaseapp.com/auth/email-link"
        val settings = ActionCodeSettings.newBuilder()
            .setUrl(projectDomain)
            .setHandleCodeInApp(true)
            .setAndroidPackageName(context.packageName, true, null)
            .build()
        auth.sendSignInLinkToEmail(email.trim(), settings).await()
    }

    fun isSignInWithEmailLink(link: String): Boolean =
        link.isNotBlank() && auth.isSignInWithEmailLink(link.trim())

    suspend fun signInWithEmailLink(email: String, emailLink: String): Result<FirebaseUser> = runAuthCall {
        val res = auth.signInWithEmailLink(email.trim(), emailLink.trim()).await()
        res.user ?: throw IllegalStateException("Email link verification completed without a user session.")
    }

    fun buildEmailLinkCredential(email: String, emailLink: String): AuthCredential =
        EmailAuthProvider.getCredentialWithLink(email.trim(), emailLink.trim())

    // --- GOOGLE SIGN-IN / CREDENTIAL ---
    suspend fun fetchGoogleAuthCredential(
        activity: Activity,
        credentialManager: CredentialManager
    ): Result<AuthCredential> {
        return try {
            val clientId = resolveDefaultWebClientId(activity)
                ?: return Result.failure(
                    IllegalStateException("Google Sign-In configuration missing: default_web_client_id not found.")
                )
            val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
            val request = GetCredentialRequest.Builder().addCredentialOption(signInOption).build()
            val cred = credentialManager.getCredential(activity, request).credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                Result.success(GoogleAuthProvider.getCredential(token, null))
            } else {
                Result.failure(IllegalStateException("Unexpected Google credential response."))
            }
        } catch (e: GetCredentialCancellationException) {
            Log.w(TAG, "Google Credential cancelled: ${e.message}", e)
            Result.failure(e)
        } catch (e: NoCredentialException) {
            Log.w(TAG, "No Google credential available on device: ${e.message}", e)
            Result.failure(
                IllegalStateException("No Google account is signed in on this device. Add a Google account in device Settings or verify using OTP/Password.")
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun signInWithCredential(credential: AuthCredential): Result<FirebaseUser> = runAuthCall {
        val res = auth.signInWithCredential(credential).await()
        res.user ?: throw IllegalStateException("Sign-in succeeded without a user session.")
    }

    // --- MOBILE PHONE OTP ---
    fun startPhoneVerification(
        activity: Activity,
        phoneNumberE164: String,
        resendToken: PhoneAuthProvider.ForceResendingToken?,
        timeoutSeconds: Long = 60L,
        onEvent: (PhoneOtpSendResult) -> Unit
    ) {
        val callbacks = object : PhoneAuthProvider.OnVerificationStateChangedCallbacks() {
            override fun onVerificationCompleted(credential: PhoneAuthCredential) {
                onEvent(PhoneOtpSendResult.AutoVerified(credential))
            }

            override fun onVerificationFailed(e: FirebaseException) {
                Log.w(TAG, "Phone verification failed: ${e.message}", e)
                onEvent(PhoneOtpSendResult.Failed(e))
            }

            override fun onCodeSent(
                verificationId: String,
                token: PhoneAuthProvider.ForceResendingToken
            ) {
                onEvent(PhoneOtpSendResult.CodeSent(verificationId, token))
            }
        }
        val builder = PhoneAuthOptions.newBuilder(auth)
            .setPhoneNumber(phoneNumberE164)
            .setTimeout(timeoutSeconds, TimeUnit.SECONDS)
            .setActivity(activity)
            .setCallbacks(callbacks)
        if (resendToken != null) {
            builder.setForceResendingToken(resendToken)
        }
        PhoneAuthProvider.verifyPhoneNumber(builder.build())
    }

    fun buildPhoneCredential(verificationId: String, smsCode: String): PhoneAuthCredential =
        PhoneAuthProvider.getCredential(verificationId, smsCode.trim())

    // --- RE-VERIFICATION & SECURE ACCOUNT LINKING ---
    suspend fun reauthenticate(credential: AuthCredential): Result<Unit> = runAuthCall {
        requireUser().reauthenticate(credential).await()
    }

    suspend fun linkCredential(credential: AuthCredential): Result<AccountSecuritySnapshot> = runAuthCall {
        val user = requireUser()
        user.linkWithCredential(credential).await()
        user.reload().await()
        buildAccountSnapshot(auth.currentUser)
    }

    suspend fun updatePhoneCredential(credential: PhoneAuthCredential): Result<AccountSecuritySnapshot> = runAuthCall {
        val user = requireUser()
        user.updatePhoneNumber(credential).await()
        user.reload().await()
        buildAccountSnapshot(auth.currentUser)
    }

    suspend fun requestEmailChange(newEmail: String): Result<Unit> = runAuthCall {
        requireUser().verifyBeforeUpdateEmail(newEmail.trim()).await()
    }

    suspend fun unlinkProvider(providerId: String): Result<AccountSecuritySnapshot> = runAuthCall {
        val user = requireUser()
        val linkedCount = user.providerData.count { it.providerId != "firebase" }
        if (linkedCount <= 1) {
            throw IllegalStateException("At least one verified login method must remain connected to your account.")
        }
        user.unlink(providerId).await()
        user.reload().await()
        buildAccountSnapshot(auth.currentUser)
    }

    suspend fun updateDisplayName(newName: String): Result<AccountSecuritySnapshot> = runAuthCall {
        val clean = newName.trim()
        require(clean.isNotEmpty()) { "Display name cannot be blank." }
        val user = requireUser()
        user.updateProfile(UserProfileChangeRequest.Builder().setDisplayName(clean).build()).await()
        user.reload().await()
        buildAccountSnapshot(auth.currentUser)
    }

    suspend fun signOut(credentialManager: CredentialManager) {
        withContext(NonCancellable) {
            try {
                credentialManager.clearCredentialState(ClearCredentialStateRequest())
            } catch (e: Exception) {
                Log.w(TAG, "Failed to clear credential state: ${e.message}")
            } finally {
                auth.signOut()
            }
        }
    }

    private fun requireUser(): FirebaseUser =
        auth.currentUser ?: throw IllegalStateException("No signed-in user session active.")

    private suspend inline fun <T> runAuthCall(crossinline block: suspend () -> T): Result<T> {
        return try {
            Result.success(block())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    companion object {
        private const val TAG = "AuthRepository"
    }
}
