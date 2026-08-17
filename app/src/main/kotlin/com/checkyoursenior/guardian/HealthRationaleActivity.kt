package com.checkyoursenior.guardian

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp

class HealthRationaleActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { HealthRationaleScreen() }
    }
}

@Composable
fun HealthRationaleScreen(modifier: Modifier = Modifier) {
    MaterialTheme {
        Surface(modifier = modifier) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(SCREEN_PADDING.dp),
            ) {
                Text(
                    text = stringResource(R.string.health_rationale_title),
                    style = MaterialTheme.typography.headlineSmall,
                )
                Text(
                    text = stringResource(R.string.health_rationale_body),
                    modifier = Modifier.padding(top = PARAGRAPH_SPACING.dp),
                    style = MaterialTheme.typography.bodyLarge,
                )
                Text(
                    text = stringResource(R.string.health_rationale_retention),
                    modifier = Modifier.padding(top = PARAGRAPH_SPACING.dp),
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
        }
    }
}

private const val SCREEN_PADDING = 24
private const val PARAGRAPH_SPACING = 16
