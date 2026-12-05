package ru.releaseradar

import android.app.Application

class RadarApp : Application() {

    override fun onCreate() {
        super.onCreate()
        AppLog.init(this)
        AppLog.i("App", "Старт приложения, версия ${BuildConfig.VERSION_NAME}")
        Notifier.ensureChannels(this)
    }
}
