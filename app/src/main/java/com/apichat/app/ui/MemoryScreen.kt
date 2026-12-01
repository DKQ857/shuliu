package com.apichat.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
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
import androidx.compose.foundation.lazy.LazyRow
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.withStyle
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
import kotlin.random.Random

@Composable
fun MemoryScreen(viewModel: ChatViewModel, onBack: () -> Unit) {
    val memories by viewModel.memories.collectAsStateWithLifecycle()
    var tab by remember { mutableStateOf(1) }
    var query by remember { mutableStateOf("") }
    var kindFilter by remember { mutableStateOf<String?>(null) }
    var editing by remember { mutableStateOf<Memory?>(null) }
    var showEditor by remember { mutableStateOf(false) }

    val kindCounts = remember(memories) {
        memories.groupingBy { it.kind }
            .eachCount()
            .toList()
            .sortedByDescending { it.second }
    }
    val recentCount = remember(memories) {
        val weekAgo = System.currentTimeMillis() - 7L * 24 * 60 * 60 * 1000
        memories.count { it.createdAt >= weekAgo }
    }
    val linkCount = remember(memories) {
        var count = 0
        for (i in memories.indices) {
            for (j in i + 1 until memories.size) {
                if (memories[i].tagList.intersect(memories[j].tagList).isNotEmpty()) count++
            }
        }
        count
    }

    val filtered = remember(memories, query, kindFilter) {
        val keyword = query.trim()
        memories.filter { memory ->
            (kindFilter == null || memory.kind == kindFilter) &&
                (keyword.isBlank() ||
                    memory.content.contains(keyword, ignoreCase = true) ||
                    memory.tags.contains(keyword, ignoreCase = true))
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
                        text = "${memories.size} 条 · ${memories.size + linkCount} 连线",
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
                FilterChip(selected = tab == 1, onClick = { tab = 1 }, label = { Text("星图") })
                FilterChip(selected = tab == 0, onClick = { tab = 0 }, label = { Text("列表") })
            }

            if (kindCounts.isNotEmpty()) {
                LazyRow(
                    modifier = Modifier.padding(top = 6.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item {
                        FilterChip(
                            selected = kindFilter == null,
                            onClick = { kindFilter = null },
                            label = { Text("全部 ${memories.size}") }
                        )
                    }
                    items(kindCounts, key = { it.first }) { entry ->
                        FilterChip(
                            selected = kindFilter == entry.first,
                            onClick = {
                                kindFilter = if (kindFilter == entry.first) null else entry.first
                            },
                            label = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .background(kindColor(entry.first), CircleShape)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text("${Memory.kindLabel(entry.first)} ${entry.second}")
                                }
                            }
                        )
                    }
                }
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
                Spacer(Modifier.height(8.dp))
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
                        Row(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .padding(top = 22.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color.Black.copy(alpha = 0.34f))
                                .padding(horizontal = 14.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Text(
                                text = "节点 ${filtered.size}",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.92f)
                            )
                            Text(
                                text = "连线 ${memories.size + linkCount}",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.92f)
                            )
                            Text(
                                text = "7 天 +$recentCount",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.92f)
                            )
                        }
                        Text(
                            text = "共 ${filtered.size} 条 · 越亮越重要 · 拖动旋转 · 点节点编辑",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.62f),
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
                text = buildAnnotatedString {
                    append("重要度 ")
                    withStyle(SpanStyle(color = memoryColor(memory))) {
                        append("●".repeat(memory.importance))
                    }
                    append("○".repeat((5 - memory.importance).coerceAtLeast(0)))
                    append(" · 想起 ${memory.recallCount} 次")
                },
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
    val haptic = LocalHapticFeedback.current
    val textMeasurer = androidx.compose.ui.text.rememberTextMeasurer()
    val time = remember { mutableFloatStateOf(0f) }
    var yawOffset by remember { mutableFloatStateOf(0f) }
    var pitch by remember { mutableFloatStateOf(-0.28f) }
    var zoom by remember { mutableFloatStateOf(1f) }

    LaunchedEffect(Unit) {
        var start = 0L
        while (true) {
            withFrameNanos { now ->
                if (start == 0L) start = now
                time.floatValue = (now - start) / 1_000_000_000f
            }
        }
    }

    val nodes = remember(memories) { layoutNodes3D(memories) }
    val stars = remember {
        val random = Random(20261129)
        List(170) {
            val u = random.nextFloat() * 2f - 1f
            val theta = random.nextFloat() * 6.2831855f
            val r = sqrt((1f - u * u).coerceAtLeast(0f))
            Star3D(
                x = cos(theta) * r,
                y = u,
                z = sin(theta) * r,
                size = 0.5f + random.nextFloat() * 1.2f,
                brightness = 0.2f + random.nextFloat() * 0.6f
            )
        }
    }

    Canvas(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .pointerInput(Unit) {
                detectTransformGestures { _, pan, gestureZoom, _ ->
                    yawOffset += pan.x * 0.01f
                    pitch = (pitch - pan.y * 0.008f).coerceIn(-1.25f, 1.25f)
                    zoom = (zoom * gestureZoom).coerceIn(0.65f, 2.2f)
                }
            }
            .pointerInput(nodes) {
                detectTapGestures { offset ->
                    val coreCenter = Offset(size.width / 2f, size.height / 2f)
                    if (memories.isNotEmpty() && (offset - coreCenter).getDistance() < 42.dp.toPx()) {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onSelect(
                            memories.maxWithOrNull(
                                compareBy<Memory>({ it.importance }, { it.createdAt })
                            ) ?: memories.first()
                        )
                        return@detectTapGestures
                    }
                    val radius = min(size.width, size.height) / 2f * 0.78f
                    val projected = projectNodes(
                        nodes,
                        yawOffset + time.floatValue * 0.10f,
                        pitch,
                        size.width / 2f,
                        size.height / 2f,
                        radius,
                        zoom
                    )
                    val nearest = projected.minByOrNull { (it.point - offset).getDistance() }
                    if (nearest != null && (nearest.point - offset).getDistance() < 46.dp.toPx()) {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onSelect(nearest.memory)
                    }
                }
            }
    ) {
        val yaw = yawOffset + time.floatValue * 0.10f
        val centerX = size.width / 2f
        val centerY = size.height / 2f
        val baseRadius = size.minDimension / 2f * 0.78f
        val elapsed = time.floatValue

        // 深空底色
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(Color(0xFF010D0C), Color(0xFF042421), Color(0xFF010A09))
            )
        )

        // 星空：随视角旋转产生视差
        stars.forEach { star ->
            val (point, _, scale) = projectPoint(
                star.x, star.y, star.z, yaw, pitch, centerX, centerY, baseRadius * 2.6f
            )
            val flicker = 0.65f + 0.35f * sin(elapsed * 2.1f + star.x * 11f + star.y * 7f)
            val alpha = (star.brightness * flicker * scale).coerceIn(0.05f, 0.8f)
            drawCircle(
                color = Color.White.copy(alpha = alpha),
                radius = star.size * density * 0.6f,
                center = point
            )
        }

        // 中心光晕
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(0xFF5EEAD4).copy(alpha = 0.10f + 0.04f * sin(elapsed)),
                    Color.Transparent
                ),
                center = Offset(centerX, centerY),
                radius = size.minDimension * 0.42f
            ),
            radius = size.minDimension * 0.42f,
            center = Offset(centerX, centerY)
        )

        // 3D 轨道环：两条倾斜椭圆增强空间纵深
        rotate(degrees = -18f, pivot = Offset(centerX, centerY)) {
            drawOval(
                color = Color(0xFF5EEAD4).copy(alpha = 0.10f),
                topLeft = Offset(centerX - baseRadius * 0.95f, centerY - baseRadius * 0.30f),
                size = Size(baseRadius * 1.90f, baseRadius * 0.60f),
                style = androidx.compose.ui.graphics.drawscope.Stroke(width = 0.8.dp.toPx())
            )
        }
        rotate(degrees = 14f, pivot = Offset(centerX, centerY)) {
            drawOval(
                color = Color(0xFF93C5FD).copy(alpha = 0.07f),
                topLeft = Offset(centerX - baseRadius * 0.80f, centerY - baseRadius * 0.34f),
                size = Size(baseRadius * 1.60f, baseRadius * 0.68f),
                style = androidx.compose.ui.graphics.drawscope.Stroke(width = 0.7.dp.toPx())
            )
        }

        val projected = projectNodes(nodes, yaw, pitch, centerX, centerY, baseRadius, zoom)

        // 核心星连线：所有节点直接连向画布中心
        if (projected.isNotEmpty()) {
            val hub = Offset(centerX, centerY)
            projected.forEach { node ->
                drawLine(
                    color = Color(0xFFFDE68A).copy(alpha = 0.05f + 0.06f * node.scale),
                    start = hub,
                    end = node.point,
                    strokeWidth = 0.7.dp.toPx()
                )
            }
        }

        // 共享标签之间的连线
        for (i in projected.indices) {
            for (j in i + 1 until projected.size) {
                val shared = projected[i].memory.tagList.intersect(projected[j].memory.tagList)
                if (shared.isEmpty()) continue
                drawLine(
                    color = Color(0xFF6EE7D8).copy(
                        alpha = 0.05f + 0.06f * min(projected[i].scale, projected[j].scale)
                    ),
                    start = projected[i].point,
                    end = projected[j].point,
                    strokeWidth = 0.7.dp.toPx()
                )
            }
        }

        // 由远及近绘制节点（近大远小 + 深度雾化 + 球体受光）
        projected.sortedByDescending { it.depth }.forEachIndexed { index, node ->
            val pulse = 0.5f + 0.5f * sin(elapsed * 1.6f + index * 1.3f)
            val color = memoryColor(node.memory)
            val scale = node.scale
            val point = node.point
            val depthFade = (1f - (node.depth + 1f) / 2f * 0.6f).coerceIn(0.35f, 1f)
            val coreRadius = (5.6f * scale + 1.3f * pulse) * density

            drawCircle(
                color = color.copy(alpha = (0.08f + 0.16f * pulse) * scale * depthFade),
                radius = (16f * scale + 8f * pulse) * density,
                center = point
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.90f * depthFade),
                        color.copy(alpha = 0.95f * depthFade),
                        color.copy(alpha = 0.22f * depthFade)
                    ),
                    center = Offset(point.x - coreRadius * 0.35f, point.y - coreRadius * 0.35f),
                    radius = coreRadius * 1.7f
                ),
                radius = coreRadius,
                center = point
            )
            if (node.memory.pinned) {
                drawCircle(
                    color = Color(0xFFFDE68A).copy(alpha = 0.75f),
                    radius = 8.dp.toPx() * scale,
                    center = point,
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.dp.toPx())
                )
            }
            if (node.memory.importance >= 4) {
                drawCircle(
                    color = color.copy(alpha = 0.32f),
                    radius = 14.dp.toPx() * scale,
                    center = point,
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 0.7.dp.toPx())
                )
            }

            if (memories.size <= 40 && scale > 0.9f) {
                val label = textMeasurer.measure(
                    text = androidx.compose.ui.text.AnnotatedString(node.memory.content.take(10)),
                    style = androidx.compose.ui.text.TextStyle(
                        color = memoryColor(node.memory).copy(alpha = 0.92f * depthFade),
                        fontSize = 10.sp
                    )
                )
                val pad = 8.dp.toPx()
                val maxX = (size.width - label.size.width - pad).coerceAtLeast(pad)
                val maxY = (size.height - label.size.height - pad).coerceAtLeast(pad)
                drawText(
                    textLayoutResult = label,
                    topLeft = Offset(
                        x = (point.x - label.size.width / 2f).coerceIn(pad, maxX),
                        y = (point.y + 10.dp.toPx()).coerceIn(pad, maxY)
                    )
                )
            }
        }

        // 核心星：居中、超大、带脉冲光晕
        if (projected.isNotEmpty()) {
            val hub = Offset(centerX, centerY)
            val corePulse = 0.5f + 0.5f * sin(elapsed * 1.8f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFFFDE68A).copy(alpha = 0.16f + 0.08f * corePulse),
                        Color(0xFFFDE68A).copy(alpha = 0f)
                    ),
                    center = hub,
                    radius = 70.dp.toPx()
                ),
                radius = 70.dp.toPx(),
                center = hub
            )
            drawCircle(
                color = Color(0xFFFDE68A).copy(alpha = 0.30f + 0.15f * corePulse),
                radius = 30.dp.toPx(),
                center = hub
            )
            drawCircle(
                color = Color(0xFFFFF7D6).copy(alpha = 0.95f),
                radius = 16.dp.toPx(),
                center = hub
            )
            drawCircle(
                color = Color(0xFFFDE68A).copy(alpha = 0.6f),
                radius = 22.dp.toPx(),
                center = hub,
                style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.dp.toPx())
            )
            val coreLabel = textMeasurer.measure(
                text = androidx.compose.ui.text.AnnotatedString("核心 · ${projected.size}"),
                style = androidx.compose.ui.text.TextStyle(
                    color = Color(0xFFFDE68A).copy(alpha = 0.95f),
                    fontSize = 11.sp
                )
            )
            drawText(
                textLayoutResult = coreLabel,
                topLeft = Offset(
                    x = centerX - coreLabel.size.width / 2f,
                    y = centerY + 34.dp.toPx()
                )
            )
        }
    }
}

