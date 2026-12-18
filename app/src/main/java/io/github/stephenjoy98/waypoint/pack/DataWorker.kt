package io.github.stephenjoy98.waypoint.pack

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import io.github.stephenjoy98.waypoint.data.Prefs
import java.util.concurrent.TimeUnit

/**
 * Looks for newer collectibles ([PackData.refresh]) once a day, and when the app opens if it hasn't looked for half
 * a day. A failed download is tried again later; until then the app keeps the collectibles it has.
 */
class DataWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = try {
        PackData.refresh(applicationContext)
        Prefs.dataCheckedAt = System.currentTimeMillis()
        Result.success()
    } catch (e: Exception) {
        android.util.Log.w("DataWorker", "Couldn't get newer collectibles: ${e.message ?: e.javaClass.simpleName}")
        if (runAttemptCount < 3) Result.retry() else Result.failure()
    }

    companion object {
        private val constraints = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
        private const val CHECK_ON_OPEN_AFTER_MS = 12 * 60 * 60 * 1000L

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<DataWorker>(1, TimeUnit.DAYS).setConstraints(constraints)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.MINUTES).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork("data-check", ExistingPeriodicWorkPolicy.KEEP, request)
        }

        /** As the app comes to the front: looks now if the last look was over half a day ago. */
        fun runIfDue(context: Context) {
            if (System.currentTimeMillis() - Prefs.dataCheckedAt < CHECK_ON_OPEN_AFTER_MS) return
            val request = OneTimeWorkRequestBuilder<DataWorker>().setConstraints(constraints).build()
            WorkManager.getInstance(context).enqueueUniqueWork("data-check-now", ExistingWorkPolicy.KEEP, request)
        }
    }
}
