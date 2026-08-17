package com.checkyoursenior.guardian.service

import android.content.Context
import android.util.Log
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.checkyoursenior.guardian.common.DiagnosedComponent
import java.util.concurrent.TimeUnit

class RetentionWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        applicationContext.requireDataRetention().sweep()
        return Result.success()
    }
}

interface RetentionSchedule {
    fun enqueueDailySweep()

    object None : RetentionSchedule {
        override fun enqueueDailySweep() = Unit
    }
}

class AndroidRetentionSchedule(context: Context) : RetentionSchedule, DiagnosedComponent {
    private val appContext = context.applicationContext

    override fun enqueueDailySweep() {
        try {
            WorkManager.getInstance(appContext).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<RetentionWorker>(PERIOD_HOURS, TimeUnit.HOURS)
                    .setConstraints(Constraints.Builder().setRequiresBatteryNotLow(true).build())
                    .build(),
            )
        } catch (e: IllegalStateException) {
            lastFailure = e
            Log.w(TAG, "the daily retention sweep could not be scheduled", e)
        }
    }

    @Volatile
    var lastFailure: IllegalStateException? = null
        private set

    override val diagnosticName: String = "the daily clean-up"

    override val diagnosticFailure: String?
        get() = lastFailure?.toString()

    companion object {
        const val WORK_NAME = "guardian-retention"
        const val PERIOD_HOURS = 24L
        private const val TAG = "GuardianRetention"
    }
}

internal fun Context.requireDataRetention(): DataRetention =
    (applicationContext as? DataRetentionOwner)?.dataRetention
        ?: error(
            "The Application must implement DataRetentionOwner. Without it retention is " +
                "dead code, and the failure would only ever show up as data that was never deleted.",
        )