private fun kindColor(kind: String): Color = when (kind) {
    Memory.KIND_PROFILE -> Color(0xFFA7F3D0)
    Memory.KIND_PROMISE -> Color(0xFFFDE68A)
    Memory.KIND_TACT -> Color(0xFFC4B5FD)
    else -> Color(0xFF5EEAD4)
}

private fun memoryColor(memory: Memory): Color = when {
    memory.importance >= 5 -> Color(0xFFFDE68A)
    memory.importance == 4 -> Color(0xFF5EEAD4)
    memory.importance == 3 -> Color(0xFF67E8F9)
    memory.importance == 2 -> Color(0xFF93C5FD)
    else -> Color(0xFFA5B4FC)
}

private data class Star3D(
    val x: Float,
    val y: Float,
    val z: Float,
    val size: Float,
    val brightness: Float
)

private data class Node3D(val memory: Memory, val x: Float, val y: Float, val z: Float)

private data class Projected(val memory: Memory, val point: Offset, val depth: Float, val scale: Float)

/** 把记忆均匀分布到球面上（斐波那契球） */
private fun layoutNodes3D(memories: List<Memory>): List<Node3D> {
    if (memories.isEmpty()) return emptyList()
    if (memories.size == 1) return listOf(Node3D(memories.first(), 0f, 0f, 0f))
    val count = memories.size
    return memories.mapIndexed { index, memory ->
        val y = if (count == 1) 0f else 1f - (index + 0.5f) * 2f / count
        val radius = sqrt((1f - y * y).coerceAtLeast(0f))
        val theta = index * 2.39996f
        Node3D(
            memory = memory,
            x = cos(theta) * radius,
            y = y,
            z = sin(theta) * radius
        )
    }
}

