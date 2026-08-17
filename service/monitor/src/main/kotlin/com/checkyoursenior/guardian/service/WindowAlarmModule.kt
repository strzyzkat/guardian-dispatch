package com.checkyoursenior.guardian.service

import android.content.Context
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object WindowAlarmModule {
    @Provides
    @Singleton
    fun androidWindowAlarm(@ApplicationContext context: Context): AndroidWindowAlarm =
        AndroidWindowAlarm(context)

    @Provides
    fun windowAlarm(alarm: AndroidWindowAlarm): WindowAlarm = alarm
}
