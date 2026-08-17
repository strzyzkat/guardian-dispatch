package com.checkyoursenior.guardian.service

import android.content.Context
import android.os.Handler
import com.checkyoursenior.contract.SensorSource
import com.checkyoursenior.contract.TimeSource
import com.checkyoursenior.guardian.sensing.AndroidSensorSource

fun interface SensorSourceFactory {
    fun create(handler: Handler, timeSource: TimeSource): SensorSource
}

class AndroidSensorSourceFactory(private val context: Context) : SensorSourceFactory {
    override fun create(handler: Handler, timeSource: TimeSource): SensorSource =
        AndroidSensorSource.create(context, handler, timeSource)
}
