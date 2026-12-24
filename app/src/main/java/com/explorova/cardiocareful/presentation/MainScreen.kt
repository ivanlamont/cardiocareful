package com.explorova.cardiocareful.presentation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.tooling.preview.Devices
import androidx.compose.ui.tooling.preview.Preview
import androidx.health.services.client.data.DataTypeAvailability
import androidx.wear.compose.material.Button
import androidx.wear.compose.material.MaterialTheme
import androidx.wear.compose.material.Text
import com.explorova.cardiocareful.BuildConfig
import com.explorova.cardiocareful.R
import com.explorova.cardiocareful.engine.HeartRateGuidance
import com.explorova.cardiocareful.theme.cardioCarefulTheme

@Composable
fun mainScreen(
    hr: Double,
    availability: DataTypeAvailability,
    enabled: Boolean,
    guidance: HeartRateGuidance,
    sessionError: String?,
    profileName: String? = null,
    onButtonClick: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        profileName?.let {
            Text(
                text = it,
                fontSize = 12.sp,
                color = MaterialTheme.colors.primary,
                modifier = Modifier.padding(bottom = 2.dp),
            )
        }
        hrLabel(
            hr = hr,
            availability = availability,
        )
        Text(
            text = stringResource(guidanceLabel(guidance)),
            modifier = Modifier.padding(top = 8.dp, bottom = 8.dp),
        )
        sessionError?.let {
            Text(
                text = it,
                fontSize = 12.sp,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colors.error,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
            )
        }
        Button(
            modifier = Modifier.fillMaxWidth(0.5f),
            onClick = onButtonClick,
        ) {
            val buttonTextId =
                if (enabled) {
                    R.string.stop
                } else {
                    R.string.start
                }
            Text(stringResource(buttonTextId))
        }
        Text(
            text = buildStamp(),
            modifier = Modifier.padding(top = 6.dp),
            fontSize = 10.sp,
            color = MaterialTheme.colors.onSurfaceVariant,
        )
    }
}

/** "v1.0 · Dec 23 20:31" on debug builds, "v1.0" on release. */
private fun buildStamp(): String =
    if (BuildConfig.BUILD_TIME.isEmpty()) {
        "v${BuildConfig.VERSION_NAME}"
    } else {
        "v${BuildConfig.VERSION_NAME} · ${BuildConfig.BUILD_TIME}"
    }

@Preview(
    device = Devices.WEAR_OS_SMALL_ROUND,
    showBackground = false,
    showSystemUi = true,
)
@Composable
fun mainScreenPreview() {
    cardioCarefulTheme {
        mainScreen(
            hr = 68.0,
            availability = DataTypeAvailability.AVAILABLE,
            enabled = false,
            guidance = HeartRateGuidance.IN_TARGET,
            sessionError = null,
            onButtonClick = {},
        )
    }
}

private fun guidanceLabel(guidance: HeartRateGuidance): Int = when (guidance) {
    HeartRateGuidance.WAITING_FOR_READING -> R.string.guidance_waiting
    HeartRateGuidance.WAITING_FOR_STABLE_READING -> R.string.guidance_confirming
    HeartRateGuidance.STALE -> R.string.guidance_stale
    HeartRateGuidance.IN_TARGET -> R.string.guidance_target
    HeartRateGuidance.INCREASE_EFFORT -> R.string.guidance_increase_effort
    HeartRateGuidance.REDUCE_EFFORT -> R.string.guidance_reduce_effort
}
