package com.example.llm

import com.example.core.OutputFormat
import com.example.core.ProcessingLevel
import com.example.database.StyleEntity
import kotlinx.coroutines.flow.Flow

data class LlmRequest(
    val systemPrompt: String,
    val userPrompt: String,
    val temperature: Float = 0.3f,
    val maxTokens: Int = 2048
)

sealed interface LlmStreamEvent {
    data class Delta(val accumulatedText: String) : LlmStreamEvent
    data class Completed(val fullText: String, val modelUsed: String, val providerId: String) : LlmStreamEvent
}

interface LlmProvider {
    val id: String
    val displayName: String
    val isCloud: Boolean
    val isPaidOrKeyed: Boolean
    fun generateStream(request: LlmRequest): Flow<LlmStreamEvent>
    suspend fun generate(request: LlmRequest): Pair<String, String>
    suspend fun testConnection(): Result<String>
}

object PromptBuilder {
    fun buildRewritePrompts(
        rawTranscript: String,
        style: StyleEntity,
        sourceLanguage: String,
        targetLanguage: String,
        processingLevel: ProcessingLevel,
        outputFormat: OutputFormat,
        dictionaryTerms: List<String>,
        toneOverride: String,
        lengthOverride: String,
        detailOverride: String,
        personalSample: String
    ): Pair<String, String> {
        val levelInstruction = when (processingLevel) {
            ProcessingLevel.MINIMAL ->
                "Processing level: MINIMAL. Fix punctuation, spelling, and obvious self-corrections while preserving almost exact wording."
            ProcessingLevel.BALANCED ->
                "Processing level: BALANCED. Remove filler words and repetitions, resolve inline self-corrections, improve clarity, and organize into logical paragraphs/lists."
            ProcessingLevel.MAXIMUM ->
                "Processing level: MAXIMUM. Deeply restructure and polish for maximum clarity, executive readability, headings, and lists while strictly preserving all facts."
        }
        val formatInstruction = when (outputFormat) {
            OutputFormat.MARKDOWN -> "Format the output using clean Markdown (headings, bullet/numbered lists where appropriate)."
            OutputFormat.PLAIN_TEXT -> "Format the output as clean plain text without Markdown symbols (*, #, ```)."
        }
        val langInstruction = buildString {
            append("Source speech language hint: $sourceLanguage. ")
            if (targetLanguage == "auto") {
                append("Write the final output in the primary language spoken by the user.")
            } else {
                append("Write the final output strictly in language code: $targetLanguage (translate cleanly if speech was in another language).")
            }
        }
        val dictBlock = if (dictionaryTerms.isNotEmpty()) {
            "\nCustom terminology / exact spellings to preserve verbatim:\n- " + dictionaryTerms.joinToString("\n- ")
        } else ""
        val overrides = listOfNotNull(
            toneOverride.takeIf { it.isNotBlank() }?.let { "Tone override: $it" },
            lengthOverride.takeIf { it.isNotBlank() }?.let { "Length override: $it" },
            detailOverride.takeIf { it.isNotBlank() }?.let { "Detail override: $it" }
        ).joinToString(". ")
        val sampleBlock = if (personalSample.isNotBlank()) {
            "\nMimic the author's personal writing cadence and phrasing style shown in this reference sample:\n\"\"\"\n${personalSample.take(1500)}\n\"\"\""
        } else ""

        val systemPrompt = """
            You are AutoPen, an expert multilingual voice-to-text editor.
            Style mode: ${style.name}
            Style instruction: ${style.systemPrompt}
            $levelInstruction
            $formatInstruction
            $langInstruction
            ${if (overrides.isNotBlank()) overrides else "Tone: ${style.tone}, Length: ${style.length}, Detail: ${style.detailLevel}."}
            CRITICAL RULES:
            1. Never invent facts, dates, names, numbers, or commitments not present in the input.
            2. Preserve exact project names, file paths, CLI commands, and numbers.
            3. Resolve inline self-corrections made while speaking (e.g., "tomorrow, no, better today" -> "today").
            4. Output ONLY the final text without meta-commentary or preamble.
            $dictBlock
            $sampleBlock
        """.trimIndent()

        val userPrompt = "Raw speech transcript:\n\"\"\"\n$rawTranscript\n\"\"\""
        return systemPrompt to userPrompt
    }

    fun buildVoiceEditPrompts(
        selectedText: String,
        voiceCommand: String,
        targetLanguage: String,
        personalSample: String
    ): Pair<String, String> {
        val sampleHint = if (personalSample.isNotBlank()) {
            "\nAuthor's writing style reference:\n\"\"\"\n${personalSample.take(1200)}\n\"\"\""
        } else ""
        val sys = """
            You are AutoPen Voice Editor. Apply the user's editing instruction precisely to the provided text.
            Target language hint: $targetLanguage (keep original language unless the instruction asks to translate).
            Return ONLY the modified text with no explanations.$sampleHint
        """.trimIndent()
        val usr = """
            Instruction: $voiceCommand

            Text to edit:
            \"\"\"
            $selectedText
            \"\"\"
        """.trimIndent()
        return sys to usr
    }
}
