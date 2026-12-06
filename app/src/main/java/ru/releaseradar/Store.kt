package ru.releaseradar

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Простое локальное хранилище на JSON-файлах во внутренней папке приложения.
 * Все операции синхронизированы: UI и фоновый Worker могут работать одновременно.
 */
object Store {

    private val lock = Any()

    private fun artistsFile(c: Context) = File(c.filesDir, "artists.json")
    private fun releasesFile(c: Context) = File(c.filesDir, "releases.json")

    fun loadArtists(c: Context): List<Artist> = synchronized(lock) {
        val f = artistsFile(c)
        if (!f.exists()) return emptyList()
        runCatching {
            val arr = JSONArray(f.readText(Charsets.UTF_8))
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                val name = o.optString("name", "").trim()
                if (name.isEmpty()) null else Artist(
                    name = name,
                    itunesId = o.optLongOrNull("itunesId"),
                    deezerId = o.optLongOrNull("deezerId"),
                    yandexId = o.optLongOrNull("yandexId"),
                    musicBrainzId = o.optString("musicBrainzId", "").ifEmpty { null },
                    imageUrl = o.optString("imageUrl", "").ifEmpty { null },
                    addedAt = o.optLong("addedAt", 0L)
                )
            }.distinctBy { it.name.lowercase() }
        }.getOrDefault(emptyList())
    }

    fun saveArtists(c: Context, list: List<Artist>) = synchronized(lock) {
        val arr = JSONArray()
        list.distinctBy { it.name.lowercase() }.forEach { a ->
            arr.put(JSONObject().apply {
                put("name", a.name)
                put("itunesId", a.itunesId ?: JSONObject.NULL)
                put("deezerId", a.deezerId ?: JSONObject.NULL)
                put("yandexId", a.yandexId ?: JSONObject.NULL)
                put("musicBrainzId", a.musicBrainzId ?: JSONObject.NULL)
                put("imageUrl", a.imageUrl ?: JSONObject.NULL)
                put("addedAt", a.addedAt)
            })
        }
        writeAtomic(artistsFile(c), arr.toString())
    }

    fun loadReleases(c: Context): List<Release> = synchronized(lock) {
        val f = releasesFile(c)
        if (!f.exists()) return emptyList()
        runCatching {
            val arr = JSONArray(f.readText(Charsets.UTF_8))
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                val key = o.optString("key", "")
                val title = o.optString("title", "")
                if (key.isEmpty() || title.isEmpty()) null else Release(
                    key = key,
                    artist = o.optString("artist", ""),
                    title = title,
                    date = o.optString("date", "").ifEmpty { null },
                    type = o.optString("type", "album"),
                    source = o.optString("source", ""),
                    url = o.optString("url", "").ifEmpty { null },
                    coverUrl = o.optString("coverUrl", "").ifEmpty { null },
                    links = readLinks(o),
                    previewUrl = o.optString("previewUrl", "").ifEmpty { null },
                    firstSeen = o.optLong("firstSeen", 0L),
                    notified = o.optBoolean("notified", false)
                )
            }
        }.getOrDefault(emptyList()).let(::dedupeReleases)
    }

    fun saveReleases(c: Context, list: List<Release>) = synchronized(lock) {
        val trimmed = dedupeReleases(list)
            .sortedByDescending { it.date ?: "" }
            .take(3000)
        val arr = JSONArray()
        trimmed.forEach { r ->
            arr.put(JSONObject().apply {
                put("key", r.key)
                put("artist", r.artist)
                put("title", r.title)
                put("date", r.date ?: "")
                put("type", r.type)
                put("source", r.source)
                put("url", r.url ?: "")
                put("coverUrl", r.coverUrl ?: "")
                put("links", JSONObject().apply {
                    r.links.forEach { (service, link) -> put(service, link) }
                })
                put("previewUrl", r.previewUrl ?: "")
                put("firstSeen", r.firstSeen)
                put("notified", r.notified)
            })
        }
        writeAtomic(releasesFile(c), arr.toString())
    }

    /**
     * Старые записи хранили одну ссылку. Если карты ссылок нет,
     * восстанавливаем её из источника и адреса.
     */
    private fun readLinks(o: JSONObject): Map<String, String> {
        val stored = o.optJSONObject("links")
        if (stored != null) {
            val map = LinkedHashMap<String, String>()
            stored.keys().forEach { service ->
                val link = stored.optString(service, "")
                if (link.isNotBlank()) map[service] = link
            }
            if (map.isNotEmpty()) return map
        }
        val link = o.optString("url", "")
        val service = o.optString("source", "")
        return if (link.isNotBlank() && service.isNotBlank()) mapOf(service to link) else emptyMap()
    }

    private fun JSONObject.optLongOrNull(name: String): Long? {
        if (!has(name) || isNull(name)) return null
        val v = optLong(name, 0L)
        return if (v > 0L) v else null
    }

    /** Атомарная запись: сначала во временный файл, потом замена. */
    private fun writeAtomic(f: File, text: String) {
        val tmp = File(f.parentFile, f.name + ".tmp")
        tmp.writeText(text, Charsets.UTF_8)
        if (!tmp.renameTo(f)) {
            tmp.copyTo(f, overwrite = true)
            tmp.delete()
        }
    }
}
