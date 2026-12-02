package com.example.data.remote

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

data class ExternalVoiceProfile(
    val voiceId: String,
    val name: String,
    val category: String
)

/**
 * Real REST adapters for optional user-configured external providers (ElevenLabs & OpenAI Whisper).
 * These run ONLY when the user configures their own endpoint and API key in Provider Center.
 */
class ExternalProvidersService(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()
) {
    suspend fun fetchElevenLabsVoices(baseUrl: String, apiKey: String): Result<List<ExternalVoiceProfile>> =
        withContext(Dispatchers.IO) {
            try {
                val root = baseUrl.trimEnd('/')
                val url = if (root.endsWith("/voices")) root else "$root/voices"
                val req = Request.Builder()
                    .url(url)
                    .header("xi-api-key", apiKey.trim())
                    .get()
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        return@withContext Result.failure(IllegalStateException("ElevenLabs HTTP ${resp.code}"))
                    }
                    val json = JSONObject(resp.body?.string().orEmpty())
                    val arr = json.optJSONArray("voices")
                        ?: return@withContext Result.success(emptyList())
                    val out = (0 until arr.length()).mapNotNull { idx ->
                        val v = arr.optJSONObject(idx) ?: return@mapNotNull null
                        ExternalVoiceProfile(
                            voiceId = v.optString("voice_id"),
                            name = v.optString("name"),
                            category = v.optString("category", "voice")
                        )
                    }
                    Result.success(out)
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun synthesizeElevenLabs(
        baseUrl: String,
        apiKey: String,
        voiceId: String,
        text: String,
        destFile: File
    ): Result<File> = withContext(Dispatchers.IO) {
        try {
            val root = baseUrl.trimEnd('/')
            val url = "$root/text-to-speech/$voiceId"
            val payload = JSONObject().apply {
                put("text", text)
                put("model_id", "eleven_multilingual_v2")
            }.toString().toRequestBody("application/json".toMediaType())

            val req = Request.Builder()
                .url(url)
                .header("xi-api-key", apiKey.trim())
                .header("Accept", "audio/mpeg")
                .post(payload)
                .build()

            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(IllegalStateException("ElevenLabs synthesis HTTP ${resp.code}"))
                }
                resp.body?.byteStream()?.use { input ->
                    destFile.outputStream().use { out -> input.copyTo(out) }
                }
                if (destFile.exists() && destFile.length() > 100L) Result.success(destFile)
                else Result.failure(IllegalStateException("Empty audio returned"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun transcribeWithWhisper(
        endpointUrl: String,
        apiKey: String,
        audioFile: File,
        languageIso: String? = null
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            if (!audioFile.exists()) {
                return@withContext Result.failure(IllegalArgumentException("Audio file not found"))
            }
            val bodyBuilder = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart(
                    "file",
                    audioFile.name,
                    audioFile.asRequestBody("audio/*".toMediaType())
                )
                .addFormDataPart("model", "whisper-1")
                .addFormDataPart("response_format", "srt")

            if (!languageIso.isNullOrBlank()) {
                bodyBuilder.addFormDataPart("language", languageIso)
            }

            val req = Request.Builder()
                .url(endpointUrl.trim())
                .header("Authorization", "Bearer ${apiKey.trim()}")
                .post(bodyBuilder.build())
                .build()

            client.newCall(req).execute().use { resp ->
                val text = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(IllegalStateException("Whisper HTTP ${resp.code}: ${text.take(120)}"))
                }
                Result.success(text)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun upscaleImageIfConfigured(
        endpointUrl: String,
        apiKey: String,
        sourceFile: File,
        destFile: File
    ): Result<File> = withContext(Dispatchers.IO) {
        try {
            if (!sourceFile.exists()) {
                return@withContext Result.failure(IllegalArgumentException("Source image missing"))
            }
            val body = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart(
                    "image",
                    sourceFile.name,
                    sourceFile.asRequestBody("image/png".toMediaType())
                )
                .addFormDataPart("scale", "2")
                .build()

            val req = Request.Builder()
                .url(endpointUrl.trim())
                .header("Authorization", "Bearer ${apiKey.trim()}")
                .post(body)
                .build()

            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(IllegalStateException("Upscaler HTTP ${resp.code}"))
                }
                val contentType = resp.header("Content-Type").orEmpty()
                if (contentType.startsWith("image/")) {
                    resp.body?.byteStream()?.use { input ->
                        destFile.outputStream().use { out -> input.copyTo(out) }
                    }
                    if (destFile.exists() && destFile.length() > 256L) {
                        return@withContext Result.success(destFile)
                    }
                }
                Result.failure(IllegalStateException("Upscaler returned non-image response"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun generateCloudTextOrImageVideo(
        endpointUrl: String,
        apiKey: String,
        promptText: String,
        aspectRatio: String,
        durationSec: Int,
        referenceImageFile: File?,
        destMp4File: File
    ): Result<File> = withContext(Dispatchers.IO) {
        try {
            val root = endpointUrl.trim().trimEnd('/')
            val submitUrl = if (root.endsWith("/generations") || root.endsWith("/videos")) root else "$root/generations"
            val payload = JSONObject().apply {
                put("prompt", promptText.take(3000))
                put("aspect_ratio", aspectRatio)
                put("duration", durationSec.coerceIn(4, 15))
                if (referenceImageFile != null && referenceImageFile.exists()) {
                    val b64 = android.util.Base64.encodeToString(referenceImageFile.readBytes(), android.util.Base64.NO_WRAP)
                    put("image_base64", b64)
                }
            }.toString().toRequestBody("application/json".toMediaType())

            val submitReq = Request.Builder()
                .url(submitUrl)
                .header("Authorization", "Bearer ${apiKey.trim()}")
                .header("Content-Type", "application/json")
                .post(payload)
                .build()

            var directVideoUrl = ""
            var pollUrl = ""
            client.newCall(submitReq).execute().use { resp ->
                val ct = resp.header("Content-Type").orEmpty()
                if (resp.isSuccessful && ct.startsWith("video/")) {
                    resp.body?.byteStream()?.use { input -> destMp4File.outputStream().use { out -> input.copyTo(out) } }
                    if (destMp4File.exists() && destMp4File.length() > 1024L) return@withContext Result.success(destMp4File)
                }
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(
                        IllegalStateException("Cloud Video API HTTP ${resp.code}: ${raw.take(160)}")
                    )
                }
                val json = JSONObject(raw)
                directVideoUrl = json.optString("video_url")
                    .ifBlank { json.optString("output_url") }
                    .ifBlank { json.optString("url") }
                val jobId = json.optString("id").ifBlank { json.optString("job_id") }
                pollUrl = json.optString("status_url")
                    .ifBlank { if (jobId.isNotBlank()) "$submitUrl/$jobId" else "" }
            }

            if (directVideoUrl.isBlank() && pollUrl.isNotBlank()) {
                repeat(18) {
                    kotlinx.coroutines.delay(2500L)
                    val pollReq = Request.Builder()
                        .url(pollUrl)
                        .header("Authorization", "Bearer ${apiKey.trim()}")
                        .get()
                        .build()
                    client.newCall(pollReq).execute().use { pResp ->
                        if (pResp.isSuccessful) {
                            val pJson = JSONObject(pResp.body?.string().orEmpty())
                            val status = pJson.optString("status").uppercase()
                            val urlCandidate = pJson.optString("video_url")
                                .ifBlank { pJson.optString("output_url") }
                                .ifBlank { pJson.optJSONArray("output")?.optString(0).orEmpty() }
                            if (urlCandidate.isNotBlank()) {
                                directVideoUrl = urlCandidate
                                return@repeat
                            }
                            if (status in setOf("FAILED", "ERROR", "CANCELLED")) {
                                return@withContext Result.failure(
                                    IllegalStateException("Cloud video render failed on provider: $status")
                                )
                            }
                        }
                    }
                }
            }

            if (directVideoUrl.isBlank()) {
                return@withContext Result.failure(
                    IllegalStateException("Cloud video provider did not return an MP4 output URL within timeout.")
                )
            }

            client.newCall(Request.Builder().url(directVideoUrl).get().build()).execute().use { dl ->
                if (!dl.isSuccessful) {
                    return@withContext Result.failure(IllegalStateException("Failed downloading cloud MP4 HTTP ${dl.code}"))
                }
                dl.body?.byteStream()?.use { input ->
                    destMp4File.outputStream().use { out -> input.copyTo(out) }
                }
            }
            if (destMp4File.exists() && destMp4File.length() > 1024L) {
                Result.success(destMp4File)
            } else {
                Result.failure(IllegalStateException("Downloaded cloud video MP4 file was empty."))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
