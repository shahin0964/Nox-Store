package com.nox.store.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import com.nox.store.R
import com.nox.store.data.model.AppItem
import com.nox.store.data.model.DownloadState
import com.nox.store.ui.theme.NoxInstallGreen
import com.nox.store.ui.theme.NoxStar

@Composable
private fun MonogramFallbackIcon(
    appName: String,
    sizeDp: Int
) {
    val initial = appName.firstOrNull()?.uppercase() ?: "N"
    val gradientColors = when ((appName.hashCode() % 5 + 5) % 5) {
        0 -> listOf(Color(0xFF8B6CFF), Color(0xFF5B36F5))
        1 -> listOf(Color(0xFF34D399), Color(0xFF059669))
        2 -> listOf(Color(0xFFFF6FA5), Color(0xFFDB2777))
        3 -> listOf(Color(0xFF38BDF8), Color(0xFF0369A1))
        else -> listOf(Color(0xFFFBBF24), Color(0xFFEA580C))
    }

    Box(
        modifier = Modifier
            .size(sizeDp.dp)
            .clip(RoundedCornerShape((sizeDp * 0.24).dp))
            .background(Brush.linearGradient(gradientColors)),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = initial,
            color = Color.White,
            fontSize = (sizeDp * 0.42).sp,
            fontWeight = FontWeight.ExtraBold
        )
    }
}

/**
 * App icon used everywhere in the store.
 *
 * IMPORTANT: we intentionally do NOT load icons through PackageManager anymore.
 * On many phones (Samsung One UI themes, Xiaomi/HyperOS themes, icon packs, Android
 * "themed icons") PackageManager returns the phone-theme-tinted icon, which made the
 * store show recoloured / themed icons. Icons now always come from the catalog
 * (iconUrl) or, for Nox Store itself, from our own bundled launcher resource.
 * The [packageName] parameter is kept for source compatibility.
 */
@Composable
fun AppIcon(
    iconUrl: String,
    appName: String,
    modifier: Modifier = Modifier,
    sizeDp: Int = 54,
    packageName: String? = null,
    showNewBadge: Boolean = false
) {
    val context = LocalContext.current
    val isSelf = packageName != null && packageName == context.packageName

    val modelToLoad: Any? = remember(iconUrl, isSelf) {
        when {
            isSelf -> R.drawable.nox_store_logo
            iconUrl.isNotBlank() && !iconUrl.endsWith(".xml") -> iconUrl
            else -> null
        }
    }

    val shape = RoundedCornerShape((sizeDp * 0.24).dp)

    Box(modifier = modifier.size(sizeDp.dp)) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(shape)
                .border(0.6.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f), shape),
            contentAlignment = Alignment.Center
        ) {
            if (modelToLoad != null) {
                SubcomposeAsyncImage(
                    model = modelToLoad,
                    contentDescription = appName,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                    loading = { MonogramFallbackIcon(appName = appName, sizeDp = sizeDp) },
                    error = { MonogramFallbackIcon(appName = appName, sizeDp = sizeDp) }
                )
            } else {
                MonogramFallbackIcon(appName = appName, sizeDp = sizeDp)
            }
        }

        if (showNewBadge) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(3.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(NoxInstallGreen)
                    .padding(horizontal = 4.dp, vertical = 1.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "NEW",
                    color = Color.White,
                    fontSize = 7.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.4.sp,
                    lineHeight = 9.sp
                )
            }
        }
    }
}

/**
 * Play Store style list row: icon, name, developer/category line and rating line,
 * with the action button on the right. Optional [rank] shows a "Top charts" number.
 */
@Composable
fun AppCardRow(
    app: AppItem,
    downloadState: DownloadState,
    onClick: () -> Unit,
    onActionClick: () -> Unit,
    modifier: Modifier = Modifier,
    rank: Int? = null
) {
    val colorScheme = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val scale = rememberPressScale(interaction, 0.98f)

    val cardShape = RoundedCornerShape(24.dp)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(cardShape)
            .background(colorScheme.surfaceContainerLow)
            .border(1.dp, colorScheme.outline.copy(alpha = 0.5f), cardShape)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = onClick
            )
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (rank != null) {
            Text(
                text = "$rank",
                modifier = Modifier.width(26.dp),
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = colorScheme.onSurfaceVariant
            )
        }

        AppIcon(
            iconUrl = app.iconUrl,
            appName = app.name,
            sizeDp = 60,
            packageName = app.packageName,
            showNewBadge = app.isNew
        )

        Spacer(modifier = Modifier.width(14.dp))

        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = app.name,
                    modifier = Modifier.weight(1f, fill = false),
                    style = MaterialTheme.typography.titleMedium.copy(color = colorScheme.onSurface),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (app.isDevVerified || app.isSelfApp) {
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(
                        imageVector = Icons.Rounded.Verified,
                        contentDescription = "Verified",
                        tint = colorScheme.primary,
                        modifier = Modifier.size(15.dp)
                    )
                }
                if (app.isBeta) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(0xFFF59E0B).copy(alpha = 0.2f))
                            .padding(horizontal = 5.dp, vertical = 1.dp)
                    ) {
                        Text(
                            text = "BETA",
                            color = Color(0xFFF59E0B),
                            fontSize = 9.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(2.dp))

            Text(
                text = listOf(app.developer, app.category).filter { it.isNotBlank() }.joinToString(" • "),
                style = MaterialTheme.typography.bodyMedium.copy(color = colorScheme.onSurfaceVariant),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(3.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                RatingLabel(app = app)
                MetaDot()
                Text(
                    text = app.formattedSize,
                    fontSize = 12.sp,
                    color = colorScheme.onSurfaceVariant
                )
                if (app.hasUpdate) {
                    MetaDot()
                    Text(
                        text = "v${app.latestVersionName}",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colorScheme.primary,
                        maxLines = 1
                    )
                }
            }
        }

        Spacer(modifier = Modifier.width(10.dp))

        AppActionButton(
            app = app,
            downloadState = downloadState,
            onActionClick = onActionClick
        )
    }
}

