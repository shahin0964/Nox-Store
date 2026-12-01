package com.nox.store.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Animated shimmer brush used by all skeleton placeholders. */
@Composable
fun rememberShimmerBrush(): Brush {
    val base = MaterialTheme.colorScheme.surfaceContainerHigh
    val highlight = MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)
    val transition = rememberInfiniteTransition(label = "shimmer")
    val x by transition.animateFloat(
        initialValue = -400f,
        targetValue = 1200f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmerX"
    )
    return Brush.linearGradient(
        colors = listOf(base, highlight, base),
        start = Offset(x, 0f),
        end = Offset(x + 400f, 200f)
    )
}

@Composable
private fun SkeletonBlock(
    brush: Brush,
    width: Dp? = null,
    height: Dp,
    corner: Dp = 8.dp,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .then(if (width != null) Modifier.width(width) else Modifier.fillMaxWidth())
            .height(height)
            .clip(RoundedCornerShape(corner))
            .background(brush)
    )
}

/** Placeholder for the Home feed while the catalog is loading. */
@Composable
fun HomeSkeleton(modifier: Modifier = Modifier) {
    val brush = rememberShimmerBrush()
    Column(modifier = modifier.fillMaxWidth()) {
        // Featured card
        SkeletonBlock(
            brush = brush,
            height = 200.dp,
            corner = 24.dp,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
        )
        // Recommended row
        SkeletonBlock(
            brush = brush,
            width = 180.dp,
            height = 18.dp,
            modifier = Modifier.padding(start = 20.dp, top = 8.dp, bottom = 12.dp)
        )
        Row(
            modifier = Modifier.padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            repeat(4) {
                Column {
                    SkeletonBlock(brush = brush, width = 88.dp, height = 88.dp, corner = 22.dp)
                    Spacer(modifier = Modifier.height(8.dp))
                    SkeletonBlock(brush = brush, width = 64.dp, height = 10.dp)
                }
            }
        }
        // List rows
        SkeletonBlock(
            brush = brush,
            width = 140.dp,
            height = 18.dp,
            modifier = Modifier.padding(start = 20.dp, top = 24.dp, bottom = 8.dp)
        )
        repeat(5) { AppRowSkeleton(brush) }
    }
}

@Composable
fun AppRowSkeleton(brush: Brush = rememberShimmerBrush()) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(60.dp)
                .clip(RoundedCornerShape(15.dp))
                .background(brush)
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            SkeletonBlock(brush = brush, width = 150.dp, height = 14.dp)
            Spacer(modifier = Modifier.height(8.dp))
            SkeletonBlock(brush = brush, width = 100.dp, height = 10.dp)
        }
        SkeletonBlock(brush = brush, width = 76.dp, height = 34.dp, corner = 17.dp)
    }
}
