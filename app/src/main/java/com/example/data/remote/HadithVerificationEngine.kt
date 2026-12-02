package com.example.data.remote

import com.example.data.local.NoorRoomDatabase
import com.example.data.model.HadithItem
import com.example.data.model.HadithVerificationRecord

data class HadithShieldResult(
    val status: String, // AUTHENTIC, HASAN, WEAK_DAIF, DISPUTED, UNVERIFIED, NO_HADITH_CLAIMS
    val verifiedClaim: String,
    val verificationEvidence: String,
    val correctedNarration: String,
    val narrationGuidanceForAi: String,
    val matchedHadiths: List<HadithItem>
) {
    fun toRecord(userId: String, projectId: String, originalPrompt: String, finalScript: String): HadithVerificationRecord =
        HadithVerificationRecord(
            userId = userId,
            projectId = projectId,
            originalPrompt = originalPrompt,
            verifiedClaim = verifiedClaim,
            verificationEvidence = verificationEvidence,
            correctedNarration = correctedNarration,
            finalScript = finalScript,
            status = status
        )
}

data class LiveIslamicGrounding(
    val hadithHits: List<HadithItem>,
    val quranCitations: List<String>,
    val formattedContextForAi: String,
    val citationBadges: List<String>
)

/**
 * Automatic Background Hadith Truth Shield & Live Research Grounding Engine.
 * IMPORTANT: Never throws or blocks video creation even for weak, disputed, or unverified claims.
 */
