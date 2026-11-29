package com.apichat.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.apichat.app.data.Memory
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

@Composable
fun MemoryScreen(viewModel: ChatViewModel, onBack: () -> Unit) {
    val memories by viewModel.memories.collectAsStateWithLifecycle()
    var tab by remember { mutableStateOf(0) }
    var query by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf<Memory?>(null) }
    var showEditor by remember { mutableStateOf(false) }

    val filtered = remember(memories, query) {
        val keyword = query.trim()
        if (keyword.isBlank()) {
            memories
        } else {
            memories.filter {
                it.content.contains(keyword, ignoreCase = true) ||
                    it.tags.contains(keyword, ignoreCase = true)
            }
        }
    }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .height(58.dp)
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = "返回",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "星云记忆",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${memories.size} 条 · 只存在本机",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = {
                    editing = null
                    showEditor = true
                }) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = "新建记忆",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(selected = tab == 0, onClick = { tab = 0 }, label = { Text("列表") })
                FilterChip(selected = tab == 1, onClick = { tab = 1 }, label = { Text("星图") })
            }

            if (tab == 0) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    placeholder = { Text("搜索记忆内容或标签") },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                )
                if (filtered.isEmpty()) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (memories.isEmpty()) {
                                "还没有记忆。聊聊你的偏好，或在星图页手动添加。"
                            } else {
                                "没有匹配的记忆"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(filtered, key = { it.id }) { memory ->
                            MemoryCard(
                                memory = memory,
                                onEdit = {
                                    editing = memory
                                    showEditor = true
                                },
                                onPin = { viewModel.toggleMemoryPin(memory) },
                                onDelete = { viewModel.deleteMemory(memory) }
                            )
                        }
                    }
                }
            } else {
                if (filtered.isEmpty()) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "星图还是一片空白",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    Box(modifier = Modifier.fillMaxSize()) {
                        NebulaView(
                            memories = filtered,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(12.dp),
                            onSelect = {
                                editing = it
                                showEditor = true
                            }
                        )
                        Text(
                            text = "共 ${filtered.size} 条 · 点节点编辑，同标签自动连线",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 18.dp)
                        )
                    }
                }
            }
        }
    }

    if (showEditor) {
        val target = editing
        MemoryEditorDialog(
            memory = target,
            onDismiss = {
                showEditor = false
                editing = null
            },
            onSave = { content, tags, kind, importance ->
                if (target == null) {
                    viewModel.addMemory(content, tags, kind, importance)
                } else {
                    viewModel.updateMemory(target, content, tags, kind, importance)
                }
                showEditor = false
                editing = null
            },
            onDelete = if (target == null) null else {
                {
                    viewModel.deleteMemory(target)
                    showEditor = false
                    editing = null
                }
            }
        )
    }
}

