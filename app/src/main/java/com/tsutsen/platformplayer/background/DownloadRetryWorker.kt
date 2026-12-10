package com.tsutsen.platformplayer.background

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.tsutsen.platformplayer.logging.Logger
import com.tsutsen.platformplayer.states.StateDownloads
import java.util.concurrent.TimeUnit

/**
 * Wakes the download queue when a failed download's backoff has elapsed.
 * The service itself stops after a run; without this worker a retry would
 * only happen on the next app launch or the 12-hour background tick.
 */
class DownloadRetryWorker(
    appContext: Context,
    workerParams: WorkerParameters,
) : CoroutineWorker(appContext, workerParams) {
    override suspend fun doWork(): Result =
        try {
            Logger.i(TAG, "Retrying the download queue")
            StateDownloads.instance.checkForDownloadsTodos()
            Result.success()
        } catch (t: Throwable) {
            Logger.w(TAG, "Download retry failed to start the service: ${t.message}")
            Result.retry()
        }

    companion object {
        private const val TAG = "DownloadRetryWorker"
        private const val WORK_NAME = "downloadRetry"

        /** Replaces any pending retry with [delayMs] from now. */
        fun schedule(context: Context, delayMs: Long) {
            val request =
                OneTimeWorkRequestBuilder<DownloadRetryWorker>()
                    .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
                    .setConstraints(
                        Constraints.Builder()
                            .setRequiredNetworkType(NetworkType.CONNECTED)
                            .build(),
                    )
                    .build()
            WorkManager.getInstance(context)
                .enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.REPLACE, request)
        }
    }
}
