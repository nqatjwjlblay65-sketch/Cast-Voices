package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.AppLanguage
import com.example.model.AppThemeMode
import com.example.model.BrowserHistoryEntry
import com.example.model.SearchEngine
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.castVoicesDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "cast_voices_preferences"
)

data class UserPreferences(
    val language: AppLanguage = AppLanguage.SYSTEM,
    val themeMode: AppThemeMode = AppThemeMode.DARK,
    val searchEngine: SearchEngine = SearchEngine.DUCKDUCKGO,
    val desktopUserAgentDefault: Boolean = false,
    val recentPages: List<BrowserHistoryEntry> = emptyList(),
)

class UserPreferencesRepository(private val context: Context) {

    private object Keys {
        val LANGUAGE = stringPreferencesKey("language")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val SEARCH_ENGINE = stringPreferencesKey("search_engine")
        val DESKTOP_UA_DEFAULT = booleanPreferencesKey("desktop_ua_default")
        val RECENT_PAGES = stringPreferencesKey("recent_pages_json")
    }

    val preferencesFlow: Flow<UserPreferences> = context.castVoicesDataStore.data.map { prefs ->
        val language = prefs[Keys.LANGUAGE]?.let { code ->
            AppLanguage.entries.firstOrNull { it.code == code }
        } ?: AppLanguage.SYSTEM

        val themeMode = prefs[Keys.THEME_MODE]?.let { code ->
            AppThemeMode.entries.firstOrNull { it.code == code }
        } ?: AppThemeMode.DARK

        val searchEngine = prefs[Keys.SEARCH_ENGINE]?.let { id ->
            SearchEngine.entries.firstOrNull { it.id == id }
        } ?: SearchEngine.DUCKDUCKGO

        val desktopUa = prefs[Keys.DESKTOP_UA_DEFAULT] ?: false
        val history = decodeHistory(prefs[Keys.RECENT_PAGES])

        UserPreferences(
            language = language,
            themeMode = themeMode,
            searchEngine = searchEngine,
            desktopUserAgentDefault = desktopUa,
            recentPages = history,
        )
    }

    suspend fun setLanguage(language: AppLanguage) {
        context.castVoicesDataStore.edit { prefs ->
            prefs[Keys.LANGUAGE] = language.code
        }
    }

    suspend fun setThemeMode(themeMode: AppThemeMode) {
        context.castVoicesDataStore.edit { prefs ->
            prefs[Keys.THEME_MODE] = themeMode.code
        }
    }

    suspend fun setSearchEngine(engine: SearchEngine) {
        context.castVoicesDataStore.edit { prefs ->
            prefs[Keys.SEARCH_ENGINE] = engine.id
        }
    }

    suspend fun setDesktopUserAgentDefault(enabled: Boolean) {
        context.castVoicesDataStore.edit { prefs ->
            prefs[Keys.DESKTOP_UA_DEFAULT] = enabled
        }
    }

    suspend fun recordVisitedPage(url: String, title: String) {
        if (!url.startsWith("http://") && !url.startsWith("https://")) return
        val cleanTitle = title.ifBlank { url }.take(120)
        context.castVoicesDataStore.edit { prefs ->
            val current = decodeHistory(prefs[Keys.RECENT_PAGES]).toMutableList()
            current.removeAll { it.url.equals(url, ignoreCase = true) }
            current.add(
                0,
                BrowserHistoryEntry(
                    url = url,
                    title = cleanTitle,
                    visitedAtMillis = System.currentTimeMillis(),
                )
            )
            prefs[Keys.RECENT_PAGES] = encodeHistory(current.take(MAX_RECENT_PAGES))
        }
    }

    suspend fun clearHistory() {
        context.castVoicesDataStore.edit { prefs ->
            prefs.remove(Keys.RECENT_PAGES)
        }
    }

    private fun encodeHistory(items: List<BrowserHistoryEntry>): String {
        val array = JSONArray()
        items.forEach { entry ->
            val obj = JSONObject()
            obj.put("url", entry.url)
            obj.put("title", entry.title)
            obj.put("ts", entry.visitedAtMillis)
            array.put(obj)
        }
        return array.toString()
    }

    private fun decodeHistory(raw: String?): List<BrowserHistoryEntry> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val url = obj.optString("url")
                    if (url.startsWith("http://") || url.startsWith("https://")) {
                        add(
                            BrowserHistoryEntry(
                                url = url,
                                title = obj.optString("title").ifBlank { url },
                                visitedAtMillis = obj.optLong("ts", 0L),
                            )
                        )
                    }
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    companion object {
        private const val MAX_RECENT_PAGES = 15
    }
}
