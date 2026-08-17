package com.checkyoursenior.guardian.feature.countdown

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import com.checkyoursenior.guardian.designsystem.GuardianDimens

@Composable
fun FalseAlarmQuestionScreen(
    onFalseAlarm: () -> Unit,
    onRealFall: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(GuardianDimens.EdgePadding)
            .testTag(TAG_ANSWER_SCREEN),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(GuardianDimens.ContentSpacing),
    ) {
        Text(
            text = stringResource(R.string.countdown_answer_headline),
            style = MaterialTheme.typography.headlineMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .semantics { liveRegion = LiveRegionMode.Polite }
                .testTag(TAG_ANSWER_HEADLINE),
        )
        Text(
            text = stringResource(R.string.countdown_answer_question),
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
        )
        Button(
            onClick = onFalseAlarm,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = GuardianDimens.MinTouchTarget)
                .testTag(TAG_ANSWER_FALSE_ALARM),
        ) {
            Text(stringResource(R.string.countdown_answer_false_alarm))
        }
        OutlinedButton(
            onClick = onRealFall,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = GuardianDimens.MinTouchTarget)
                .testTag(TAG_ANSWER_REAL_FALL),
        ) {
            Text(stringResource(R.string.countdown_answer_real_fall))
        }
    }
}

internal const val TAG_ANSWER_SCREEN = "countdown-answer"
internal const val TAG_ANSWER_HEADLINE = "countdown-answer-headline"
internal const val TAG_ANSWER_FALSE_ALARM = "countdown-answer-false-alarm"
internal const val TAG_ANSWER_REAL_FALL = "countdown-answer-real-fall"
