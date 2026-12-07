package com.nox.store.ui.play

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.nox.store.data.model.AppItem
import com.nox.store.data.model.DownloadState
import com.nox.store.ui.components.AppActionButton
import com.nox.store.ui.components.AppIcon

// ---------------------------------------------------------------------------------------------
// Top bar: "Search for apps & games" pill + account avatar (Google Play style)
// ---------------------------------------------------------------------------------------------

@Composable
fun PlayTopBar(
    placeholder: String,
    avatarLetter: String,
    onSearchClick: () -> Unit,
    onAvatarClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .height(48.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(cs.surfaceContainerHigh)
                .clickable { onSearchClick() }
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Rounded.Search, contentDescription = null, tint = cs.onSurfaceVariant)
            Spacer(Modifier.width(12.dp))
            Text(
                text = placeholder,
                color = cs.onSurfaceVariant,
                fontSize = 16.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Icon(Icons.Rounded.Mic, contentDescription = null, tint = cs.onSurfaceVariant)
        }
        Spacer(Modifier.width(12.dp))
        PlayAvatar(letter = avatarLetter, onClick = onAvatarClick)
    }
}

@Composable
fun PlayAvatar(letter: String, onClick: () -> Unit, size: Int = 34) {
    Box(
        modifier = Modifier
            .size(size.dp)
            .clip(CircleShape)
            .background(Brush.linearGradient(listOf(Color(0xFF1A73E8), Color(0xFF34A853))))
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = letter.take(1).uppercase().ifBlank { "N" },
            color = Color.White,
            fontWeight = FontWeight.Bold,
            fontSize = (size / 2.3f).sp
        )
    }
}

// ---------------------------------------------------------------------------------------------
// Top tabs ("For you", "Top charts", "Categories"...) with an underline indicator
// ---------------------------------------------------------------------------------------------

@Composable
fun PlayTabs(
    tabs: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp)
        ) {
            tabs.forEachIndexed { index, title ->
                val isSel = index == selected
                Column(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onSelect(index) }
                        .padding(horizontal = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = title,
                        fontSize = 14.sp,
                        fontWeight = if (isSel) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (isSel) cs.primary else cs.onSurfaceVariant
                    )
                    Spacer(Modifier.height(10.dp))
                    Box(
                        modifier = Modifier
                            .width(if (isSel) 40.dp else 0.dp)
                            .height(3.dp)
                            .clip(RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp))
                            .background(if (isSel) cs.primary else Color.Transparent)
                    )
                }
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(cs.outlineVariant.copy(alpha = 0.6f))
        )
    }
}

// ---------------------------------------------------------------------------------------------
// Chips
// ---------------------------------------------------------------------------------------------

@Composable
fun PlayChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    icon: ImageVector? = null
) {
    val cs = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(8.dp)
    Row(
        modifier = Modifier
            .height(32.dp)
            .clip(shape)
            .background(if (selected) cs.secondaryContainer else Color.Transparent)
            .border(1.dp, if (selected) Color.Transparent else cs.outline, shape)
            .clickable { onClick() }
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp), tint = cs.onSurfaceVariant)
            Spacer(Modifier.width(6.dp))
        }
        Text(
            text = text,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            color = if (selected) cs.onSecondaryContainer else cs.onSurfaceVariant
        )
    }
}

// ---------------------------------------------------------------------------------------------
// Section header with arrow ("Recommended for you  →")
// ---------------------------------------------------------------------------------------------

@Composable
fun PlaySectionHeader(
    title: String,
    subtitle: String? = null,
    onMore: (() -> Unit)? = null
) {
    val cs = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onMore != null) Modifier.clickable { onMore() } else Modifier)
            .padding(start = 16.dp, end = 8.dp, top = 20.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
                color = cs.onSurface
            )
            if (subtitle != null) {
                Text(text = subtitle, fontSize = 13.sp, color = cs.onSurfaceVariant)
            }
        }
        if (onMore != null) {
            Icon(
                Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = "More",
                tint = cs.onSurfaceVariant
            )
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Small rating / meta text: "4.5 ★  •  12 MB"
// ---------------------------------------------------------------------------------------------

@Composable
fun PlayMeta(app: AppItem, showSize: Boolean = true) {
    val cs = MaterialTheme.colorScheme
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (app.realStars > 0) {
            Text(text = app.formattedRating, fontSize = 12.sp, color = cs.onSurfaceVariant)
            Icon(
                Icons.Rounded.Star,
                contentDescription = null,
                tint = cs.onSurfaceVariant,
                modifier = Modifier.size(11.dp)
            )
        } else {
            Text(text = if (app.isNew) "New" else "Free", fontSize = 12.sp, color = cs.onSurfaceVariant)
        }
        if (showSize && app.sizeBytes > 0) {
            Text(text = "  •  ${app.formattedSize}", fontSize = 12.sp, color = cs.onSurfaceVariant)
        }
    }
}

