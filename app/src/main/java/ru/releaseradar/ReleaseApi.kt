package ru.releaseradar

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

/**
 * Источники данных о релизах.
 *
 * iTunes  — основной, без ключа, стабильно работает из РФ.
 * Yandex  — официальный публичный API музыки, без токена, лучший каталог для РФ.
 * Deezer  — опция, каталог из РФ может быть неполным.
 * MusicBrainz — опция, у некоторых провайдеров блокируется.
 */
object ReleaseApi {

    private const val TAG = "ReleaseApi"
    private const val UA = "SoundFound/${BuildConfig.VERSION_NAME} (https://github.com/Superomanello/SoundFound)"
    private const val MIN_GAP_MS = 1200L

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .callTimeout(45, TimeUnit.SECONDS)
        .build()

    private val lastCall = AtomicLong(0L)

    // ------------------------------------------------------------- добавление

    suspend fun resolveArtist(rawName: String, sources: SourceFlags): Artist? =
        withContext(Dispatchers.IO) {
            val name = rawName.trim()
            if (name.isEmpty() || !sources.any) return@withContext null

            var itunesId: Long? = null
            var itunesName: String? = null
            var yandexId: Long? = null
            var yandexName: String? = null
            var deezerId: Long? = null
            var deezerName: String? = null
            var musicBrainzId: String? = null
            var musicBrainzName: String? = null

            if (sources.itunes) {
                searchItunesArtist(name)?.let {
                    itunesId = it.first
                    itunesName = it.second
                }
            }
            if (sources.yandex) {
                searchYandexArtist(name)?.let {
                    yandexId = it.first
                    yandexName = it.second
                }
            }
            if (sources.deezer) {
                searchDeezerArtist(name)?.let {
                    deezerId = it.first
                    deezerName = it.second
                }
            }
            if (sources.musicBrainz) {
                searchMusicBrainzArtist(name)?.let {
                    musicBrainzId = it.first
                    musicBrainzName = it.second
                }
            }

            val found = itunesId != null || yandexId != null ||
                deezerId != null || musicBrainzId != null
            if (!found) return@withContext null

            val canonical = (itunesName ?: yandexName ?: deezerName ?: musicBrainzName ?: name).trim()
            Artist(
                name = canonical.ifEmpty { name },
                itunesId = itunesId,
                deezerId = deezerId,
                yandexId = yandexId,
                musicBrainzId = musicBrainzId,
                imageUrl = fetchArtistImage(yandexId, deezerId, sources)
            )
        }

    /** Дополняет недостающие ID, если пользователь включил новый источник. */
    suspend fun ensureIds(artist: Artist, sources: SourceFlags): Artist =
        withContext(Dispatchers.IO) {
            var result = artist

            if (sources.itunes && result.itunesId == null) {
                searchItunesArtist(result.name)?.let { result = result.copy(itunesId = it.first) }
            }
            if (sources.yandex && result.yandexId == null) {
                searchYandexArtist(result.name)?.let { result = result.copy(yandexId = it.first) }
            }
            if (sources.deezer && result.deezerId == null) {
                searchDeezerArtist(result.name)?.let { result = result.copy(deezerId = it.first) }
            }
            if (sources.musicBrainz && result.musicBrainzId == null) {
                searchMusicBrainzArtist(result.name)?.let { result = result.copy(musicBrainzId = it.first) }
            }
            if (result.imageUrl == null) {
                fetchArtistImage(result.yandexId, result.deezerId, sources)?.let {
                    result = result.copy(imageUrl = it)
                }
            }
            result
        }

    /**
     * Фото артиста. iTunes его не отдаёт, поэтому берём у Яндекса,
     * а если его нет — у Deezer.
     */
    private fun fetchArtistImage(
        yandexId: Long?,
        deezerId: Long?,
        sources: SourceFlags
    ): String? {
        if (sources.yandex && yandexId != null) {
            val url = "https://api.music.yandex.net/artists/$yandexId"
            val json = getJson(url, minGapMs = 300L)
            val uri = json?.optJSONObject("result")
                ?.optJSONObject("artist")
                ?.optJSONObject("cover")
                ?.optString("uri", "")
                .orEmpty()
            yandexCover(uri)?.let { return it }
        }
        if (sources.deezer && deezerId != null) {
            val url = "https://api.deezer.com/artist/$deezerId"
            val json = getJson(url, minGapMs = 400L)
            val pic = json?.optString("picture_xl", "").orEmpty()
                .ifBlank { json?.optString("picture_big", "").orEmpty() }
            if (pic.isNotBlank()) return pic
        }
        return null
    }

