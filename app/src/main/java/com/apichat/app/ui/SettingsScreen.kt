package com.apichat.app.ui

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.apichat.app.data.SettingsStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    viewModel: ChatViewModel,
    onBack: () -> Unit,
    onOpenMemory: () -> Unit = {}
) {
    val settings = viewModel.settings

    var temperature by remember { mutableStateOf(settings.temperature) }
    var maxTokensText by remember { mutableStateOf(settings.maxTokens.toString()) }
    var systemPrompt by remember { mutableStateOf(settings.systemPrompt) }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pickBackground = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val saved = withContext(Dispatchers.IO) {
                runCatching {
                    val dir = File(context.filesDir, "backgrounds").apply { mkdirs() }
                    val file = File(dir, "bg_${System.currentTimeMillis()}.jpg")
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        file.outputStream().use { output -> input.copyTo(output) }
                    } ?: return@runCatching null
                    file.absolutePath
                }.getOrNull()
            }
            if (saved != null) {
                val old = settings.backgroundImagePath
                if (old.isNotBlank() && old != saved) {
                    withContext(Dispatchers.IO) { runCatching { File(old).delete() } }
                }
                settings.updateBackgroundImage(saved)
                settings.updateBackgroundMode(SettingsStore.BG_CUSTOM)
            } else {
                Toast.makeText(context, "读取图片失败", Toast.LENGTH_SHORT).show()
            }
        }
    }

    Scaffold(
        containerColor = androidx.compose.ui.graphics.Color.Transparent,
        topBar = { PageTopBar(title = "设置", onBack = onBack) }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            SettingsSection(title = "外观") {
                Text(
                    text = "主题模式",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemeChip(
                        label = "跟随系统",
                        selected = settings.themeMode == SettingsStore.THEME_SYSTEM,
                        onClick = { settings.updateThemeMode(SettingsStore.THEME_SYSTEM) }
                    )
                    ThemeChip(
                        label = "浅色",
                        selected = settings.themeMode == SettingsStore.THEME_LIGHT,
                        onClick = { settings.updateThemeMode(SettingsStore.THEME_LIGHT) }
                    )
                    ThemeChip(
                        label = "深色",
                        selected = settings.themeMode == SettingsStore.THEME_DARK,
                        onClick = { settings.updateThemeMode(SettingsStore.THEME_DARK) }
                    )
                }

                Spacer(Modifier.height(16.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Spacer(Modifier.height(16.dp))

                Text(
                    text = "页面背景",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemeChip(
                        label = "纯白",
                        selected = settings.backgroundMode == SettingsStore.BG_WHITE,
                        onClick = { settings.updateBackgroundMode(SettingsStore.BG_WHITE) }
                    )
                    ThemeChip(
                        label = "青绿粒子",
                        selected = settings.backgroundMode == SettingsStore.BG_NEBULA,
                        onClick = { settings.updateBackgroundMode(SettingsStore.BG_NEBULA) }
                    )
                    ThemeChip(
                        label = "自定义",
                        selected = settings.backgroundMode == SettingsStore.BG_CUSTOM,
                        onClick = {
                            if (settings.backgroundImagePath.isBlank()) {
                                pickBackground.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            } else {
                                settings.updateBackgroundMode(SettingsStore.BG_CUSTOM)
                            }
                        }
                    )
                }
                if (settings.backgroundMode == SettingsStore.BG_CUSTOM) {
                    Spacer(Modifier.height(6.dp))
                    TextButton(onClick = {
                        pickBackground.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    }) {
                        Text("更换背景图片")
                    }
                }
            }

            SettingsSection(title = "生成参数") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "温度",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = String.format(Locale.US, "%.1f", temperature),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Slider(
                    value = temperature,
                    onValueChange = { temperature = it },
                    onValueChangeFinished = {
                        val rounded = (temperature * 10).roundToInt() / 10f
                        settings.updateTemperature(rounded)
                    },
                    valueRange = 0f..2f
                )
                Text(
                    text = "数值越低回答越稳定，越高越有创造性。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(Modifier.height(16.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Spacer(Modifier.height(16.dp))

                Text(
                    text = "最大输出 tokens",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = maxTokensText,
                    onValueChange = { value ->
                        if (value.length <= 5 && value.all { it.isDigit() }) {
                            maxTokensText = value
                            value.toIntOrNull()?.let {
                                if (it in 64..32768) settings.updateMaxTokens(it)
                            }
                        }
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "范围 64 - 32768，不同模型的上限可能不同。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(Modifier.height(16.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Spacer(Modifier.height(16.dp))

                Text(
                    text = "推理等级",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemeChip(
                        label = "auto",
                        selected = settings.reasoningEffort.isEmpty(),
                        onClick = { settings.updateReasoningEffort("") }
                    )
                    ThemeChip(
                        label = "low",
                        selected = settings.reasoningEffort == "low",
                        onClick = { settings.updateReasoningEffort("low") }
                    )
                    ThemeChip(
                        label = "high",
                        selected = settings.reasoningEffort == "high",
                        onClick = { settings.updateReasoningEffort("high") }
                    )
                    ThemeChip(
                        label = "max",
                        selected = settings.reasoningEffort == "max",
                        onClick = { settings.updateReasoningEffort("max") }
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "auto 不发送推理参数，由模型自行决定；low / high / max 作为 reasoning_effort 发送给支持的 OpenAI 兼容模型。若接口提示不支持，请用 auto。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            SettingsSection(title = "系统提示词") {
                Text(
                    text = "会作为 system 消息附加到每次请求，用来设定助手的角色与风格。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = systemPrompt,
                    onValueChange = {
                        systemPrompt = it
                        settings.updateSystemPrompt(it)
                    },
                    minLines = 4,
                    maxLines = 8,
                    placeholder = { Text("例如：你是一个简洁、专业的中文助手。") },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            SettingsSection(title = "星云记忆") {
                Text(
                    text = "长期记忆保存在本机：对话中自动提炼，发送前按相关度召回注入；旧记忆会随时间沉底但不删除。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "启用记忆",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "关闭后不再召回与写入",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = settings.memoryEnabled,
                        onCheckedChange = { settings.updateMemoryEnabled(it) }
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "自动提炼",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "每轮回复后提取值得记住的信息",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = settings.memoryAutoWrite,
                        onCheckedChange = { settings.updateMemoryAutoWrite(it) },
                        enabled = settings.memoryEnabled
                    )
                }
                Spacer(Modifier.height(4.dp))
                TextButton(onClick = onOpenMemory, contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)) {
                    Text("打开星云记忆")
                }
            }

            SettingsSection(title = "关于") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LogoBadge(size = 42.dp)
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "枢流",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "版本 2.6.3",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    text = "一个纯粹的 API 聊天客户端：不绑定任何服务商，所有对话与密钥仅保存在本机。支持 OpenAI 兼容协议、Anthropic 协议，以及火山方舟、通义万相的视频生成。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                TextButton(
                    onClick = { viewModel.checkForUpdates(manual = true) },
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)
                ) {
                    Text("检查更新")
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "自动检查更新",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            text = "启动时静默检查，每天最多一次",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = settings.autoUpdateCheck,
                        onCheckedChange = { settings.updateAutoUpdateCheck(it) }
                    )
                }
            }

            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun SettingsSection(
    title: String,
    content: @Composable ColumnScope.() -> Unit
) {
    Column {
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 4.dp, bottom = 8.dp)
        )
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), content = content)
        }
    }
}

@Composable
private fun ThemeChip(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label) }
    )
}
