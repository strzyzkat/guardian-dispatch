package com.checkyoursenior.guardian.emergency.dispatch

import android.telephony.SmsManager
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowSmsManager

@Implements(SmsManager::class)
class SplittingShadowSmsManager : ShadowSmsManager() {
    @Implementation
    fun divideMessage(text: String): ArrayList<String> = ArrayList(text.chunked(SEGMENT_CHARACTERS))

    companion object {
        const val SEGMENT_CHARACTERS: Int = 160
    }
}
