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
        return try {
            val result = ReleaseChecker.check(applicationContext)
            Log.i(
                "CheckWorker",
                "Проверено: ${result.checked}, новых: ${result.fresh}, ошибок: ${result.failed}"
            )
            Scheduler.scheduleNext(applicationContext)
            ReleaseWidgetProvider.updateAll(applicationContext)
            Result.success()
        } catch (e: Exception) {
            Log.e("CheckWorker", "Ошибка фоновой проверки", e)
            Scheduler.scheduleNext(applicationContext)
            if (runAttemptCount < 3) {
                Result.retry()
            } else {
                Notifier.notifyCheckFailed(
                    applicationContext,
                    failedNames = emptyList(),
                    total = 0,
                    generic = true
                )
                Result.failure()
            }
        }
    }
}
