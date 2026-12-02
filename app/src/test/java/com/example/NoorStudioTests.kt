package com.example

import android.content.Context
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.test.core.app.ApplicationProvider
import com.example.auth.AuthScreen
import com.example.auth.DEFAULT_INDIA_DIAL_CODE
import com.example.auth.MobileLoginCard
import com.example.media.VoiceAndAudioEngine
import com.example.ui.components.FactWarningNotice
import com.example.ui.theme.NoorStudioTheme
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class NoorStudioTests {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun wavMixer_generatesValidRiffWaveFile() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val engine = VoiceAndAudioEngine(context)
        val result = engine.generateAmbientMusicOrMix(
            presetName = "Tranquil Maqam Pad",
            durationSec = 3,
            voiceFilePath = null,
            voiceVolume = 1.0f,
            musicVolume = 0.5f,
            fadeInSec = 0.5f,
            fadeOutSec = 0.5f,
            trimStartSec = 0f,
            trimEndSec = 0f
        )
        assertTrue(result.isSuccess)
        val wavFile = result.getOrThrow()
        assertTrue(wavFile.exists())
        assertTrue(wavFile.length() > 44L)
        val bytes = wavFile.readBytes()
        assertEquals("RIFF", String(bytes, 0, 4, Charsets.US_ASCII))
        assertEquals("WAVE", String(bytes, 8, 4, Charsets.US_ASCII))
        wavFile.delete()
        engine.release()
    }

    @Test
    fun authScreen_rendersGoogleSignInButtonAndHeadline() {
        composeRule.setContent {
            NoorStudioTheme(darkTheme = true) {
                AuthScreen(onAuthSuccess = {})
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Islamic Knowledge, Research & AI Media Studio").assertIsDisplayed()
        composeRule.onNodeWithTag("google_sign_in_button").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun authScreen_rendersInLightThemeMode() {
        composeRule.setContent {
            NoorStudioTheme(darkTheme = false) {
                AuthScreen(onAuthSuccess = {})
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("ISLAMIC STUDIO AI").assertIsDisplayed()
        composeRule.onNodeWithTag("google_sign_in_button").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun authScreen_rendersMobileOtpDefaultsAndSwitchesToEmailModes() {
        composeRule.setContent {
            NoorStudioTheme(darkTheme = true) {
                AuthScreen(onAuthSuccess = {})
            }
        }
        composeRule.waitForIdle()
        // Default Mobile OTP tab with +91 India selector & Send OTP button + Google Sign-In
        composeRule.onNodeWithTag("auth_tab_mobile").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("country_code_selector").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("🇮🇳 +91").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("mobile_phone_input").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("send_otp_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("google_sign_in_button").performScrollTo().assertIsDisplayed()

        // Invalid phone entry displays inline validation error without faking OTP send
        composeRule.onNodeWithTag("mobile_phone_input").performScrollTo().performTextInput("123")
        composeRule.onNodeWithTag("send_otp_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Enter a valid India mobile number (10 digits).").performScrollTo().assertIsDisplayed()

        // Switch to Email tab -> Password Sign In, Create Account, Email Link OTP, Forgot Password
        composeRule.onNodeWithTag("auth_tab_email").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("email_submode_signin").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("email_submode_signup").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("email_submode_link").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("email_input").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("password_input").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("forgot_password_button").performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithTag("email_submode_link").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("send_email_link_button").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun mobileLoginCard_rendersOtpVerificationAndResendCountdownState() {
        composeRule.setContent {
            NoorStudioTheme(darkTheme = true) {
                MobileLoginCard(
                    selectedCountry = DEFAULT_INDIA_DIAL_CODE,
                    phoneInput = "9876543210",
                    otpCode = "123456",
                    isOtpStepActive = true,
                    sentPhoneE164 = "+919876543210",
                    resendSecondsRemaining = 42,
                    expirySecondsRemaining = 285,
                    remainingAttempts = 4,
                    isLoading = false,
                    onSelectCountry = {},
                    onPhoneChange = {},
                    onSendOtp = {},
                    onOtpChange = {},
                    onVerifyOtp = {},
                    onResendOtp = {},
                    onChangePhoneNumber = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("SMS OTP sent to +919876543210").assertIsDisplayed()
        composeRule.onNodeWithTag("otp_code_input").assertIsDisplayed()
        composeRule.onNodeWithTag("verify_otp_button").assertIsDisplayed()
        composeRule.onNodeWithText("Resend OTP in 42s").assertIsDisplayed()
        composeRule.onNodeWithTag("resend_otp_button").assertIsNotEnabled()
    }

    @Test
    fun accountSecurityScreen_rendersProfileMethodsAndProtections() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val authVm = com.example.ui.viewmodel.AuthViewModel(context.applicationContext)
        composeRule.setContent {
            NoorStudioTheme(darkTheme = true) {
                com.example.ui.screens.AccountSecurityScreen(authVm = authVm)
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("User Profile & Verified Identity").assertIsDisplayed()
        composeRule.onNodeWithTag("account_security_list")
            .performScrollToNode(androidx.compose.ui.test.hasText("Connected Login Methods (0)"))
        composeRule.onNodeWithText("Connected Login Methods (0)").assertIsDisplayed()
        composeRule.onNodeWithTag("account_security_list")
            .performScrollToNode(androidx.compose.ui.test.hasTestTag("security_manage_phone_button"))
        composeRule.onNodeWithTag("security_manage_phone_button").assertIsDisplayed()
        composeRule.onNodeWithTag("account_security_list")
            .performScrollToNode(androidx.compose.ui.test.hasTestTag("security_manage_email_button"))
        composeRule.onNodeWithTag("security_manage_email_button").assertIsDisplayed()
        composeRule.onNodeWithTag("account_security_list")
            .performTouchInput { swipeUp() }
        composeRule.onNodeWithTag("security_manage_google_button").assertIsDisplayed()
        composeRule.onNodeWithTag("account_security_list")
            .performTouchInput { swipeUp() }
        composeRule.onNodeWithTag("security_sign_out_button").assertIsDisplayed()
    }

    @Test
    fun mapFirebaseAuthError_providesActionableMessages() {
        val disabled = com.google.firebase.auth.FirebaseAuthException("ERROR_OPERATION_NOT_ALLOWED", "disabled")
        assertTrue(com.example.auth.AuthInputValidator.mapFirebaseAuthError(disabled).contains("Firebase Console"))

        val invalidCred = com.google.firebase.auth.FirebaseAuthInvalidCredentialsException("ERROR_SESSION_EXPIRED", "SESSION_EXPIRED")
        assertTrue(com.example.auth.AuthInputValidator.mapFirebaseAuthError(invalidCred).contains("expired"))

        val collision = com.google.firebase.auth.FirebaseAuthUserCollisionException("ERROR_CREDENTIAL_ALREADY_IN_USE", "in use")
        assertTrue(com.example.auth.AuthInputValidator.mapFirebaseAuthError(collision).contains("never merged automatically"))
    }

    @Test
    fun factWarningNotice_displaysEducationalDisclaimer() {
        composeRule.setContent {
            NoorStudioTheme {
                FactWarningNotice(text = "Educational & research aid only — not a formal fatwa.")
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Educational & research aid only — not a formal fatwa.").assertIsDisplayed()
    }

    @Test
    fun imageEnhancerEngine_upscalesAndEnhancesBitmapToTargetDimensions() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val sourceBmp = android.graphics.Bitmap.createBitmap(640, 360, android.graphics.Bitmap.Config.ARGB_8888)
        sourceBmp.eraseColor(android.graphics.Color.rgb(90, 75, 55))
        val sourceFile = com.example.core.FileExportHelper.saveBitmapPng(context, sourceBmp, "test_raw_scene")
        sourceBmp.recycle()

        val enhancer = com.example.media.ImageEnhancerEngine(context)
        val result = enhancer.enhanceSceneImage(
            sourceFile = sourceFile,
            targetWidth = 1280,
            targetHeight = 720,
            lightingMoodLabel = "DESERT_AMBER",
            prefix = "test_enh"
        )
        assertTrue(result.isSuccess)
        val enhanced = result.getOrThrow()
        assertEquals(1280, enhanced.width)
        assertEquals(720, enhanced.height)
        assertTrue(enhanced.file.exists() && enhanced.file.length() > 0L)
        assertTrue(enhanced.opsApplied.any { it.contains("Upscale") })

        sourceFile.delete()
        enhanced.file.delete()
    }

    @Test
    fun voiceEngine_composesUnifiedTimelineWavFromClipsAndMeasuresDuration() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val engine = VoiceAndAudioEngine(context)
        val clipWav = engine.generateAmbientMusicOrMix(
            presetName = "Dawn Horizon Ambient",
            durationSec = 3,
            voiceFilePath = null,
            voiceVolume = 1.0f,
            musicVolume = 0.5f,
            fadeInSec = 0.2f,
            fadeOutSec = 0.2f,
            trimStartSec = 0f,
            trimEndSec = 0f
        ).getOrThrow()

        val clipDur = engine.readWavDurationSec(clipWav)
        assertTrue(clipDur in 2.8f..3.2f)

        val composed = engine.composeTimelineAudioWav(
            clips = listOf(com.example.media.TimelineAudioClip(clipWav, startSec = 1.0f, durationSec = 3.0f)),
            totalDurationSec = 6.0f,
            moodPreset = "Desert Wind Drone"
        ).getOrThrow()

        val composedDur = engine.readWavDurationSec(composed)
        assertTrue(composedDur in 5.8f..6.2f)
        clipWav.delete()
        composed.delete()
        engine.release()
    }

    @Test
    fun oneClickAiVideoScreen_showsSingleTitleInputAndZeroPromptClutter() {
        var submittedTitle = ""
        var submittedRatio = ""
        composeRule.setContent {
            NoorStudioTheme(darkTheme = true) {
                com.example.ui.screens.AiVideoStudioScreenContent(
                    oneClickState = com.example.data.model.OneClickVideoState(),
                    sacredProtectionEnabled = true,
                    recentVideos = emptyList(),
                    onCreateVideo = { t, r ->
                        submittedTitle = t
                        submittedRatio = r
                    },
                    onRetryStep = {},
                    onCancel = {},
                    onReset = {},
                    onDownloadVideo = { _, _ -> }
                )
            }
        }
        composeRule.waitForIdle()

        // Single title input + example chips + create button present
        composeRule.onNodeWithTag("one_click_title_input").assertIsDisplayed()
        composeRule.onNodeWithTag("example_title_chip_2").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("create_cinematic_video_button").performScrollTo().performClick()
        assertEquals("اصحابِ کہف کا واقعہ", submittedTitle)
        assertEquals("16:9", submittedRatio)

        // Legacy multi-prompt fields MUST be absent
        composeRule.onNodeWithTag("enhance_prompt_button").assertDoesNotExist()
        composeRule.onNodeWithTag("add_scene_button").assertDoesNotExist()
        composeRule.onNodeWithTag("render_mp4_button").assertDoesNotExist()
    }

    @Test
    fun oneClickAiVideoScreen_rendersAllSevenProgressStagesAndCancelRetryActions() {
        val state = com.example.data.model.OneClickVideoState(
            isRunning = true,
            activeTitle = "جنگ صفین کا مکمل واقعہ",
            detectedLanguage = "Urdu",
            currentStep = com.example.data.model.OneClickWorkflowStep.ENHANCING_IMAGES,
            completedSteps = setOf(
                com.example.data.model.OneClickWorkflowStep.UNDERSTANDING_TOPIC,
                com.example.data.model.OneClickWorkflowStep.WRITING_STORY,
                com.example.data.model.OneClickWorkflowStep.CREATING_SCENES
            ),
            overallProgress = 0.62f,
            statusDetail = "Enhancing scenes (4/7)...",
            completedScenesCount = 7,
            totalScenesCount = 7
        )
        composeRule.setContent {
            NoorStudioTheme(darkTheme = true) {
                com.example.ui.screens.AiVideoStudioScreenContent(
                    oneClickState = state,
                    sacredProtectionEnabled = true,
                    recentVideos = emptyList(),
                    onCreateVideo = { _, _ -> },
                    onRetryStep = {},
                    onCancel = {},
                    onReset = {},
                    onDownloadVideo = { _, _ -> }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("one_click_video_list")
            .performScrollToNode(androidx.compose.ui.test.hasTestTag("one_click_progress_card"))
        composeRule.onNodeWithTag("one_click_progress_card").assertIsDisplayed()
        composeRule.onNodeWithText("Understanding your topic").assertIsDisplayed()
        composeRule.onNodeWithText("Writing the story").assertIsDisplayed()
        composeRule.onNodeWithText("Creating cinematic scenes").assertIsDisplayed()
        composeRule.onNodeWithText("Enhancing images").assertIsDisplayed()
        composeRule.onNodeWithText("Generating voice").assertIsDisplayed()
        composeRule.onNodeWithText("Rendering video").assertIsDisplayed()
        composeRule.onNodeWithText("Video ready").assertIsDisplayed()
        composeRule.onNodeWithTag("one_click_video_list").performTouchInput { swipeUp() }
        composeRule.onNodeWithTag("cancel_one_click_video_button").assertIsDisplayed()
    }

    @Test
    fun islamicAiAssistantScreen_rendersHeaderModelsAndComposer() {
        var sentPrompt = ""
        composeRule.setContent {
            NoorStudioTheme(darkTheme = true) {
                com.example.ui.screens.IslamicAiAssistantScreenContent(
                    selectedModel = "gpt-4o-mini",
                    isOpenAiConnected = false,
                    conversations = emptyList(),
                    activeConversationId = null,
                    messages = emptyList(),
                    isSending = false,
                    isListening = false,
                    onSelectModel = {},
                    onNewChat = {},
                    onSelectConversation = {},
                    onDeleteConversation = {},
                    onClearChat = {},
                    onSendMessage = { prompt, _, _ -> sentPrompt = prompt },
                    onSpeakMessage = {},
                    onOpenProviders = {},
                    onRequestDictation = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("ISLAMIC STUDIO AI ASSISTANT").assertIsDisplayed()
        composeRule.onNodeWithTag("ai_model_chip_gpt-4o").assertIsDisplayed()
        composeRule.onNodeWithTag("ai_new_chat_button").assertIsDisplayed()
        composeRule.onNodeWithTag("ai_mic_button").assertIsDisplayed()
        composeRule.onNodeWithTag("ai_attach_file_button").assertIsDisplayed()
        composeRule.onNodeWithTag("ai_prompt_input").performTextInput("Explain Bukhari 2812")
        composeRule.onNodeWithTag("ai_send_button").performClick()
        composeRule.waitForIdle()
        assertEquals("Explain Bukhari 2812", sentPrompt)
    }

    @Test
    fun voiceStudioScreen_displaysUnlimitedProfilesWithoutCapAndSupportsSearch() {
        val unlimitedProfiles = (1..15).map { idx ->
            com.example.data.model.VoiceProfile(
                id = "vp_$idx",
                name = "Narrator Voice #$idx",
                language = if (idx % 2 == 0) "Urdu" else "English",
                category = "Documentary"
            )
        }
        composeRule.setContent {
            NoorStudioTheme(darkTheme = true) {
                com.example.ui.screens.VoiceStudioScreenContent(
                    voiceProfiles = unlimitedProfiles,
                    voiceAssets = emptyList(),
                    isPlayingAudio = false,
                    isElevenConfigured = false,
                    externalVoices = emptyList(),
                    onSaveVoiceProfile = {},
                    onRenameVoiceProfile = { _, _ -> },
                    onDeleteVoiceProfile = {},
                    onPreviewVoiceProfile = { _, _ -> },
                    onPreviewTts = { _, _, _, _ -> },
                    onSynthesizeAndSaveWav = { _, _, _, _, _ -> },
                    onRegisterUploadedAudio = { _, _, _ -> },
                    onLoadElevenLabsVoices = {},
                    onSynthesizeExternalVoice = { _, _, _ -> },
                    onToggleAudioPlayback = {},
                    onShareFile = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Voice Library (15 Saved • Unlimited)").assertIsDisplayed()
        composeRule.onNodeWithTag("voice_search_input").performTextInput("Narrator Voice #15")
        composeRule.waitForIdle()
        // Both the search input and the filtered profile card show "Narrator Voice #15"
        composeRule.onAllNodesWithText("Narrator Voice #15").assertCountEquals(2)
    }

    @Test
    fun aiVideoStudioScreen_showsVoiceSelectionDialogWhenUnselected() {
        var submittedAllowWithoutVoice = false
        composeRule.setContent {
            NoorStudioTheme(darkTheme = true) {
                com.example.ui.screens.AiVideoStudioScreenContent(
                    oneClickState = com.example.data.model.OneClickVideoState(),
                    sacredProtectionEnabled = true,
                    recentVideos = emptyList(),
                    onCreateVideo = { _, _ -> },
                    onRetryStep = {},
                    onCancel = {},
                    onReset = {},
                    onDownloadVideo = { _, _ -> },
                    onCreateVideoWithOptions = { _, _, opts ->
                        submittedAllowWithoutVoice = opts.allowWithoutVoice
                    },
                    requireVoiceConfirmationWhenUnselected = true
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("one_click_title_input").performTextInput("Anime Story of Andalus")
        composeRule.onNodeWithTag("create_cinematic_video_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Select Narration Voice?").assertIsDisplayed()
        composeRule.onNodeWithTag("dialog_create_without_voice_button").performClick()
        composeRule.waitForIdle()
        assertTrue(submittedAllowWithoutVoice)
    }

    @Test
    fun videoEditorScreen_rendersProTabsColorShadeAndExportButton() {
        val sampleProject = com.example.data.model.StudioProject(
            id = "proj_test_1",
            title = "Islamic Architecture Documentary",
            aspectRatio = "16:9",
            resolution = "1080p",
            fps = 30L
        )
        val sampleScene = com.example.data.model.ProjectScene(
            id = "scene_1",
            projectId = "proj_test_1",
            title = "Scene 1",
            orderIndex = 0L,
            durationSec = 6L,
            subtitleText = "Peace be upon Cordoba"
        )
        composeRule.setContent {
            NoorStudioTheme(darkTheme = true) {
                com.example.ui.screens.VideoEditorScreenContent(
                    projects = listOf(sampleProject),
                    activeProject = sampleProject,
                    scenes = listOf(sampleScene),
                    renderState = com.example.ui.viewmodel.RenderProgressState(),
                    voiceProfiles = emptyList(),
                    canUndo = false,
                    canRedo = false,
                    onSelectProject = {},
                    onCreateQuickTimeline = {},
                    onUndo = {},
                    onRedo = {},
                    onAddBlankClip = {},
                    onInsertUploadedMedia = { _, _, _, _ -> },
                    onSaveScene = {},
                    onReorderScene = { _, _ -> },
                    onDuplicateScene = {},
                    onSplitScene = {},
                    onRegenerateScene = {},
                    onDeleteScene = {},
                    onReRenderExport = { _, _, _, _, _, _, _, _, _, _, _ -> },
                    onCancelRender = {},
                    onSaveCopyToDownloads = { _, _ -> },
                    onShareFile = {},
                    onNavigateToVideoStudio = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Pro Video Editing Studio").assertIsDisplayed()
        composeRule.onNodeWithTag("editor_insert_media_button").assertIsDisplayed()
        composeRule.onNodeWithTag("pro_video_editor_list").performScrollToNode(hasTestTag("editor_tab_1"))
        composeRule.onNodeWithTag("editor_tab_1").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("pro_video_editor_list").performScrollToNode(hasTestTag("editor_shade_GOLDEN"))
        composeRule.onNodeWithTag("editor_shade_GOLDEN").assertIsDisplayed()
        composeRule.onNodeWithTag("pro_video_editor_list").performScrollToNode(hasTestTag("editor_tab_4"))
        composeRule.onNodeWithTag("editor_tab_4").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("pro_video_editor_list").performScrollToNode(hasTestTag("editor_export_mp4_button"))
        composeRule.onNodeWithTag("editor_export_mp4_button").assertIsDisplayed()
    }

    @Test
    fun colorGradeAndSubtitleConfigs_roundTripJsonAndBuildValidColorMatrix() {
        assertEquals(10, com.example.data.model.ColorShadePreset.entries.size)
        val golden = com.example.data.model.ColorGradeConfig.forPreset(com.example.data.model.ColorShadePreset.GOLDEN)
        val parsed = com.example.data.model.ColorGradeConfig.fromJson(golden.toJsonString())
        assertEquals("Golden", parsed.presetName)
        assertEquals(golden.temperature, parsed.temperature, 0.01f)

        val neutralMatrix = com.example.media.VideoCompilerEngine.buildColorMatrixArray(com.example.data.model.ColorGradeConfig())
        assertEquals(20, neutralMatrix.size)
        assertEquals(1.0f, neutralMatrix[0], 0.01f)
        assertEquals(1.0f, neutralMatrix[6], 0.01f)
        assertEquals(1.0f, neutralMatrix[12], 0.01f)

        val warmMatrix = com.example.media.VideoCompilerEngine.buildColorMatrixArray(golden)
        assertTrue(warmMatrix[0] > warmMatrix[12])

        val subStyle = com.example.data.model.SubtitleStyleConfig(
            fontFamily = "SERIF",
            fontSizeSp = 30f,
            position = "TOP",
            outlineEnabled = false,
            shadowEnabled = true
        )
        val parsedSub = com.example.data.model.SubtitleStyleConfig.fromJson(subStyle.toJsonString())
        assertEquals("SERIF", parsedSub.fontFamily)
        assertEquals(30f, parsedSub.fontSizeSp, 0.1f)
        assertEquals("TOP", parsedSub.position)
        assertFalse(parsedSub.outlineEnabled)
    }

    @Test
    fun openAiGptService_buildsValidStructuredPayload() {
        val history = listOf(
            com.example.data.model.AiChatMessageDoc(role = "USER", content = "Assalamu Alaikum"),
            com.example.data.model.AiChatMessageDoc(role = "ASSISTANT", content = "Wa Alaikum Assalam")
        )
        val json = com.example.data.remote.OpenAiGptService.buildChatRequestPayload(
            modelId = "gpt-4o",
            systemPrompt = "You are a scholarly Islamic assistant.",
            history = history,
            userPrompt = "Quote Bukhari 2812",
            maxTokens = 1500
        )
        assertEquals("gpt-4o", json.getString("model"))
        val msgs = json.getJSONArray("messages")
        assertEquals(4, msgs.length())
        assertEquals("system", msgs.getJSONObject(0).getString("role"))
        assertEquals("user", msgs.getJSONObject(1).getString("role"))
        assertEquals("assistant", msgs.getJSONObject(2).getString("role"))
        assertEquals("Quote Bukhari 2812", msgs.getJSONObject(3).getString("content"))
    }
}
