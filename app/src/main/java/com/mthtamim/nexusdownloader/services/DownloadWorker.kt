package com.mthtamim.nexusdownloader.services

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.OneTimeWorkRequest
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.mthtamim.nexusdownloader.core.data.DownloadRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

/**
 * User-initiated data transfer worker (UIDT, API 34+).
 *
 * This is the MAIN background path for long downloads (Phase 1
 * decision): `dataSync` foreground services are capped at 6h/24h on
 * Android 15, while a UIDT job is the system's own mechanism for
 * user-started transfers and survives the app going to background.
 *
 * NOTE on the builder calls below: `setUserInitiated(true)` and
 * `setEstimatedNetworkBytes(..)` are the UIDT API as described in the
 * Phase 1 report (Task C §5) for WorkManager 2.12.0. CI must confirm
 * they exist on `OneTimeWorkRequest.Builder` in 2.12.0; if the API
 * moved, this is the one place to fix.
 */
@HiltWorker
class DownloadWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val repository: DownloadRepository,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val taskId = inputData.getString(KEY_TASK_ID) ?: return Result.failure()
        return if (repository.runTaskInWorker(taskId)) {
            Result.success()
        } else {
            // Retry policy (backoff, max attempts) is Phase 4 (Rust core).
            // For the prototype a failed worker run is a plain failure.
            Result.failure()
        }
    }

    companion object {
        const val KEY_TASK_ID = "task_id"

        fun buildRequest(taskId: String, estimatedBytes: Long): OneTimeWorkRequest =
            OneTimeWorkRequestBuilder<DownloadWorker>()
                .setInputData(workDataOf(KEY_TASK_ID to taskId))
                .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                .setUserInitiated(true)
                .setEstimatedNetworkBytes(estimatedBytes)
                .build()
    }
}
