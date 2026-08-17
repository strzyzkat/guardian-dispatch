package com.checkyoursenior.guardian.designsystem

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

@Composable
fun GuardianSelectionMark(selected: Boolean, modifier: Modifier = Modifier) {
    if (selected) {
        Icon(
            imageVector = Icons.Default.Check,
            contentDescription = null,
            modifier = modifier.size(GuardianDimens.SelectionMark),
        )
    } else {
        Box(modifier = modifier.size(GuardianDimens.SelectionMark))
    }
}
