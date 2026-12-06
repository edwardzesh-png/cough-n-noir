package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.NorthEast
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.AppStrings
import com.example.core.DeviceHardwareProfile
import com.example.ui.AutoPenViewModel
import com.example.ui.components.StudioCard

enum class ModelCategory(val id: String, val label: String) {
    ALL("all", "Все"),
    STT("stt", "Распознавание (STT)"),
    LLM("llm", "Текстовый ИИ (LLM GGUF)"),
    TTS("tts", "Озвучивание (TTS)")
}

data class RecommendedModelSpec(
    val id: String,
    val name: String,
    val category: ModelCategory,
    val formatExt: String,
    val fileName: String,
    val fileSizeMb: Int,
    val minRamGb: Float,
    val recommendedThreads: String,
    val speedSummary: String,
    val description: String,
    val isTopPick: Boolean,
    val topPickReason: String,
    val downloadUrl: String,
    val repoUrl: String,
    val supportedLanguages: List<String>
)

val RECOMMENDED_MODELS: List<RecommendedModelSpec> = listOf(
    // 1. STT Top Pick: Whisper Base
    RecommendedModelSpec(
        id = "whisper_base",
        name = "Whisper Base (Multilingual)",
        category = ModelCategory.STT,
        formatExt = ".bin",
        fileName = "ggml-base.bin",
        fileSizeMb = 142,
        minRamGb = 0.5f,
        recommendedThreads = "2–4 потока",
        speedSummary = "В реальном времени (0.3x–0.5x от длины речи)",
        description = "Идеальный баланс точности и скорости для любого Android-смартфона. Превосходно слышит русскую, белорусскую, украинскую и английскую речь без шумов и галлюцинаций.",
        isTopPick = true,
        topPickReason = "ТОП-1 ДЛЯ СМАРТФОНА · ОПТИМАЛЬНОЕ STT",
        downloadUrl = "https://huggingface.co/ggerganov/whisper.cpp/resolve/main/ggml-base.bin",
        repoUrl = "https://huggingface.co/ggerganov/whisper.cpp",
        supportedLanguages = listOf("RU", "BE", "UK", "EN", "PL")
    ),

    // 2. LLM Top Pick: Qwen 2.5 1.5B Instruct Q4_K_M
    RecommendedModelSpec(
        id = "qwen25_15b_q4km",
        name = "Qwen 2.5 1.5B Instruct (Q4_K_M)",
        category = ModelCategory.LLM,
        formatExt = ".gguf",
        fileName = "qwen2.5-1.5b-instruct-q4_k_m.gguf",
        fileSizeMb = 986,
        minRamGb = 1.8f,
        recommendedThreads = "4 потока",
        speedSummary = "Высокая (18–24 токенов/сек на мобильном CPU)",
        description = "Безоговорочно лучшая компактная языковая модель для локальной обработки. Идеально очищает поток мыслей от слов-паразитов, создаёт списки задач, саммари и структурированные конспекты на русском, белорусском и украинском языках.",
        isTopPick = true,
        topPickReason = "ТОП-1 ДЛЯ СМАРТФОНА · ОПТИМАЛЬНЫЙ ТЕКСТОВЫЙ ИИ",
        downloadUrl = "https://huggingface.co/Qwen/Qwen2.5-1.5B-Instruct-GGUF/resolve/main/qwen2.5-1.5b-instruct-q4_k_m.gguf",
        repoUrl = "https://huggingface.co/Qwen/Qwen2.5-1.5B-Instruct-GGUF",
        supportedLanguages = listOf("RU", "BE", "UK", "EN", "PL")
    ),

    // 3. STT Ultra-Fast: Whisper Tiny
    RecommendedModelSpec(
        id = "whisper_tiny",
        name = "Whisper Tiny (Multilingual)",
        category = ModelCategory.STT,
        formatExt = ".bin",
        fileName = "ggml-tiny.bin",
        fileSizeMb = 75,
        minRamGb = 0.35f,
        recommendedThreads = "2 потока",
        speedSummary = "Ультрабыстрая (0.1x–0.2x, мгновенный отклик)",
        description = "Самая легковесная модель. Моментально расшифровывает короткие фразы, голосовые заметки и списки покупок при минимальном расходе батареи.",
        isTopPick = false,
        topPickReason = "ДЛЯ БЮДЖЕТНЫХ СМАРТФОНОВ И ЭКОНОМИИ БАТАРЕИ",
        downloadUrl = "https://huggingface.co/ggerganov/whisper.cpp/resolve/main/ggml-tiny.bin",
        repoUrl = "https://huggingface.co/ggerganov/whisper.cpp",
        supportedLanguages = listOf("RU", "BE", "UK", "EN", "PL")
    ),

    // 4. STT High-Accuracy: Whisper Small
    RecommendedModelSpec(
        id = "whisper_small",
        name = "Whisper Small (Multilingual)",
        category = ModelCategory.STT,
        formatExt = ".bin",
        fileName = "ggml-small.bin",
        fileSizeMb = 466,
        minRamGb = 1.2f,
        recommendedThreads = "4–6 потоков",
        speedSummary = "Умеренная (0.7x–1.1x от длины аудио)",
        description = "Максимальное качество расшифровки сложной терминологии, юридических понятий, технического сленга и многоголосых совещаний. Рекомендуется для мощных чипов (Exynos 1480, Snapdragon 7/8).",
        isTopPick = false,
        topPickReason = "ДЛЯ СЛОЖНЫХ ТЕКСТОВ И ТЕРМИНОЛОГИИ (6+ ГБ ОЗУ)",
        downloadUrl = "https://huggingface.co/ggerganov/whisper.cpp/resolve/main/ggml-small.bin",
        repoUrl = "https://huggingface.co/ggerganov/whisper.cpp",
        supportedLanguages = listOf("RU", "BE", "UK", "EN", "PL")
    ),

    // 5. LLM Lightweight: Llama 3.2 1B Instruct Q4_K_M
    RecommendedModelSpec(
        id = "llama32_1b_q4km",
        name = "Llama 3.2 1B Instruct (Q4_K_M)",
        category = ModelCategory.LLM,
        formatExt = ".gguf",
        fileName = "Llama-3.2-1B-Instruct-Q4_K_M.gguf",
        fileSizeMb = 780,
        minRamGb = 1.2f,
        recommendedThreads = "4 потока",
        speedSummary = "Сверхбыстрая (28–36 токенов/сек)",
        description = "Ультрабыстрая модель от Meta. Отлично справляется с быстрым исправлением опечаток, расстановкой знаков препинания и базовым переводом на устройствах с 3–4 ГБ ОЗУ.",
        isTopPick = false,
        topPickReason = "СВЕРХБЫСТРАЯ ПРАВКА ПРИ МИНИМАЛЬНОМ ОЗУ",
        downloadUrl = "https://huggingface.co/bartowski/Llama-3.2-1B-Instruct-GGUF/resolve/main/Llama-3.2-1B-Instruct-Q4_K_M.gguf",
        repoUrl = "https://huggingface.co/bartowski/Llama-3.2-1B-Instruct-GGUF",
        supportedLanguages = listOf("RU", "UK", "EN", "PL")
    ),

    // 6. LLM Deep Reasoning: Qwen 2.5 3B Instruct Q4_K_M
    RecommendedModelSpec(
        id = "qwen25_3b_q4km",
        name = "Qwen 2.5 3B Instruct (Q4_K_M)",
        category = ModelCategory.LLM,
        formatExt = ".gguf",
        fileName = "qwen2.5-3b-instruct-q4_k_m.gguf",
        fileSizeMb = 1930,
        minRamGb = 3.2f,
        recommendedThreads = "4–6 потоков",
        speedSummary = "Умеренная (10–14 токенов/сек)",
        description = "Продвинутый локальный аналитик. Глубокое резюмирование длинных лекций, выделение скрытых выводов и генерация детальных планов действий. Требует от 6–8 ГБ ОЗУ на телефоне.",
        isTopPick = false,
        topPickReason = "ДЛЯ ГЛУБОКОГО АНАЛИЗА И КОНСПЕКТОВ (8 ГБ ОЗУ)",
        downloadUrl = "https://huggingface.co/Qwen/Qwen2.5-3B-Instruct-GGUF/resolve/main/qwen2.5-3b-instruct-q4_k_m.gguf",
        repoUrl = "https://huggingface.co/Qwen/Qwen2.5-3B-Instruct-GGUF",
        supportedLanguages = listOf("RU", "BE", "UK", "EN", "PL")
    ),

    // 7. TTS Offline: Piper TTS Voice
    RecommendedModelSpec(
        id = "piper_tts_ru_medium",
        name = "Piper TTS Voice (RU Medium)",
        category = ModelCategory.TTS,
        formatExt = ".onnx",
        fileName = "ru_RU-dmitri-medium.onnx",
        fileSizeMb = 62,
        minRamGb = 0.2f,
        recommendedThreads = "2 потока",
        speedSummary = "Реальное время без задержки",
        description = "Качественный оффлайн-голос (ONNX) для натурального озвучивания готовых заметок без интернета и без облачных API.",
        isTopPick = true,
        topPickReason = "ТОП-1 ДЛЯ ОФФЛАЙН-ОЗВУЧКИ",
        downloadUrl = "https://github.com/rhasspy/piper/releases/download/v0.0.2/voice-ru-ru_RU-dmitri-medium.tar.gz",
        repoUrl = "https://github.com/rhasspy/piper",
        supportedLanguages = listOf("RU")
    )
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ModelsCatalogScreen(
    viewModel: AutoPenViewModel,
    strings: AppStrings,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val hardware = viewModel.hardwareProfile

    var selectedCategory by remember { mutableStateOf(ModelCategory.ALL) }
    var selectedTargetFormat by remember { mutableStateOf(".gguf") }

    val modelImportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val cursor = context.contentResolver.query(uri, null, null, null, null)
            val name = cursor?.use {
                if (it.moveToFirst()) {
                    val idx = it.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) it.getString(idx) else null
                } else null
            } ?: "imported_model_${System.currentTimeMillis()}$selectedTargetFormat"

            val kind = when {
                name.endsWith(".bin", ignoreCase = true) -> "WHISPER_BIN"
                name.endsWith(".onnx", ignoreCase = true) -> "PIPER_ONNX"
                else -> "GGUF"
            }
            viewModel.importLocalModel(uri, kind, name)
        }
    }

    val filteredModels = remember(selectedCategory) {
        if (selectedCategory == ModelCategory.ALL) {
            RECOMMENDED_MODELS
        } else {
            RECOMMENDED_MODELS.filter { it.category == selectedCategory }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer
                ),
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("models_catalog_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Назад в Настройки"
                        )
                    }
                },
                title = {
                    Column {
                        Text(
                            text = "Каталог оффлайн-моделей",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "STT · LLM · TTS для работы без интернета",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .testTag("models_catalog_list"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Hardware Profile & Expert Recommendation Card
            item {
                HardwareRecommendationCard(
                    profile = hardware,
                    onImportClick = {
                        selectedTargetFormat = ".gguf"
                        modelImportLauncher.launch(arrayOf("*/*"))
                    }
                )
            }

            // 2. Category Filter Chips
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ModelCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = { selectedCategory = cat },
                            label = { Text(cat.label) },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("models_cat_${cat.id}")
                        )
                    }
                }
            }

            // 3. Recommended Models Cards
            items(filteredModels, key = { it.id }) { spec ->
                ModelSpecCard(
                    spec = spec,
                    onDownload = {
                        runCatching { uriHandler.openUri(spec.downloadUrl) }
                            .onFailure { viewModel.postToast("Не удалось открыть ссылку: ${it.localizedMessage}") }
                    },
                    onOpenRepo = {
                        runCatching { uriHandler.openUri(spec.repoUrl) }
                            .onFailure { viewModel.postToast("Не удалось открыть репозиторий: ${it.localizedMessage}") }
                    },
                    onCopyLink = {
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        clipboard.setPrimaryClip(ClipData.newPlainText("Model Direct URL", spec.downloadUrl))
                        viewModel.postToast("Прямая ссылка скопирована: ${spec.fileName}")
                    },
                    onImportFile = {
                        selectedTargetFormat = spec.formatExt
                        modelImportLauncher.launch(arrayOf("*/*"))
                    }
                )
            }

            // 4. Termux & Download Instructions Card
            item {
                TermuxAndImportGuideCard()
            }
        }
    }
}

