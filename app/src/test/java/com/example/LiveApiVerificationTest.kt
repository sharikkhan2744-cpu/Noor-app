package com.example

import com.example.data.model.QuranNavMode
import com.example.data.remote.HadithApiService
import com.example.data.remote.HistoricalArchiveService
import com.example.data.remote.QuranApiService
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Live network integration verification tests against public Islamic & historical APIs.
 * Uses Robolectric runner so org.json.* uses the real Android JSON implementation.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LiveApiVerificationTest {

    @Test
    fun quranApi_returnsAll114SurahsArabicUrduTafsirAndAudio() = runTest {
        val quranApi = QuranApiService()
        val surahs = quranApi.fetchSurahList()
        assertEquals(114, surahs.size)
        assertEquals("Al-Faatiha", surahs.first().englishName)

        val fatihaUrduAndIbnKathir = quranApi.fetchSurahFull(
            surahNumber = 1,
            translationEdition = "ur.jalandhry",
            tafsirEdition = "spa5k:en-tafisr-ibn-kathir",
            reciterId = "ar.alafasy"
        )
        assertEquals(7, fatihaUrduAndIbnKathir.size)
        fatihaUrduAndIbnKathir.forEach { ayah ->
            assertTrue("Arabic text must not be blank", ayah.arabicText.isNotBlank())
            assertTrue("Urdu translation must not be blank", ayah.translationText.isNotBlank())
            assertTrue("Transliteration must not be blank", ayah.transliterationText.isNotBlank())
            assertTrue("Structural metadata must be populated", ayah.juz > 0 && ayah.page > 0 && ayah.ruku > 0 && ayah.manzil > 0)
            assertTrue("Audio URL must not be blank", ayah.audioUrl.startsWith("https://"))
        }
        assertTrue(
            "Ibn Kathir tafsir must merge onto Surah Al-Faatiha",
            fatihaUrduAndIbnKathir.any { it.tafsirText.isNotBlank() }
        )
    }

    @Test
    fun quranApi_supportsHindiTranslationAndSurahAudioUrl() = runTest {
        val quranApi = QuranApiService()
        val fatihaHindi = quranApi.fetchSurahFull(
            surahNumber = 1,
            translationEdition = "hi.hindi",
            tafsirEdition = "ar.muyassar",
            reciterId = "ar.alafasy"
        )
        assertEquals(7, fatihaHindi.size)
        assertTrue(fatihaHindi.all { it.translationText.isNotBlank() })
        val fullUrl = quranApi.surahAudioUrl(1, "ar.alafasy")
        assertTrue(fullUrl.endsWith("/1.mp3"))
    }

    @Test
    fun quranApi_supportsJuzNavigationAndClassicalTafsirs() = runTest {
        val quranApi = QuranApiService()
        val tafsirIds = quranApi.availableTafsirs.map { it.id }.toSet()
        assertTrue("spa5k:ar-tafsir-al-tabari" in tafsirIds)
        assertTrue("spa5k:ar-tafseer-al-qurtubi" in tafsirIds)
        assertTrue("spa5k:en-al-jalalayn" in tafsirIds)

        val juz1 = quranApi.fetchDivisionAyahs(
            mode = QuranNavMode.JUZ,
            divisionNumber = 1,
            translationEdition = "en.asad",
            reciterId = "ar.alafasy"
        )
        assertTrue("Juz 1 should return ayahs", juz1.size > 100)
        assertEquals(1, juz1.first().surahNumber)

        val fatihaJalalayn = quranApi.fetchSurahFull(
            surahNumber = 1,
            translationEdition = "en.asad",
            tafsirEdition = "spa5k:en-al-jalalayn",
            reciterId = "ar.alafasy"
        )
        assertTrue("Tafsir al-Jalalayn must return text for Surah 1", fatihaJalalayn.any { it.tafsirText.isNotBlank() })

        val fatihaTabari = quranApi.fetchSurahFull(
            surahNumber = 1,
            translationEdition = "en.asad",
            tafsirEdition = "spa5k:ar-tafsir-al-tabari",
            reciterId = "ar.alafasy"
        )
        assertTrue("Tafsir al-Tabari must return Arabic text for Surah 1", fatihaTabari.any { it.tafsirText.isNotBlank() })
    }

    @Test
    fun hadithApi_returnsVerifiedSectionsHadithsAndGrades() = runTest {
        val hadithApi = HadithApiService()
        assertEquals(6, hadithApi.sixMajorCollections.size)
        assertEquals(9, hadithApi.allCollections.size)
        assertTrue(hadithApi.allCollections.any { it.id == "musnad_ahmad" })
        val bukhari = hadithApi.sixMajorCollections.first { it.id == "bukhari" }
        val sections = hadithApi.fetchSections(bukhari)
        assertTrue("Bukhari should have multiple chapters", sections.isNotEmpty())

        val section1 = hadithApi.fetchSectionHadiths(bukhari, "1")
        assertTrue("Section 1 should contain Hadiths", section1.isNotEmpty())
        val first = section1.first()
        assertTrue(first.englishText.isNotBlank())
        assertTrue(first.arabicText.isNotBlank())
        assertTrue(first.gradeText.isNotBlank())

        val nawawi = hadithApi.allCollections.first { it.id == "nawawi" }
        val nawawiSection = hadithApi.fetchSectionHadiths(nawawi, "1")
        assertTrue("Nawawi collection must return authentic Hadiths", nawawiSection.isNotEmpty())
        assertTrue(nawawiSection.first().englishText.isNotBlank())
    }

    @Test
    fun historicalArchive_returnsWikipediaSummaryAndWikimediaMaps() = runTest {
        val archive = HistoricalArchiveService()
        val summary = archive.fetchEncyclopediaSummary("Cordoba, Spain")
        assertNotNull("Wikipedia summary should resolve", summary)
        assertTrue(summary!!.extract.isNotBlank())

        val maps = archive.searchHistoricalMaps("Cordoba", limit = 3)
        assertFalse("Wikimedia historical maps search should return results", maps.isEmpty())
        assertTrue(maps.first().imageUrl.startsWith("https://"))
        assertTrue(maps.first().licenseName.isNotBlank())
    }
}
