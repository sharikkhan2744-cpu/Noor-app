package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class ProjectType {
    AI_VIDEO, DOCUMENTARY, SCRIPT, AVATAR, TIMELINE;

    companion object {
        fun safeParse(raw: String?): ProjectType =
            entries.firstOrNull { it.name == raw } ?: AI_VIDEO
    }
}

enum class ProjectStatus {
    DRAFT, GENERATING, READY, EXPORTED;

    companion object {
        fun safeParse(raw: String?): ProjectStatus =
            entries.firstOrNull { it.name == raw } ?: DRAFT
    }
}

enum class SceneStatus {
    PENDING, READY, FAILED;

    companion object {
        fun safeParse(raw: String?): SceneStatus =
            entries.firstOrNull { it.name == raw } ?: PENDING
    }
}

enum class MediaAssetType {
    IMAGE, VIDEO, AUDIO, SUBTITLE, SCRIPT;

    companion object {
        fun safeParse(raw: String?): MediaAssetType =
            entries.firstOrNull { it.name == raw } ?: IMAGE
    }
}

enum class BookmarkItemType {
    QURAN_AYAH, HADITH;

    companion object {
        fun safeParse(raw: String?): BookmarkItemType =
            entries.firstOrNull { it.name == raw } ?: QURAN_AYAH
    }
}

@Keep
@IgnoreExtraProperties
data class StudioProject(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val projectType: String = ProjectType.AI_VIDEO.name,
    val aspectRatio: String = "16:9",
    val resolution: String = "1080p",
    val targetDurationSec: Long = 60L,
    val fps: Long = 30L,
    val sacredProtection: Boolean = false,
    val islamicMode: Boolean = false,
    val status: String = ProjectStatus.DRAFT.name,
    val scriptText: String = "",
    val language: String = "English",
    val favorite: Boolean = false,
    val sceneCount: Long = 0L,
    val chapterCount: Long = 0L,
    val referencesText: String? = null,
    val conclusionText: String? = null,
    val creditsText: String? = null,
    val stylePreset: String? = null,
    val colorShadePreset: String? = null,
    val selectedVoiceId: String? = null,
    val selectedVoiceName: String? = null,
    val renderedVideoPath: String? = null,
    val colorGradeJson: String? = null,
    val subtitleStyleJson: String? = null,
    val musicPreset: String? = null,
    val voiceVolume: Double? = null,
    val musicVolume: Double? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ProjectScene(
    @DocumentId val id: String = "",
    val userId: String = "",
    val projectId: String = "",
    val title: String = "",
    val chapterTitle: String = "",
    val orderIndex: Long = 0L,
    val narrationText: String = "",
    val visualPrompt: String = "",
    val negativePrompt: String = "",
    val cameraMotion: String = "SLOW_ZOOM_IN",
    val transitionType: String = "CROSSFADE",
    val durationSec: Long = 6L,
    val subtitleText: String = "",
    val imagePath: String? = null,
    val audioPath: String? = null,
    val mediaType: String? = null,
    val videoPath: String? = null,
    val trimStartMs: Long? = null,
    val trimEndMs: Long? = null,
    val rotationDeg: Long? = null,
    val cropSpec: String? = null,
    val scaleFactor: Double? = null,
    val volume: Double? = null,
    val fadeInMs: Long? = null,
    val fadeOutMs: Long? = null,
    val colorGradeJson: String? = null,
    val textOverlay: String? = null,
    val voiceProfileId: String? = null,
    val status: String = SceneStatus.PENDING.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class MediaAsset(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val assetType: String = MediaAssetType.IMAGE.name,
    val localPath: String = "",
    val mimeType: String = "image/png",
    val aspectRatio: String = "16:9",
    val durationSec: Long = 0L,
    val sizeBytes: Long = 0L,
    val sourceProvider: String = "Firebase AI",
    val licenseNote: String = "User-generated content",
    val projectId: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class IslamicBookmark(
    @DocumentId val id: String = "",
    val userId: String = "",
    val itemType: String = BookmarkItemType.QURAN_AYAH.name,
    val collectionName: String = "",
    val referenceKey: String = "",
    val arabicText: String = "",
    val translationText: String = "",
    val sourceName: String = "",
    val gradeNote: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class UserSettings(
    @DocumentId val id: String = "preferences",
    val userId: String = "",
    val language: String = "English",
    val defaultAspectRatio: String = "16:9",
    val defaultResolution: String = "1080p",
    val defaultDurationSec: Long = 8L,
    val defaultVoice: String = "en-US-standard",
    val subtitleFontSize: Long = 18L,
    val subtitlePosition: String = "BOTTOM",
    val sacredProtection: Boolean = false,
    val autoSave: Boolean = true,
    val offlineWifiOnly: Boolean = false,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ExportRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val projectId: String = "",
    val projectTitle: String = "",
    val format: String = "MP4",
    val resolution: String = "1080p",
    val durationSec: Long = 0L,
    val localPath: String = "",
    val status: String = "COMPLETED",
    @ServerTimestamp val createdAt: Timestamp? = null
)

enum class NoteCategory {
    QURAN, TAFSIR, HADITH, HISTORY, RESEARCH, GENERAL;

    companion object {
        fun safeParse(raw: String?): NoteCategory =
            entries.firstOrNull { it.name == raw } ?: GENERAL
    }
}

enum class ResearchEntryType {
    ISLAMIC_RESEARCH, HISTORICAL_DOSSIER, FACT_CHECK;

    companion object {
        fun safeParse(raw: String?): ResearchEntryType =
            entries.firstOrNull { it.name == raw } ?: ISLAMIC_RESEARCH
    }
}

@Keep
@IgnoreExtraProperties
data class PersonalNote(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val category: String = NoteCategory.GENERAL.name,
    val referenceKey: String = "",
    val content: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SavedResearchEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val query: String = "",
    val entryType: String = ResearchEntryType.ISLAMIC_RESEARCH.name,
    val summaryText: String = "",
    val sourcesText: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

enum class VoiceProviderType {
    ON_DEVICE_TTS, USER_UPLOAD, ELEVENLABS, OPENAI_TTS;

    companion object {
        fun safeParse(raw: String?): VoiceProviderType =
            entries.firstOrNull { it.name == raw } ?: ON_DEVICE_TTS
    }
}

@Keep
@IgnoreExtraProperties
data class VoiceProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val language: String = "English",
    val category: String = "Documentary",
    val description: String = "",
    val sampleAudioPath: String = "",
    val providerType: String = VoiceProviderType.ON_DEVICE_TTS.name,
    val externalVoiceId: String = "",
    val pitch: Double = 1.0,
    val speed: Double = 1.0,
    val favorite: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AiChatConversation(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "New Conversation",
    val modelId: String = "gpt-4o-mini",
    val lastMessagePreview: String = "",
    val messageCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AiChatMessageDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val conversationId: String = "",
    val role: String = "USER",
    val content: String = "",
    val citationsText: String = "",
    val modelUsed: String = "",
    val attachmentName: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class HadithVerificationRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val projectId: String = "",
    val originalPrompt: String = "",
    val verifiedClaim: String = "",
    val verificationEvidence: String = "",
    val correctedNarration: String = "",
    val finalScript: String = "",
    val status: String = "VERIFIED",
    @ServerTimestamp val createdAt: Timestamp? = null
)

