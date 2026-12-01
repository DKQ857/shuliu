package com.apichat.app.ui

import android.graphics.Color as AndroidColor
import android.net.Uri
import android.widget.VideoView
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.apichat.app.R
import kotlinx.coroutines.delay

/**
 * 开场动态 logo：播放一遍内置视频，播完自动移除。
 *
 * 视频背景已在打包前归一化为纯白（源视频背景是浅灰紫），
 * 再用一层同色纯白遮罩做淡入淡出，使画面与页面纯白背景完全无缝。
 */
@Composable
fun LogoIntroVideo(
    modifier: Modifier = Modifier,
    size: Dp = 170.dp
) {
    var playing by remember { mutableStateOf(false) }
    var done by remember { mutableStateOf(false) }
    var finished by remember { mutableStateOf(false) }

    // 覆盖层不透明度：未开始全白 -> 开始后淡入 -> 播完淡出
    val cover by animateFloatAsState(
        targetValue = if (playing && !done) 0f else 1f,
        animationSpec = tween(durationMillis = if (done) 300 else 480),
        label = "logoCover"
    )

    // 外层尺寸常驻：视频播完只移除画面，不塌陷高度，避免标题与编辑框跳动
    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center
    ) {
        if (!finished) {
            AndroidView(
                factory = { ctx ->
                    VideoView(ctx).apply {
                        setBackgroundColor(AndroidColor.WHITE)
                        setOnCompletionListener { done = true }
                        setVideoURI(
                            Uri.parse("android.resource://${ctx.packageName}/${R.raw.logo_intro}")
                        )
                        setOnPreparedListener { player ->
                            player.isLooping = false
                            player.setVolume(0f, 0f)
                            start()
                            playing = true
                        }
                    }
                },
                modifier = Modifier.fillMaxSize()
            )

            // 纯白遮罩：开场由白渐显，结束再渐隐回白
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.White.copy(alpha = cover))
            )
        }
    }

    LaunchedEffect(done) {
        if (done) {
            delay(340)
            finished = true
        }
    }
}
