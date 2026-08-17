package com.checkyoursenior.guardian.service

import android.os.SystemClock
import com.checkyoursenior.contract.TimeSource

class ElapsedRealtimeSource : TimeSource {
    override fun nowNanos(): Long = SystemClock.elapsedRealtimeNanos()
}
