package com.example.data.model

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class VideoGenerationRequest(
    val prompt: String,
    @Json(name = "aspect_ratio") val aspectRatio: String = "16:9",
    val duration: Int = 6,
    val resolution: String = "1080p",
    val style: String? = null,
    @Json(name = "image_base64") val imageBase64: String? = null,
    @Json(name = "image_url") val imageUrl: String? = null,
    val model: String? = null
)

@JsonClass(generateAdapter = true)
data class VideoGenerationInitResponse(
    val id: String? = null,
    @Json(name = "job_id") val jobId: String? = null,
    @Json(name = "task_id") val taskId: String? = null,
    val status: String = "PENDING",
    @Json(name = "status_url") val statusUrl: String? = null,
    @Json(name = "video_url") val videoUrl: String? = null,
    @Json(name = "output_url") val outputUrl: String? = null,
    val error: String? = null
) {
    fun resolvedTaskId(): String =
        id?.takeIf { it.isNotBlank() }
            ?: jobId?.takeIf { it.isNotBlank() }
            ?: taskId?.takeIf { it.isNotBlank() }
            ?: ""

    fun resolvedVideoUrl(): String =
        videoUrl?.takeIf { it.isNotBlank() }
            ?: outputUrl?.takeIf { it.isNotBlank() }
            ?: ""
}

@JsonClass(generateAdapter = true)
data class VideoTaskStatusResponse(
    val id: String? = null,
    @Json(name = "job_id") val jobId: String? = null,
    @Json(name = "task_id") val taskId: String? = null,
    val status: String = "PROCESSING",
    val progress: Float? = null,
    @Json(name = "video_url") val videoUrl: String? = null,
    @Json(name = "output_url") val outputUrl: String? = null,
    val output: List<String>? = null,
    @Json(name = "thumbnail_url") val thumbnailUrl: String? = null,
    val error: String? = null,
    val message: String? = null
) {
    fun resolvedVideoUrl(): String =
        videoUrl?.takeIf { it.isNotBlank() }
            ?: outputUrl?.takeIf { it.isNotBlank() }
            ?: output?.firstOrNull { it.isNotBlank() }
            ?: ""

    fun normalizedStatus(): String = status.trim().uppercase()

    fun isTerminalSuccess(): Boolean =
        normalizedStatus() in setOf("COMPLETED", "SUCCEEDED", "SUCCESS", "DONE", "READY") ||
            resolvedVideoUrl().isNotBlank()

    fun isTerminalFailure(): Boolean =
        normalizedStatus() in setOf("FAILED", "ERROR", "CANCELLED", "CANCELED", "REJECTED")
}

@JsonClass(generateAdapter = true)
data class VideoResultDetailsResponse(
    val id: String? = null,
    val status: String = "COMPLETED",
    @Json(name = "video_url") val videoUrl: String? = null,
    @Json(name = "output_url") val outputUrl: String? = null,
    @Json(name = "thumbnail_url") val thumbnailUrl: String? = null,
    val duration: Double? = null,
    val width: Int? = null,
    val height: Int? = null,
    val fps: Int? = null,
    val format: String? = "mp4",
    val error: String? = null
) {
    fun resolvedVideoUrl(): String =
        videoUrl?.takeIf { it.isNotBlank() }
            ?: outputUrl?.takeIf { it.isNotBlank() }
            ?: ""
}
