package com.example

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.accessibility.AccessibilityInputGuard
import com.example.accessibility.FloatingVoiceAccessibilityService
import com.example.core.AppStringsProvider
import com.example.core.UiLanguage
import com.example.database.AutoPenDatabase
import com.example.database.NoteEntity
import com.example.export.AutoPenExportEngine
import com.example.export.ExportFormat
import com.example.speech.TranscriptSegment
import com.example.styles.BuiltInStyles
import kotlinx.coroutines.runBlocking
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import com.example.cloud.DecryptedNotePayload
import com.example.database.CloudTombstoneEntity
import com.example.security.E2eeCryptoEngine
import com.example.ui.screens.KochNoirLockScreen
import com.example.ui.theme.AutoPenTheme
import org.junit.Rule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AutoPenRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `app name multilingual strings and floating accessibility service resolve cleanly`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("Cough-n-Noir", context.getString(R.string.app_name))
        assertEquals("Нататкі", AppStringsProvider.forLanguage(UiLanguage.BE).navLibrary)
        assertEquals("Нотатки", AppStringsProvider.forLanguage(UiLanguage.UK).navLibrary)
        assertEquals("Studio", AppStringsProvider.forLanguage(UiLanguage.EN).navStudio)
        assertEquals("Biblioteka", AppStringsProvider.forLanguage(UiLanguage.PL).navLibrary)
        assertEquals("Студия", AppStringsProvider.forLanguage(UiLanguage.RU).navStudio)
        assertEquals(
            listOf("System", "Беларуская", "Украiнская", "English", "Polski", "Русский"),
            UiLanguage.entries.map { it.displayName }
        )
        assertEquals(
            listOf("AUTO", "BE", "UK", "EN", "PL", "RU"),
            com.example.core.SpeechLanguage.entries.map { it.shortCode }
        )

        // Verify all new banner, backdrop, and Vnutryanka seal drawables resolve cleanly
        assertNotNull(context.getDrawable(R.drawable.banner_jemma_hud))
        assertNotNull(context.getDrawable(R.drawable.banner_jemma_noir))
        assertNotNull(context.getDrawable(R.drawable.backdrop_wet_concrete))
        assertNotNull(context.getDrawable(R.drawable.backdrop_asphalt))
        assertNotNull(context.getDrawable(R.drawable.backdrop_winter_night))
        assertNotNull(context.getDrawable(R.drawable.ic_vnutryanka_seal))

        val svcInfo = context.packageManager.getServiceInfo(
            ComponentName(context, FloatingVoiceAccessibilityService::class.java),
            PackageManager.GET_META_DATA
        )
        assertNotNull(svcInfo)
        assertEquals("android.permission.BIND_ACCESSIBILITY_SERVICE", svcInfo.permission)
        assertFalse(AccessibilityInputGuard.isAccessibilityServiceEnabled(context))
    }

    @Test
    fun `room database cloud tombstones payload codec and export engine work cleanly`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AutoPenDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            db.styleDao().upsertAll(BuiltInStyles.all)
            assertEquals(27, db.styleDao().getAllStylesOnce().size)

            val noteId = db.noteDao().insert(
                NoteEntity(
                    title = "Тест Jemma",
                    originalTranscript = "Надо проверить сборку Jemma",
                    processedText = "1. Проверить сборку Jemma.",
                    folder = "Projects",
                    tagsCsv = "jemma,android",
                    cloudId = "cloud-test-uuid-1"
                )
            )
            val hits = db.noteDao().searchNotes("Jemma")
            assertEquals(1, hits.size)
            assertEquals(noteId, hits.first().id)

            // Test Android E2EE roundtrip with DecryptedNotePayload
            val e2ee = E2eeCryptoEngine()
            val payload = DecryptedNotePayload(
                title = hits.first().title,
                originalTranscript = hits.first().originalTranscript,
                processedText = hits.first().processedText,
                folder = hits.first().folder,
                tagsCsv = hits.first().tagsCsv,
                styleId = hits.first().styleId,
                sourceLanguage = hits.first().sourceLanguage,
                targetLanguage = hits.first().targetLanguage,
                modelUsed = hits.first().modelUsed,
                providerId = hits.first().providerId,
                isFavorite = false,
                isPinned = false,
                isArchived = false,
                isTrashed = false,
                durationMs = 0L,
                segmentsJson = "[]",
                sourceNoteIdsCsv = "",
                createdAt = hits.first().createdAt,
                updatedAt = hits.first().updatedAt
            )
            val artifacts = e2ee.createVaultArtifacts("uid-123", "workshop-key".toCharArray())
            val key = e2ee.importKeyBase64(artifacts.derivedKeyBase64)
            val cipher = e2ee.encryptString(payload.toJsonString(), key, E2eeCryptoEngine.noteAad("uid-123", "cloud-test-uuid-1"))
            val decoded = DecryptedNotePayload.fromJsonString(
                e2ee.decryptString(cipher, key, E2eeCryptoEngine.noteAad("uid-123", "cloud-test-uuid-1"))
            )
            assertEquals("Тест Jemma", decoded.title)
            assertEquals("1. Проверить сборку Jemma.", decoded.processedText)

            // Cloud tombstone DAO check
            db.cloudTombstoneDao().upsert(CloudTombstoneEntity("cloud-test-uuid-1", 123456L))
            assertEquals(1, db.cloudTombstoneDao().getTombstonesOnce().size)
            db.cloudTombstoneDao().deleteByCloudId("cloud-test-uuid-1")
            assertEquals(0, db.cloudTombstoneDao().getTombstonesOnce().size)

            val exporter = AutoPenExportEngine(context, db.noteDao(), db.styleDao(), db.dictionaryDao())
            val mdFile = exporter.exportNotes(hits, ExportFormat.MARKDOWN)
            assertTrue(mdFile.exists())
            assertTrue(mdFile.readText().contains("Тест Jemma"))

            val docxFile = exporter.exportNotes(hits, ExportFormat.DOCX)
            assertTrue(docxFile.exists())
            assertTrue(docxFile.length() > 100L)

            val segs = listOf(
                TranscriptSegment(0L, 1800L, "Первая фраза"),
                TranscriptSegment(1900L, 4200L, "Вторая фраза")
            )
            val jsonSegs = TranscriptSegment.listToJson(segs)
            assertEquals(segs, TranscriptSegment.listFromJson(jsonSegs))

            val timedNote = hits.first().copy(segmentsJson = jsonSegs)
            val srtFile = exporter.exportNotes(listOf(timedNote), ExportFormat.SRT)
            val srtText = srtFile.readText()
            assertTrue(srtText.contains("00:00:00,000 --> 00:00:01,800"))
            assertTrue(srtText.contains("Вторая фраза"))
        } finally {
            db.close()
        }
    }

    @Test
    fun `lock screen renders Cough-n-Noir branding biometric action and verifies 4-digit PIN entry`() {
        var verifiedPin = ""
        var biometricClicked = false
        composeRule.setContent {
            AutoPenTheme {
                KochNoirLockScreen(
                    isDefaultPin = true,
                    autoTriggerBiometric = false,
                    biometricAvailable = true,
                    biometricStatus = com.example.security.BiometricAvailability.AVAILABLE,
                    onVerifyPin = { pin ->
                        verifiedPin = pin
                        pin == "1111"
                    },
                    onRequestBiometric = { biometricClicked = true }
                )
            }
        }

        composeRule.onNodeWithText("Cough-n-Noir защищён").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Стандартный ПИН-код: 1111").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("lock_biometric_action").performScrollTo().performClick()
        assertTrue(biometricClicked)
        repeat(4) {
            composeRule.onNodeWithTag("pin_key_1").performScrollTo().performClick()
        }
        assertEquals("1111", verifiedPin)
        composeRule.onNodeWithText("Идея и концепция: Ирвин Эрвестский").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Внутрянка WorkShop est. 2026").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `auth screen renders Cough-n-Noir branding and Google Sign-In button`() {
        composeRule.setContent {
            AutoPenTheme {
                com.example.ui.screens.CoughNoirAuthScreen(
                    autoSigningIn = false,
                    onAuthSuccess = {}
                )
            }
        }

        composeRule.onNodeWithText("Cough-n-Noir").assertIsDisplayed()
        composeRule.onNodeWithTag("google_sign_in_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Идея и концепция: Ирвин Эрвестский").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Внутрянка WorkShop est. 2026").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `settings screen shows section quick links and scroll-top buttons`() {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val vm = com.example.ui.AutoPenViewModel(app)
        val strings = AppStringsProvider.forLanguage(UiLanguage.RU)

        composeRule.setContent {
            AutoPenTheme {
                com.example.ui.screens.SettingsScreen(
                    viewModel = vm,
                    strings = strings
                )
            }
        }

        composeRule.onNodeWithTag("settings_header_scroll_top").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_jemma_hero_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_share_apk_button").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_quick_nav_tiles").assertIsDisplayed()
        composeRule.onNodeWithTag("quick_nav_models_catalog").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_link_dict").assertDoesNotExist()

        // Verify quick nav tiles are displayed
        composeRule.onNodeWithTag("settings_link_theme").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_link_cloud").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_link_ai").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_link_models").assertIsDisplayed()

        // Jump to models section and verify open catalog button
        composeRule.onNodeWithTag("settings_link_models").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_lazy_column").performScrollToNode(hasTestTag("open_models_catalog_btn"))
        composeRule.onNodeWithTag("open_models_catalog_btn").assertIsDisplayed()

        // Jump to bottom Language section, confirm its section "в.верх" button works
        composeRule.onNodeWithTag("settings_lazy_column").performScrollToNode(hasTestTag("settings_top_btn_language"))
        composeRule.onNodeWithTag("settings_top_btn_language").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_top_btn_language").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_lazy_column").performScrollToNode(hasTestTag("settings_jemma_hero_banner"))
        composeRule.onNodeWithTag("settings_jemma_hero_banner").assertIsDisplayed()
    }

    @Test
    fun `models catalog screen renders hardware profile specs download links and category filters`() {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val vm = com.example.ui.AutoPenViewModel(app)
        val strings = AppStringsProvider.forLanguage(UiLanguage.RU)
        var backClicked = false

        composeRule.setContent {
            AutoPenTheme {
                com.example.ui.screens.ModelsCatalogScreen(
                    viewModel = vm,
                    strings = strings,
                    onBack = { backClicked = true }
                )
            }
        }

        composeRule.onNodeWithTag("models_catalog_list").assertIsDisplayed()
        composeRule.onNodeWithTag("hardware_profile_card").assertIsDisplayed()
        composeRule.onNodeWithTag("catalog_import_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("models_cat_stt").assertIsDisplayed()
        composeRule.onNodeWithTag("models_cat_llm").assertIsDisplayed()

        composeRule.onNodeWithTag("models_catalog_list").performScrollToNode(hasTestTag("model_card_whisper_base"))
        composeRule.onNodeWithTag("model_card_whisper_base").assertIsDisplayed()
        composeRule.onNodeWithTag("download_btn_whisper_base").assertIsDisplayed()
        composeRule.onNodeWithTag("copy_link_whisper_base").assertIsDisplayed()

        composeRule.onNodeWithTag("models_catalog_list").performScrollToNode(hasTestTag("model_card_qwen25_15b_q4km"))
        composeRule.onNodeWithTag("model_card_qwen25_15b_q4km").assertIsDisplayed()

        composeRule.onNodeWithTag("models_catalog_list").performScrollToNode(hasTestTag("termux_guide_card"))
        composeRule.onNodeWithTag("termux_guide_card").assertIsDisplayed()

        composeRule.onNodeWithTag("models_catalog_back_button").performClick()
        assertTrue(backClicked)
    }

    @Test
    fun `high-res texture drawables and theme picker dialog work with glassmorphism`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        listOf(
            R.drawable.backdrop_wet_concrete,
            R.drawable.backdrop_asphalt,
            R.drawable.backdrop_winter_night
        ).forEach { resId ->
            val opts = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
            android.graphics.BitmapFactory.decodeResource(context.resources, resId, opts)
            assertTrue("Expected high-res width >= 1080 for $resId, got ${opts.outWidth}", opts.outWidth >= 1080)
            assertTrue("Expected high-res height >= 1920 for $resId, got ${opts.outHeight}", opts.outHeight >= 1920)
        }

        var selectedStyle = com.example.core.DesignStyle.OBSIDIAN_NEON
        var selectedPalette: String? = null
        var selectedBackdrop = com.example.core.BackdropKind.WINTER_GLASS
        var blurDp = 18f

        assertEquals(null, com.example.ui.components.backdropDrawableRes(com.example.core.BackdropKind.NONE))
        assertEquals(R.drawable.backdrop_wet_concrete, com.example.ui.components.backdropDrawableRes(com.example.core.BackdropKind.WET_CONCRETE))
        assertEquals(R.drawable.backdrop_asphalt, com.example.ui.components.backdropDrawableRes(com.example.core.BackdropKind.ASPHALT))
        assertEquals(R.drawable.backdrop_winter_night, com.example.ui.components.backdropDrawableRes(com.example.core.BackdropKind.WINTER_GLASS))

        composeRule.setContent {
            val settings = com.example.settings.AutoPenSettings(
                designStyle = selectedStyle,
                chromePaletteId = selectedPalette,
                selectedBackdrop = selectedBackdrop,
                liquidGlassBlurDp = blurDp
            )
            AutoPenTheme(
                designStyle = selectedStyle,
                chromePaletteId = selectedPalette,
                liquidGlassActive = true,
                liquidGlassBlurDp = blurDp
            ) {
                com.example.ui.components.KochNoirBackdropLayer(
                    backdrop = selectedBackdrop,
                    themeMode = com.example.core.ThemeMode.DARK,
                    glassOpacity = 0.76f,
                    glassBlurDp = blurDp
                ) {
                    com.example.ui.components.ThemePickerDialog(
                        settings = settings,
                        onSelectDesignStyle = { selectedStyle = it },
                        onSelectThemeMode = {},
                        onSelectChromePalette = { selectedPalette = it },
                        onSelectBackdrop = { selectedBackdrop = it },
                        onChangeGlassOpacity = {},
                        onChangeGlassBlurDp = { blurDp = it },
                        onSelectLayoutMode = {},
                        onDismiss = {}
                    )
                }
            }
        }

        composeRule.onNodeWithTag("theme_picker_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("theme_picker_list")
            .performScrollToNode(hasTestTag("design_style_brutalist"))
        composeRule.onNodeWithTag("design_style_brutalist").performClick()
        assertEquals(com.example.core.DesignStyle.BRUTALIST, selectedStyle)

        composeRule.onNodeWithTag("theme_picker_list")
            .performScrollToNode(hasTestTag("chrome_palette_royal_cerulean"))
        composeRule.onNodeWithTag("chrome_palette_royal_cerulean").performClick()
        assertEquals("royal_cerulean", selectedPalette)

        composeRule.onNodeWithTag("theme_picker_list")
            .performScrollToNode(hasTestTag("picker_backdrop_wet_concrete"))
        composeRule.onNodeWithTag("picker_backdrop_wet_concrete").performClick()
        assertEquals(com.example.core.BackdropKind.WET_CONCRETE, selectedBackdrop)

        composeRule.onNodeWithTag("theme_picker_list")
            .performScrollToNode(hasTestTag("picker_glass_blur_slider"))
        composeRule.onNodeWithTag("picker_glass_blur_slider").assertIsDisplayed()
    }

    @Test
    fun `dynamic theme backdrop switcher card updates texture and toggles blur sliders`() {
        var backdropState = com.example.core.BackdropKind.WET_CONCRETE
        var themeState = com.example.core.ThemeMode.DARK
        var openPickerClicked = false

        composeRule.setContent {
            val settings = com.example.settings.AutoPenSettings(
                selectedBackdrop = backdropState,
                themeMode = themeState,
                liquidGlassBlurDp = 14f,
                liquidGlassOpacity = 0.72f
            )
            AutoPenTheme(
                themeMode = themeState,
                liquidGlassActive = backdropState != com.example.core.BackdropKind.NONE,
                liquidGlassBlurDp = settings.liquidGlassBlurDp
            ) {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    com.example.ui.components.DynamicThemeBackdropCard(
                        title = "Внешний вид и подложки",
                        settings = settings,
                        onOpenThemePicker = { openPickerClicked = true },
                        onSelectThemeMode = { themeState = it },
                        onSelectDesignStyle = {},
                        onSelectLayoutMode = {},
                        onSelectBackdrop = { backdropState = it },
                        onChangeGlassBlurDp = {},
                        onChangeGlassOpacity = {},
                        onSelectGemmaBanner = {},
                        onChangeDynamicColor = {}
                    )
                }
            }
        }

        composeRule.onNodeWithTag("backdrop_chip_wet_concrete").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("backdrop_chip_asphalt").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("backdrop_chip_winter_glass").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("glass_blur_slider").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("glass_opacity_slider").performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithTag("backdrop_chip_asphalt").performScrollTo().performClick()
        assertEquals(com.example.core.BackdropKind.ASPHALT, backdropState)

        composeRule.onNodeWithTag("backdrop_chip_none").performScrollTo().performClick()
        assertEquals(com.example.core.BackdropKind.NONE, backdropState)

        composeRule.onNodeWithTag("settings_theme_light").performScrollTo().performClick()
        assertEquals(com.example.core.ThemeMode.LIGHT, themeState)

        composeRule.onNodeWithTag("settings_open_design_system_button").performScrollTo().performClick()
        assertTrue(openPickerClicked)
    }
}
