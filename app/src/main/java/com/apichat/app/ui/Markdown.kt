package com.apichat.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private sealed interface MarkdownBlock {
    data class Paragraph(val text: String) : MarkdownBlock
    data class Heading(val level: Int, val text: String) : MarkdownBlock
    data class BulletList(val items: List<String>) : MarkdownBlock
    data class OrderedList(val items: List<String>) : MarkdownBlock
    data class Quote(val text: String) : MarkdownBlock
    data class Table(val header: List<String>, val rows: List<List<String>>) : MarkdownBlock
    data class Code(val language: String, val code: String) : MarkdownBlock
    data object Divider : MarkdownBlock
}

private val headingRegex = Regex("^(#{1,6})\\s*(.+)$")
private val bulletRegex = Regex("^\\s*[-*+]\\s+(.+)$")
private val orderedRegex = Regex("^\\s*\\d+[.)]\\s+(.+)$")
private val tableSeparatorRegex = Regex("^\\s*\\|?\\s*:?-{3,}:?\\s*(\\|\\s*:?-{3,}:?\\s*)+\\|?\\s*$")

private fun isTableSeparator(line: String): Boolean = tableSeparatorRegex.matches(line.trim())

private fun isDivider(line: String): Boolean {
    val t = line.trim()
    if (t.length < 3) return false
    val c = t[0]
    return (c == '-' || c == '*' || c == '_') && t.all { it == c }
}

/** 拆分表格行，支持 \| 转义；去掉首尾多余的竖线 */
private fun splitRow(line: String): List<String> {
    var s = line.trim().replace("\\|", "\u0001")
    if (s.startsWith("|")) s = s.removePrefix("|")
    if (s.endsWith("|")) s = s.removeSuffix("|")
    return s.split('|').map { it.replace("\u0001", "|").trim() }
}

private fun parseBlocks(source: String): List<MarkdownBlock> {
    if (source.isBlank()) return emptyList()
    val lines = source.replace("\r\n", "\n").split('\n')
    val blocks = mutableListOf<MarkdownBlock>()
    val paragraph = StringBuilder()

    fun flushParagraph() {
        if (paragraph.isNotBlank()) {
            blocks += MarkdownBlock.Paragraph(paragraph.toString().trim())
            paragraph.clear()
        }
    }

    var index = 0
    while (index < lines.size) {
        val raw = lines[index]
        val line = raw.trim()

        if (line.isEmpty()) {
            flushParagraph()
            index++
            continue
        }

        // 代码块
        if (line.startsWith("```")) {
            flushParagraph()
            val language = line.removePrefix("```").trim()
            val code = StringBuilder()
            index++
            while (index < lines.size && !lines[index].trimStart().startsWith("```")) {
                code.appendLine(lines[index])
                index++
            }
            blocks += MarkdownBlock.Code(language, code.toString().trimEnd())
            index++
            continue
        }

        // 表格：当前行有竖线，且下一行是 --- | --- 分隔行
        if (raw.contains('|') && index + 1 < lines.size && isTableSeparator(lines[index + 1])) {
            flushParagraph()
            val header = splitRow(raw)
            val rows = mutableListOf<List<String>>()
            index += 2
            while (index < lines.size) {
                val rowLine = lines[index]
                if (rowLine.isBlank() || !rowLine.contains('|')) break
                if (rowLine.trimStart().startsWith("```")) break
                rows += splitRow(rowLine)
                index++
            }
            blocks += MarkdownBlock.Table(header, rows)
            continue
        }

        // 孤立的表格分隔行直接忽略
        if (isTableSeparator(line)) {
            index++
            continue
        }

        // 标题
        val headingMatch = headingRegex.matchEntire(line)
        if (headingMatch != null) {
            flushParagraph()
            val level = headingMatch.groupValues[1].length
            val text = headingMatch.groupValues[2].trim()
            if (text.isNotEmpty()) blocks += MarkdownBlock.Heading(level, text)
            index++
            continue
        }

        // 分隔线
        if (isDivider(line)) {
            flushParagraph()
            blocks += MarkdownBlock.Divider
            index++
            continue
        }

        // 引用
        if (line.startsWith(">")) {
            flushParagraph()
            val quote = StringBuilder()
            while (index < lines.size && lines[index].trim().startsWith(">")) {
                quote.appendLine(lines[index].trim().removePrefix(">").trim())
                index++
            }
            blocks += MarkdownBlock.Quote(quote.toString().trim())
            continue
        }

        // 无序列表
        if (bulletRegex.matches(raw)) {
            flushParagraph()
            val items = mutableListOf<String>()
            while (index < lines.size) {
                val m = bulletRegex.matchEntire(lines[index]) ?: break
                items += m.groupValues[1].trim()
                index++
            }
            blocks += MarkdownBlock.BulletList(items)
            continue
        }

        // 有序列表
        if (orderedRegex.matches(raw)) {
            flushParagraph()
            val items = mutableListOf<String>()
            while (index < lines.size) {
                val m = orderedRegex.matchEntire(lines[index]) ?: break
                items += m.groupValues[1].trim()
                index++
            }
            blocks += MarkdownBlock.OrderedList(items)
            continue
        }

        paragraph.appendLine(raw.trimEnd())
        index++
    }
    flushParagraph()
    return blocks
}

