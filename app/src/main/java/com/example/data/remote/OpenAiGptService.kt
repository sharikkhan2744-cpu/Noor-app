package com.example.data.remote

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import com.example.core.SacredFigureGuard
import com.example.data.model.AiChatMessageDoc
import com.example.data.model.OneClickCinematicPlan
import com.example.data.model.OneClickSceneBlueprint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

data class OpenAiChatResult(
    val content: String,
    val modelUsed: String
)

/**
 * Direct OpenAI Chat Completions, Image Generation fallback, and TTS client.
 * Reads API key privately from user DataStore or optional BuildConfig.OPENAI_API_KEY.
 */
class OpenAiGptService(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()
) {
    suspend fun chatCompletion(
        baseUrl: String,
        apiKey: String,
        modelId: String,
        systemPrompt: String,
        history: List<AiChatMessageDoc>,
        userPrompt: String,
        maxTokens: Int = 1800
    ): Result<OpenAiChatResult> = withContext(Dispatchers.IO) {
        try {
            val root = baseUrl.trimEnd('/')
            val url = if (root.endsWith("/chat/completions")) root else "$root/chat/completions"
            val payload = buildChatRequestPayload(
                modelId = modelId,
                systemPrompt = systemPrompt,
                history = history,
                userPrompt = userPrompt,
                maxTokens = maxTokens
            )

            val req = Request.Builder()
                .url(url)
                .header("Authorization", "Bearer ${apiKey.trim()}")
                .header("Content-Type", "application/json")
                .post(payload.toString().toRequestBody("application/json".toMediaType()))
                .build()

            client.newCall(req).execute().use { resp ->
                val rawBody = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    val errDetail = runCatching {
                        JSONObject(rawBody).optJSONObject("error")?.optString("message")
                    }.getOrNull()?.takeIf { it.isNotBlank() } ?: rawBody.take(180)
                    return@withContext Result.failure(
                        IllegalStateException("OpenAI HTTP ${resp.code}: $errDetail")
                    )
                }
                val json = JSONObject(rawBody)
                val choices = json.optJSONArray("choices")
                val text = choices?.optJSONObject(0)
                    ?.optJSONObject("message")
                    ?.optString("content")
                    ?.trim()
                    .orEmpty()
                if (text.isBlank()) {
                    return@withContext Result.failure(IllegalStateException("OpenAI returned empty completion."))
                }
                val resolvedModel = json.optString("model", modelId).ifBlank { modelId }
                Result.success(OpenAiChatResult(content = text, modelUsed = resolvedModel))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun generateImageFallback(
        baseUrl: String,
        apiKey: String,
        promptText: String,
        aspectRatio: String,
        sacredProtection: Boolean
    ): Result<Bitmap> = withContext(Dispatchers.IO) {
        try {
            val guard = SacredFigureGuard.enforce(promptText, "", sacredProtection)
            val safePrompt = buildString {
                append(guard.sanitizedPrompt)
                if (guard.negativeAdditions.isNotBlank()) {
                    append(". Strictly avoid: ").append(guard.negativeAdditions)
                }
            }.take(3800)

            val sizeStr = when (aspectRatio) {
                "9:16" -> "1024x1792"
                "1:1" -> "1024x1024"
                else -> "1792x1024"
            }
            val root = baseUrl.trimEnd('/')
            val url = "$root/images/generations"

            // Try gpt-image-1 first, then dall-e-3 if model unsupported
            val modelsToTry = listOf(
                "gpt-image-1" to when (aspectRatio) {
                    "9:16" -> "1024x1536"
                    "1:1" -> "1024x1024"
                    else -> "1536x1024"
                },
                "dall-e-3" to sizeStr
            )
            var lastErr: Throwable? = null
            for ((model, dims) in modelsToTry) {
                val jsonBody = JSONObject().apply {
                    put("model", model)
                    put("prompt", safePrompt)
                    put("n", 1)
                    put("size", dims)
                    if (model == "dall-e-3") put("response_format", "b64_json")
                }
                val req = Request.Builder()
                    .url(url)
                    .header("Authorization", "Bearer ${apiKey.trim()}")
                    .header("Content-Type", "application/json")
                    .post(jsonBody.toString().toRequestBody("application/json".toMediaType()))
                    .build()

                client.newCall(req).execute().use { resp ->
                    val raw = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        lastErr = IllegalStateException("OpenAI Images ($model) HTTP ${resp.code}: ${raw.take(160)}")
                    } else {
                        val obj = JSONObject(raw)
                        val data = obj.optJSONArray("data")?.optJSONObject(0)
                        val b64 = data?.optString("b64_json").orEmpty()
                        if (b64.isNotBlank()) {
                            val bytes = Base64.decode(b64, Base64.DEFAULT)
                            val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                            if (bmp != null) return@withContext Result.success(bmp)
                        }
                        val imgUrl = data?.optString("url").orEmpty()
                        if (imgUrl.isNotBlank()) {
                            client.newCall(Request.Builder().url(imgUrl).get().build()).execute().use { imgResp ->
                                if (imgResp.isSuccessful) {
                                    val bytes = imgResp.body?.bytes()
                                    if (bytes != null) {
                                        val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                                        if (bmp != null) return@withContext Result.success(bmp)
                                    }
                                }
                            }
                        }
                        lastErr = IllegalStateException("OpenAI Images returned no decodable bitmap.")
                    }
                }
            }
            Result.failure(lastErr ?: IllegalStateException("OpenAI image fallback unavailable."))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun synthesizeSpeechMp3(
        baseUrl: String,
        apiKey: String,
        voiceName: String,
        text: String,
        destFile: File
    ): Result<File> = withContext(Dispatchers.IO) {
        try {
            val root = baseUrl.trimEnd('/')
            val url = "$root/audio/speech"
            val allowedVoice = voiceName.lowercase().takeIf {
                it in setOf("alloy", "ash", "ballad", "coral", "echo", "fable", "onyx", "nova", "sage", "shimmer")
            } ?: "onyx"

            val payload = JSONObject().apply {
                put("model", "gpt-4o-mini-tts")
                put("voice", allowedVoice)
                put("input", text.take(4000))
                put("response_format", "mp3")
            }
            val req = Request.Builder()
                .url(url)
                .header("Authorization", "Bearer ${apiKey.trim()}")
                .header("Content-Type", "application/json")
                .post(payload.toString().toRequestBody("application/json".toMediaType()))
                .build()

            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(IllegalStateException("OpenAI TTS HTTP ${resp.code}"))
                }
                resp.body?.byteStream()?.use { input ->
                    destFile.outputStream().use { out -> input.copyTo(out) }
                }
                if (destFile.exists() && destFile.length() > 100L) Result.success(destFile)
                else Result.failure(IllegalStateException("OpenAI TTS returned empty audio."))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun generateOneClickPlanWithGpt(
        baseUrl: String,
        apiKey: String,
        modelId: String,
        title: String,
        detectedLanguage: String,
        aspectRatio: String,
        styleDirective: String,
        hadithGuidance: String,
        sacredProtection: Boolean
    ): Result<OneClickCinematicPlan> {
        val guardRule = if (sacredProtection) {
            "NEVER depict faces of Prophet Muhammad (PBUH), any Prophet, or Rashidun/Ahl al-Bayt companions such as Ali (RA) in visualPrompt. Use desert horizons, architecture, calligraphy scrolls, lamps, and distant silhouettes."
        } else {
            "Keep visuals respectful and cinematic."
        }
        val sys = """
            You are an Islamic documentary and AI video director. Respond with valid JSON ONLY (no markdown fences).
            Required JSON keys:
            {
              "title": string,
              "detectedLanguage": string,
              "historicalFraming": string,
              "moodPreset": "Desert Wind Drone" | "Tranquil Maqam Pad" | "Dawn Horizon Ambient" | "Warm Meditation Drone",
              "fullScript": string,
              "references": [string],
              "scenes": [
                {
                  "sceneTitle": string,
                  "narrationText": string,
                  "visualPrompt": string,
                  "shotType": string,
                  "lightingMood": "GOLDEN_DAWN" | "DESERT_AMBER" | "NIGHT_MOONLIGHT" | "EMERALD_COURTYARD" | "DOCUMENTARY_NEUTRAL",
                  "cameraMotion": "SLOW_ZOOM_IN" | "SLOW_ZOOM_OUT" | "PAN_LEFT" | "PAN_RIGHT" | "DOLLY_FORWARD" | "TILT_UP" | "PARALLAX_DRIFT",
                  "transitionType": "CROSSFADE" | "FADE_BLACK" | "LIGHT_SWEEP",
                  "durationSec": integer (5-12),
                  "subtitleCue": string
                }
              ]
            }
            $guardRule
        """.trimIndent()

        val usr = """
            Create a 6-scene cinematic video plan for title: "$title"
            Language for narration & subtitles: $detectedLanguage
            Aspect ratio: $aspectRatio
            Visual style directive: $styleDirective
            $hadithGuidance
        """.trimIndent()

        val res = chatCompletion(
            baseUrl = baseUrl,
            apiKey = apiKey,
            modelId = modelId,
            systemPrompt = sys,
            history = emptyList(),
            userPrompt = usr,
            maxTokens = 2600
        )
        return res.mapCatching { chat ->
            val cleanedJson = chat.content
                .removePrefix("```json")
                .removePrefix("```")
                .removeSuffix("```")
                .trim()
            val root = JSONObject(cleanedJson)
            val arr = root.getJSONArray("scenes")
            val scenes = (0 until arr.length()).map { i ->
                val obj = arr.getJSONObject(i)
                val guarded = SacredFigureGuard.enforce(obj.optString("visualPrompt"), "", sacredProtection)
                val nar = obj.optString("narrationText").trim()
                OneClickSceneBlueprint(
                    sceneTitle = obj.optString("sceneTitle", "Scene ${i + 1}"),
                    narrationText = nar,
                    visualPrompt = "${guarded.sanitizedPrompt}, $styleDirective",
                    shotType = obj.optString("shotType", "Wide Cinematic"),
                    lightingMood = obj.optString("lightingMood", "DESERT_AMBER"),
                    cameraMotion = obj.optString("cameraMotion", "SLOW_ZOOM_IN"),
                    transitionType = obj.optString("transitionType", "CROSSFADE"),
                    durationSec = obj.optInt("durationSec", 7).coerceIn(5, 14),
                    subtitleCue = obj.optString("subtitleCue").ifBlank { nar.take(120) }
                )
            }
            val refsArr = root.optJSONArray("references")
            val refs = if (refsArr != null) (0 until refsArr.length()).map { refsArr.getString(it) } else emptyList()
            OneClickCinematicPlan(
                title = root.optString("title", title).ifBlank { title },
                detectedLanguage = root.optString("detectedLanguage", detectedLanguage),
                historicalFraming = root.optString("historicalFraming", ""),
                moodPreset = root.optString("moodPreset", "Desert Wind Drone"),
                fullScript = root.optString("fullScript", scenes.joinToString("\n\n") { it.narrationText }),
                references = refs,
                scenes = scenes
            )
        }
    }

    suspend fun pingModels(baseUrl: String, apiKey: String): Result<String> = withContext(Dispatchers.IO) {
        try {
            val url = "${baseUrl.trimEnd('/')}/models"
            val req = Request.Builder()
                .url(url)
                .header("Authorization", "Bearer ${apiKey.trim()}")
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) Result.success("OpenAI API reachable (HTTP ${resp.code})")
                else Result.failure(IllegalStateException("OpenAI HTTP ${resp.code}"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    companion object {
        val AVAILABLE_MODELS = listOf("gpt-4o-mini", "gpt-4o", "gpt-4.1-mini", "gpt-4-turbo")

        fun buildChatRequestPayload(
            modelId: String,
            systemPrompt: String,
            history: List<AiChatMessageDoc>,
            userPrompt: String,
            maxTokens: Int
        ): JSONObject {
            val msgs = JSONArray()
            msgs.put(JSONObject().apply {
                put("role", "system")
                put("content", systemPrompt)
            })
            history.takeLast(12).forEach { msg ->
                msgs.put(JSONObject().apply {
                    put("role", if (msg.role.equals("ASSISTANT", ignoreCase = true)) "assistant" else "user")
                    put("content", msg.content.take(8000))
                })
            }
            msgs.put(JSONObject().apply {
                put("role", "user")
                put("content", userPrompt)
            })
            return JSONObject().apply {
                put("model", modelId.ifBlank { "gpt-4o-mini" })
                put("messages", msgs)
                put("temperature", 0.35)
                put("max_tokens", maxTokens.coerceIn(256, 4096))
            }
        }
    }
}
