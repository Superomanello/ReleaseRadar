package ru.releaseradar

import android.media.AudioAttributes
import android.media.MediaPlayer

/**
 * Проигрывание 30-секундных превью.
 *
 * Звук берётся у самих сервисов: iTunes отдаёт m4a по ссылке на альбом,
 * Deezer — mp3 по ссылке на альбом. Ничего не скачиваем на диск.
 */
object PreviewPlayer {

    private var player: MediaPlayer? = null

    fun stop() {
        val current = player ?: return
        player = null
        runCatching { current.stop() }
        runCatching { current.release() }
    }

    /**
     * Запускает превью и вызывает [onFinished], когда оно закончилось
     * или оборвалось из-за ошибки.
     */
    fun play(url: String, onFinished: () -> Unit) {
        stop()
        val mp = MediaPlayer()
        player = mp
        runCatching {
            mp.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            mp.setDataSource(url)
            mp.setOnPreparedListener { it.start() }
            mp.setOnCompletionListener {
                onFinished()
                stop()
            }
            mp.setOnErrorListener { _, _, _ ->
                onFinished()
                stop()
                true
            }
            mp.prepareAsync()
        }.onFailure {
            onFinished()
            stop()
        }
    }
}

/** Ищет превью у того сервиса, где оно вообще бывает. */
object Previews {

    suspend fun resolve(release: Release): String? {
        release.previewUrl?.let { return it }
        release.links["itunes"]?.let { link ->
            ReleaseApi.itunesPreview(link)?.let { return it }
        }
        release.links["deezer"]?.let { link ->
            ReleaseApi.deezerPreview(link)?.let { return it }
        }
        return null
    }
}
