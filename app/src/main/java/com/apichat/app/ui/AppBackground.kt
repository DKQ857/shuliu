package com.apichat.app.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import com.apichat.app.R
import com.apichat.app.data.SettingsStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 全局背景，支持三种模式：
 * 纯白（默认）/ 青绿粒子流 / 自定义图片（带遮罩保证文字可读）。
 */
@Composable
fun AppBackground(
    mode: String = SettingsStore.BG_WHITE,
    customPath: String = "",
    modifier: Modifier = Modifier
) {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f

    when {
        mode == SettingsStore.BG_CUSTOM && customPath.isNotBlank() -> {
            val bitmap by produceState<android.graphics.Bitmap?>(initialValue = null, customPath) {
                value = withContext(Dispatchers.IO) {
                    runCatching {
                        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                        BitmapFactory.decodeFile(customPath, bounds)
                        var sample = 1
                        while (bounds.outWidth / (sample * 2) >= 1440) sample *= 2
                        BitmapFactory.decodeFile(
                            customPath,
                            BitmapFactory.Options().apply { inSampleSize = sample }
                        )
                    }.getOrNull()
                }
            }

            Box(
                modifier = modifier
                    .fillMaxSize()
                    .background(if (dark) Color(0xFF0A0F0E) else Color.White)
            ) {
                bitmap?.let { bmp ->
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                if (dark) {
                                    Brush.verticalGradient(
                                        0f to Color(0xFF04211F).copy(alpha = 0.62f),
                                        0.5f to Color(0xFF04211F).copy(alpha = 0.45f),
                                        1f to Color(0xFF031C1B).copy(alpha = 0.60f)
                                    )
                                } else {
                                    Brush.verticalGradient(
                                        0f to Color.White.copy(alpha = 0.72f),
                                        0.5f to Color.White.copy(alpha = 0.55f),
                                        1f to Color.White.copy(alpha = 0.70f)
                                    )
                                }
                            )
                    )
                }
            }
        }

        mode == SettingsStore.BG_NEBULA -> {
            val scrim = if (dark) {
                Brush.verticalGradient(
                    0f to Color(0xFF04211F).copy(alpha = 0.60f),
                    0.30f to Color(0xFF04211F).copy(alpha = 0.36f),
                    0.65f to Color(0xFF04211F).copy(alpha = 0.24f),
                    1f to Color(0xFF031C1B).copy(alpha = 0.55f)
                )
            } else {
                Brush.verticalGradient(
                    0f to Color.White.copy(alpha = 0.68f),
                    0.35f to Color.White.copy(alpha = 0.40f),
                    0.70f to Color.White.copy(alpha = 0.30f),
                    1f to Color(0xFFEFFFFA).copy(alpha = 0.58f)
                )
            }

            Box(modifier = modifier.fillMaxSize()) {
                Image(
                    painter = painterResource(R.drawable.bg_particle_flow),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(scrim)
                )
            }
        }

        else -> {
            Box(
                modifier = modifier
                    .fillMaxSize()
                    .background(if (dark) Color(0xFF0A0F0E) else Color.White)
            )
        }
    }
}
