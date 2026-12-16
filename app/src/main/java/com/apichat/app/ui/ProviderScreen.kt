package com.apichat.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.apichat.app.api.ChatApi
import com.apichat.app.data.Provider
import com.apichat.app.data.ProviderPresets
import kotlinx.coroutines.launch

@Composable
fun ProviderScreen(viewModel: ChatViewModel, onBack: () -> Unit) {
    val providers by viewModel.providers.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<Provider?>(null) }
    var creating by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<Provider?>(null) }

    Scaffold(
        containerColor = androidx.compose.ui.graphics.Color.Transparent,
        topBar = {
            PageTopBar(
                title = "供应商管理",
                onBack = onBack,
                actions = {
                    IconButton(onClick = { creating = true }) {
                        Icon(
                            imageVector = Icons.Outlined.Add,
                            contentDescription = "添加供应商",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = "任意 API，随意切换",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "支持所有 OpenAI 兼容接口、Anthropic 原生接口，以及火山方舟 Seedance、通义万相文生视频。填写 Base URL、API Key 和模型名即可使用。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (providers.isEmpty()) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 48.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "还没有供应商",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "点击右上角 + 添加你的第一个 API",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            items(providers, key = { it.id }) { provider ->
                ProviderCard(
                    provider = provider,
                    onClick = { editing = provider },
                    onDelete = { deleting = provider }
                )
            }

            item { Spacer(Modifier.height(24.dp)) }
        }
    }

    if (creating || editing != null) {
        ProviderEditorDialog(
            provider = editing,
            onDismiss = {
                creating = false
                editing = null
            },
            onSave = { name, protocol, baseUrl, apiKey, models ->
                viewModel.saveProvider(editing, name, protocol, baseUrl, apiKey, models)
                creating = false
                editing = null
            }
        )
    }

    deleting?.let { provider ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("删除供应商") },
            text = { Text("确定删除「${provider.name}」吗？已存在的对话仍会保留。") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deleteProvider(provider)
                    deleting = null
                }) {
                    Text("删除", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleting = null }) { Text("取消") }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProviderCard(
    provider: Provider,
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = provider.name,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(Modifier.width(8.dp))
                        ProtocolTag(provider.protocol)
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = provider.baseUrl,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Outlined.Delete,
                        contentDescription = "删除",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            if (provider.modelList.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    provider.modelList.take(8).forEach { model ->
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = model,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                    if (provider.modelList.size > 8) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = "+${provider.modelList.size - 8}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Outlined.Key,
                    contentDescription = null,
                    tint = if (provider.apiKey.isBlank()) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.primary
                    },
                    modifier = Modifier.size(14.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (provider.apiKey.isBlank()) "未填写 API Key" else "API Key 已配置",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (provider.apiKey.isBlank()) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.primary
                    }
                )
            }
        }
    }
}

