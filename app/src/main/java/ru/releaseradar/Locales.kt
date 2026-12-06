package ru.releaseradar

import android.content.Context
import android.content.res.Configuration
import java.util.Locale

/**
 * Язык интерфейса.
 *
 * Android не умеет спрашивать язык при установке APK, поэтому спрашиваем его
 * при первом запуске и запоминаем. Пустая строка — язык ещё не выбран,
 * "system" — как в системе.
 */
object Locales {

    const val SYSTEM = "system"
    const val RU = "ru"
    const val EN = "en"

    fun isChosen(context: Context): Boolean = Settings(context).language.isNotEmpty()

    /** Контекст с выбранной локалью. Для "system" возвращает исходный. */
    fun wrap(base: Context): Context {
        val code = Settings(base).language
        if (code.isEmpty() || code == SYSTEM) return base

        val locale = Locale(code)
        Locale.setDefault(locale)

        val config = Configuration(base.resources.configuration)
        config.setLocale(locale)
        config.setLayoutDirection(locale)
        return base.createConfigurationContext(config)
    }
}
