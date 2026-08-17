package com.checkyoursenior.guardian

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.lifecycle.lifecycleScope
import com.checkyoursenior.contract.GeoFix
import com.checkyoursenior.guardian.designsystem.GuardianTheme
import com.checkyoursenior.guardian.service.IncidentExport
import com.checkyoursenior.guardian.service.IncidentJournal
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import java.util.Locale
import javax.inject.Inject

@AndroidEntryPoint
class IncidentsActivity : ComponentActivity() {
    @Inject
    lateinit var journal: IncidentJournal

    @Inject
    lateinit var export: IncidentExport

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            GuardianTheme {
                IncidentsHost(
                    journal = journal,
                    onShowOnMap = ::showOnMap,
                    onExport = ::share,
                    onDone = ::finish,
                )
            }
        }
    }

    private fun showOnMap(fix: GeoFix) {
        val label = getString(R.string.incidents_map_label)
        val point = String.format(Locale.ROOT, "%f,%f", fix.latitude, fix.longitude)
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("geo:$point?q=$point($label)"))
        try {
            startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            Log.w(TAG, "no app on this phone can show a map", e)
            Toast.makeText(this, R.string.incidents_map_unavailable, Toast.LENGTH_LONG).show()
        }
    }

    private fun share(incidentId: String) {
        lifecycleScope.launch {
            val bundle = export.bundleFor(incidentId)
            if (bundle == null) {
                Toast.makeText(this@IncidentsActivity, R.string.incidents_export_failed, Toast.LENGTH_LONG).show()
                return@launch
            }
            startActivity(Intent.createChooser(export.shareIntent(bundle), getString(R.string.incidents_export_title)))
        }
    }

    private companion object {
        const val TAG = "GuardianIncidents"
    }
}
