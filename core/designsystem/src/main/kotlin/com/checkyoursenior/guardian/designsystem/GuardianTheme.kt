package com.checkyoursenior.guardian.designsystem

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider

@Composable
fun GuardianTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(
        LocalGuardianStatusColors provides
            if (darkTheme) GuardianDarkStatusColors else GuardianLightStatusColors,
        LocalGuardianAlarmColors provides GuardianAlarmPalette,
    ) {
        MaterialTheme(
            colorScheme = if (darkTheme) GuardianDarkColorScheme else GuardianLightColorScheme,
            typography = GuardianTypography,
            content = content,
        )
    }
}
