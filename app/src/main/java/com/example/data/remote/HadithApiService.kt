package com.example.data.remote

import com.example.data.model.HadithCollectionInfo
import com.example.data.model.HadithItem
import com.example.data.model.HadithSection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class HadithApiService(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .build()
) {
    private val cdnBase = "https://cdn.jsdelivr.net/gh/fawazahmed0/hadith-api@1"

    val sixMajorCollections = listOf(
        HadithCollectionInfo(
            id = "bukhari",
            title = "Sahih al-Bukhari",
            arabicTitle = "صحيح البخاري",
            compiler = "Imam Muhammad ibn Ismail al-Bukhari",
            englishEditionKey = "eng-bukhari",
            urduEditionKey = "urd-bukhari",
            arabicEditionKey = "ara-bukhari"
        ),
        HadithCollectionInfo(
            id = "muslim",
            title = "Sahih Muslim",
            arabicTitle = "صحيح مسلم",
            compiler = "Imam Muslim ibn al-Hajjaj",
            englishEditionKey = "eng-muslim",
            urduEditionKey = "urd-muslim",
            arabicEditionKey = "ara-muslim"
        ),
        HadithCollectionInfo(
            id = "abudawud",
            title = "Sunan Abu Dawud",
            arabicTitle = "سنن أبي داود",
            compiler = "Imam Abu Dawud al-Sijistani",
            englishEditionKey = "eng-abudawud",
            urduEditionKey = "urd-abudawud",
            arabicEditionKey = "ara-abudawud"
        ),
        HadithCollectionInfo(
            id = "tirmidhi",
            title = "Jami at-Tirmidhi",
            arabicTitle = "جامع الترمذي",
            compiler = "Imam Abu Isa al-Tirmidhi",
            englishEditionKey = "eng-tirmidhi",
            urduEditionKey = "urd-tirmidhi",
            arabicEditionKey = "ara-tirmidhi"
        ),
        HadithCollectionInfo(
            id = "nasai",
            title = "Sunan an-Nasa'i",
            arabicTitle = "سنن النسائي",
            compiler = "Imam Ahmad al-Nasa'i",
            englishEditionKey = "eng-nasai",
            urduEditionKey = "urd-nasai",
            arabicEditionKey = "ara-nasai"
        ),
        HadithCollectionInfo(
            id = "ibnmajah",
            title = "Sunan Ibn Majah",
            arabicTitle = "سنن ابن ماجه",
            compiler = "Imam Muhammad ibn Majah",
            englishEditionKey = "eng-ibnmajah",
            urduEditionKey = "urd-ibnmajah",
            arabicEditionKey = "ara-ibnmajah"
        )
    )

    val additionalAuthenticCollections = listOf(
        HadithCollectionInfo(
            id = "malik",
            title = "Muwatta Imam Malik",
            arabicTitle = "موطأ الإمام مالك",
            compiler = "Imam Malik ibn Anas",
            englishEditionKey = "eng-malik",
            urduEditionKey = "",
            arabicEditionKey = "ara-malik"
        ),
        HadithCollectionInfo(
            id = "nawawi",
            title = "40 Hadith an-Nawawi",
            arabicTitle = "الأربعون النووية",
            compiler = "Imam Yahya ibn Sharaf an-Nawawi",
            englishEditionKey = "eng-nawawi",
            urduEditionKey = "",
            arabicEditionKey = "ara-nawawi"
        ),
        HadithCollectionInfo(
            id = "musnad_ahmad",
            title = "Musnad Ahmad",
            arabicTitle = "مسند أحمد",
            compiler = "Imam Ahmad ibn Hanbal (Arabic Primary API)",
            englishEditionKey = "gading-ahmad",
            urduEditionKey = "",
            arabicEditionKey = "ara-ahmad"
        )
    )

    val allCollections = sixMajorCollections + additionalAuthenticCollections

    private fun getJson(url: String): JSONObject {
        val req = Request.Builder().url(url).get().build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IllegalStateException("Hadith Archive HTTP ${resp.code}: ${resp.message}")
            }
            return JSONObject(resp.body?.string().orEmpty())
        }
    }

    suspend fun fetchSections(collection: HadithCollectionInfo): List<HadithSection> =
        withContext(Dispatchers.IO) {
            if (collection.id == "musnad_ahmad") {
                return@withContext (1..15).map { page ->
                    val lo = (page - 1) * 20 + 1
                    val hi = page * 20
                    HadithSection(sectionNumber = "$lo-$hi", title = "Musnad Ahmad (#$lo–$hi)")
                }
            }
            val infoUrl = "$cdnBase/editions/${collection.englishEditionKey}/sections.json"
            val root = try {
                getJson(infoUrl)
            } catch (_: Exception) {
                val full = getJson("$cdnBase/editions/${collection.englishEditionKey}.min.json")
                full.optJSONObject("metadata")?.optJSONObject("sections") ?: JSONObject()
            }
            val list = ArrayList<HadithSection>()
            val keys = root.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val title = root.optString(k).trim()
                if (title.isNotBlank() && k != "0") {
                    list.add(HadithSection(sectionNumber = k, title = title))
                }
            }
            list.sortedBy { it.sectionNumber.toIntOrNull() ?: Int.MAX_VALUE }
        }

    suspend fun fetchSectionHadiths(
        collection: HadithCollectionInfo,
        sectionNumber: String
    ): List<HadithItem> = withContext(Dispatchers.IO) {
        if (collection.id == "musnad_ahmad") {
            val range = if (sectionNumber.contains("-")) sectionNumber else "1-20"
            val json = getJson("https://api.hadith.gading.dev/books/ahmad?range=$range")
            val data = json.optJSONObject("data") ?: throw IllegalStateException("Musnad Ahmad API returned no data.")
            val arr = data.optJSONArray("hadiths") ?: JSONArray()
            val out = ArrayList<HadithItem>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val num = obj.optInt("number", i + 1).toString()
                val ara = obj.optString("arab").trim()
                val indonesianNote = obj.optString("id").trim()
                out.add(
                    HadithItem(
                        collectionId = collection.id,
                        collectionTitle = collection.title,
                        hadithNumber = num,
                        chapterTitle = "Musnad Ahmad (#$range)",
                        arabicText = ara,
                        englishText = indonesianNote.ifBlank {
                            "Arabic primary text retrieved from Gading Musnad Ahmad API. English/Urdu translation not bundled on open CDN; tap Translate to Hindi/Study or query Islamic Research."
                        },
                        urduText = "",
                        gradeText = "Musnad Ahmad Primary Narration (#$num)",
                        referenceText = "Musnad Ahmad #$num"
                    )
                )
            }
            return@withContext out
        }

        val engJson = getJson("$cdnBase/editions/${collection.englishEditionKey}/sections/$sectionNumber.min.json")
        val araJson = runCatching {
            getJson("$cdnBase/editions/${collection.arabicEditionKey}/sections/$sectionNumber.min.json")
        }.getOrNull() ?: runCatching {
            getJson("$cdnBase/editions/${collection.arabicEditionKey}/sections/$sectionNumber.json")
        }.getOrNull() ?: runCatching {
            getJson("$cdnBase/editions/${collection.arabicEditionKey}1/sections/$sectionNumber.min.json")
        }.getOrNull()
        val urdJson = if (collection.urduEditionKey.isNotBlank()) {
            runCatching {
                getJson("$cdnBase/editions/${collection.urduEditionKey}/sections/$sectionNumber.min.json")
            }.getOrNull() ?: runCatching {
                getJson("$cdnBase/editions/${collection.urduEditionKey}/sections/$sectionNumber.json")
            }.getOrNull()
        } else null

        val sectionTitle = engJson.optJSONObject("metadata")
            ?.optJSONObject("section")
            ?.optString(sectionNumber)
            ?.takeIf { it.isNotBlank() }
            ?: "Chapter $sectionNumber"

        val engArr = engJson.optJSONArray("hadiths") ?: JSONArray()
        val araArr = araJson?.optJSONArray("hadiths") ?: JSONArray()
        val urdArr = urdJson?.optJSONArray("hadiths") ?: JSONArray()

        fun normalizeNum(raw: Any?): String =
            raw?.toString()?.trim()?.removeSuffix(".0").orEmpty()

        val araMap = HashMap<String, String>()
        for (i in 0 until araArr.length()) {
            val obj = araArr.optJSONObject(i) ?: continue
            val num = normalizeNum(obj.opt("hadithnumber"))
            val txt = obj.optString("text").trim()
            if (num.isNotBlank() && txt.isNotBlank()) araMap[num] = txt
        }

        val urdMap = HashMap<String, String>()
        for (i in 0 until urdArr.length()) {
            val obj = urdArr.optJSONObject(i) ?: continue
            val num = normalizeNum(obj.opt("hadithnumber"))
            val txt = obj.optString("text").trim()
            if (num.isNotBlank() && txt.isNotBlank()) urdMap[num] = txt
        }

        val list = ArrayList<HadithItem>(engArr.length())
        for (i in 0 until engArr.length()) {
            val obj = engArr.optJSONObject(i) ?: continue
            val num = normalizeNum(obj.opt("hadithnumber"))
            val gradesArr = obj.optJSONArray("grades")
            val gradeStr = buildGradeSummary(gradesArr)
            val refObj = obj.optJSONObject("reference")
            val refBook = refObj?.optInt("book", 0) ?: 0
            val refHadith = refObj?.optInt("hadith", 0) ?: 0
            val refText = if (refBook > 0) {
                "${collection.title} #$num (Book $refBook, Hadith $refHadith)"
            } else {
                "${collection.title} #$num"
            }
            var arabicTxt = araMap[num].orEmpty()
            if (arabicTxt.isBlank() && i < araArr.length()) {
                arabicTxt = araArr.optJSONObject(i)?.optString("text")?.trim().orEmpty()
            }
            if (arabicTxt.isBlank() && i == 0 && num.toIntOrNull() != null) {
                arabicTxt = runCatching {
                    getJson("$cdnBase/editions/${collection.arabicEditionKey}/$num.min.json")
                        .optJSONArray("hadiths")?.optJSONObject(0)?.optString("text")?.trim().orEmpty()
                }.getOrDefault("")
            }
            list.add(
                HadithItem(
                    collectionId = collection.id,
                    collectionTitle = collection.title,
                    hadithNumber = num,
                    chapterTitle = sectionTitle,
                    arabicText = arabicTxt,
                    englishText = obj.optString("text"),
                    urduText = urdMap[num].orEmpty(),
                    gradeText = gradeStr,
                    referenceText = refText
                )
            )
        }
        list
    }

    suspend fun fetchHadithByNumber(
        collectionId: String,
        hadithNumber: Int
    ): HadithItem? = withContext(Dispatchers.IO) {
        if (hadithNumber <= 0) return@withContext null
        val normalizedId = collectionId.lowercase().trim()
        val col = allCollections.firstOrNull { it.id == normalizedId } ?: return@withContext null

        if (col.id == "musnad_ahmad") {
            return@withContext runCatching {
                val json = getJson("https://api.hadith.gading.dev/books/ahmad/$hadithNumber")
                val contents = json.optJSONObject("data")?.optJSONObject("contents")
                    ?: return@runCatching null
                val ara = contents.optString("arab").trim()
                val text = contents.optString("id").trim()
                HadithItem(
                    collectionId = col.id,
                    collectionTitle = col.title,
                    hadithNumber = hadithNumber.toString(),
                    chapterTitle = "Musnad Ahmad Direct Lookup",
                    arabicText = ara,
                    englishText = text.ifBlank { "Arabic text retrieved from Musnad Ahmad #$hadithNumber." },
                    urduText = "",
                    gradeText = "Musnad Ahmad Primary Narration (#$hadithNumber)",
                    referenceText = "Musnad Ahmad #$hadithNumber"
                )
            }.getOrNull()
        }

        runCatching {
            val engJson = getJson("$cdnBase/editions/${col.englishEditionKey}/$hadithNumber.min.json")
            val engObj = engJson.optJSONArray("hadiths")?.optJSONObject(0) ?: return@runCatching null
            val araObj = runCatching {
                getJson("$cdnBase/editions/${col.arabicEditionKey}/$hadithNumber.min.json")
                    .optJSONArray("hadiths")?.optJSONObject(0)
            }.getOrNull()
            val urdObj = if (col.urduEditionKey.isNotBlank()) {
                runCatching {
                    getJson("$cdnBase/editions/${col.urduEditionKey}/$hadithNumber.min.json")
                        .optJSONArray("hadiths")?.optJSONObject(0)
                }.getOrNull()
            } else null

            val gradeStr = buildGradeSummary(engObj.optJSONArray("grades")).let {
                if ((col.id == "bukhari" || col.id == "muslim") && it.startsWith("Grading not provided")) {
                    "Sahih (Agreed authentic in ${col.title})"
                } else it
            }
            val refObj = engObj.optJSONObject("reference")
            val refBook = refObj?.optInt("book", 0) ?: 0
            val refHadith = refObj?.optInt("hadith", 0) ?: 0
            val refText = if (refBook > 0) "${col.title} #$hadithNumber (Book $refBook, Hadith $refHadith)"
            else "${col.title} #$hadithNumber"

            HadithItem(
                collectionId = col.id,
                collectionTitle = col.title,
                hadithNumber = hadithNumber.toString(),
                chapterTitle = engJson.optJSONObject("metadata")?.optString("section") ?: col.title,
                arabicText = araObj?.optString("text").orEmpty(),
                englishText = engObj.optString("text"),
                urduText = urdObj?.optString("text").orEmpty(),
                gradeText = gradeStr,
                referenceText = refText
            )
        }.getOrNull()
    }

    private fun buildGradeSummary(gradesArr: JSONArray?): String {
        if (gradesArr == null || gradesArr.length() == 0) {
            return "Grading not provided by source edition"
        }
        val parts = ArrayList<String>()
        for (i in 0 until gradesArr.length()) {
            val g = gradesArr.optJSONObject(i) ?: continue
            val scholar = g.optString("name").trim()
            val grade = g.optString("grade").trim()
            if (grade.isNotBlank()) {
                parts.add(if (scholar.isNotBlank()) "$scholar: $grade" else grade)
            }
        }
        return if (parts.isEmpty()) "Grading not provided by source edition" else parts.joinToString(" | ")
    }

    suspend fun pingHealth(): Boolean = withContext(Dispatchers.IO) {
        val req = Request.Builder().url("$cdnBase/editions.min.json").head().build()
        client.newCall(req).execute().use { it.isSuccessful }
    }

    companion object {
        private val BOOK_ALIASES = mapOf(
            "bukhari" to "bukhari",
            "al-bukhari" to "bukhari",
            "बुखारी" to "bukhari",
            "بخاری" to "bukhari",
            "muslim" to "muslim",
            "मुस्लिम" to "muslim",
            "مسلم" to "muslim",
            "abu dawud" to "abudawud",
            "abudawud" to "abudawud",
            "dawood" to "abudawud",
            "ابوداؤد" to "abudawud",
            "tirmidhi" to "tirmidhi",
            "तिर्मिज़ी" to "tirmidhi",
            "ترمذی" to "tirmidhi",
            "nasai" to "nasai",
            "nasa'i" to "nasai",
            "نسائی" to "nasai",
            "ibn majah" to "ibnmajah",
            "ibnmajah" to "ibnmajah",
            "ابن ماجہ" to "ibnmajah",
            "malik" to "malik",
            "muwatta" to "malik",
            "nawawi" to "nawawi",
            "ahmad" to "musnad_ahmad",
            "musnad ahmad" to "musnad_ahmad",
            "أحمد" to "musnad_ahmad",
            "अहमद" to "musnad_ahmad"
        )

        private val HINDI_TOPIC_HINTS = mapOf(
            "नियत" to listOf("intention", "intentions", "actions"),
            "नमाज़" to listOf("prayer", "salah", "salat"),
            "नमाज" to listOf("prayer", "salah", "salat"),
            "रोज़ा" to listOf("fast", "fasting", "ramadan"),
            "रोजा" to listOf("fast", "fasting", "ramadan"),
            "ज़कात" to listOf("zakat", "charity", "alms"),
            "हज" to listOf("hajj", "pilgrimage"),
            "सब्र" to listOf("patience", "patient"),
            "माँ" to listOf("mother", "parents"),
            "जन्नत" to listOf("paradise", "jannah"),
            "क़ुरआन" to listOf("quran", "recite"),
            "इल्म" to listOf("knowledge"),
            "सदक़ा" to listOf("charity", "sadaqah"),
            "दुआ" to listOf("supplication", "dua"),
            "हक़" to listOf("right", "truth")
        )

        fun parseDirectHadithLookup(query: String): Pair<String, Int>? {
            val regex = Regex(
                "(sahih\\s+al-?bukhari|bukhari|sahih\\s+muslim|muslim|abu\\s*dawud|abudawud|tirmidhi|nasa'?i|nasai|ibn\\s*majah|ibnmajah|malik|muwatta|nawawi|musnad\\s+ahmad|ahmad|बुखारी|मुस्लिम|तिर्मिज़ी|अहमद|بخاری|مسلم|ترمذی|ابوداؤد|نسائی)\\s*[:#\\-\\s]*(\\d{1,5})",
                RegexOption.IGNORE_CASE
            )
            val m = regex.find(query) ?: return null
            val rawBook = m.groupValues[1].lowercase().replace(Regex("\\s+"), " ").trim()
            val num = m.groupValues[2].toIntOrNull() ?: return null
            val mappedBook = when {
                rawBook.contains("bukhari") || rawBook == "बुखारी" || rawBook == "بخاری" -> "bukhari"
                rawBook.contains("muslim") || rawBook == "मुस्लिम" || rawBook == "مسلم" -> "muslim"
                rawBook.contains("dawud") || rawBook.contains("dawood") || rawBook == "ابوداؤد" -> "abudawud"
                rawBook.contains("tirmidhi") || rawBook == "तिर्मिज़ी" || rawBook == "ترمذی" -> "tirmidhi"
                rawBook.contains("nasa") || rawBook == "نسائی" -> "nasai"
                rawBook.contains("majah") || rawBook.contains("ماجہ") -> "ibnmajah"
                rawBook.contains("malik") || rawBook.contains("muwatta") -> "malik"
                rawBook.contains("nawawi") -> "nawawi"
                rawBook.contains("ahmad") || rawBook == "अहमद" -> "musnad_ahmad"
                else -> BOOK_ALIASES[rawBook] ?: return null
            }
            return mappedBook to num
        }

        fun extractAllHadithLookups(text: String): List<Pair<String, Int>> {
            val regex = Regex(
                "(sahih\\s+al-?bukhari|bukhari|sahih\\s+muslim|muslim|abu\\s*dawud|abudawud|tirmidhi|nasa'?i|nasai|ibn\\s*majah|ibnmajah|malik|muwatta|nawawi|musnad\\s+ahmad|ahmad)\\s*[:#\\-\\s]*(\\d{1,5})",
                RegexOption.IGNORE_CASE
            )
            return regex.findAll(text).mapNotNull { m ->
                parseDirectHadithLookup(m.value)
            }.distinct().toList()
        }

        fun expandSearchTermsWithHindiAssist(query: String): List<String> {
            val terms = mutableListOf(query.trim())
            HINDI_TOPIC_HINTS.forEach { (hindi, engList) ->
                if (query.contains(hindi)) terms.addAll(engList)
            }
            return terms.filter { it.isNotBlank() }.distinct()
        }
    }
}
