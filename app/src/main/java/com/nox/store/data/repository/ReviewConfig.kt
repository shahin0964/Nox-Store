package com.nox.store.data.repository

/**
 * ===================== RATINGS & REVIEWS – DATABASE SETUP =====================
 *
 * Reviews already work WITHOUT a database: they are saved on this phone only.
 *
 * To make reviews online (shared by all users), create a free Supabase project
 * (https://supabase.com), run the SQL in REVIEWS_SETUP.md, then paste your values here:
 *
 *   SUPABASE_URL      -> Project Settings > API > Project URL   (e.g. https://abcd1234.supabase.co)
 *   SUPABASE_ANON_KEY -> Project Settings > API > anon public key
 *
 * Leave them empty ("") to keep using on-device storage.
 * ===========================================================================
 */
object ReviewConfig {
    const val SUPABASE_URL: String = ""
    const val SUPABASE_ANON_KEY: String = ""

    /** Table name used in Supabase. */
    const val TABLE: String = "reviews"

    val isOnline: Boolean
        get() = SUPABASE_URL.isNotBlank() && SUPABASE_ANON_KEY.isNotBlank()
}
