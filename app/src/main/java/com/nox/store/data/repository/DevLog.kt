package com.nox.store.data.repository

import android.content.Context
import android.util.Log
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Small persistent event log shown in Settings → Developer options.
 * Keeps the last [MAX_LINES] entries (auto-update runs, installs, skips, failures).
 */
object DevLog {
    private const val PREFS = "nox_dev_log"
    private const val KEY_LINES = "lines"
    private const val KEY_LAST_CHECK = "last_auto_check"
    private const val KEY_LAST_RESULT = "last_auto_result"
    private const val MAX_LINES = 80
    private const val SEP = "\u0001"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun log(context: Context, tag: String, message: String) {
        Log.i("NoxDev/$tag", message)
        try {
            val time = SimpleDateFormat("dd MMM HH:mm:ss", Locale.US).format(Date())
            val p = prefs(context)
            val lines = (p.getString(KEY_LINES, "") ?: "")
                .split(SEP).filter { it.isNotBlank() }
                .toMutableList()
            lines.add(0, "$time  [$tag] $message")
            p.edit().putString(KEY_LINES, lines.take(MAX_LINES).joinToString(SEP)).apply()
        } catch (_: Exception) {
        }
    }

    fun lines(context: Context): List<String> =
        (prefs(context).getString(KEY_LINES, "") ?: "").split(SEP).filter { it.isNotBlank() }

    fun clear(context: Context) {
        prefs(context).edit().remove(KEY_LINES).apply()
    }

    fun markAutoCheck(context: Context, result: String) {
        prefs(context).edit()
            .putLong(KEY_LAST_CHECK, System.currentTimeMillis())
            .putString(KEY_LAST_RESULT, result)
            .apply()
    }

    fun lastAutoCheck(context: Context): Pair<Long, String> {
        val p = prefs(context)
        return p.getLong(KEY_LAST_CHECK, 0L) to (p.getString(KEY_LAST_RESULT, "") ?: "")
    }
}
