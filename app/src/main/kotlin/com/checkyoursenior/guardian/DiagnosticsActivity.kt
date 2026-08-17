package com.checkyoursenior.guardian

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.checkyoursenior.guardian.designsystem.GuardianTheme
import com.checkyoursenior.guardian.feature.diagnostics.DiagnosticsScreen
import com.checkyoursenior.guardian.service.DiagnosticsJournal
import com.checkyoursenior.guardian.service.DiagnosticsSnapshot
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class DiagnosticsActivity : ComponentActivity() {
    @Inject
    lateinit var journal: DiagnosticsJournal

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            GuardianTheme {
                var snapshot by remember { mutableStateOf<DiagnosticsSnapshot?>(null) }
                LaunchedEffect(Unit) { snapshot = journal.snapshot() }

                snapshot?.let { DiagnosticsScreen(snapshot = it, onDone = ::finish) }
            }
        }
    }
}
