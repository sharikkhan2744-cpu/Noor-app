package com.example.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBox
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.HistoryEdu
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.LibraryBooks
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.PermMedia
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SlowMotionVideo
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.ui.graphics.vector.ImageVector

object StudioRoutes {
    const val HOME = "home"
    const val AI_ASSISTANT = "ai_assistant"
    const val AI_VIDEO = "ai_video"
    const val DOCUMENTARY = "documentary"
    const val SCRIPT_STUDIO = "script_studio"
    const val IMAGE_STUDIO = "image_studio"
    const val IMAGE_TO_VIDEO = "image_to_video"
    const val AVATAR_STUDIO = "avatar_studio"
    const val VOICE_STUDIO = "voice_studio"
    const val AUDIO_STUDIO = "audio_studio"
    const val VIDEO_EDITOR = "video_editor"
    const val SUBTITLES = "subtitles"
    const val QURAN = "quran"
    const val TAFSIR = "tafsir"
    const val HADITH = "hadith"
    const val HISTORY = "history"
    const val ISLAMIC_RESEARCH = "islamic_research"
    const val FACT_CHECKER = "fact_checker"
    const val SEARCH = "search"
    const val PROJECTS = "projects"
    const val MEDIA_LIBRARY = "media_library"
    const val DOWNLOADS = "downloads"
    const val PROVIDERS = "providers"
    const val ACCOUNT_SECURITY = "account_security"
    const val SETTINGS = "settings"
    const val HELP = "help"
}

enum class StudioDestinationGroup(val label: String) {
    CORE("Core"),
    VIDEO_AI("Video & AI Studios"),
    AUDIO_EDITOR("Voice, Audio & Editor"),
    ISLAMIC_ARCHIVE("Quran, Hadith & Research"),
    WORKSPACE("Library & System")
}

data class StudioDestination(
    val route: String,
    val label: String,
    val shortLabel: String,
    val icon: ImageVector,
    val group: StudioDestinationGroup,
    val description: String
)

