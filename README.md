# Cough-n-Noir. Vnutryanka edition

Нативное Android-приложение (Kotlin + Jetpack Compose + Material 3) для интеллектуальной диктовки, плавающего голосового ввода поверх сторонних приложений, структурирования речи, голосового редактирования, перевода и системной голосовой клавиатуры.

## Основные возможности

- **Студия записи (`audio`, `speech`)**:
  - Запись PCM/WAV (16 кГц, моно) с реальной звуковой волной, таймером, паузой/продолжением, поддержкой Bluetooth-гарнитуры, обработкой прерывания звонком, фоновой службой (`foregroundServiceType="microphone"`) и автосохранением черновика для восстановления после сбоя.
  - Импорт аудио (`MP3`, `WAV`, `OGG`, `M4A`, `AAC`, `FLAC`, `OPUS`) и извлечение звука из видео через `MediaExtractor` + `MediaCodec` с сегментацией длинных записей.
- **ИИ-обработка и 27 стилей (`llm`, `styles`)**:
  - 3 уровня переработки (Минимальный, Средний, Максимальный), Markdown/Plain Text, 27 встроенных режимов + пользовательские стили (CRUD + импорт/экспорт JSON) + образец собственного письма + пользовательский словарь терминов.
- **Провайдеры ИИ и офлайн-режим (`llm`, `localinference`)**:
  - Встроенный **Google Gemini** через **Firebase AI Logic** (`gemini-4-hydrogen` + резерв `gemini-3.5-flash-lite` + App Check без клиентского API-ключа).
  - Подключаемые провайдеры со своими ключами в **Android Keystore (AES-256-GCM)**: OpenRouter, Groq, OpenAI, Anthropic, DeepSeek, Ollama, Custom OpenAI-compatible; STT: Android `SpeechRecognizer`, OpenAI Whisper, Groq STT, Google Cloud STT, Custom STT.
  - Режимы: Локальный, Облачный, Гибридный; менеджер локальных моделей (SAF-импорт, SHA-256 проверка, лимиты потоков и ОЗУ под Samsung Galaxy A55 ARM64).
- **Системный голосовой ввод (`accessibility`, `keyboard`, `ui/overlay`, `ui/tile`, `ui/widget`)**:
  - **Плавающая кнопка микрофона поверх приложений** (`FloatingVoiceAccessibilityService` через `AccessibilityService` + `TYPE_ACCESSIBILITY_OVERLAY`) с перетаскиванием, компактным окном предпросмотра/ИИ-правки и безопасной вставкой (поля паролей блокируются, фоновое чтение отключено, автоотправка исключена).
  - Полноценная голосовая клавиатура (`AutoPenImeService` — `InputMethodService`).
  - Быстрая диктовка и голосовая правка выделенного текста через `ACTION_PROCESS_TEXT`, плитку быстрых настроек (`TileService`) и виджет домашнего экрана (`AppWidgetProvider`).
  - Локальные голосовые команды без обращения к платным LLM.
- **Блокнот, SuperSummary, RAG-ассистент, Экспорт и MCP (`notes`, `export`, `integrations`, `tts`)**:
  - Room-библиотека заметок с историей версий, сравнением, папками, тегами, корзиной, архивом, избранным, SuperSummary (10 режимов), локальным RAG-чатом со ссылками на заметки.
  - Экспорт в `TXT`, `Markdown`, `JSON`, `PDF`, `DOCX`, `SRT`/`VTT` (по реальным временным меткам), полный бэкап/восстановление `ZIP`.
  - Android TTS + Google Cloud TTS + экспорт WAV.
  - Очередь синхронизации WorkManager (Telegram, Notion, Webhook/Zapier/Make/n8n/Tasker/MacroDroid, Obsidian, Google Drive) и read-only локальный MCP-сервер (`127.0.0.1`).

## Подключение моделей

1. **Google Gemini (по умолчанию)**: работает из коробки через Firebase AI Logic + App Check — API-ключ вводить не нужно.
2. **OpenRouter / Groq / OpenAI / Anthropic / DeepSeek / Ollama**: откройте `Настройки → Провайдеры ИИ`, выберите провайдера, укажите Base URL, имя модели и API-ключ (шифруется в Android Keystore), затем нажмите **Проверить соединение**.
3. **Локальные модели**: откройте `Настройки → Офлайн-режим и локальные модели` и импортируйте файл весов (`.gguf` / `.bin` / `.onnx`) через системный проводник SAF.

## Сборка

```bash
gradle :app:assembleDebug
gradle :app:testDebugUnitTest
```

Готовый debug APK собирается по пути `app/build/outputs/apk/debug/app-debug.apk`.
