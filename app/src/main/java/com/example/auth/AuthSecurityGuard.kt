package com.example.auth

import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import kotlin.math.ceil

data class CountryDialCode(
    val code: String,
    val name: String,
    val flagEmoji: String,
    val digitRange: IntRange = 7..14
)

val DEFAULT_INDIA_DIAL_CODE = CountryDialCode("+91", "India", "🇮🇳", 10..10)

val COUNTRY_DIAL_CODES: List<CountryDialCode> = listOf(
    DEFAULT_INDIA_DIAL_CODE,
    CountryDialCode("+971", "United Arab Emirates", "🇦🇪", 9..9),
    CountryDialCode("+966", "Saudi Arabia", "🇸🇦", 9..9),
    CountryDialCode("+1", "United States / Canada", "🇺🇸", 10..10),
    CountryDialCode("+44", "United Kingdom", "🇬🇧", 10..11),
    CountryDialCode("+92", "Pakistan", "🇵🇰", 10..10),
    CountryDialCode("+880", "Bangladesh", "🇧🇩", 10..10),
    CountryDialCode("+60", "Malaysia", "🇲🇾", 9..10),
    CountryDialCode("+62", "Indonesia", "🇮🇩", 9..13),
    CountryDialCode("+90", "Turkey", "🇹🇷", 10..10),
    CountryDialCode("+20", "Egypt", "🇪🇬", 10..10),
    CountryDialCode("+974", "Qatar", "🇶🇦", 8..8),
    CountryDialCode("+965", "Kuwait", "🇰🇼", 8..8),
    CountryDialCode("+968", "Oman", "🇴🇲", 8..8),
    CountryDialCode("+973", "Bahrain", "🇧🇭", 8..8),
    CountryDialCode("+65", "Singapore", "🇸🇬", 8..8),
    CountryDialCode("+49", "Germany", "🇩🇪", 7..13),
    CountryDialCode("+33", "France", "🇫🇷", 9..9),
    CountryDialCode("+61", "Australia", "🇦🇺", 9..9),
    CountryDialCode("+27", "South Africa", "🇿🇦", 9..9)
)

sealed interface RateLimitDecision {
    data object Allowed : RateLimitDecision
    data class ResendCooldown(val secondsRemaining: Int) : RateLimitDecision
    data class TooManyRequests(val minutesRemaining: Int) : RateLimitDecision
}

sealed interface OtpVerificationGate {
    data object Allowed : OtpVerificationGate
    data object Expired : OtpVerificationGate
    data object TooManyFailedAttempts : OtpVerificationGate
}

object AuthInputValidator {
    private val EMAIL_REGEX = Regex("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")
    private val E164_REGEX = Regex("^\\+[1-9]\\d{6,14}$")

    fun isValidEmail(raw: String): Boolean = EMAIL_REGEX.matches(raw.trim())

    fun validatePassword(password: String): String? {
        if (password.length < 8) return "Password must be at least 8 characters."
        if (!password.any { it.isLetter() }) return "Password must include at least one letter."
        if (!password.any { it.isDigit() }) return "Password must include at least one number."
        return null
    }

    fun normalizePhoneToE164(country: CountryDialCode, rawNumber: String): Result<String> {
        val cleaned = rawNumber.trim().filter { it.isDigit() }
        if (cleaned.isEmpty()) {
            return Result.failure(IllegalArgumentException("Enter a valid mobile number."))
        }
        val strippedLeadingZero = if (cleaned.startsWith("0") && cleaned.length > country.digitRange.first) {
            cleaned.dropWhile { it == '0' }
        } else {
            cleaned
        }
        if (strippedLeadingZero.length !in country.digitRange) {
            val expected = if (country.digitRange.first == country.digitRange.last) {
                "${country.digitRange.first} digits"
            } else {
                "${country.digitRange.first}–${country.digitRange.last} digits"
            }
            return Result.failure(
                IllegalArgumentException("Enter a valid ${country.name} mobile number ($expected).")
            )
        }
        val candidate = "${country.code}$strippedLeadingZero"
        return if (E164_REGEX.matches(candidate)) {
            Result.success(candidate)
        } else {
            Result.failure(IllegalArgumentException("Invalid international phone format ($candidate)."))
        }
    }

    fun isValidSixDigitOtp(code: String): Boolean =
        code.length == 6 && code.all { it.isDigit() }

