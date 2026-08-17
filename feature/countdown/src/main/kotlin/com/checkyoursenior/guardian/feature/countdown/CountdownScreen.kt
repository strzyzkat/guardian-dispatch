package com.checkyoursenior.guardian.feature.countdown

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.checkyoursenior.guardian.designsystem.AlarmType
import com.checkyoursenior.guardian.designsystem.GuardianDimens
import com.checkyoursenior.guardian.designsystem.LocalGuardianAlarmColors
import com.checkyoursenior.guardian.emergency.countdown.CountdownUiState
import kotlin.math.ceil

@Composable
fun CountdownScreen(
    state: CountdownUiState,
    onCancel: () -> Unit,
    onDispatchNow: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(LocalGuardianAlarmColors.current.surface)
            .testTag(TAG_SCREEN),
    ) {
        val cancelHeight = ceil(maxHeight.value * Spec.CANCEL_BUTTON_SCREEN_FRACTION).dp

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(GuardianDimens.EdgePadding),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Headline(state)
            Timer(state)
            Actions(state, cancelHeight, onCancel, onDispatchNow)
        }

        LiveRegion(state)
    }
}

@Composable
private fun Headline(state: CountdownUiState) {
    Text(
        text = stringResource(
            if (state.isOpen) R.string.countdown_open_headline else R.string.countdown_headline,
        ),
        fontSize = AlarmType.Headline,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center,
        color = LocalGuardianAlarmColors.current.onSurface,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun Timer(state: CountdownUiState) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        if (state.isOpen) {
            Text(
                text = stringResource(R.string.countdown_open_body),
                fontSize = AlarmType.Caption,
                textAlign = TextAlign.Center,
                color = LocalGuardianAlarmColors.current.onSurface,
            )
            return@Column
        }
        Text(
            text = stringResource(R.string.countdown_calling_help_in),
            fontSize = AlarmType.Caption,
            color = LocalGuardianAlarmColors.current.onSurface,
        )
        Text(
            text = state.remainingSeconds.toString(),
            fontSize = AlarmType.Timer,
            fontFamily = AlarmType.TimerFontFamily,
            fontWeight = FontWeight.Bold,
            color = LocalGuardianAlarmColors.current.onSurface,
            modifier = Modifier.testTag(TAG_TIMER),
        )
        Text(
            text = pluralStringResource(R.plurals.countdown_seconds_label, state.remainingSeconds),
            fontSize = AlarmType.Caption,
            color = LocalGuardianAlarmColors.current.onSurface,
        )
    }
}

@Composable
private fun Actions(
    state: CountdownUiState,
    cancelHeight: Dp,
    onCancel: () -> Unit,
    onDispatchNow: () -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Button(
            onClick = onCancel,
            shape = RoundedCornerShape(GuardianDimens.CornerRadius),
            colors = ButtonDefaults.buttonColors(
                containerColor = LocalGuardianAlarmColors.current.action,
                contentColor = LocalGuardianAlarmColors.current.onAction,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(cancelHeight)
                .testTag(TAG_CANCEL),
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = stringResource(
                        if (state.isOpen) R.string.countdown_retract else R.string.countdown_cancel,
                    ),
                    fontSize = AlarmType.ActionLabel,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = stringResource(
                        if (state.isOpen) R.string.countdown_retract_hint else R.string.countdown_cancel_hint,
                    ),
                    fontSize = AlarmType.Caption,
                )
            }
        }

        if (state.isCounting) {
            TextButton(
                onClick = onDispatchNow,
                modifier = Modifier
                    .heightIn(min = GuardianDimens.MinTouchTarget)
                    .testTag(TAG_DISPATCH_NOW),
            ) {
                Text(
                    text = stringResource(R.string.countdown_dispatch_now),
                    fontSize = AlarmType.Caption,
                    color = LocalGuardianAlarmColors.current.onSurface,
                )
            }
        }
    }
}

@Composable
private fun LiveRegion(state: CountdownUiState) {
    val announcement = if (state.isOpen) {
        stringResource(R.string.countdown_open_announcement)
    } else {
        announcedSeconds(state.remainingSeconds).let { seconds ->
            pluralStringResource(R.plurals.countdown_announcement, seconds, seconds)
        }
    }
    Box(
        modifier = Modifier
            .size(Spec.LIVE_REGION_SIZE)
            .testTag(TAG_LIVE_REGION)
            .semantics {
                liveRegion = LiveRegionMode.Assertive
                contentDescription = announcement
            },
    )
}

internal fun announcedSeconds(remainingSeconds: Int): Int {
    if (remainingSeconds <= 0) return 0
    val over = remainingSeconds % Spec.ANNOUNCE_EVERY_SECONDS
    return if (over == 0) remainingSeconds else remainingSeconds + (Spec.ANNOUNCE_EVERY_SECONDS - over)
}

@Suppress("MagicNumber")
internal object Spec {
    const val CANCEL_BUTTON_SCREEN_FRACTION = 0.35f

    const val ANNOUNCE_EVERY_SECONDS = 5

    val LIVE_REGION_SIZE: Dp = 1.dp
}

internal const val TAG_SCREEN = "countdown-screen"
internal const val TAG_TIMER = "countdown-timer"
internal const val TAG_CANCEL = "countdown-cancel"
internal const val TAG_DISPATCH_NOW = "countdown-dispatch-now"
internal const val TAG_LIVE_REGION = "countdown-live-region"
