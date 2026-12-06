package ru.releaseradar

/** Какие источники включены. */
data class SourceFlags(
    val itunes: Boolean = true,
    val yandex: Boolean = true,
    val deezer: Boolean = false,
    val musicBrainz: Boolean = false
) {
    val any: Boolean get() = itunes || yandex || deezer || musicBrainz
}

data class Artist(
    val name: String,
    val itunesId: Long? = null,
    val deezerId: Long? = null,
    val yandexId: Long? = null,
    val musicBrainzId: String? = null,
    val imageUrl: String? = null,
    val addedAt: Long = System.currentTimeMillis()
)

data class Release(
    val key: String,
    val artist: String,
    val title: String,
    val date: String?,      // yyyy-MM-dd
    val type: String,       // album / EP / single
    val source: String,     // itunes / yandex / deezer / musicbrainz
    val url: String?,
    val coverUrl: String? = null,
    /** Ссылки на этот же релиз в разных сервисах: источник → адрес. */
    val links: Map<String, String> = emptyMap(),
    /** 30-секундное превью (m4a/mp3), если сервис его отдаёт. */
    val previewUrl: String? = null,
    val firstSeen: Long = System.currentTimeMillis(),
    val notified: Boolean = false
)

/** Адрес, который откроется по нажатию на карточку. */
fun Release.bestUrl(preferred: String): String? {
    if (preferred != "auto") links[preferred]?.let { return it }
    links[source]?.let { return it }
    return links.values.firstOrNull() ?: url
}

/** В каком сервисе откроется карточка — чтобы показать плашку. */
fun Release.bestSource(preferred: String): String = when {
    preferred != "auto" && links.containsKey(preferred) -> preferred
    links.containsKey(source) -> source
    else -> links.keys.firstOrNull() ?: source
}

/**
 * Один и тот же релиз приходит с разных платформ с разными приписками:
 * «Song - Single», «Album (Deluxe Edition)», «Album [Remastered]».
 * Этот объект приводит названия к общему виду, чтобы склеивать такие дубли.
 */
object ReleaseIdentity {

    private val noiseSuffix = Regex(
        "\\s*[-–—:]\\s*(single|ep|album|deluxe( edition)?|special edition|" +
            "expanded edition|remaster(ed)?( edition)?|anniversary edition)\\s*$",
        RegexOption.IGNORE_CASE
    )

    private val noiseBrackets = Regex(
        "[\\[(][^\\])]*(deluxe|edition|remaster|remastered|expanded|bonus|" +
            "explicit|clean|anniversary|special|single|ep)[^\\])]*[\\])]",
        RegexOption.IGNORE_CASE
    )

    private val featBrackets = Regex(
        "\\([^)]*feat\\.[^)]*\\)",
        RegexOption.IGNORE_CASE
    )

    fun normalize(value: String): String {
        var text = value.lowercase().trim()
        text = text.replace(noiseSuffix, "")
        text = text.replace(noiseBrackets, " ")
        text = text.replace(featBrackets, " ")
        val cleaned = text.replace(Regex("[^\\p{L}\\p{N}]+"), "")
        if (cleaned.isNotEmpty()) return cleaned
        // Название состояло только из служебных слов — не теряем его.
        return value.lowercase().replace(Regex("[^\\p{L}\\p{N}]+"), "")
    }

    /** Ключ одного релиза: исполнитель + название + год. Источник не учитывается. */
    fun of(artist: String, title: String, date: String?): String {
        val year = date?.take(4).orEmpty()
        return normalize(artist) + "|" + normalize(title) + "|" + year
    }

    fun of(release: Release): String = of(release.artist, release.title, release.date)
}

/**
 * Склеивает дубли одного релиза, пришедшие с разных платформ.
 * Обложку, превью и ссылки берём с любой платформы, где они есть.
 */
fun dedupeReleases(list: List<Release>): List<Release> {
    val merged = LinkedHashMap<String, Release>()
    for (release in list) {
        val id = ReleaseIdentity.of(release)
        val old = merged[id]
        merged[id] = if (old == null) {
            release
        } else {
            old.copy(
                coverUrl = old.coverUrl ?: release.coverUrl,
                previewUrl = old.previewUrl ?: release.previewUrl,
                url = old.url ?: release.url,
                links = if (release.links.isEmpty()) old.links
                else old.links + release.links.filterKeys { it !in old.links },
                firstSeen = when {
                    old.firstSeen == 0L -> release.firstSeen
                    release.firstSeen == 0L -> old.firstSeen
                    else -> minOf(old.firstSeen, release.firstSeen)
                }
            )
        }
    }
    return merged.values.toList()
}
