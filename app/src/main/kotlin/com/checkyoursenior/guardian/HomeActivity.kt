package com.checkyoursenior.guardian

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.core.content.ContextCompat
import com.checkyoursenior.guardian.designsystem.GuardianTheme
import com.checkyoursenior.guardian.model.contacts.ContactStore
import com.checkyoursenior.guardian.model.selftest.SelfTest
import com.checkyoursenior.guardian.service.BatteryDrainSource
import com.checkyoursenior.guardian.service.MonitorController
import com.checkyoursenior.guardian.service.MonitoringService
import com.checkyoursenior.guardian.service.SetupStore
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class HomeActivity : ComponentActivity() {
    @Inject
    lateinit var monitor: MonitorController

    @Inject
    lateinit var contacts: ContactStore

    @Inject
    lateinit var setup: SetupStore

    @Inject
    lateinit var selfTest: SelfTest

    @Inject
    lateinit var battery: BatteryDrainSource

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (!setup.onboarded) {
            startActivity(Intent(this, OnboardingActivity::class.java))
            finish()
            return
        }

        setContent {
            GuardianTheme {
                HomeHost(
                    monitor = monitor,
                    contacts = contacts,
                    setup = setup,
                    battery = battery,
                    selfTest = selfTest::run,
                    onResume = ::resumeMonitoring,
                    onFinishSetup = { startActivity(Intent(this, OnboardingActivity::class.java)) },
                    onManageContacts = { startActivity(Intent(this, ContactsActivity::class.java)) },
                    onHistory = { startActivity(Intent(this, IncidentsActivity::class.java)) },
                    onSettings = { startActivity(Intent(this, SettingsActivity::class.java)) },
                )
            }
        }
    }

    private fun resumeMonitoring() {
        ContextCompat.startForegroundService(this, MonitoringService.startIntent(this))
    }
}
