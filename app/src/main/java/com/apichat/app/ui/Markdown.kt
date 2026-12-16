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
import androidx.compose.ui.text.style.TextAlign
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
    data class Math(val latex: String) : MarkdownBlock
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

        // 独立成行的公式：\[ ... \] 或 $$ ... $$
        if (line.startsWith("\\[") || line.startsWith("$$")) {
            flushParagraph()
            val close = if (line.startsWith("\\[")) "\\]" else "$$"
            val buffer = StringBuilder()
            var current = line.substring(2)
            while (true) {
                val cut = current.indexOf(close)
                if (cut >= 0) {
                    buffer.append(current.substring(0, cut))
                    break
                }
                buffer.append(current)
                index++
                if (index >= lines.size) break
                current = "\n" + lines[index].trim()
            }
            val body = buffer.toString().trim()
            if (body.isNotEmpty()) blocks += MarkdownBlock.Math(body)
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
    fun appendMath(source: String) {
        withStyle(
            SpanStyle(
                fontFamily = FontFamily.Serif,
                fontStyle = FontStyle.Italic,
                color = codeForeground
            )
        ) {
            append(latexToText(source))
        }
    }

    var i = 0
    while (i < text.length) {
        when {
            // 行内公式：\( ... \)、\[ ... \]、$...$
            text.startsWith("\\(", i) -> {
                val end = text.indexOf("\\)", i + 2)
                if (end > i + 1) {
                    appendMath(text.substring(i + 2, end))
                    i = end + 2
                } else {
                    append("\\(")
                    i += 2
                }
            }
            text.startsWith("\\[", i) -> {
                val end = text.indexOf("\\]", i + 2)
                if (end > i + 1) {
                    appendMath(text.substring(i + 2, end))
                    i = end + 2
                } else {
                    append("\\[")
                    i += 2
                }
            }
            text[i] == '$' && i + 1 < text.length && text[i + 1] != '$' -> {
                val end = text.indexOf('$', i + 1)
                if (end > i + 1) {
                    appendMath(text.substring(i + 1, end))
                    i = end + 1
                } else {
                    append('$')
                    i++
                }
            }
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

                is MarkdownBlock.Math -> MathBlock(block.latex, color)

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

@Composable
private fun MathBlock(latex: String, color: Color) {
    val rendered = remember(latex) { latexToText(latex) }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = rendered,
            style = MaterialTheme.typography.bodyLarge.copy(
                fontFamily = FontFamily.Serif,
                fontStyle = FontStyle.Italic,
                fontSize = 17.sp,
                lineHeight = 30.sp
            ),
            color = color,
            textAlign = TextAlign.Center
        )
    }
}

private val LATEX_SYMBOLS = mapOf(
    "alpha" to "α", "beta" to "β", "gamma" to "γ", "delta" to "δ",
    "epsilon" to "ε", "varepsilon" to "ε", "zeta" to "ζ", "eta" to "η",
    "theta" to "θ", "vartheta" to "ϑ", "iota" to "ι", "kappa" to "κ",
    "lambda" to "λ", "mu" to "μ", "nu" to "ν", "xi" to "ξ", "pi" to "π",
    "rho" to "ρ", "sigma" to "σ", "tau" to "τ", "upsilon" to "υ",
    "phi" to "φ", "varphi" to "φ", "chi" to "χ", "psi" to "ψ", "omega" to "ω",
    "Gamma" to "Γ", "Delta" to "Δ", "Theta" to "Θ", "Lambda" to "Λ",
    "Xi" to "Ξ", "Pi" to "Π", "Sigma" to "Σ", "Phi" to "Φ",
    "Psi" to "Ψ", "Omega" to "Ω",
    "times" to "×", "div" to "÷", "cdot" to "·", "pm" to "±", "mp" to "∓",
    "le" to "≤", "leq" to "≤", "leqslant" to "≤", "ge" to "≥", "geq" to "≥",
    "geqslant" to "≥", "ne" to "≠", "neq" to "≠", "approx" to "≈",
    "equiv" to "≡", "sim" to "∼", "propto" to "∝",
    "infty" to "∞", "partial" to "∂", "nabla" to "∇",
    "subset" to "⊂", "subseteq" to "⊆", "supset" to "⊃", "supseteq" to "⊇",
    "cup" to "∪", "cap" to "∩", "in" to "∈", "notin" to "∉", "ni" to "∋",
    "emptyset" to "∅", "varnothing" to "∅", "forall" to "∀", "exists" to "∃",
    "neg" to "¬", "land" to "∧", "lor" to "∨",
    "sum" to "∑", "prod" to "∏", "int" to "∫", "oint" to "∮",
    "angle" to "∠", "triangle" to "△", "perp" to "⊥", "parallel" to "∥",
    "ldots" to "…", "cdots" to "⋯", "dots" to "…", "vdots" to "⋮",
    "prime" to "′", "degree" to "°", "circ" to "∘", "bullet" to "•",
    "to" to "→", "rightarrow" to "→", "leftarrow" to "←", "leftrightarrow" to "↔",
    "Rightarrow" to "⇒", "Leftarrow" to "⇐", "Leftrightarrow" to "⇔",
    "mapsto" to "↦", "therefore" to "∴", "because" to "∵",
    "quad" to " ", "qquad" to "  ", "ast" to "∗", "star" to "⋆"
)

private val SUBSCRIPT_MAP = mapOf(
    '0' to '₀', '1' to '₁', '2' to '₂', '3' to '₃', '4' to '₄',
    '5' to '₅', '6' to '₆', '7' to '₇', '8' to '₈', '9' to '₉',
    '+' to '₊', '-' to '₋', '=' to '₌', '(' to '₍', ')' to '₎',
    'a' to 'ₐ', 'e' to 'ₑ', 'h' to 'ₕ', 'i' to 'ᵢ', 'j' to 'ⱼ',
    'k' to 'ₖ', 'l' to 'ₗ', 'm' to 'ₘ', 'n' to 'ₙ', 'o' to 'ₒ',
    'p' to 'ₚ', 'r' to 'ᵣ', 's' to 'ₛ', 't' to 'ₜ', 'u' to 'ᵤ',
    'v' to 'ᵥ', 'x' to 'ₓ'
)

private val SUPERSCRIPT_MAP = mapOf(
    '0' to '⁰', '1' to '¹', '2' to '²', '3' to '³', '4' to '⁴',
    '5' to '⁵', '6' to '⁶', '7' to '⁷', '8' to '⁸', '9' to '⁹',
    '+' to '⁺', '-' to '⁻', '=' to '⁼', '(' to '⁽', ')' to '⁾',
    'a' to 'ᵃ', 'b' to 'ᵇ', 'c' to 'ᶜ', 'd' to 'ᵈ', 'e' to 'ᵉ',
    'f' to 'ᶠ', 'g' to 'ᵍ', 'h' to 'ʰ', 'i' to 'ⁱ', 'j' to 'ʲ',
    'k' to 'ᵏ', 'l' to 'ˡ', 'm' to 'ᵐ', 'n' to 'ⁿ', 'o' to 'ᵒ',
    'p' to 'ᵖ', 'r' to 'ʳ', 's' to 'ˢ', 't' to 'ᵗ', 'u' to 'ᵘ',
    'v' to 'ᵛ', 'w' to 'ʷ', 'x' to 'ˣ', 'y' to 'ʸ', 'z' to 'ᶻ'
)

private fun toScript(text: String, table: Map<Char, Char>, mark: Char): String {
    if (text.isEmpty()) return ""
    val builder = StringBuilder()
    text.forEach { ch ->
        val mapped = table[ch] ?: return "$mark($text)"
        builder.append(mapped)
    }
    return builder.toString()
}

/** 把常见 LaTeX 公式转成可读的 Unicode 文本，避免原始命令直接露在气泡里 */
private fun latexToText(source: String): String {
    var s = source.trim()
    if (s.isEmpty()) return s

    s = s.replace("\\\\", "\n")
    s = Regex("\\\\(?:left|right|big|Big|bigg|Bigg)(?![A-Za-z])").replace(s, "")
    s = s.replace("\\,", " ").replace("\\;", " ").replace("\\:", " ").replace("\\!", "")
    s = s.replace("&", " ")
    s = Regex("\\\\(?:begin|end)\\s*\\{[^{}]*\\}").replace(s, "\n")
    s = Regex("\\\\(?:text|textrm|textnormal|mbox|mathrm|mathbf|mathit|operatorname)\\s*\\{([^{}]*)\\}")
        .replace(s) { it.groupValues[1] }
    s = Regex("\\\\(?:overline|bar|hat|widehat|tilde|widetilde|vec|dot|ddot)\\s*\\{([^{}]*)\\}")
        .replace(s) { it.groupValues[1] }

    repeat(6) {
        val match = Regex("\\\\sqrt\\s*(\\{[^{}]*\\}|[A-Za-z0-9])").find(s) ?: return@repeat
        val body = match.groupValues[1].removeSurrounding("{", "}")
        val replacement = if (body.length <= 1) "√$body" else "√($body)"
        s = s.replaceRange(match.range, replacement)
    }

    repeat(8) {
        val match = Regex("\\\\[dt]?frac\\s*\\{([^{}]*)\\}\\s*\\{([^{}]*)\\}").find(s) ?: return@repeat
        val numerator = match.groupValues[1].trim()
        val denominator = match.groupValues[2].trim()
        val top = if (numerator.length <= 1 || numerator.all { it.isLetterOrDigit() }) numerator else "($numerator)"
        val bottom = if (denominator.length <= 1 || denominator.all { it.isLetterOrDigit() }) denominator else "($denominator)"
        s = s.replaceRange(match.range, "$top⁄$bottom")
    }

    s = Regex("\\\\([A-Za-z]+)").replace(s) { match ->
        LATEX_SYMBOLS[match.groupValues[1]] ?: match.groupValues[1]
    }
    s = s.replace("\\{", "{").replace("\\}", "}").replace("\\%", "%")
        .replace("\\$", "$").replace("\\_", "_").replace("\\#", "#").replace("\\&", "&")
    s = s.replace("\\", "")

    // 模型常把组合数写成 C10^3 而不是 C_{10}^{3}，这里补成下标再转 Unicode
    s = Regex("(?<![A-Za-z])([CAPB])(\\d{1,2})(?=\\^)").replace(s) { match ->
        "${match.groupValues[1]}_{${match.groupValues[2]}}"
    }

    s = Regex("_\\s*\\{([^{}]*)\\}").replace(s) { match ->
        toScript(match.groupValues[1], SUBSCRIPT_MAP, '_')
    }
    s = Regex("\\^\\s*\\{([^{}]*)\\}").replace(s) { match ->
        toScript(match.groupValues[1], SUPERSCRIPT_MAP, '^')
    }
    s = Regex("_([A-Za-z0-9+\\-])").replace(s) { match ->
        toScript(match.groupValues[1], SUBSCRIPT_MAP, '_')
    }
    s = Regex("\\^([A-Za-z0-9+\\-])").replace(s) { match ->
        toScript(match.groupValues[1], SUPERSCRIPT_MAP, '^')
    }

    s = s.lines().joinToString("\n") { line ->
        line.replace(Regex("[ \\t]{2,}"), " ").trim()
    }
    return s.trim()
}

fun copyToClipboard(context: Context, text: String) {
    val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    manager.setPrimaryClip(ClipData.newPlainText("text", text))
}
