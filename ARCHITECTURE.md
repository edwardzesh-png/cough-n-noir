# Cough-n-Noir. Vnutryanka edition — Архитектура проекта

## Логические модули (`com.example.*`)

| Пакет | Назначение | Ключевые классы |
|---|---|---|
| `core` | Инфраструктура, безопасность, локализация, DI | `AppCheckInit`, `KeystoreSecretVault`, `AutoPenGraph`, `AppStrings`, `DomainEnums`, `DeviceHardwareProfile` |
| `database` | Локальное хранилище Room | `AutoPenDatabase`, `NoteEntity`, `NoteVersionEntity`, `StyleEntity`, `DictionaryEntryEntity`, `SyncQueueEntity`, `ChatMessageEntity`, `LocalModelEntity`, DAOs |
| `settings` | Настройки DataStore и черновик восстановления | `SettingsRepository`, `AutoPenSettings`, `ProviderEndpointConfig`, `RecoveryDraft` |
| `audio` | Захват PCM/WAV, фоновый сервис, импорт медиа, плеер | `AudioRecorderEngine`, `AutoPenRecordingService`, `AudioMediaImporter`, `AudioPlayerEngine` |
| `speech` | Абстракция STT и провайдеры речи | `SpeechProvider`, `AndroidLiveSpeechEngine`, `CloudWhisperSpeechProvider`, `TranscriptSegment` |
| `llm` | Абстракция LLM, маршрутизация, локальные команды | `LlmProvider`, `FirebaseGeminiLlmProvider`, `OpenAiCompatibleLlmProvider`, `LocalRuleAndPromptEngine`, `VoiceCommandEngine`, `ModelRouter` |
| `localinference` | Менеджер локальных моделей (SAF + SHA-256) | `LocalModelManager` |
| `styles` | Библиотека 27 встроенных и пользовательских стилей | `BuiltInStyles` |
| `notes` | Бизнес-логика заметок, версий, SuperSummary, RAG | `NotesRepository`, `SuperSummaryMode` |
| `export` | Экспорт 8 форматов и ZIP-бэкапы | `ExportProvider`, `AutoPenExportEngine`, `ExportFormat` |
| `tts` | Озвучивание текста и экспорт WAV/MP3 | `TtsProvider`, `AutoPenTtsManager` |
| `integrations` | Очередь синхронизации WorkManager и MCP-сервер | `IntegrationSyncManager`, `SyncQueueWorker`, `AutoPenMcpService` |
| `accessibility` | Плавающая кнопка микрофона и вставка поверх приложений | `FloatingVoiceAccessibilityService`, `AccessibilityInputGuard` |
| `keyboard` | Системная голосовая клавиатура | `AutoPenImeService` |
| `ui.overlay` | Быстрая диктовка и `ACTION_PROCESS_TEXT` | `QuickDictationActivity` |
| `ui.tile` | Плитка быстрых настроек Android | `AutoPenQuickTileService` |
| `ui.widget` | Виджет домашнего экрана | `AutoPenAppWidgetProvider` |
| `ui.screens` | Compose-экраны Material 3 | `StudioScreen`, `LibraryScreen`, `EditorScreen`, `AssistantScreen`, `SettingsScreen` |

## Независимость подсистем и безопасность

- **STT, LLM, TTS и Export** разделены независимыми интерфейсами; добавление нового провайдера не требует изменений UI или Room.
- **Безопасность ключей**: все пользовательские токены и ключи шифруются `AES/GCM/NoPadding` с ключом в `AndroidKeyStore`.
- **Конфиденциальность**: нет скрытой аналитики, рекламы, обязательной регистрации; запрещён скрытый fallback на платный провайдер; при ошибках сохраняется исходная запись и транскрипт.
- **Безопасность `AccessibilityService`**: `FloatingVoiceAccessibilityService` использует `AccessibilityInputGuard` для исключения полей паролей, не считывает текст в фоне и требует явного подтверждения вставки без автоотправки. (Примечание: наличие `BIND_ACCESSIBILITY_SERVICE` делает сборку предназначенной для прямой установки/корпоративного использования, а не для Google Play Creator Program.)