    fun mapFirebaseAuthError(error: Throwable): String {
        val rawMsg = error.localizedMessage.orEmpty()
        val code = (error as? FirebaseAuthException)?.errorCode.orEmpty()
        return when (error) {
            is FirebaseAuthWeakPasswordException ->
                "Password is too weak. Use at least 8 characters with letters and numbers."
            is FirebaseAuthInvalidCredentialsException -> when {
                code == "ERROR_SESSION_EXPIRED" || rawMsg.contains("SESSION_EXPIRED", ignoreCase = true) ->
                    "This OTP session has expired. Please tap Resend OTP."
                code == "ERROR_INVALID_VERIFICATION_CODE" || rawMsg.contains("verification code", ignoreCase = true) ->
                    "Incorrect 6-digit OTP code. Please check the SMS and try again."
                code == "ERROR_INVALID_PHONE_NUMBER" ->
                    "Invalid mobile number format. Check the country code and digits."
                code == "ERROR_INVALID_EMAIL" || rawMsg.contains("email", ignoreCase = true) ->
                    "Invalid email address format."
                code == "ERROR_WRONG_PASSWORD" || code == "ERROR_INVALID_LOGIN_CREDENTIALS" ->
                    "Incorrect email or password. Double-check your credentials or use Forgot Password."
                else -> "Invalid credentials. Double-check your email, password, or OTP code."
            }
            is FirebaseAuthInvalidUserException ->
                "No account found for those credentials, or the account has been disabled."
            is FirebaseAuthUserCollisionException ->
                "This email or mobile number is already registered to another Islamic Studio AI account. " +
                    "To protect user data, existing accounts are never merged automatically."
            is FirebaseAuthRecentLoginRequiredException ->
                "For your security, please re-verify your identity before updating or unlinking login methods."
            is FirebaseTooManyRequestsException ->
                "Too many authentication attempts detected by Firebase security protections. Please wait before trying again."
            is FirebaseNetworkException ->
                "Network error. Check your internet connection and retry."
            else -> when {
                code == "ERROR_OPERATION_NOT_ALLOWED" ||
                    rawMsg.contains("OPERATION_NOT_ALLOWED", ignoreCase = true) ||
                    rawMsg.contains("CONFIGURATION_NOT_FOUND", ignoreCase = true) ->
                    "This sign-in provider is not yet enabled in Firebase Console (Authentication > Sign-in method)."
                code == "ERROR_QUOTA_EXCEEDED" ||
                    rawMsg.contains("BILLING_NOT_ENABLED", ignoreCase = true) ||
                    (rawMsg.contains("SMS", ignoreCase = true) && rawMsg.contains("quota", ignoreCase = true)) ->
                    "SMS delivery quota or Firebase Blaze billing is not configured in Firebase Console."
                code == "ERROR_MISSING_CLIENT_IDENTIFIER" ||
                    code == "ERROR_APP_NOT_AUTHORIZED" ||
                    code == "ERROR_CAPTCHA_CHECK_FAILED" ||
                    rawMsg.contains("MISSING_CLIENT_IDENTIFIER", ignoreCase = true) ||
                    rawMsg.contains("APP_NOT_AUTHORIZED", ignoreCase = true) ->
                    "App verification (Play Integrity / reCAPTCHA or SHA fingerprint) could not be verified. Check Firebase Console app settings."
                code == "ERROR_EXPIRED_ACTION_CODE" || code == "ERROR_INVALID_ACTION_CODE" ->
                    "This email sign-in or reset link has expired or was already used. Request a fresh link."
                rawMsg.isNotBlank() -> rawMsg
                else -> "Authentication failed. Please try again."
            }
        }
    }
}

class OtpSecurityTracker {
    private val sendTimestampsByTarget = mutableMapOf<String, MutableList<Long>>()

    fun canSendOtp(target: String, nowMs: Long = System.currentTimeMillis()): RateLimitDecision {
        val key = target.trim().lowercase()
        val history = sendTimestampsByTarget[key]?.filter { nowMs - it < RATE_WINDOW_MS }?.toMutableList()
            ?: mutableListOf()
        sendTimestampsByTarget[key] = history

        val lastSent = history.maxOrNull()
        if (lastSent != null) {
            val elapsedSec = ((nowMs - lastSent) / 1000L).toInt()
            if (elapsedSec < RESEND_COOLDOWN_SEC) {
                return RateLimitDecision.ResendCooldown(RESEND_COOLDOWN_SEC - elapsedSec)
            }
        }
        if (history.size >= MAX_SENDS_PER_WINDOW) {
            val oldest = history.minOrNull() ?: nowMs
            val waitMs = (RATE_WINDOW_MS - (nowMs - oldest)).coerceAtLeast(1000L)
            val mins = ceil(waitMs / 60_000.0).toInt().coerceAtLeast(1)
            return RateLimitDecision.TooManyRequests(mins)
        }
        return RateLimitDecision.Allowed
    }

    fun recordOtpSent(target: String, nowMs: Long = System.currentTimeMillis()) {
        val key = target.trim().lowercase()
        val history = sendTimestampsByTarget.getOrPut(key) { mutableListOf() }
        history.removeAll { nowMs - it >= RATE_WINDOW_MS }
        history.add(nowMs)
    }

    fun remainingCooldownSeconds(target: String, nowMs: Long = System.currentTimeMillis()): Int {
        val key = target.trim().lowercase()
        val lastSent = sendTimestampsByTarget[key]?.maxOrNull() ?: return 0
        val elapsedSec = ((nowMs - lastSent) / 1000L).toInt()
        return (RESEND_COOLDOWN_SEC - elapsedSec).coerceAtLeast(0)
    }

    fun remainingExpirySeconds(sentAtMs: Long, nowMs: Long = System.currentTimeMillis()): Int {
        if (sentAtMs <= 0L) return 0
        val elapsedSec = ((nowMs - sentAtMs) / 1000L).toInt()
        return (OTP_EXPIRY_SEC - elapsedSec).coerceAtLeast(0)
    }

    fun canAttemptVerification(
        sentAtMs: Long,
        attemptsUsed: Int,
        nowMs: Long = System.currentTimeMillis()
    ): OtpVerificationGate {
        if (attemptsUsed >= MAX_VERIFY_ATTEMPTS) return OtpVerificationGate.TooManyFailedAttempts
        if (sentAtMs <= 0L || (nowMs - sentAtMs) > OTP_EXPIRY_SEC * 1000L) {
            return OtpVerificationGate.Expired
        }
        return OtpVerificationGate.Allowed
    }

    companion object {
        const val RESEND_COOLDOWN_SEC = 60
        const val OTP_EXPIRY_SEC = 300
        const val MAX_SENDS_PER_WINDOW = 5
        const val RATE_WINDOW_MS = 15 * 60 * 1000L
        const val MAX_VERIFY_ATTEMPTS = 5
    }
}
