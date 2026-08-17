package com.checkyoursenior.guardian.service

import android.content.Context
import com.checkyoursenior.guardian.data.health.HealthConnectVitalsRepository
import com.checkyoursenior.guardian.data.health.VitalsConfig
import com.checkyoursenior.guardian.data.health.VitalsRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object VitalsModule {
    @Provides
    @Singleton
    fun vitalsConfig(): VitalsConfig = VitalsConfig()

    @Provides
    @Singleton
    fun healthConnectVitalsRepository(
        @ApplicationContext context: Context,
        config: VitalsConfig,
    ): HealthConnectVitalsRepository = HealthConnectVitalsRepository(context, config)

    @Provides
    fun vitalsRepository(repository: HealthConnectVitalsRepository): VitalsRepository = repository
}
