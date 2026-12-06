package com.example.cloud

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.KeystoreSecretVault
import com.example.notes.NotesRepository
import com.example.security.E2eeCryptoEngine
import com.example.settings.SettingsRepository
import javax.crypto.spec.SecretKeySpec
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class VaultStatus {
    CHECKING,
    NEEDS_SETUP,
    NEEDS_UNLOCK,
    UNLOCKED,
    ERROR
}

data class CloudSyncUiState(
    val userId: String = "",
    val vaultStatus: VaultStatus = VaultStatus.CHECKING,
    val vaultMeta: VaultMetaDoc? = null,
    val remoteNotesCount: Int = 0,
    val pendingLocalCount: Int = 0,
    val isSyncing: Boolean = false,
    val lastSyncedAt: Long = 0L,
    val lastSyncSummary: SyncPassSummary? = null,
    val errorMessage: String? = null
)

/**
 * Authenticated, UID-keyed ViewModel orchestrating zero-knowledge E2EE key management
 * and exposing DAL sync state backed by [NotesCloudSyncManager].
 */
class CloudSyncViewModel(
    private val cloudRepo: CloudNotesRemoteDataSource,
    private val notesRepo: NotesRepository,
    private val syncManager: NotesCloudSyncManager,
    private val e2eeEngine: E2eeCryptoEngine,
    private val secretVault: KeystoreSecretVault,
    private val settingsRepo: SettingsRepository,
    private val currentUserId: String
) : ViewModel() {

    private val _uiState = MutableStateFlow(CloudSyncUiState(userId = currentUserId))
    val uiState: StateFlow<CloudSyncUiState> = _uiState.asStateFlow()

    private val activeKeyFlow = MutableStateFlow<Pair<SecretKeySpec, Int>?>(null)
    private var syncPipelineJob: Job? = null

    init {
        startPendingCountObserver()
        startVaultObserver()
        startSyncPipeline()
    }

    private fun startPendingCountObserver() {
        viewModelScope.launch {
            notesRepo.observePendingSyncCount(currentUserId).collectLatest { pending ->
                _uiState.update { it.copy(pendingLocalCount = pending) }
            }
        }
    }

    private fun startVaultObserver() {
        viewModelScope.launch {
            cloudRepo.observeVaultMeta(currentUserId).collectLatest { res ->
                res.onSuccess { meta ->
                    if (meta == null) {
                        activeKeyFlow.value = null
                        _uiState.update {
                            it.copy(
                                vaultMeta = null,
                                vaultStatus = VaultStatus.NEEDS_SETUP,
                                errorMessage = null
                            )
                        }
                    } else {
                        val cachedB64 = secretVault.getSecret(vaultKeyStorageKey(currentUserId))
                        val unlockedKey = if (cachedB64.isNotBlank()) {
                            runCatching {
                                val key = e2eeEngine.importKeyBase64(cachedB64)
                                val canary = e2eeEngine.decryptString(
                                    meta.canaryCipherBase64,
                                    key,
                                    E2eeCryptoEngine.vaultAad(currentUserId)
                                )
                                if (canary == E2eeCryptoEngine.CANARY_PLAINTEXT) key else null
                            }.getOrNull()
                        } else null

                        if (unlockedKey != null) {
                            activeKeyFlow.value = unlockedKey to meta.keyVersion
                            _uiState.update {
                                it.copy(
                                    vaultMeta = meta,
                                    vaultStatus = VaultStatus.UNLOCKED,
                                    errorMessage = null
                                )
                            }
                        } else {
                            if (cachedB64.isNotBlank()) {
                                secretVault.putSecret(vaultKeyStorageKey(currentUserId), "")
                            }
                            activeKeyFlow.value = null
                            _uiState.update {
                                it.copy(
                                    vaultMeta = meta,
                                    vaultStatus = VaultStatus.NEEDS_UNLOCK,
                                    errorMessage = null
                                )
                            }
                        }
                    }
                }.onFailure { err ->
                    _uiState.update {
                        it.copy(
                            vaultStatus = VaultStatus.ERROR,
                            errorMessage = err.localizedMessage ?: "Ошибка подключения к облачному хранилищу"
                        )
                    }
                }
            }
        }
    }

    private fun startSyncPipeline() {
        syncPipelineJob?.cancel()
        syncPipelineJob = syncManager.startRealtimeSync(
            scope = viewModelScope,
            userId = currentUserId,
            keyFlow = activeKeyFlow,
            enabledFlow = settingsRepo.settingsFlow.map { it.cloudSyncEnabled },
            callbacks = NotesCloudSyncManager.SyncCallbacks(
                onRemoteCountUpdated = { count ->
                    _uiState.update { it.copy(remoteNotesCount = count) }
                },
                onSyncingChanged = { syncing ->
                    _uiState.update { it.copy(isSyncing = syncing) }
                },
                onSyncCompleted = { summary ->
                    _uiState.update {
                        it.copy(
                            lastSyncedAt = System.currentTimeMillis(),
                            lastSyncSummary = summary
                        )
                    }
                },
                onError = { errMsg ->
                    _uiState.update { it.copy(errorMessage = errMsg) }
                }
            )
        )
    }

    fun setupNewVaultPassphrase(passphrase: String, onResult: (Result<Unit>) -> Unit) {
        if (passphrase.length < 6) {
            onResult(Result.failure(IllegalArgumentException("Кодовая фраза E2EE должна содержать не менее 6 символов")))
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isSyncing = true, errorMessage = null) }
            val result = runCatching {
                val existingMeta = cloudRepo.fetchVaultMetaOnce(currentUserId).getOrNull()
                val nextVersion = (existingMeta?.keyVersion ?: 0) + 1
                val artifacts = e2eeEngine.createVaultArtifacts(currentUserId, passphrase.toCharArray())
                cloudRepo.createOrUpdateVaultMeta(currentUserId, artifacts, nextVersion).getOrThrow()
                secretVault.putSecret(vaultKeyStorageKey(currentUserId), artifacts.derivedKeyBase64)
                val key = e2eeEngine.importKeyBase64(artifacts.derivedKeyBase64)
                notesRepo.markAllNotesDirtyForCloudSync(currentUserId)
                activeKeyFlow.value = key to nextVersion
                _uiState.update { it.copy(vaultStatus = VaultStatus.UNLOCKED, errorMessage = null) }
                syncManager.syncNow(currentUserId, key, nextVersion, forceUploadAll = false).getOrThrow()
                Unit
            }.onFailure { err ->
                if (err is CancellationException) throw err
                _uiState.update { it.copy(errorMessage = err.localizedMessage) }
            }
            _uiState.update { it.copy(isSyncing = false) }
            onResult(result)
        }
    }

    fun unlockExistingVault(passphrase: String, onResult: (Result<Unit>) -> Unit) {
        if (passphrase.isEmpty()) {
            onResult(Result.failure(IllegalArgumentException("Введите кодовую фразу E2EE")))
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isSyncing = true, errorMessage = null) }
            val result = runCatching {
                val meta = _uiState.value.vaultMeta
                    ?: cloudRepo.fetchVaultMetaOnce(currentUserId).getOrThrow()
                    ?: throw IllegalStateException("Сейф E2EE ещё не создан в облаке")
                val derivedB64 = e2eeEngine.unlockWithPassphrase(
                    userId = currentUserId,
                    passphrase = passphrase.toCharArray(),
                    saltBase64 = meta.kdfSaltBase64,
                    iterations = meta.kdfIterations,
                    canaryCipherBase64 = meta.canaryCipherBase64
                ).getOrElse {
                    throw IllegalArgumentException("Неверная кодовая фраза E2EE")
                }
                secretVault.putSecret(vaultKeyStorageKey(currentUserId), derivedB64)
                val key = e2eeEngine.importKeyBase64(derivedB64)
                activeKeyFlow.value = key to meta.keyVersion
                _uiState.update { it.copy(vaultStatus = VaultStatus.UNLOCKED, vaultMeta = meta, errorMessage = null) }
                syncManager.syncNow(currentUserId, key, meta.keyVersion, forceUploadAll = false).getOrThrow()
                Unit
            }.onFailure { err ->
                if (err is CancellationException) throw err
                _uiState.update { it.copy(errorMessage = err.localizedMessage) }
            }
            _uiState.update { it.copy(isSyncing = false) }
            onResult(result)
        }
    }

    fun triggerManualSync(onResult: ((Result<SyncPassSummary>) -> Unit)? = null) {
        val keyPair = activeKeyFlow.value ?: run {
            onResult?.invoke(Result.failure(IllegalStateException("Сначала разблокируйте E2EE-сейф")))
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isSyncing = true, errorMessage = null) }
            val result = syncManager.syncNow(
                userId = currentUserId,
                key = keyPair.first,
                keyVersion = keyPair.second,
                forceUploadAll = true
            )
            result.onSuccess { summary ->
                _uiState.update {
                    it.copy(
                        lastSyncedAt = System.currentTimeMillis(),
                        lastSyncSummary = summary,
                        errorMessage = if (summary.failedCount > 0) "Не удалось синхронизировать заметок: ${summary.failedCount}" else null
                    )
                }
            }.onFailure { err ->
                if (err is CancellationException) throw err
                _uiState.update { it.copy(errorMessage = err.localizedMessage) }
            }
            _uiState.update { it.copy(isSyncing = false) }
            onResult?.invoke(result)
        }
    }

    fun clearSessionSecretsBeforeSignOut() {
        syncPipelineJob?.cancel()
        activeKeyFlow.value = null
        secretVault.putSecret(vaultKeyStorageKey(currentUserId), "")
    }

    override fun onCleared() {
        syncPipelineJob?.cancel()
        super.onCleared()
    }

    companion object {
        fun vaultKeyStorageKey(userId: String): String = "e2ee_key_$userId"
    }
}
