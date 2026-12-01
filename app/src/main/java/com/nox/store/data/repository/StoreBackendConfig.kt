package com.nox.store.data.repository

import android.content.Context

/**
 * Central Vercel API configuration for Nox Store (Option B: Vercel + GitHub JSON).
 *
 * After deploying `backend/` to Vercel, put your production URL in DEFAULT_BASE_URL
 * (e.g. "https://nox-store-api.vercel.app") and rebuild — or set it dynamically in
 * Admin Panel -> Approvals -> Backend Settings for testing.
 */
object StoreBackendConfig {
    const val DEFAULT_BASE_URL: String = "https://nox-store-api.vercel.app"
    const val DEFAULT_ADMIN_SECRET: String = "nox_98407f204537027f7c62d6a1"

    private const val PREFS_NAME = "nox_store_backend"
    private const val KEY_BASE_URL = "vercel_base_url"
    private const val KEY_ADMIN_SECRET = "admin_secret"

    fun getBaseUrl(context: Context): String {
        val saved = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_BASE_URL, null)
            ?.trim()
            ?.trimEnd('/')
        return if (!saved.isNullOrBlank()) saved else DEFAULT_BASE_URL.trim().trimEnd('/')
    }

    fun setBaseUrl(context: Context, url: String) {
        val cleaned = url.trim().trimEnd('/')
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_BASE_URL, cleaned)
            .apply()
    }

    fun getAdminSecret(context: Context): String {
        val saved = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_ADMIN_SECRET, null)
            ?.trim()
        return if (!saved.isNullOrBlank()) saved else DEFAULT_ADMIN_SECRET
    }

    fun setAdminSecret(context: Context, secret: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_ADMIN_SECRET, secret.trim())
            .apply()
    }

    fun isConfigured(context: Context): Boolean = getBaseUrl(context).isNotBlank()
}
