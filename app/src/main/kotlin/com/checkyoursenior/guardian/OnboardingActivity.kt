package com.checkyoursenior.guardian

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.core.content.ContextCompat
import com.checkyoursenior.guardian.designsystem.GuardianTheme
import com.checkyoursenior.guardian.model.contacts.ContactStore
import com.checkyoursenior.guardian.model.selftest.SelfTest
import com.checkyoursenior.guardian.service.MonitoringService
import com.checkyoursenior.guardian.service.SensitivitySettings
import com.checkyoursenior.guardian.service.SetupStore
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class OnboardingActivity : ComponentActivity() {
    @Inject
    lateinit var selfTest: SelfTest

    @Inject
    lateinit var contacts: ContactStore

    @Inject
    lateinit var setup: SetupStore

    @Inject
    lateinit var sensitivity: SensitivitySettings

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            GuardianTheme {
                OnboardingHost(
                    selfTest = selfTest,
                    contacts = contacts,
                    setup = setup,
                    sensitivity = sensitivity,
                    onFinished = ::startMonitoringAndLeave,
                )
            }
        }
    }

    private fun startMonitoringAndLeave() {
        ContextCompat.startForegroundService(this, MonitoringService.startIntent(this))
        startActivity(Intent(this, HomeActivity::class.java))
        finish()
    }
}
