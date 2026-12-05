package ru.releaseradar

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        // Новый день — новый запас попыток и, при необходимости, новое уведомление.
        Settings(context).retryCount = 0
        Scheduler.enqueueCheck(context)
        Scheduler.scheduleNext(context)
    }
}
