package ru.releaseradar

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.concurrent.TimeUnit

object Scheduler {

    private const val TAG = "Scheduler"

    private const val PERIODIC_NAME = "daily_safety_check"
    private const val IMMEDIATE_NAME = "check_now"
    private const val RETRY_NAME = "network_retry"
    private const val ALARM_REQUEST = 2001

    /** Сколько раз подряд переносить проверку, если сети нет (примерно сутки). */
    private const val MAX_NETWORK_RETRIES = 23
    private const val RETRY_DELAY_MINUTES = 60L

    /** Ставит будильник на ближайшее заданное время и страховочную периодическую задачу. */
    fun scheduleNext(context: Context) {
        val prefs = Settings(context)
        val next = nextPlanned(prefs)
        val triggerAt = next.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val alarmManager = context.getSystemService(AlarmManager::class.java)
        val pending = PendingIntent.getBroadcast(
            context,
            ALARM_REQUEST,
            Intent(context, AlarmReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        if (Build.VERSION.SDK_INT >= 31 && alarmManager.canScheduleExactAlarms()) {
            try {
                alarmManager.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAt,
                    pending
                )
            } catch (_: SecurityException) {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
            }
        } else {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
        }

        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val periodic = PeriodicWorkRequestBuilder<CheckWorker>(1, TimeUnit.DAYS)
            .setConstraints(constraints)
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            PERIODIC_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            periodic
        )
    }

    /**
     * Ближайшее плановое время проверки — то же, что ставит будильник.
     * Нужно главному экрану, чтобы показать дату и время следующей проверки.
     */
    fun nextPlannedCheck(context: Context): Long =
        nextPlanned(Settings(context))
            .atZone(ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()

    private fun nextPlanned(prefs: Settings): LocalDateTime {
        val now = LocalDateTime.now()
        var next = now
            .withHour(prefs.checkHour)
            .withMinute(prefs.checkMinute)
            .withSecond(0)
            .withNano(0)
        if (!next.isAfter(now)) next = next.plusDays(1)
        return next
    }

    /**
     * Разовая проверка (будильник, кнопка, виджет).
     * Сеть намеренно не требуется жёстко: если её нет, Worker сам перенесёт
     * проверку на час вперёд и попробует снова.
     */
    fun enqueueCheck(context: Context) {
        val request = OneTimeWorkRequestBuilder<CheckWorker>().build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            IMMEDIATE_NAME,
            ExistingWorkPolicy.KEEP,
            request
        )
    }

    /**
     * Перенос проверки на час вперёд (нет сети или источники не ответили).
     * Не более MAX_NETWORK_RETRIES раз подряд — потом ждём следующую плановую.
     */
    fun scheduleNetworkRetry(context: Context) {
        val prefs = Settings(context)
        if (prefs.retryCount >= MAX_NETWORK_RETRIES) {
            AppLog.i(TAG, "Лимит переносов исчерпан, жду следующую плановую проверку")
            prefs.retryCount = 0
            return
        }
        prefs.retryCount += 1

        val request = OneTimeWorkRequestBuilder<CheckWorker>()
            .setInitialDelay(RETRY_DELAY_MINUTES, TimeUnit.MINUTES)
            .addTag(RETRY_NAME)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            RETRY_NAME,
            ExistingWorkPolicy.REPLACE,
            request
        )
        AppLog.i(TAG, "Проверка перенесена на час (попытка ${prefs.retryCount})")
    }

    /** Отменяет запланированный перенос, если проверка уже прошла вручную. */
    fun cancelNetworkRetry(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(RETRY_NAME)
    }
}
