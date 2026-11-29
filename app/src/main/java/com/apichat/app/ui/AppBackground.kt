package com.apichat.app.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import com.apichat.app.R

/**
 * 全局背景：青绿粒子流图 + 渐变遮罩，保证文字可读。
 * 深色模式加深青遮罩，浅色模式用浅色薄雾遮罩。
 */
@Composable
fun AppBackground(modifier: Modifier = Modifier) {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f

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
