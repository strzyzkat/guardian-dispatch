package com.checkyoursenior.guardian.service

import com.checkyoursenior.contract.FallVerdict

interface IncidentEffects {
    fun onFallConfirmed(verdict: FallVerdict)

    fun onCandidateRejected(verdict: FallVerdict)

    fun onServiceGap(gap: ServiceGap)

    object None : IncidentEffects {
        override fun onFallConfirmed(verdict: FallVerdict) = Unit

        override fun onCandidateRejected(verdict: FallVerdict) = Unit

        override fun onServiceGap(gap: ServiceGap) = Unit
    }
}
