package com.checkyoursenior.guardian.feature.countdown

import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.checkyoursenior.guardian.designsystem.GuardianTheme
import com.checkyoursenior.guardian.emergency.countdown.CountdownPhase
import com.checkyoursenior.guardian.emergency.countdown.CountdownSessionOwner
import com.checkyoursenior.guardian.emergency.countdown.FalseAlarmReporter
import com.checkyoursenior.guardian.emergency.countdown.FalseAlarmReporterOwner

class CountdownActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        showOverKeyguard()

        val session = (application as? CountdownSessionOwner)?.countdownSession
        if (session == null) {
            finish()
            return
        }

        onBackPressedDispatcher.addCallback(this, DoNotDismiss())

        val reporter = (application as? FalseAlarmReporterOwner)?.falseAlarmReporter
            ?: FalseAlarmReporter.None

        setContent {
            GuardianTheme {
                val state by session.state.collectAsStateWithLifecycle()

                var asking by remember { mutableStateOf<String?>(null) }
                var cancellable by remember { mutableStateOf<String?>(null) }

                LaunchedEffect(state.phase) {
                    when (state.phase) {
                        CountdownPhase.COUNTING -> cancellable = state.incidentId
                        CountdownPhase.OPEN -> cancellable = null
                        CountdownPhase.IDLE -> cancellable?.let { asking = it } ?: finish()
                    }
                }

                val incidentId = asking
                if (incidentId == null) {
                    CountdownScreen(
                        state = state,
                        onCancel = session::cancel,
                        onDispatchNow = session::dispatchNow,
                    )
                } else {
                    FalseAlarmQuestionScreen(
                        onFalseAlarm = {
                            reporter.onFalseAlarm(incidentId)
                            finish()
                        },
                        onRealFall = {
                            reporter.onRealFall(incidentId)
                            finish()
                        },
                    )
                }
            }
        }
    }

    private fun showOverKeyguard() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON,
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    private class DoNotDismiss : OnBackPressedCallback(true) {
        override fun handleOnBackPressed() = Unit
    }
}
