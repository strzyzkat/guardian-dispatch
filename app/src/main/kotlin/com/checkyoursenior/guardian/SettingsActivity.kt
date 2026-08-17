package com.checkyoursenior.guardian

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.checkyoursenior.guardian.designsystem.GuardianTheme
import com.checkyoursenior.guardian.service.AlarmSettings
import com.checkyoursenior.guardian.service.DataWipe
import com.checkyoursenior.guardian.service.DormancySettings
import com.checkyoursenior.guardian.service.LanguageSettings
import com.checkyoursenior.guardian.service.SensitivitySettings
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class SettingsActivity : ComponentActivity() {
    @Inject
    lateinit var sensitivity: SensitivitySettings

    @Inject
    lateinit var alarm: AlarmSettings

    @Inject
    lateinit var language: LanguageSettings

    @Inject
    lateinit var dormancy: DormancySettings

    @Inject
    lateinit var wipe: DataWipe

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            GuardianTheme {
                SettingsHost(
                    sensitivity = sensitivity,
                    alarm = alarm,
                    language = language,
                    dormancy = dormancy,
                    wipe = wipe::wipe,
                    onDiagnostics = {
                        startActivity(Intent(this@SettingsActivity, DiagnosticsActivity::class.java))
                    },
                    onDone = ::finish,
                )
            }
        }
    }
}
