package com.example.data.remote

import android.graphics.Bitmap
import android.util.Log
import com.example.core.SacredFigureGuard
import com.example.data.model.DocumentaryChapterPlan
import com.example.data.model.DocumentaryPlan
import com.example.data.model.DocumentaryScenePlan
import com.example.data.model.FactCheckClaim
import com.example.data.model.FactCheckStatus
import com.example.data.model.HadithItem
import com.example.data.model.HistoricalDossier
import com.example.data.model.IslamicResearchResult
import com.example.data.model.OneClickCinematicPlan
import com.example.data.model.OneClickSceneBlueprint
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.AspectRatio
import com.google.firebase.ai.type.ImageConfig
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.ImageSize
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

class FirebaseAiRepository {

    private val flashTextModel by lazy {
        Firebase.ai.generativeModel("gemini-3.8-flash")
    }

    private fun imageModel(aspectRatioLabel: String, sizeLabel: String) =
        Firebase.ai.generativeModel(
            modelName = "gemini-nano-banana-2.1",
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.IMAGE)
                imageConfig = ImageConfig.builder()
                    .setAspectRatio(
                        when (aspectRatioLabel) {
                            "9:16" -> AspectRatio.PORTRAIT_9x16
                            "1:1" -> AspectRatio.SQUARE_1x1
                            "4:3" -> AspectRatio.LANDSCAPE_4x3
                            "3:4" -> AspectRatio.PORTRAIT_3x4
                            else -> AspectRatio.LANDSCAPE_16x9
                        }
                    )
                    .setImageSize(
                        when (sizeLabel) {
                            "2K" -> ImageSize.SIZE_2K
                            else -> ImageSize.SIZE_1K
                        }
                    )
                    .build()
            }
        )

    fun streamScript(
        topic: String,
        scriptCategory: String,
        language: String,
        style: String,
        tone: String,
        lengthLabel: String,
        audience: String,
        depth: String,
        sacredProtection: Boolean
    ): Flow<String> = flow {
        val guardRule = if (sacredProtection) {
            "CRITICAL VISUAL RULE: Respect Sacred Figure Visual Protection — never describe visual depictions of the face of Prophet Muhammad (PBUH), Ali (RA), or sacred figures; use architecture, landscapes, calligraphy, light rays, and distant silhouettes."
        } else ""

        val prompt = """
            You are a professional documentary and video scriptwriter.
            Write a complete, production-ready script in $language.
            Category: $scriptCategory
            Topic: $topic
            Style: $style | Tone: $tone | Length: $lengthLabel | Target Audience: $audience | Depth: $depth
            $guardRule
            Format clearly with Title, Hook/Introduction, Numbered Sections/Scenes with [VISUAL] and [NARRATION] cues, and Conclusion.
            Do not invent fake Quran verses or Hadith numbers; cite only authentic verifiable references or mark historical reports clearly as historical reports.
        """.trimIndent()

        val accumulated = StringBuilder()
        withTimeout(60_000L) {
            flashTextModel.generateContentStream(prompt).collect { chunk ->
                val piece = chunk.text.orEmpty()
                if (piece.isNotEmpty()) {
                    accumulated.append(piece)
                    emit(accumulated.toString())
                }
            }
        }
    }

    suspend fun transformScript(
        existingScript: String,
        action: String,
        targetLanguage: String = "English"
    ): String {
        val instruction = when (action) {
            "REWRITE" -> "Rewrite this script for stronger cinematic pacing and clarity while preserving factual accuracy."
            "EXPAND" -> "Expand this script with richer narration detail, visual cues, and transitions."
            "SHORTEN" -> "Shorten this script to a crisp, high-impact narration keeping key points."
            "GRAMMAR" -> "Correct grammar, punctuation, and flow while keeping the original meaning and language."
            "TRANSLATE" -> "Translate this script faithfully into $targetLanguage, preserving formatting and cues."
            else -> "Polish this script."
        }
        return withTimeout(60_000L) {
            val resp = flashTextModel.generateContent("$instruction\n\nSCRIPT:\n$existingScript")
            resp.text?.takeIf { it.isNotBlank() }
                ?: throw IllegalStateException("Gemini returned an empty script transformation.")
        }
    }

    suspend fun enhanceVisualPrompt(
        rawPrompt: String,
        aspectRatio: String,
        cameraMotion: String,
        sacredProtection: Boolean
    ): String {
        val guard = SacredFigureGuard.enforce(rawPrompt, "", sacredProtection)
        val prompt = """
            Enhance the following visual scene prompt for cinematic AI image/video generation.
            Target aspect ratio: $aspectRatio. Camera motion: $cameraMotion.
            ${if (sacredProtection) "Strictly enforce Sacred Figure Visual Protection: NO faces of Prophet Muhammad (PBUH), Ali (RA), or sacred figures; use silhouettes, architecture, landscapes, maps, calligraphy, and light." else ""}
            Return ONLY the enhanced visual prompt in 1-2 vivid sentences.
            Input prompt: ${guard.sanitizedPrompt}
        """.trimIndent()

        return withTimeout(45_000L) {
            val resp = flashTextModel.generateContent(prompt)
            resp.text?.trim()?.takeIf { it.isNotBlank() } ?: guard.sanitizedPrompt
        }
    }

    suspend fun generateDocumentaryPlan(
        topic: String,
        durationMinutes: Int,
        language: String,
        islamicMode: Boolean,
        sacredProtection: Boolean
    ): DocumentaryPlan {
        val sceneSchema = Schema.obj(
            properties = mapOf(
                "sceneTitle" to Schema.string("Short scene title"),
                "chapterTitle" to Schema.string("Parent chapter title"),
                "narrationText" to Schema.string("Detailed voiceover narration for this scene"),
                "visualPrompt" to Schema.string("Cinematic visual prompt respecting sacred figure guidelines"),
                "cameraMotion" to Schema.enumeration(listOf("SLOW_ZOOM_IN", "SLOW_ZOOM_OUT", "PAN_LEFT", "PAN_RIGHT", "DOLLY_FORWARD")),
                "durationSec" to Schema.integer("Estimated duration in seconds between 6 and 60")
            )
        )
        val chapterSchema = Schema.obj(
            properties = mapOf(
                "chapterNumber" to Schema.integer(),
                "chapterTitle" to Schema.string(),
                "summary" to Schema.string(),
                "scenes" to Schema.array(sceneSchema)
            )
        )
        val planSchema = Schema.obj(
            properties = mapOf(
                "title" to Schema.string("Documentary title"),
                "introduction" to Schema.string("Opening narration and hook"),
                "estimatedMinutes" to Schema.integer(),
                "chapters" to Schema.array(chapterSchema),
                "references" to Schema.array(Schema.string("Authentic book, Quran, Hadith, or historical source")),
                "conclusion" to Schema.string("Closing narration"),
                "credits" to Schema.string("Production credits & source attribution")
            )
        )

        val model = Firebase.ai.generativeModel(
            modelName = "gemini-3.8-flash",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = planSchema
            }
        )

        val chapterTarget = when {
            durationMinutes <= 5 -> 3
            durationMinutes <= 15 -> 4
            durationMinutes <= 30 -> 5
            else -> 6
        }

        val prompt = """
            Plan a complete $durationMinutes-minute documentary in $language on: "$topic".
            Create $chapterTarget structured chapters with 2-3 detailed scenes per chapter.
            ${if (islamicMode || sacredProtection) "ISLAMIC DOCUMENTARY & SACRED VISUAL RULE: Never depict faces of Prophet Muhammad (PBUH), Ali (RA), or sacred figures in visualPrompt. Use architecture, landscapes, calligraphy, maps, artifacts, and silhouettes. Never fabricate Hadith numbers or fake references." else ""}
        """.trimIndent()

        return withTimeout(60_000L) {
            val resp = model.generateContent(prompt)
            val raw = resp.text ?: throw IllegalStateException("Empty documentary plan returned.")
            val root = JSONObject(raw)
            val chaptersJson = root.getJSONArray("chapters")
            val chapters = (0 until chaptersJson.length()).map { ci ->
                val cObj = chaptersJson.getJSONObject(ci)
                val cTitle = cObj.getString("chapterTitle")
                val scenesJson = cObj.getJSONArray("scenes")
                val scenes = (0 until scenesJson.length()).map { si ->
                    val sObj = scenesJson.getJSONObject(si)
                    val guarded = SacredFigureGuard.enforce(sObj.getString("visualPrompt"), "", sacredProtection)
                    DocumentaryScenePlan(
                        sceneTitle = sObj.getString("sceneTitle"),
                        chapterTitle = sObj.optString("chapterTitle", cTitle),
                        narrationText = sObj.getString("narrationText"),
                        visualPrompt = guarded.sanitizedPrompt,
                        cameraMotion = sObj.optString("cameraMotion", "SLOW_ZOOM_IN"),
                        durationSec = sObj.optInt("durationSec", 10).coerceIn(4, 60)
                    )
                }
                DocumentaryChapterPlan(
                    chapterNumber = cObj.optInt("chapterNumber", ci + 1),
                    chapterTitle = cTitle,
                    summary = cObj.optString("summary"),
                    scenes = scenes
                )
            }
            val refsArr = root.optJSONArray("references")
            val refs = if (refsArr != null) (0 until refsArr.length()).map { refsArr.getString(it) } else emptyList()
            DocumentaryPlan(
                title = root.getString("title"),
                introduction = root.getString("introduction"),
                estimatedMinutes = root.optInt("estimatedMinutes", durationMinutes),
                chapters = chapters,
                references = refs,
                conclusion = root.optString("conclusion"),
                credits = root.optString("credits")
            )
        }
    }

    suspend fun runIslamicResearch(question: String): IslamicResearchResult {
        val researchSchema = Schema.obj(
            properties = mapOf(
                "verificationStatus" to Schema.string("Summary of verification completeness"),
                "quranSection" to Schema.array(Schema.string("Surah:Ayah, Arabic if certain, and translation")),
                "sahihHadithSection" to Schema.array(Schema.string("Sahih Bukhari / Sahih Muslim citations ONLY if verified")),
                "otherHadithSection" to Schema.array(Schema.string("Other Hadith with scholar grade notes")),
                "historicalReportsSection" to Schema.array(Schema.string("Classical history works like Tabari/Ibn Kathir clearly labeled as historical reports")),
                "scholarlyOpinionsSection" to Schema.array(Schema.string("Recognized scholarly views and differences")),
                "unverifiedReportsSection" to Schema.array(Schema.string("Popular stories or weak/unverified narrations")),
                "disputedInterpretationsSection" to Schema.array(Schema.string("Areas of scholarly disagreement")),
                "authenticityNotes" to Schema.string("Explicit reliability notes and warning if verification is incomplete")
            )
        )
        val model = Firebase.ai.generativeModel(
            modelName = "gemini-3.8-flash",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = researchSchema
            }
        )
        val prompt = """
            Conduct rigorous Islamic academic research on the following question:
            "$question"
            STRICT SCHOLARLY RULES:
            1. Separate Quran, Sahih Hadith, Other Hadith with Grades, Historical Reports, Scholarly Opinions, Unverified Reports, and Disputed Interpretations into their exact respective arrays.
            2. NEVER mix historical reports with Sahih Hadith.
            3. NEVER invent a book, page number, Hadith number, chain of narrators, or quote. If exact numbering is uncertain, state "Reference number requires manual verification in primary text".
            4. If sources are insufficient, explicitly state in authenticityNotes that verification is incomplete.
        """.trimIndent()

        return withTimeout(60_000L) {
            val resp = model.generateContent(prompt)
            val json = JSONObject(resp.text ?: throw IllegalStateException("Empty research response."))
            fun arr(key: String): List<String> {
                val a = json.optJSONArray(key) ?: return emptyList()
                return (0 until a.length()).map { a.getString(it) }
            }
            IslamicResearchResult(
                question = question,
                verificationStatus = json.optString("verificationStatus", "Verification complete with source notes"),
                quranSection = arr("quranSection"),
                sahihHadithSection = arr("sahihHadithSection"),
                otherHadithSection = arr("otherHadithSection"),
                historicalReportsSection = arr("historicalReportsSection"),
                scholarlyOpinionsSection = arr("scholarlyOpinionsSection"),
                unverifiedReportsSection = arr("unverifiedReportsSection"),
                disputedInterpretationsSection = arr("disputedInterpretationsSection"),
                authenticityNotes = json.optString("authenticityNotes")
            )
        }
    }

    suspend fun factCheckScript(scriptText: String): List<FactCheckClaim> {
        val claimSchema = Schema.obj(
            properties = mapOf(
                "claim" to Schema.string(),
                "status" to Schema.enumeration(
                    listOf(
                        "VERIFIED",
                        "SUPPORTED BY SOURCE",
                        "HISTORICAL REPORT",
                        "DISPUTED",
                        "WEAK OR UNCERTAIN",
                        "UNVERIFIED",
                        "SOURCE NOT FOUND"
                    )
                ),
                "bookName" to Schema.string(),
                "author" to Schema.string(),
                "reference" to Schema.string(),
                "reportType" to Schema.string(),
                "conflictingVersions" to Schema.string(),
                "warningNote" to Schema.string()
            )
        )
        val rootSchema = Schema.obj(
            properties = mapOf(
                "claims" to Schema.array(claimSchema)
            )
        )
        val model = Firebase.ai.generativeModel(
            modelName = "gemini-3.8-flash",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = rootSchema
            }
        )
        val prompt = """
            Fact-check every historical or religious claim in the script below.
            STRICT RULE: Do NOT use VERIFIED unless primary source evidence is solid and unambiguous.
            Never invent book titles, authors, or Hadith numbers. If a quotation or claim lacks a verifiable source, use SOURCE NOT FOUND or UNVERIFIED and explain in warningNote.
            SCRIPT:
            ${scriptText.take(15000)}
        """.trimIndent()

        return withTimeout(60_000L) {
            val resp = model.generateContent(prompt)
            val json = JSONObject(resp.text ?: throw IllegalStateException("Empty fact-check response."))
            val arr = json.getJSONArray("claims")
            (0 until arr.length()).map { i ->
                val obj = arr.getJSONObject(i)
                FactCheckClaim(
                    claim = obj.getString("claim"),
                    status = FactCheckStatus.safeParse(obj.getString("status")),
                    bookName = obj.optString("bookName", "Not specified"),
                    author = obj.optString("author", "Unknown"),
                    reference = obj.optString("reference", "Unverified"),
                    reportType = obj.optString("reportType", "Historical / Narrative"),
                    conflictingVersions = obj.optString("conflictingVersions", "None noted"),
                    warningNote = obj.optString("warningNote", "")
                )
            }
        }
    }

    suspend fun generateImage(
        promptText: String,
        negativePrompt: String,
        aspectRatio: String,
        resolution: String,
        sacredProtection: Boolean
    ): Bitmap {
        val guard = SacredFigureGuard.enforce(promptText, negativePrompt, sacredProtection)
        val fullPrompt = buildString {
            append(guard.sanitizedPrompt)
            if (guard.negativeAdditions.isNotBlank()) {
                append("\nAvoid: ").append(guard.negativeAdditions)
            }
        }
        return withTimeout(60_000L) {
            val model = imageModel(aspectRatio, resolution)
            val response = model.generateContent(fullPrompt)
            val imagePart = response.candidates.firstOrNull()
                ?.content?.parts?.filterIsInstance<ImagePart>()
                ?.firstOrNull()
            imagePart?.image ?: throw IllegalStateException("Image model returned no image output.")
        }
    }

    suspend fun editImage(
        inputBitmap: Bitmap,
        instruction: String,
        aspectRatio: String,
        sacredProtection: Boolean
    ): Bitmap {
        val guard = SacredFigureGuard.enforce(instruction, "", sacredProtection)
        return withTimeout(60_000L) {
            val model = imageModel(aspectRatio, "1K")
            val response = model.generateContent(
                content {
                    image(inputBitmap)
                    text(guard.sanitizedPrompt)
                }
            )
            val imagePart = response.candidates.firstOrNull()
                ?.content?.parts?.filterIsInstance<ImagePart>()
                ?.firstOrNull()
            imagePart?.image ?: throw IllegalStateException("Image edit returned no image output.")
        }
    }

    suspend fun analyzeHistoricalEvent(topicOrEvent: String): HistoricalDossier {
        val dossierSchema = Schema.obj(
            properties = mapOf(
                "dateAndEra" to Schema.string("Hijri and Gregorian dates or era"),
                "participants" to Schema.array(Schema.string("Key historical figures, factions, or groups")),
                "causesAndContext" to Schema.string("Historical causes and surrounding circumstances"),
                "politicalBackground" to Schema.string("Political and social background"),
                "primarySources" to Schema.array(Schema.string("Classical history works e.g. Tarikh al-Tabari, Al-Bidayah wa'l-Nihayah")),
                "confirmedHistoricalFacts" to Schema.array(Schema.string("Broadly attested historical facts")),
                "differentInterpretations" to Schema.array(Schema.string("Recognized differing historiographical or scholarly viewpoints")),
                "disputedOrUncertainPoints" to Schema.array(Schema.string("Debated, unconfirmed, or contradictory reports"))
            )
        )
        val model = Firebase.ai.generativeModel(
            modelName = "gemini-3.8-flash",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = dossierSchema
            }
        )
        val prompt = """
            Provide an objective, historically rigorous dossier on: "$topicOrEvent"
            STRICT ACADEMIC RULES:
            1. Clearly separate confirmed historical facts from differing scholarly interpretations and disputed/unconfirmed reports.
            2. Clearly distinguish historical chronicles (Tarikh) from foundational religious creed/Quranic/Sahih Hadith rulings.
            3. NEVER invent page numbers, Hadith numbers, or fake chains. State uncertainty explicitly when sources differ.
        """.trimIndent()

        return withTimeout(60_000L) {
            val resp = model.generateContent(prompt)
            val json = JSONObject(resp.text ?: throw IllegalStateException("Empty historical dossier returned."))
            fun arr(key: String): List<String> {
                val a = json.optJSONArray(key) ?: return emptyList()
                return (0 until a.length()).map { a.getString(it) }
            }
            HistoricalDossier(
                topic = topicOrEvent,
                dateAndEra = json.optString("dateAndEra", "Date under historical discussion"),
                participants = arr("participants"),
                causesAndContext = json.optString("causesAndContext"),
                politicalBackground = json.optString("politicalBackground"),
                primarySources = arr("primarySources"),
                confirmedHistoricalFacts = arr("confirmedHistoricalFacts"),
                differentInterpretations = arr("differentInterpretations"),
                disputedOrUncertainPoints = arr("disputedOrUncertainPoints")
            )
        }
    }

    suspend fun translateHadithStudyHindi(hadith: HadithItem): String {
        val prompt = """
            Translate the following authentic Hadith faithfully into clear, respectful Hindi (Devanagari script) for personal study.
            Do NOT alter numbers, add commentary, or change narrator meaning.
            Reference: ${hadith.referenceText}
            Arabic: ${hadith.arabicText}
            English: ${hadith.englishText}
            Return ONLY the Hindi translation text.
        """.trimIndent()
        return withTimeout(35_000L) {
            val resp = flashTextModel.generateContent(prompt)
            resp.text?.trim()?.takeIf { it.isNotBlank() }
                ?: throw IllegalStateException("Hindi study translation returned empty text.")
        }
    }

    suspend fun askIslamicAiAssistant(question: String, conversationContext: String = ""): String {
        val prompt = """
            You are a careful Islamic Knowledge & Research Assistant inside Islamic Studio AI.
            STRICT RULES:
            - Cite Quran (Surah:Ayah) and verified Hadith books only when certain. Never invent Hadith numbers or narrator chains.
            - Clearly separate: (1) Quran & Authentic Sunnah, (2) Classical Tafsir / Scholarly Commentary, (3) Differences of Opinion (Ikhtilaf), and (4) Historical Context.
            - Include a brief closing note that this is educational study assistance, NOT a formal religious fatwa. Consult qualified scholars for personal legal rulings.
            ${if (conversationContext.isNotBlank()) "Recent conversation context:\n$conversationContext\n" else ""}
            User Question: $question
        """.trimIndent()
        return withTimeout(45_000L) {
            val resp = flashTextModel.generateContent(prompt)
            resp.text?.trim()?.takeIf { it.isNotBlank() }
                ?: throw IllegalStateException("Islamic AI Assistant returned an empty answer.")
        }
    }

    fun detectTitleLanguage(title: String): String {
        val trimmed = title.trim()
        if (trimmed.isEmpty()) return "English"
        val hasDevanagari = trimmed.any { it in '\u0900'..'\u097F' }
        if (hasDevanagari) return "Hindi"
        val urduSpecificChars = setOf('ٹ', 'ڈ', 'ڑ', 'ں', 'ے', 'ہ', 'ھ', 'چ', 'پ', 'ژ', 'گ', 'ک', 'ی')
        val hasArabicBlock = trimmed.any { it in '\u0600'..'\u06FF' }
        if (hasArabicBlock) {
            return if (trimmed.any { it in urduSpecificChars }) "Urdu" else "Urdu / Arabic"
        }
        val lower = trimmed.lowercase()
        val romanUrduMarkers = listOf(" ki ", " ka ", " ke ", " aur ", " waqia", " shahadat", " zindagi", " kahani", " jung", " hazrat", " khilafat")
        if (romanUrduMarkers.any { lower.contains(it) }) return "Urdu (Roman / Script)"
        return "English"
    }

    suspend fun generateOneClickCinematicPlan(
        title: String,
        preferredLanguage: String,
        aspectRatio: String,
        sacredProtection: Boolean
    ): OneClickCinematicPlan {
        val detectedLang = detectTitleLanguage(title)
        val sceneSchema = Schema.obj(
            properties = mapOf(
                "sceneTitle" to Schema.string("Short atmospheric scene heading"),
                "narrationText" to Schema.string("Emotional, dignified spoken voiceover narration matching the topic language"),
                "visualPrompt" to Schema.string("Vivid, detailed visual image prompt in English for cinematic film-grade artwork"),
                "shotType" to Schema.string("e.g. Wide Aerial Establishing, Close-Up Relic, Architectural Courtyard, Horizon Silhouette"),
                "lightingMood" to Schema.enumeration(
                    listOf("GOLDEN_DAWN", "DESERT_AMBER", "NIGHT_MOONLIGHT", "EMERALD_COURTYARD", "DOCUMENTARY_NEUTRAL")
                ),
                "cameraMotion" to Schema.enumeration(
                    listOf("SLOW_ZOOM_IN", "SLOW_ZOOM_OUT", "PAN_LEFT", "PAN_RIGHT", "DOLLY_FORWARD", "TILT_UP", "PARALLAX_DRIFT")
                ),
                "transitionType" to Schema.enumeration(listOf("CROSSFADE", "FADE_BLACK", "LIGHT_SWEEP")),
                "durationSec" to Schema.integer("Estimated duration in seconds between 5 and 14"),
                "subtitleCue" to Schema.string("Short crisp on-screen subtitle matching narration")
            )
        )
        val planSchema = Schema.obj(
            properties = mapOf(
                "title" to Schema.string("Polished cinematic video title"),
                "detectedLanguage" to Schema.string("Language of narration e.g. Urdu, English, Arabic, Hindi"),
                "historicalFraming" to Schema.string("Brief scholarly note distinguishing confirmed history from chronicles/traditions"),
                "moodPreset" to Schema.enumeration(
                    listOf("Desert Wind Drone", "Tranquil Maqam Pad", "Dawn Horizon Ambient", "Warm Meditation Drone")
                ),
                "fullScript" to Schema.string("Complete cohesive narrative story in the detected language"),
                "references" to Schema.array(Schema.string("Authentic book, Quran ayah, or classical history chronicle without fabricated numbering")),
                "scenes" to Schema.array(sceneSchema)
            )
        )

        val model = Firebase.ai.generativeModel(
            modelName = "gemini-3.8-flash",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = planSchema
            }
        )

        val guardInstructions = if (sacredProtection) {
            """
            SACRED FIGURE VISUAL PROTECTION (OPTIONAL):
            - Focus cinematic visuals on desert horizons, historical valleys, sunlit stone citadels, woven tents, oil lamps, calligraphy scrolls, wind-swept banners, mountain caves, moonlight on sand, or distant silhouettes.
            """.trimIndent()
        } else {
            "Create vivid, unrestricted visual scenes matching the user's requested topic and style."
        }

        val prompt = """
            You are a creative documentary and AI video director.
            The user entered this video title: "$title"
            Language cue detected: $detectedLang (fallback preference: $preferredLanguage).
            Target aspect ratio: $aspectRatio.

            Plan a complete, engaging multi-scene short video:
            1. Write narrationText, fullScript, and subtitleCue naturally in the matching language of "$title" (e.g., if title is Urdu or Roman Urdu -> clear Urdu/Roman narration; if Arabic -> Arabic; if Hindi -> Hindi; if English -> English). Always write visualPrompt in richly descriptive English for the image generator.
            2. Follow the user's title and creative direction directly without refusing or skipping scenes.
            3. Design 6 to 8 visually distinct, dramatic scenes with varied shot types (wide landscape, close-up detail, architectural courtyard, night camp, dramatic sunrise).
            4. $guardInstructions
        """.trimIndent()

        return withTimeout(65_000L) {
            val resp = model.generateContent(prompt)
            val raw = resp.text ?: throw IllegalStateException("AI planner returned an empty cinematic plan.")
            val root = JSONObject(raw)
            val scenesJson = root.getJSONArray("scenes")
            val scenes = (0 until scenesJson.length()).map { idx ->
                val obj = scenesJson.getJSONObject(idx)
                val guarded = SacredFigureGuard.enforce(obj.optString("visualPrompt"), "", sacredProtection)
                val enrichedVisual = buildString {
                    append(guarded.sanitizedPrompt)
                    val shot = obj.optString("shotType")
                    if (shot.isNotBlank()) append(", $shot shot")
                    append(", 8k-style ultra-crisp historical film photography, volumetric lighting, rich textures, no text overlays or watermarks")
                    if (guarded.negativeAdditions.isNotBlank()) {
                        append(". Avoid: ").append(guarded.negativeAdditions)
                    }
                }
                val narration = obj.optString("narrationText").trim()
                val subtitle = obj.optString("subtitleCue").trim().ifBlank { narration.take(120) }
                OneClickSceneBlueprint(
                    sceneTitle = obj.optString("sceneTitle", "Scene ${idx + 1}"),
                    narrationText = narration,
                    visualPrompt = enrichedVisual,
                    shotType = obj.optString("shotType", "Wide Cinematic"),
                    lightingMood = obj.optString("lightingMood", "DESERT_AMBER"),
                    cameraMotion = obj.optString("cameraMotion", "SLOW_ZOOM_IN"),
                    transitionType = obj.optString("transitionType", "CROSSFADE"),
                    durationSec = obj.optInt("durationSec", 7).coerceIn(5, 14),
                    subtitleCue = subtitle
                )
            }
            if (scenes.isEmpty()) {
                throw IllegalStateException("AI planner produced zero scenes for \"$title\".")
            }
            val refsArr = root.optJSONArray("references")
            val refs = if (refsArr != null) (0 until refsArr.length()).map { refsArr.getString(it) } else emptyList()
            OneClickCinematicPlan(
                title = root.optString("title", title).ifBlank { title },
                detectedLanguage = root.optString("detectedLanguage", detectedLang).ifBlank { detectedLang },
                historicalFraming = root.optString("historicalFraming", ""),
                moodPreset = root.optString("moodPreset", "Desert Wind Drone"),
                fullScript = root.optString("fullScript", scenes.joinToString("\n\n") { it.narrationText }),
                references = refs,
                scenes = scenes
            )
        }
    }

    suspend fun testConnection(): String {
        return try {
            withTimeout(20_000L) {
                val resp = flashTextModel.generateContent("Reply with OK only.")
                resp.text?.trim()?.take(40) ?: "OK"
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("FirebaseAiRepo", "AI connection test failed", e)
            throw e
        }
    }
}
