package com.sabbeh.app.ui.navigation

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.Mosque
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.ui.graphics.vector.ImageVector
import com.sabbeh.app.R

enum class SabbehDestination(
    val route: String,
    @param:StringRes val labelRes: Int,
    @param:StringRes val contentDescriptionRes: Int,
    val icon: ImageVector
) {
    AZKAR(
        route = "azkar",
        labelRes = R.string.nav_azkar,
        contentDescriptionRes = R.string.cd_azkar,
        icon = Icons.Outlined.Mosque
    ),
    LIBRARY(
        route = "library",
        labelRes = R.string.nav_library,
        contentDescriptionRes = R.string.cd_library,
        icon = Icons.AutoMirrored.Outlined.MenuBook
    ),
    TASBIH(
        route = "tasbih",
        labelRes = R.string.nav_tasbih,
        contentDescriptionRes = R.string.cd_tasbih,
        icon = Icons.Outlined.TouchApp
    ),
    SETTINGS(
        route = "settings",
        labelRes = R.string.nav_settings,
        contentDescriptionRes = R.string.cd_settings,
        icon = Icons.Outlined.Settings
    )
}
