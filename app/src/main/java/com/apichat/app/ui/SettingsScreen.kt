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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.clickable
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteOutline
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.apichat.app.BuildConfig
import com.apichat.app.api.WebSearch
import com.apichat.app.data.ChatPreset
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
    val providers by viewModel.providers.collectAsStateWithLifecycle()

    var temperature by remember { mutableStateOf(settings.temperature) }
    var maxTokensText by remember { mutableStateOf(settings.maxTokens.toString()) }
    var systemPrompt by remember { mutableStateOf(settings.systemPrompt) }
    var searchKeyDraft by remember { mutableStateOf("") }
    var editingSearchKey by remember { mutableStateOf(settings.searchApiKey.isBlank()) }
    var editingPreset by remember { mutableStateOf<ChatPreset?>(null) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    editingPreset?.let { preset ->
        PresetEditorDialog(
            origin = preset.takeIf { it.id != 0L },
            onDismiss = { editingPreset = null },
            onSave = { saved ->
                settings.savePreset(saved)
                editingPreset = null
            }
        )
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
            }

            SettingsSection(title = "模式预设") {
                Text(
                    text = "把提示词、温度、推理档和工具开关打包成一个模式，聊天页顶部一键切换。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                settings.presets.forEach { preset ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { editingPreset = preset }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = listOf(preset.emoji, preset.name)
                                .filter { it.isNotBlank() }
                                .joinToString(" "),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = buildString {
                                append(preset.effort.ifBlank { "跟随" })
                                preset.temperature?.let { append(" · ${String.format(Locale.US, "%.1f", it)}") }
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        IconButton(onClick = { settings.deletePreset(preset.id) }) {
                            Icon(
                                imageVector = Icons.Filled.DeleteOutline,
                                contentDescription = "删除",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { editingPreset = ChatPreset(id = 0L, name = "") },
                        shape = RoundedCornerShape(12.dp)
                    ) { Text("新建模式") }
                    OutlinedButton(
                        onClick = { settings.seedPresetsIfEmpty() },
                        shape = RoundedCornerShape(12.dp)
                    ) { Text("恢复默认") }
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
                        label = "medium",
                        selected = settings.reasoningEffort == "medium",
                        onClick = { settings.updateReasoningEffort("medium") }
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
                    text = "auto 不发送推理参数，由模型自行决定；low / medium / high / max 作为 reasoning_effort 发送给支持的 OpenAI 兼容模型。若接口提示不支持，请用 auto。",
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

            SettingsSection(title = "图像理解（可选）") {
                Text(
                    text = "识图优先用当前会话的模型：它会看图就直接发原图，效果最好也不多花一次请求。只有当前模型看不了图时，才回退到这里指定的视觉模型生成文字描述。留空则看不了图时只提示，不额外请求。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ThemeChip(
                        label = "关闭",
                        selected = settings.visionModel.isBlank(),
                        onClick = { settings.updateVisionModel(null, "") }
                    )
                    providers.filter { !it.isVideo }.forEach { provider ->
                        ThemeChip(
                            label = provider.name,
                            selected = settings.visionProviderId == provider.id &&
                                settings.visionModel.isNotBlank(),
                            onClick = {
                                settings.updateVisionModel(
                                    provider.id,
                                    settings.visionModel.ifBlank {
                                        provider.modelList.firstOrNull().orEmpty()
                                    }
                                )
                            }
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = settings.visionModel,
                    onValueChange = { settings.updateVisionModel(settings.visionProviderId, it) },
                    singleLine = true,
                    placeholder = { Text("模型名，如 glm-4v-flash") },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "填支持图像输入的模型（如 glm-4v-flash、qwen-vl-max、doubao-seed-1-6），使用所选供应商的 Key。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            SettingsSection(title = "视频附件") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "视频直传",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "把原始视频（含原声音轨）直接发给模型（video_url），模型可以视听结合。豆包、通义，以及 gpt-4o/5/6、gemini、*-vl、omni 这类原生多模态模型会自动直传，中转站按模型名判断；打开后对任意 OpenAI 兼容接口放行，失败会自动回退关键帧。",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = settings.videoDirect,
                        onCheckedChange = { settings.updateVideoDirect(it) }
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "直传上限 15 MB；更大的视频或模型不支持时，仍按 6 张关键帧发送。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(Modifier.height(14.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Spacer(Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "直传时附带关键帧兜底",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "开着更保险：接口把视频吞掉也还能看见画面。关掉就只发原文件、一张图都不附——用来验证中转到底有没有把视频交给模型：关掉后模型还能描述画面，说明视频到了；说「什么都没收到」，就是被中转吞了。",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = settings.videoFramesFallback,
                        onCheckedChange = { settings.updateVideoFramesFallback(it) }
                    )
                }
            }

            SettingsSection(title = "文件读写") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "允许模型产出文件",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "开启后模型可以调用 file_write 写文件、file_read 读回、file_list 列出，产出放在侧边栏「文件产物」里，支持打开、分享和导出到下载目录。",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = settings.fileToolsEnabled,
                        onCheckedChange = { settings.updateFileToolsEnabled(it) }
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "只写文本类文件（md / txt / csv / json / html / 代码），单文件上限 200 KB；接口不支持工具调用时会自动关掉工具重发。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            SettingsSection(title = "联网搜索") {
                Text(
                    text = "开启后，模型会在需要实时信息时自行调用搜索工具；搜索服务需单独申请 API Key。",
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
                            text = "启用联网搜索",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (settings.searchApiKey.isBlank()) {
                                "填写下方 Key 后生效"
                            } else {
                                "由模型决定何时搜索"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = settings.webSearchEnabled,
                        onCheckedChange = { settings.updateWebSearchEnabled(it) }
                    )
                }
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemeChip(
                        label = "博查",
                        selected = settings.searchProvider == SettingsStore.SEARCH_BOCHA,
                        onClick = { settings.updateSearchProvider(SettingsStore.SEARCH_BOCHA) }
                    )
                    ThemeChip(
                        label = "Tavily",
                        selected = settings.searchProvider == SettingsStore.SEARCH_TAVILY,
                        onClick = { settings.updateSearchProvider(SettingsStore.SEARCH_TAVILY) }
                    )
                }
                Spacer(Modifier.height(10.dp))
                if (editingSearchKey) {
                    OutlinedTextField(
                        value = searchKeyDraft,
                        onValueChange = { searchKeyDraft = it },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        placeholder = { Text("粘贴搜索服务 API Key") },
                        trailingIcon = {
                            TextButton(
                                onClick = {
                                    val clean = searchKeyDraft.trim()
                                    if (clean.isNotEmpty()) {
                                        settings.updateSearchApiKey(clean)
                                        searchKeyDraft = ""
                                        editingSearchKey = false
                                    }
                                },
                                enabled = searchKeyDraft.isNotBlank()
                            ) {
                                Text("保存")
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    Surface(
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 14.dp, end = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "API Key 已保存",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = { editingSearchKey = true }) {
                                Text("更换")
                            }
                            TextButton(onClick = {
                                settings.updateSearchApiKey("")
                                searchKeyDraft = ""
                                editingSearchKey = true
                            }) {
                                Text("清除", color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "博查：open.bochaai.com；Tavily：tavily.com。Key 仅保存在本机，搜索会消耗对应服务额度。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            val key = settings.searchApiKey
                            if (key.isBlank()) {
                                Toast.makeText(context, "先保存搜索 Key", Toast.LENGTH_SHORT).show()
                            } else {
                                scope.launch {
                                    Toast.makeText(context, "正在测试搜索…", Toast.LENGTH_SHORT).show()
                                    val result = runCatching {
                                        WebSearch.search(settings.searchProvider, key, "今天的热点新闻")
                                    }
                                    result.onSuccess {
                                        Toast.makeText(
                                            context,
                                            "搜索正常，返回 ${it.length} 字",
                                            Toast.LENGTH_LONG
                                        ).show()
                                    }.onFailure {
                                        Toast.makeText(
                                            context,
                                            it.message ?: "搜索失败",
                                            Toast.LENGTH_LONG
                                        ).show()
                                    }
                                }
                            }
                        },
                        shape = RoundedCornerShape(12.dp)
                    ) { Text("测试搜索") }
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
                            text = "版本 ${BuildConfig.VERSION_NAME}",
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
