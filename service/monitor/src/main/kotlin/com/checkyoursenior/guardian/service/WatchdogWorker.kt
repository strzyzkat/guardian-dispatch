package com.checkyoursenior.guardian.service

import android.content.Context
import androidx.work.Worker
import androidx.work.WorkerParameters

class WatchdogWorker(context: Context, parameters: WorkerParameters) : Worker(context, parameters) {
    override fun doWork(): Result {
        applicationContext.requireWatchdog().check(WatchdogTrigger.PERIODIC_WORK)
        return Result.success()
    }
}
