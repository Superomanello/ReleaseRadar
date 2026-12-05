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
    val firstSeen: Long = System.currentTimeMillis(),
    val notified: Boolean = false
)
