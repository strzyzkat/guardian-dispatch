package com.checkyoursenior.guardian.emergency.dispatch

import com.checkyoursenior.contract.DispatchTarget

internal val RecordedDispatch.success: Boolean get() = result.success

internal val RecordedDispatch.detail: String get() = result.detail

internal val RecordedDispatch.target: DispatchTarget get() = result.target
