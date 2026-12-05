package ru.releaseradar

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Scheduler.enqueueCheck(context)
        Scheduler.scheduleNext(context)
    }
}
