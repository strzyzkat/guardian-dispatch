package com.checkyoursenior.guardian

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.checkyoursenior.contract.GeoFix
import com.checkyoursenior.guardian.feature.incidents.IncidentDetailScreen
import com.checkyoursenior.guardian.feature.incidents.IncidentHistoryScreen
import com.checkyoursenior.guardian.service.IncidentDetail
import com.checkyoursenior.guardian.service.IncidentHistoryPage
import com.checkyoursenior.guardian.service.IncidentJournal
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

@Composable
fun IncidentsHost(
    journal: IncidentJournal,
    onShowOnMap: (GeoFix) -> Unit,
    onExport: (String) -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()

    var history by remember { mutableStateOf<IncidentHistoryPage?>(null) }
    var open by remember { mutableStateOf<IncidentDetail?>(null) }
    val opening = remember { mutableStateOf<Job?>(null) }

    var unopenable by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) { history = journal.newest(HISTORY_LIMIT) }

    val showing = open
    if (showing == null) {
        IncidentHistoryScreen(
            history = history,
            unopenable = unopenable,
            onOpen = { summary ->
                opening.value?.cancel()
                opening.value = scope.launch {
                    unopenable = null
                    val detail = journal.detail(summary.incidentId)
                    if (detail == null) unopenable = summary.incidentId else open = detail
                }
            },
            onDone = onDone,
            modifier = modifier,
        )
    } else {
        IncidentDetailScreen(
            detail = showing,
            onShowOnMap = onShowOnMap,
            onExport = { onExport(showing.summary.incidentId) },
            onBack = { open = null },
            modifier = modifier,
        )
    }
}

private const val HISTORY_LIMIT = 20
