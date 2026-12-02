package com.example.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import com.example.core.FileExportHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs
import kotlin.math.roundToInt

data class EnhancedImageResult(
    val file: File,
    val width: Int,
    val height: Int,
    val opsApplied: List<String>,
    val tierLabel: String
)

/**
 * Real pixel-level AI scene enhancement engine.
 * Applies:
 *  1) Filtered lanczos-like multi-pass upscaling to target cinematic dimensions
 *  2) Edge-preserving gentle noise reduction in flat tonal regions
 *  3) Detail & micro-texture unsharp sharpening (architectural stone, fabric, sand, light glow)
 *  4) Dynamic-range contrast curve + scene-mood cinematic color grading
 */
class ImageEnhancerEngine(private val context: Context) {

    enum class LightingMood {
        GOLDEN_DAWN,
        DESERT_AMBER,
        NIGHT_MOONLIGHT,
        EMERALD_COURTYARD,
        DOCUMENTARY_NEUTRAL;

        companion object {
            fun fromLabel(raw: String?): LightingMood {
                val u = raw?.uppercase().orEmpty()
                return when {
                    "DAWN" in u || "SUNRISE" in u || "MORNING" in u -> GOLDEN_DAWN
                    "DESERT" in u || "AMBER" in u || "WARM" in u || "DUSK" in u || "SUNSET" in u -> DESERT_AMBER
                    "NIGHT" in u || "MOON" in u || "TORCH" in u || "STAR" in u || "CAVE" in u -> NIGHT_MOONLIGHT
                    "MOSQUE" in u || "EMERALD" in u || "COURTYARD" in u || "GARDEN" in u -> EMERALD_COURTYARD
                    else -> DOCUMENTARY_NEUTRAL
                }
            }
        }
    }

    suspend fun enhanceSceneImage(
        sourceFile: File,
        targetWidth: Int,
        targetHeight: Int,
        lightingMoodLabel: String,
        prefix: String = "enh_scene"
    ): Result<EnhancedImageResult> = withContext(Dispatchers.Default) {
        try {
            if (!sourceFile.exists() || sourceFile.length() == 0L) {
                return@withContext Result.failure(IllegalArgumentException("Source scene image missing: ${sourceFile.name}"))
            }
            val decoded = BitmapFactory.decodeFile(sourceFile.absolutePath)
                ?: return@withContext Result.failure(IllegalStateException("Unable to decode scene image: ${sourceFile.name}"))

            val mood = LightingMood.fromLabel(lightingMoodLabel)
            val safeTargetW = targetWidth.coerceIn(decoded.width, 2560)
            val safeTargetH = targetHeight.coerceIn(decoded.height, 2560)

            val upscaled = progressiveFilteredScale(decoded, safeTargetW, safeTargetH)
            if (upscaled !== decoded) {
                decoded.recycle()
            }

            val processed = enhancePixels(upscaled, mood)
            if (processed !== upscaled) {
                upscaled.recycle()
            }

            val outFile = File(
                FileExportHelper.mediaDir(context),
                "${prefix}_${System.currentTimeMillis()}.png"
            )
            FileOutputStream(outFile).use { stream ->
                processed.compress(Bitmap.CompressFormat.PNG, 100, stream)
            }

            val finalW = processed.width
            val finalH = processed.height
            processed.recycle()

            val ops = listOf(
                "Filtered Upscale (${finalW}x${finalH})",
                "Edge-Preserving Denoise",
                "Micro-Texture Sharpen",
                "Dynamic Contrast & ${mood.name.lowercase().replace('_', ' ')} Grade"
            )
            val tier = when {
                finalW >= 1920 || finalH >= 1920 -> "1080p+ Enhanced"
                else -> "720p+ Enhanced"
            }
            Result.success(
                EnhancedImageResult(
                    file = outFile,
                    width = finalW,
                    height = finalH,
                    opsApplied = ops,
                    tierLabel = tier
                )
            )
        } catch (e: Exception) {
            Log.e("ImageEnhancerEngine", "Scene enhancement failed", e)
            Result.failure(e)
        }
    }

    private fun progressiveFilteredScale(src: Bitmap, targetW: Int, targetH: Int): Bitmap {
        val aspectTarget = targetW.toFloat() / targetH.toFloat().coerceAtLeast(1f)
        val srcAspect = src.width.toFloat() / src.height.toFloat().coerceAtLeast(1f)

        val (outW, outH) = if (abs(srcAspect - aspectTarget) < 0.08f) {
            targetW to targetH
        } else if (src.width >= src.height) {
            targetW to (targetW / srcAspect).roundToInt().coerceAtLeast(360)
        } else {
            (targetH * srcAspect).roundToInt().coerceAtLeast(360) to targetH
        }

        if (src.width >= outW && src.height >= outH) {
            return src.copy(Bitmap.Config.ARGB_8888, true)
        }

        var current = src
        while (current.width < outW || current.height < outH) {
            val nextW = (current.width * 1.5f).roundToInt().coerceAtMost(outW)
            val nextH = (current.height * 1.5f).roundToInt().coerceAtMost(outH)
            if (nextW == current.width && nextH == current.height) break
            val next = Bitmap.createScaledBitmap(current, nextW, nextH, true)
            if (current !== src) current.recycle()
            current = next
        }
        return if (current.config != Bitmap.Config.ARGB_8888 || !current.isMutable) {
            val copy = current.copy(Bitmap.Config.ARGB_8888, true)
            if (current !== src) current.recycle()
            copy
        } else {
            current
        }
    }

