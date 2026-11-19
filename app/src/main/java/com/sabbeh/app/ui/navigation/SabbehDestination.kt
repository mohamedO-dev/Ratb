package com.sabbeh.app.ui.navigation

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.ui.graphics.vector.ImageVector
import com.sabbeh.app.R

enum class SabbehDestination(
    val route: String,
    @param:StringRes val labelRes: Int,
    @param:StringRes val contentDescriptionRes: Int,
    val icon: ImageVector
) {
    TODAY(
        route = "today",
        labelRes = R.string.nav_today,
        contentDescriptionRes = R.string.cd_today,
        icon = Icons.Outlined.WbSunny
    ),
    LIBRARY(
        route = "library",
        labelRes = R.string.nav_library,
        contentDescriptionRes = R.string.cd_library,
        icon = Icons.AutoMirrored.Outlined.MenuBook
    ),
    STATS(
        route = "stats",
        labelRes = R.string.nav_stats,
        contentDescriptionRes = R.string.cd_stats,
        icon = Icons.Outlined.BarChart
    ),
    SETTINGS(
        route = "settings",
        labelRes = R.string.nav_settings,
        contentDescriptionRes = R.string.cd_settings,
        icon = Icons.Outlined.Settings
    )
}
