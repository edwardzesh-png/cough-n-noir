package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.NorthEast
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.settings.ProviderEndpointConfig
import com.example.ui.AutoPenViewModel
import kotlinx.coroutines.launch

data class ProviderKeyPortal(
    val providerId: String,
    val serviceName: String,
    val url: String
)

fun providerKeyPortal(providerId: String): ProviderKeyPortal? = when (providerId) {
    "openai_whisper", "openai" -> ProviderKeyPortal(
        providerId = providerId,
        serviceName = "OpenAI",
        url = "https://platform.openai.com/api-keys"
    )
    "groq_stt", "groq" -> ProviderKeyPortal(
        providerId = providerId,
        serviceName = "Groq",
        url = "https://console.groq.com/keys"
    )
    "google_cloud_stt", "google_cloud_tts" -> ProviderKeyPortal(
        providerId = providerId,
        serviceName = "Google Cloud",
        url = "https://console.cloud.google.com/apis/credentials"
    )
    "openrouter" -> ProviderKeyPortal(
        providerId = providerId,
        serviceName = "OpenRouter",
        url = "https://openrouter.ai/keys"
    )
    "anthropic" -> ProviderKeyPortal(
        providerId = providerId,
        serviceName = "Anthropic",
        url = "https://console.anthropic.com/settings/keys"
    )
    "deepseek" -> ProviderKeyPortal(
        providerId = providerId,
        serviceName = "DeepSeek",
        url = "https://platform.deepseek.com/api_keys"
    )
    else -> null
}

val voiceAndAiKeyPortals: List<ProviderKeyPortal> = listOf(
    ProviderKeyPortal("openai_whisper", "OpenAI Whisper", "https://platform.openai.com/api-keys"),
    ProviderKeyPortal("groq_stt", "Groq STT / LLM", "https://console.groq.com/keys"),
    ProviderKeyPortal("google_cloud_stt", "Google Cloud STT/TTS", "https://console.cloud.google.com/apis/credentials"),
    ProviderKeyPortal("openrouter", "OpenRouter", "https://openrouter.ai/keys"),
    ProviderKeyPortal("anthropic", "Anthropic", "https://console.anthropic.com/settings/keys"),
    ProviderKeyPortal("deepseek", "DeepSeek", "https://platform.deepseek.com/api_keys")
)

@Composable
fun ProviderConfigDialog(
    providerId: String,
    providerTitle: String,
    requiresApiKey: Boolean,
    viewModel: AutoPenViewModel,
    onTestConnection: suspend () -> Result<String>,
    onDismiss: () -> Unit
) {
    val uriHandler = LocalUriHandler.current
    val scope = rememberCoroutineScope()
    var baseUrl by remember { mutableStateOf("") }
    var modelName by remember { mutableStateOf("") }
    var temperature by remember { mutableFloatStateOf(0.3f) }
    var maxTokensText by remember { mutableStateOf("2048") }
    var apiKey by remember { mutableStateOf("") }
    var testResult by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(providerId) {
        val cfg = viewModel.getProviderConfig(providerId)
        baseUrl = cfg.baseUrl
        modelName = cfg.modelName
        temperature = cfg.temperature
        maxTokensText = cfg.maxTokens.toString()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(providerTitle) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = baseUrl,
                    onValueChange = { baseUrl = it },
                    label = { Text("Base URL") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = modelName,
                    onValueChange = { modelName = it },
                    label = { Text("Модель") },
                    modifier = Modifier.fillMaxWidth()
                )
                if (requiresApiKey) {
                    val hasExisting = viewModel.hasProviderKey(providerId)
                    OutlinedTextField(
                        value = apiKey,
                        onValueChange = { apiKey = it },
                        label = { Text(if (hasExisting) "API-ключ (сохранён в Keystore; введите для замены)" else "API-ключ") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    providerKeyPortal(providerId)?.let { portal ->
                        TextButton(
                            onClick = {
                                runCatching { uriHandler.openUri(portal.url) }
                                    .onFailure { viewModel.postToast("Не удалось открыть ${portal.url}") }
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("dialog_get_key_link_$providerId")
                        ) {
                            Text("Получить ключ на ${portal.serviceName}")
                            Spacer(Modifier.width(4.dp))
                            Icon(
                                imageVector = Icons.Default.NorthEast,
                                contentDescription = "Открыть страницу ключа ${portal.serviceName}",
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
                Text("Temperature: ${"%.2f".format(temperature)}", style = MaterialTheme.typography.labelMedium)
                Slider(value = temperature, onValueChange = { temperature = it }, valueRange = 0f..1.5f)
                OutlinedTextField(
                    value = maxTokensText,
                    onValueChange = { maxTokensText = it.filter(Char::isDigit) },
                    label = { Text("Max Tokens") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(
                    onClick = {
                        scope.launch {
                            viewModel.saveProviderConfig(
                                ProviderEndpointConfig(
                                    providerId = providerId,
                                    baseUrl = baseUrl,
                                    modelName = modelName,
                                    temperature = temperature,
                                    maxTokens = maxTokensText.toIntOrNull() ?: 2048
                                ),
                                apiKey.takeIf { it.isNotBlank() }
                            )
                            val res = onTestConnection()
                            testResult = res.fold(
                                onSuccess = { "OK: $it" },
                                onFailure = { "Ошибка: ${it.localizedMessage}" }
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Проверить соединение")
                }
                testResult?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                viewModel.saveProviderConfig(
                    ProviderEndpointConfig(
                        providerId = providerId,
                        baseUrl = baseUrl,
                        modelName = modelName,
                        temperature = temperature,
                        maxTokens = maxTokensText.toIntOrNull() ?: 2048
                    ),
                    apiKey.takeIf { it.isNotBlank() }
                )
                onDismiss()
            }) { Text("Сохранить") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Закрыть") } }
    )
}

@Composable
fun NewCustomStyleDialog(
    onSave: (name: String, prompt: String, tone: String, length: String) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf("") }
    var prompt by remember { mutableStateOf("") }
    var tone by remember { mutableStateOf("balanced") }
    var length by remember { mutableStateOf("medium") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Новый пользовательский стиль") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Название стиля") })
                OutlinedTextField(value = prompt, onValueChange = { prompt = it }, label = { Text("Системный промпт") }, minLines = 3)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = tone, onValueChange = { tone = it }, label = { Text("Тон") }, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = length, onValueChange = { length = it }, label = { Text("Длина") }, modifier = Modifier.weight(1f))
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                if (name.isNotBlank() && prompt.isNotBlank()) {
                    onSave(name, prompt, tone, length)
                    onDismiss()
                }
            }) { Text("Создать") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } }
    )
}