fun buildInlineMarkdown(
    text: String,
    codeBackground: Color,
    codeForeground: Color,
    linkColor: Color = codeForeground
): AnnotatedString = buildAnnotatedString {
    var i = 0
    while (i < text.length) {
        when {
            text.startsWith("`", i) -> {
                val end = text.indexOf('`', i + 1)
                if (end > i + 1) {
                    withStyle(
                        SpanStyle(
                            fontFamily = FontFamily.Monospace,
                            background = codeBackground,
                            color = codeForeground,
                            fontSize = 14.sp
                        )
                    ) {
                        append(text.substring(i + 1, end))
                    }
                    i = end + 1
                } else {
                    append('`')
                    i++
                }
            }
            text.startsWith("**", i) -> {
                val end = text.indexOf("**", i + 2)
                if (end > i + 2) {
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                        append(text.substring(i + 2, end))
                    }
                    i = end + 2
                } else {
                    append("**")
                    i += 2
                }
            }
            text.startsWith("~~", i) -> {
                val end = text.indexOf("~~", i + 2)
                if (end > i + 2) {
                    withStyle(SpanStyle(textDecoration = TextDecoration.LineThrough)) {
                        append(text.substring(i + 2, end))
                    }
                    i = end + 2
                } else {
                    append("~~")
                    i += 2
                }
            }
            // [文字](链接) 只保留文字，避免链接语法原样露出
            text.startsWith("[", i) -> {
                val close = text.indexOf(']', i + 1)
                val openParen = if (close > 0) text.indexOf('(', close) else -1
                val closeParen = if (openParen > 0) text.indexOf(')', openParen) else -1
                if (close > i + 1 && openParen == close + 1 && closeParen > openParen) {
                    withStyle(
                        SpanStyle(
                            color = linkColor,
                            textDecoration = TextDecoration.Underline
                        )
                    ) {
                        append(text.substring(i + 1, close))
                    }
                    i = closeParen + 1
                } else {
                    append('[')
                    i++
                }
            }
            // 单个星号或下划线表示斜体
            (text[i] == '*' || text[i] == '_') && !text.startsWith("**", i) -> {
                val mark = text[i]
                val end = text.indexOf(mark, i + 1)
                if (end > i + 1) {
                    withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                        append(text.substring(i + 1, end))
                    }
                    i = end + 1
                } else {
                    append(mark)
                    i++
                }
            }
            else -> {
                append(text[i])
                i++
            }
        }
    }
}

