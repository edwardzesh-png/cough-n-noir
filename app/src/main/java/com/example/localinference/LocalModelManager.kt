package com.example.localinference

import android.content.Context
import android.net.Uri
import com.example.database.LocalModelDao
import com.example.database.LocalModelEntity
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

class LocalModelManager(
    private val context: Context,
    private val localModelDao: LocalModelDao
) {
    private val modelsDir = File(context.filesDir, "local_models").apply { mkdirs() }

    val modelsFlow: Flow<List<LocalModelEntity>> = localModelDao.observeModels()

    suspend fun importModelFromUri(uri: Uri, kind: String, displayName: String): Result<LocalModelEntity> =
        withContext(Dispatchers.IO) {
            runCatching {
                val safeName = displayName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
                val targetFile = File(modelsDir, "${System.currentTimeMillis()}_$safeName")
                val digest = MessageDigest.getInstance("SHA-256")
                var totalBytes = 0L

                context.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(targetFile).use { out ->
                        val buf = ByteArray(64 * 1024)
                        while (true) {
                            val read = input.read(buf)
                            if (read <= 0) break
                            out.write(buf, 0, read)
                            digest.update(buf, 0, read)
                            totalBytes += read
                        }
                    }
                } ?: throw IllegalStateException("Cannot read selected model file")

                if (totalBytes < 1024L) {
                    targetFile.delete()
                    throw IllegalArgumentException("File too small to be a valid local model weight file.")
                }

                val sha256 = digest.digest().joinToString("") { "%02x".format(it) }
                val entity = LocalModelEntity(
                    id = "model_${System.currentTimeMillis()}",
                    name = displayName,
                    kind = kind,
                    filePath = targetFile.absolutePath,
                    sizeBytes = totalBytes,
                    sha256 = sha256,
                    isSelected = true
                )
                localModelDao.upsert(entity)
                localModelDao.selectModel(entity.id, kind)
                entity
            }
        }

    suspend fun verifyIntegrity(model: LocalModelEntity): Boolean = withContext(Dispatchers.IO) {
        val file = File(model.filePath)
        if (!file.exists() || file.length() != model.sizeBytes) return@withContext false
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buf)
                if (read <= 0) break
                digest.update(buf, 0, read)
            }
        }
        val actual = digest.digest().joinToString("") { "%02x".format(it) }
        actual == model.sha256
    }

    suspend fun selectModel(model: LocalModelEntity) {
        localModelDao.selectModel(model.id, model.kind)
    }

    suspend fun deleteModel(model: LocalModelEntity) = withContext(Dispatchers.IO) {
        runCatching { File(model.filePath).delete() }
        localModelDao.deleteById(model.id)
    }
}
