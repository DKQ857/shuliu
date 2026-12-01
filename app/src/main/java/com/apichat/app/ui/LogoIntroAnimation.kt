package com.apichat.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.apichat.app.R
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * 开场动态 logo：纯代码绘制，不依赖视频资源。
 *
 * 中心是品牌图标，外围有光晕、扩散涟漪与环绕光点，
 * 入场缩放淡入，约 3 秒后淡出并把高度平滑收起，避免上方留下空白。
 */
@Composable
fun LogoIntroAnimation(
    modifier: Modifier = Modifier,
    size: Dp = 170.dp
) {
    var finished by remember { mutableStateOf(false) }
    val enter = remember { Animatable(0f) }
    val accent = MaterialTheme.colorScheme.primary

    LaunchedEffect(Unit) {
        enter.animateTo(1f, tween(durationMillis = 460, easing = FastOutSlowInEasing))
        delay(2100)
        finished = true
    }

    AnimatedVisibility(
        visible = !finished,
        enter = fadeIn(tween(180)) + expandVertically(tween(220)),
        exit = fadeOut(tween(260)) + shrinkVertically(tween(300, easing = FastOutSlowInEasing)),
        modifier = modifier
    ) {
        Box(
            modifier = Modifier.size(size),
            contentAlignment = Alignment.Center
        ) {
            val progress = enter.value
            val infinite = rememberInfiniteTransition(label = "logoIntro")
            val spin by infinite.animateFloat(
                initialValue = 0f,
                targetValue = 360f,
                animationSpec = infiniteRepeatable(tween(5600, easing = LinearEasing)),
                label = "spin"
            )
            val ripple by infinite.animateFloat(
                initialValue = 0f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(tween(2100, easing = LinearEasing)),
                label = "ripple"
            )
            val breathe by infinite.animateFloat(
                initialValue = 0.94f,
                targetValue = 1.06f,
                animationSpec = infiniteRepeatable(
                    tween(1500, easing = FastOutSlowInEasing),
                    RepeatMode.Reverse
                ),
                label = "breathe"
            )

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        alpha = progress
                        scaleX = 0.86f + 0.14f * progress
                        scaleY = 0.86f + 0.14f * progress
                    },
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val radius = this.size.minDimension / 2f
                    val centerPoint = center

                    // 中心外发光
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                accent.copy(alpha = 0.16f),
                                accent.copy(alpha = 0.05f),
                                Color.Transparent
                            ),
                            center = centerPoint,
                            radius = radius
                        ),
                        radius = radius,
                        center = centerPoint
                    )

                    // 两层向外扩散的涟漪
                    repeat(2) { index ->
                        val wave = ((ripple + index * 0.5f) % 1f)
                        drawCircle(
                            color = accent.copy(alpha = (1f - wave) * 0.30f),
                            radius = radius * (0.24f + 0.70f * wave),
                            center = centerPoint,
                            style = Stroke(width = 1.2.dp.toPx(), cap = StrokeCap.Round)
                        )
                    }

                    // 环绕光点
                    val count = 12
                    repeat(count) { index ->
                        val angle = Math.toRadians((spin + index * 360f / count).toDouble())
                        val wobble = sin((spin * 0.7f + index * 41f) * PI.toFloat() / 180f)
                        val orbit = radius * (0.62f + 0.05f * wobble)
                        val point = Offset(
                            x = centerPoint.x + cos(angle).toFloat() * orbit,
                            y = centerPoint.y + sin(angle).toFloat() * orbit
                        )
                        drawCircle(
                            color = accent.copy(alpha = 0.42f),
                            radius = radius * 0.019f,
                            center = point
                        )
                    }
                }

                // 中心品牌图标，边缘用白色径向渐变收进纯白背景
                Box(
                    modifier = Modifier
                        .size(size * 0.54f * breathe)
                        .clip(CircleShape)
                ) {
                    Image(
                        painter = painterResource(R.drawable.ic_launcher_art),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.radialGradient(
                                    0.60f to Color.White.copy(alpha = 0f),
                                    0.86f to Color.White.copy(alpha = 0.55f),
                                    1f to Color.White
                                )
                            )
                    )
                }
            }
        }
    }
}
