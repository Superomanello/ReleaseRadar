package ru.releaseradar

import android.app.Application
import kotlin.concurrent.thread

class RadarApp : Application() {

    override fun onCreate() {
        super.onCreate()
        AppLog.init(this)
        AppLog.i("App", "Старт приложения, версия ${BuildConfig.VERSION_NAME}")
        Notifier.ensureChannels(this)

        // Один раз за установку — отметка в анонимном счётчике пользователей.
        thread(name = "stats-install") {
            runCatching { Stats.registerInstall(this) }
        }
    }
}
