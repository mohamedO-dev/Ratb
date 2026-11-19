package com.sabbeh.app.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.sabbeh.app.R
import com.sabbeh.app.ui.navigation.SabbehDestination
import com.sabbeh.app.ui.screens.PlaceholderScreen
import com.sabbeh.app.ui.screens.SettingsScreen
import com.sabbeh.app.ui.theme.SabbehTheme

@Composable
fun SabbehApp(modifier: Modifier = Modifier) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    Scaffold(
        modifier = modifier,
        topBar = { SabbehTopBar() },
        bottomBar = {
            SabbehBottomBar(
                currentRoute = currentRoute,
                onNavigate = { destination ->
                    navController.navigate(destination.route) {
                        popUpTo(navController.graph.findStartDestination().id) {
                            saveState = true
                        }
                        launchSingleTop = true
                        restoreState = true
                    }
                }
            )
        }
    ) { innerPadding ->
        SabbehNavHost(
            navController = navController,
            modifier = Modifier.padding(innerPadding)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SabbehTopBar() {
    TopAppBar(
        title = {
            Column {
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.titleLarge
                )
                Text(
                    text = stringResource(R.string.app_tagline),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.background
        )
    )
}

@Composable
private fun SabbehBottomBar(currentRoute: String?, onNavigate: (SabbehDestination) -> Unit) {
    NavigationBar {
        SabbehDestination.entries.forEach { destination ->
            NavigationBarItem(
                selected = currentRoute == destination.route,
                onClick = { onNavigate(destination) },
                icon = {
                    Icon(
                        imageVector = destination.icon,
                        contentDescription = stringResource(destination.contentDescriptionRes)
                    )
                },
                label = { Text(stringResource(destination.labelRes)) },
                modifier = Modifier.testTag("nav_${destination.route}")
            )
        }
    }
}

@Composable
private fun SabbehNavHost(navController: NavHostController, modifier: Modifier = Modifier) {
    NavHost(
        navController = navController,
        startDestination = SabbehDestination.TODAY.route,
        modifier = modifier
    ) {
        composable(SabbehDestination.TODAY.route) {
            PlaceholderScreen(
                title = stringResource(R.string.today_title),
                description = stringResource(R.string.today_placeholder),
                icon = SabbehDestination.TODAY.icon,
                testTag = "today_screen"
            )
        }
        composable(SabbehDestination.LIBRARY.route) {
            PlaceholderScreen(
                title = stringResource(R.string.library_title),
                description = stringResource(R.string.library_placeholder),
                icon = SabbehDestination.LIBRARY.icon,
                testTag = "library_screen"
            )
        }
        composable(SabbehDestination.STATS.route) {
            PlaceholderScreen(
                title = stringResource(R.string.stats_title),
                description = stringResource(R.string.stats_placeholder),
                icon = SabbehDestination.STATS.icon,
                testTag = "stats_screen"
            )
        }
        composable(SabbehDestination.SETTINGS.route) {
            SettingsScreen()
        }
    }
}

@Suppress("UnusedPrivateMember")
@Preview(showBackground = true)
@Composable
private fun SabbehAppPreview() {
    SabbehTheme {
        SabbehApp()
    }
}
