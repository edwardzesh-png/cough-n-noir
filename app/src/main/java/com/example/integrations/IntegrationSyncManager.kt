package com.example.integrations

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.core.AutoPenGraph
import com.example.database.NoteEntity
import com.example.database.SyncQueueDao
import com.example.database.SyncQueueEntity
import com.example.settings.SettingsRepository
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

class IntegrationSyncManager(
    private val context: Context,
    private val syncQueueDao: SyncQueueDao,
    private val settingsRepository: SettingsRepository
) {
    val queueFlow: Flow<List<SyncQueueEntity>> = syncQueueDao.observeQueue()

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build()

    suspend fun enqueueNoteSync(note: NoteEntity, integrationType: String) {
        val settings = settingsRepository.currentSettings()
        val payload = JSONObject().apply {
            put("noteId", note.id)
            put("title", note.title)
            put("folder", note.folder)
            put("tags", JSONArray(note.tags))
            put("styleId", note.styleId)
            put("modelUsed", note.modelUsed)
            put("processedText", note.processedText)
            put("originalTranscript", note.originalTranscript)
            put("createdAt", note.createdAt)
        }.toString()

        val target = when (integrationType) {
            "TELEGRAM" -> "Telegram (${settings.telegramChatId.ifBlank { "no chat" }})"
            "NOTION" -> "Notion (${settings.notionDatabaseId.ifBlank { "no db" }})"
            "OBSIDIAN" -> "Obsidian (${settings.obsidianVaultLabel.ifBlank { "Vault" }})"
            "GDRIVE" -> "Google Drive (${settings.googleDriveFolder.ifBlank { "AutoPen" }})"
            else -> "${integrationType} (${settings.webhookUrl.take(36)})"
        }

        syncQueueDao.insert(
            SyncQueueEntity(
                noteId = note.id,
                integrationType = integrationType,
                targetLabel = target,
                payloadJson = payload,
                status = "PENDING"
            )
        )
        scheduleWorker()
    }

    fun scheduleWorker() {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val req = OneTimeWorkRequestBuilder<SyncQueueWorker>()
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(context.applicationContext)
            .enqueueUniqueWork("autopen_sync_queue", ExistingWorkPolicy.REPLACE, req)
    }

    suspend fun processPendingNow(): Int = withContext(Dispatchers.IO) {
        val settings = settingsRepository.currentSettings()
        val pending = syncQueueDao.getPendingOnce()
        var succeeded = 0
        pending.forEach { item ->
            val result = dispatchItem(item, settings)
            if (result.isSuccess) {
                succeeded++
                syncQueueDao.update(
                    item.copy(
                        status = "DONE",
                        attempts = item.attempts + 1,
                        lastError = null,
                        updatedAt = System.currentTimeMillis()
                    )
                )
            } else {
                syncQueueDao.update(
                    item.copy(
                        status = "RETRY",
                        attempts = item.attempts + 1,
                        lastError = result.exceptionOrNull()?.localizedMessage ?: "Sync error",
                        updatedAt = System.currentTimeMillis()
                    )
                )
            }
        }
        succeeded
    }

    private fun dispatchItem(item: SyncQueueEntity, settings: com.example.settings.AutoPenSettings): Result<Unit> =
        runCatching {
            val payload = JSONObject(item.payloadJson)
            when (item.integrationType) {
                "TELEGRAM" -> {
                    val botToken = settingsRepository.secretVault.getSecret("integration_telegram_token")
                    val chatId = settings.telegramChatId.trim()
                    if (botToken.isBlank() || chatId.isBlank()) {
                        throw IllegalStateException("Telegram bot token or chat ID missing")
                    }
                    val text = "*${payload.optString("title")}*\n\n${payload.optString("processedText")}".take(4000)
                    val body = JSONObject().apply {
                        put("chat_id", chatId)
                        put("text", text)
                        put("parse_mode", "Markdown")
                    }.toString()
                    val req = Request.Builder()
                        .url("https://api.telegram.org/bot$botToken/sendMessage")
                        .post(body.toRequestBody("application/json".toMediaType()))
                        .build()
                    client.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) throw IOException("Telegram HTTP ${resp.code}")
                    }
                }
                "NOTION" -> {
                    val token = settingsRepository.secretVault.getSecret("integration_notion_token")
                    val dbId = settings.notionDatabaseId.trim()
                    if (token.isBlank() || dbId.isBlank()) {
                        throw IllegalStateException("Notion API token or database ID missing")
                    }
                    val body = JSONObject().apply {
                        put("parent", JSONObject().put("database_id", dbId))
                        put("properties", JSONObject().apply {
                            put("Name", JSONObject().put("title", JSONArray().put(
                                JSONObject().put("text", JSONObject().put("content", payload.optString("title")))
                            )))
                        })
                        put("children", JSONArray().put(JSONObject().apply {
                            put("object", "block")
                            put("type", "paragraph")
                            put("paragraph", JSONObject().put("rich_text", JSONArray().put(
                                JSONObject().put("text", JSONObject().put("content", payload.optString("processedText").take(1900)))
                            )))
                        }))
                    }.toString()
                    val req = Request.Builder()
                        .url("https://api.notion.com/v1/pages")
                        .addHeader("Authorization", "Bearer $token")
                        .addHeader("Notion-Version", "2022-06-28")
                        .post(body.toRequestBody("application/json".toMediaType()))
                        .build()
                    client.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) throw IOException("Notion HTTP ${resp.code}")
                    }
                }
                else -> {
                    // WEBHOOK / ZAPIER / MAKE / N8N / TASKER / MACRODROID / GDRIVE BRIDGE / OBSIDIAN BRIDGE
                    val url = settings.webhookUrl.trim()
                    if (url.isBlank() || (!url.startsWith("http://") && !url.startsWith("https://"))) {
                        throw IllegalStateException("Valid HTTP/HTTPS webhook URL required for ${item.integrationType}")
                    }
                    val secret = settingsRepository.secretVault.getSecret("integration_webhook_secret")
                    val builder = Request.Builder()
                        .url(url)
                        .addHeader("X-AutoPen-Target", item.integrationType)
                        .post(item.payloadJson.toRequestBody("application/json".toMediaType()))
                    if (secret.isNotBlank()) {
                        builder.addHeader("Authorization", "Bearer $secret")
                    }
                    client.newCall(builder.build()).execute().use { resp ->
                        if (!resp.isSuccessful) throw IOException("Webhook HTTP ${resp.code}")
                    }
                }
            }
        }

    suspend fun clearDone() = syncQueueDao.clearCompleted()
}

class SyncQueueWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        AutoPenGraph.init(applicationContext)
        val processed = AutoPenGraph.syncManager.processPendingNow()
        val remaining = AutoPenGraph.database.syncQueueDao().getPendingOnce()
        return if (remaining.isEmpty() || processed > 0) Result.success() else Result.retry()
    }
}
