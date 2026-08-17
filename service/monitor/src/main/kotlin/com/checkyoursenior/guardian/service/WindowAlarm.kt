package com.checkyoursenior.guardian.service

interface WindowAlarm {
    fun armWindowClose(inNanos: Long)

    fun cancelWindowClose()

    object None : WindowAlarm {
        override fun armWindowClose(inNanos: Long) = Unit
        override fun cancelWindowClose() = Unit
    }
}
