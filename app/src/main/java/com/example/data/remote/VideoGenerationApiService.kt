package com.example.data.remote

import com.example.data.model.VideoGenerationInitResponse
import com.example.data.model.VideoGenerationRequest
import com.example.data.model.VideoResultDetailsResponse
import com.example.data.model.VideoTaskStatusResponse
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.OkHttpClient
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Streaming
import retrofit2.http.Url
import java.util.concurrent.TimeUnit

/**
 * Retrofit service interface for cloud AI video generation APIs (Text-to-Video & Image-to-Video).
 * Supports standard REST endpoints for initiating jobs, polling status, retrieving final video details, and streaming MP4 outputs.
 */
interface VideoGenerationApiService {

    @POST("generations")
    suspend fun initiateGeneration(
        @Header("Authorization") bearerAuth: String,
        @Body request: VideoGenerationRequest
    ): Response<VideoGenerationInitResponse>

    @POST
    suspend fun initiateGenerationAtUrl(
        @Url submitUrl: String,
        @Header("Authorization") bearerAuth: String,
        @Body request: VideoGenerationRequest
    ): Response<VideoGenerationInitResponse>

    @GET("generations/{taskId}")
    suspend fun getTaskStatus(
        @Header("Authorization") bearerAuth: String,
        @Path("taskId") taskId: String
    ): Response<VideoTaskStatusResponse>

    @GET
    suspend fun getTaskStatusAtUrl(
        @Url statusUrl: String,
        @Header("Authorization") bearerAuth: String
    ): Response<VideoTaskStatusResponse>

    @GET("generations/{taskId}/result")
    suspend fun getVideoDetails(
        @Header("Authorization") bearerAuth: String,
        @Path("taskId") taskId: String
    ): Response<VideoResultDetailsResponse>

    @GET
    suspend fun getVideoDetailsAtUrl(
        @Url detailsUrl: String,
        @Header("Authorization") bearerAuth: String
    ): Response<VideoResultDetailsResponse>

    @Streaming
    @GET
    suspend fun downloadVideoFile(
        @Url fileUrl: String
    ): Response<ResponseBody>

    companion object {
        fun create(
            baseUrl: String = "https://api.islamicstudio.invalid/v1/",
            client: OkHttpClient = defaultOkHttpClient()
        ): VideoGenerationApiService {
            val normalizedBase = ensureTrailingSlash(normalizeBaseUrl(baseUrl))
            val moshi = Moshi.Builder()
                .addLast(KotlinJsonAdapterFactory())
                .build()
            return Retrofit.Builder()
                .baseUrl(normalizedBase)
                .client(client)
                .addConverterFactory(MoshiConverterFactory.create(moshi))
                .build()
                .create(VideoGenerationApiService::class.java)
        }

        fun defaultOkHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(25, TimeUnit.SECONDS)
            .readTimeout(90, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .build()

        internal fun normalizeBaseUrl(endpointUrl: String): String {
            val trimmed = endpointUrl.trim().trimEnd('/')
            val stripped = when {
                trimmed.endsWith("/generations") -> trimmed.removeSuffix("/generations")
                trimmed.endsWith("/videos") -> trimmed.removeSuffix("/videos")
                else -> trimmed
            }
            return if (stripped.startsWith("http://") || stripped.startsWith("https://")) {
                stripped
            } else {
                "https://api.islamicstudio.invalid/v1"
            }
        }

        internal fun ensureTrailingSlash(url: String): String =
            if (url.endsWith("/")) url else "$url/"
    }
}