    // ---------------------------------------------------------------- релизы

    suspend fun fetchReleases(artist: Artist, sources: SourceFlags): List<Release> =
        withContext(Dispatchers.IO) {
            val merged = LinkedHashMap<String, Release>()

            fun add(release: Release) {
                val existing = merged[release.key]
                if (existing == null) {
                    merged[release.key] = release
                } else {
                    merged[release.key] = existing.copy(
                        coverUrl = existing.coverUrl ?: release.coverUrl,
                        previewUrl = existing.previewUrl ?: release.previewUrl,
                        links = existing.links + release.links.filterKeys { it !in existing.links }
                    )
                }
            }

            if (sources.itunes && artist.itunesId != null) {
                fetchItunes(artist).forEach(::add)
            }
            if (sources.yandex && artist.yandexId != null) {
                fetchYandex(artist).forEach(::add)
            }
            if (sources.deezer && artist.deezerId != null) {
                fetchDeezer(artist).forEach(::add)
            }
            if (sources.musicBrainz && artist.musicBrainzId != null) {
                fetchMusicBrainz(artist).forEach(::add)
            }

            merged.values.toList()
        }

    // ------------------------------------------------------------------ iTunes

    private fun searchItunesArtist(name: String): Pair<Long, String>? {
        val q = URLEncoder.encode(name, "UTF-8")
        val url = "https://itunes.apple.com/search?term=$q&entity=musicArtist&limit=10&country=US"
        val json = getJson(url) ?: return null
        val arr = json.optJSONArray("results") ?: return null

        var first: Pair<Long, String>? = null
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val id = o.optLong("artistId", 0L)
            if (id <= 0L) continue
            val n = o.optString("artistName", "").trim()
            if (first == null) first = id to n
            if (n.equals(name, ignoreCase = true)) return id to n
        }
        return first
    }

    private fun fetchItunes(artist: Artist): List<Release> {
        val id = artist.itunesId ?: return emptyList()
        val url = "https://itunes.apple.com/lookup?id=$id&entity=album&limit=200&country=US"
        val json = getJson(url) ?: return emptyList()
        val arr = json.optJSONArray("results") ?: return emptyList()

        val out = ArrayList<Release>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            if (o.optString("wrapperType") != "collection") continue

            val albumArtistId = o.optLong("artistId", 0L)
            if (albumArtistId != 0L && albumArtistId != id) continue

            val title = o.optString("collectionName", "").trim()
            if (title.isEmpty()) continue

            val date = normalizeDate(o.optString("releaseDate", ""))
            val tracks = o.optInt("trackCount", 0)
            val type = typeFromTracks(tracks)
            val link = o.optString("collectionViewUrl", "").ifEmpty { null }

            out.add(
                Release(
                    key = contentKey(artist.name, title, date),
                    artist = artist.name,
                    title = title,
                    date = date,
                    type = type,
                    source = "itunes",
                    url = link,
                    coverUrl = itunesArtwork(o.optString("artworkUrl100", "")),
                    links = link?.let { mapOf("itunes" to it) } ?: emptyMap()
                )
            )
        }
        return out
    }

    // ------------------------------------------------------------------ Яндекс

    private fun searchYandexArtist(name: String): Pair<Long, String>? {
        val q = URLEncoder.encode(name, "UTF-8")
        val url = "https://api.music.yandex.net/search?text=$q&type=artist&page=0"
        val json = getJson(url, minGapMs = 300L) ?: return null
        val arr = json.optJSONObject("result")
            ?.optJSONObject("artists")
            ?.optJSONArray("results") ?: return null

        var first: Pair<Long, String>? = null
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val id = o.optLong("id", 0L)
            if (id <= 0L) continue
            val n = o.optString("name", "").trim()
            if (first == null) first = id to n
            if (n.equals(name, ignoreCase = true)) return id to n
        }
        return first
    }

    private fun fetchYandex(artist: Artist): List<Release> {
        val id = artist.yandexId ?: return emptyList()
        val out = ArrayList<Release>()
        var page = 0

        while (page < 2) {
            val url = "https://api.music.yandex.net/artists/$id/direct-albums?page=$page&page-size=100"
            val json = getJson(url, minGapMs = 300L) ?: break

            val resultObj = json.optJSONObject("result")
            val albums = resultObj?.optJSONArray("albums") ?: json.optJSONArray("result") ?: break
            if (albums.length() == 0) break

            for (i in 0 until albums.length()) {
                val o = albums.optJSONObject(i) ?: continue
                val title = o.optString("title", "").trim()
                if (title.isEmpty()) continue

                val date = normalizeDate(o.optString("releaseDate", ""))
                val tracks = o.optInt("trackCount", 0)
                val albumId = o.optLong("id", 0L)
                val link = if (albumId > 0L) "https://music.yandex.ru/album/$albumId" else null

                out.add(
                    Release(
                        key = contentKey(artist.name, title, date),
                        artist = artist.name,
                        title = title,
                        date = date,
                        type = typeFromTracks(tracks),
                        source = "yandex",
                        url = link,
                        coverUrl = yandexCover(o.optString("coverUri", "")),
                        links = link?.let { mapOf("yandex" to it) } ?: emptyMap()
                    )
                )
            }

            val total = resultObj?.optJSONObject("pager")?.optInt("total", 0) ?: 0
            page++
            if (total <= page * 100) break
        }
        return out
    }

    // ------------------------------------------------------------------ Deezer

    private fun searchDeezerArtist(name: String): Pair<Long, String>? {
        val q = URLEncoder.encode(name, "UTF-8")
        val url = "https://api.deezer.com/search/artist?q=$q&limit=10"
        val json = getJson(url, minGapMs = 400L) ?: return null
        val arr = json.optJSONArray("data") ?: return null

        var first: Pair<Long, String>? = null
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val id = o.optLong("id", 0L)
            if (id <= 0L) continue
            val n = o.optString("name", "").trim()
            if (first == null) first = id to n
            if (n.equals(name, ignoreCase = true)) return id to n
        }
        return first
    }

    private fun fetchDeezer(artist: Artist): List<Release> {
        val id = artist.deezerId ?: return emptyList()
        val out = ArrayList<Release>()
        var url: String? = "https://api.deezer.com/artist/$id/albums?limit=100"
        var pages = 0

        while (url != null && pages < 3) {
            val json = getJson(url, minGapMs = 400L) ?: break
            val data = json.optJSONArray("data") ?: break

            for (i in 0 until data.length()) {
                val o = data.optJSONObject(i) ?: continue
                val title = o.optString("title", "").trim()
                if (title.isEmpty()) continue

                val date = normalizeDate(o.optString("release_date", ""))
                val rawType = o.optString("record_type", "album").lowercase()
                val type = when (rawType) {
                    "single" -> "single"
                    "ep" -> "EP"
                    else -> "album"
                }
                val link = o.optString("link", "").ifEmpty { null }

                out.add(
                    Release(
                        key = contentKey(artist.name, title, date),
                        artist = artist.name,
                        title = title,
                        date = date,
                        type = type,
                        source = "deezer",
                        url = link,
                        coverUrl = o.optString("cover_big", "").ifEmpty { null },
                        links = link?.let { mapOf("deezer" to it) } ?: emptyMap()
                    )
                )
            }

            url = json.optString("next", "").ifEmpty { null }
            pages++
        }
        return out
    }

    // ------------------------------------------------------------- MusicBrainz

    private fun searchMusicBrainzArtist(name: String): Pair<String, String>? {
        val q = URLEncoder.encode(name, "UTF-8")
        val url = "https://musicbrainz.org/ws/2/artist?query=$q&fmt=json&limit=10"
        val json = getJson(url, minGapMs = 1100L) ?: return null
        val arr = json.optJSONArray("artists") ?: return null

        var best: Pair<String, String>? = null
        var bestScore = -1
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val id = o.optString("id", "")
            if (id.isEmpty()) continue
            val n = o.optString("name", "").trim()
            if (n.equals(name, ignoreCase = true)) return id to n
            val score = o.optInt("score", 0)
            if (score > bestScore) {
                bestScore = score
                best = id to n
            }
        }
        return best
    }

    private fun fetchMusicBrainz(artist: Artist): List<Release> {
        val mbid = artist.musicBrainzId ?: return emptyList()
        val out = ArrayList<Release>()
        var offset = 0

        while (offset < 200) {
            val url = "https://musicbrainz.org/ws/2/release-group" +
                "?artist=$mbid&fmt=json&limit=100&offset=$offset"
            val json = getJson(url, minGapMs = 1100L) ?: break
            val arr = json.optJSONArray("release-groups") ?: break
            if (arr.length() == 0) break

            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val title = o.optString("title", "").trim()
                if (title.isEmpty()) continue

                val id = o.optString("id", "")
                val date = normalizeDate(o.optString("first-release-date", ""))
                val primary = o.optString("primary-type", "Album").lowercase()
                val type = when (primary) {
                    "single" -> "single"
                    "ep" -> "EP"
                    else -> "album"
                }

                out.add(
                    Release(
                        key = contentKey(artist.name, title, date),
                        artist = artist.name,
                        title = title,
                        date = date,
                        type = type,
                        source = "musicbrainz",
                        url = if (id.isNotEmpty()) "https://musicbrainz.org/release-group/$id" else null,
                        coverUrl = if (id.isNotEmpty()) {
                            "https://coverartarchive.org/release-group/$id/front-500"
                        } else null,
                        links = if (id.isNotEmpty()) {
                            mapOf("musicbrainz" to "https://musicbrainz.org/release-group/$id")
                        } else emptyMap()
                    )
                )
            }

            val count = json.optInt("count", 0)
            offset += 100
            if (offset >= count) break
        }
        return out
    }

    // ------------------------------------------------------------------ общее

    /** 30-секундное превью из iTunes по ссылке на альбом. */
    suspend fun itunesPreview(albumUrl: String): String? = withContext(Dispatchers.IO) {
        val albumId = Regex("/(\\d+)(?:\\?|$)").find(albumUrl)
            ?.groupValues?.getOrNull(1) ?: return@withContext null
        val json = getJson(
            "https://itunes.apple.com/lookup?id=$albumId&entity=song&limit=1&country=US",
            minGapMs = 300L
        ) ?: return@withContext null
        val arr = json.optJSONArray("results") ?: return@withContext null
        for (i in 0 until arr.length()) {
            val preview = arr.optJSONObject(i)?.optString("previewUrl", "").orEmpty()
            if (preview.isNotBlank()) return@withContext preview
        }
        null
    }

    /** 30-секундное превью из Deezer по ссылке на альбом. */
    suspend fun deezerPreview(albumUrl: String): String? = withContext(Dispatchers.IO) {
        val albumId = Regex("/album/(\\d+)").find(albumUrl)
            ?.groupValues?.getOrNull(1) ?: return@withContext null
        val json = getJson("https://api.deezer.com/album/$albumId", minGapMs = 400L)
            ?: return@withContext null
        json.optJSONObject("tracks")
            ?.optJSONArray("data")
            ?.optJSONObject(0)
            ?.optString("preview", "")
            ?.ifBlank { null }
    }

    private fun typeFromTracks(tracks: Int): String = when {
        tracks in 1..3 -> "single"
        tracks in 4..6 -> "EP"
        else -> "album"
    }

    private fun itunesArtwork(raw: String): String? {
        if (raw.isBlank()) return null
        return raw
            .replace("100x100bb", "600x600bb")
            .replace("100x100", "600x600")
    }

    private fun yandexCover(raw: String): String? {
        if (raw.isBlank()) return null
        val full = if (raw.startsWith("http")) raw else "https://$raw"
        return full.replace("%%", "600x600")
    }

    private fun normalizeDate(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val d = raw.trim().substringBefore('T')
        return when {
            d.length >= 10 -> d.substring(0, 10)
            d.length == 7 -> "$d-01"
            d.length == 4 -> "$d-01-01"
            else -> null
        }
    }

    private fun contentKey(artist: String, title: String, date: String?): String =
        ReleaseIdentity.of(artist, title, date)

    /**
     * GET с общим ограничением частоты. При 403/429/503 делает паузу и повторяет.
     */
    @Synchronized
    private fun getJson(url: String, minGapMs: Long = MIN_GAP_MS): JSONObject? {
        repeat(3) { attempt ->
            val wait = minGapMs - (System.currentTimeMillis() - lastCall.get())
            if (wait > 0) Thread.sleep(wait)
            lastCall.set(System.currentTimeMillis())

            try {
                val request = Request.Builder()
                    .url(url)
                    .header("User-Agent", UA)
                    .header("Accept", "application/json")
                    .build()

                client.newCall(request).execute().use { response ->
                    when {
                        response.code == 403 || response.code == 429 || response.code == 503 -> {
                            Thread.sleep(5000L * (attempt + 1))
                            lastCall.set(System.currentTimeMillis())
                        }

                        !response.isSuccessful -> {
                            AppLog.w(TAG, "HTTP ${response.code}: $url")
                            return null
                        }

                        else -> {
                            val body = response.body?.string() ?: return null
                            return JSONObject(body)
                        }
                    }
                }
            } catch (e: Exception) {
                AppLog.w(TAG, "Ошибка запроса: ${e.message}")
                Thread.sleep(1000L * (attempt + 1))
                lastCall.set(System.currentTimeMillis())
            }
        }
        return null
    }
}
