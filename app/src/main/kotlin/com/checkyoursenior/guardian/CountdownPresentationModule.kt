package com.checkyoursenior.guardian

import android.content.Context
import com.checkyoursenior.guardian.common.DiagnosedComponent
import com.checkyoursenior.guardian.emergency.countdown.CountdownPresentation
import com.checkyoursenior.guardian.feature.countdown.CountdownNotifications
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object CountdownPresentationModule {
    @Provides
    @Singleton
    fun countdownNotifications(@ApplicationContext context: Context): CountdownNotifications =
        CountdownNotifications(context)

    @Provides
    fun countdownPresentation(notifications: CountdownNotifications): CountdownPresentation =
        notifications

    @Provides
    @IntoSet
    fun countdownScreenDiagnostics(notifications: CountdownNotifications): DiagnosedComponent =
        notifications
}
