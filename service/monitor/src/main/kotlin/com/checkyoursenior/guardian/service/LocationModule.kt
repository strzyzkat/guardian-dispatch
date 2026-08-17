package com.checkyoursenior.guardian.service

import android.content.Context
import android.os.Looper
import com.checkyoursenior.contract.Scheduler
import com.checkyoursenior.guardian.data.location.DiagnosedLocationProvider
import com.checkyoursenior.guardian.data.location.IncidentLocator
import com.checkyoursenior.guardian.data.location.LocationConfig
import com.checkyoursenior.guardian.data.location.LocationProvider
import com.checkyoursenior.guardian.data.location.LocationProviders
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object LocationModule {
    @Provides
    @Singleton
    fun locationConfig(): LocationConfig = LocationConfig()

    @Provides
    @Singleton
    fun diagnosedLocationProvider(
        @ApplicationContext context: Context,
        config: LocationConfig,
    ): DiagnosedLocationProvider = LocationProviders.create(context, Looper.getMainLooper(), config)

    @Provides
    @Singleton
    fun locationProvider(provider: DiagnosedLocationProvider): LocationProvider = provider

    @Provides
    @Singleton
    fun incidentLocator(
        provider: LocationProvider,
        @MainLooper scheduler: Scheduler,
        config: LocationConfig,
    ): IncidentLocator = IncidentLocator(provider, scheduler, config)
}
