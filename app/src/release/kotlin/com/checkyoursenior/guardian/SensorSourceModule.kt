package com.checkyoursenior.guardian

import android.content.Context
import com.checkyoursenior.guardian.service.AndroidSensorSourceFactory
import com.checkyoursenior.guardian.service.SensorSourceFactory
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object SensorSourceModule {
    @Provides
    @Singleton
    fun sensorSourceFactory(@ApplicationContext context: Context): SensorSourceFactory =
        AndroidSensorSourceFactory(context)
}
