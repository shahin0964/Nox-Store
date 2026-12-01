package com.nox.store.ui.components

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.nox.store.R
import com.nox.store.data.model.AppItem
import com.nox.store.ui.theme.HeroGradientEnd
import com.nox.store.ui.theme.HeroGradientMid
import com.nox.store.ui.theme.HeroGradientStart

/**
 * Play Store style featured card: a large artwork area (banner image if the app has one,
 * otherwise a brand gradient) with the app icon, name, summary and action in a bottom strip.
 */
@Composable
fun HeroBanner(
    app: AppItem,
    onClick: () -> Unit,
    onActionClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interaction = remember { MutableInteractionSource() }
    val scale = rememberPressScale(interaction, 0.98f)
    val shape = RoundedCornerShape(24.dp)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(220.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(
                Brush.linearGradient(
                    colors = listOf(HeroGradientStart, HeroGradientMid, HeroGradientEnd)
                )
            )
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = onClick
            )
    ) {
        // Artwork
        if (app.bannerUrl.isNotBlank()) {
            AsyncImage(
                model = app.bannerUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            // Decorative glow blobs for a richer look without an image
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 8.dp, end = 8.dp)
                    .width(180.dp)
                    .height(140.dp)
                    .background(
                        Brush.radialGradient(
                            listOf(Color(0x6622D3EE), Color.Transparent)
                        )
                    )
            )
        }

        // Readability scrim
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to Color.Transparent,
                        0.35f to Color.Black.copy(alpha = 0.05f),
                        1f to Color.Black.copy(alpha = 0.78f)
                    )
                )
        )

        // Tag
        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(14.dp)
                .clip(RoundedCornerShape(50))
                .background(Color.Black.copy(alpha = 0.35f))
                .padding(horizontal = 10.dp, vertical = 4.dp)
        ) {
            Text(
                text = when {
                    app.isNew -> "NEW RELEASE • ${app.category.uppercase()}"
                    app.isSelfApp -> "FEATURED • NOX STORE"
                    else -> "FEATURED • ${app.category.uppercase()}"
                },
                color = Color.White,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.8.sp
            )
        }

        // Bottom info strip
        Row(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AppIcon(
                iconUrl = app.iconUrl,
                appName = app.name,
                sizeDp = 52,
                packageName = app.packageName,
                showNewBadge = app.isNew
            )

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = app.name,
                    color = Color.White,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = app.summary.ifBlank { app.developer },
                    color = Color.White.copy(alpha = 0.78f),
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "${app.formattedRating} ★",
                        color = Color.White.copy(alpha = 0.85f),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = "• ${app.formattedSize}",
                        color = Color.White.copy(alpha = 0.7f),
                        fontSize = 11.sp
                    )
                }
            }

            Spacer(modifier = Modifier.width(10.dp))

            val btnText = when {
                app.hasUpdate -> stringResource(R.string.action_update)
                app.isInstalled -> stringResource(R.string.action_open)
                else -> stringResource(R.string.action_install)
            }
            PillButton(
                text = btnText,
                container = Color.White,
                content = MaterialTheme.colorScheme.primary.let {
                    // Brand colour on white, always readable
                    if (it.luminanceSafe() > 0.6f) Color(0xFF4C2FD6) else it
                },
                onClick = onActionClick
            )
        }
    }
}

private fun Color.luminanceSafe(): Float = 0.2126f * red + 0.7152f * green + 0.0722f * blue
