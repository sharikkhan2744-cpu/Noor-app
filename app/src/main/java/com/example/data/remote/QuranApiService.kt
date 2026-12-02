package com.example.data.remote

import com.example.data.model.QuranAyahItem
import com.example.data.model.QuranNavMode
import com.example.data.model.QuranReciter
import com.example.data.model.QuranTranslationEdition
import com.example.data.model.SurahSummary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

/**
 * Integrates AlQuran.cloud API + Islamic Network CDN (Arabic, Transliteration, Translations, Juz/Manzil/Page/Ruku, Ayah/Surah Audio)
 * and spa5k/tafsir_api (MIT open-source Tafsir JSON CDN for Ibn Kathir, Tabari, Qurtubi, Jalalayn, Muyassar, etc.).
 */
class QuranApiService(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()
) {
    private val baseUrl = "https://api.alquran.cloud/v1"
    private val tafsirCdnBase = "https://cdn.jsdelivr.net/gh/spa5k/tafsir_api@main/tafsir"

    val availableTranslations = listOf(
        QuranTranslationEdition("en.sahih", "Sahih International (English)", "English"),
        QuranTranslationEdition("en.asad", "Muhammad Asad (English)", "English"),
        QuranTranslationEdition("en.pickthall", "Marmaduke Pickthall (English)", "English"),
        QuranTranslationEdition("ur.jalandhry", "Fateh Muhammad Jalandhry (Urdu)", "Urdu"),
        QuranTranslationEdition("ur.junagarhi", "Muhammad Junagarhi (Urdu)", "Urdu"),
        QuranTranslationEdition("hi.hindi", "Suhel Farooq Khan (Hindi)", "Hindi"),
        QuranTranslationEdition("hi.farooq", "Muhammad Farooq Khan (Hindi)", "Hindi")
    )

    val availableTafsirs = listOf(
        QuranTranslationEdition("spa5k:en-tafisr-ibn-kathir", "Tafsir Ibn Kathir Abridged (spa5k — English)", "English"),
        QuranTranslationEdition("spa5k:ar-tafsir-ibn-kathir", "Tafsir al-Qur'an al-Azim (Ibn Kathir — Arabic)", "Arabic"),
        QuranTranslationEdition("spa5k:ur-tafseer-ibn-e-kaseer", "Tafsir Ibn Kathir (spa5k — Urdu)", "Urdu"),
        QuranTranslationEdition("spa5k:ar-tafsir-al-tabari", "Tafsir al-Tabari (Jami al-Bayan — Arabic)", "Arabic"),
        QuranTranslationEdition("spa5k:ar-tafseer-al-qurtubi", "Tafsir al-Qurtubi (Al-Jami li-Ahkam — Arabic)", "Arabic"),
        QuranTranslationEdition("spa5k:en-al-jalalayn", "Tafsir al-Jalalayn (spa5k — English)", "English"),
        QuranTranslationEdition("ar.muyassar", "Tafsir al-Muyassar (AlQuran.cloud — Arabic)", "Arabic"),
        QuranTranslationEdition("en.maududi", "Tafhim al-Qur'an Notes (AlQuran.cloud — English)", "English")
    )

    val availableReciters = listOf(
        QuranReciter("ar.alafasy", "Mishary Rashid Alafasy", "Murattal"),
        QuranReciter("ar.abdurrahmaansudais", "Abdurrahman As-Sudais", "Haramain"),
        QuranReciter("ar.husary", "Mahmoud Khalil Al-Husary", "Mujawwad / Classic"),
        QuranReciter("ar.minshawi", "Mohamed Siddiq Al-Minshawi", "Classic")
    )

    fun surahAudioUrl(surahNumber: Int, reciterId: String): String =
        "https://cdn.islamic.network/quran/audio-surah/128/$reciterId/$surahNumber.mp3"

    private fun getJson(url: String): JSONObject {
        val req = Request.Builder().url(url).get().build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IllegalStateException("Quran API HTTP ${resp.code}: ${resp.message}")
            }
            val body = resp.body?.string().orEmpty()
            return JSONObject(body)
        }
    }

    private fun getJsonArrayOrObject(url: String): String {
        val req = Request.Builder().url(url).get().build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IllegalStateException("Tafsir API HTTP ${resp.code}")
            }
            return resp.body?.string().orEmpty()
        }
    }

    suspend fun fetchSpa5kTafsirEditions(): List<QuranTranslationEdition> = withContext(Dispatchers.IO) {
        val raw = getJsonArrayOrObject("$tafsirCdnBase/editions.json").trim()
        val arr = if (raw.startsWith("[")) JSONArray(raw) else JSONArray()
        val list = ArrayList<QuranTranslationEdition>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val slug = obj.optString("slug").trim()
            val name = obj.optString("name").trim()
            val lang = obj.optString("language_name").trim()
            if (slug.isNotBlank() && name.isNotBlank()) {
                list.add(QuranTranslationEdition("spa5k:$slug", "$name (spa5k — $lang)", lang))
            }
        }
        list
    }

    private fun fetchSpa5kTafsirMap(slug: String, surahNumber: Int): Map<Int, String> {
        val raw = getJsonArrayOrObject("$tafsirCdnBase/$slug/$surahNumber.json").trim()
        val obj = JSONObject(raw)
        val ayahsArr = obj.optJSONArray("ayahs") ?: return emptyMap()
        val map = HashMap<Int, String>()
        for (i in 0 until ayahsArr.length()) {
            val item = ayahsArr.optJSONObject(i) ?: continue
            val ayahNum = item.optInt("ayah", 0)
            val txt = item.optString("text").trim()
            if (ayahNum > 0 && txt.isNotBlank()) {
                map[ayahNum] = txt
            }
        }
        return map
    }

    suspend fun fetchSurahList(): List<SurahSummary> = withContext(Dispatchers.IO) {
        val root = getJson("$baseUrl/surah")
        val data = root.getJSONArray("data")
        val list = ArrayList<SurahSummary>(data.length())
        for (i in 0 until data.length()) {
            val obj = data.getJSONObject(i)
            list.add(
                SurahSummary(
                    number = obj.getInt("number"),
                    arabicName = obj.getString("name"),
                    englishName = obj.getString("englishName"),
                    englishNameTranslation = obj.getString("englishNameTranslation"),
                    numberOfAyahs = obj.getInt("numberOfAyahs"),
                    revelationType = obj.getString("revelationType")
                )
            )
        }
        list
    }

    suspend fun fetchSurahFull(
        surahNumber: Int,
        translationEdition: String = "en.sahih",
        tafsirEdition: String = "spa5k:en-tafisr-ibn-kathir",
        reciterId: String = "ar.alafasy"
    ): List<QuranAyahItem> = withContext(Dispatchers.IO) {
        val useSpa5k = tafsirEdition.startsWith("spa5k:")
        val alQuranTafsir = if (useSpa5k) "ar.muyassar" else tafsirEdition
        val url = "$baseUrl/surah/$surahNumber/editions/quran-uthmani,en.transliteration,$translationEdition,$alQuranTafsir,$reciterId"
        val root = getJson(url)
        val editions = root.getJSONArray("data")
        if (editions.length() < 5) throw IllegalStateException("Incomplete Quran editions returned")

        val spa5kMap = if (useSpa5k) {
            val slug = tafsirEdition.removePrefix("spa5k:")
            runCatching { fetchSpa5kTafsirMap(slug, surahNumber) }.getOrDefault(emptyMap())
        } else emptyMap()

        val arabicObj = editions.getJSONObject(0)
        val translitObj = editions.getJSONObject(1)
        val transObj = editions.getJSONObject(2)
        val tafsirObj = editions.getJSONObject(3)
        val audioObj = editions.getJSONObject(4)

        val surahName = arabicObj.optString("englishName", "Surah $surahNumber")
        val arabicAyahs = arabicObj.getJSONArray("ayahs")
        val translitAyahs = translitObj.getJSONArray("ayahs")
        val transAyahs = transObj.getJSONArray("ayahs")
        val tafsirAyahs = tafsirObj.getJSONArray("ayahs")
        val audioAyahs = audioObj.getJSONArray("ayahs")

        val items = ArrayList<QuranAyahItem>(arabicAyahs.length())
        for (i in 0 until arabicAyahs.length()) {
            val a = arabicAyahs.getJSONObject(i)
            val tr = translitAyahs.optJSONObject(i)
            val t = transAyahs.optJSONObject(i)
            val tf = tafsirAyahs.optJSONObject(i)
            val au = audioAyahs.optJSONObject(i)
            val numInSurah = a.getInt("numberInSurah")
            val tafsirText = if (useSpa5k && spa5kMap.containsKey(numInSurah)) {
                spa5kMap[numInSurah].orEmpty()
            } else {
                tf?.optString("text").orEmpty()
            }
            items.add(
                QuranAyahItem(
                    globalNumber = a.getInt("number"),
                    numberInSurah = numInSurah,
                    surahNumber = surahNumber,
                    surahName = surahName,
                    arabicText = a.getString("text"),
                    transliterationText = tr?.optString("text").orEmpty(),
                    translationText = t?.optString("text").orEmpty(),
                    translationEdition = translationEdition,
                    tafsirText = tafsirText,
                    tafsirEdition = tafsirEdition,
                    audioUrl = au?.optString("audio").orEmpty(),
                    juz = a.optInt("juz", 0),
                    manzil = a.optInt("manzil", 0),
                    page = a.optInt("page", 0),
                    ruku = a.optInt("ruku", 0)
                )
            )
        }
        items
    }

    suspend fun fetchDivisionAyahs(
        mode: QuranNavMode,
        divisionNumber: Int,
        translationEdition: String = "en.sahih",
        tafsirEdition: String = "ar.muyassar",
        reciterId: String = "ar.alafasy"
    ): List<QuranAyahItem> = withContext(Dispatchers.IO) {
        val segment = when (mode) {
            QuranNavMode.JUZ -> "juz"
            QuranNavMode.MANZIL -> "manzil"
            QuranNavMode.PAGE -> "page"
            QuranNavMode.RUKU -> "ruku"
            QuranNavMode.SURAH -> return@withContext fetchSurahFull(divisionNumber, translationEdition, tafsirEdition, reciterId)
        }
        val num = divisionNumber.coerceIn(1, mode.maxCount)
        coroutineScope {
            val arabicDef = async { getJson("$baseUrl/$segment/$num/quran-uthmani") }
            val translitDef = async { runCatching { getJson("$baseUrl/$segment/$num/en.transliteration") }.getOrNull() }
            val transDef = async { getJson("$baseUrl/$segment/$num/$translationEdition") }
            val audioDef = async { runCatching { getJson("$baseUrl/$segment/$num/$reciterId") }.getOrNull() }

            val arabicAyahs = arabicDef.await().getJSONObject("data").getJSONArray("ayahs")
            val translitAyahs = translitDef.await()?.optJSONObject("data")?.optJSONArray("ayahs")
            val transAyahs = transDef.await().getJSONObject("data").getJSONArray("ayahs")
            val audioAyahs = audioDef.await()?.optJSONObject("data")?.optJSONArray("ayahs")

            val items = ArrayList<QuranAyahItem>(arabicAyahs.length())
            for (i in 0 until arabicAyahs.length()) {
                val a = arabicAyahs.getJSONObject(i)
                val tr = translitAyahs?.optJSONObject(i)
                val t = transAyahs.optJSONObject(i)
                val au = audioAyahs?.optJSONObject(i)
                val surahObj = a.optJSONObject("surah")
                val sNum = surahObj?.optInt("number", 0) ?: 0
                val sName = surahObj?.optString("englishName", "Surah $sNum") ?: "Surah $sNum"
                items.add(
                    QuranAyahItem(
                        globalNumber = a.getInt("number"),
                        numberInSurah = a.getInt("numberInSurah"),
                        surahNumber = sNum,
                        surahName = sName,
                        arabicText = a.getString("text"),
                        transliterationText = tr?.optString("text").orEmpty(),
                        translationText = t?.optString("text").orEmpty(),
                        translationEdition = translationEdition,
                        tafsirText = "",
                        tafsirEdition = tafsirEdition,
                        audioUrl = au?.optString("audio").orEmpty(),
                        juz = a.optInt("juz", 0),
                        manzil = a.optInt("manzil", 0),
                        page = a.optInt("page", 0),
                        ruku = a.optInt("ruku", 0)
                    )
                )
            }
            items
        }
    }

    suspend fun searchQuran(query: String, edition: String = "en.sahih"): List<QuranAyahItem> =
        withContext(Dispatchers.IO) {
            val encoded = URLEncoder.encode(query.trim(), "UTF-8").replace("+", "%20")
            val root = getJson("$baseUrl/search/$encoded/all/$edition")
            val data = root.optJSONObject("data") ?: return@withContext emptyList()
            val matches = data.optJSONArray("matches") ?: return@withContext emptyList()
            val list = ArrayList<QuranAyahItem>()
            val limit = minOf(matches.length(), 40)
            for (i in 0 until limit) {
                val m = matches.getJSONObject(i)
                val surah = m.optJSONObject("surah")
                list.add(
                    QuranAyahItem(
                        globalNumber = m.optInt("number", 0),
                        numberInSurah = m.optInt("numberInSurah", 0),
                        surahNumber = surah?.optInt("number", 0) ?: 0,
                        surahName = surah?.optString("englishName").orEmpty(),
                        arabicText = "",
                        translationText = m.optString("text"),
                        translationEdition = edition,
                        tafsirText = "",
                        tafsirEdition = "",
                        audioUrl = ""
                    )
                )
            }
            list
        }

    suspend fun pingHealth(): Boolean = withContext(Dispatchers.IO) {
        val req = Request.Builder().url("$baseUrl/surah/1").get().build()
        client.newCall(req).execute().use { it.isSuccessful }
    }

    suspend fun downloadAudio(url: String, destFile: File): Boolean = withContext(Dispatchers.IO) {
        if (url.isBlank()) return@withContext false
        val req = Request.Builder().url(url).get().build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@withContext false
            resp.body?.byteStream()?.use { input ->
                destFile.outputStream().use { out ->
                    input.copyTo(out)
                }
            }
            true
        }
    }
}
