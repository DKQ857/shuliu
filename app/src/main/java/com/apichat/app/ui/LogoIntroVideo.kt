package com.apichat.app.ui

import android.graphics.Color as AndroidColor
import android.net.Uri
import android.widget.VideoView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.apichat.app.R

/**
 * 开场动态 logo：播放一遍内置视频，播完自动移除。
 * 四周加白色径向羽化，让白底视频与纯白页面无缝融合。
 */
@Composable
fun LogoIntroVideo(
    modifier: Modifier = Modifier,
    size: Dp = 170.dp
) {
    val context = LocalContext.current
    var finished by remember { mutableStateOf(false) }

    if (!finished) {
        Box(
            modifier = modifier.size(size),
            contentAlignment = Alignment.Center
        ) {
            AndroidView(
                factory = { ctx ->
                    VideoView(ctx).apply {
                        setBackgroundColor(AndroidColor.WHITE)
                        setOnCompletionListener { finished = true }
                        setVideoURI(
                            Uri.parse("android.resource://${ctx.packageName}/${R.raw.logo_intro}")
                        )
                        setOnPreparedListener { player ->
                            player.isLooping = false
                            player.setVolume(0f, 0f)
                            start()
                        }
                    }
                },
                modifier = Modifier.fillMaxSize()
            )

            // 边缘羽化，消除视频白底与页面纯白的色差边界
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.radialGradient(
                            0.55f to Color.White.copy(alpha = 0f),
                            0.82f to Color.White.copy(alpha = 0.55f),
                            1f to Color.White
                        )
                    )
            )
        }
    }
}