@Composable
private fun ProtocolTag(protocol: String) {
    val label = when (protocol) {
        Provider.PROTOCOL_ANTHROPIC -> "Anthropic"
        Provider.PROTOCOL_RESPONSES -> "Responses"
        Provider.PROTOCOL_VOLC_VIDEO -> "火山方舟·视频"
        Provider.PROTOCOL_WANX_VIDEO -> "通义万相·视频"
        else -> "OpenAI 兼容"
    }
    Surface(
        color = MaterialTheme.colorScheme.primaryContainer,
        shape = RoundedCornerShape(6.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

@Composable
private fun ProviderEditorDialog(
    provider: Provider?,
    onDismiss: () -> Unit,
    onSave: (name: String, protocol: String, baseUrl: String, apiKey: String, models: String) -> Unit
) {
    var name by remember(provider) { mutableStateOf(provider?.name.orEmpty()) }
    var protocol by remember(provider) { mutableStateOf(provider?.protocol ?: Provider.PROTOCOL_OPENAI) }
    var baseUrl by remember(provider) { mutableStateOf(provider?.baseUrl.orEmpty()) }
    var apiKey by remember(provider) { mutableStateOf(provider?.apiKey.orEmpty()) }
    var models by remember(provider) { mutableStateOf(provider?.models.orEmpty()) }
    var showKey by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var loadingModels by remember { mutableStateOf(false) }
    var fetchedModels by remember { mutableStateOf<List<String>>(emptyList()) }
    var showModelPicker by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .fillMaxHeight(0.9f)
                .imePadding(),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, end = 8.dp, top = 12.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (provider == null) "添加供应商" else "编辑供应商",
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Outlined.Close, contentDescription = "关闭")
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 16.dp)
                ) {
                    if (provider == null) {
                        Text(
                            text = "快速填充",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(8.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(ProviderPresets.all) { preset ->
                                FilterChip(
                                    selected = false,
                                    onClick = {
                                        if (preset.name.isNotBlank()) name = preset.name
                                        protocol = preset.protocol
                                        baseUrl = preset.baseUrl
                                        models = preset.models.joinToString(",")
                                        error = null
                                    },
                                    label = { Text(preset.label) }
                                )
                            }
                        }
                        Spacer(Modifier.height(16.dp))
                    }

                    FieldLabel("名称")
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        singleLine = true,
                        placeholder = { Text("例如 DeepSeek") },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(Modifier.height(14.dp))
                    FieldLabel("协议")
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ProtocolChip(
                            label = "OpenAI 兼容",
                            selected = protocol == Provider.PROTOCOL_OPENAI,
                            onClick = { protocol = Provider.PROTOCOL_OPENAI }
                        )
                        ProtocolChip(
                            label = "Anthropic",
                            selected = protocol == Provider.PROTOCOL_ANTHROPIC,
                            onClick = { protocol = Provider.PROTOCOL_ANTHROPIC }
                        )
                        ProtocolChip(
                            label = "Responses（音视频）",
                            selected = protocol == Provider.PROTOCOL_RESPONSES,
                            onClick = { protocol = Provider.PROTOCOL_RESPONSES }
                        )
                        ProtocolChip(
                            label = "火山方舟·视频",
                            selected = protocol == Provider.PROTOCOL_VOLC_VIDEO,
                            onClick = { protocol = Provider.PROTOCOL_VOLC_VIDEO }
                        )
                        ProtocolChip(
                            label = "通义万相·视频",
                            selected = protocol == Provider.PROTOCOL_WANX_VIDEO,
                            onClick = { protocol = Provider.PROTOCOL_WANX_VIDEO }
                        )
                    }

                    Spacer(Modifier.height(14.dp))
                    FieldLabel("Base URL")
                    OutlinedTextField(
                        value = baseUrl,
                        onValueChange = { baseUrl = it },
                        singleLine = true,
                        placeholder = { Text("https://api.deepseek.com/v1") },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "需包含版本路径，例如 /v1；接口路径会自动拼接。",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Spacer(Modifier.height(14.dp))
                    FieldLabel("API Key")
                    OutlinedTextField(
                        value = apiKey,
                        onValueChange = { apiKey = it },
                        singleLine = true,
                        placeholder = { Text("sk-...") },
                        shape = RoundedCornerShape(12.dp),
                        visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        trailingIcon = {
                            IconButton(onClick = { showKey = !showKey }) {
                                Icon(
                                    imageVector = if (showKey) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                    contentDescription = if (showKey) "隐藏" else "显示"
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FieldLabel("模型列表")
                        if (protocol == Provider.PROTOCOL_OPENAI ||
                            protocol == Provider.PROTOCOL_RESPONSES
                        ) {
                            TextButton(
                                enabled = !loadingModels,
                                onClick = {
                                    if (baseUrl.isBlank() || apiKey.isBlank()) {
                                        error = "请先填写 Base URL 和 API Key"
                                        return@TextButton
                                    }
                                    loadingModels = true
                                    error = null
                                    scope.launch {
                                        runCatching { ChatApi.fetchModels(baseUrl, apiKey) }
                                            .onSuccess { list ->
                                                if (list.isEmpty()) {
                                                    error = "接口没有返回模型"
                                                } else {
                                                    fetchedModels = list.sorted()
                                                    showModelPicker = true
                                                }
                                            }
                                            .onFailure {
                                                error = "获取模型失败：${it.message ?: "网络错误"}"
                                            }
                                        loadingModels = false
                                    }
                                }
                            ) {
                                if (loadingModels) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(14.dp),
                                        strokeWidth = 2.dp
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text("获取中")
                                } else {
                                    Text("自动获取")
                                }
                            }
                        }
                    }
                    OutlinedTextField(
                        value = models,
                        onValueChange = { models = it },
                        minLines = 3,
                        placeholder = { Text("deepseek-chat, deepseek-reasoner") },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "多个模型用逗号或换行分隔，聊天时可随时切换。",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    error?.let {
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = it,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    TextButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
                        Text("取消")
                    }
                    Button(
                        onClick = {
                            val cleanName = name.trim()
                            val cleanUrl = baseUrl.trim()
                            val cleanModels = models.split(',', '\n')
                                .map { it.trim() }
                                .filter { it.isNotEmpty() }
                                .distinct()
                                .joinToString(",")
                            when {
                                cleanName.isEmpty() -> error = "请填写供应商名称"
                                cleanUrl.isEmpty() -> error = "请填写 Base URL"
                                !cleanUrl.startsWith("http") -> error = "Base URL 需要以 http:// 或 https:// 开头"
                                cleanModels.isEmpty() -> error = "请至少填写一个模型"
                                else -> onSave(
                                    cleanName,
                                    protocol,
                                    cleanUrl,
                                    apiKey.trim(),
                                    cleanModels
                                )
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("保存")
                    }
                }
            }
        }
    }

    if (showModelPicker && fetchedModels.isNotEmpty()) {
        ModelPickerDialog(
            models = fetchedModels,
            existing = models,
            onDismiss = { showModelPicker = false },
            onConfirm = { picked ->
                val existingList = models.split(',', '\n')
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                val merged = (existingList + picked).distinct()
                models = merged.joinToString(", ")
                showModelPicker = false
            }
        )
    }
}

@Composable
private fun FieldLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        fontWeight = FontWeight.Medium,
        modifier = Modifier.padding(bottom = 6.dp)
    )
}

@Composable
private fun ModelPickerDialog(
    models: List<String>,
    existing: String,
    onDismiss: () -> Unit,
    onConfirm: (List<String>) -> Unit
) {
    val existingSet = remember(existing) {
        existing.split(',', '\n').map { it.trim() }.filter { it.isNotEmpty() }.toSet()
    }
    val initial = remember(models, existingSet) { models.map { existingSet.contains(it) } }
    val checked = remember(models) { mutableStateListOf<Boolean>(*initial.toTypedArray()) }
    var query by remember { mutableStateOf("") }
    val filtered = remember(models, query) {
        if (query.isBlank()) models.mapIndexed { i, m -> i to m }
        else models.mapIndexed { i, m -> i to m }
            .filter { (_, m) -> m.contains(query, ignoreCase = true) }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("选择模型（${models.size} 个可用）") },
        text = {
            Column {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    placeholder = { Text("搜索模型…") },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "已选 ${checked.count { it }} 个，确认后会追加到模型列表（不覆盖手动输入）",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                LazyColumn(
                    modifier = Modifier.heightIn(max = 360.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    items(filtered) { (index, model) ->
                        val already = existingSet.contains(model)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { checked[index] = !checked[index] }
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = checked[index],
                                onCheckedChange = { checked[index] = it },
                                enabled = !already
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = model,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f)
                            )
                            if (already) {
                                Text(
                                    text = "已在列表中",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val picked = models.filterIndexed { i, _ -> checked[i] }
                    onConfirm(picked)
                },
                enabled = checked.any { it }
            ) {
                Text("添加 ${checked.count { it }} 个")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}

@Composable
private fun ProtocolChip(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label) }
    )
}
