package ru.releaseradar

import android.content.Context

class Settings(context: Context) {

    private val p = context.getSharedPreferences("release_radar", Context.MODE_PRIVATE)

    // Источники
    var useItunes: Boolean
        get() = p.getBoolean("use_itunes", true)
        set(v) = p.edit().putBoolean("use_itunes", v).apply()

    var useYandex: Boolean
        get() = p.getBoolean("use_yandex", true)
        set(v) = p.edit().putBoolean("use_yandex", v).apply()

    var useDeezer: Boolean
        get() = p.getBoolean("use_deezer", false)
        set(v) = p.edit().putBoolean("use_deezer", v).apply()

    var useMusicBrainz: Boolean
        get() = p.getBoolean("use_musicbrainz", false)
        set(v) = p.edit().putBoolean("use_musicbrainz", v).apply()

    fun sources(): SourceFlags =
        SourceFlags(useItunes, useYandex, useDeezer, useMusicBrainz)

    fun ensureSourceEnabled() {
        if (!sources().any) useYandex = true
    }

    /** В каком сервисе открывать карточку релиза: auto / yandex / itunes / deezer. */
    var preferredSource: String
        get() = p.getString("preferred_source", "auto") ?: "auto"
        set(v) = p.edit().putString("preferred_source", v).apply()

    // Окно новинок
    var windowDays: Int
        get() = p.getInt("window_days", 45)
        set(v) = p.edit().putInt("window_days", v).apply()

    // Фиксированное время ежедневной проверки
    var checkHour: Int
        get() = p.getInt("check_hour", 10)
        set(v) = p.edit().putInt("check_hour", v.coerceIn(0, 23)).apply()

    var checkMinute: Int
        get() = p.getInt("check_minute", 0)
        set(v) = p.edit().putInt("check_minute", v.coerceIn(0, 59)).apply()

    var lastCheck: Long
        get() = p.getLong("last_check", 0L)
        set(v) = p.edit().putLong("last_check", v).apply()

    /** Сколько раз подряд проверка переносилась из-за отсутствия сети. */
    var retryCount: Int
        get() = p.getInt("network_retry_count", 0)
        set(v) = p.edit().putInt("network_retry_count", v).apply()

    /** Один раз дозаполняем фото артистам, добавленным в старых версиях. */
    var imageBackfillDone: Boolean
        get() = p.getBoolean("image_backfill_done", false)
        set(v) = p.edit().putBoolean("image_backfill_done", v).apply()

    // Оформление
    var themeMode: String
        get() = p.getString("theme_mode", "system") ?: "system"
        set(v) = p.edit().putString("theme_mode", v).apply()

    var dynamicColor: Boolean
        get() = p.getBoolean("dynamic_color", false)
        set(v) = p.edit().putBoolean("dynamic_color", v).apply()

    /**
     * Язык интерфейса: пусто — ещё не выбран (покажем выбор при запуске),
     * иначе system / ru / en.
     */
    var language: String
        get() = p.getString("language", "") ?: ""
        set(v) = p.edit().putString("language", v).apply()

    // Анонимный счётчик установок
    var statsEnabled: Boolean
        get() = p.getBoolean("stats_enabled", true)
        set(v) = p.edit().putBoolean("stats_enabled", v).apply()

    var statsCounted: Boolean
        get() = p.getBoolean("stats_counted", false)
        set(v) = p.edit().putBoolean("stats_counted", v).apply()

    var usersCount: Int
        get() = p.getInt("users_count", 0)
        set(v) = p.edit().putInt("users_count", v).apply()

    var usersCountAt: Long
        get() = p.getLong("users_count_at", 0L)
        set(v) = p.edit().putLong("users_count_at", v).apply()

    // Telegram (работает без сервера: приложение само зовёт Bot API)
    var telegramEnabled: Boolean
        get() = p.getBoolean("telegram_enabled", false)
        set(v) = p.edit().putBoolean("telegram_enabled", v).apply()

    var telegramToken: String
        get() = p.getString("telegram_token", "") ?: ""
        set(v) = p.edit().putString("telegram_token", v.trim()).apply()

    var telegramChatId: String
        get() = p.getString("telegram_chat", "") ?: ""
        set(v) = p.edit().putString("telegram_chat", v.trim()).apply()

    // Обновления
    var updateCheckedAt: Long
        get() = p.getLong("update_checked_at", 0L)
        set(v) = p.edit().putLong("update_checked_at", v).apply()

    /** Версия, для которой уже показали окно «Что изменилось». */
    var lastSeenVersion: Int
        get() = p.getInt("last_seen_version", 0)
        set(v) = p.edit().putInt("last_seen_version", v).apply()
}
