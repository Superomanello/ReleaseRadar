package ru.releaseradar

import android.content.Context

/**
 * История изменений приложения.
 *
 * Каждый пункт хранится сразу на двух языках: переводить строки через
 * ресурсы пришлось бы для каждой версии, а так новый выпуск — это одна
 * запись в списке. Порядок записей: от новой версии к старой.
 */
object Changelog {

    data class Entry(
        val version: String,
        /** versionCode, если известен. По нему определяется, что показать после обновления. */
        val code: Int = 0,
        val ru: List<String>,
        val en: List<String>
    )

    val entries: List<Entry> = listOf(
        Entry(
            version = "1.5.2",
            code = 17,
            ru = listOf(
                "На главном экране под временем последней проверки появилось время и дата следующей.",
                "Время учитывает настройку: если поменять час проверки, строка пересчитается."
            ),
            en = listOf(
                "The main screen now shows the date and time of the next check under the last check.",
                "The time follows Settings: change the check hour and the line updates."
            )
        ),
        Entry(
            version = "1.5.1",
            code = 16,
            ru = listOf(
                "Окно «Что изменилось»: после установки обновления приложение показывает, что поменялось.",
                "Полная история версий — в настройках, раздел «Обновления».",
                "Окно работает на выбранном языке: русском или английском."
            ),
            en = listOf(
                "New \"What's new\" window: after an update the app shows what changed.",
                "Full version history in Settings, under Updates.",
                "The window follows the chosen interface language: Russian or English."
            )
        ),
        Entry(
            version = "1.5.0",
            code = 15,
            ru = listOf(
                "Выбор языка при первом запуске: русский, английский или как в системе.",
                "Язык можно сменить в любой момент в настройках.",
                "Уведомления, виджет и дайджест в Telegram используют выбранный язык.",
                "Код передан в общественное достояние (Unlicense)."
            ),
            en = listOf(
                "Language picker on first launch: Russian, English or system.",
                "The language can be changed at any time in Settings.",
                "Notifications, the widget and the Telegram digest follow the chosen language.",
                "The code is released into the public domain (Unlicense)."
            )
        ),
        Entry(
            version = "1.4.0",
            code = 14,
            ru = listOf(
                "Приложение переименовано в SoundFound — на экране, в виджете и на сайте.",
                "Новый сайт и репозиторий на GitHub.",
                "Версии 1.1.8–1.3.0 заменены одним обновлением."
            ),
            en = listOf(
                "The app is renamed to SoundFound — in the UI, the widget and the website.",
                "New website and GitHub repository.",
                "Versions 1.1.8–1.3.0 are replaced by a single update."
            )
        ),
        Entry(
            version = "1.3.0",
            ru = listOf(
                "Поиск по релизам и фильтры по типу.",
                "Выбор сервиса, в котором открывать релиз.",
                "30-секундное превью треков.",
                "Счётчик новых релизов на иконке приложения."
            ),
            en = listOf(
                "Search across releases and filters by type.",
                "Choose which service opens a release.",
                "30-second track previews.",
                "New-release counter on the app icon."
            )
        ),
        Entry(
            version = "1.2.0",
            ru = listOf(
                "Анонимный счётчик пользователей внутри приложения.",
                "Ссылки на сайт и GitHub в настройках.",
                "Системная кнопка «назад» в настройках возвращает на главный экран."
            ),
            en = listOf(
                "Anonymous in-app user counter.",
                "Website and GitHub links in Settings.",
                "The system Back button in Settings returns to the main screen."
            )
        ),
        Entry(
            version = "1.1.8",
            ru = listOf(
                "Счётчик новинок за сутки совпадает с лентой."
            ),
            en = listOf(
                "The \"new in 24 hours\" counter matches the feed."
            )
        ),
        Entry(
            version = "1.1.7",
            ru = listOf(
                "Лента релизов за последние 24 часа.",
                "Вкладка «Ожидают выхода» для будущих релизов.",
                "Склейка дублей между сервисами.",
                "Новая тёмная тема."
            ),
            en = listOf(
                "Release feed for the last 24 hours.",
                "\"Upcoming\" tab for future releases.",
                "Duplicates are merged across services.",
                "New dark theme."
            )
        ),
        Entry(
            version = "1.1.6",
            ru = listOf(
                "Исправлен вылет при прокрутке списка артистов.",
                "Журнал событий можно сохранить в TXT."
            ),
            en = listOf(
                "Fixed a crash when scrolling the artist list.",
                "The event log can be exported as TXT."
            )
        ),
        Entry(
            version = "1.1.5",
            ru = listOf(
                "Журнал событий: просмотр, экспорт и очистка."
            ),
            en = listOf(
                "Event log: view, export and clear."
            )
        ),
        Entry(
            version = "1.1.4",
            ru = listOf(
                "Удаление всех артистов с возможностью очистить историю релизов."
            ),
            en = listOf(
                "Remove all artists, optionally clearing the release history."
            )
        ),
        Entry(
            version = "1.1.3",
            ru = listOf(
                "Встроенное обновление: баннер, кнопка в настройках и запрос разрешения на установку."
            ),
            en = listOf(
                "Built-in updates: banner, Settings button and install permission prompt."
            )
        ),
        Entry(
            version = "1.1.2",
            ru = listOf(
                "Проверка переносится на час, если нет сети.",
                "Фотографии артистов."
            ),
            en = listOf(
                "The check is postponed for an hour without a network.",
                "Artist photos."
            )
        ),
        Entry(
            version = "1.1.1",
            ru = listOf(
                "Пустой каталог больше не считается ошибкой проверки."
            ),
            en = listOf(
                "An empty catalogue is no longer reported as a check failure."
            )
        ),
        Entry(
            version = "1.1.0",
            ru = listOf(
                "Источники: Яндекс Музыка, Deezer и MusicBrainz.",
                "Время ежедневной проверки, обложки, виджет и дайджест в Telegram.",
                "Резервные копии, темы, русский и английский язык, автообновление."
            ),
            en = listOf(
                "Sources: Yandex Music, Deezer and MusicBrainz.",
                "Daily check time, artwork, widget and Telegram digest.",
                "Backups, themes, Russian and English, built-in updates."
            )
        )
    )

    fun latest(): Entry = entries.first()

    /** Записи новее, чем уже показанная версия. */
    fun newerThan(code: Int): List<Entry> = entries.filter { it.code > code }

    /** Язык пунктов: выбранный в настройках или системный. */
    fun language(context: Context): String {
        return when (Settings(context).language) {
            Locales.RU -> "ru"
            Locales.EN -> "en"
            else -> context.resources.configuration.locales[0].language
        }
    }

    fun items(entry: Entry, language: String): List<String> =
        if (language.startsWith("en")) entry.en else entry.ru
}
