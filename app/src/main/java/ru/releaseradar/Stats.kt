package ru.releaseradar

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Анонимный счётчик: сколько людей установили приложение.
 *
 * Счётчик живёт на бесплатном публичном сервисе Abacus
 * (abacus.jasoncameron.dev). При первом запуске после установки приложение
 * один раз отправляет пустой GET-запрос — ни данных о телефоне, ни списка
 * артистов, ни истории прослушиваний не передаётся. Счётчик можно отключить
 * в настройках.
 */
object Stats {

    private const val BASE = "https://abacus.jasoncameron.dev"
    private const val NAMESPACE = "superomanello.github.io"
    private const val INSTALLS_KEY = "releaseradar-installs"

    /** Отмечает установку: один раз на устройство и только при согласии. */
    fun registerInstall(context: Context) {
        val prefs = Settings(context)
        if (prefs.statsCounted || !prefs.statsEnabled) return
        if (BuildConfig.DEBUG) return
        if (!Network.isOnline(context)) return

        val value = requestValue("$BASE/hit/$NAMESPACE/$INSTALLS_KEY") ?: return
        prefs.statsCounted = true
        prefs.usersCount = value
        prefs.usersCountAt = System.currentTimeMillis()
        AppLog.i("Stats", "Установка учтена, всего пользователей: $value")
    }

    /** Текущее значение счётчика установок. */
    fun fetchUsers(): Int? = requestValue("$BASE/get/$NAMESPACE/$INSTALLS_KEY")

    /** Сколько раз скачали APK с GitHub — с учётом автообновлений. */
    fun fetchDownloads(): Int? {
        val json = requestText(
            "https://api.github.com/repos/${BuildConfig.GITHUB_REPO}/releases?per_page=100",
            "ReleaseRadar/${BuildConfig.VERSION_NAME}"
        ) ?: return null
        return runCatching {
            val releases = JSONArray(json)
            var total = 0
            for (i in 0 until releases.length()) {
                val assets = releases.optJSONObject(i)?.optJSONArray("assets") ?: continue
                for (j in 0 until assets.length()) {
                    val asset = assets.optJSONObject(j) ?: continue
                    if (asset.optString("name").endsWith(".apk", ignoreCase = true)) {
                        total += asset.optInt("download_count", 0)
                    }
                }
            }
            total
        }.getOrNull()
    }

    private fun requestValue(url: String): Int? {
        val text = requestText(url, "ReleaseRadar/${BuildConfig.VERSION_NAME}") ?: return null
        return runCatching { JSONObject(text).optInt("value", -1) }
            .getOrNull()
            ?.takeIf { it >= 0 }
    }

    private fun requestText(url: String, userAgent: String): String? = runCatching {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 6000
            readTimeout = 6000
            setRequestProperty("User-Agent", userAgent)
            setRequestProperty("Accept", "application/json")
        }
        try {
            if (conn.responseCode !in 200..299) return null
            conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }.getOrNull()
}
