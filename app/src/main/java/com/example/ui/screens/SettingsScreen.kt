package com.example.ui.screens

import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.NorthEast
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.accessibility.AccessibilityInputGuard
import com.example.cloud.CloudSyncUiState
import com.example.cloud.CloudSyncViewModel
import com.example.cloud.GoogleSignInButton
import com.example.cloud.VaultStatus
import com.example.cloud.signOutFromGoogle
import com.example.core.AppStrings
import com.example.core.AutoPenGraph
import com.example.core.BackdropKind
import com.example.core.GemmaBannerVariant
import com.example.core.LlmProviderKind
import com.example.core.OperationMode
import com.example.core.SttProviderKind
import com.example.core.TtsProviderKind
import com.example.core.UiLanguage
import com.example.security.AppLockManager
import com.example.security.BiometricAvailability
import com.example.ui.AutoPenViewModel
import com.example.ui.components.DynamicThemeBackdropCard
import com.example.ui.components.StudioCard
import com.example.ui.overlay.QuickDictationActivity
import com.google.firebase.auth.FirebaseUser
import android.widget.Toast
import androidx.compose.ui.text.style.TextAlign
import androidx.core.content.FileProvider
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    viewModel: AutoPenViewModel,
    strings: AppStrings,
    currentUser: FirebaseUser? = null,
    cloudSyncViewModel: CloudSyncViewModel? = null,
    cloudSyncState: CloudSyncUiState? = null,
    onOpenThemePicker: () -> Unit = {},
    onOpenModelsCatalog: () -> Unit = {}
) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val styles by viewModel.styles.collectAsStateWithLifecycle()
    val dictionary by viewModel.dictionary.collectAsStateWithLifecycle()
    val localModels by viewModel.localModels.collectAsStateWithLifecycle()
    val syncQueue by viewModel.syncQueue.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current
    var accessibilityEnabled by remember {
        mutableStateOf(AccessibilityInputGuard.isAccessibilityServiceEnabled(context))
    }
    var biometricAvailability by remember {
        mutableStateOf(AutoPenGraph.appLockManager.checkBiometricAvailability(context))
    }
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                accessibilityEnabled = AccessibilityInputGuard.isAccessibilityServiceEnabled(context)
                biometricAvailability = AutoPenGraph.appLockManager.checkBiometricAvailability(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val coroutineScope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val liquidGlassActive = settings.selectedBackdrop != BackdropKind.NONE
    val scrollToTop: () -> Unit = {
        coroutineScope.launch { listState.animateScrollToItem(0) }
    }
    val sectionAnchors = remember {
        listOf(
            SettingsSectionAnchor("theme", "Тема и фон", 2, Icons.Default.Palette),
            SettingsSectionAnchor("cloud", "Облако", 3, Icons.Default.CloudSync),
            SettingsSectionAnchor("ai", "ИИ и ключи", 4, Icons.Default.Key),
            SettingsSectionAnchor("models", "Офлайн", 5, Icons.Default.Memory),
            SettingsSectionAnchor("styles", "Стили", 6, Icons.Default.AutoAwesome),
            SettingsSectionAnchor("input", "Ввод", 7, Icons.Default.Keyboard),
            SettingsSectionAnchor("integrations", "Интеграции", 8, Icons.Default.Sync),
            SettingsSectionAnchor("security", "Биометрия", 9, Icons.Default.Fingerprint),
            SettingsSectionAnchor("language", "Язык и TTS", 10, Icons.Default.Tune)
        )
    }
    val activeSectionIndex by remember {
        derivedStateOf { listState.firstVisibleItemIndex }
    }

    var editingLlm by remember { mutableStateOf<LlmProviderKind?>(null) }
    var editingStt by remember { mutableStateOf<SttProviderKind?>(null) }
    var showNewStyleDialog by remember { mutableStateOf(false) }
    var showWipeConfirm by remember { mutableStateOf(false) }
    var showChangePinDialog by remember { mutableStateOf(false) }
    var showResetE2eeDialog by remember { mutableStateOf(false) }

    var e2eePassphrase by remember { mutableStateOf("") }
    var e2eeConfirmPassphrase by remember { mutableStateOf("") }

    var newDictTerm by remember { mutableStateOf("") }
    var newDictHint by remember { mutableStateOf("") }
    var writingSample by remember(settings.personalWritingSample) { mutableStateOf(settings.personalWritingSample) }

    var tgChatId by remember(settings.telegramChatId) { mutableStateOf(settings.telegramChatId) }
    var tgToken by remember { mutableStateOf("") }
    var webhookUrl by remember(settings.webhookUrl) { mutableStateOf(settings.webhookUrl) }
    var notionDb by remember(settings.notionDatabaseId) { mutableStateOf(settings.notionDatabaseId) }
    var notionToken by remember { mutableStateOf("") }
    var obsidianVault by remember(settings.obsidianVaultLabel) { mutableStateOf(settings.obsidianVaultLabel) }
    var gdriveFolder by remember(settings.googleDriveFolder) { mutableStateOf(settings.googleDriveFolder) }
    var mcpPortText by remember(settings.mcpPort) { mutableStateOf(settings.mcpPort.toString()) }
    var mcpTokenVisible by remember { mutableStateOf(viewModel.getMcpToken()) }

    val modelImportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            viewModel.importLocalModel(uri, "GGUF", "model_${System.currentTimeMillis()}.gguf")
        }
    }
    val stylesImportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.importCustomStylesJson(uri)
    }
    val backupImportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.importBackupZip(uri)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Pinned Settings Top Header ("Настройки" + "в.верх")
        Surface(
            color = if (liquidGlassActive) {
                MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.86f)
            } else {
                MaterialTheme.colorScheme.surfaceContainer
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = strings.settingsTitle,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Cough-n-Noir · быстрая навигация",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(
                        alpha = if (liquidGlassActive) 0.84f else 1f
                    ),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                    onClick = scrollToTop,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("settings_header_scroll_top")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.ArrowUpward,
                            contentDescription = "Вверх страницы",
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "в.верх",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .testTag("settings_lazy_column"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
        // 0. Jemma Header Banner: "Понравилось? Перешли другу!" + Share APK
        item {
            JemmaShareSettingsHeroBanner(
                onShareApk = { shareInstalledApk(context) }
            )
        }

        // 1. Quick Navigation Tiles (below Jemma Banner, all sections visible at once)
        item {
            SettingsQuickNavTilesGrid(
                anchors = sectionAnchors,
                activeSectionIndex = activeSectionIndex,
                liquidGlassActive = liquidGlassActive,
                onOpenModelsCatalog = onOpenModelsCatalog,
                onSelectAnchor = { anchor ->
                    coroutineScope.launch {
                        listState.animateScrollToItem(anchor.itemIndex)
                    }
                }
            )
        }

        // 1. Dynamic Theme, Textures & Glassmorphism Switcher
        item {
            DynamicThemeBackdropCard(
                title = strings.appearanceSection,
                settings = settings,
                onOpenThemePicker = onOpenThemePicker,
                onSelectThemeMode = { viewModel.setThemeMode(it) },
                onSelectDesignStyle = { viewModel.setDesignStyle(it, applyRecommendedMode = true) },
                onSelectLayoutMode = { viewModel.setHomeLayoutMode(it) },
                onSelectBackdrop = { viewModel.setSelectedBackdrop(it) },
                onChangeGlassBlurDp = { viewModel.setLiquidGlassBlurDp(it) },
                onChangeGlassOpacity = { viewModel.setLiquidGlassOpacity(it) },
                onSelectGemmaBanner = { viewModel.setSelectedGemmaBanner(it) },
                onChangeDynamicColor = { viewModel.setDynamicColor(it) },
                onScrollToTop = scrollToTop
            )
        }

        // 2. Cloud Account & Zero-Knowledge E2EE Sync
        item {
            SettingsCard(
                title = "Облако, Google-вход и E2EE-синхронизация",
                icon = Icons.Default.CloudSync,
                sectionId = "cloud",
                onScrollToTop = scrollToTop,
                liquidGlassActive = liquidGlassActive
            ) {
                if (currentUser == null) {
                    Text(
                        "Войдите через Google-аккаунт для автоматической синхронизации заметок между всеми вашими устройствами со сквозным шифрованием (PBKDF2 + AES-256-GCM).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    GoogleSignInButton { res ->
                        res.onSuccess { user ->
                            if (user != null) {
                                viewModel.postToast("Вход выполнен: ${user.email ?: user.displayName ?: "Google"}")
                            }
                        }.onFailure { err ->
                            viewModel.postToast("Ошибка входа Google: ${err.localizedMessage ?: "неизвестно"}")
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = currentUser.displayName ?: "Пользователь Google",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = currentUser.email ?: currentUser.uid.take(12),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        OutlinedButton(onClick = {
                            coroutineScope.launch {
                                signOutFromGoogle(context) {
                                    cloudSyncViewModel?.clearSessionSecretsBeforeSignOut()
                                }
                                viewModel.postToast("Выход из аккаунта выполнен")
                            }
                        }) {
                            Text("Выйти")
                        }
                    }

                    when (cloudSyncState?.vaultStatus ?: VaultStatus.CHECKING) {
                        VaultStatus.CHECKING -> {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            Text("Проверка зашифрованного облачного сейфа...", style = MaterialTheme.typography.bodySmall)
                        }
                        VaultStatus.NEEDS_SETUP -> {
                            Text(
                                "Создайте кодовую фразу E2EE (минимум 6 символов). Ключ шифрования генерируется локально на устройстве и никогда не передаётся на сервер.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            OutlinedTextField(
                                value = e2eePassphrase,
                                onValueChange = { e2eePassphrase = it },
                                label = { Text("Кодовая фраза E2EE") },
                                visualTransformation = PasswordVisualTransformation(),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("e2ee_setup_passphrase")
                            )
                            OutlinedTextField(
                                value = e2eeConfirmPassphrase,
                                onValueChange = { e2eeConfirmPassphrase = it },
                                label = { Text("Подтвердите фразу") },
                                visualTransformation = PasswordVisualTransformation(),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Button(
                                onClick = {
                                    if (e2eePassphrase != e2eeConfirmPassphrase) {
                                        viewModel.postToast("Кодовые фразы не совпадают")
                                        return@Button
                                    }
                                    cloudSyncViewModel?.setupNewVaultPassphrase(e2eePassphrase) { res ->
                                        res.onSuccess {
                                            e2eePassphrase = ""
                                            e2eeConfirmPassphrase = ""
                                            viewModel.postToast("E2EE-сейф создан и синхронизация запущена")
                                        }.onFailure { err ->
                                            viewModel.postToast(err.localizedMessage ?: "Ошибка создания E2EE-сейфа")
                                        }
                                    }
                                },
                                modifier = Modifier.fillMaxWidth().testTag("e2ee_setup_button")
                            ) {
                                Text("Создать E2EE-сейф и загрузить заметки")
                            }
                        }
                        VaultStatus.NEEDS_UNLOCK -> {
                            Text(
                                "Обнаружен облачный E2EE-сейф. Введите вашу кодовую фразу, чтобы расшифровать заметки на этом устройстве.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.tertiary
                            )
                            OutlinedTextField(
                                value = e2eePassphrase,
                                onValueChange = { e2eePassphrase = it },
                                label = { Text("Кодовая фраза E2EE") },
                                visualTransformation = PasswordVisualTransformation(),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("e2ee_unlock_passphrase")
                            )
                            Button(
                                onClick = {
                                    cloudSyncViewModel?.unlockExistingVault(e2eePassphrase) { res ->
                                        res.onSuccess {
                                            e2eePassphrase = ""
                                            viewModel.postToast("E2EE-сейф разблокирован, заметки синхронизируются")
                                        }.onFailure { err ->
                                            viewModel.postToast(err.localizedMessage ?: "Неверная кодовая фраза")
                                        }
                                    }
                                },
                                modifier = Modifier.fillMaxWidth().testTag("e2ee_unlock_button")
                            ) {
                                Text("Расшифровать заметки")
                            }
                            TextButton(onClick = { showResetE2eeDialog = true }) {
                                Text("Забыли фразу? Задать новый ключ E2EE")
                            }
                        }
                        VaultStatus.UNLOCKED -> {
                            val pendingCount = cloudSyncState?.pendingLocalCount ?: 0
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                                Text(
                                    "Сквозное шифрование активно (AES-256-GCM) · В облаке: ${cloudSyncState?.remoteNotesCount ?: 0}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                            }
                            Text(
                                text = if (pendingCount > 0) {
                                    "Локальный кэш Room: ожидают выгрузки ($pendingCount)"
                                } else {
                                    "Локальный кэш Room полностью синхронизирован"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (pendingCount > 0) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.testTag("settings_cloud_pending_status")
                            )
                            if ((cloudSyncState?.lastSyncedAt ?: 0L) > 0L) {
                                val fmt = remember { SimpleDateFormat("dd.MM HH:mm:ss", Locale.getDefault()) }
                                Text(
                                    "Последняя синхронизация: ${fmt.format(Date(cloudSyncState!!.lastSyncedAt))}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (!cloudSyncState?.errorMessage.isNullOrBlank()) {
                                Text(
                                    text = cloudSyncState.errorMessage.orEmpty(),
                                    color = MaterialTheme.colorScheme.error,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                            SettingSwitch("Автосинхронизация между устройствами", settings.cloudSyncEnabled) {
                                viewModel.setCloudSyncEnabled(it)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = {
                                        cloudSyncViewModel?.triggerManualSync { res ->
                                            res.onSuccess { summary ->
                                                viewModel.postToast(
                                                    "Синхронизация: ↑${summary.pushedCount} ↓${summary.pulledCount} 🗑${summary.tombstonesPushed}"
                                                )
                                            }.onFailure { err ->
                                                viewModel.postToast("Ошибка синхронизации: ${err.localizedMessage ?: "проверьте сеть"}")
                                            }
                                        }
                                    },
                                    modifier = Modifier.testTag("settings_manual_sync_button")
                                ) {
                                    Icon(Icons.Default.CloudDone, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(if (cloudSyncState?.isSyncing == true) "Синхронизация..." else "Синхронизировать сейчас")
                                }
                            }
                        }
                        VaultStatus.ERROR -> {
                            Text(
                                cloudSyncState?.errorMessage ?: "Ошибка облачного подключения",
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }
        }

        // 3. AI Providers & API Keys
        item {
            SettingsCard(
                title = strings.aiProvidersSection,
                icon = Icons.Default.Key,
                sectionId = "ai",
                onScrollToTop = scrollToTop,
                liquidGlassActive = liquidGlassActive
            ) {
                Text("Режим работы:", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OperationMode.entries.forEach { mode ->
                        FilterChip(
                            selected = settings.operationMode == mode,
                            onClick = { viewModel.setOperationMode(mode) },
                            label = {
                                Text(
                                    when (mode) {
                                        OperationMode.LOCAL_ONLY -> "Локальный"
                                        OperationMode.CLOUD -> "Облачный"
                                        OperationMode.HYBRID -> "Гибрид"
                                    }
                                )
                            }
                        )
                    }
                }

                Text("Распознавание речи (STT):", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SttProviderKind.entries.forEach { kind ->
                        FilterChip(
                            selected = settings.sttProvider == kind,
                            onClick = { viewModel.setSttProvider(kind) },
                            label = { Text(kind.id) }
                        )
                    }
                }
                if (settings.sttProvider.isCloud) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedButton(
                            onClick = { editingStt = settings.sttProvider },
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text("Настроить ключ и URL для ${settings.sttProvider.id}")
                        }
                        providerKeyPortal(settings.sttProvider.id)?.let { portal ->
                            GetKeyLinkButton(
                                label = "получить ключ",
                                contentDesc = "Получить ключ для ${portal.serviceName}",
                                modifier = Modifier.testTag("get_stt_key_link"),
                                onClick = {
                                    runCatching { uriHandler.openUri(portal.url) }
                                        .onFailure { viewModel.postToast("Не удалось открыть ${portal.url}") }
                                }
                            )
                        }
                    }
                }

                Text("Основной LLM-провайдер:", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    LlmProviderKind.entries.forEach { kind ->
                        FilterChip(
                            selected = settings.primaryLlm == kind,
                            onClick = { viewModel.setPrimaryLlm(kind) },
                            label = { Text(kind.displayName.take(20)) }
                        )
                    }
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedButton(
                        onClick = { editingLlm = settings.primaryLlm },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("configure_llm_button")
                    ) {
                        Text("Модель, ключи и проверка (${settings.primaryLlm.displayName})")
                    }
                    providerKeyPortal(settings.primaryLlm.id)?.let { portal ->
                        GetKeyLinkButton(
                            label = "получить ключ",
                            contentDesc = "Получить ключ для ${portal.serviceName}",
                            modifier = Modifier.testTag("get_llm_key_link"),
                            onClick = {
                                runCatching { uriHandler.openUri(portal.url) }
                                    .onFailure { viewModel.postToast("Не удалось открыть ${portal.url}") }
                            }
                        )
                    }
                }

                Text("Ссылки на получение ключей для голосовых и ИИ-моделей:", style = MaterialTheme.typography.labelMedium)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    voiceAndAiKeyPortals.forEach { portal ->
                        GetKeyLinkButton(
                            label = "${portal.serviceName} · получить ключ",
                            contentDesc = "Получить ключ на ${portal.serviceName}",
                            modifier = Modifier.testTag("get_key_link_${portal.providerId}"),
                            onClick = {
                                runCatching { uriHandler.openUri(portal.url) }
                                    .onFailure { viewModel.postToast("Не удалось открыть ${portal.url}") }
                            }
                        )
                    }
                }

                Text("Разрешённый резервный провайдер:", style = MaterialTheme.typography.labelMedium)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        LlmProviderKind.LOCAL_RULE_ENGINE,
                        LlmProviderKind.FIREBASE_GEMINI,
                        LlmProviderKind.GROQ,
                        LlmProviderKind.OPENROUTER
                    ).forEach { fb ->
                        FilterChip(
                            selected = settings.fallbackLlm == fb,
                            onClick = { viewModel.setFallbackLlm(fb) },
                            label = { Text(fb.displayName.take(18)) }
                        )
                    }
                }

                SettingSwitch("Резервный провайдер при сбое", settings.allowFallback) { viewModel.setAllowFallback(it) }
                SettingSwitch("Запретить платные провайдеры", settings.forbidPaidProviders) { viewModel.setForbidPaid(it) }
                Text("Дневной лимит облачных запросов: ${settings.requestsTodayCount} / ${settings.dailyRequestLimit}", style = MaterialTheme.typography.bodySmall)
                Slider(
                    value = settings.dailyRequestLimit.toFloat(),
                    onValueChange = { viewModel.setDailyLimit(it.toInt()) },
                    valueRange = 10f..1000f
                )
            }
        }

        // 4. Offline & Local Models
        item {
            SettingsCard(
                title = strings.offlineModelsSection,
                icon = Icons.Default.Memory,
                sectionId = "models",
                onScrollToTop = scrollToTop,
                liquidGlassActive = liquidGlassActive
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
                    onClick = onOpenModelsCatalog,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("open_models_catalog_btn")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Каталог оффлайн-моделей (STT · LLM · TTS)",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = "Что скачать, прямые ссылки и рекомендации под RAM/CPU",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Icon(
                            imageVector = Icons.Default.NorthEast,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                val hw = viewModel.hardwareProfile
                Text(
                    "Устройство: ${hw.abi} · ОЗУ ${hw.availableRamMb}/${hw.totalRamMb} МБ · Ядра: ${hw.cpuCores}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                Text("Потоки: ${settings.localThreads} · Лимит ОЗУ: ${settings.localMaxRamMb} МБ", style = MaterialTheme.typography.bodySmall)
                Slider(
                    value = settings.localThreads.toFloat(),
                    onValueChange = { viewModel.setLocalLimits(it.toInt(), settings.localMaxRamMb) },
                    valueRange = 1f..8f
                )
                Slider(
                    value = settings.localMaxRamMb.toFloat(),
                    onValueChange = { viewModel.setLocalLimits(settings.localThreads, it.toInt()) },
                    valueRange = 512f..4096f
                )
                Button(onClick = { modelImportLauncher.launch(arrayOf("*/*")) }) {
                    Text("Импортировать модель (.gguf / .bin / .onnx)")
                }
                localModels.forEach { m ->
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("${m.name} (${m.sizeBytes / (1024 * 1024)} МБ)", style = MaterialTheme.typography.titleSmall)
                            Text("SHA-256: ${m.sha256.take(18)}...", style = MaterialTheme.typography.labelSmall)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedButton(onClick = { viewModel.selectLocalModel(m) }) {
                                    Text(if (m.isSelected) "Выбрана" else "Выбрать")
                                }
                                OutlinedButton(onClick = { viewModel.verifyLocalModel(m) }) { Text("Проверить") }
                                IconButton(onClick = { viewModel.deleteLocalModel(m) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Удалить модель")
                                }
                            }
                        }
                    }
                }
            }
        }

        // 5. Styles & Writing Sample
        item {
            SettingsCard(
                title = strings.stylesSection,
                icon = Icons.Default.Tune,
                sectionId = "styles",
                onScrollToTop = scrollToTop,
                liquidGlassActive = liquidGlassActive
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { showNewStyleDialog = true }) { Text("Создать стиль") }
                    OutlinedButton(onClick = { viewModel.exportCustomStylesJson() }) { Text("Экспорт") }
                    OutlinedButton(onClick = { stylesImportLauncher.launch(arrayOf("application/json")) }) { Text("Импорт") }
                }
                val customStyles = styles.filter { it.isCustom }
                customStyles.forEach { s ->
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(s.name, modifier = Modifier.weight(1f))
                        IconButton(onClick = { viewModel.deleteCustomStyle(s.id) }) {
                            Icon(Icons.Default.Delete, contentDescription = "Удалить стиль")
                        }
                    }
                }
                OutlinedTextField(
                    value = writingSample,
                    onValueChange = { writingSample = it },
                    label = { Text("Образец вашего письма (для подражания стилю)") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 3
                )
                OutlinedButton(onClick = {
                    viewModel.setPersonalWritingSample(writingSample)
                    viewModel.postToast("Образец стиля сохранён")
                }) {
                    Text("Сохранить образец стиля")
                }
            }
        }

        // 6. System Voice Input, Floating Button & Keyboard
        item {
            SettingsCard(
                title = strings.systemInputSection,
                icon = Icons.Default.Keyboard,
                sectionId = "input",
                onScrollToTop = scrollToTop,
                liquidGlassActive = liquidGlassActive
            ) {
                Text(
                    "Cough-n-Noir. Vnutryanka edition поддерживает плавающую кнопку поверх приложений (AccessibilityService), голосовую клавиатуру (InputMethodService), контекстное меню ACTION_PROCESS_TEXT, плитку быстрых настроек и виджет.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = if (accessibilityEnabled) {
                        "Служба плавающей кнопки: Активна"
                    } else {
                        "Служба плавающей кнопки: Не включена в настройках Android"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = if (accessibilityEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary
                )
                SettingSwitch(
                    label = "Показывать плавающую кнопку микрофона",
                    checked = settings.floatingButtonEnabled
                ) { viewModel.setFloatingButtonEnabled(it) }
                Text(
                    "Приватность: AccessibilityService активируется только по нажатию плавающей кнопки, игнорирует поля паролей, не читает экран в фоне и не отправляет сообщения автоматически.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            context.startActivity(
                                Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        },
                        modifier = Modifier.testTag("open_accessibility_settings_button")
                    ) { Text(if (accessibilityEnabled) "Настройки спец. возможностей" else "Включить плавающую кнопку") }
                    OutlinedButton(onClick = {
                        context.startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }) { Text("Клавиатура Cough-n-Noir") }
                    OutlinedButton(onClick = {
                        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
                        imm.showInputMethodPicker()
                    }) { Text("Выбрать клавиатуру") }
                    OutlinedButton(onClick = {
                        context.startActivity(Intent(context, QuickDictationActivity::class.java))
                    }) { Text("Быстрая диктовка") }
                }
            }
        }

        // 8. Integrations, Sync Queue & MCP Server
        item {
            SettingsCard(
                title = strings.integrationsSection,
                icon = Icons.Default.Sync,
                sectionId = "integrations",
                onScrollToTop = scrollToTop,
                liquidGlassActive = liquidGlassActive
            ) {
                OutlinedTextField(value = webhookUrl, onValueChange = { webhookUrl = it }, label = { Text("Webhook / Zapier / Make / n8n / Tasker URL") }, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = tgChatId, onValueChange = { tgChatId = it }, label = { Text("Telegram Chat ID") }, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = tgToken, onValueChange = { tgToken = it }, label = { Text("Telegram Bot Token") }, modifier = Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = notionDb, onValueChange = { notionDb = it }, label = { Text("Notion DB ID") }, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = notionToken, onValueChange = { notionToken = it }, label = { Text("Notion Secret") }, modifier = Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = obsidianVault, onValueChange = { obsidianVault = it }, label = { Text("Obsidian Vault") }, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = gdriveFolder, onValueChange = { gdriveFolder = it }, label = { Text("Google Drive / Docs папка") }, modifier = Modifier.weight(1f))
                }
                SettingSwitch("Автоэкспорт новых заметок", settings.autoExportNewNotes) { auto ->
                    viewModel.saveIntegrations(
                        auto, settings.autoExportIntegration, tgChatId, tgToken.takeIf { it.isNotBlank() },
                        webhookUrl, null, obsidianVault, notionDb, notionToken.takeIf { it.isNotBlank() }, gdriveFolder
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {
                        viewModel.saveIntegrations(
                            settings.autoExportNewNotes, settings.autoExportIntegration, tgChatId,
                            tgToken.takeIf { it.isNotBlank() }, webhookUrl, null, obsidianVault,
                            notionDb, notionToken.takeIf { it.isNotBlank() }, gdriveFolder
                        )
                    }) { Text("Сохранить интеграции") }
                    OutlinedButton(onClick = { viewModel.retrySyncQueueNow() }) {
                        Text("Очередь (${syncQueue.count { it.status != "DONE" }})")
                    }
                }

                // MCP Server
                Text("Локальный MCP-сервер (только чтение, Bearer auth):", style = MaterialTheme.typography.titleSmall)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = mcpPortText,
                        onValueChange = { mcpPortText = it.filter(Char::isDigit) },
                        label = { Text("Порт") },
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = settings.mcpEnabled,
                        onCheckedChange = { enable ->
                            viewModel.toggleMcpServer(enable, mcpPortText.toIntOrNull() ?: 8765)
                            mcpTokenVisible = viewModel.getMcpToken()
                        }
                    )
                }
                if (mcpTokenVisible.isNotBlank()) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Bearer: ${mcpTokenVisible.take(16)}...", style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f))
                        AssistChip(onClick = { viewModel.copyTextToClipboard(mcpTokenVisible) }, label = { Text("Копировать токен") })
                    }
                }
            }
        }

        // 9. Biometric Security, Privacy & Backups
        item {
            SettingsCard(
                title = "${strings.privacyBackupSection} и Биометрия",
                icon = Icons.Default.Security,
                sectionId = "security",
                onScrollToTop = scrollToTop,
                liquidGlassActive = liquidGlassActive
            ) {
                Text(
                    text = when (biometricAvailability) {
                        BiometricAvailability.AVAILABLE -> "Датчик биометрии: готов к использованию"
                        BiometricAvailability.NONE_ENROLLED -> "Датчик биометрии: отпечаток или лицо не добавлены в Android"
                        BiometricAvailability.UNAVAILABLE -> "Датчик биометрии недоступен — используется 4-значный ПИН"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = if (biometricAvailability == BiometricAvailability.AVAILABLE) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.tertiary
                    }
                )
                if (biometricAvailability == BiometricAvailability.NONE_ENROLLED) {
                    OutlinedButton(onClick = {
                        context.startActivity(
                            Intent(Settings.ACTION_SECURITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    }) {
                        Text("Добавить отпечаток в настройках Android")
                    }
                }
                SettingSwitch("Биометрическая защита и ПИН-код при входе", settings.appLockEnabled) {
                    viewModel.setAppLockEnabled(it)
                }
                if (settings.appLockEnabled) {
                    SettingSwitch("Автозапуск отпечатка при открытии", settings.autoTriggerBiometric) {
                        viewModel.setAutoTriggerBiometric(it)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { showChangePinDialog = true }) {
                            Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Изменить ПИН")
                        }
                        OutlinedButton(onClick = { AutoPenGraph.appLockManager.lockNow() }) {
                            Icon(Icons.Default.Fingerprint, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Заблокировать")
                        }
                    }
                }
                SettingSwitch("Сохранять исходное аудио", settings.saveSourceAudio) { viewModel.setSaveSourceAudio(it) }
                SettingSwitch("Микрофон Bluetooth-гарнитуры", settings.useBluetoothMic) { viewModel.setUseBluetoothMic(it) }
                SettingSwitch("Разрешить отправку в облачные ИИ", settings.cloudConsentGranted) { viewModel.setCloudConsent(it) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { viewModel.exportFullBackupZip() }) { Text("Экспорт ZIP") }
                    OutlinedButton(onClick = { backupImportLauncher.launch(arrayOf("application/zip")) }) { Text("Импорт ZIP") }
                }
                Button(
                    onClick = { showWipeConfirm = true },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Удалить все данные и ключи")
                }
            }
        }

        // 10. Language, Typography & TTS
        item {
            SettingsCard(
                title = "Язык, шрифт и озвучивание (TTS)",
                icon = Icons.Default.Tune,
                sectionId = "language",
                onScrollToTop = scrollToTop,
                liquidGlassActive = liquidGlassActive
            ) {
                Text("Язык интерфейса:", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    UiLanguage.entries.forEach { lang ->
                        FilterChip(
                            selected = settings.uiLanguage == lang,
                            onClick = { viewModel.setUiLanguage(lang) },
                            label = { Text(lang.displayName) }
                        )
                    }
                }
                Text("Размер шрифта: ${(settings.fontScale * 100).toInt()}%", style = MaterialTheme.typography.bodySmall)
                Slider(value = settings.fontScale, onValueChange = { viewModel.setFontScale(it) }, valueRange = 0.85f..1.35f)
                Text("Озвучивание (TTS) · Скорость: ${"%.1f".format(settings.ttsSpeechRate)}x", style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TtsProviderKind.entries.forEach { p ->
                        FilterChip(
                            selected = settings.ttsProvider == p,
                            onClick = { viewModel.setTtsConfig(p, settings.ttsSpeechRate, settings.ttsVoiceName) },
                            label = { Text(p.displayName) }
                        )
                    }
                }
                if (settings.ttsProvider == TtsProviderKind.GOOGLE_CLOUD_TTS) {
                    providerKeyPortal(settings.ttsProvider.id)?.let { portal ->
                        GetKeyLinkButton(
                            label = "${portal.serviceName} TTS · получить ключ",
                            contentDesc = "Получить ключ Google Cloud TTS",
                            modifier = Modifier.testTag("get_tts_key_link"),
                            onClick = {
                                runCatching { uriHandler.openUri(portal.url) }
                                    .onFailure { viewModel.postToast("Не удалось открыть ${portal.url}") }
                            }
                        )
                    }
                }
                Slider(
                    value = settings.ttsSpeechRate,
                    onValueChange = { viewModel.setTtsConfig(settings.ttsProvider, it, settings.ttsVoiceName) },
                    valueRange = 0.6f..1.8f
                )
            }
        }
        }
    }

    editingLlm?.let { llm ->
        ProviderConfigDialog(
            providerId = llm.id,
            providerTitle = llm.displayName,
            requiresApiKey = llm.isPaidOrKeyed,
            viewModel = viewModel,
            onTestConnection = { viewModel.testLlmConnection(llm) },
            onDismiss = { editingLlm = null }
        )
    }

    editingStt?.let { stt ->
        ProviderConfigDialog(
            providerId = stt.id,
            providerTitle = stt.id,
            requiresApiKey = stt.isCloud,
            viewModel = viewModel,
            onTestConnection = { viewModel.testSttConnection(stt) },
            onDismiss = { editingStt = null }
        )
    }

    if (showNewStyleDialog) {
        NewCustomStyleDialog(
            onSave = { name, prompt, tone, length -> viewModel.saveCustomStyle(name, prompt, tone, length) },
            onDismiss = { showNewStyleDialog = false }
        )
    }

    if (showChangePinDialog) {
        var pin1 by remember { mutableStateOf("") }
        var pin2 by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showChangePinDialog = false },
            title = { Text("Изменить 4-значный ПИН-код") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "По умолчанию установлен ПИН-код ${AppLockManager.DEFAULT_PIN}. Задайте новый код из 4 цифр.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = pin1,
                        onValueChange = { if (it.length <= 4 && it.all(Char::isDigit)) pin1 = it },
                        label = { Text("Новый ПИН (4 цифры)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = pin2,
                        onValueChange = { if (it.length <= 4 && it.all(Char::isDigit)) pin2 = it },
                        label = { Text("Повторите ПИН") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (pin1.length != 4 || pin1 != pin2) {
                        viewModel.postToast("Введите два одинаковых 4-значных ПИН-кода")
                        return@Button
                    }
                    AutoPenGraph.appLockManager.updatePin(pin1)
                        .onSuccess {
                            showChangePinDialog = false
                            viewModel.postToast("ПИН-код обновлён")
                        }
                        .onFailure { viewModel.postToast(it.localizedMessage ?: "Ошибка ПИН-кода") }
                }) { Text("Сохранить") }
            },
            dismissButton = {
                TextButton(onClick = { showChangePinDialog = false }) { Text("Отмена") }
            }
        )
    }

    if (showResetE2eeDialog) {
        var newPass by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showResetE2eeDialog = false },
            title = { Text("Сменить ключ E2EE") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Заметки с этого устройства будут заново зашифрованы новой фразой (минимум 6 символов) и загружены в облако.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = newPass,
                        onValueChange = { newPass = it },
                        label = { Text("Новая кодовая фраза") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    cloudSyncViewModel?.setupNewVaultPassphrase(newPass) { res ->
                        res.onSuccess {
                            showResetE2eeDialog = false
                            viewModel.postToast("Ключ E2EE обновлён, локальные заметки перешифрованы")
                        }.onFailure { err ->
                            viewModel.postToast(err.localizedMessage ?: "Ошибка смены ключа")
                        }
                    }
                }) { Text("Применить") }
            },
            dismissButton = {
                TextButton(onClick = { showResetE2eeDialog = false }) { Text("Отмена") }
            }
        )
    }

    if (showWipeConfirm) {
        AlertDialog(
            onDismissRequest = { showWipeConfirm = false },
            title = { Text("Удалить все данные?") },
            text = { Text("Будут удалены все заметки, история версий, словарь, пользовательские стили и зашифрованные ключи API.") },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.wipeAllUserData()
                        showWipeConfirm = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Удалить всё") }
            },
            dismissButton = { TextButton(onClick = { showWipeConfirm = false }) { Text("Отмена") } }
        )
    }
}