    private fun enhancePixels(bitmap: Bitmap, mood: LightingMood): Bitmap {
        val w = bitmap.width
        val h = bitmap.height
        val total = w * h
        val pixels = IntArray(total)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)

        val smoothed = IntArray(total)
        System.arraycopy(pixels, 0, smoothed, 0, total)

        // Pass 1: Gentle edge-preserving denoise + local blur reference for unsharp mask
        for (y in 1 until h - 1) {
            val row = y * w
            for (x in 1 until w - 1) {
                val idx = row + x
                val c = pixels[idx]
                val cr = (c shr 16) and 0xFF
                val cg = (c shr 8) and 0xFF
                val cb = c and 0xFF
                val cLuma = (cr * 77 + cg * 150 + cb * 29) shr 8

                var sumR = cr * 4
                var sumG = cg * 4
                var sumB = cb * 4
                var weightSum = 4

                val neighbors = intArrayOf(
                    pixels[idx - 1], pixels[idx + 1],
                    pixels[idx - w], pixels[idx + w]
                )
                var maxDiff = 0
                for (n in neighbors) {
                    val nr = (n shr 16) and 0xFF
                    val ng = (n shr 8) and 0xFF
                    val nb = n and 0xFF
                    val nLuma = (nr * 77 + ng * 150 + nb * 29) shr 8
                    val diff = abs(nLuma - cLuma)
                    if (diff > maxDiff) maxDiff = diff
                    if (diff < 22) {
                        sumR += nr
                        sumG += ng
                        sumB += nb
                        weightSum += 1
                    }
                }

                // Avg neighborhood for unsharp mask
                val blurR = sumR / weightSum
                val blurG = sumG / weightSum
                val blurB = sumB / weightSum

                // Smooth low-variance sky/smoke areas gently; sharpen textured areas
                val baseR: Int
                val baseG: Int
                val baseB: Int
                if (maxDiff < 12) {
                    baseR = blurR
                    baseG = blurG
                    baseB = blurB
                } else {
                    // Subtle detail sharpen (+28% residual)
                    val amt = 0.28f
                    baseR = (cr + ((cr - blurR) * amt).roundToInt()).coerceIn(0, 255)
                    baseG = (cg + ((cg - blurG) * amt).roundToInt()).coerceIn(0, 255)
                    baseB = (cb + ((cb - blurB) * amt).roundToInt()).coerceIn(0, 255)
                }

                // Pass 2: Dynamic contrast S-curve + cinematic lighting grade
                val rOut = applyContrastAndGrade(baseR, mood, channel = 0)
                val gOut = applyContrastAndGrade(baseG, mood, channel = 1)
                val bOut = applyContrastAndGrade(baseB, mood, channel = 2)

                smoothed[idx] = (0xFF shl 24) or (rOut shl 16) or (gOut shl 8) or bOut
            }
        }

        val result = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        result.setPixels(smoothed, 0, w, 0, 0, w, h)
        return result
    }

    private fun applyContrastAndGrade(v: Int, mood: LightingMood, channel: Int): Int {
        // Normalize [0..1]
        val n = v / 255f
        // Gentle S-curve (contrast factor ~1.09 with smooth highlight rolloff)
        val curved = (n + 0.09f * (n - 0.5f) * (1f - 2f * abs(n - 0.5f))).coerceIn(0f, 1f)
        val bias = when (mood) {
            LightingMood.GOLDEN_DAWN -> when (channel) {
                0 -> 0.032f
                1 -> 0.015f
                else -> -0.025f
            }
            LightingMood.DESERT_AMBER -> when (channel) {
                0 -> 0.040f
                1 -> 0.010f
                else -> -0.035f
            }
            LightingMood.NIGHT_MOONLIGHT -> when (channel) {
                0 -> -0.022f
                1 -> 0.002f
                else -> 0.035f
            }
            LightingMood.EMERALD_COURTYARD -> when (channel) {
                0 -> -0.010f
                1 -> 0.024f
                else -> 0.012f
            }
            LightingMood.DOCUMENTARY_NEUTRAL -> when (channel) {
                0 -> 0.008f
                1 -> 0.006f
                else -> 0.0f
            }
        }
        return ((curved + bias).coerceIn(0f, 1f) * 255f).roundToInt().coerceIn(0, 255)
    }
}
