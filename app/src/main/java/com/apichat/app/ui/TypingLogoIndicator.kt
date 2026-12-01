package com.apichat.app.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.apichat.app.R
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * 回复等待动画：呼吸光晕 + 涟漪扩散 + 环绕光点，循环播放。
 * 内容全部绘制在 [size] × [size] 的正方形区域内并居中。
 */
@Composable
fun TypingLogoIndicator(
    modifier: Modifier = Modifier,
    size: Dp = 48.dp
) {
    val primary = MaterialTheme.colorScheme.primary

    val infinite = rememberInfiniteTransition(label = "typing_logo")
    val rotation by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(4200, easing = LinearEasing), RepeatMode.Restart),
        label = "rotation"
    )
    val breathe by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1600, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "breathe"
    )
    val ripple by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2600, easing = LinearEasing), RepeatMode.Restart),
        label = "ripple"
    )

    Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val maxR = this.size.minDimension / 2f

            // 呼吸光晕：边缘 alpha 渐隐到 0，不会出现硬边
            val haloR = maxR * (0.78f + 0.08f * breathe)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(primary.copy(alpha = 0.26f), primary.copy(alpha = 0f)),
                    center = center,
                    radius = haloR
                ),
                radius = haloR,
                center = center
            )

            // 两层相位错开的涟漪扩散环
            repeat(2) { i ->
                val p = (ripple + i * 0.5f) % 1f
                val ringR = maxR * (0.20f + 0.58f * p)
                drawCircle(
                    color = primary.copy(alpha = (1f - p) * 0.42f),
                    radius = ringR,
                    center = center,
                    style = Stroke(width = 1.2.dp.toPx())
                )
            }

            // 环绕光点：整体旋转 + 轻微径向起伏
            val twoPi = (2.0 * PI).toFloat()
            val pointCount = 6
            repeat(pointCount) { i ->
                val angle = rotation * twoPi + i * (twoPi / pointCount)
                val wobble = 1f + 0.06f * sin(rotation * twoPi + i * 1.7f)
                val orbitR = maxR * 0.68f * wobble
                val x = center.x + cos(angle) * orbitR
                val y = center.y + sin(angle) * orbitR
                val pointR = 1.6.dp.toPx() * (0.7f + 0.3f * breathe)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(primary.copy(alpha = 0.50f), primary.copy(alpha = 0f)),
                        center = Offset(x, y),
                        radius = pointR * 3.2f
                    ),
                    radius = pointR * 3.2f,
                    center = Offset(x, y)
                )
                drawCircle(
                    color = primary.copy(alpha = 0.9f),
                    radius = pointR,
                    center = Offset(x, y)
                )
            }
        }

        // 中心品牌图标：圆形裁剪 + 边缘渐隐融入背景
        Box(
            modifier = Modifier
                .size(size * 0.46f)
                .clip(CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Image(
                painter = painterResource(R.drawable.ic_launcher_art),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Canvas(modifier = Modifier.fillMaxSize()) {
                val r = this.size.minDimension / 2f
                drawCircle(
                    brush = Brush.radialGradient(
                        colorStops = arrayOf(
                            0.0f to Color.Transparent,
                            0.62f to Color.Transparent,
                            1.0f to Color.White
                        ),
                        center = center,
                        radius = r
                    ),
                    radius = r,
                    center = center
                )
            }
        }
    }
}
