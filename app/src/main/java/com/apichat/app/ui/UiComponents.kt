package com.apichat.app.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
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

/** 按模型名映射到供应商官方图标（simple-icons 矢量）与品牌色 */
data class ModelBrand(
    val label: String,
    val iconRes: Int?,
    val glyph: String,
    val color: Color,
    /** 位图图标（如豆包 3D 头像）用原色 Image 渲染，不做单色 tint */
    val bitmap: Boolean = false
)

fun brandOf(model: String): ModelBrand {
    val m = model.lowercase()
    return when {
        m.contains("deepseek") ->
            ModelBrand("DeepSeek", R.drawable.ic_brand_deepseek, "", Color(0xFF4D6BFE))
        m.contains("claude") || m.contains("anthropic") ->
            ModelBrand("Claude", R.drawable.ic_brand_anthropic, "", Color(0xFFD97757))
        m.contains("qwen") || m.contains("tongyi") || m.contains("通义") ->
            ModelBrand("通义", R.drawable.ic_brand_qwen, "", Color(0xFF615CED))
        m.contains("kimi") || m.contains("moonshot") ->
            ModelBrand("Kimi", R.drawable.ic_brand_moonshot, "", Color(0xFF17171C))
        m.contains("gemini") ->
            ModelBrand("Gemini", R.drawable.ic_brand_gemini, "", Color(0xFF1A73E8))
        m.contains("doubao") || m.contains("豆包") || m.contains("volc") || m.contains("火山") ->
            ModelBrand("豆包", R.drawable.ic_brand_doubao, "", Color(0xFF325AB4), bitmap = true)
        m.contains("grok") || m == "x" || m.startsWith("x-") ->
            ModelBrand("Grok", R.drawable.ic_brand_x, "", Color(0xFF17171C))
        m.contains("gpt") || m.contains("openai") || m.startsWith("o1") || m.startsWith("o3") ->
            ModelBrand("OpenAI", R.drawable.ic_brand_openai, "", Color(0xFF10A37F))
        m.contains("glm") || m.contains("zhipu") || m.contains("智谱") ->
            ModelBrand("智谱", R.drawable.ic_brand_zhipu, "智", Color(0xFF3859FF))
        m.contains("minimax") || m.contains("abab") ->
            ModelBrand("MiniMax", R.drawable.ic_brand_minimax, "M", Color(0xFFE73562))
        m.contains("ernie") || m.contains("wenxin") || m.contains("文心") ||
            m.contains("baidu") || m.contains("百度") ->
            ModelBrand("文心", R.drawable.ic_brand_baidu, "文", Color(0xFF2932E1))
        m.contains("mimo") || m.contains("xiaomi") || m.contains("小米") ->
            ModelBrand("小米", R.drawable.ic_brand_xiaomi, "MI", Color(0xFFFF6900))
        m.contains("openrouter") ->
            ModelBrand("OpenRouter", R.drawable.ic_brand_openrouter, "OR", Color(0xFF6467F2))
        else -> ModelBrand(
            label = model.ifBlank { "AI" },
            iconRes = null,
            glyph = m.firstOrNull()?.uppercase() ?: "AI",
            color = Color(0xFF0F9D8A)
        )
    }
}

/** 消息头像：直接显示该条回复所用供应商的官方图标 */
@Composable
fun ProviderAvatar(model: String, size: Dp = 30.dp) {
    val brand = brandOf(model)
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(Color.White)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        if (brand.iconRes != null && brand.bitmap) {
            Image(
                painter = painterResource(brand.iconRes),
                contentDescription = brand.label,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else if (brand.iconRes != null) {
            Icon(
                painter = painterResource(brand.iconRes),
                contentDescription = brand.label,
                tint = brand.color,
                modifier = Modifier.size(size * 0.62f)
            )
        } else {
            Text(
                text = brand.glyph,
                color = brand.color,
                fontSize = (size.value * 0.44f).sp
            )
        }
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
