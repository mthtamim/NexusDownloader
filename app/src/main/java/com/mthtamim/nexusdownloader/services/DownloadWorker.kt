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
 * Background worker for long downloads (expedited WorkManager request).
 *
 * CORRECTION (CI run #11, 2026-11-29): Phase 1's "UIDT via WorkManager"
 * was wrong. `setUserInitiated()` / `setEstimatedNetworkBytes()` are
 * `JobInfo.Builder` methods (platform JobScheduler, API 34+) — the
 * official docs state "There is currently no Jetpack library that
 * supports UIDT jobs", and WorkManager 2.12.0's Builder bytecode has
 * neither method. A real UIDT job needs a JobScheduler JobService
 * (Phase 4+); for the prototype this expedited request is the path,
 * with the `dataSync` foreground service as the small-job path.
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

        fun buildRequest(taskId: String): OneTimeWorkRequest =
            OneTimeWorkRequestBuilder<DownloadWorker>()
                .setInputData(workDataOf(KEY_TASK_ID to taskId))
                .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                .build()
    }
}
