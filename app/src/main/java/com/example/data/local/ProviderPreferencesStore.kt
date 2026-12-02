package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.providerDataStore: DataStore<Preferences> by preferencesDataStore(name = "noor_provider_prefs")
private val KEY_DARK_MODE = booleanPreferencesKey("app_dark_mode")
private val KEY_PENDING_EMAIL_LINK = stringPreferencesKey("pending_email_link_address")
private val KEY_OPENAI_MODEL = stringPreferencesKey("openai_gpt_model")

data class ExternalProviderConfig(
    val providerId: String,
    val baseUrl: String,
    val hasApiKey: Boolean,
    val maskedPreview: String
)

/**
 * Stores optional user-supplied external provider endpoints, tokens, and app theme preference locally in private app DataStore.
 * Secrets are never written to Firestore, logs, or public preferences.
 */
class ProviderPreferencesStore(private val context: Context) {

    fun observeDarkMode(): Flow<Boolean> =
        context.providerDataStore.data.map { prefs ->
            prefs[KEY_DARK_MODE] ?: true
        }

    suspend fun setDarkMode(enabled: Boolean) {
        context.providerDataStore.edit { prefs ->
            prefs[KEY_DARK_MODE] = enabled
        }
    }

    suspend fun getPendingEmailForLink(): String {
        val prefs = context.providerDataStore.data.first()
        return prefs[KEY_PENDING_EMAIL_LINK].orEmpty()
    }

    suspend fun setPendingEmailForLink(email: String?) {
        context.providerDataStore.edit { prefs ->
            if (email.isNullOrBlank()) {
                prefs.remove(KEY_PENDING_EMAIL_LINK)
            } else {
                prefs[KEY_PENDING_EMAIL_LINK] = email.trim()
            }
        }
    }

    fun observeConfigs(): Flow<Map<String, ExternalProviderConfig>> =
        context.providerDataStore.data.map { prefs ->
            val result = mutableMapOf<String, ExternalProviderConfig>()
            KNOWN_EXTERNAL_IDS.forEach { id ->
                val url = prefs[stringPreferencesKey("url_$id")].orEmpty()
                val key = prefs[stringPreferencesKey("key_$id")].orEmpty()
                result[id] = ExternalProviderConfig(
                    providerId = id,
                    baseUrl = url,
                    hasApiKey = key.isNotBlank(),
                    maskedPreview = if (key.length > 6) "${key.take(3)}••••${key.takeLast(3)}" else if (key.isNotBlank()) "••••••" else ""
                )
            }
            result
        }

    suspend fun saveProviderConfig(providerId: String, baseUrl: String, apiKey: String) {
        context.providerDataStore.edit { prefs ->
            prefs[stringPreferencesKey("url_$providerId")] = baseUrl.trim()
            if (apiKey.isNotBlank()) {
                prefs[stringPreferencesKey("key_$providerId")] = apiKey.trim()
            }
        }
    }

    suspend fun clearProviderConfig(providerId: String) {
        context.providerDataStore.edit { prefs ->
            prefs.remove(stringPreferencesKey("url_$providerId"))
            prefs.remove(stringPreferencesKey("key_$providerId"))
        }
    }

    suspend fun getRawCredentials(providerId: String): Pair<String, String>? {
        val prefs = context.providerDataStore.data.first()
        val url = prefs[stringPreferencesKey("url_$providerId")].orEmpty()
        val key = prefs[stringPreferencesKey("key_$providerId")].orEmpty()
        return if (url.isNotBlank() && key.isNotBlank()) url to key else null
    }

    fun observeOpenAiModel(): Flow<String> =
        context.providerDataStore.data.map { prefs ->
            prefs[KEY_OPENAI_MODEL]?.takeIf { it.isNotBlank() } ?: DEFAULT_OPENAI_MODEL
        }

    suspend fun setOpenAiModel(modelId: String) {
        val clean = modelId.trim().ifBlank { DEFAULT_OPENAI_MODEL }
        context.providerDataStore.edit { prefs ->
            prefs[KEY_OPENAI_MODEL] = clean
        }
    }

    suspend fun getOpenAiCredentials(): Pair<String, String>? {
        val stored = getRawCredentials("cloud_openai_gpt")
        if (stored != null) return stored
        val buildKey = runCatching { com.example.BuildConfig.OPENAI_API_KEY }.getOrDefault("").trim()
        return if (isRealApiKey(buildKey)) DEFAULT_OPENAI_ENDPOINT to buildKey else null
    }

    companion object {
        const val DEFAULT_OPENAI_ENDPOINT = "https://api.openai.com/v1"
        const val DEFAULT_OPENAI_MODEL = "gpt-4o-mini"
        private const val PLACEHOLDER_OPENAI_KEY = "OPENAI_API_KEY_UNCONFIGURED"

        fun isRealApiKey(raw: String?): Boolean {
            val k = raw?.trim().orEmpty()
            return k.isNotBlank() &&
                !k.equals(PLACEHOLDER_OPENAI_KEY, ignoreCase = true) &&
                !k.equals("UNSET", ignoreCase = true) &&
                !k.equals("null", ignoreCase = true)
        }

        val KNOWN_EXTERNAL_IDS = listOf(
            "cloud_openai_gpt",
            "cloud_video_motion",
            "cloud_image_upscale",
            "cloud_avatar_lipsync",
            "cloud_music_gen",
            "cloud_whisper_stt",
            "cloud_voice_clone"
        )
    }
}
