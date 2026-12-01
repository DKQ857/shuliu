package com.apichat.app.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apichat.app.R

@Composable
fun LogoBadge(
    modifier: Modifier = Modifier,
    size: Dp = 40.dp
) {
    Image(
        painter = painterResource(R.drawable.ic_launcher_art),
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = modifier
            .size(size)
            .clip(CircleShape)
    )
}

@Composable
fun AssistantAvatar(size: Dp = 32.dp) {
    LogoBadge(size = size)
}

/** 按模型名推断的供应商徽标：颜色 + 图标字符 + 名称 */
data class ModelBrand(val label: String, val glyph: String, val color: Color)

fun brandOf(model: String): ModelBrand {
    val m = model.lowercase()
    return when {
        m.contains("deepseek") -> ModelBrand("DeepSeek", "🐳", Color(0xFF4D6BFE))
        m.contains("claude") || m.contains("anthropic") -> ModelBrand("Claude", "✳", Color(0xFFD97757))
        m.contains("qwen") || m.contains("tongyi") || m.contains("通义") -> ModelBrand("通义", "☁", Color(0xFF615CED))
        m.contains("glm") || m.contains("zhipu") || m.contains("智谱") -> ModelBrand("智谱", "◆", Color(0xFF3859FF))
        m.contains("kimi") || m.contains("moonshot") -> ModelBrand("Kimi", "🌙", Color(0xFF2B2B2B))
        m.contains("gemini") -> ModelBrand("Gemini", "✦", Color(0xFF4285F4))
        m.contains("doubao") || m.contains("豆包") || m.contains("volc") || m.contains("火山") ->
            ModelBrand("豆包", "🌋", Color(0xFF3B5BFF))
        m.contains("grok") -> ModelBrand("Grok", "𝕏", Color(0xFF171717))
        m.contains("gpt") || m.contains("openai") || m.startsWith("o1") || m.startsWith("o3") ->
            ModelBrand("OpenAI", "◎", Color(0xFF10A37F))
        else -> ModelBrand(
            label = model.ifBlank { "AI" },
            glyph = m.firstOrNull()?.uppercase() ?: "AI",
            color = Color(0xFF0F9D8A)
        )
    }
}

/** 消息头像：显示该条回复所用模型的供应商徽标 */
@Composable
fun ProviderAvatar(model: String, size: Dp = 30.dp) {
    val brand = brandOf(model)
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(brand.color),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = brand.glyph,
            color = Color.White,
            fontSize = (size.value * 0.5f).sp
        )
    }
}

@Composable
fun UserAvatar(size: Dp = 32.dp) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.secondaryContainer),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Filled.Person,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.size(size * 0.56f)
        )
    }
}

@Composable
fun PageTopBar(
    title: String,
    onBack: () -> Unit,
    actions: @Composable RowScope.() -> Unit = {}
) {
    Surface(color = Color.Transparent) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .height(56.dp)
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                    contentDescription = "返回",
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            actions()
        }
    }
}
