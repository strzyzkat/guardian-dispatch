package com.checkyoursenior.guardian.emergency.dispatch

enum class DispatchReason {
    UNKNOWN,

    SENT,

    NOTIFICATION_POSTED,

    ALARM_STARTED,

    ALARM_ALREADY_SOUNDING,

    REFUSED_PHONE_CALL,

    RATE_LIMITED,

    CHANNEL_NOT_IN_BUILD,

    SMS_PERMISSION_DENIED,

    NO_TELEPHONY,

    NO_NUMBER_SAVED,

    SEND_FAILED,

    CHANNEL_THREW,

    CHANNEL_TIMED_OUT,
}
