package com.twaldow.koe.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.twaldow.koe.BuildConfig

/** True nur im Dev-Flavor (BuildConfig.KOE_ENV, siehe app/build.gradle.kts); Prod zeigt nichts. */
val IS_DEV_ENV: Boolean = BuildConfig.KOE_ENV == "dev"

/** Kleines "DEV"-Badge in Einstellungen und Hub, damit die Dev-App nie mit Prod verwechselt wird. */
@Composable
fun DevBadge(modifier: Modifier = Modifier) {
    if (!IS_DEV_ENV) return
    Text(
        text = "DEV",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onTertiary,
        modifier = modifier
            .background(MaterialTheme.colorScheme.tertiary, RoundedCornerShape(50))
            .padding(horizontal = 8.dp, vertical = 2.dp),
    )
}
