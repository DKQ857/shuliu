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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.apichat.app.R
import kotlin.math.cos
import kotlin.math.sin

private const val TAU = 6.2831855f

/**
 * 循环动态 logo：
 * - 中心能量球呼吸闪烁（不改变原图标造型）
 * - 外围粒子沿弧线持续旋转
 * - 径向羽化，无图形边界，融入页面背景
 */
@Composable
fun WelcomeLogo(
    modifier: Modifier = Modifier,
    size: Dp = 200.dp
) {
    val transition = rememberInfiniteTransition(label = "welcome-logo")

    val spin by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 28_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "stream-spin"
    )
    val breath by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2_600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "orb-breath"
    )

    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center
    ) {
        // 背景呼吸光晕
        Spacer(
            Modifier
                .fillMaxSize()
                .drawBehind {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color(0xFF5EEAD4).copy(alpha = 0.16f + 0.18f * breath),
                                Color.Transparent
                            )
                        ),
                        radius = this.size.minDimension * (0.44f + 0.05f * breath)
                    )
                }
        )

        // 原始图标保持静止，仅径向羽化融入背景
        Box(
            modifier = Modifier
                .fillMaxSize(0.94f)
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        ) {
            Image(
                painter = painterResource(R.drawable.ic_launcher_art),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Spacer(
                Modifier
                    .fillMaxSize()
                    .drawBehind {
                        drawRect(
                            brush = Brush.radialGradient(
                                colorStops = arrayOf(
                                    0f to Color.Black,
                                    0.62f to Color.Black,
                                    1f to Color.Transparent
                                )
                            ),
                            blendMode = BlendMode.DstIn
                        )
                    }
            )
        }

        // 外围旋转粒子流 + 中心呼吸闪烁
        Canvas(Modifier.fillMaxSize()) {
            val t = spin
            val b = breath
            val c = center
            val unit = this.size.minDimension / 2f

            // 淡淡的弧形轨道
            listOf(0.90f to 0.07f, 0.78f to 0.08f, 0.66f to 0.06f).forEach { (factor, alpha) ->
                val r = unit * factor
                drawArc(
                    color = Color(0xFF7FF5DF).copy(alpha = alpha),
                    startAngle = t * 360f,
                    sweepAngle = 250f,
                    useCenter = false,
                    topLeft = Offset(c.x - r, c.y - r * 0.94f),
                    size = Size(r * 2f, r * 1.88f),
                    style = Stroke(width = 0.7.dp.toPx())
                )
            }

            // 三股不同速度、不同方向的粒子流
            drawParticleStream(c, unit * 0.90f, t * TAU + 0.4f, 1.4.dp.toPx(), 26, Color(0xFF99F6E4), 0.38f)
            drawParticleStream(c, unit * 0.78f, -t * TAU * 1.6f + 2.1f, 1.1.dp.toPx(), 22, Color(0xFF5EEAD4), 0.46f)
            drawParticleStream(c, unit * 0.66f, t * TAU * 2.4f + 4.3f, 0.9.dp.toPx(), 18, Color(0xFFC7FFF4), 0.34f)

            // 中心能量球呼吸
            val glowRadius = unit * (0.30f + 0.06f * b)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFFEAFFFB).copy(alpha = 0.26f + 0.30f * b),
                        Color(0xFF5EEAD4).copy(alpha = 0.10f + 0.16f * b),
                        Color.Transparent
                    ),
                    center = c,
                    radius = glowRadius
                ),
                radius = glowRadius,
                center = c
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.24f + 0.38f * b),
                radius = unit * 0.035f,
                center = c
            )
        }
    }
}

private fun DrawScope.drawParticleStream(
    center: Offset,
    radius: Float,
    angleOffset: Float,
    dotRadius: Float,
    count: Int,
    color: Color,
    alpha: Float
) {
    for (i in 0 until count) {
        val angle = i.toFloat() / count * TAU + angleOffset
        val wobble = sin(angle * 3f + angleOffset * 2f) * radius * 0.035f
        val r = radius + wobble
        val position = Offset(
            center.x + cos(angle) * r,
            center.y + sin(angle) * r * 0.94f
        )
        val twinkle = 0.35f + 0.65f * (0.5f + 0.5f * sin(angle * 4f + angleOffset * 3f))

        // 沿弧线的切线方向拖尾，形成流动感
        val tangentX = -sin(angle) * radius
        val tangentY = cos(angle) * radius * 0.94f
        val length = kotlin.math.sqrt(tangentX * tangentX + tangentY * tangentY)
        if (length > 0.001f) {
            val trail = dotRadius * (7f + 5f * twinkle)
            drawLine(
                color = color.copy(alpha = alpha * twinkle * 0.32f),
                start = position,
                end = Offset(
                    position.x - tangentX / length * trail,
                    position.y - tangentY / length * trail
                ),
                strokeWidth = dotRadius * 0.85f,
                cap = androidx.compose.ui.graphics.StrokeCap.Round
            )
        }

        drawCircle(
            color = color.copy(alpha = alpha * twinkle),
            radius = dotRadius * (0.6f + 0.7f * twinkle),
            center = position
        )
    }
}