@Composable
private fun JemmaShareSettingsHeroBanner(
    onShareApk: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(24.dp),
        border = BorderStroke(1.dp, Color(0x5538BDF8)),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF070D19)),
        modifier = Modifier
            .fillMaxWidth()
            .height(176.dp)
            .testTag("settings_jemma_hero_banner")
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Image(
                painter = painterResource(id = R.drawable.banner_jemma_share),
                contentDescription = "Джемма — Понравилось? Перешли другу!",
                contentScale = ContentScale.Crop,
                alignment = Alignment.CenterStart,
                modifier = Modifier.fillMaxSize()
            )
            // Atmospheric gradient spreading across the banner to the right
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.horizontalGradient(
                            0.0f to Color.Transparent,
                            0.28f to Color(0x22070D19),
                            0.50f to Color(0xCC070D19),
                            1.0f to Color(0xF6060B15)
                        )
                    )
            )
            Column(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .fillMaxWidth(0.66f)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = Color(0xCC0F172A),
                    border = BorderStroke(1.dp, Color(0x6638BDF8)),
                    modifier = Modifier.padding(bottom = 4.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_vnutryanka_seal),
                            contentDescription = "Внутрянка WorkShop",
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "Vnutryanka edition",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF38BDF8)
                        )
                    }
                }
                Text(
                    text = "Понравилось?\nПерешли другу!",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color(0xFFF8FAFC),
                    textAlign = TextAlign.End
                )
                Spacer(modifier = Modifier.height(6.dp))
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xFF0284C7),
                    border = BorderStroke(1.dp, Color(0xFF7DD3FC)),
                    onClick = onShareApk,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("settings_share_apk_button")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Share,
                            contentDescription = "Поделиться",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                        Column(horizontalAlignment = Alignment.Start) {
                            Text(
                                text = "Поделиться как...",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFFE0F2FE)
                            )
                            Text(
                                text = "готовым APK актуальной версии",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun shareInstalledApk(context: Context) {
    try {
        val appInfo = context.applicationInfo
        val sourceApk = File(appInfo.sourceDir)
        if (!sourceApk.exists()) {
            Toast.makeText(context, "APK не найден на устройстве", Toast.LENGTH_SHORT).show()
            return
        }
        val cacheFolder = File(context.cacheDir, "shared_apk")
        if (!cacheFolder.exists()) {
            cacheFolder.mkdirs()
        }
        val targetApk = File(cacheFolder, "Cough-n-Noir.apk")
        sourceApk.copyTo(targetApk, overwrite = true)
        val apkUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            targetApk
        )
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "application/vnd.android.package-archive"
            putExtra(Intent.EXTRA_STREAM, apkUri)
            putExtra(Intent.EXTRA_SUBJECT, "Cough-n-Noir. Vnutryanka edition (APK)")
            putExtra(Intent.EXTRA_TEXT, "Держи актуальный готовый APK приложения Cough-n-Noir (Vnutryanka edition)!")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(shareIntent, "Поделиться как... готовым APK").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    } catch (e: Exception) {
        Toast.makeText(
            context,
            "Не удалось отправить APK: ${e.localizedMessage ?: e.message}",
            Toast.LENGTH_LONG
        ).show()
    }
}

