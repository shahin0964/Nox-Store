package com.nox.store.ui.play

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nox.store.data.model.AppItem
import com.nox.store.data.model.DownloadState

/** Google Play style Search tab. */
@Composable
fun PlaySearchScreen(
    apps: List<AppItem>,
    downloadStates: Map<String, DownloadState>,
    onAppClick: (AppItem) -> Unit,
    onAppAction: (AppItem) -> Unit,
    avatarLetter: String,
    onAvatarClick: () -> Unit,
    recentSearches: List<String>,
    onSearchSubmitted: (String) -> Unit,
    onRemoveRecent: (String) -> Unit,
    onClearRecent: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    val focusManager = LocalFocusManager.current
    var query by rememberSaveable { mutableStateOf("") }
    var categoryFilter by rememberSaveable { mutableStateOf<String?>(null) }

    val results = when {
        categoryFilter != null -> apps.filter { PlayCategories.categoryOf(it) == categoryFilter }
        query.isBlank() -> emptyList()
        else -> apps
            .map { it to searchScore(it, query) }
            .filter { it.second > 0 }
            .sortedByDescending { it.second }
            .map { it.first }
    }

    Column(modifier = modifier.fillMaxSize().background(cs.background)) {
        // Search field + avatar
        Row(
            modifier = Modifier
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
                    .padding(start = 16.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.Search, contentDescription = null, tint = cs.onSurfaceVariant)
                Spacer(Modifier.width(12.dp))
                Box(modifier = Modifier.weight(1f)) {
                    if (query.isEmpty()) {
                        Text(
                            text = categoryFilter ?: "Search for apps & games",
                            color = cs.onSurfaceVariant,
                            fontSize = 16.sp,
                            maxLines = 1
                        )
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = {
                            query = it
                            categoryFilter = null
                        },
                        singleLine = true,
                        textStyle = TextStyle(color = cs.onSurface, fontSize = 16.sp),
                        cursorBrush = SolidColor(cs.primary),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = {
                            if (query.isNotBlank()) onSearchSubmitted(query.trim())
                            focusManager.clearFocus()
                        }),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (query.isNotEmpty() || categoryFilter != null) {
                    IconButton(onClick = {
                        query = ""
                        categoryFilter = null
                    }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Clear", tint = cs.onSurfaceVariant)
                    }
                }
            }
            Spacer(Modifier.width(12.dp))
            PlayAvatar(letter = avatarLetter, onClick = onAvatarClick)
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 110.dp)
        ) {
            if (query.isBlank() && categoryFilter == null) {
                // Recent searches
                if (recentSearches.isNotEmpty()) {
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "Recent searches",
                                fontSize = 16.sp,
                                color = cs.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                "Clear all",
                                fontSize = 14.sp,
                                color = cs.primary,
                                modifier = Modifier.clickable { onClearRecent() }
                            )
                        }
                    }
                    items(recentSearches.take(6), key = { "r_$it" }) { term ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    query = term
                                    onSearchSubmitted(term)
                                }
                                .padding(start = 20.dp, end = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.History, contentDescription = null, tint = cs.onSurfaceVariant)
                            Spacer(Modifier.width(20.dp))
                            Text(term, fontSize = 15.sp, color = cs.onSurface, modifier = Modifier.weight(1f))
                            IconButton(onClick = { onRemoveRecent(term) }) {
                                Icon(
                                    Icons.Rounded.Close,
                                    contentDescription = "Remove",
                                    tint = cs.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                // Browse categories (2-column grid of chips, Play style)
                item { PlaySectionHeader(title = "Browse apps") }
                items(PlayCategories.apps.chunked(2), key = { "ga_" + it.first().name }) { pair ->
                    CategoryGridRow(pair) { categoryFilter = it }
                }
                item { PlaySectionHeader(title = "Browse games") }
                items(PlayCategories.games.chunked(2), key = { "gg_" + it.first().name }) { pair ->
                    CategoryGridRow(pair) { categoryFilter = it }
                }
            } else {
                if (results.isEmpty()) {
                    item {
                        PlayEmpty(
                            "No results",
                            if (categoryFilter != null) "Nothing in $categoryFilter yet." else "No apps match \"$query\"."
                        )
                    }
                } else {
                    item { Spacer(Modifier.height(4.dp)) }
                    items(results, key = { "res_" + it.packageName }) { app ->
                        PlayListRow(
                            app = app,
                            downloadState = downloadStates[app.packageName] ?: DownloadState.Idle,
                            onClick = {
                                if (query.isNotBlank()) onSearchSubmitted(query.trim())
                                onAppClick(app)
                            },
                            onAction = { onAppAction(app) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CategoryGridRow(pair: List<PlayCategory>, onClick: (String) -> Unit) {
    val cs = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        pair.forEach { category ->
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(52.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(cs.surfaceContainer)
                    .clickable { onClick(category.name) }
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(category.icon, contentDescription = null, tint = cs.primary, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                Text(category.name, fontSize = 13.sp, color = cs.onSurface, maxLines = 2)
            }
        }
        if (pair.size == 1) Spacer(Modifier.weight(1f))
    }
}

/** Ranks how well an app matches the query (0 = no match). Typo tolerant. */
private fun searchScore(app: AppItem, raw: String): Int {
    val q = raw.trim().lowercase()
    if (q.isEmpty()) return 0
    val name = app.name.lowercase()
    var score = 0
    if (name == q) score += 100
    if (name.startsWith(q)) score += 60
    if (name.contains(q)) score += 40
    if (app.developer.lowercase().contains(q)) score += 20
    if (PlayCategories.categoryOf(app).lowercase().contains(q)) score += 15
    if (app.packageName.lowercase().contains(q)) score += 10
    if (app.summary.lowercase().contains(q) || app.description.lowercase().contains(q)) score += 5
    if (score == 0 && q.length >= 3) {
        // typo tolerance on each word of the name
        val tolerance = if (q.length <= 5) 1 else 2
        if (name.split(" ").any { word -> editDistance(word.take(q.length + 1), q) <= tolerance }) score += 8
    }
    return score
}

private fun editDistance(a: String, b: String): Int {
    val dp = IntArray(b.length + 1) { it }
    for (i in 1..a.length) {
        var prev = dp[0]
        dp[0] = i
        for (j in 1..b.length) {
            val tmp = dp[j]
            dp[j] = minOf(
                dp[j] + 1,
                dp[j - 1] + 1,
                prev + if (a[i - 1] == b[j - 1]) 0 else 1
            )
            prev = tmp
        }
    }
    return dp[b.length]
}
