package com.example.data.model

enum class QuranNavMode(val label: String, val maxCount: Int) {
    SURAH("Surah", 114),
    JUZ("Juz", 30),
    MANZIL("Manzil", 7),
    RUKU("Ruku", 556),
    PAGE("Page", 604)
}

data class SurahSummary(
    val number: Int,
    val arabicName: String,
    val englishName: String,
    val englishNameTranslation: String,
    val numberOfAyahs: Int,
    val revelationType: String,
    val isDownloadedOffline: Boolean = false
)

data class QuranAyahItem(
    val globalNumber: Int,
    val numberInSurah: Int,
    val surahNumber: Int,
    val surahName: String,
    val arabicText: String,
    val transliterationText: String = "",
    val translationText: String,
    val translationEdition: String,
    val tafsirText: String,
    val tafsirEdition: String,
    val audioUrl: String,
    val juz: Int = 0,
    val manzil: Int = 0,
    val page: Int = 0,
    val ruku: Int = 0
)

data class QuranTranslationEdition(
    val id: String,
    val label: String,
    val language: String
)

data class QuranReciter(
    val id: String,
    val name: String,
    val style: String
)

data class HadithCollectionInfo(
    val id: String,
    val title: String,
    val arabicTitle: String,
    val compiler: String,
    val englishEditionKey: String,
    val urduEditionKey: String,
    val arabicEditionKey: String,
    val isDownloadedOffline: Boolean = false
)

data class HadithSection(
    val sectionNumber: String,
    val title: String
)

data class HadithItem(
    val collectionId: String,
    val collectionTitle: String,
    val hadithNumber: String,
    val chapterTitle: String,
    val arabicText: String,
    val englishText: String,
    val urduText: String,
    val gradeText: String,
    val referenceText: String,
    val hindiStudyText: String = "",
    val hindiStudyNote: String = ""
)

data class HistoricalTimelineTopic(
    val id: String,
    val title: String,
    val eraLabel: String,
    val hijriOrYear: String,
    val category: String,
    val summary: String,
    val mapQuery: String,
    val wikiTopic: String
)

data class HistoricalDossier(
    val topic: String,
    val dateAndEra: String,
    val participants: List<String>,
    val causesAndContext: String,
    val politicalBackground: String,
    val primarySources: List<String>,
    val confirmedHistoricalFacts: List<String>,
    val differentInterpretations: List<String>,
    val disputedOrUncertainPoints: List<String>
)

data class IslamicAiMessage(
    val id: String,
    val isUser: Boolean,
    val text: String,
    val timestampMs: Long = System.currentTimeMillis()
)
