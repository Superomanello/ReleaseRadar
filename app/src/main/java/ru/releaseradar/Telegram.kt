package ru.releaseradar

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Отправка дайджеста в Telegram напрямую через Bot API.
 * Сервер не нужен: телефон сам делает HTTPS-запрос к api.telegram.org.
 */
object Telegram {

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .callTimeout(45, TimeUnit.SECONDS)
        .build()

    suspend fun sendMessage(token: String, chatId: String, text: String): Boolean =
        withContext(Dispatchers.IO) {
            if (token.isBlank() || chatId.isBlank()) return@withContext false
            runCatching {
                val body = FormBody.Builder()
                    .add("chat_id", chatId)
                    .add("text", text.take(4000))
                    .add("disable_web_page_preview", "true")
                    .build()
                val request = Request.Builder()
                    .url("https://api.telegram.org/bot$token/sendMessage")
                    .post(body)
                    .build()
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@withContext false
                    val json = JSONObject(response.body?.string() ?: return@withContext false)
                    json.optBoolean("ok", false)
                }
            }.getOrDefault(false)
        }

    /** Достаёт chat_id из последнего сообщения боту. */
    suspend fun getChatId(token: String): String? = withContext(Dispatchers.IO) {
        if (token.isBlank()) return@withContext null
        runCatching {
            val request = Request.Builder()
                .url("https://api.telegram.org/bot$token/getUpdates")
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext null
                val json = JSONObject(response.body?.string() ?: return@withContext null)
                val result = json.optJSONArray("result") ?: return@withContext null
                for (i in result.length() - 1 downTo 0) {
                    val update = result.optJSONObject(i) ?: continue
                    val message = update.optJSONObject("message")
                        ?: update.optJSONObject("channel_post")
                        ?: continue
                    val chat = message.optJSONObject("chat") ?: continue
                    val id = chat.optLong("id", 0L)
                    if (id != 0L) return@withContext id.toString()
                }
                null
            }
        }.getOrNull()
    }

    fun buildDigest(context: Context, releases: List<Release>): String {
        val res = Locales.wrap(context)
        val header = res.resources.getQuantityString(
            R.plurals.telegram_digest_header,
            releases.size,
            releases.size
        )
        val lines = releases
            .sortedByDescending { it.date ?: "" }
            .take(25)
            .joinToString("\n") { release ->
                val date = release.date?.let { " ($it)" } ?: ""
                "• ${release.artist} — ${release.title}$date"
            }
        return "$header\n\n$lines"
    }
}
