package com.checkyoursenior.guardian.data.persistence

import com.checkyoursenior.contract.DispatchResult

data class DispatchAttempt(val result: DispatchResult, val reason: String)
