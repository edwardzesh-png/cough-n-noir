package com.example

import android.text.InputType
import com.example.accessibility.AccessibilityInputGuard
import com.example.core.OutputFormat
import com.example.core.ProcessingLevel
import com.example.llm.LocalRuleAndPromptEngine
import com.example.llm.LocalVoiceCommand
import com.example.llm.VoiceCommandEngine
import com.example.styles.BuiltInStyles
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoPenUnitTest {

    @Test
    fun `built-in styles library contains all 27 modes`() {
        assertEquals(27, BuiltInStyles.all.size)
        assertTrue(BuiltInStyles.all.any { it.id == "telegram_message" })
        assertTrue(BuiltInStyles.all.any { it.id == "tech_spec" })
        assertTrue(BuiltInStyles.all.any { it.id == "agent_task" })
    }

    @Test
    fun `voice command parser handles multilingual commands locally`() {
        assertEquals(LocalVoiceCommand.NewParagraph, VoiceCommandEngine.parseCommand("Новый абзац"))
        assertEquals(LocalVoiceCommand.InsertPeriod, VoiceCommandEngine.parseCommand("поставь точку."))
        assertEquals(LocalVoiceCommand.DeleteLastWord, VoiceCommandEngine.parseCommand("Delete last word"))
        assertEquals(LocalVoiceCommand.ClearWithConfirm, VoiceCommandEngine.parseCommand("очисти поле"))
        assertEquals(LocalVoiceCommand.SaveNote, VoiceCommandEngine.parseCommand("zapisz notatkę"))

        val afterDelete = VoiceCommandEngine.applyTextMutation("Привет мир тест", LocalVoiceCommand.DeleteLastWord)
        assertEquals("Привет мир ", afterDelete)
    }

    @Test
    fun `local rule engine removes fillers and formats task list`() {
        val engine = LocalRuleAndPromptEngine()
        val taskStyle = BuiltInStyles.all.first { it.id == "task_list" }
        val result = engine.processOffline(
            raw = "Короче, надо посмотреть jemma. Типа проверить сборку.",
            style = taskStyle,
            level = ProcessingLevel.BALANCED,
            outputFormat = OutputFormat.MARKDOWN,
            dictionaryTerms = listOf("Jemma")
        )
        assertFalse(result.lowercase().contains("короче"))
        assertFalse(result.lowercase().contains("типа"))
        assertTrue(result.contains("Jemma"))
        assertTrue(result.contains("- [ ]"))
    }

    @Test
    fun `accessibility input guard blocks password fields and merges text safely`() {
        assertTrue(AccessibilityInputGuard.isPasswordField(true, InputType.TYPE_CLASS_TEXT))
        assertTrue(
            AccessibilityInputGuard.isPasswordField(
                false,
                InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            )
        )
        assertTrue(
            AccessibilityInputGuard.isPasswordField(
                false,
                InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD
            )
        )
        assertTrue(
            AccessibilityInputGuard.isPasswordField(
                false,
                InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
            )
        )
        assertFalse(
            AccessibilityInputGuard.isPasswordField(
                false,
                InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_NORMAL
            )
        )

        val inserted = AccessibilityInputGuard.mergeTextAtSelection(
            existingText = "Привет, сегодня",
            selectionStart = 7,
            selectionEnd = 15,
            inserted = "отличный день"
        )
        assertEquals("Привет, отличный день", inserted)

        val appended = AccessibilityInputGuard.mergeTextAtSelection(
            existingText = "Готово",
            selectionStart = 6,
            selectionEnd = 6,
            inserted = "проверено"
        )
        assertEquals("Готово проверено", appended)
    }

    @Test
    fun `e2ee crypto engine encrypts decrypts and rejects wrong passphrase or aad`() {
        val jvmBase64 = object : com.example.security.Base64Codec {
            override fun encode(bytes: ByteArray): String = java.util.Base64.getEncoder().encodeToString(bytes)
            override fun decode(encoded: String): ByteArray = java.util.Base64.getDecoder().decode(encoded)
        }
        val engine = com.example.security.E2eeCryptoEngine(jvmBase64)
        val userId = "user_vnutryanka_1"
        val passphrase = "StrongWorkshopPassphrase!".toCharArray()

        val artifacts = engine.createVaultArtifacts(userId, passphrase)
        assertTrue(artifacts.canaryCipherBase64.length >= 16)
        assertTrue(artifacts.kdfSaltBase64.length >= 16)

        val keySpec = engine.importKeyBase64(artifacts.derivedKeyBase64)
        val noteId = "note-uuid-1234"
        val secretJson = "{\"title\":\"Cough-n-Noir\",\"body\":\"Секретная заметка\"}"
        val cipher = engine.encryptString(
            plaintext = secretJson,
            key = keySpec,
            aad = com.example.security.E2eeCryptoEngine.noteAad(userId, noteId)
        )
        assertFalse(cipher.contains("Секретная"))
        val decrypted = engine.decryptString(
            cipherBase64 = cipher,
            key = keySpec,
            aad = com.example.security.E2eeCryptoEngine.noteAad(userId, noteId)
        )
        assertEquals(secretJson, decrypted)

        // Wrong passphrase must fail canary unlock
        val wrongUnlock = engine.unlockWithPassphrase(
            userId = userId,
            passphrase = "wrong-pass".toCharArray(),
            saltBase64 = artifacts.kdfSaltBase64,
            iterations = artifacts.kdfIterations,
            canaryCipherBase64 = artifacts.canaryCipherBase64
        )
        assertTrue(wrongUnlock.isFailure)

        // Correct passphrase must succeed
        val okUnlock = engine.unlockWithPassphrase(
            userId = userId,
            passphrase = "StrongWorkshopPassphrase!".toCharArray(),
            saltBase64 = artifacts.kdfSaltBase64,
            iterations = artifacts.kdfIterations,
            canaryCipherBase64 = artifacts.canaryCipherBase64
        )
        assertTrue(okUnlock.isSuccess)
        assertEquals(artifacts.derivedKeyBase64, okUnlock.getOrThrow())

        // Cross-note AAD swap must fail authentication tag verification
        val aadMismatch = runCatching {
            engine.decryptString(
                cipherBase64 = cipher,
                key = keySpec,
                aad = com.example.security.E2eeCryptoEngine.noteAad(userId, "other-note-id")
            )
        }
        assertTrue(aadMismatch.isFailure)
    }

    @Test
    fun `studio design system 2_0 provides 4 styles and 16 chrome split palettes`() {
        assertEquals(4, com.example.core.DesignStyle.entries.size)
        assertEquals(3, com.example.core.HomeLayoutMode.entries.size)
        assertEquals(16, com.example.ui.theme.ChromePalettes.all.size)

        val obsidian = com.example.ui.theme.resolveColorScheme(
            designStyle = com.example.core.DesignStyle.OBSIDIAN_NEON,
            chromePaletteId = null,
            useDark = true
        )
        assertEquals(com.example.ui.theme.ObsidianDarkScheme.primary, obsidian.primary)

        val mintOverride = com.example.ui.theme.resolveColorScheme(
            designStyle = com.example.core.DesignStyle.OBSIDIAN_NEON,
            chromePaletteId = "pale_mint",
            useDark = false
        )
        assertEquals(com.example.ui.theme.ChromePalettes.byId("pale_mint")!!.lightColorScheme.primary, mintOverride.primary)
    }

    @Test
    fun `glassmorphism settings defaults and backdrop kinds are configured`() {
        val defaults = com.example.settings.AutoPenSettings()
        assertEquals(com.example.core.BackdropKind.WINTER_GLASS, defaults.selectedBackdrop)
        assertEquals(0.76f, defaults.liquidGlassOpacity, 0.001f)
        assertEquals(12f, defaults.liquidGlassBlurDp, 0.001f)
        assertEquals(
            listOf(
                com.example.core.BackdropKind.NONE,
                com.example.core.BackdropKind.WET_CONCRETE,
                com.example.core.BackdropKind.ASPHALT,
                com.example.core.BackdropKind.WINTER_GLASS
            ),
            com.example.core.BackdropKind.entries
        )
    }
}