@Composable
private fun HardwareRecommendationCard(
    profile: DeviceHardwareProfile,
    onImportClick: () -> Unit
) {
    StudioCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("hardware_profile_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Memory,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "Профиль вашего устройства",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                HardwareStatChip(
                    label = "Архитектура",
                    value = profile.abi,
                    modifier = Modifier.weight(1f)
                )
                HardwareStatChip(
                    label = "Память RAM",
                    value = "${profile.availableRamMb}/${profile.totalRamMb} МБ",
                    modifier = Modifier.weight(1f)
                )
                HardwareStatChip(
                    label = "Ядра CPU",
                    value = "${profile.cpuCores} ядер",
                    modifier = Modifier.weight(1f)
                )
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(
                            imageVector = Icons.Default.Star,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Оптимальный стек для вашего смартфона",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Text(
                        text = "1. Голос (STT): Whisper Base (142 МБ) — расшифровка на лету за доли секунды.\n" +
                                "2. Текст (LLM): Qwen 2.5 1.5B Q4_K_M (986 МБ) — глубокая чистка и структура речи.\n" +
                                "3. Рекомендуемый лимит: 4 потока CPU и 2048 МБ ОЗУ (нагрузка безопасна для батареи).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            Button(
                onClick = onImportClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("catalog_import_btn")
            ) {
                Icon(Icons.Default.FileOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Импортировать скачанную модель (.gguf / .bin / .onnx)")
            }
        }
    }
}

