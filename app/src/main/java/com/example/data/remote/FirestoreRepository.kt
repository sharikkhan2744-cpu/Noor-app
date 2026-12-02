package com.example.data.remote

import android.content.Context
import com.example.R
import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.example.data.model.AiChatConversation
import com.example.data.model.AiChatMessageDoc
import com.example.data.model.ExportRecord
import com.example.data.model.HadithVerificationRecord
import com.example.data.model.IslamicBookmark
import com.example.data.model.MediaAsset
import com.example.data.model.NoteCategory
import com.example.data.model.PersonalNote
import com.example.data.model.ProjectScene
import com.example.data.model.ProjectStatus
import com.example.data.model.ProjectType
import com.example.data.model.ResearchEntryType
import com.example.data.model.SavedResearchEntry
import com.example.data.model.StudioProject
import com.example.data.model.UserSettings
import com.example.data.model.VoiceProfile
import com.example.data.model.VoiceProviderType
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

class FirestoreRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in before accessing Firestore.")

    private fun sanitizeId(raw: String): String =
        raw.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(120).ifBlank { UUID.randomUUID().toString() }

    suspend fun ensureUserProfile(userId: String, displayName: String, photoUrl: String?): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Refusing cross-user profile write." }
            val docRef = db.collection("users").document(uid)
            val snap = docRef.get().await()
            val safeName = displayName.trim().ifBlank { "Creator" }.take(100)
            if (!snap.exists()) {
                val payload = mapOf(
                    "userId" to uid,
                    "displayName" to safeName,
                    "photoUrl" to photoUrl?.take(500),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.set(payload).await()
            } else {
                val payload = mapOf(
                    "displayName" to safeName,
                    "photoUrl" to photoUrl?.take(500),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.update(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    fun observeProjects(userId: String): Flow<List<StudioProject>> = flow {
        val uid = requireUserId()
        check(uid == userId)
        val path = "users/$uid/projects"
        emitAll(
            db.collection("users").document(uid).collection("projects")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(StudioProject::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeScenes(userId: String, projectId: String): Flow<List<ProjectScene>> = flow {
        val uid = requireUserId()
        check(uid == userId)
        val path = "users/$uid/projects/$projectId/scenes"
        emitAll(
            db.collection("users").document(uid).collection("projects").document(projectId)
                .collection("scenes")
                .orderBy("orderIndex", Query.Direction.ASCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(ProjectScene::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun createProject(project: StudioProject): Result<String> {
        var path = "users/${auth.currentUser?.uid ?: "unauth"}/projects"
        return try {
            val uid = requireUserId()
            val docId = sanitizeId(project.id.ifBlank { "proj_${UUID.randomUUID().toString().take(12)}" })
            val docRef = db.collection("users").document(uid).collection("projects").document(docId)
            path = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "title" to project.title.trim().ifBlank { "Untitled Project" }.take(160),
                "projectType" to ProjectType.safeParse(project.projectType).name,
                "aspectRatio" to project.aspectRatio.ifBlank { "16:9" },
                "resolution" to project.resolution.ifBlank { "1080p" },
                "targetDurationSec" to project.targetDurationSec.coerceIn(5L, 7200L),
                "fps" to project.fps.coerceIn(24L, 60L),
                "sacredProtection" to project.sacredProtection,
                "islamicMode" to project.islamicMode,
                "status" to ProjectStatus.safeParse(project.status).name,
                "scriptText" to project.scriptText.take(80000),
                "language" to project.language.ifBlank { "English" }.take(32),
                "favorite" to project.favorite,
                "sceneCount" to project.sceneCount.coerceIn(0L, 500L),
                "chapterCount" to project.chapterCount.coerceIn(0L, 100L),
                "referencesText" to project.referencesText?.take(20000),
                "conclusionText" to project.conclusionText?.take(10000),
                "creditsText" to project.creditsText?.take(5000),
                "stylePreset" to project.stylePreset?.take(60),
                "colorShadePreset" to project.colorShadePreset?.take(60),
                "selectedVoiceId" to project.selectedVoiceId?.take(128),
                "selectedVoiceName" to project.selectedVoiceName?.take(160),
                "renderedVideoPath" to project.renderedVideoPath?.take(500),
                "colorGradeJson" to project.colorGradeJson?.take(2000),
                "subtitleStyleJson" to project.subtitleStyleJson?.take(2000),
                "musicPreset" to project.musicPreset?.take(100),
                "voiceVolume" to project.voiceVolume?.coerceIn(0.0, 3.0),
                "musicVolume" to project.musicVolume?.coerceIn(0.0, 3.0),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            docRef.set(payload).await()
            Result.success(docId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateProject(projectId: String, fields: Map<String, Any?>): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauth"}/projects/$projectId"
        return try {
            val uid = requireUserId()
            require(projectId.isNotBlank())
            val docRef = db.collection("users").document(uid).collection("projects").document(projectId)
            path = docRef.path
            val mutable = fields.toMutableMap()
            mutable["updatedAt"] = FieldValue.serverTimestamp()
            val cleaned = mutable.filterValues { it != null }
            docRef.update(cleaned).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun duplicateProject(source: StudioProject, scenes: List<ProjectScene>): Result<String> {
        val copy = source.copy(
            id = "",
            title = "${source.title.take(145)} (Copy)",
            status = ProjectStatus.DRAFT.name,
            favorite = false
        )
        val created = createProject(copy)
        if (created.isFailure) return created
        val newId = created.getOrThrow()
        scenes.forEachIndexed { idx, sc ->
            saveScene(
                projectId = newId,
                scene = sc.copy(id = "", projectId = newId, orderIndex = idx.toLong())
            )
        }
        return Result.success(newId)
    }

    suspend fun deleteProject(projectId: String): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauth"}/projects/$projectId"
        return try {
            val uid = requireUserId()
            val projRef = db.collection("users").document(uid).collection("projects").document(projectId)
            path = projRef.path
            val scenesSnap = projRef.collection("scenes").get().await()
            for (doc in scenesSnap.documents) {
                doc.reference.delete().await()
            }
            projRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun saveScene(projectId: String, scene: ProjectScene): Result<String> {
        var path = "users/${auth.currentUser?.uid ?: "unauth"}/projects/$projectId/scenes"
        return try {
            val uid = requireUserId()
            val projRef = db.collection("users").document(uid).collection("projects").document(projectId)
            val isNew = scene.id.isBlank()
            val sceneId = sanitizeId(scene.id.ifBlank { "sc_${UUID.randomUUID().toString().take(12)}" })
            val sceneRef = projRef.collection("scenes").document(sceneId)
            path = sceneRef.path

            if (isNew) {
                val payload = mapOf(
                    "userId" to uid,
                    "projectId" to projectId,
                    "title" to scene.title.trim().ifBlank { "Scene" }.take(160),
                    "chapterTitle" to scene.chapterTitle.take(160),
                    "orderIndex" to scene.orderIndex.coerceIn(0L, 1000L),
                    "narrationText" to scene.narrationText.take(10000),
                    "visualPrompt" to scene.visualPrompt.take(4000),
                    "negativePrompt" to scene.negativePrompt.take(1000),
                    "cameraMotion" to scene.cameraMotion.ifBlank { "SLOW_ZOOM_IN" }.take(40),
                    "transitionType" to scene.transitionType.ifBlank { "CROSSFADE" }.take(40),
                    "durationSec" to scene.durationSec.coerceIn(1L, 120L),
                    "subtitleText" to scene.subtitleText.take(5000),
                    "imagePath" to scene.imagePath?.take(500),
                    "audioPath" to scene.audioPath?.take(500),
                    "mediaType" to scene.mediaType?.takeIf { it in listOf("IMAGE", "VIDEO", "TEXT") },
                    "videoPath" to scene.videoPath?.take(500),
                    "trimStartMs" to scene.trimStartMs?.coerceIn(0L, 7200000L),
                    "trimEndMs" to scene.trimEndMs?.coerceIn(0L, 7200000L),
                    "rotationDeg" to scene.rotationDeg?.coerceIn(0L, 360L),
                    "cropSpec" to scene.cropSpec?.take(80),
                    "scaleFactor" to scene.scaleFactor?.coerceIn(0.1, 5.0),
                    "volume" to scene.volume?.coerceIn(0.0, 3.0),
                    "fadeInMs" to scene.fadeInMs?.coerceIn(0L, 30000L),
                    "fadeOutMs" to scene.fadeOutMs?.coerceIn(0L, 30000L),
                    "colorGradeJson" to scene.colorGradeJson?.take(2000),
                    "textOverlay" to scene.textOverlay?.take(1000),
                    "voiceProfileId" to scene.voiceProfileId?.take(128),
                    "status" to scene.status.ifBlank { "PENDING" },
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                sceneRef.set(payload).await()
            } else {
                val payload = mapOf(
                    "title" to scene.title.trim().ifBlank { "Scene" }.take(160),
                    "chapterTitle" to scene.chapterTitle.take(160),
                    "orderIndex" to scene.orderIndex.coerceIn(0L, 1000L),
                    "narrationText" to scene.narrationText.take(10000),
                    "visualPrompt" to scene.visualPrompt.take(4000),
                    "negativePrompt" to scene.negativePrompt.take(1000),
                    "cameraMotion" to scene.cameraMotion.ifBlank { "SLOW_ZOOM_IN" }.take(40),
                    "transitionType" to scene.transitionType.ifBlank { "CROSSFADE" }.take(40),
                    "durationSec" to scene.durationSec.coerceIn(1L, 120L),
                    "subtitleText" to scene.subtitleText.take(5000),
                    "imagePath" to scene.imagePath?.take(500),
                    "audioPath" to scene.audioPath?.take(500),
                    "mediaType" to scene.mediaType?.takeIf { it in listOf("IMAGE", "VIDEO", "TEXT") },
                    "videoPath" to scene.videoPath?.take(500),
                    "trimStartMs" to scene.trimStartMs?.coerceIn(0L, 7200000L),
                    "trimEndMs" to scene.trimEndMs?.coerceIn(0L, 7200000L),
                    "rotationDeg" to scene.rotationDeg?.coerceIn(0L, 360L),
                    "cropSpec" to scene.cropSpec?.take(80),
                    "scaleFactor" to scene.scaleFactor?.coerceIn(0.1, 5.0),
                    "volume" to scene.volume?.coerceIn(0.0, 3.0),
                    "fadeInMs" to scene.fadeInMs?.coerceIn(0L, 30000L),
                    "fadeOutMs" to scene.fadeOutMs?.coerceIn(0L, 30000L),
                    "colorGradeJson" to scene.colorGradeJson?.take(2000),
                    "textOverlay" to scene.textOverlay?.take(1000),
                    "voiceProfileId" to scene.voiceProfileId?.take(128),
                    "status" to scene.status.ifBlank { "PENDING" },
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                sceneRef.update(payload).await()
            }
            Result.success(sceneId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteScene(projectId: String, sceneId: String): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauth"}/projects/$projectId/scenes/$sceneId"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid).collection("projects")
                .document(projectId).collection("scenes").document(sceneId)
            path = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    fun observeMediaAssets(userId: String): Flow<List<MediaAsset>> = flow {
        val uid = requireUserId()
        check(uid == userId)
        val path = "users/$uid/media_assets"
        emitAll(
            db.collection("users").document(uid).collection("media_assets")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { it.toObjects(MediaAsset::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun addMediaAsset(asset: MediaAsset): Result<String> {
        var path = "users/${auth.currentUser?.uid ?: "unauth"}/media_assets"
        return try {
            val uid = requireUserId()
            val id = sanitizeId(asset.id.ifBlank { "med_${UUID.randomUUID().toString().take(12)}" })
            val ref = db.collection("users").document(uid).collection("media_assets").document(id)
            path = ref.path
            val payload = mapOf(
                "userId" to uid,
                "title" to asset.title.trim().ifBlank { "Asset" }.take(160),
                "assetType" to asset.assetType,
                "localPath" to asset.localPath.take(500),
                "mimeType" to asset.mimeType.take(80),
                "aspectRatio" to asset.aspectRatio.take(20),
                "durationSec" to asset.durationSec.coerceIn(0L, 7200L),
                "sizeBytes" to asset.sizeBytes.coerceIn(0L, 2000000000L),
                "sourceProvider" to asset.sourceProvider.take(100),
                "licenseNote" to asset.licenseNote.take(300),
                "projectId" to asset.projectId?.take(128),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            ref.set(payload).await()
            Result.success(id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun renameMediaAsset(assetId: String, newTitle: String): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauth"}/media_assets/$assetId"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid).collection("media_assets").document(assetId)
            path = ref.path
            ref.update(
                mapOf(
                    "title" to newTitle.trim().ifBlank { "Untitled" }.take(160),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteMediaAsset(assetId: String): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauth"}/media_assets/$assetId"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid).collection("media_assets").document(assetId)
            path = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    fun observeBookmarks(userId: String): Flow<List<IslamicBookmark>> = flow {
        val uid = requireUserId()
        check(uid == userId)
        val path = "users/$uid/bookmarks"
        emitAll(
            db.collection("users").document(uid).collection("bookmarks")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { it.toObjects(IslamicBookmark::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun addBookmark(bookmark: IslamicBookmark): Result<String> {
        var path = "users/${auth.currentUser?.uid ?: "unauth"}/bookmarks"
        return try {
            val uid = requireUserId()
            val id = sanitizeId(bookmark.id.ifBlank { "${bookmark.itemType}_${bookmark.referenceKey}" })
            val ref = db.collection("users").document(uid).collection("bookmarks").document(id)
            path = ref.path
            val payload = mapOf(
                "userId" to uid,
                "itemType" to bookmark.itemType,
                "collectionName" to bookmark.collectionName.take(100),
                "referenceKey" to bookmark.referenceKey.take(100),
                "arabicText" to bookmark.arabicText.take(5000),
                "translationText" to bookmark.translationText.take(5000),
                "sourceName" to bookmark.sourceName.take(200),
                "gradeNote" to bookmark.gradeNote?.take(300),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            ref.set(payload).await()
            Result.success(id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun removeBookmark(bookmarkId: String): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauth"}/bookmarks/$bookmarkId"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid).collection("bookmarks").document(bookmarkId)
            path = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    fun observeSettings(userId: String): Flow<UserSettings> = flow {
        val uid = requireUserId()
        check(uid == userId)
        val path = "users/$uid/settings/preferences"
        emitAll(
            db.collection("users").document(uid).collection("settings").document("preferences")
                .snapshots()
                .map { snap ->
                    snap.toObject(UserSettings::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        ?: UserSettings(userId = uid)
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    suspend fun saveSettings(settings: UserSettings): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauth"}/settings/preferences"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid).collection("settings").document("preferences")
            path = ref.path
            val payload = mapOf(
                "userId" to uid,
                "language" to settings.language.take(20),
                "defaultAspectRatio" to settings.defaultAspectRatio.take(20),
                "defaultResolution" to settings.defaultResolution.take(20),
                "defaultDurationSec" to settings.defaultDurationSec.coerceIn(3L, 3600L),
                "defaultVoice" to settings.defaultVoice.take(80),
                "subtitleFontSize" to settings.subtitleFontSize.coerceIn(10L, 48L),
                "subtitlePosition" to settings.subtitlePosition.take(30),
                "sacredProtection" to settings.sacredProtection,
                "autoSave" to settings.autoSave,
                "offlineWifiOnly" to settings.offlineWifiOnly,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            ref.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    fun observeExports(userId: String): Flow<List<ExportRecord>> = flow {
        val uid = requireUserId()
        check(uid == userId)
        val path = "users/$uid/exports"
        emitAll(
            db.collection("users").document(uid).collection("exports")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { it.toObjects(ExportRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun recordExport(export: ExportRecord): Result<String> {
        var path = "users/${auth.currentUser?.uid ?: "unauth"}/exports"
        return try {
            val uid = requireUserId()
            val id = sanitizeId("exp_${UUID.randomUUID().toString().take(12)}")
            val ref = db.collection("users").document(uid).collection("exports").document(id)
            path = ref.path
            val payload = mapOf(
                "userId" to uid,
                "projectId" to export.projectId.take(128),
                "projectTitle" to export.projectTitle.take(160),
                "format" to export.format.take(20),
                "resolution" to export.resolution.take(20),
                "durationSec" to export.durationSec.coerceIn(0L, 7200L),
                "localPath" to export.localPath.take(500),
                "status" to export.status,
                "createdAt" to FieldValue.serverTimestamp()
            )
            ref.set(payload).await()
            Result.success(id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    fun observeNotes(userId: String): Flow<List<PersonalNote>> = flow {
        val uid = requireUserId()
        check(uid == userId)
        val path = "users/$uid/notes"
        emitAll(
            db.collection("users").document(uid).collection("notes")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { it.toObjects(PersonalNote::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun saveNote(note: PersonalNote): Result<String> {
        var path = "users/${auth.currentUser?.uid ?: "unauth"}/notes"
        return try {
            val uid = requireUserId()
            val isNew = note.id.isBlank()
            val id = sanitizeId(note.id.ifBlank { "note_${UUID.randomUUID().toString().take(12)}" })
            val ref = db.collection("users").document(uid).collection("notes").document(id)
            path = ref.path
            if (isNew) {
                val payload = mapOf(
                    "userId" to uid,
                    "title" to note.title.trim().ifBlank { "Untitled Note" }.take(160),
                    "category" to NoteCategory.safeParse(note.category).name,
                    "referenceKey" to note.referenceKey.take(160),
                    "content" to note.content.trim().ifBlank { "Note" }.take(20000),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                ref.set(payload).await()
            } else {
                val payload = mapOf(
                    "title" to note.title.trim().ifBlank { "Untitled Note" }.take(160),
                    "category" to NoteCategory.safeParse(note.category).name,
                    "referenceKey" to note.referenceKey.take(160),
                    "content" to note.content.trim().ifBlank { "Note" }.take(20000),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                ref.update(payload).await()
            }
            Result.success(id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteNote(noteId: String): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauth"}/notes/$noteId"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid).collection("notes").document(noteId)
            path = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    fun observeResearchHistory(userId: String): Flow<List<SavedResearchEntry>> = flow {
        val uid = requireUserId()
        check(uid == userId)
        val path = "users/$uid/research_history"
        emitAll(
            db.collection("users").document(uid).collection("research_history")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { it.toObjects(SavedResearchEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun saveResearchEntry(entry: SavedResearchEntry): Result<String> {
        var path = "users/${auth.currentUser?.uid ?: "unauth"}/research_history"
        return try {
            val uid = requireUserId()
            val id = sanitizeId(entry.id.ifBlank { "res_${UUID.randomUUID().toString().take(12)}" })
            val ref = db.collection("users").document(uid).collection("research_history").document(id)
            path = ref.path
            val payload = mapOf(
                "userId" to uid,
                "query" to entry.query.trim().ifBlank { "Research Query" }.take(500),
                "entryType" to ResearchEntryType.safeParse(entry.entryType).name,
                "summaryText" to entry.summaryText.trim().ifBlank { "Summary" }.take(25000),
                "sourcesText" to entry.sourcesText.take(10000),
                "createdAt" to FieldValue.serverTimestamp()
            )
            ref.set(payload).await()
            Result.success(id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteResearchEntry(entryId: String): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauth"}/research_history/$entryId"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid).collection("research_history").document(entryId)
            path = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- UNLIMITED VOICE PROFILES ---
    fun observeVoiceProfiles(userId: String): Flow<List<VoiceProfile>> = flow {
        val uid = requireUserId()
        check(uid == userId)
        val path = "users/$uid/voice_profiles"
        emitAll(
            db.collection("users").document(uid).collection("voice_profiles")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { it.toObjects(VoiceProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun saveVoiceProfile(profile: VoiceProfile): Result<String> {
        var path = "users/${auth.currentUser?.uid ?: "unauth"}/voice_profiles"
        return try {
            val uid = requireUserId()
            val isNew = profile.id.isBlank()
            val id = sanitizeId(profile.id.ifBlank { "vp_${UUID.randomUUID().toString().take(12)}" })
            val ref = db.collection("users").document(uid).collection("voice_profiles").document(id)
            path = ref.path
            if (isNew) {
                val payload = mapOf(
                    "userId" to uid,
                    "name" to profile.name.trim().ifBlank { "Custom Voice" }.take(120),
                    "language" to profile.language.ifBlank { "English" }.take(40),
                    "category" to profile.category.ifBlank { "Documentary" }.take(60),
                    "description" to profile.description.take(500),
                    "sampleAudioPath" to profile.sampleAudioPath.take(500),
                    "providerType" to VoiceProviderType.safeParse(profile.providerType).name,
                    "externalVoiceId" to profile.externalVoiceId.take(160),
                    "pitch" to profile.pitch.coerceIn(0.4, 2.5),
                    "speed" to profile.speed.coerceIn(0.4, 2.5),
                    "favorite" to profile.favorite,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                ref.set(payload).await()
            } else {
                val payload = mapOf(
                    "name" to profile.name.trim().ifBlank { "Custom Voice" }.take(120),
                    "language" to profile.language.ifBlank { "English" }.take(40),
                    "category" to profile.category.ifBlank { "Documentary" }.take(60),
                    "description" to profile.description.take(500),
                    "sampleAudioPath" to profile.sampleAudioPath.take(500),
                    "providerType" to VoiceProviderType.safeParse(profile.providerType).name,
                    "externalVoiceId" to profile.externalVoiceId.take(160),
                    "pitch" to profile.pitch.coerceIn(0.4, 2.5),
                    "speed" to profile.speed.coerceIn(0.4, 2.5),
                    "favorite" to profile.favorite,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                ref.update(payload).await()
            }
            Result.success(id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteVoiceProfile(voiceId: String): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauth"}/voice_profiles/$voiceId"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid).collection("voice_profiles").document(voiceId)
            path = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- ISLAMIC STUDIO AI ASSISTANT CONVERSATIONS ---
    fun observeConversations(userId: String): Flow<List<AiChatConversation>> = flow {
        val uid = requireUserId()
        check(uid == userId)
        val path = "users/$uid/ai_conversations"
        emitAll(
            db.collection("users").document(uid).collection("ai_conversations")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { it.toObjects(AiChatConversation::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun createConversation(conversation: AiChatConversation): Result<String> {
        var path = "users/${auth.currentUser?.uid ?: "unauth"}/ai_conversations"
        return try {
            val uid = requireUserId()
            val id = sanitizeId(conversation.id.ifBlank { "conv_${UUID.randomUUID().toString().take(12)}" })
            val ref = db.collection("users").document(uid).collection("ai_conversations").document(id)
            path = ref.path
            val payload = mapOf(
                "userId" to uid,
                "title" to conversation.title.trim().ifBlank { "New Conversation" }.take(160),
                "modelId" to conversation.modelId.ifBlank { "gpt-4o-mini" }.take(80),
                "lastMessagePreview" to conversation.lastMessagePreview.take(400),
                "messageCount" to conversation.messageCount.coerceIn(0L, 10000L),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            ref.set(payload).await()
            Result.success(id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateConversation(convId: String, fields: Map<String, Any?>): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauth"}/ai_conversations/$convId"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid).collection("ai_conversations").document(convId)
            path = ref.path
            val mutable = fields.toMutableMap()
            mutable["updatedAt"] = FieldValue.serverTimestamp()
            ref.update(mutable.filterValues { it != null }).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteConversation(convId: String): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauth"}/ai_conversations/$convId"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid).collection("ai_conversations").document(convId)
            path = ref.path
            val msgs = ref.collection("messages").get().await()
            for (d in msgs.documents) d.reference.delete().await()
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    fun observeChatMessages(userId: String, convId: String): Flow<List<AiChatMessageDoc>> = flow {
        val uid = requireUserId()
        check(uid == userId)
        val path = "users/$uid/ai_conversations/$convId/messages"
        emitAll(
            db.collection("users").document(uid).collection("ai_conversations")
                .document(convId).collection("messages")
                .orderBy("createdAt", Query.Direction.ASCENDING)
                .snapshots()
                .map { it.toObjects(AiChatMessageDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun addChatMessage(convId: String, msg: AiChatMessageDoc): Result<String> {
        var path = "users/${auth.currentUser?.uid ?: "unauth"}/ai_conversations/$convId/messages"
        return try {
            val uid = requireUserId()
            val id = sanitizeId(msg.id.ifBlank { "msg_${UUID.randomUUID().toString().take(12)}" })
            val ref = db.collection("users").document(uid).collection("ai_conversations")
                .document(convId).collection("messages").document(id)
            path = ref.path
            val payload = mapOf(
                "userId" to uid,
                "conversationId" to convId,
                "role" to if (msg.role == "ASSISTANT") "ASSISTANT" else "USER",
                "content" to msg.content.trim().ifBlank { "Message" }.take(40000),
                "citationsText" to msg.citationsText.take(8000),
                "modelUsed" to msg.modelUsed.take(80),
                "attachmentName" to msg.attachmentName?.take(200),
                "createdAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            ref.set(payload).await()
            Result.success(id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    // --- HADITH TRUTH SHIELD RECORDS ---
    fun observeHadithVerifications(userId: String): Flow<List<HadithVerificationRecord>> = flow {
        val uid = requireUserId()
        check(uid == userId)
        val path = "users/$uid/hadith_verifications"
        emitAll(
            db.collection("users").document(uid).collection("hadith_verifications")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { it.toObjects(HadithVerificationRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun saveHadithVerification(record: HadithVerificationRecord): Result<String> {
        var path = "users/${auth.currentUser?.uid ?: "unauth"}/hadith_verifications"
        return try {
            val uid = requireUserId()
            val id = sanitizeId(record.id.ifBlank { "hv_${UUID.randomUUID().toString().take(12)}" })
            val ref = db.collection("users").document(uid).collection("hadith_verifications").document(id)
            path = ref.path
            val safeStatus = if (record.status in listOf("AUTHENTIC", "HASAN", "WEAK_DAIF", "DISPUTED", "UNVERIFIED", "NO_HADITH_CLAIMS")) {
                record.status
            } else "UNVERIFIED"
            val payload = mapOf(
                "userId" to uid,
                "projectId" to record.projectId.take(128),
                "originalPrompt" to record.originalPrompt.take(4000),
                "verifiedClaim" to record.verifiedClaim.take(4000),
                "verificationEvidence" to record.verificationEvidence.take(12000),
                "correctedNarration" to record.correctedNarration.take(12000),
                "finalScript" to record.finalScript.take(80000),
                "status" to safeStatus,
                "createdAt" to FieldValue.serverTimestamp()
            )
            ref.set(payload).await()
            Result.success(id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }
}
