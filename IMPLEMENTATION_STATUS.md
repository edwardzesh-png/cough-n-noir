# Cough-n-Noir. Vnutryanka edition — Статус реализации (IMPLEMENTATION_STATUS.md)

Статусы:
- **PASS** — реализован, скомпилирован и проверен автотестами/сборкой.
- **FAIL** — обнаружена ошибка.
- **NOT VERIFIED** — код реализован и скомпилирован, но требует проверки на физическом устройстве/эмуляторе (в облачной среде отсутствует ADB/эмулятор).

| Компонент | Статус | Примечания |
|---|---|---|
| Firebase AI Logic (`gemini-4-hydrogen` / `gemini-3.5-flash-lite`) + App Check | NOT VERIFIED | Сконфигурировано и скомпилировано с App Check; живые запросы требуют запуска APK на устройстве |
| Запись аудио (`AudioRecord` WAV + волна + пауза/продолжение + FGS + recovery) | NOT VERIFIED | Реализовано на системных API Android; требует проверки с микрофоном устройства |
| Импорт аудио/видео (`MediaExtractor` + `MediaCodec` + сегментация) | NOT VERIFIED | Декодирование и нарезка реализованы; проверка кодеков зависит от устройства |
| Локальные голосовые команды (`VoiceCommandEngine`) | PASS | Проверено unit-тестами (`AutoPenUnitTest`) |
| Локальный обработчик и словарь (`LocalRuleAndPromptEngine`) | PASS | Проверено unit-тестами (`AutoPenUnitTest`) |
| Фильтр паролей и вставка `AccessibilityInputGuard` | PASS | Логика фильтрации паролей и слияния текста проверена unit-тестами |
| Плавающая кнопка поверх приложений (`FloatingVoiceAccessibilityService`) | NOT VERIFIED | Реализована с `TYPE_ACCESSIBILITY_OVERLAY`, зарегистрирована в манифесте; требует активации AccessibilityService на устройстве |
| Room БД (заметки, версии, 27 стилей, словарь, чат, очередь, модели) | PASS | Проверено Robolectric-тестами (`AutoPenRobolectricTest`) |
| Android Keystore AES-256-GCM (`KeystoreSecretVault`) | NOT VERIFIED | Требует аппаратного/эмуляторного KeyStore при запуске |
| BYOK LLM & Cloud STT провайдеры (OpenRouter, Groq, OpenAI, Anthropic, DeepSeek, Ollama) | NOT VERIFIED | HTTP-клиенты реализованы; требуют живых API-ключей при проверке |
| Голосовая клавиатура (`AutoPenImeService`) | NOT VERIFIED | Зарегистрирована в манифесте; требует активации в настройках клавиатуры на устройстве |
| Системный ввод (`QuickDictationActivity` / `ACTION_PROCESS_TEXT` / Tile / Widget) | NOT VERIFIED | Зарегистрировано в манифесте; требует проверки в сторонних приложениях на устройстве |
| SuperSummary (10 режимов) & RAG-ассистент | PASS | Логика ранжирования и синтеза реализована и покрыта unit-тестами |
| Экспорт (`TXT`, `MD`, `JSON`, `PDF`, `DOCX`, `SRT`, `VTT`, `ZIP`) | PASS | Проверено unit/Robolectric-тестами; SRT/VTT использует только реальные таймкоды |
| TTS (`AutoPenTtsManager`) & MCP (`AutoPenMcpService`) & Sync Queue | NOT VERIFIED | Реализовано; требует проверки на устройстве |
| Локализация интерфейса (RU, EN, PL, UK) & Compose UI | PASS | Проверено Robolectric UI-тестами и сборкой APK |
