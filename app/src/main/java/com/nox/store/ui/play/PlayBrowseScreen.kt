package com.nox.store.ui.play

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nox.store.data.model.AppItem
import com.nox.store.data.model.DownloadState
import com.nox.store.data.model.StoreNotice

/**
 * Google Play style "Apps" / "Games" home:
 * search pill + avatar, top tabs (For you · Top charts · New · Categories),
 * horizontal rows, featured cards, numbered charts and the Play category list.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayBrowseScreen(
    isGames: Boolean,
    allApps: List<AppItem>,
    downloadStates: Map<String, DownloadState>,
    onAppClick: (AppItem) -> Unit,
    onAppAction: (AppItem) -> Unit,
    onSearchClick: () -> Unit,
    onAvatarClick: () -> Unit,
    avatarLetter: String,
    updatesCount: Int,
    onOpenUpdates: () -> Unit,
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    notice: StoreNotice? = null,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    var selectedTab by rememberSaveable(isGames) { mutableIntStateOf(0) }
    var openCategory by rememberSaveable(isGames) { mutableStateOf<String?>(null) }
    var chartMode by rememberSaveable(isGames) { mutableIntStateOf(0) }

    val apps = remember(allApps, isGames) {
        allApps.filter { PlayCategories.isGame(it) == isGames }
    }
    val categories = remember(isGames) { if (isGames) PlayCategories.games else PlayCategories.apps }
    val label = if (isGames) "games" else "apps"

    BackHandler(enabled = openCategory != null) { openCategory = null }

    // ---------------- Category detail page ----------------
    val cat = openCategory
    if (cat != null) {
        val inCat = remember(apps, cat) {
            apps.filter { PlayCategories.categoryOf(it) == cat }
                .sortedByDescending { it.realDownloads }
        }
        Column(modifier = modifier.fillMaxSize().background(cs.background)) {
            PlayBackHeader(title = cat, onBack = { openCategory = null })
            LazyColumn(contentPadding = PaddingValues(bottom = 110.dp)) {
                if (inCat.isEmpty()) {
                    item { PlayEmpty("No $label yet", "Nothing has been published in $cat yet.") }
                } else {
                    item {
                        PlayAppRowSection(
                            title = "Popular in $cat",
                            apps = inCat.take(10),
                            onAppClick = onAppClick
                        )
                        PlaySectionHeader(title = "All $label")
                    }
                    items(inCat, key = { "cat_" + it.packageName }) { app ->
                        PlayListRow(
                            app = app,
                            downloadState = downloadStates[app.packageName] ?: DownloadState.Idle,
                            onClick = { onAppClick(app) },
                            onAction = { onAppAction(app) }
                        )
                    }
                }
            }
        }
        return
    }

    // ---------------- Main browse page ----------------
    val tabs = listOf("For you", "Top charts", "New", "Categories")
    val charted = remember(apps, chartMode) {
        when (chartMode) {
            1 -> apps.sortedByDescending { it.publishedAt }
            2 -> apps.sortedByDescending { it.realStars }
            else -> apps.sortedWith(
                compareByDescending<AppItem> { it.realDownloads }.thenByDescending { it.realStars }
            )
        }
    }
    val freshNew = remember(apps) { apps.sortedByDescending { it.publishedAt } }
    val featured = remember(apps) {
        (apps.filter { it.isFeatured } + apps.filter { it.isNew })
            .distinctBy { it.packageName }
            .ifEmpty { apps.sortedByDescending { it.realDownloads }.take(3) }
    }
    val recommended = remember(apps) {
        apps.filterNot { it.isInstalled }.ifEmpty { apps }.take(12)
    }
    val freshForYou = remember(apps) {
        apps.filter { it.publishedAt > 0 }.sortedByDescending { it.publishedAt }
            .ifEmpty { apps.reversed() }
            .take(12)
    }
    val byCategory = remember(apps) {
        apps.groupBy { PlayCategories.categoryOf(it) }
            .entries
            .sortedByDescending { it.value.size }
            .take(4)
            .map { it.key to it.value.sortedByDescending { a -> a.realDownloads }.take(12) }
    }
    val suggested = remember(apps) {
        apps.sortedByDescending { it.realStars }.take(6)
    }

    Column(modifier = modifier.fillMaxSize().background(cs.background)) {
        PlayTopBar(
            placeholder = "Search for apps & games",
            avatarLetter = avatarLetter,
            onSearchClick = onSearchClick,
            onAvatarClick = onAvatarClick
        )
        PlayTabs(tabs = tabs, selected = selectedTab, onSelect = { selectedTab = it })

        PullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = onRefresh,
            modifier = Modifier.fillMaxSize()
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 110.dp)
            ) {
                when (selectedTab) {
                    // ================= FOR YOU =================
                    0 -> {
                        if (notice != null && notice.message.isNotBlank()) {
                            item { NoticeCard(notice) }
                        }
                        if (updatesCount > 0) {
                            item { UpdatesCard(updatesCount, onOpenUpdates) }
                        }
                        if (apps.isEmpty()) {
                            item {
                                PlayEmpty(
                                    if (isGames) "No games yet" else "No apps yet",
                                    if (isGames) "Games published on Nox Store will show up here." else "Pull down to refresh the catalog."
                                )
                            }
                        } else {
                            item {
                                PlaySectionHeader(
                                    title = if (isGames) "Featured games" else "Featured apps",
                                    subtitle = "Hand-picked by Nox Store"
                                )
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    items(featured, key = { "f_" + it.packageName }) { app ->
                                        PlayFeatureCard(app = app, onClick = { onAppClick(app) })
                                    }
                                }
                            }
                            item {
                                PlayAppRowSection(
                                    title = "Recommended for you",
                                    apps = recommended,
                                    onAppClick = onAppClick
                                )
                            }
                            item {
                                PlayAppRowSection(
                                    title = "New & updated",
                                    apps = freshForYou,
                                    onAppClick = onAppClick,
                                    onMore = { selectedTab = 2 }
                                )
                            }
                            // "Popular in <Category>" rows, Play-style
                            byCategory.forEach { (catName, catApps) ->
                                item(key = "row_$catName") {
                                    PlayAppRowSection(
                                        title = "Popular in $catName",
                                        apps = catApps,
                                        onAppClick = onAppClick,
                                        onMore = { openCategory = catName }
                                    )
                                }
                            }
                            item {
                                PlaySectionHeader(title = "Suggested for you")
                            }
                            items(
                                suggested,
                                key = { "s_" + it.packageName }
                            ) { app ->
                                PlayListRow(
                                    app = app,
                                    downloadState = downloadStates[app.packageName] ?: DownloadState.Idle,
                                    onClick = { onAppClick(app) },
                                    onAction = { onAppAction(app) }
                                )
                            }
                        }
                    }

                    // ================= TOP CHARTS =================
                    1 -> {
                        item {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                listOf("Top free", "Trending", "Top rated").forEachIndexed { i, t ->
                                    PlayChip(text = t, selected = chartMode == i, onClick = { chartMode = i })
                                }
                            }
                        }
                        if (charted.isEmpty()) {
                            item { PlayEmpty("Nothing here yet", "Charts appear once $label are published.") }
                        }
                        itemsIndexed(charted, key = { _, a -> "c_" + a.packageName }) { index, app ->
                            PlayListRow(
                                app = app,
                                downloadState = downloadStates[app.packageName] ?: DownloadState.Idle,
                                onClick = { onAppClick(app) },
                                onAction = { onAppAction(app) },
                                rank = index + 1
                            )
                        }
                    }

                    // ================= NEW =================
                    2 -> {
                        val fresh = freshNew
                        item {
                            PlaySectionHeader(
                                title = "New & updated $label",
                                subtitle = "Recently published on Nox Store"
                            )
                        }
                        if (fresh.isEmpty()) {
                            item { PlayEmpty("Nothing new", "Check back soon.") }
                        }
                        items(fresh, key = { "n_" + it.packageName }) { app ->
                            PlayListRow(
                                app = app,
                                downloadState = downloadStates[app.packageName] ?: DownloadState.Idle,
                                onClick = { onAppClick(app) },
                                onAction = { onAppAction(app) }
                            )
                        }
                    }

                    // ================= CATEGORIES =================
                    else -> {
                        val counts = apps.groupingBy { PlayCategories.categoryOf(it) }.eachCount()
                        // Extra categories used by published apps that Play doesn't have
                        val known = categories.map { it.name }.toSet()
                        val extra = counts.keys.filter { it !in known }.sorted()
                            .map { PlayCategory(it, PlayCategories.iconFor(it)) }
                        item { Spacer(Modifier.height(8.dp)) }
                        items(categories + extra, key = { "cat_" + it.name }) { category ->
                            PlayCategoryRow(
                                category = category,
                                count = counts[category.name] ?: 0,
                                onClick = { openCategory = category.name }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NoticeCard(notice: StoreNotice) {
    val cs = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(cs.secondaryContainer)
            .padding(14.dp),
        verticalAlignment = Alignment.Top
    ) {
        Icon(Icons.Rounded.Campaign, contentDescription = null, tint = cs.onSecondaryContainer)
        Spacer(Modifier.width(12.dp))
        Column {
            Text(notice.title, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = cs.onSecondaryContainer)
            Text(notice.message, fontSize = 13.sp, color = cs.onSecondaryContainer)
        }
    }
}

@Composable
private fun UpdatesCard(count: Int, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(cs.surfaceContainerHigh)
            .clickable { onClick() }
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Rounded.SystemUpdate, contentDescription = null, tint = cs.primary, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text("Updates available", fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = cs.onSurface)
            Text(
                text = if (count == 1) "1 app can be updated" else "$count apps can be updated",
                fontSize = 13.sp,
                color = cs.onSurfaceVariant
            )
        }
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = cs.onSurfaceVariant)
    }
}
