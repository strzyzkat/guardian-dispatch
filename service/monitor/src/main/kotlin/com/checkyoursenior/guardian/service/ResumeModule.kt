package com.checkyoursenior.guardian.service

import com.checkyoursenior.guardian.common.WallClock
import com.checkyoursenior.guardian.data.persistence.security.SecurePreferences
import com.checkyoursenior.guardian.emergency.countdown.CountdownSession
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object ResumeModule {
    @Provides
    @Singleton
    fun unresolvedIncidentStore(
        securePreferences: SecurePreferences,
    ): UnresolvedIncidentStore = SharedPreferencesUnresolvedIncidentStore(securePreferences)

    @Provides
    @Singleton
    fun unresolvedIncidentResumer(
        store: UnresolvedIncidentStore,
        collectors: IncidentCollectors,
        session: CountdownSession,
        wallClock: WallClock,
    ): UnresolvedIncidentResumer = UnresolvedIncidentResumer(store, collectors, session, wallClock)
}
