package com.nox.store.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nox.store.R
import com.nox.store.data.model.AppItem
import com.nox.store.data.model.DownloadState
import com.nox.store.data.model.StoreNotice
import com.nox.store.ui.components.AppCardGridItem
import com.nox.store.ui.components.AppCardRow
import com.nox.store.ui.components.CategoryChips
import com.nox.store.ui.components.HeroBanner
import com.nox.store.ui.components.HomeSkeleton
import com.nox.store.ui.components.SectionHeader
import com.nox.store.ui.components.StoreSearchBar

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    apps: List<AppItem>,
    downloadStates: Map<String, DownloadState>,
    onAppClick: (AppItem) -> Unit,
    onAppAction: (AppItem) -> Unit,
    onNavigateToUpdates: () -> Unit,
    onProfileClick: () -> Unit = {},
    adminNotice: StoreNotice? = null,
    modifier: Modifier = Modifier,
    isRefreshing: Boolean = false,
    onRefresh: () -> Unit = {},
    wishlist: Set<String> = emptySet(),
    recentSearches: List<String> = emptyList(),
    onSearchSubmitted: (String) -> Unit = {},
    onRemoveRecentSearch: (String) -> Unit = {},
    onClearRecentSearches: () -> Unit = {}
) {
    val colorScheme = MaterialTheme.colorScheme
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("All") }
    val listState = rememberLazyListState()
    var searchFocused by remember { mutableStateOf(false) }
    val isWide = LocalConfiguration.current.screenWidthDp >= 600

    val categories = listOf("All", "Communication", "Productivity", "Personalization", "Development", "Tools")

    val updatesCount = apps.count { it.hasUpdate }

    val filteredApps = apps.filter { app ->
        val matchesCategory = selectedCategory == "All" || app.category.equals(selectedCategory, ignoreCase = true)
        val matchesSearch = searchQuery.isBlank() || fuzzyMatches(app, searchQuery)
        matchesCategory && matchesSearch
    }

    val isBrowsingHome = searchQuery.isBlank() && selectedCategory == "All"

    val newApps = apps.filter { it.isNew }.sortedByDescending { it.publishedAt }
    val featuredApps = (newApps + apps.filter { it.isFeatured })
        .distinctBy { it.packageName }
        .ifEmpty { apps.take(3) }
    val recommendedApps = apps.filterNot { it.isSelfApp }.ifEmpty { apps }.take(10)
    val topCharts = apps.sortedWith(
        compareByDescending<AppItem> { it.realDownloads }.thenByDescending { it.realStars }
    )

    // Subtle divider under the pinned header once the user scrolls
    val showHeaderDivider by remember {
        derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 8 }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colorScheme.background)
    ) {
        // Pinned header: search + categories
        StoreSearchBar(
            query = searchQuery,
            onQueryChange = { searchQuery = it },
            onProfileClick = onProfileClick,
            placeholder = stringResource(R.string.search_placeholder),
            onFocusChanged = { searchFocused = it },
            onSearch = onSearchSubmitted
        )

        CategoryChips(
            categories = categories,
            selectedCategory = selectedCategory,
            onCategorySelected = { selectedCategory = it }
        )

        if (showHeaderDivider) {
            HorizontalDivider(color = colorScheme.outline.copy(alpha = 0.6f), thickness = 0.5.dp)
        }

        // Catalog is still loading (only the built-in Nox Store entry is known yet)
        val showSkeleton = isRefreshing && apps.count { !it.isSelfApp } == 0
        val showRecent = searchFocused && searchQuery.isBlank() && recentSearches.isNotEmpty()
        val wishlistApps = apps.filter { it.packageName in wishlist }
        // Remember the query when the user opens a result from a search
        val openApp: (AppItem) -> Unit = { app ->
            if (searchQuery.isNotBlank()) onSearchSubmitted(searchQuery)
            onAppClick(app)
        }

        PullToRefreshBox(
            isRefreshing = isRefreshing && !showSkeleton,
            onRefresh = onRefresh,
            modifier = Modifier.fillMaxSize()
        ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 4.dp, bottom = 100.dp)
        ) {

            // Broadcast Notice Banner from Admin Panel
            if (!showRecent && adminNotice != null && adminNotice.message.isNotBlank() && searchQuery.isBlank()) {
                item {
                    NoticeBanner(notice = adminNotice)
                }
            }

            // Updates Available Callout
            if (!showRecent && updatesCount > 0 && searchQuery.isBlank()) {
                item {
                    UpdatesCallout(count = updatesCount, onClick = onNavigateToUpdates)
                }
            }

            if (showRecent) {
                item {
                    RecentSearchesList(
                        searches = recentSearches,
                        onSelect = { searchQuery = it },
                        onRemove = onRemoveRecentSearch,
                        onClear = onClearRecentSearches
                    )
                }
            } else if (showSkeleton) {
                item { HomeSkeleton() }
            } else if (isBrowsingHome) {
                // Featured carousel
                if (featuredApps.isNotEmpty()) {
                    item {
                        SectionHeader(
                            title = stringResource(R.string.home_featured),
                            subtitle = stringResource(R.string.home_featured_sub)
                        )
                        if (featuredApps.size == 1) {
                            val app = featuredApps.first()
                            HeroBanner(
                                app = app,
                                onClick = { onAppClick(app) },
                                onActionClick = { onAppAction(app) },
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )
                        } else {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                items(featuredApps) { app ->
                                    HeroBanner(
                                        app = app,
                                        onClick = { onAppClick(app) },
                                        onActionClick = { onAppAction(app) },
                                        modifier = Modifier.width(312.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Recommended row
                if (recommendedApps.isNotEmpty()) {
                    item {
                        SectionHeader(title = stringResource(R.string.home_recommended))
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(recommendedApps) { app ->
                                AppCardGridItem(
                                    app = app,
                                    onClick = { onAppClick(app) }
                                )
                            }
                        }
                    }
                }

                // Wishlist row
                if (wishlistApps.isNotEmpty()) {
                    item {
                        SectionHeader(
                            title = stringResource(R.string.home_wishlist),
                            subtitle = stringResource(R.string.home_wishlist_sub)
                        )
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(wishlistApps) { app ->
                                AppCardGridItem(app = app, onClick = { onAppClick(app) })
                            }
                        }
                    }
                }

                // Top charts (ranked) – 2 columns on tablets / landscape
                item {
                    SectionHeader(
                        title = stringResource(R.string.home_top_charts),
                        subtitle = stringResource(R.string.home_top_charts_sub)
                    )
                }
                val chartRows = topCharts.withIndex().toList().chunked(if (isWide) 2 else 1)
                items(chartRows) { row ->
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 5.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        row.forEach { (index, app) ->
                            val state = downloadStates[app.packageName] ?: DownloadState.Idle
                            AppCardRow(
                                app = app,
                                downloadState = state,
                                onClick = { onAppClick(app) },
                                onActionClick = { onAppAction(app) },
                                rank = index + 1,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (row.size == 1 && isWide) Spacer(modifier = Modifier.weight(1f))
                    }
                }
            } else {
                // Search / category results
                item {
                    val title = if (searchQuery.isNotBlank()) {
                        stringResource(R.string.home_results_for, searchQuery)
                    } else {
                        selectedCategory
                    }
                    SectionHeader(
                        title = title,
                        subtitle = pluralStringResource(R.plurals.apps_count, filteredApps.size, filteredApps.size)
                    )
                }

                if (filteredApps.isEmpty()) {
                    item {
                        EmptyResults(query = searchQuery)
                    }
                } else {
                    items(filteredApps.chunked(if (isWide) 2 else 1)) { row ->
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 5.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            row.forEach { app ->
                                val state = downloadStates[app.packageName] ?: DownloadState.Idle
                                AppCardRow(
                                    app = app,
                                    downloadState = state,
                                    onClick = { openApp(app) },
                                    onActionClick = { onAppAction(app) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            if (row.size == 1 && isWide) Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
        }
    }
}

@Composable
private fun NoticeBanner(notice: StoreNotice) {
    val colorScheme = MaterialTheme.colorScheme
    val (emoji, accentColor) = when (notice.type.uppercase()) {
        "WARNING" -> "⚠️" to Color(0xFFF59E0B)
        "UPDATE" -> "🚀" to Color(0xFF22D3EE)
        else -> "📢" to colorScheme.primary
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(accentColor.copy(alpha = 0.10f))
            .border(1.dp, accentColor.copy(alpha = 0.30f), RoundedCornerShape(18.dp))
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(accentColor.copy(alpha = 0.18f)),
            contentAlignment = Alignment.Center
        ) {
            Text(text = emoji, fontSize = 18.sp)
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column {
            Text(
                text = notice.title.uppercase(),
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = accentColor,
                letterSpacing = 0.6.sp
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = notice.message,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                color = colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun UpdatesCallout(count: Int, onClick: () -> Unit) {
    val colorScheme = MaterialTheme.colorScheme

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(
                Brush.horizontalGradient(
                    listOf(
                        colorScheme.primary.copy(alpha = 0.16f),
                        colorScheme.primary.copy(alpha = 0.06f)
                    )
                )
            )
            .clickable { onClick() }
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(colorScheme.primary),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.SystemUpdate,
                contentDescription = null,
                tint = colorScheme.onPrimary,
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = pluralStringResource(R.plurals.updates_available_count, count, count),
                color = colorScheme.onSurface,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = stringResource(R.string.updates_callout_sub),
                color = colorScheme.onSurfaceVariant,
                fontSize = 12.sp
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
            contentDescription = null,
            tint = colorScheme.primary,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun EmptyResults(query: String) {
    val colorScheme = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 40.dp, vertical = 56.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(72.dp)
                .clip(CircleShape)
                .background(colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.SearchOff,
                contentDescription = null,
                tint = colorScheme.onSurfaceVariant,
                modifier = Modifier.size(34.dp)
            )
        }
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = stringResource(R.string.empty_title),
            style = MaterialTheme.typography.titleLarge.copy(color = colorScheme.onSurface)
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = if (query.isNotBlank()) stringResource(R.string.empty_query, query)
            else stringResource(R.string.empty_category),
            style = MaterialTheme.typography.bodyMedium.copy(color = colorScheme.onSurfaceVariant),
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun RecentSearchesList(
    searches: List<String>,
    onSelect: (String) -> Unit,
    onRemove: (String) -> Unit,
    onClear: () -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 8.dp, top = 12.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.recent_searches),
                style = MaterialTheme.typography.titleLarge.copy(color = colorScheme.onSurface),
                modifier = Modifier.weight(1f)
            )
            Text(
                text = stringResource(R.string.clear_all),
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = colorScheme.primary,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { onClear() }
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            )
        }
        searches.forEach { term ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelect(term) }
                    .padding(start = 20.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.History,
                    contentDescription = null,
                    tint = colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(16.dp))
                Text(
                    text = term,
                    fontSize = 15.sp,
                    color = colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.remove),
                    tint = colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .clickable { onRemove(term) }
                        .padding(10.dp)
                )
            }
        }
    }
}

/**
 * Forgiving search: matches substrings in name/summary/developer/package, every word of a
 * multi-word query, and small typos in app names (e.g. "kibord" finds "Keyboard").
 */
private fun fuzzyMatches(app: AppItem, rawQuery: String): Boolean {
    val query = rawQuery.trim().lowercase()
    if (query.isEmpty()) return true
    val haystack = listOf(app.name, app.summary, app.developer, app.packageName, app.category)
        .joinToString(" ")
        .lowercase()
    if (haystack.contains(query)) return true

    val tokens = query.split(" ").filter { it.isNotBlank() }
    if (tokens.size > 1 && tokens.all { haystack.contains(it) }) return true

    val nameWords = app.name.lowercase().split(" ", "-", "_").filter { it.isNotBlank() }
    return tokens.all { token ->
        if (token.length < 3) return@all haystack.contains(token)
        val maxDistance = if (token.length <= 5) 1 else 2
        nameWords.any { word ->
            val candidate = if (word.length > token.length) word.take(token.length) else word
            levenshtein(token, candidate) <= maxDistance || levenshtein(token, word) <= maxDistance
        }
    }
}

private fun levenshtein(a: String, b: String): Int {
    if (a == b) return 0
    if (a.isEmpty()) return b.length
    if (b.isEmpty()) return a.length
    var prev = IntArray(b.length + 1) { it }
    var curr = IntArray(b.length + 1)
    for (i in 1..a.length) {
        curr[0] = i
        for (j in 1..b.length) {
            val cost = if (a[i - 1] == b[j - 1]) 0 else 1
            curr[j] = minOf(curr[j - 1] + 1, prev[j] + 1, prev[j - 1] + cost)
        }
        val tmp = prev
        prev = curr
        curr = tmp
    }
    return prev[b.length]
}
