package com.example.data.repository

import android.util.Base64
import com.example.data.local.ProviderPreferencesStore
import com.example.data.local.VideoGenerationTaskDao
import com.example.data.local.VideoGenerationTaskEntity
import com.example.data.model.VideoGenerationRequest
import com.example.data.model.VideoResultDetailsResponse
import com.example.data.remote.VideoGenerationApiService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

/**
 * Orchestrates Retrofit VideoGenerationApiService calls and local Room database (VideoGenerationTaskDao)
 * updates, providing clean suspend and Flow APIs to initiate generation, poll task status,
 * fetch final video details, and download playable MP4 outputs.
 */
class VideoRepository(
    private val taskDao: VideoGenerationTaskDao,
    private val providerStore: ProviderPreferencesStore,
    private val apiFactory: (baseUrl: String) -> VideoGenerationApiService = { base ->
        VideoGenerationApiService.create(base)
    }
) {
    fun observeTasks(): Flow<List<VideoGenerationTaskEntity>> = taskDao.observeAllTasks()

    fun observeProjectTasks(projectId: String): Flow<List<VideoGenerationTaskEntity>> =
        taskDao.observeTasksForProject(projectId)

    fun observeTask(taskId: String): Flow<VideoGenerationTaskEntity?> = taskDao.observeTask(taskId)

    suspend fun getTask(taskId: String): VideoGenerationTaskEntity? = withContext(Dispatchers.IO) {
        taskDao.getTaskById(taskId)
    }

    suspend fun initiateGeneration(
        projectId: String,
        prompt: String,
        aspectRatio: String = "16:9",
        durationSec: Int = 6,
        resolution: String = "1080p",
        style: String? = null,
        referenceImageFile: File? = null
    ): Result<VideoGenerationTaskEntity> = withContext(Dispatchers.IO) {
        try {
            val creds = providerStore.getRawCredentials("cloud_video_motion")
                ?: return@withContext Result.failure(
                    IllegalStateException("Cloud Video Generation (Veo / Runway / Kling) is not configured in Provider Center.")
                )
            val endpoint = creds.first.trim()
            val apiKey = creds.second.trim()
            val submitUrl = resolveSubmitUrl(endpoint)
            val api = apiFactory(endpoint)

            val imageBase64 = if (referenceImageFile != null && referenceImageFile.exists() && referenceImageFile.length() > 0L) {
                Base64.encodeToString(referenceImageFile.readBytes(), Base64.NO_WRAP)
            } else null

            val request = VideoGenerationRequest(
                prompt = prompt.take(3000),
                aspectRatio = aspectRatio,
                duration = durationSec.coerceIn(4, 15),
                resolution = resolution,
                style = style,
                imageBase64 = imageBase64
            )

            val response = api.initiateGenerationAtUrl(
                submitUrl = submitUrl,
                bearerAuth = "Bearer $apiKey",
                request = request
            )

            if (!response.isSuccessful) {
                val errBody = runCatching { response.errorBody()?.string().orEmpty() }.getOrDefault("")
                return@withContext Result.failure(
                    IllegalStateException("Cloud Video API HTTP ${response.code()}: ${errBody.take(180)}")
                )
            }

            val body = response.body()
                ?: return@withContext Result.failure(IllegalStateException("Cloud Video API returned an empty response body."))

            if (!body.error.isNullOrBlank()) {
                return@withContext Result.failure(IllegalStateException("Cloud Video API error: ${body.error}"))
            }

            val resolvedId = body.resolvedTaskId().ifBlank { "task_${UUID.randomUUID().toString().take(12)}" }
            val directUrl = body.resolvedVideoUrl().takeIf { it.isNotBlank() }
            val resolvedStatusUrl = body.statusUrl?.takeIf { it.isNotBlank() }
                ?: if (body.resolvedTaskId().isNotBlank()) "$submitUrl/${body.resolvedTaskId()}" else null

            val initialStatus = when {
                directUrl != null -> "COMPLETED"
                body.status.isNotBlank() -> body.status.trim().uppercase()
                else -> "PENDING"
            }

            val entity = VideoGenerationTaskEntity(
                taskId = resolvedId,
                projectId = projectId,
                prompt = prompt.take(1000),
                aspectRatio = aspectRatio,
                durationSec = durationSec.coerceIn(4, 15),
                style = style.orEmpty(),
                providerEndpoint = endpoint,
                status = initialStatus,
                progress = if (directUrl != null) 1f else 0.1f,
                statusUrl = resolvedStatusUrl,
                remoteVideoUrl = directUrl
            )
            taskDao.upsertTask(entity)
            Result.success(entity)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun pollStatus(taskId: String): Result<VideoGenerationTaskEntity> = withContext(Dispatchers.IO) {
        try {
            val existing = taskDao.getTaskById(taskId)
                ?: return@withContext Result.failure(IllegalStateException("Video task $taskId not found in local database."))

            if (existing.status == "COMPLETED" && !existing.remoteVideoUrl.isNullOrBlank()) {
                return@withContext Result.success(existing)
            }

            val creds = providerStore.getRawCredentials("cloud_video_motion")
                ?: return@withContext Result.failure(IllegalStateException("Cloud Video provider credentials missing."))

            val api = apiFactory(existing.providerEndpoint.ifBlank { creds.first })
            val authHeader = "Bearer ${creds.second.trim()}"
            val response = if (!existing.statusUrl.isNullOrBlank()) {
                api.getTaskStatusAtUrl(existing.statusUrl, authHeader)
            } else {
                api.getTaskStatus(authHeader, existing.taskId)
            }

            if (!response.isSuccessful) {
                val errTxt = runCatching { response.errorBody()?.string().orEmpty() }.getOrDefault("")
                val msg = "Status poll HTTP ${response.code()}: ${errTxt.take(140)}"
                taskDao.updateTaskStatus(taskId, existing.status, existing.progress, null, msg)
                return@withContext Result.failure(IllegalStateException(msg))
            }

            val statusDto = response.body()
                ?: return@withContext Result.failure(IllegalStateException("Empty task status response."))

            val videoUrl = statusDto.resolvedVideoUrl().takeIf { it.isNotBlank() }
            val normalizedStatus = when {
                statusDto.isTerminalFailure() -> "FAILED"
                statusDto.isTerminalSuccess() -> "COMPLETED"
                else -> statusDto.normalizedStatus().ifBlank { "PROCESSING" }
            }
            val nextProgress = when {
                normalizedStatus == "COMPLETED" -> 0.95f
                statusDto.progress != null -> statusDto.progress.coerceIn(0f, 0.95f)
                else -> (existing.progress + 0.05f).coerceAtMost(0.90f)
            }
            val errMsg = if (normalizedStatus == "FAILED") {
                statusDto.error?.takeIf { it.isNotBlank() }
                    ?: statusDto.message?.takeIf { it.isNotBlank() }
                    ?: "Cloud video render failed (${statusDto.status})"
            } else null

            taskDao.updateTaskStatus(
                taskId = taskId,
                status = normalizedStatus,
                progress = nextProgress,
                remoteVideoUrl = videoUrl,
                errorMessage = errMsg
            )

            val updated = taskDao.getTaskById(taskId) ?: existing.copy(
                status = normalizedStatus,
                progress = nextProgress,
                remoteVideoUrl = videoUrl ?: existing.remoteVideoUrl,
                thumbnailUrl = statusDto.thumbnailUrl ?: existing.thumbnailUrl,
                errorMessage = errMsg
            )
            Result.success(updated)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun pollUntilComplete(
        taskId: String,
        maxAttempts: Int = 20,
        delayMs: Long = 2500L,
        onProgress: ((VideoGenerationTaskEntity) -> Unit)? = null
    ): Result<VideoGenerationTaskEntity> = withContext(Dispatchers.IO) {
        var latest = taskDao.getTaskById(taskId)
            ?: return@withContext Result.failure(IllegalStateException("Video task $taskId not found."))
        onProgress?.invoke(latest)

        if (latest.status == "COMPLETED" && !latest.remoteVideoUrl.isNullOrBlank()) {
            return@withContext Result.success(latest)
        }

        repeat(maxAttempts) {
            delay(delayMs)
            val polled = pollStatus(taskId)
            if (polled.isSuccess) {
                latest = polled.getOrThrow()
                onProgress?.invoke(latest)
                if (latest.status == "FAILED") {
                    return@withContext Result.failure(
                        IllegalStateException(latest.errorMessage ?: "Cloud video generation failed.")
                    )
                }
                if (latest.status == "COMPLETED" || !latest.remoteVideoUrl.isNullOrBlank()) {
                    return@withContext Result.success(latest)
                }
            }
        }

        if (!latest.remoteVideoUrl.isNullOrBlank()) {
            return@withContext Result.success(latest)
        }

        val timeoutMsg = "Cloud video provider did not finish within ${(maxAttempts * delayMs) / 1000L}s."
        taskDao.updateTaskStatus(taskId, "FAILED", latest.progress, null, timeoutMsg)
        Result.failure(IllegalStateException(timeoutMsg))
    }

    suspend fun fetchVideoDetails(taskId: String): Result<VideoResultDetailsResponse> = withContext(Dispatchers.IO) {
        try {
            val task = taskDao.getTaskById(taskId)
                ?: return@withContext Result.failure(IllegalStateException("Task $taskId missing."))
            val creds = providerStore.getRawCredentials("cloud_video_motion")
                ?: return@withContext Result.failure(IllegalStateException("Cloud Video credentials missing."))
            val api = apiFactory(task.providerEndpoint.ifBlank { creds.first })
            val authHeader = "Bearer ${creds.second.trim()}"
            val resp = api.getVideoDetails(authHeader, taskId)
            if (resp.isSuccessful && resp.body() != null) {
                val details = resp.body()!!
                val url = details.resolvedVideoUrl().takeIf { it.isNotBlank() }
                if (url != null || !details.thumbnailUrl.isNullOrBlank()) {
                    taskDao.upsertTask(
                        task.copy(
                            remoteVideoUrl = url ?: task.remoteVideoUrl,
                            thumbnailUrl = details.thumbnailUrl ?: task.thumbnailUrl,
                            updatedAt = System.currentTimeMillis()
                        )
                    )
                }
                return@withContext Result.success(details)
            }

            // Fallback cleanly to stored URL when provider returns status payload without separate /result endpoint
            if (!task.remoteVideoUrl.isNullOrBlank()) {
                Result.success(
                    VideoResultDetailsResponse(
                        id = task.taskId,
                        status = task.status,
                        videoUrl = task.remoteVideoUrl,
                        thumbnailUrl = task.thumbnailUrl,
                        duration = task.durationSec.toDouble()
                    )
                )
            } else {
                Result.failure(IllegalStateException("Video details unavailable (HTTP ${resp.code()})."))
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun fetchResultsAndDownload(
        taskId: String,
        destMp4File: File
    ): Result<VideoGenerationTaskEntity> = withContext(Dispatchers.IO) {
        try {
            val task = taskDao.getTaskById(taskId)
                ?: return@withContext Result.failure(IllegalStateException("Task $taskId not found."))

            var videoUrl = task.remoteVideoUrl.orEmpty()
            var thumbUrl = task.thumbnailUrl
            if (videoUrl.isBlank()) {
                val details = fetchVideoDetails(taskId).getOrNull()
                videoUrl = details?.resolvedVideoUrl().orEmpty()
                thumbUrl = details?.thumbnailUrl ?: thumbUrl
            }

            if (videoUrl.isBlank()) {
                return@withContext Result.failure(IllegalStateException("No downloadable MP4 URL returned for task $taskId."))
            }

            val api = apiFactory(task.providerEndpoint.ifBlank { "https://api.islamicstudio.invalid/v1/" })
            val dlResp = api.downloadVideoFile(videoUrl)
            if (!dlResp.isSuccessful) {
                return@withContext Result.failure(IllegalStateException("Failed downloading cloud MP4 HTTP ${dlResp.code()}"))
            }

            dlResp.body()?.byteStream()?.use { input ->
                destMp4File.parentFile?.mkdirs()
                destMp4File.outputStream().use { out -> input.copyTo(out) }
            }

            if (!destMp4File.exists() || destMp4File.length() <= 1024L) {
                return@withContext Result.failure(IllegalStateException("Downloaded cloud video MP4 file was empty."))
            }

            taskDao.updateCompletedLocalVideo(
                taskId = taskId,
                localVideoPath = destMp4File.absolutePath,
                remoteVideoUrl = videoUrl,
                thumbnailUrl = thumbUrl
            )
            val updated = taskDao.getTaskById(taskId) ?: task.copy(
                status = "COMPLETED",
                progress = 1f,
                localVideoPath = destMp4File.absolutePath,
                remoteVideoUrl = videoUrl,
                thumbnailUrl = thumbUrl
            )
            Result.success(updated)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun generateAndDownloadVideo(
        projectId: String,
        prompt: String,
        aspectRatio: String,
        durationSec: Int,
        resolution: String = "1080p",
        style: String? = null,
        referenceImageFile: File? = null,
        destMp4File: File,
        onProgress: ((VideoGenerationTaskEntity) -> Unit)? = null
    ): Result<File> = withContext(Dispatchers.IO) {
        val initiated = initiateGeneration(
            projectId = projectId,
            prompt = prompt,
            aspectRatio = aspectRatio,
            durationSec = durationSec,
            resolution = resolution,
            style = style,
            referenceImageFile = referenceImageFile
        )
        if (initiated.isFailure) return@withContext Result.failure(initiated.exceptionOrNull()!!)
        val task = initiated.getOrThrow()

        val completed = pollUntilComplete(task.taskId, onProgress = onProgress)
        if (completed.isFailure) return@withContext Result.failure(completed.exceptionOrNull()!!)

        val downloaded = fetchResultsAndDownload(task.taskId, destMp4File)
        downloaded.map { File(it.localVideoPath ?: destMp4File.absolutePath) }
    }

    companion object {
        fun resolveSubmitUrl(endpointUrl: String): String {
            val root = endpointUrl.trim().trimEnd('/')
            return if (root.endsWith("/generations") || root.endsWith("/videos")) root else "$root/generations"
        }
    }
}
