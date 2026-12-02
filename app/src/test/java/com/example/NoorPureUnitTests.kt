package com.example

import com.example.auth.AuthInputValidator
import com.example.auth.COUNTRY_DIAL_CODES
import com.example.auth.DEFAULT_INDIA_DIAL_CODE
import com.example.auth.OtpSecurityTracker
import com.example.auth.OtpVerificationGate
import com.example.auth.RateLimitDecision
import com.example.core.FileExportHelper
import com.example.core.SacredFigureGuard
import com.example.data.model.FactCheckStatus
import com.example.data.model.NoteCategory
import com.example.data.model.ProjectStatus
import com.example.data.model.ProjectType
import com.example.data.model.QuranNavMode
import com.example.data.model.ResearchEntryType
import com.example.data.model.VideoCreativeOptions
import com.example.data.model.VideoStylePreset
import com.example.data.remote.HadithApiService
import com.example.media.VideoProviderEngine
import com.example.ui.navigation.ALL_STUDIO_DESTINATIONS
import com.example.ui.navigation.StudioRoutes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NoorPureUnitTests {

    @Test
    fun sacredFigureGuard_blocksSacredFacePromptsWhenEnabled() {
        val result = SacredFigureGuard.enforce(
            prompt = "Close up face of Prophet Muhammad or Imam Ali in Madinah",
            sacredProtectionEnabled = true
        )
        assertTrue(result.wasModified)
        assertTrue(result.sanitizedPrompt.contains("NO faces of Prophet Muhammad (PBUH)"))
        assertTrue(result.negativeAdditions.contains("depiction of prophets"))
    }

    @Test
    fun sacredFigureGuard_allowsNeutralPromptsWithoutModifying() {
        val result = SacredFigureGuard.enforce(
            prompt = "Sunset over historic Cordoba courtyard arches",
            sacredProtectionEnabled = true
        )
        assertFalse(result.wasModified)
        assertTrue(result.sanitizedPrompt.contains("Sunset over historic Cordoba courtyard arches"))
    }

    @Test
    fun sacredFigureGuard_respectsDisabledToggle() {
        val result = SacredFigureGuard.enforce(
            prompt = "Portrait of a fictional documentary narrator",
            sacredProtectionEnabled = false
        )
        assertFalse(result.wasModified)
        assertEquals("Portrait of a fictional documentary narrator", result.sanitizedPrompt)
    }

    @Test
    fun enumSafeParsers_mapKnownAndFallbackGracefully() {
        assertEquals(FactCheckStatus.VERIFIED, FactCheckStatus.safeParse("verified"))
        assertEquals(FactCheckStatus.SUPPORTED_BY_SOURCE, FactCheckStatus.safeParse("supported by source"))
        assertEquals(FactCheckStatus.SOURCE_NOT_FOUND, FactCheckStatus.safeParse("SOURCE NOT FOUND"))
        assertEquals(FactCheckStatus.UNVERIFIED, FactCheckStatus.safeParse("unknown_xyz"))
        assertEquals(ProjectType.DOCUMENTARY, ProjectType.safeParse("DOCUMENTARY"))
        assertEquals(ProjectType.AI_VIDEO, ProjectType.safeParse(null))
        assertEquals(ProjectStatus.EXPORTED, ProjectStatus.safeParse("EXPORTED"))
        assertEquals(NoteCategory.TAFSIR, NoteCategory.safeParse("TAFSIR"))
        assertEquals(NoteCategory.HISTORY, NoteCategory.safeParse("HISTORY"))
        assertEquals(NoteCategory.GENERAL, NoteCategory.safeParse("missing"))
        assertEquals(ResearchEntryType.HISTORICAL_DOSSIER, ResearchEntryType.safeParse("HISTORICAL_DOSSIER"))
        assertEquals(ResearchEntryType.ISLAMIC_RESEARCH, ResearchEntryType.safeParse(null))
        assertEquals(5, QuranNavMode.entries.size)
        assertEquals(30, QuranNavMode.JUZ.maxCount)
        assertEquals(604, QuranNavMode.PAGE.maxCount)
    }

    @Test
    fun studioRoutes_registersAll26Destinations() {
        assertEquals(26, ALL_STUDIO_DESTINATIONS.size)
        val routes = ALL_STUDIO_DESTINATIONS.map { it.route }.toSet()
        assertEquals(26, routes.size)
        assertTrue(StudioRoutes.AI_ASSISTANT in routes)
        assertTrue(StudioRoutes.QURAN in routes)
        assertTrue(StudioRoutes.TAFSIR in routes)
        assertTrue(StudioRoutes.HADITH in routes)
        assertTrue(StudioRoutes.HISTORY in routes)
        assertTrue(StudioRoutes.FACT_CHECKER in routes)
        assertTrue(StudioRoutes.SEARCH in routes)
        assertTrue(StudioRoutes.ACCOUNT_SECURITY in routes)
        assertTrue(StudioRoutes.PROVIDERS in routes)
    }

    @Test
    fun authInputValidator_handlesIndiaDefaultAndInternationalNumbers() {
        assertEquals("+91", DEFAULT_INDIA_DIAL_CODE.code)
        assertTrue(COUNTRY_DIAL_CODES.any { it.code == "+1" })
        assertTrue(COUNTRY_DIAL_CODES.any { it.code == "+971" })

        val indiaClean = AuthInputValidator.normalizePhoneToE164(DEFAULT_INDIA_DIAL_CODE, "09876543210")
        assertTrue(indiaClean.isSuccess)
        assertEquals("+919876543210", indiaClean.getOrThrow())

        val indiaTooShort = AuthInputValidator.normalizePhoneToE164(DEFAULT_INDIA_DIAL_CODE, "98765")
        assertTrue(indiaTooShort.isFailure)

        val uae = COUNTRY_DIAL_CODES.first { it.code == "+971" }
        assertEquals("+971501234567", AuthInputValidator.normalizePhoneToE164(uae, "50 123 4567").getOrThrow())

        assertTrue(AuthInputValidator.isValidEmail("user@islamicstudio.ai"))
        assertFalse(AuthInputValidator.isValidEmail("invalid-email"))
        assertNull(AuthInputValidator.validatePassword("NoorStudio7"))
        assertNotNull(AuthInputValidator.validatePassword("short"))
        assertNotNull(AuthInputValidator.validatePassword("onlyletters"))
        assertTrue(AuthInputValidator.isValidSixDigitOtp("482910"))
        assertFalse(AuthInputValidator.isValidSixDigitOtp("12345"))
    }

    @Test
    fun otpSecurityTracker_enforcesCooldownExpiryAndRateLimits() {
        val tracker = OtpSecurityTracker()
        val phone = "+919876543210"
        val t0 = 1_000_000L

        assertEquals(RateLimitDecision.Allowed, tracker.canSendOtp(phone, t0))
        tracker.recordOtpSent(phone, t0)

        // Within 60s cooldown
        val cooldown = tracker.canSendOtp(phone, t0 + 15_000L)
        assertTrue(cooldown is RateLimitDecision.ResendCooldown)
        assertEquals(45, (cooldown as RateLimitDecision.ResendCooldown).secondsRemaining)

        // Verification allowed within window & <5 attempts
        assertEquals(OtpVerificationGate.Allowed, tracker.canAttemptVerification(t0, 0, t0 + 60_000L))
        // Verification fails on wrong attempts >= 5
        assertEquals(OtpVerificationGate.TooManyFailedAttempts, tracker.canAttemptVerification(t0, 5, t0 + 60_000L))
        // Verification fails after 5 min expiry (300s)
        assertEquals(OtpVerificationGate.Expired, tracker.canAttemptVerification(t0, 0, t0 + 301_000L))

        // Trigger 15-min sliding max-sends lockout (5 sends total)
        var t = t0
        repeat(4) {
            t += 65_000L
            assertEquals(RateLimitDecision.Allowed, tracker.canSendOtp(phone, t))
            tracker.recordOtpSent(phone, t)
        }
        val locked = tracker.canSendOtp(phone, t + 65_000L)
        assertTrue(locked is RateLimitDecision.TooManyRequests)
    }

    @Test
    fun fileExportHelper_formatsByteSizesAccurately() {
        assertEquals("512 B", FileExportHelper.formatBytes(512L))
        assertEquals("2.0 KB", FileExportHelper.formatBytes(2048L))
        assertEquals("1.5 MB", FileExportHelper.formatBytes(1572864L))
    }

    @Test
    fun oneClickWorkflow_hasExactSevenStagesAndDetectsTitleLanguages() {
        val steps = com.example.data.model.OneClickWorkflowStep.entries
        assertEquals(7, steps.size)
        assertEquals("Understanding your topic", steps[0].label)
        assertEquals("Writing the story", steps[1].label)
        assertEquals("Creating cinematic scenes", steps[2].label)
        assertEquals("Enhancing images", steps[3].label)
        assertEquals("Generating voice", steps[4].label)
        assertEquals("Rendering video", steps[5].label)
        assertEquals("Video ready", steps[6].label)

        val repo = com.example.data.remote.FirebaseAiRepository()
        assertEquals("Urdu", repo.detectTitleLanguage("جنگ صفین کا مکمل واقعہ"))
        assertEquals("Urdu", repo.detectTitleLanguage("اصحابِ کہف کا واقعہ"))
        assertEquals("Urdu (Roman / Script)", repo.detectTitleLanguage("Salahuddin Ayyubi ki zindagi"))
        assertEquals("English", repo.detectTitleLanguage("The Story of Prophet Musa (AS)"))
        assertEquals("Hindi", repo.detectTitleLanguage("पैगंबर मूसा का वाक़िया"))
    }

    @Test
    fun videoProviderEngine_preservesExplicitAnimeAndCartoonKeywords() {
        assertEquals(VideoStylePreset.ANIME, VideoProviderEngine.detectExplicitStyleKeywords("Salahuddin Ayyubi Anime Story"))
        assertEquals(VideoStylePreset.CARTOON, VideoProviderEngine.detectExplicitStyleKeywords("2D animation cartoon moral tale"))
        assertEquals(
            VideoStylePreset.ANIME,
            VideoProviderEngine.resolveEffectiveStyle("Anime story of Cordoba", VideoStylePreset.DOCUMENTARY)
        )
        assertEquals(
            VideoStylePreset.HISTORICAL,
            VideoProviderEngine.resolveEffectiveStyle("Battle of Badr", VideoStylePreset.HISTORICAL)
        )
        val composed = VideoProviderEngine.composeStyledVisualPrompt(
            baseVisualPrompt = "Ancient desert caravan at dawn",
            userPrompt = "Anime story of Cordoba",
            resolvedStyle = VideoStylePreset.ANIME,
            options = VideoCreativeOptions(stylePreset = VideoStylePreset.ANIME),
            sacredProtection = true
        )
        assertTrue(composed.contains("Anime", ignoreCase = true))
        assertTrue(composed.contains("Do NOT switch to live-action"))
    }

    @Test
    fun hadithApiService_parsesDirectLookupsAndExpandsHindiQueries() {
        val bukhari = HadithApiService.parseDirectHadithLookup("Explain Bukhari 2812 please")
        assertEquals("bukhari" to 2812, bukhari)

        val ahmad = HadithApiService.parseDirectHadithLookup("Musnad Ahmad #145")
        assertEquals("musnad_ahmad" to 145, ahmad)

        val hindiBukhari = HadithApiService.parseDirectHadithLookup("बुखारी 1")
        assertEquals("bukhari" to 1, hindiBukhari)

        val expanded = HadithApiService.expandSearchTermsWithHindiAssist("नमाज़ का वक़्त")
        assertTrue(expanded.contains("prayer"))
        assertTrue(expanded.contains("salah"))
    }


    @Test
    fun videoGenerationApiAndRepository_modelsAndEndpointsWorkCleanly() {
        val initResp = com.example.data.model.VideoGenerationInitResponse(
            jobId = "job_abc123",
            status = "PENDING",
            outputUrl = null
        )
        assertEquals("job_abc123", initResp.resolvedTaskId())
        assertEquals("", initResp.resolvedVideoUrl())

        val statusDone = com.example.data.model.VideoTaskStatusResponse(
            taskId = "job_abc123",
            status = "succeeded",
            output = listOf("https://cdn.example.com/final.mp4")
        )
        assertTrue(statusDone.isTerminalSuccess())
        assertFalse(statusDone.isTerminalFailure())
        assertEquals("https://cdn.example.com/final.mp4", statusDone.resolvedVideoUrl())

        val statusFailed = com.example.data.model.VideoTaskStatusResponse(status = "FAILED", error = "Timeout")
        assertTrue(statusFailed.isTerminalFailure())

        val api = com.example.data.remote.VideoGenerationApiService.create("https://api.example.com/v1/generations")
        assertNotNull(api)
        assertEquals(
            "https://api.example.com/v1/generations",
            com.example.data.repository.VideoRepository.resolveSubmitUrl("https://api.example.com/v1")
        )
        assertEquals(
            "https://api.example.com/v1/videos",
            com.example.data.repository.VideoRepository.resolveSubmitUrl("https://api.example.com/v1/videos/")
        )

        assertFalse(com.example.data.local.ProviderPreferencesStore.isRealApiKey(""))
        assertFalse(com.example.data.local.ProviderPreferencesStore.isRealApiKey("OPENAI_API_KEY_UNCONFIGURED"))
        assertTrue(com.example.data.local.ProviderPreferencesStore.isRealApiKey("sk-test-12345"))
    }
}