@Composable
private fun SettingsQuickNavTilesGrid(
    anchors: List<SettingsSectionAnchor>,
    activeSectionIndex: Int,
    liquidGlassActive: Boolean,
    onOpenModelsCatalog: () -> Unit = {},
    onSelectAnchor: (SettingsSectionAnchor) -> Unit
) {
    StudioCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("settings_quick_nav_tiles")
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp)
        ) {
            val columns = if (maxWidth >= 560.dp) 5 else 2
            val rows = anchors.chunked(columns)
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Разделы настроек",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.8f),
                            onClick = onOpenModelsCatalog,
                            modifier = Modifier.testTag("quick_nav_models_catalog")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "Каталог моделей",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Icon(
                                    Icons.Default.NorthEast,
                                    contentDescription = null,
                                    modifier = Modifier.size(12.dp),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        Text(
                            text = "${anchors.size} разделов",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                rows.forEach { rowAnchors ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        rowAnchors.forEach { anchor ->
                            val selected = activeSectionIndex == anchor.itemIndex
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = when {
                                    selected -> MaterialTheme.colorScheme.primaryContainer.copy(
                                        alpha = if (liquidGlassActive) 0.88f else 1f
                                    )
                                    liquidGlassActive -> MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.68f)
                                    else -> MaterialTheme.colorScheme.surfaceContainerHigh
                                },
                                border = BorderStroke(
                                    width = if (selected) 1.5.dp else 1.dp,
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                                    }
                                ),
                                onClick = { onSelectAnchor(anchor) },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("settings_link_${anchor.id}")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = anchor.icon,
                                        contentDescription = null,
                                        tint = if (selected) {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.primary
                                        },
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = anchor.label,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (selected) {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                        repeat(columns - rowAnchors.size) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

private data class SettingsSectionAnchor(
    val id: String,
    val label: String,
    val itemIndex: Int,
    val icon: ImageVector
)

@Composable
private fun SettingsCard(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    sectionId: String = "",
    onScrollToTop: (() -> Unit)? = null,
    liquidGlassActive: Boolean = false,
    content: @Composable () -> Unit
) {
    StudioCard(
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f)
                )
                if (onScrollToTop != null) {
                    TextButton(
                        onClick = onScrollToTop,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag(if (sectionId.isNotBlank()) "settings_top_btn_$sectionId" else "settings_top_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.ArrowUpward,
                            contentDescription = "Вверх страницы",
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("в.верх")
                    }
                }
            }
            content()
        }
    }
}

@Composable
private fun GetKeyLinkButton(
    label: String,
    contentDesc: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
        onClick = onClick,
        modifier = modifier.heightIn(min = 48.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSecondaryContainer
            )
            Icon(
                imageVector = Icons.Default.NorthEast,
                contentDescription = contentDesc,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
private fun SettingSwitch(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
