package org.opensourcepos.android.data.sync

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import org.opensourcepos.android.OsposApplication
import java.util.concurrent.TimeUnit

class OsposSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? OsposApplication ?: return Result.failure()
        val summary = app.container.syncRepository.syncNow(defaultLocationId = 1L)
        return if (summary.errorMessage != null && summary.pushedCount == 0 && summary.pulledItems == 0) {
            Result.retry()
        } else {
            Result.success()
        }
    }
}

object SyncScheduler {
    private const val PERIODIC_WORK_NAME = "ospos_periodic_sync"
    private const val IMMEDIATE_WORK_NAME = "ospos_immediate_sync"

    private fun networkConstraints(): Constraints = Constraints.Builder()
        .setRequiredNetworkType(NetworkType.CONNECTED)
        .build()

    fun schedulePeriodicSync(context: Context, intervalMinutes: Long = 30L) {
        val request = PeriodicWorkRequestBuilder<OsposSyncWorker>(
            intervalMinutes.coerceAtLeast(15L),
            TimeUnit.MINUTES
        )
            .setConstraints(networkConstraints())
            .build()

        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            PERIODIC_WORK_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            request
        )
    }

    fun cancelPeriodicSync(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(PERIODIC_WORK_NAME)
    }

    fun triggerImmediateSync(context: Context) {
        val request = OneTimeWorkRequestBuilder<OsposSyncWorker>()
            .setConstraints(networkConstraints())
            .build()

        WorkManager.getInstance(context).enqueueUniqueWork(
            IMMEDIATE_WORK_NAME,
            ExistingWorkPolicy.REPLACE,
            request
        )
    }
}