@Composable
private fun MetaDot() {
    Text(text = "•", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
fun RatingLabel(app: AppItem, fontSizeSp: Int = 12) {
    val colorScheme = MaterialTheme.colorScheme
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = app.formattedRating,
            fontSize = fontSizeSp.sp,
            fontWeight = FontWeight.Medium,
            color = colorScheme.onSurfaceVariant
        )
        Icon(
            imageVector = Icons.Rounded.Star,
            contentDescription = null,
            tint = if (app.realStars > 0) NoxStar else colorScheme.onSurfaceVariant,
            modifier = Modifier.size((fontSizeSp - 1).dp)
        )
    }
}

/** Compact pill action button (Install / Update / Open / progress). */
@Composable
fun AppActionButton(
    app: AppItem,
    downloadState: DownloadState,
    onActionClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colorScheme = MaterialTheme.colorScheme

    AnimatedContent(
        targetState = downloadState,
        contentKey = { it::class },
        transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) },
        label = "actionButton",
        modifier = modifier
    ) { state ->
        when (state) {
            is DownloadState.Downloading -> {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .clickable { onActionClick() },
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(
                        progress = { state.progress },
                        modifier = Modifier.size(36.dp),
                        color = colorScheme.primary,
                        trackColor = colorScheme.primary.copy(alpha = 0.15f),
                        strokeWidth = 3.dp
                    )
                    Text(
                        text = "${state.progressPercent}",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = colorScheme.onSurface
                    )
                }
            }

            is DownloadState.Connecting -> {
                Box(modifier = Modifier.size(44.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(26.dp),
                        color = colorScheme.primary,
                        trackColor = colorScheme.primary.copy(alpha = 0.15f),
                        strokeWidth = 2.5.dp
                    )
                }
            }

            is DownloadState.Installing -> {
                PillButton(
                    text = stringResource(R.string.action_installing),
                    container = colorScheme.primary.copy(alpha = 0.14f),
                    content = colorScheme.primary,
                    onClick = null
                )
            }

            is DownloadState.Downloaded -> {
                PillButton(
                    text = stringResource(R.string.action_install),
                    container = colorScheme.primary,
                    content = colorScheme.onPrimary,
                    onClick = onActionClick
                )
            }

            else -> {
                when {
                    app.hasUpdate -> PillButton(
                        text = stringResource(R.string.action_update),
                        container = colorScheme.primary,
                        content = colorScheme.onPrimary,
                        onClick = onActionClick
                    )
                    app.isInstalled -> PillButton(
                        text = stringResource(R.string.action_open),
                        container = colorScheme.primary.copy(alpha = 0.12f),
                        content = colorScheme.primary,
                        onClick = onActionClick
                    )
                    else -> PillButton(
                        text = stringResource(R.string.action_install),
                        container = colorScheme.primary,
                        content = colorScheme.onPrimary,
                        onClick = onActionClick
                    )
                }
            }
        }
    }
}

@Composable
fun PillButton(
    text: String,
    container: Color,
    content: Color,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    val interaction = remember { MutableInteractionSource() }
    val scale = rememberPressScale(interaction, 0.94f)

    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .defaultMinSize(minWidth = 76.dp)
            .clip(RoundedCornerShape(50))
            .background(container)
            .then(
                if (onClick != null) Modifier.clickable(
                    interactionSource = interaction,
                    indication = LocalIndication.current,
                    onClick = onClick
                ) else Modifier
            )
            .padding(horizontal = 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = content,
            maxLines = 1
        )
    }
}

/** Play Store style tile for horizontal rows: big rounded icon, name, rating. */
@Composable
fun AppCardGridItem(
    app: AppItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colorScheme = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val scale = rememberPressScale(interaction, 0.95f)

    val cardShape = RoundedCornerShape(24.dp)

    Column(
        modifier = modifier
            .width(116.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(cardShape)
            .background(colorScheme.surfaceContainerLow)
            .border(1.dp, colorScheme.outline.copy(alpha = 0.5f), cardShape)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = onClick
            )
            .padding(10.dp)
    ) {
        AppIcon(
            iconUrl = app.iconUrl,
            appName = app.name,
            sizeDp = 96,
            packageName = app.packageName,
            showNewBadge = app.isNew
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = app.name,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontWeight = FontWeight.Medium,
                color = colorScheme.onSurface
            ),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )

        Spacer(modifier = Modifier.height(2.dp))

        RatingLabel(app = app, fontSizeSp = 11)
    }
}