class HadithVerificationEngine(
    private val hadithApi: HadithApiService,
    private val quranApi: QuranApiService = QuranApiService(),
    private val roomDb: NoorRoomDatabase? = null
) {

    suspend fun verifyPromptAndBuildShield(promptText: String): HadithShieldResult {
        val cleanPrompt = promptText.trim()
        val explicitRefs = HadithApiService.extractAllHadithLookups(cleanPrompt)
        val hasClaimCue = HADITH_CLAIM_MARKERS.any { cleanPrompt.contains(it, ignoreCase = true) }

        if (explicitRefs.isEmpty() && !hasClaimCue) {
            return HadithShieldResult(
                status = "NO_HADITH_CLAIMS",
                verifiedClaim = "No explicit Hadith number or claim cited in title.",
                verificationEvidence = "Topic scanned automatically; general historical/educational framing applies.",
                correctedNarration = "Use verified Quranic/historical framing; never fabricate Hadith numbers.",
                narrationGuidanceForAi = "Do not invent Hadith numbers; keep historical chronicle statements distinguished from Sahih Hadith.",
                matchedHadiths = emptyList()
            )
        }

        val fetched = mutableListOf<HadithItem>()
        for ((bookId, num) in explicitRefs.take(4)) {
            val hit = runCatching { hadithApi.fetchHadithByNumber(bookId, num) }.getOrNull()
            if (hit != null) fetched += hit
        }

        // Also check offline cached Hadiths if keyword matches
        val localDb = roomDb
        if (fetched.isEmpty() && localDb != null) {
            val words = cleanPrompt.split(Regex("\\s+")).filter { it.length >= 4 }.take(3)
            for (w in words) {
                val local = runCatching { localDb.hadithOfflineDao().searchOfflineHadiths(w) }.getOrDefault(emptyList())
                local.take(2).forEach {
                    fetched += HadithItem(
                        collectionId = it.collectionId,
                        collectionTitle = it.collectionTitle,
                        hadithNumber = it.hadithNumber,
                        chapterTitle = it.chapterTitle,
                        arabicText = it.arabicText,
                        englishText = it.englishText,
                        urduText = it.urduText,
                        gradeText = it.gradeText,
                        referenceText = it.referenceText
                    )
                }
            }
        }

        if (fetched.isNotEmpty()) {
            val hasWeak = fetched.any {
                it.gradeText.contains("daif", ignoreCase = true) ||
                    it.gradeText.contains("weak", ignoreCase = true) ||
                    it.gradeText.contains("mawdu", ignoreCase = true)
            }
            val hasHasan = fetched.any { it.gradeText.contains("hasan", ignoreCase = true) }
            val status = when {
                hasWeak -> "WEAK_DAIF"
                hasHasan -> "HASAN"
                else -> "AUTHENTIC"
            }
            val evidence = fetched.joinToString("\n\n") { h ->
                "[${h.referenceText}] Grade: ${h.gradeText}\n${h.englishText.take(420)}"
            }
            val guidance = buildString {
                appendLine("HADITH TRUTH SHIELD VERIFIED SOURCES:")
                fetched.forEach { h ->
                    appendLine("- Exact Source: ${h.referenceText} | Scholarly Grade: ${h.gradeText}")
                    appendLine("  Verified Wording: ${h.englishText.take(360)}")
                }
                if (hasWeak) {
                    appendLine("NOTE: At least one narration carries a weak/disputed grade; state this transparently and responsibly inside the narration instead of presenting it as Sahih.")
                } else {
                    appendLine("Keep all narrated details strictly aligned with the verified text above without exaggeration.")
                }
            }
            return HadithShieldResult(
                status = status,
                verifiedClaim = fetched.joinToString("; ") { it.referenceText },
                verificationEvidence = evidence,
                correctedNarration = if (hasWeak) {
                    "Clarify grading transparently (includes weak/Da'if scholarly note); adhere strictly to source wording."
                } else {
                    "Verified against primary edition metadata (${fetched.first().referenceText})."
                },
                narrationGuidanceForAi = guidance,
                matchedHadiths = fetched
            )
        }

        // Fallback if a claim was phrased without a resolvable citation — NEVER block video creation
        return HadithShieldResult(
            status = if (explicitRefs.isNotEmpty()) "DISPUTED" else "UNVERIFIED",
            verifiedClaim = cleanPrompt.take(240),
            verificationEvidence = if (explicitRefs.isNotEmpty()) {
                "Requested reference(s) ${explicitRefs.joinToString { "${it.first} #${it.second}" }} could not be confirmed in live edition index."
            } else {
                "Hadith-related phrase detected without exact book/number citation."
            },
            correctedNarration = "Frame narration transparently as an unverified/historical report unless a primary Sahih source confirms it; do not fabricate numbers.",
            narrationGuidanceForAi = "HADITH TRUTH SHIELD NOTICE: Do NOT attribute unverified popular stories to Sahih Bukhari/Muslim or invent Hadith numbers. Present any unconfirmed traditions transparently with scholarly caution.",
            matchedHadiths = emptyList()
        )
    }

    /**
     * Queries live Quran & Hadith APIs before answering in GPT AI Assistant so citations (e.g. Bukhari #2812, Surah 2:255) are grounded in fetched text.
     */
    suspend fun gatherLiveIslamicGrounding(query: String): LiveIslamicGrounding {
        val hadithHits = mutableListOf<HadithItem>()
        val quranCitations = mutableListOf<String>()
        val badges = mutableListOf<String>()

        val hadithRefs = HadithApiService.extractAllHadithLookups(query)
        for ((bookId, num) in hadithRefs.take(3)) {
            runCatching { hadithApi.fetchHadithByNumber(bookId, num) }.getOrNull()?.let { item ->
                hadithHits += item
                badges += item.referenceText
            }
        }

        // Detect Surah:Ayah citations like 2:255 or 18:10
        val ayahRegex = Regex("\\b(\\d{1,3}):(\\d{1,3})\\b")
        for (match in ayahRegex.findAll(query).take(3)) {
            val surah = match.groupValues[1].toIntOrNull() ?: continue
            val ayah = match.groupValues[2].toIntOrNull() ?: continue
            if (surah in 1..114 && ayah in 1..286) {
                runCatching { quranApi.fetchSurahFull(surah, "en.sahih", "en.ibnkathir", "ar.alafasy") }
                    .getOrNull()
                    ?.firstOrNull { it.numberInSurah == ayah }
                    ?.let { a ->
                        val ref = "Quran ${a.surahNumber}:${a.numberInSurah}"
                        badges += ref
                        quranCitations += "$ref (${a.surahName})\nArabic: ${a.arabicText}\nTranslation: ${a.translationText}"
                    }
            }
        }

        // Check offline cached Hadiths if keyword search helps
        val localDb2 = roomDb
        if (hadithHits.isEmpty() && localDb2 != null) {
            val expanded = HadithApiService.expandSearchTermsWithHindiAssist(query)
            for (term in expanded.take(2)) {
                if (term.length < 3) continue
                val local = runCatching { localDb2.hadithOfflineDao().searchOfflineHadiths(term) }.getOrDefault(emptyList())
                local.take(2).forEach { h ->
                    hadithHits += HadithItem(
                        h.collectionId, h.collectionTitle, h.hadithNumber, h.chapterTitle,
                        h.arabicText, h.englishText, h.urduText, h.gradeText, h.referenceText
                    )
                    badges += "${h.referenceText} (Offline)"
                }
            }
        }

        val ctx = buildString {
            if (quranCitations.isNotEmpty()) {
                appendLine("=== VERIFIED QURAN VERSES FROM ALQURAN.CLOUD ===")
                quranCitations.forEach { appendLine(it).appendLine() }
            }
            if (hadithHits.isNotEmpty()) {
                appendLine("=== VERIFIED HADITH TEXTS & GRADES FROM HADITH ARCHIVE ===")
                hadithHits.forEach { h ->
                    appendLine("Reference: ${h.referenceText}")
                    appendLine("Scholarly Grade: ${h.gradeText}")
                    if (h.arabicText.isNotBlank()) appendLine("Arabic: ${h.arabicText}")
                    if (h.englishText.isNotBlank()) appendLine("English: ${h.englishText}")
                    if (h.urduText.isNotBlank()) appendLine("Urdu: ${h.urduText}")
                    appendLine()
                }
            }
        }.trim()

        return LiveIslamicGrounding(
            hadithHits = hadithHits,
            quranCitations = quranCitations,
            formattedContextForAi = ctx,
            citationBadges = badges.distinct()
        )
    }

    companion object {
        private val HADITH_CLAIM_MARKERS = listOf(
            "hadith", "hadees", "bukhari", "muslim", "tirmidhi", "dawud", "nasai", "majah", "musnad",
            "sahih", "daif", "weak hadith", "prophet said", "rasulullah", "حدیث", "روایت", "हदीस"
        )
    }
}
