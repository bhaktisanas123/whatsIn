package com.whatsin.app.data

import android.content.Context
import com.whatsin.app.network.UserProfile
import com.whatsin.app.ui.theme.ThemeMode
import org.json.JSONObject

/** Remembers the login, theme choice and (debug) server URL between app launches. */
object SessionStore {
    private const val PREFS = "whatsin_prefs"
    private const val KEY_TOKEN = "token"
    private const val KEY_USER = "user"
    private const val KEY_THEME = "theme_mode"
    private const val KEY_BACKEND = "backend_url"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun saveSession(context: Context, token: String, user: UserProfile) {
        val json = JSONObject().apply {
            put("id", user.id)
            put("name", user.name)
            put("email", user.email)
            put("phone", user.phone)
            put("gender", user.gender)
            put("dob", user.dob)
            put("age", user.age)
        }
        prefs(context).edit()
            .putString(KEY_TOKEN, token)
            .putString(KEY_USER, json.toString())
            .apply()
    }

    fun loadSession(context: Context): Pair<String, UserProfile>? {
        val p = prefs(context)
        val token = p.getString(KEY_TOKEN, null) ?: return null
        val raw = p.getString(KEY_USER, null) ?: return null
        return try {
            val j = JSONObject(raw)
            token to UserProfile(
                id = j.optString("id"),
                name = j.optString("name"),
                email = j.optString("email"),
                phone = j.optString("phone"),
                gender = j.optString("gender"),
                dob = j.optString("dob"),
                age = j.optInt("age")
            )
        } catch (_: Exception) {
            null
        }
    }

    fun clearSession(context: Context) {
        prefs(context).edit().remove(KEY_TOKEN).remove(KEY_USER).apply()
    }

    fun loadThemeMode(context: Context): ThemeMode =
        runCatching { ThemeMode.valueOf(prefs(context).getString(KEY_THEME, null) ?: "SYSTEM") }
            .getOrDefault(ThemeMode.SYSTEM)

    fun saveThemeMode(context: Context, mode: ThemeMode) {
        prefs(context).edit().putString(KEY_THEME, mode.name).apply()
    }

    fun loadBackendUrl(context: Context): String? = prefs(context).getString(KEY_BACKEND, null)

    fun saveBackendUrl(context: Context, url: String) {
        prefs(context).edit().putString(KEY_BACKEND, url).apply()
    }
}
