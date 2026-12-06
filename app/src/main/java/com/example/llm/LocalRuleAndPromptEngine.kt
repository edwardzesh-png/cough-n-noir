package com.example.llm

import com.example.core.LlmProviderKind
import com.example.core.OutputFormat
import com.example.core.ProcessingLevel
import com.example.database.StyleEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

sealed interface LocalVoiceCommand {
    data object NewParagraph : LocalVoiceCommand
    data object NewLine : LocalVoiceCommand
    data object InsertPeriod : LocalVoiceCommand
    data object InsertComma : LocalVoiceCommand
    data object DeleteLastWord : LocalVoiceCommand
    data object Undo : LocalVoiceCommand
    data object SelectAll : LocalVoiceCommand
    data object CopyText : LocalVoiceCommand
    data object SaveNote : LocalVoiceCommand
    data object ClearWithConfirm : LocalVoiceCommand
}

object VoiceCommandEngine {
    fun parseCommand(utterance: String): LocalVoiceCommand? {
        val norm = utterance.trim().lowercase().trimEnd('.', ',', '!', '?')
        return when {
            norm in setOf("новый абзац", "абзац", "new paragraph", "nowy akapit", "новий абзац") ->
                LocalVoiceCommand.NewParagraph
            norm in setOf("новая строка", "перенос строки", "new line", "nowa linia", "новий рядок") ->
                LocalVoiceCommand.NewLine
            norm in setOf("поставь точку", "точка", "period", "full stop", "kropka", "крапка") ->
                LocalVoiceCommand.InsertPeriod
            norm in setOf("поставь запятую", "запятая", "comma", "przecinek", "кома") ->
                LocalVoiceCommand.InsertComma
            norm in setOf("удали последнее слово", "удалить последнее слово", "delete last word", "usuń ostatnie słowo", "видали останнє слово") ->
                LocalVoiceCommand.DeleteLastWord
            norm in setOf("отмени изменение", "отменить изменение", "отмени", "undo", "cofnij", "скасуй") ->
                LocalVoiceCommand.Undo
            norm in setOf("выдели всё", "выделить всё", "выдели все", "select all", "zaznacz wszystko", "виділи все") ->
                LocalVoiceCommand.SelectAll
            norm in setOf("скопируй текст", "скопировать текст", "скопируй", "copy text", "kopiuj tekst", "скопіюй текст") ->
                LocalVoiceCommand.CopyText
            norm in setOf("сохрани заметку", "сохранить заметку", "save note", "zapisz notatkę", "збережи нотатку") ->
                LocalVoiceCommand.SaveNote
            norm in setOf("очисти поле", "очистить поле", "clear field", "wyczyść pole", "очистити поле") ->
                LocalVoiceCommand.ClearWithConfirm
            else -> null
        }
    }

    fun applyTextMutation(currentText: String, cmd: LocalVoiceCommand): String = when (cmd) {
        LocalVoiceCommand.NewParagraph -> currentText.trimEnd() + "\n\n"
        LocalVoiceCommand.NewLine -> currentText.trimEnd() + "\n"
        LocalVoiceCommand.InsertPeriod -> currentText.trimEnd() + ". "
        LocalVoiceCommand.InsertComma -> currentText.trimEnd() + ", "
        LocalVoiceCommand.DeleteLastWord -> {
            val trimmed = currentText.trimEnd()
            val lastSpace = trimmed.lastIndexOfAny(charArrayOf(' ', '\n'))
            if (lastSpace <= 0) "" else trimmed.substring(0, lastSpace + 1)
        }
        else -> currentText
    }
}

class LocalRuleAndPromptEngine : LlmProvider {
    override val id: String = LlmProviderKind.LOCAL_RULE_ENGINE.id
    override val displayName: String = LlmProviderKind.LOCAL_RULE_ENGINE.displayName
    override val isCloud: Boolean = false
    override val isPaidOrKeyed: Boolean = false