// ---------------------------------------------------------------------------------------------
// App tile used in horizontal rows
// ---------------------------------------------------------------------------------------------

@Composable
fun PlayAppTile(app: AppItem, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .width(96.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable { onClick() }
            .padding(4.dp)
    ) {
        AppIcon(iconUrl = app.iconUrl, appName = app.name, sizeDp = 88, packageName = app.packageName)
        Spacer(Modifier.height(8.dp))
        Text(
            text = app.name,
            fontSize = 13.sp,
            lineHeight = 17.sp,
            color = cs.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(2.dp))
        PlayMeta(app, showSize = false)
    }
}

@Composable
fun PlayAppRowSection(
    title: String,
    apps: List<AppItem>,
    onAppClick: (AppItem) -> Unit,
    subtitle: String? = null,
    onMore: (() -> Unit)? = null
) {
    if (apps.isEmpty()) return
    PlaySectionHeader(title = title, subtitle = subtitle, onMore = onMore)
    LazyRow(
        contentPadding = PaddingValues(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(apps, key = { it.packageName }) { app ->
            PlayAppTile(app = app, onClick = { onAppClick(app) })
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Big featured card (Play "Featured" / event card)
// ---------------------------------------------------------------------------------------------

@Composable
fun PlayFeatureCard(app: AppItem, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    Column(
        modifier = modifier
            .width(300.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable { onClick() }
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(160.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(
                    Brush.linearGradient(listOf(cs.primary.copy(alpha = 0.85f), cs.tertiary.copy(alpha = 0.75f)))
                )
        ) {
            if (app.bannerUrl.isNotBlank()) {
                AsyncImage(
                    model = app.bannerUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            if (app.isBeta || app.isNew) {
                Text(
                    text = if (app.isBeta) "EARLY ACCESS" else "NEW",
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .padding(10.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color.Black.copy(alpha = 0.55f))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        }
        Row(
            modifier = Modifier.padding(top = 10.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AppIcon(iconUrl = app.iconUrl, appName = app.name, sizeDp = 44, packageName = app.packageName)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = app.name,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = cs.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = app.developer,
                    fontSize = 12.sp,
                    color = cs.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                PlayMeta(app)
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Vertical list row (search results, category lists, top charts)
// ---------------------------------------------------------------------------------------------

@Composable
fun PlayListRow(
    app: AppItem,
    downloadState: DownloadState,
    onClick: () -> Unit,
    onAction: () -> Unit,
    rank: Int? = null,
    showButton: Boolean = true
) {
    val cs = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (rank != null) {
            Text(
                text = "$rank",
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                color = cs.onSurfaceVariant,
                modifier = Modifier.width(28.dp)
            )
        }
        AppIcon(iconUrl = app.iconUrl, appName = app.name, sizeDp = 60, packageName = app.packageName)
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = app.name,
                fontSize = 15.sp,
                color = cs.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = buildString {
                    append(app.developer)
                    append(" • ")
                    append(PlayCategories.categoryOf(app))
                    if (app.isBeta) append(" • Beta")
                },
                fontSize = 13.sp,
                color = cs.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (app.isInstalled && !app.hasUpdate) {
                Text(text = "Installed", fontSize = 12.sp, color = cs.onSurfaceVariant)
            } else {
                PlayMeta(app)
            }
        }
        if (showButton) {
            Spacer(Modifier.width(8.dp))
            AppActionButton(app = app, downloadState = downloadState, onActionClick = onAction)
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Category row (Categories tab)
// ---------------------------------------------------------------------------------------------

@Composable
fun PlayCategoryRow(category: PlayCategory, count: Int, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(category.icon, contentDescription = null, tint = cs.onSurfaceVariant, modifier = Modifier.size(24.dp))
        Spacer(Modifier.width(24.dp))
        Text(
            text = category.name,
            fontSize = 16.sp,
            color = cs.onSurface,
            modifier = Modifier.weight(1f)
        )
        if (count > 0) {
            Text(text = "$count", fontSize = 13.sp, color = cs.onSurfaceVariant)
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Simple sub-screen header with back arrow
// ---------------------------------------------------------------------------------------------

@Composable
fun PlayBackHeader(title: String, onBack: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = cs.onSurface)
        }
        Text(
            text = title,
            fontSize = 20.sp,
            fontWeight = FontWeight.Medium,
            color = cs.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun PlayEmpty(title: String, message: String) {
    val cs = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 32.dp, vertical = 64.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(text = title, fontSize = 18.sp, fontWeight = FontWeight.Medium, color = cs.onSurface)
        Spacer(Modifier.height(6.dp))
        Text(text = message, fontSize = 14.sp, color = cs.onSurfaceVariant)
    }
}
