package com.apichat.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.apichat.app.data.ChatPreset
import java.util.Locale

/** 模式预设编辑器：名称、提示词、温度、推理档、工具开关 */
@Composable
fun PresetEditorDialog(
    origin: ChatPreset?,
    onDismiss: () -> Unit,
    onSave: (ChatPreset) -> Unit
) {
    var name by remember { mutableStateOf(origin?.name.orEmpty()) }
    var emoji by remember { mutableStateOf(origin?.emoji.orEmpty()) }
    var prompt by remember { mutableStateOf(origin?.prompt.orEmpty()) }
    var effort by remember { mutableStateOf(origin?.effort.orEmpty()) }
    var temperature by remember { mutableStateOf(origin?.temperature) }
    var webSearch by remember { mutableStateOf(origin?.webSearch) }
    var fileTools by remember { mutableStateOf(origin?.fileTools) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        title = { Text(if (origin == null) "新建模式" else "编辑模式") },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = emoji,
                        onValueChange = { emoji = it.take(2) },
                        singleLine = true,
                        label = { Text("图标") },
                        modifier = Modifier.width(96.dp)
                    )
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it.take(10) },
                        singleLine = true,
                        label = { Text("名称") },
                        modifier = Modifier.weight(1f)
                    )
                }

                OutlinedTextField(
                    value = prompt,
                    onValueChange = { prompt = it },
                    label = { Text("这个模式的提示词") },
                    placeholder = { Text("例如：只输出可直接运行的完整代码…") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )

                Text(
                    text = "温度：${temperature?.let { String.format(Locale.US, "%.1f", it) } ?: "跟随全局"}",
                    style = MaterialTheme.typography.bodySmall
                )
                Slider(
                    value = temperature ?: 0.7f,
                    onValueChange = { temperature = (it * 10).toInt() / 10f },
                    valueRange = 0f..2f
                )

                Text("推理档位", style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("" to "跟随", "low" to "low", "medium" to "medium", "high" to "high", "max" to "max")
                        .forEach { (value, label) ->
                            FilterChip(
                                selected = effort == value,
                                onClick = { effort = value },
                                label = { Text(label) }
                            )
                        }
                }

                Text("联网搜索", style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = webSearch == null,
                        onClick = { webSearch = null },
                        label = { Text("跟随全局") }
                    )
                    FilterChip(
                        selected = webSearch == true,
                        onClick = { webSearch = true },
                        label = { Text("开") }
                    )
                    FilterChip(
                        selected = webSearch == false,
                        onClick = { webSearch = false },
                        label = { Text("关") }
                    )
                }

                Text("文件读写", style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = fileTools == null,
                        onClick = { fileTools = null },
                        label = { Text("跟随全局") }
                    )
                    FilterChip(
                        selected = fileTools == true,
                        onClick = { fileTools = true },
                        label = { Text("开") }
                    )
                    FilterChip(
                        selected = fileTools == false,
                        onClick = { fileTools = false },
                        label = { Text("关") }
                    )
                }
                Text(
                    text = "「跟随全局」表示用设置页里的开关状态。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(4.dp))
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onSave(
                        ChatPreset(
                            id = origin?.id ?: System.currentTimeMillis(),
                            name = name.trim().ifBlank { "未命名" },
                            emoji = emoji.trim(),
                            prompt = prompt.trim(),
                            effort = effort,
                            temperature = temperature,
                            webSearch = webSearch,
                            fileTools = fileTools
                        )
                    )
                }
            ) { Text("保存") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}
