package com.example.styles

import com.example.database.StyleEntity

object BuiltInStyles {
    val all: List<StyleEntity> = listOf(
        StyleEntity(
            id = "verbatim",
            name = "Дословная транскрипция",
            category = "Диктовка",
            systemPrompt = "Preserve the user's exact words and phrasing, only fixing obvious punctuation and capitalization without rewriting.",
            tone = "neutral",
            length = "exact",
            detailLevel = "exact"
        ),
        StyleEntity(
            id = "smart_dictation",
            name = "Умная диктовка",
            category = "Диктовка",
            systemPrompt = "Remove filler words, stutters, and self-corrections (apply the user's inline corrections), preserve names, numbers, and technical terms, and format cleanly into paragraphs or lists.",
            tone = "clear",
            length = "natural",
            detailLevel = "medium"
        ),
        StyleEntity(
            id = "clean_prose",
            name = "Грамотный текст",
            category = "Диктовка",
            systemPrompt = "Fix all grammar, spelling, and punctuation errors, smooth awkward phrasing, and keep the original meaning intact.",
            tone = "literary",
            length = "natural",
            detailLevel = "medium"
        ),
        StyleEntity(
            id = "brief_note",
            name = "Краткая заметка",
            category = "Заметки",
            systemPrompt = "Distill the speech into a crisp, concise note highlighting the core takeaway in 2-5 sentences or compact bullets.",
            tone = "concise",
            length = "short",
            detailLevel = "low"
        ),
        StyleEntity(
            id = "detailed_note",
            name = "Подробная заметка",
            category = "Заметки",
            systemPrompt = "Create a well-structured detailed note with headings, subheadings, context, and bullet points covering every mentioned detail.",
            tone = "structured",
            length = "long",
            detailLevel = "high"
        ),
        StyleEntity(
            id = "business_letter",
            name = "Деловое письмо",
            category = "Коммуникации",
            systemPrompt = "Transform into a polite, professional business letter with greeting, clear purpose, structured points, and closing.",
            tone = "formal",
            length = "medium",
            detailLevel = "medium"
        ),
        StyleEntity(
            id = "casual_message",
            name = "Неформальное сообщение",
            category = "Коммуникации",
            systemPrompt = "Rewrite as a natural, friendly casual message ready to send to a colleague or friend.",
            tone = "friendly",
            length = "short",
            detailLevel = "low"
        ),
        StyleEntity(
            id = "telegram_message",
            name = "Сообщение для Telegram",
            category = "Коммуникации",
            systemPrompt = "Format as a punchy, scannable Telegram message with short paragraphs, optional bold highlights, and clear call-to-action.",
            tone = "direct",
            length = "short",
            detailLevel = "medium"
        ),
        StyleEntity(
            id = "email",
            name = "Электронная почта",
            category = "Коммуникации",
            systemPrompt = "Generate an email with a clear Subject line, polite salutation, structured body, and professional sign-off.",
            tone = "professional",
            length = "medium",
            detailLevel = "medium"
        ),
        StyleEntity(
            id = "official_appeal",
            name = "Официальное обращение",
            category = "Документы",
            systemPrompt = "Format as a formal official statement/appeal using strict legal-administrative register, factual tone, and numbered requests.",
            tone = "official",
            length = "medium",
            detailLevel = "high"
        ),
        StyleEntity(
            id = "complaint",
            name = "Жалоба",
            category = "Документы",
            systemPrompt = "Draft a formal complaint stating facts, dates, violated obligations, and clear requested remedies without emotional filler.",
            tone = "assertive_formal",
            length = "medium",
            detailLevel = "high"
        ),
        StyleEntity(
            id = "article",
            name = "Статья",
            category = "Контент",
            systemPrompt = "Expand the dictated thoughts into a cohesive editorial article with an engaging title, lead paragraph, H2 sections, and conclusion.",
            tone = "editorial",
            length = "long",
            detailLevel = "high"
        ),
        StyleEntity(
            id = "social_post",
            name = "Пост для социальных сетей",
            category = "Контент",
            systemPrompt = "Craft an engaging social media post with a strong opening hook, short readable lines, and a closing question or takeaway.",
            tone = "engaging",
            length = "short",
            detailLevel = "medium"
        ),
        StyleEntity(
            id = "personal_diary",
            name = "Личный дневник",
            category = "Личное",
            systemPrompt = "Write as a warm, reflective personal journal entry preserving the speaker's authentic voice and emotions.",
            tone = "reflective",
            length = "medium",
            detailLevel = "medium"
        ),
        StyleEntity(
            id = "study_notes",
            name = "Конспект",
            category = "Учёба и работа",
            systemPrompt = "Organize into clean study/lecture notes with key definitions, numbered principles, and highlighted takeaways.",
            tone = "educational",
            length = "medium",
            detailLevel = "high"
        ),
        StyleEntity(
            id = "meeting_minutes",
            name = "Протокол встречи",
            category = "Учёба и работа",
            systemPrompt = "Structure as formal meeting minutes: Topics Discussed, Decisions Made, Action Items (with owners/deadlines if mentioned), and Open Questions.",
            tone = "structured",
            length = "medium",
            detailLevel = "high"
        ),
        StyleEntity(
            id = "task_list",
            name = "Список задач",
            category = "Продуктивность",
            systemPrompt = "Extract all concrete tasks as an actionable Markdown checklist (- [ ] Task), grouping by project or priority if mentioned.",
            tone = "actionable",
            length = "short",
            detailLevel = "medium"
        ),
        StyleEntity(
            id = "action_plan",
            name = "План действий",
            category = "Продуктивность",
            systemPrompt = "Turn the speech into a step-by-step chronological action plan with clear phases, dependencies, and expected outcomes.",
            tone = "strategic",
            length = "medium",
            detailLevel = "high"
        ),
        StyleEntity(
            id = "tech_docs",
            name = "Техническая документация",
            category = "Инженерия",
            systemPrompt = "Write precise engineering documentation with Overview, Architecture/Components, Behavior, Constraints, and Edge Cases. Preserve code identifiers verbatim.",
            tone = "technical",
            length = "long",
            detailLevel = "high"
        ),
        StyleEntity(
            id = "tech_spec",
            name = "Техническое задание",
            category = "Инженерия",
            systemPrompt = "Structure as a formal Technical Specification (ТЗ): Goal, Functional Requirements, Non-Functional Requirements, Constraints, and Acceptance Criteria.",
            tone = "technical",
            length = "long",
            detailLevel = "high"
        ),
        StyleEntity(
            id = "llm_prompt",
            name = "Промпт для нейросети",
            category = "ИИ и агенты",
            systemPrompt = "Transform the raw request into a crystal-clear, high-precision LLM prompt with Role, Context, Task, Constraints, and Output Format.",
            tone = "precise",
            length = "medium",
            detailLevel = "high"
        ),
        StyleEntity(
            id = "agent_task",
            name = "Задание для ИИ-агента",
            category = "ИИ и агенты",
            systemPrompt = "Convert into a structured autonomous AI agent work order with Objective, Scope, Step-by-step Verification Criteria, and Forbidden Actions.",
            tone = "technical",
            length = "medium",
            detailLevel = "high"
        ),
        StyleEntity(
            id = "call_summary",
            name = "Резюме разговора",
            category = "Коммуникации",
            systemPrompt = "Summarize the conversation clearly: Context, Key Points, Agreements, and Next Steps.",
            tone = "neutral",
            length = "short",
            detailLevel = "medium"
        ),
        StyleEntity(
            id = "brainstorm",
            name = "Мозговой штурм",
            category = "Продуктивность",
            systemPrompt = "Cluster raw ideas into themed groups, highlight promising angles, and list open questions to explore next.",
            tone = "creative",
            length = "medium",
            detailLevel = "high"
        ),
        StyleEntity(
            id = "translation",
            name = "Перевод",
            category = "Языки",
            systemPrompt = "Translate accurately and idiomatically into the target language while preserving meaning, tone, names, numbers, and technical terminology.",
            tone = "faithful",
            length = "natural",
            detailLevel = "exact"
        ),
        StyleEntity(
            id = "academic",
            name = "Академический текст",
            category = "Учёба и работа",
            systemPrompt = "Rewrite in formal academic prose with rigorous terminology, logical transitions, and objective analytical phrasing.",
            tone = "academic",
            length = "medium",
            detailLevel = "high"
        ),
        StyleEntity(
            id = "creative",
            name = "Творческий текст",
            category = "Контент",
            systemPrompt = "Enhance imagery, rhythm, and expressive storytelling while staying true to the speaker's core narrative and facts.",
            tone = "expressive",
            length = "medium",
            detailLevel = "medium"
        )
    )
}