    override fun generateStream(request: LlmRequest): Flow<LlmStreamEvent> = flow {
        val (text, model) = generate(request)
        emit(LlmStreamEvent.Delta(text))
        emit(LlmStreamEvent.Completed(text, model, id))
    }

    override suspend fun generate(request: LlmRequest): Pair<String, String> {
        val raw = extractTranscript(request.userPrompt)
        val cleaned = processOffline(
            raw = raw,
            style = null,
            level = ProcessingLevel.BALANCED,
            outputFormat = OutputFormat.MARKDOWN,
            dictionaryTerms = emptyList()
        )
        return cleaned to LlmProviderKind.LOCAL_RULE_ENGINE.defaultModel
    }

    override suspend fun testConnection(): Result<String> =
        Result.success("On-device deterministic processor ready (offline)")

    fun processOffline(
        raw: String,
        style: StyleEntity?,
        level: ProcessingLevel,
        outputFormat: OutputFormat,
        dictionaryTerms: List<String>
    ): String {
        if (raw.isBlank()) return ""
        var text = raw.trim()

        // 1. Apply inline self-correction heuristics (RU/EN/PL/UK)
        text = text.replace(Regex("(?i)\\b\\S+,?\\s+(?:нет|точнее|лучше|ой|sorry|no,?)\\s+"), "")

        // 2. Remove filler words for BALANCED and MAXIMUM
        if (level != ProcessingLevel.MINIMAL) {
            val fillers = listOf(
                "короче", "типа", "как бы", "в общем", "значит", "эээ", "эм", "ну",
                "um", "uh", "like,", "you know,", "basically",
                "znaczy", "jakby", "generalnie", "коротше", "типу", "ніби"
            )
            fillers.forEach { f ->
                text = text.replace(Regex("(?iu)(?<=^|\\s)${Regex.escape(f)}(?=\\s|,|$)"), "")
            }
        }

        // 3. Normalize whitespace and punctuation
        text = text.replace(Regex("[ \\t]{2,}"), " ")
            .replace(Regex("\\s+([,.!?;:])"), "$1")
            .trim()

        // 4. Restore exact dictionary casing
        dictionaryTerms.forEach { term ->
            if (term.isNotBlank()) {
                text = text.replace(Regex("(?iu)\\b${Regex.escape(term)}\\b"), term)
            }
        }

        // 5. Split sentences & format according to style
        val sentences = text.split(Regex("(?<=[.!?])\\s+|\\n+"))
            .map { s ->
                val t = s.trim()
                if (t.isEmpty()) "" else t.replaceFirstChar { it.uppercase() }
            }
            .filter { it.isNotEmpty() }

        val joined = if (sentences.isEmpty()) text else sentences.joinToString(" ")
        val finalSentence = if (joined.lastOrNull() in setOf('.', '!', '?')) joined else "$joined."

        val useMd = outputFormat == OutputFormat.MARKDOWN
        return when (style?.id) {
            "task_list", "action_plan" -> {
                val items = sentences.ifEmpty { listOf(finalSentence) }
                items.mapIndexed { idx, s ->
                    if (style.id == "task_list" && useMd) "- [ ] $s" else "${idx + 1}. $s"
                }.joinToString("\n")
            }
            "email", "business_letter" -> {
                val firstLine = sentences.firstOrNull()?.take(60) ?: "Сообщение"
                if (useMd) "**Тема:** $firstLine\n\nЗдравствуйте,\n\n$finalSentence\n\nС уважением,"
                else "Тема: $firstLine\n\nЗдравствуйте,\n\n$finalSentence\n\nС уважением,"
            }
            else -> {
                if (sentences.size >= 4) {
                    sentences.chunked(3).joinToString("\n\n") { it.joinToString(" ") }
                } else {
                    finalSentence
                }
            }
        }
    }

    private fun extractTranscript(prompt: String): String {
        val marker = "\"\"\""
        val start = prompt.indexOf(marker)
        val end = prompt.lastIndexOf(marker)
        return if (start >= 0 && end > start) {
            prompt.substring(start + marker.length, end).trim()
        } else {
            prompt
        }
    }
}