/** 透视投影：绕 Y 轴旋转后再绕 X 轴俯仰 */
private fun projectPoint(
    x: Float,
    y: Float,
    z: Float,
    yaw: Float,
    pitch: Float,
    centerX: Float,
    centerY: Float,
    radius: Float
): Triple<Offset, Float, Float> {
    val cosYaw = cos(yaw)
    val sinYaw = sin(yaw)
    val x1 = x * cosYaw + z * sinYaw
    val z1 = -x * sinYaw + z * cosYaw

    val cosPitch = cos(pitch)
    val sinPitch = sin(pitch)
    val y2 = y * cosPitch - z1 * sinPitch
    val z2 = y * sinPitch + z1 * cosPitch

    val scale = (2.6f / (3.0f + z2)).coerceIn(0.55f, 1.45f)
    return Triple(
        Offset(centerX + x1 * radius * scale, centerY + y2 * radius * scale),
        z2,
        scale
    )
}

private fun projectNodes(
    nodes: List<Node3D>,
    yaw: Float,
    pitch: Float,
    centerX: Float,
    centerY: Float,
    radius: Float,
    zoom: Float
): List<Projected> = nodes.map { node ->
    val (point, depth, scale) = projectPoint(
        node.x, node.y, node.z, yaw, pitch, centerX, centerY, radius * zoom
    )
    Projected(node.memory, point, depth, scale)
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
