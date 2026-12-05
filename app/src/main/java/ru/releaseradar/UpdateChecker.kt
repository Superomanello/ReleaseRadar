package ru.releaseradar

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

data class UpdateInfo(
    val version: String,
    val url: String,
    val notes: String
)

/**
 * Проверка обновлений через GitHub Releases.
 * Никакого сервера: приложение читает публичный API репозитория.
 *
 * Возвращает:
 *  - success(UpdateInfo) — есть новая версия;
 *  - success(null)       — обновлений нет;
 *  - failure             — не удалось проверить (нет сети, GitHub недоступен и т.п.).
 */
object UpdateChecker {

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .callTimeout(45, TimeUnit.SECONDS)
        .build()

    suspend fun check(context: Context): Result<UpdateInfo?> = withContext(Dispatchers.IO) {
        runCatching {
            val request = Request.Builder()
                .url("https://api.github.com/repos/${BuildConfig.GITHUB_REPO}/releases/latest")
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "ReleaseRadar/${BuildConfig.VERSION_NAME}")
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IOException("GitHub ответил ${response.code}")
                }
                val body = response.body?.string()
                    ?: throw IOException("Пустой ответ GitHub")
                val json = JSONObject(body)

                val tag = json.optString("tag_name", "")
                    .removePrefix("v")
                    .removePrefix("V")
                    .trim()
                if (tag.isEmpty() || compareVersions(tag, BuildConfig.VERSION_NAME) <= 0) {
                    return@use null
                }

                val assets = json.optJSONArray("assets")
                    ?: throw IOException("В релизе нет файлов")
                var url: String? = null
                for (i in 0 until assets.length()) {
                    val asset = assets.optJSONObject(i) ?: continue
                    val name = asset.optString("name", "")
                    if (name.endsWith(".apk", ignoreCase = true)) {
                        url = asset.optString("browser_download_url", "")
                        if (!url.isNullOrEmpty()) break
                    }
                }
                if (url.isNullOrEmpty()) {
                    throw IOException("В релизе нет APK")
                }

                UpdateInfo(
                    version = tag,
                    url = url,
                    notes = json.optString("body", "")
                )
            }
        }
    }

    /** Сравнение версий вида 1.2.3. Возвращает >0, если a новее b. */
    fun compareVersions(a: String, b: String): Int {
        val pa = a.split(".", "-").mapNotNull { it.toIntOrNull() }
        val pb = b.split(".", "-").mapNotNull { it.toIntOrNull() }
        val size = maxOf(pa.size, pb.size)
        for (i in 0 until size) {
            val va = pa.getOrElse(i) { 0 }
            val vb = pb.getOrElse(i) { 0 }
            if (va != vb) return va - vb
        }
        return 0
    }
}
