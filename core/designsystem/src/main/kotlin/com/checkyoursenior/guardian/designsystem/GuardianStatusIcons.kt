package com.checkyoursenior.guardian.designsystem

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

object GuardianStatusIcons {
    val ShieldCheck: ImageVector = statusIcon(
        name = "Guardian.ShieldCheck",
        pathData = "M12 1L3 5v6c0 5.55 3.84 10.74 9 12 5.16-1.26 9-6.45 9-12V5l-9-4z" +
            "m-2 16l-4-4 1.41-1.41L10 14.17l6.59-6.59L18 9l-8 8z",
    )

    val ShieldAlert: ImageVector = statusIcon(
        name = "Guardian.ShieldAlert",
        pathData = "M12 1L3 5v6c0 5.55 3.84 10.74 9 12 5.16-1.26 9-6.45 9-12V5l-9-4z" +
            "m1 16h-2v-2h2v2zm0-4h-2V7h2v6z",
    )

    val Pause: ImageVector = statusIcon(
        name = "Guardian.Pause",
        pathData = "M6 19h4V5H6v14zm8-14v14h4V5h-4z",
    )
}

@Suppress("MagicNumber")
private fun statusIcon(name: String, pathData: String): ImageVector =
    ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        addPath(pathData = PathParser().parsePathString(pathData).toNodes(), fill = SolidColor(Color.Black))
    }.build()
