package ru.releaseradar

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.LocalDate

/**
 * Одна проверка всех артистов:
 * 1. дополняет ID источников,
 * 2. загружает релизы,
 * 3. сравнивает с уже виденными,
 * 4. сохраняет новинки, шлёт уведомление и дайджест в Telegram.
 */
object ReleaseChecker {

    data class Result(
        val checked: Int,
        val fresh: Int,
        val failed: Int,
        val failedNames: List<String> = emptyList()
    )

    private val mutex = Mutex()

    suspend fun check(
        context: Context,
        onProgress: ((String) -> Unit)? = null
    ): Result = mutex.withLock {
        withContext(Dispatchers.IO) {
            val prefs = Settings(context)
            prefs.ensureSourceEnabled()
            val sources = prefs.sources()

            val artists = Store.loadArtists(context)
            if (artists.isEmpty() || !sources.any) return@withContext Result(0, 0, 0)

            AppLog.i("ReleaseChecker", "Начало проверки: артистов ${artists.size}")

            // Дополняем ID, если пользователь включил новый источник.
            val updatedArtists = ArrayList<Artist>(artists.size)
            var artistsChanged = false
            artists.forEach { artist ->
                val updated = runCatching {
                    ReleaseApi.ensureIds(artist, sources)
                }.getOrDefault(artist)
                if (updated != artist) artistsChanged = true
                updatedArtists.add(updated)
            }
            if (artistsChanged) Store.saveArtists(context, updatedArtists)

            val existing = Store.loadReleases(context)
            val seen = existing.map { ReleaseIdentity.of(it) }.toHashSet()

            val today = LocalDate.now()
            // Показываем новинки за последние сутки, а не за неделю.
            val cutoff = today.minusDays(1).toString()
            val horizon = today.plusDays(30).toString()

            val failedNames = LinkedHashSet<String>()
            val fresh = ArrayList<Release>()

            updatedArtists.forEachIndexed { index, artist ->
                onProgress?.let { callback ->
                    withContext(Dispatchers.Main) {
                        callback("${index + 1}/${updatedArtists.size}: ${artist.name}")
                    }
                }

                var failed = false
                val found = try {
                    ReleaseApi.fetchReleases(artist, sources)
                } catch (error: Exception) {
                    AppLog.w("ReleaseChecker", "Ошибка для ${artist.name}: ${error.message}")
                    failed = true
                    emptyList()
                }

                // Пустой ответ — не ошибка, если хотя бы у одного включённого
                // источника есть ID артиста. Иначе проверять нечего.
                if (!hasUsableSource(artist, sources)) failed = true
                if (failed) failedNames.add(artist.name)

                found.forEach { release ->
                    val date = release.date ?: return@forEach
                    if (date >= cutoff && date <= horizon &&
                        ReleaseIdentity.of(release) !in seen
                    ) {
                        fresh.add(release)
                        seen.add(ReleaseIdentity.of(release))
                    }
                }
            }

            // Если пользователь удалил всех артистов прямо во время проверки,
            // не воскрешаем список и не сохраняем «новинки».
            AppLog.i(
                "ReleaseChecker",
                "Итог: новых ${fresh.size}, ошибок ${failedNames.size} из ${updatedArtists.size}"
            )

            if (Store.loadArtists(context).isEmpty()) {
                prefs.lastCheck = System.currentTimeMillis()
                return@withContext Result(0, 0, 0)
            }

            if (fresh.isNotEmpty()) {
                val stored = dedupeReleases(fresh.map { it.copy(notified = true) } + existing)
                Store.saveReleases(context, stored)

                Notifier.notifyReleases(context, fresh)

                if (prefs.telegramEnabled &&
                    prefs.telegramToken.isNotBlank() &&
                    prefs.telegramChatId.isNotBlank()
                ) {
                    val digest = Telegram.buildDigest(context, fresh)
                    val sent = Telegram.sendMessage(
                        prefs.telegramToken,
                        prefs.telegramChatId,
                        digest
                    )
                    if (!sent) AppLog.w("ReleaseChecker", "Не удалось отправить дайджест в Telegram")
                }
            }

            if (failedNames.isNotEmpty()) {
                Notifier.notifyCheckFailed(
                    context = context,
                    failedNames = failedNames.toList(),
                    total = updatedArtists.size,
                    generic = failedNames.size == updatedArtists.size
                )
            }

            prefs.lastCheck = System.currentTimeMillis()
            ReleaseWidgetProvider.updateAll(context)

            Result(
                checked = updatedArtists.size,
                fresh = fresh.size,
                failed = failedNames.size,
                failedNames = failedNames.toList()
            )
        }
    }

    /** Есть ли у артиста ID хотя бы у одного включённого источника. */
    private fun hasUsableSource(artist: Artist, sources: SourceFlags): Boolean =
        (sources.itunes && artist.itunesId != null) ||
            (sources.yandex && artist.yandexId != null) ||
            (sources.deezer && artist.deezerId != null) ||
            (sources.musicBrainz && artist.musicBrainzId != null)
}
