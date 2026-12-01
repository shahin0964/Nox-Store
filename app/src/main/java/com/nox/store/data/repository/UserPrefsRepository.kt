package com.nox.store.data.repository

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Small on-device store for personal data: wishlist (saved apps) and recent searches.
 */
class UserPrefsRepository(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences("nox_store_user", Context.MODE_PRIVATE)

    private val _wishlist = MutableStateFlow(loadList(KEY_WISHLIST).toSet())
    val wishlist: StateFlow<Set<String>> = _wishlist.asStateFlow()

    private val _recentSearches = MutableStateFlow(loadList(KEY_RECENT_SEARCHES))
    val recentSearches: StateFlow<List<String>> = _recentSearches.asStateFlow()

    fun isWishlisted(packageName: String): Boolean = packageName in _wishlist.value

    fun toggleWishlist(packageName: String) {
        val current = _wishlist.value
        val updated = if (packageName in current) current - packageName else current + packageName
        _wishlist.value = updated
        saveList(KEY_WISHLIST, updated.toList())
    }

    fun addRecentSearch(query: String) {
        val q = query.trim()
        if (q.length < 2) return
        val updated = (listOf(q) + _recentSearches.value.filterNot { it.equals(q, ignoreCase = true) })
            .take(MAX_RECENT)
        _recentSearches.value = updated
        saveList(KEY_RECENT_SEARCHES, updated)
    }

    fun removeRecentSearch(query: String) {
        val updated = _recentSearches.value.filterNot { it == query }
        _recentSearches.value = updated
        saveList(KEY_RECENT_SEARCHES, updated)
    }

    fun clearRecentSearches() {
        _recentSearches.value = emptyList()
        saveList(KEY_RECENT_SEARCHES, emptyList())
    }

    private fun loadList(key: String): List<String> {
        val raw = prefs.getString(key, null) ?: return emptyList()
        return raw.split(SEPARATOR).filter { it.isNotBlank() }
    }

    private fun saveList(key: String, values: List<String>) {
        prefs.edit().putString(key, values.joinToString(SEPARATOR)).apply()
    }

    companion object {
        private const val KEY_WISHLIST = "wishlist"
        private const val KEY_RECENT_SEARCHES = "recent_searches"
        private const val SEPARATOR = "\u001F"
        private const val MAX_RECENT = 8
    }
}