@Composable
private fun HardwareStatChip(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(text = label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(text = value, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ModelSpecCard(
    spec: RecommendedModelSpec,
    onDownload: () -> Unit,
    onOpenRepo: () -> Unit,
    onCopyLink: () -> Unit,
    onImportFile: () -> Unit
) {
    StudioCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("model_card_${spec.id}")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header: Name + Badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = spec.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${spec.fileName} · ${spec.fileSizeMb} МБ",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                if (spec.isTopPick) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f))
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Icon(Icons.Default.Star, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(14.dp))
                            Text(
                                text = "ТОП ВЫБОР",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                }
            }

            Text(
                text = spec.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface
            )

            // Specs badges
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                SpecBadge(icon = Icons.Default.Memory, text = "ОЗУ: от ${spec.minRamGb} ГБ")
                SpecBadge(icon = Icons.Default.Tune, text = spec.recommendedThreads)
                SpecBadge(icon = Icons.Default.Speed, text = spec.speedSummary)
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Языки:", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                spec.supportedLanguages.forEach { lang ->
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh
                    ) {
                        Text(
                            text = lang,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

            // Action Buttons
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onDownload,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("download_btn_${spec.id}")
                ) {
                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Скачать (${spec.fileSizeMb} МБ)")
                }

                OutlinedButton(
                    onClick = onCopyLink,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("copy_link_${spec.id}")
                ) {
                    Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Копировать ссылку")
                }

                OutlinedButton(
                    onClick = onOpenRepo,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("open_repo_${spec.id}")
                ) {
                    Text("Репозиторий")
                    Spacer(Modifier.width(4.dp))
                    Icon(Icons.Default.NorthEast, contentDescription = null, modifier = Modifier.size(14.dp))
                }

                Button(
                    onClick = onImportFile,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("import_spec_${spec.id}")
                ) {
                    Icon(Icons.Default.FileOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Импортировать ${spec.formatExt}")
                }
            }
        }
    }
}

@Composable
private fun SpecBadge(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(14.dp))
            Text(text = text, style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun TermuxAndImportGuideCard() {
    StudioCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("termux_guide_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.Info, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text("Как скачать в Termux или Crostini", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            Text(
                text = "1. Скопируйте прямую ссылку на нужную модель кнопкой выше.\n" +
                        "2. В терминале Termux перейдите в папку загрузок и запустите скачивание:\n" +
                        "   curl -L -O \"<вставить_ссылку>\"\n" +
                        "3. Вернитесь в Cough-n-Noir, нажмите «Импортировать скачанную модель» и укажите файл. Модель скопируется в защищённый каталог приложения с проверкой SHA-256.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}
