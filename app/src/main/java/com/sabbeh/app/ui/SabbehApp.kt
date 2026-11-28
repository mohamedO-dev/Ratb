@file:Suppress("LongMethod", "LongParameterList")

package com.sabbeh.app.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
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
import com.sabbeh.app.ui.azkar.AzkarCategoryScreen
import com.sabbeh.app.ui.azkar.AzkarCategoryViewModel
import com.sabbeh.app.ui.azkar.AzkarGroupScreen
import com.sabbeh.app.ui.azkar.AzkarGroupViewModel
import com.sabbeh.app.ui.azkar.AzkarScreen
import com.sabbeh.app.ui.book.BookDetailScreen
import com.sabbeh.app.ui.book.BookEditorScreen
import com.sabbeh.app.ui.importer.ImportScreen
import com.sabbeh.app.ui.library.LibraryScreen
import com.sabbeh.app.ui.navigation.SabbehDestination
import com.sabbeh.app.ui.navigation.SabbehRoutes
import com.sabbeh.app.ui.onboarding.OnboardingScreen
import com.sabbeh.app.ui.reader.ReaderScreen
import com.sabbeh.app.ui.recite.ReciteScreen
import com.sabbeh.app.ui.screens.SettingsScreen
import com.sabbeh.app.ui.tasbih.TasbihScreen
import com.sabbeh.app.ui.theme.SabbehTheme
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
    val isOnboarding = currentRoute == ONBOARDING_ROUTE
    val isNested = currentRoute != null &&
        currentRoute !in SabbehDestination.entries.map { it.route } &&
        !isOnboarding

    Scaffold(
        modifier = modifier,
        bottomBar = {
            if (!isNested && !isOnboarding) {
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
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            SabbehNavHost(
                navController = navController,
                settings = settings,
                onUpdateSettings = onUpdateSettings,
                startDestination = if (settings.onboardingCompleted) {
                    SabbehDestination.AZKAR.route
                } else {
                    ONBOARDING_ROUTE
                },
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = if (isNested) BACK_BUTTON_SPACE else 0.dp)
            )
            if (isNested) {
                BackButton(
                    onClick = { navController.popBackStack() },
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                )
            }
        }
    }
}

@Composable
private fun BackButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onClick,
        modifier = modifier.testTag("back_button"),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 3.dp,
        shadowElevation = 2.dp
    ) {
        Icon(
            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = stringResource(R.string.cd_back),
            modifier = Modifier.padding(8.dp)
        )
    }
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
    startDestination: String,
    modifier: Modifier = Modifier
) {
    NavHost(
        navController = navController,
        startDestination = startDestination,
        modifier = modifier
    ) {
        composable(ONBOARDING_ROUTE) {
            OnboardingScreen(
                onStart = {
                    onUpdateSettings { it.copy(onboardingCompleted = true) }
                    navController.navigate(SabbehDestination.AZKAR.route) {
                        popUpTo(ONBOARDING_ROUTE) { inclusive = true }
                    }
                }
            )
        }
        composable(SabbehDestination.AZKAR.route) {
            AzkarScreen(
                onCategoryClick = { key ->
                    navController.navigate(SabbehRoutes.azkarCategory(key))
                },
                onGroupClick = { group ->
                    navController.navigate(SabbehRoutes.azkarGroup(group.name))
                }
            )
        }
        composable(
            route = SabbehRoutes.AZKAR_GROUP,
            arguments = listOf(
                navArgument(AzkarGroupViewModel.GROUP_ARG) {
                    type = NavType.StringType
                }
            )
        ) {
            AzkarGroupScreen(
                onOpenZekr = { bookId, zekrId ->
                    navController.navigate(SabbehRoutes.reader(bookId, zekrId))
                },
                zekrFontSizeSp = settings.zekrFontSizeSp
            )
        }
        composable(
            route = SabbehRoutes.AZKAR_CATEGORY,
            arguments = listOf(
                navArgument(AzkarCategoryViewModel.CATEGORY_ARG) {
                    type = NavType.StringType
                }
            )
        ) {
            AzkarCategoryScreen(
                onOpenZekr = { bookId, zekrId ->
                    navController.navigate(SabbehRoutes.reader(bookId, zekrId))
                },
                zekrFontSizeSp = settings.zekrFontSizeSp
            )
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
        composable(SabbehDestination.TASBIH.route) {
            TasbihScreen()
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

private const val ONBOARDING_ROUTE = "onboarding"
private val BACK_BUTTON_SPACE = 48.dp

@Suppress("UnusedPrivateMember")
@Preview(showBackground = true)
@Composable
private fun SabbehAppPreview() {
    SabbehTheme {
        SabbehApp(
            settings = AppSettings.Default.copy(onboardingCompleted = true),
            onUpdateSettings = {}
        )
    }
}
