package com.github.mikan.workout.recorder.sheet

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.github.mikan.workout.recorder.WorkoutRecorder

internal class SyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = WorkoutRecorder.get(applicationContext).reconcileWithGoogle().toWorkerResult()
}

/** failure は連なる作業を取り消すので返さない */
internal fun SyncOutcome.toWorkerResult(): ListenableWorkerResult = when (this) {
    SyncOutcome.Unavailable -> ListenableWorkerResult.retry()
    SyncOutcome.Converged, SyncOutcome.NeedsLogin, SyncOutcome.Failed -> ListenableWorkerResult.success()
}

private typealias ListenableWorkerResult = androidx.work.ListenableWorker.Result