val ALL_STUDIO_DESTINATIONS: List<StudioDestination> = listOf(
    StudioDestination(StudioRoutes.HOME, "Home Command", "Home", Icons.Default.Home, StudioDestinationGroup.CORE, "Studio hub, recent projects & health"),
    StudioDestination(StudioRoutes.AI_ASSISTANT, "ISLAMIC STUDIO AI", "Studio AI", Icons.Default.SmartToy, StudioDestinationGroup.CORE, "GPT scholarly chat with live Quran & Hadith grounding"),
    StudioDestination(StudioRoutes.AI_VIDEO, "AI Video Studio", "AI Video", Icons.Default.MovieCreation, StudioDestinationGroup.VIDEO_AI, "One-title autonomous cinematic video creator"),
    StudioDestination(StudioRoutes.DOCUMENTARY, "Long Documentary", "Docs", Icons.Default.VideoFile, StudioDestinationGroup.VIDEO_AI, "5–60 min chaptered documentary builder"),
    StudioDestination(StudioRoutes.SCRIPT_STUDIO, "AI Script Studio", "Scripts", Icons.Default.EditNote, StudioDestinationGroup.VIDEO_AI, "Multilingual scriptwriting & transforms"),
    StudioDestination(StudioRoutes.IMAGE_STUDIO, "AI Image Studio", "Images", Icons.Default.Image, StudioDestinationGroup.VIDEO_AI, "Nano Banana generation & photo editing"),
    StudioDestination(StudioRoutes.IMAGE_TO_VIDEO, "Image to Video", "Animate", Icons.Default.SlowMotionVideo, StudioDestinationGroup.VIDEO_AI, "Ken Burns camera motion & MP4 export"),
    StudioDestination(StudioRoutes.AVATAR_STUDIO, "Avatar Studio", "Avatar", Icons.Default.AccountBox, StudioDestinationGroup.VIDEO_AI, "Consent-gated presenter & avatar scenes"),
    StudioDestination(StudioRoutes.VOICE_STUDIO, "Voice Studio", "Voice", Icons.Default.RecordVoiceOver, StudioDestinationGroup.AUDIO_EDITOR, "Urdu, Hindi, Arabic & English synthesis"),
    StudioDestination(StudioRoutes.AUDIO_STUDIO, "Audio Studio", "Audio", Icons.Default.GraphicEq, StudioDestinationGroup.AUDIO_EDITOR, "Ambient beds, trim, fade & WAV mixing"),
    StudioDestination(StudioRoutes.VIDEO_EDITOR, "Video Editor", "Editor", Icons.Default.AutoAwesome, StudioDestinationGroup.AUDIO_EDITOR, "Simple & Advanced timeline editor"),
    StudioDestination(StudioRoutes.SUBTITLES, "Subtitles Studio", "Subtitles", Icons.Default.ClosedCaption, StudioDestinationGroup.AUDIO_EDITOR, "Dictation, translate, SRT & VTT export"),
    StudioDestination(StudioRoutes.QURAN, "Quran Library", "Quran", Icons.Default.MenuBook, StudioDestinationGroup.ISLAMIC_ARCHIVE, "114 Surahs, Juz/Page, transliteration & reciters"),
    StudioDestination(StudioRoutes.TAFSIR, "Quran Tafsir", "Tafsir", Icons.Default.AutoStories, StudioDestinationGroup.ISLAMIC_ARCHIVE, "Ibn Kathir, Tabari, Qurtubi, Jalalayn & Muyassar"),
    StudioDestination(StudioRoutes.HADITH, "Hadith Library", "Hadith", Icons.Default.LibraryBooks, StudioDestinationGroup.ISLAMIC_ARCHIVE, "8 authentic collections, grades & Hindi study"),
    StudioDestination(StudioRoutes.HISTORY, "Islamic History", "History", Icons.Default.HistoryEdu, StudioDestinationGroup.ISLAMIC_ARCHIVE, "Battles, Caliphates, Sahaba & historical maps"),
    StudioDestination(StudioRoutes.ISLAMIC_RESEARCH, "Islamic Research", "Research", Icons.Default.Book, StudioDestinationGroup.ISLAMIC_ARCHIVE, "AI scholarly Q&A & 7-tier citations"),
    StudioDestination(StudioRoutes.FACT_CHECKER, "Fact Checker", "Fact Check", Icons.Default.FactCheck, StudioDestinationGroup.ISLAMIC_ARCHIVE, "Source verification & conflict notes"),
    StudioDestination(StudioRoutes.SEARCH, "Unified Search", "Search", Icons.Default.Search, StudioDestinationGroup.ISLAMIC_ARCHIVE, "Search Quran, Hadith, History, Notes & Projects"),
    StudioDestination(StudioRoutes.PROJECTS, "Personal Library", "Library", Icons.Default.Folder, StudioDestinationGroup.WORKSPACE, "Projects, Notes, Bookmarks & History"),
    StudioDestination(StudioRoutes.MEDIA_LIBRARY, "Media Library", "Media", Icons.Default.PermMedia, StudioDestinationGroup.WORKSPACE, "Images, MP4s, WAVs, scripts & exports"),
    StudioDestination(StudioRoutes.DOWNLOADS, "Offline & Downloads", "Offline", Icons.Default.CloudDownload, StudioDestinationGroup.WORKSPACE, "Offline Quran, Hadith & storage manager"),
    StudioDestination(StudioRoutes.PROVIDERS, "Provider Center", "Providers", Icons.Default.Hub, StudioDestinationGroup.WORKSPACE, "8 provider categories & connection tests"),
    StudioDestination(StudioRoutes.ACCOUNT_SECURITY, "Account Security", "Security", Icons.Default.Security, StudioDestinationGroup.WORKSPACE, "Profile, Phone OTP, Email & Google linking"),
    StudioDestination(StudioRoutes.SETTINGS, "Settings", "Settings", Icons.Default.Settings, StudioDestinationGroup.WORKSPACE, "Theme, Defaults, Sacred Protection & account"),
    StudioDestination(StudioRoutes.HELP, "Help & Guide", "Help", Icons.Default.HelpOutline, StudioDestinationGroup.WORKSPACE, "Workflows, licenses & provider info")
)

fun destinationForRoute(route: String?): StudioDestination =
    ALL_STUDIO_DESTINATIONS.firstOrNull { it.route == route } ?: ALL_STUDIO_DESTINATIONS.first()