@Composable
fun MarkdownText(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.onSurface
) {
    val blocks = remember(text) { parseBlocks(text) }
    val codeBackground = MaterialTheme.colorScheme.surfaceVariant
    val codeForeground = MaterialTheme.colorScheme.onSurface
    val linkColor = MaterialTheme.colorScheme.primary
    val bodyStyle = MaterialTheme.typography.bodyLarge.copy(lineHeight = 26.sp)

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        blocks.forEach { block ->
            when (block) {
                is MarkdownBlock.Code -> CodeBlock(block.language, block.code)

                is MarkdownBlock.Heading -> Text(
                    text = buildInlineMarkdown(block.text, codeBackground, codeForeground, linkColor),
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                        lineHeight = 26.sp
                    ),
                    color = color,
                    modifier = Modifier.padding(top = 2.dp)
                )

                is MarkdownBlock.Divider -> HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
                    modifier = Modifier.padding(vertical = 2.dp)
                )

                is MarkdownBlock.Quote -> Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min)
                ) {
                    Box(
                        modifier = Modifier
                            .width(3.dp)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(2.dp))
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.45f))
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = buildInlineMarkdown(block.text, codeBackground, codeForeground, linkColor),
                        style = bodyStyle.copy(fontStyle = FontStyle.Italic),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                is MarkdownBlock.BulletList -> Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    block.items.forEach { item ->
                        Row {
                            Text(
                                text = "•",
                                style = bodyStyle,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.width(18.dp)
                            )
                            Text(
                                text = buildInlineMarkdown(item, codeBackground, codeForeground, linkColor),
                                style = bodyStyle,
                                color = color,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                is MarkdownBlock.OrderedList -> Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    block.items.forEachIndexed { i, item ->
                        Row {
                            Text(
                                text = "${i + 1}.",
                                style = bodyStyle,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.width(24.dp)
                            )
                            Text(
                                text = buildInlineMarkdown(item, codeBackground, codeForeground, linkColor),
                                style = bodyStyle,
                                color = color,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                is MarkdownBlock.Table -> TableBlock(block.header, block.rows, color)

                is MarkdownBlock.Paragraph -> Text(
                    text = buildInlineMarkdown(block.text, codeBackground, codeForeground, linkColor),
                    style = bodyStyle,
                    color = color
                )
            }
        }
    }
}

@Composable
private fun TableBlock(
    header: List<String>,
    rows: List<List<String>>,
    color: Color
) {
    val columnCount = maxOf(header.size, rows.maxOfOrNull { it.size } ?: 0)
    if (columnCount == 0) return

    // 按内容长度分配列宽比例，整体铺满可用宽度，避免横向裁切
    val weights = (0 until columnCount).map { column ->
        val longest = (sequenceOf(header) + rows.asSequence())
            .mapNotNull { it.getOrNull(column) }
            .maxOfOrNull { visualWidth(it) } ?: 0
        longest.coerceIn(6, 30).toFloat()
    }
    val totalWeight = weights.sum().coerceAtLeast(1f)
    val shape = RoundedCornerShape(12.dp)
    val borderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
    val headerBg = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
    val stripeBg = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.20f)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .border(1.dp, borderColor, shape)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(headerBg)
        ) {
            for (column in 0 until columnCount) {
                TableCell(
                    text = header.getOrNull(column).orEmpty(),
                    weight = weights[column] / totalWeight,
                    bold = true,
                    color = color
                )
            }
        }
        rows.forEachIndexed { rowIndex, row ->
            HorizontalDivider(color = borderColor)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(if (rowIndex % 2 == 1) stripeBg else Color.Transparent)
            ) {
                for (column in 0 until columnCount) {
                    TableCell(
                        text = row.getOrNull(column).orEmpty(),
                        weight = weights[column] / totalWeight,
                        bold = false,
                        color = color
                    )
                }
            }
        }
    }
}

@Composable
private fun RowScope.TableCell(
    text: String,
    weight: Float,
    bold: Boolean,
    color: Color
) {
    val codeBackground = MaterialTheme.colorScheme.surfaceVariant
    Text(
        text = buildInlineMarkdown(
            text = text.ifBlank { " " },
            codeBackground = codeBackground,
            codeForeground = MaterialTheme.colorScheme.onSurface,
            linkColor = MaterialTheme.colorScheme.primary
        ),
        style = MaterialTheme.typography.bodyMedium.copy(
            lineHeight = 21.sp,
            fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal
        ),
        color = color,
        modifier = Modifier
            .weight(weight)
            .padding(horizontal = 10.dp, vertical = 8.dp)
    )
}

/** 粗略估算显示宽度：中日韩字符按 2 个单位，其余按 1 个单位 */
private fun visualWidth(text: String): Int {
    var width = 0
    text.forEach { c ->
        width += if (c.code > 0x2E7F) 2 else 1
    }
    return width
}

@Composable
private fun CodeBlock(language: String, code: String) {
    val context = LocalContext.current
    val codeBackground = MaterialTheme.colorScheme.surfaceVariant
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(codeBackground, RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = language.ifBlank { "code" },
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = { copyToClipboard(context, code) },
                modifier = Modifier
            ) {
                Icon(
                    imageVector = Icons.Outlined.ContentCopy,
                    contentDescription = "复制代码",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Text(
            text = code,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontFamily = FontFamily.Monospace,
                fontSize = 13.sp,
                lineHeight = 20.sp,
                fontStyle = FontStyle.Normal
            ),
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.horizontalScroll(rememberScrollState())
        )
    }
}

fun copyToClipboard(context: Context, text: String) {
    val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    manager.setPrimaryClip(ClipData.newPlainText("text", text))
}
