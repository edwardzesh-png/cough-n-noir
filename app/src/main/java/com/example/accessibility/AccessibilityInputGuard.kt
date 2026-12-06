package com.example.accessibility

import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.text.InputType

/**
 * Security & text insertion helpers for FloatingVoiceAccessibilityService.
 * Enforces password-field exclusion and deterministic text splicing.
 */
object AccessibilityInputGuard {

    fun isPasswordField(isPasswordFlag: Boolean, inputType: Int): Boolean {
        if (isPasswordFlag) return true
        val inputClass = inputType and InputType.TYPE_MASK_CLASS
        val variation = inputType and InputType.TYPE_MASK_VARIATION
        return when (inputClass) {
            InputType.TYPE_CLASS_TEXT -> variation == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
                variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD ||
                variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD
            InputType.TYPE_CLASS_NUMBER -> variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD
            else -> false
        }
    }

    fun mergeTextAtSelection(
        existingText: String?,
        selectionStart: Int,
        selectionEnd: Int,
        inserted: String,
        replaceAllIfHint: Boolean = false
    ): String {
        val current = existingText.orEmpty()
        if (replaceAllIfHint || current.isEmpty()) return inserted
        val start = selectionStart.coerceIn(0, current.length)
        val end = selectionEnd.coerceIn(start, current.length)
        return if (selectionStart >= 0 && selectionEnd >= selectionStart && start <= current.length) {
            val prefix = current.substring(0, start)
            val suffix = current.substring(end)
            val needLeadingSpace = prefix.isNotEmpty() &&
                !prefix.last().isWhitespace() &&
                inserted.isNotEmpty() &&
                !inserted.first().isWhitespace() &&
                inserted.first() !in setOf('.', ',', '!', '?', ':', ';', ')')
            val spacer = if (needLeadingSpace) " " else ""
            prefix + spacer + inserted + suffix
        } else {
            val sep = if (current.last().isWhitespace() || inserted.firstOrNull()?.isWhitespace() == true) "" else " "
            current + sep + inserted
        }
    }

    fun isAccessibilityServiceEnabled(context: Context): Boolean {
        val expectedComponent = ComponentName(context, FloatingVoiceAccessibilityService::class.java)
        val enabledServices = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ).orEmpty()
        if (enabledServices.isBlank()) return false
        return enabledServices.split(':')
            .mapNotNull { ComponentName.unflattenFromString(it.trim()) }
            .any { it == expectedComponent }
    }
}
