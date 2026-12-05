package ru.releaseradar

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters

class CheckWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val prefs = Settings(applicationContext)

        return try {
            // Сети нет — не ждём её внутри задачи, а переносим проверку на час.
            if (!Network.isOnline(applicationContext)) {
                Log.i(TAG, "Нет сети — переношу проверку на час")
                if (prefs.retryCount == 0) {
                    Notifier.notifyCheckPostponed(applicationContext)
                }
                Scheduler.scheduleNetworkRetry(applicationContext)
                Scheduler.scheduleNext(applicationContext)
                return Result.success()
            }

            val result = ReleaseChecker.check(applicationContext)
            Log.i(
                TAG,
                "Проверено: ${result.checked}, новых: ${result.fresh}, ошибок: ${result.failed}"
            )

            // Ни один источник не ответил — скорее всего, интернет «заблокирован».
            // Уведомление об ошибке уже показал ReleaseChecker, поэтому здесь молча
            // переносим проверку на час.
            if (result.checked > 0 && result.failed == result.checked) {
                Scheduler.scheduleNetworkRetry(applicationContext)
            } else {
                prefs.retryCount = 0
            }

            Scheduler.scheduleNext(applicationContext)
            ReleaseWidgetProvider.updateAll(applicationContext)
            Result.success()
        } catch (e: Exception) {
            Log.e(TAG, "Ошибка фоновой проверки", e)
            if (prefs.retryCount == 0) {
                Notifier.notifyCheckFailed(
                    applicationContext,
                    failedNames = emptyList(),
                    total = 0,
                    generic = true
                )
            }
            Scheduler.scheduleNetworkRetry(applicationContext)
            Scheduler.scheduleNext(applicationContext)
            Result.success()
        }
    }

    private companion object {
        const val TAG = "CheckWorker"
    }
}
