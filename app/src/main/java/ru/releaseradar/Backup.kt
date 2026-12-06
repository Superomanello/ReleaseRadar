package ru.releaseradar

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * Резервная копия списка артистов и истории релизов в JSON.
 * Настройки и токены в бэкап не попадают.
 */
object Backup {

    data class Parsed(val artists: List<Artist>, val releases: List<Release>)

    fun toJson(context: Context): String {
        val root = JSONObject()
        root.put("app", "ReleaseRadar")
        root.put("version", 1)
        root.put("exportedAt", System.currentTimeMillis())

        val artists = JSONArray()
        Store.loadArtists(context).forEach { a ->
            artists.put(JSONObject().apply {
                put("name", a.name)
                put("itunesId", a.itunesId ?: JSONObject.NULL)
                put("deezerId", a.deezerId ?: JSONObject.NULL)
                put("yandexId", a.yandexId ?: JSONObject.NULL)
                put("musicBrainzId", a.musicBrainzId ?: JSONObject.NULL)
                put("imageUrl", a.imageUrl ?: JSONObject.NULL)
                put("addedAt", a.addedAt)
            })
        }
        root.put("artists", artists)

        val releases = JSONArray()
        Store.loadReleases(context).forEach { r ->
            releases.put(JSONObject().apply {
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
        root.put("releases", releases)

        return root.toString(2)
    }

    fun parse(text: String): Parsed? = runCatching {
        val root = JSONObject(text)

        val artists = ArrayList<Artist>()
        val artistArr = root.optJSONArray("artists") ?: JSONArray()
        for (i in 0 until artistArr.length()) {
            val o = artistArr.optJSONObject(i) ?: continue
            val name = o.optString("name", "").trim()
            if (name.isEmpty()) continue
            artists.add(
                Artist(
                    name = name,
                    itunesId = o.optLongOrNull("itunesId"),
                    deezerId = o.optLongOrNull("deezerId"),
                    yandexId = o.optLongOrNull("yandexId"),
                    musicBrainzId = o.optString("musicBrainzId", "").ifEmpty { null },
                    imageUrl = o.optString("imageUrl", "").ifEmpty { null },
                    addedAt = o.optLong("addedAt", System.currentTimeMillis())
                )
            )
        }

        val releases = ArrayList<Release>()
        val releaseArr = root.optJSONArray("releases") ?: JSONArray()
        for (i in 0 until releaseArr.length()) {
            val o = releaseArr.optJSONObject(i) ?: continue
            val key = o.optString("key", "")
            val title = o.optString("title", "")
            if (key.isEmpty() || title.isEmpty()) continue
            releases.add(
                Release(
                    key = key,
                    artist = o.optString("artist", ""),
                    title = title,
                    date = o.optString("date", "").ifEmpty { null },
                    type = o.optString("type", "album"),
                    source = o.optString("source", ""),
                    url = o.optString("url", "").ifEmpty { null },
                    coverUrl = o.optString("coverUrl", "").ifEmpty { null },
                    links = linksOf(o),
                    previewUrl = o.optString("previewUrl", "").ifEmpty { null },
                    firstSeen = o.optLong("firstSeen", System.currentTimeMillis()),
                    notified = o.optBoolean("notified", true)
                )
            )
        }

        Parsed(artists, releases)
    }.getOrNull()

    private fun linksOf(o: JSONObject): Map<String, String> {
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

    /** Добавляет данные из бэкапа к текущим. Возвращает (новых артистов, новых релизов). */
    fun restore(context: Context, parsed: Parsed): Pair<Int, Int> {
        val currentArtists = Store.loadArtists(context).toMutableList()
        val existingNames = currentArtists.map { it.name.lowercase() }.toMutableSet()
        var addedArtists = 0
        parsed.artists.forEach { artist ->
            if (existingNames.add(artist.name.lowercase())) {
                currentArtists.add(artist)
                addedArtists++
            }
        }
        Store.saveArtists(context, currentArtists)

        val currentReleases = Store.loadReleases(context).toMutableList()
        val existingKeys = currentReleases.map { ReleaseIdentity.of(it) }.toHashSet()
        var addedReleases = 0
        parsed.releases.forEach { release ->
            if (existingKeys.add(ReleaseIdentity.of(release))) {
                currentReleases.add(release)
                addedReleases++
            }
        }
        Store.saveReleases(context, currentReleases)

        return addedArtists to addedReleases
    }

    private fun JSONObject.optLongOrNull(name: String): Long? {
        if (!has(name) || isNull(name)) return null
        val v = optLong(name, 0L)
        return if (v > 0L) v else null
    }
}