@Composable
private fun MemoryCard(
    memory: Memory,
    onEdit: () -> Unit,
    onPin: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        onClick = onEdit,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                ) {
                    Text(
                        text = Memory.kindLabel(memory.kind),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
                Spacer(Modifier.weight(1f))
                IconButton(onClick = onPin, modifier = Modifier.size(28.dp)) {
                    Icon(
                        imageVector = Icons.Filled.PushPin,
                        contentDescription = if (memory.pinned) "取消置顶" else "置顶",
                        tint = if (memory.pinned) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.size(16.dp)
                    )
                }
                IconButton(onClick = onDelete, modifier = Modifier.size(28.dp)) {
                    Icon(
                        imageVector = Icons.Outlined.Delete,
                        contentDescription = "删除",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            Spacer(Modifier.height(6.dp))
            Text(
                text = memory.content,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )

            if (memory.tagList.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    memory.tagList.take(4).forEach { tag ->
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Text(
                                text = "#$tag",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
            Text(
                text = "重要度 ${"●".repeat(memory.importance)}${"○".repeat((5 - memory.importance).coerceAtLeast(0))}" +
                    " · 想起 ${memory.recallCount} 次",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun NebulaView(
    memories: List<Memory>,
    modifier: Modifier = Modifier,
    onSelect: (Memory) -> Unit
) {
    val transition = rememberInfiniteTransition(label = "nebula")
    val twinkle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4_200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "twinkle"
    )
    val haptic = LocalHapticFeedback.current
    val textMeasurer = androidx.compose.ui.text.rememberTextMeasurer()

    Canvas(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .background(Color(0xFF06322E).copy(alpha = 0.86f))
            .pointerInput(memories) {
            detectTapGestures { offset ->
                val positions = nebulaPositions(
                    memories,
                    size.width.toFloat(),
                    size.height.toFloat()
                )
                val nearest = positions.minByOrNull { (_, point) -> (point - offset).getDistance() }
                if (nearest != null && (nearest.second - offset).getDistance() < 42.dp.toPx()) {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onSelect(nearest.first)
                }
            }
        }
    ) {
        val positions = nebulaPositions(memories, size.width, size.height)

        // 共享标签之间的连线
        for (i in positions.indices) {
            for (j in i + 1 until positions.size) {
                val shared = positions[i].first.tagList.intersect(positions[j].first.tagList)
                if (shared.isNotEmpty()) {
                    drawLine(
                        color = Color(0xFF6EE7D8).copy(alpha = 0.10f),
                        start = positions[i].second,
                        end = positions[j].second,
                        strokeWidth = 0.8.dp.toPx()
                    )
                }
            }
        }

        // 中心微光
        drawCircle(
            brush = androidx.compose.ui.graphics.Brush.radialGradient(
                colors = listOf(
                    Color(0xFF5EEAD4).copy(alpha = 0.10f + 0.05f * twinkle),
                    Color.Transparent
                ),
                center = center,
                radius = size.minDimension * 0.35f
            ),
            radius = size.minDimension * 0.35f,
            center = center
        )

        positions.forEachIndexed { index, (memory, point) ->
            val phase = (twinkle + index * 0.13f) % 1f
            val pulse = 0.5f + 0.5f * sin(phase * 6.2831855f)
            val color = memoryColor(memory)

            drawCircle(
                color = color.copy(alpha = 0.10f + 0.22f * pulse),
                radius = (16f + 8f * pulse) * density,
                center = point
            )
            drawCircle(
                color = color.copy(alpha = 0.9f),
                radius = (3.4f + 1.2f * pulse) * density,
                center = point
            )
            if (memory.pinned) {
                drawCircle(
                    color = Color(0xFFFDE68A).copy(alpha = 0.7f),
                    radius = 8.dp.toPx(),
                    center = point,
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.dp.toPx())
                )
            }
            if (memory.importance >= 4) {
                drawCircle(
                    color = color.copy(alpha = 0.35f),
                    radius = 14.dp.toPx(),
                    center = point,
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 0.7.dp.toPx())
                )
            }

            if (memories.size <= 40) {
                val label = textMeasurer.measure(
                    text = androidx.compose.ui.text.AnnotatedString(memory.content.take(10)),
                    style = androidx.compose.ui.text.TextStyle(
                        color = Color(0xFFD7F5EF).copy(alpha = 0.9f),
                        fontSize = 10.sp
                    )
                )
                drawText(
                    textLayoutResult = label,
                    topLeft = Offset(point.x - label.size.width / 2f, point.y + 10.dp.toPx())
                )
            }
        }
    }
}

private fun memoryColor(memory: Memory): Color = when (memory.kind) {
    Memory.KIND_PROFILE -> Color(0xFFA7F3D0)
    Memory.KIND_PROMISE -> Color(0xFFFDE68A)
    Memory.KIND_TACT -> Color(0xFFC4B5FD)
    else -> Color(0xFF5EEAD4)
}

private fun nebulaPositions(
    memories: List<Memory>,
    width: Float,
    height: Float
): List<Pair<Memory, Offset>> {
    if (memories.isEmpty()) return emptyList()
    val centerX = width / 2f
    val centerY = height / 2f
    val maxRadius = min(width, height) / 2f * 0.86f
    return memories.mapIndexed { index, memory ->
        val ratio = if (memories.size == 1) {
            0.12f
        } else {
            sqrt((index + 0.6f) / memories.size)
        }
        val angle = index * 2.39996f
        memory to Offset(
            centerX + cos(angle) * ratio * maxRadius,
            centerY + sin(angle) * ratio * maxRadius
        )
    }
}

@Composable
private fun MemoryEditorDialog(
    memory: Memory?,
    onDismiss: () -> Unit,
    onSave: (String, String, String, Int) -> Unit,
    onDelete: (() -> Unit)?
) {
    var content by remember(memory) { mutableStateOf(memory?.content.orEmpty()) }
    var tags by remember(memory) { mutableStateOf(memory?.tags.orEmpty()) }
    var kind by remember(memory) { mutableStateOf(memory?.kind ?: Memory.KIND_FACT) }
    var importance by remember(memory) { mutableStateOf((memory?.importance ?: 3).toFloat()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (memory == null) "新建记忆" else "编辑记忆") },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 380.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = content,
                    onValueChange = { content = it },
                    minLines = 3,
                    maxLines = 6,
                    placeholder = { Text("例如：用户偏好简洁的中文回答") },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = tags,
                    onValueChange = { tags = it },
                    singleLine = true,
                    placeholder = { Text("标签，用逗号分隔") },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        Memory.KIND_FACT,
                        Memory.KIND_PROFILE,
                        Memory.KIND_PROMISE,
                        Memory.KIND_TACT
                    ).forEach { option ->
                        FilterChip(
                            selected = kind == option,
                            onClick = { kind = option },
                            label = { Text(Memory.kindLabel(option), fontSize = 12.sp) }
                        )
                    }
                }
                Text(
                    text = "重要度 ${importance.roundToInt()}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Slider(
                    value = importance,
                    onValueChange = { importance = it },
                    valueRange = 1f..5f,
                    steps = 3
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(content, tags, kind, importance.roundToInt()) },
                enabled = content.isNotBlank()
            ) {
                Text("保存", fontWeight = FontWeight.Medium)
            }
        },
        dismissButton = {
            Row {
                if (onDelete != null) {
                    TextButton(onClick = onDelete) {
                        Text("删除", color = MaterialTheme.colorScheme.error)
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text("取消", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    )
}
