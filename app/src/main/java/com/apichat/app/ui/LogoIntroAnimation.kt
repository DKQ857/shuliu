package com.apichat.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.apichat.app.R
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * 开场动态 Logo：纯代码绘制，入场弹性放大淡入，约 2 秒后淡出并把高度平滑收起。
 *
 * 视觉层次（由内到外）：
 *  - 中心品牌图标：呼吸缩放，边缘径向渐隐融入纯白背景
 *  - 环绕光点：带彗星尾迹，沿轨道旋转
 *  - 双弧光环：两条相位相反的圆弧反向旋转
 *  - 涟漪扩散环 + 呼吸光晕 + 闪烁星点
 */
@Composable
fun LogoIntroAnimation(
    modifier: Modifier = Modifier,
    size: Dp = 170.dp
) {
    var finished by remember { mutableStateOf(false) }
    val enterAlpha = remember { Animatable(0f) }
    val enterScale = remember { Animatable(0.55f) }

    // 主色 + 衍生冷暖辅助色，让光晕与粒子更有层次
    val accent = MaterialTheme.colorScheme.primary
    val accentCool = lerp(accent, Color(0xFF38BDF8), 0.38f)
    val accentWarm = lerp(accent, Color(0xFFFBBF24), 0.22f)

    // 无限循环动效
    val infinite = rememberInfiniteTransition(label = "logo_intro_loop")
    val rotation by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(4200, easing = LinearEasing), RepeatMode.Restart),
        label = "rotation"
    )
    val rotationRev by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(6800, easing = LinearEasing), RepeatMode.Restart),
        label = "rotation_rev"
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

    // 中心图标呼吸缩放（0..1 -> 轻微 ±）
    val iconScale = 1f + 0.035f * (breathe - 0.5f)

    // 只播放一遍：弹性放大 + 淡入 → 停留 → 结束并收起高度
    LaunchedEffect(Unit) {
        coroutineScope {
            launch { enterAlpha.animateTo(1f, tween(420, easing = FastOutSlowInEasing)) }
            launch {
                enterScale.animateTo(
                    1f,
                    spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow)
                )
            }
        }
        delay(3200)
        finished = true
    }

    AnimatedVisibility(
        visible = !finished,
        enter = fadeIn(tween(200)) + expandVertically(tween(260)),
        exit = fadeOut(tween(300, easing = LinearEasing)) + shrinkVertically(tween(340, easing = FastOutSlowInEasing)),
        modifier = modifier
    ) {
        Box(
            modifier = Modifier
                .size(size)
                .graphicsLayer {
                    alpha = enterAlpha.value
                    scaleX = enterScale.value
                    scaleY = enterScale.value
                },
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val maxR = this.size.minDimension / 2f
                val twoPi = (2.0 * PI).toFloat()

                // 1. 呼吸光晕：冷色柔和发散，边缘渐隐无硬边
                val haloR = maxR * (0.82f + 0.09f * breathe)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            accent.copy(alpha = 0.24f),
                            accentCool.copy(alpha = 0.10f),
                            Color.Transparent
                        ),
                        center = center,
                        radius = haloR
                    ),
                    radius = haloR,
                    center = center
                )

                // 2. 两层相位错开的涟漪扩散环
                repeat(2) { i ->
                    val p = (ripple + i * 0.5f) % 1f
                    val ringR = maxR * (0.20f + 0.62f * p)
                    drawCircle(
                        color = lerp(accent, accentCool, p).copy(alpha = (1f - p) * 0.40f),
                        radius = ringR,
                        center = center,
                        style = Stroke(width = 1.3.dp.toPx(), cap = StrokeCap.Round)
                    )
                }

                // 3. 双弧光环：两条相位相反的圆弧反向旋转，营造轨道质感
                val arcR = maxR * 0.80f
                drawArc(
                    color = accentCool.copy(alpha = 0.32f),
                    startAngle = rotation * 360f,
                    sweepAngle = 118f,
                    useCenter = false,
                    topLeft = Offset(center.x - arcR, center.y - arcR),
                    size = Size(arcR * 2f, arcR * 2f),
                    style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round)
                )
                drawArc(
                    color = accentWarm.copy(alpha = 0.26f),
                    startAngle = -rotationRev * 360f + 180f,
                    sweepAngle = 78f,
                    useCenter = false,
                    topLeft = Offset(center.x - arcR, center.y - arcR),
                    size = Size(arcR * 2f, arcR * 2f),
                    style = Stroke(width = 1.4.dp.toPx(), cap = StrokeCap.Round)
                )

                // 4. 环绕光点：彗星尾迹 + 光点头部，整体旋转带径向起伏
                val pointCount = 8
                repeat(pointCount) { i ->
                    val angle = rotation * twoPi + i * (twoPi / pointCount)
                    val wobble = 1f + 0.06f * sin(rotation * twoPi + i * 1.7f)
                    val orbitR = maxR * 0.62f * wobble

                    // 彗星尾迹：沿轨道方向拖出短弧
                    val tailLen = 0.55f
                    drawArc(
                        color = accentCool.copy(alpha = 0.30f),
                        startAngle = Math.toDegrees((angle - tailLen).toDouble()).toFloat(),
                        sweepAngle = Math.toDegrees(tailLen.toDouble()).toFloat(),
                        useCenter = false,
                        topLeft = Offset(center.x - orbitR, center.y - orbitR),
                        size = Size(orbitR * 2f, orbitR * 2f),
                        style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round)
                    )

                    val x = center.x + cos(angle) * orbitR
                    val y = center.y + sin(angle) * orbitR
                    val pointR = 2.2.dp.toPx() * (0.7f + 0.3f * breathe)

                    // 光点柔和外圈
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(accent.copy(alpha = 0.55f), Color.Transparent),
                            center = Offset(x, y),
                            radius = pointR * 3.4f
                        ),
                        radius = pointR * 3.4f,
                        center = Offset(x, y)
                    )
                    // 光点主体：冷色向主色渐变并轻微呼吸
                    drawCircle(
                        color = lerp(accentCool, accent, 0.5f + 0.5f * breathe).copy(alpha = 0.92f),
                        radius = pointR,
                        center = Offset(x, y)
                    )
                }

                // 5. 闪烁星点：内圈散落的微小光点做明暗呼吸
                val sparkCount = 5
                repeat(sparkCount) { i ->
                    val tw = 0.5f + 0.5f * sin(rotation * twoPi * 2f + i * 1.31f)
                    val angle = i * (twoPi / sparkCount) + rotation * twoPi * 0.25f
                    val rr = maxR * (0.30f + 0.14f * sin(rotation * twoPi + i * 2.1f))
                    val x = center.x + cos(angle) * rr
                    val y = center.y + sin(angle) * rr
                    drawCircle(
                        color = accentWarm.copy(alpha = 0.50f * tw),
                        radius = 1.4.dp.toPx() * (0.5f + 0.6f * tw),
                        center = Offset(x, y)
                    )
                }

                // 6. 图标外圈细环：随呼吸轻微缩放
                drawCircle(
                    color = accent.copy(alpha = 0.18f),
                    radius = maxR * 0.53f * iconScale,
                    center = center,
                    style = Stroke(width = 1.0.dp.toPx(), cap = StrokeCap.Round)
                )
            }

            // 中心品牌图标：圆形裁剪 + 边缘渐隐融入纯白背景 + 呼吸缩放
            Box(
                modifier = Modifier
                    .size(size * 0.50f * iconScale)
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
                                0.60f to Color.Transparent,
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
}
