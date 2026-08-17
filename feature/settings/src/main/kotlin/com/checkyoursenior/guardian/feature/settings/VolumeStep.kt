package com.checkyoursenior.guardian.feature.settings

import com.checkyoursenior.guardian.service.AlarmSettings
import kotlin.math.abs

enum class VolumeStep(val percent: Int) {
    QUIET(30),

    MEDIUM(60),

    LOUD(AlarmSettings.DEFAULT_SIREN_VOLUME_PERCENT);

    companion object {
        fun nearest(percent: Int): VolumeStep = entries.minByOrNull { abs(it.percent - percent) } ?: LOUD
    }
}
