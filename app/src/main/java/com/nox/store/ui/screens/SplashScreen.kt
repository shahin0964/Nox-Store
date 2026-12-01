package com.nox.store.ui.screens

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.nox.store.R

@Composable
fun SplashScreen(modifier: Modifier = Modifier) {
    val infiniteTransition = rememberInfiniteTransition(label = "splashLoader")
    val rotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "splashRingRotation"
    )

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF030914))
    ) {
        Image(
            painter = painterResource(id = R.drawable.nox_splash_bg),
            contentDescription = "Nox Store",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )

        // Mask the static ring in the artwork (~72.8% vertical position) and render the animated ring
        val ringCenterY = maxHeight * 0.728f - 28.dp
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .offset(y = ringCenterY)
                .size(56.dp)
                .clip(CircleShape)
                .background(Color(0xFF030914)),
            contentAlignment = Alignment.Center
        ) {
            Canvas(
                modifier = Modifier
                    .size(44.dp)
                    .rotate(rotation)
            ) {
                val strokeWidth = 4.dp.toPx()
                drawArc(
                    brush = Brush.sweepGradient(
                        colors = listOf(
                            Color(0x0000E5FF),
                            Color(0xFF00E5FF),
                            Color(0xFF10B981),
                            Color(0xFFFFB300),
                            Color(0xFFFF8F00)
                        )
                    ),
                    startAngle = 0f,
                    sweepAngle = 290f,
                    useCenter = false,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                )
            }
        }
    }
}
