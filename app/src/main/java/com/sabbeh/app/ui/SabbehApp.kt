@file:Suppress("LongMethod", "LongParameterList")

package com.sabbeh.app.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.sabbeh.app.R
import com.sabbeh.app.ui.asr.AsrTestScreen
import com.sabbeh.app.ui.book.BookDetailScreen
import com.sabbeh.app.ui.book.BookEditorScreen
import com.sabbeh.app.ui.importer.ImportScreen
import com.sabbeh.app.ui.library.LibraryScreen
import com.sabbeh.app.ui.navigation.SabbehDestination
import com.sabbeh.app.ui.navigation.SabbehRoutes
import com.sabbeh.app.ui.reader.ReaderScreen
import com.sabbeh.app.ui.recite.ReciteScreen
import com.sabbeh.app.ui.screens.PlaceholderScreen
import com.sabbeh.app.ui.screens.SettingsScreen
import com.sabbeh.app.ui.session.SessionScreen
import com.sabbeh.app.ui.theme.SabbehTheme
import com.sabbeh.app.ui.today.TodayScreen
import com.sabbeh.app.ui.zekr.ZekrEditorScreen
import com.sabbeh.core.model.AppSettings

@Composable
fun SabbehApp(
    settings: AppSettings,
    onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit,
    modifier: Modifier = Modifier
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val isNested = currentRoute != null &&
        currentRoute !in SabbehDestination.entries.map { it.route }

    Scaffold(
        modifier = modifier,
        topBar = {
            SabbehTopBar(
                onBack = if (isNested) {
                    { navController.popBackStack() }
                } else {
                    null
                }
            )
        },
        bottomBar = {
            if (!isNested) {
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
        }
    ) { innerPadding ->
        SabbehNavHost(
            navController = navController,
            settings = settings,
            onUpdateSettings = onUpdateSettings,
            modifier = Modifier.padding(innerPadding)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SabbehTopBar(onBack: (() -> Unit)?) {
    TopAppBar(
        navigationIcon = {
            if (onBack != null) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.cd_back)
                    )
                }
            }
        },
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
private fun SabbehNavHost(
    navController: NavHostController,
    settings: AppSettings,
    onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit,
    modifier: Modifier = Modifier
) {
    NavHost(
        navController = navController,
        startDestination = SabbehDestination.TODAY.route,
        modifier = modifier
    ) {
        composable(SabbehDestination.TODAY.route) {
            TodayScreen(
                onStartSession = { navController.navigate(SabbehRoutes.SESSION) }
            )
        }
        composable(SabbehRoutes.SESSION) {
            SessionScreen(onFinish = { navController.popBackStack() })
        }
        composable(SabbehDestination.LIBRARY.route) {
            LibraryScreen(
                onBookClick = { bookId ->
                    navController.navigate(SabbehRoutes.book(bookId))
                },
                onAddBook = {
                    navController.navigate(SabbehRoutes.bookEditor())
                },
                onEditBook = { bookId ->
                    navController.navigate(SabbehRoutes.bookEditor(bookId))
                },
                onImport = {
                    navController.navigate(SabbehRoutes.IMPORT)
                }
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
            SettingsScreen(
                settings = settings,
                onUpdateSettings = onUpdateSettings,
                onOpenAsrTest = { navController.navigate(SabbehRoutes.ASR_TEST) }
            )
        }
        composable(SabbehRoutes.ASR_TEST) {
            AsrTestScreen()
        }
        composable(
            route = SabbehRoutes.BOOK,
            arguments = listOf(navArgument("bookId") { type = NavType.StringType })
        ) {
            BookDetailScreen(
                onEditBook = { bookId ->
                    navController.navigate(SabbehRoutes.bookEditor(bookId))
                },
                onAddZekr = { bookId ->
                    navController.navigate(SabbehRoutes.zekrEditor(bookId))
                },
                onEditZekr = { bookId, zekrId ->
                    navController.navigate(SabbehRoutes.zekrEditor(bookId, zekrId))
                },
                onReadZekr = { bookId, zekrId ->
                    navController.navigate(SabbehRoutes.reader(bookId, zekrId))
                },
                onReciteZekr = { bookId, zekrId ->
                    navController.navigate(SabbehRoutes.recite(bookId, zekrId))
                }
            )
        }
        composable(
            route = SabbehRoutes.READER,
            arguments = listOf(
                navArgument("bookId") { type = NavType.StringType },
                navArgument("zekrId") { type = NavType.StringType }
            )
        ) {
            ReaderScreen(
                onRecite = { bookId, zekrId ->
                    navController.navigate(SabbehRoutes.recite(bookId, zekrId))
                }
            )
        }
        composable(
            route = SabbehRoutes.RECITE,
            arguments = listOf(
                navArgument("bookId") { type = NavType.StringType },
                navArgument("zekrId") { type = NavType.StringType }
            )
        ) {
            ReciteScreen()
        }
        composable(
            route = SabbehRoutes.BOOK_EDITOR,
            arguments = listOf(
                navArgument("bookId") {
                    type = NavType.StringType
                    defaultValue = ""
                }
            )
        ) {
            BookEditorScreen(
                onSaved = { navController.popBackStack() }
            )
        }
        composable(
            route = SabbehRoutes.ZEKR_EDITOR,
            arguments = listOf(
                navArgument("bookId") { type = NavType.StringType },
                navArgument("zekrId") {
                    type = NavType.StringType
                    defaultValue = ""
                }
            )
        ) {
            ZekrEditorScreen(
                onSaved = { navController.popBackStack() }
            )
        }
        composable(SabbehRoutes.IMPORT) {
            ImportScreen(
                onImported = { bookId ->
                    navController.navigate(SabbehRoutes.book(bookId)) {
                        popUpTo(SabbehRoutes.IMPORT) { inclusive = true }
                    }
                }
            )
        }
    }
}

@Suppress("UnusedPrivateMember")
@Preview(showBackground = true)
@Composable
private fun SabbehAppPreview() {
    SabbehTheme {
        SabbehApp(
            settings = AppSettings.Default,
            onUpdateSettings = {}
        )
    }
}
