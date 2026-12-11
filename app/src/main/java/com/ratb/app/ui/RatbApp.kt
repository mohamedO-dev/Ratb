@file:Suppress("LongMethod", "LongParameterList")

package com.ratb.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.ratb.app.R
import com.ratb.app.ui.asr.AsrTestScreen
import com.ratb.app.ui.azkar.AzkarCategoryScreen
import com.ratb.app.ui.azkar.AzkarCategoryViewModel
import com.ratb.app.ui.azkar.AzkarGroup
import com.ratb.app.ui.azkar.AzkarGroupScreen
import com.ratb.app.ui.azkar.AzkarGroupViewModel
import com.ratb.app.ui.azkar.AzkarScreen
import com.ratb.app.ui.book.BookDetailScreen
import com.ratb.app.ui.book.BookEditorScreen
import com.ratb.app.ui.common.LocalMicActionState
import com.ratb.app.ui.common.MIC_HALO_DIAMETER
import com.ratb.app.ui.common.MicActionState
import com.ratb.app.ui.common.RatbMicButton
import com.ratb.app.ui.importer.ImportScreen
import com.ratb.app.ui.library.LibraryScreen
import com.ratb.app.ui.navigation.RatbDestination
import com.ratb.app.ui.navigation.RatbRoutes
import com.ratb.app.ui.onboarding.OnboardingScreen
import com.ratb.app.ui.reader.ReaderScreen
import com.ratb.app.ui.recite.ReciteScreen
import com.ratb.app.ui.screens.SettingsScreen
import com.ratb.app.ui.tasbih.TasbihScreen
import com.ratb.app.ui.theme.RatbTheme
import com.ratb.app.ui.zekr.ZekrEditorScreen
import com.ratb.core.model.AppSettings
import kotlinx.coroutines.launch

@Composable
fun RatbApp(
    settings: AppSettings,
    onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit,
    modifier: Modifier = Modifier,
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val isOnboarding = currentRoute == ONBOARDING_ROUTE
    val isNested = (currentRoute != null) &&
        (currentRoute !in RatbDestination.entries.map { it.route }) &&
        (currentRoute != MAIN_PAGER_ROUTE) &&
        !isOnboarding

    val destinations = RatbDestination.entries
    val initialPage = remember {
        (Int.MAX_VALUE / 2) - ((Int.MAX_VALUE / 2) % destinations.size)
    }
    val pagerState = rememberPagerState(initialPage = initialPage) { Int.MAX_VALUE }
    val coroutineScope = rememberCoroutineScope()

    val currentDestination by remember {
        derivedStateOf { destinations[pagerState.currentPage % destinations.size] }
    }
    val activeRoute by remember {
        derivedStateOf { if (isNested || isOnboarding) currentRoute else currentDestination.route }
    }

    val micAction = remember { MicActionState() }

    val navigateToDestination: (RatbDestination) -> Unit = remember(
        isNested,
        destinations,
        pagerState,
        coroutineScope,
        navController
    ) {
        { destination ->
            if (isNested) {
                navController.popBackStack(MAIN_PAGER_ROUTE, inclusive = false)
            }
            val currentModulo = pagerState.currentPage % destinations.size
            val targetModulo = destination.ordinal
            var diff = targetModulo - currentModulo
            if (diff > destinations.size / 2) {
                diff -= destinations.size
            } else if (diff < -destinations.size / 2) {
                diff += destinations.size
            }
            val targetPage = pagerState.currentPage + diff
            coroutineScope.launch {
                pagerState.animateScrollToPage(
                    page = targetPage,
                    animationSpec = tween(durationMillis = 250, easing = FastOutSlowInEasing)
                )
            }
        }
    }

    CompositionLocalProvider(LocalMicActionState provides micAction) {
        Scaffold(
            modifier = modifier,
            bottomBar = {
                if (!isNested && !isOnboarding) {
                    RatbBottomBar(
                        currentRoute = activeRoute,
                        showMic = currentDestination == RatbDestination.TASBIH,
                        micActive = micAction.active,
                        onMicClick = {
                            val action = micAction.action
                            if (action != null) {
                                action()
                            } else {
                                navigateToDestination(RatbDestination.TASBIH)
                            }
                        },
                        onNavigate = navigateToDestination,
                    )
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                RatbNavHost(
                    navController = navController,
                    settings = settings,
                    onUpdateSettings = onUpdateSettings,
                    pagerState = pagerState,
                    startDestination = if (settings.onboardingCompleted) {
                        MAIN_PAGER_ROUTE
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
private fun RatbBottomBar(
    currentRoute: String?,
    showMic: Boolean,
    micActive: Boolean,
    onMicClick: () -> Unit,
    onNavigate: (RatbDestination) -> Unit,
    modifier: Modifier = Modifier,
) {
    val bottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val barColor = MaterialTheme.colorScheme.surfaceVariant
    val micDescription = stringResource(
        if (micActive) R.string.azkar_voice_stop else R.string.azkar_voice_start
    )
    val destinations = RatbDestination.entries
    val barTop = if (showMic) MIC_OVERHANG else 0.dp
    val notchPath = remember { Path() }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(barTop + BOTTOM_BAR_HEIGHT + bottomInset)
    ) {
        Canvas(Modifier.fillMaxSize()) {
            if (!showMic) {
                drawRect(barColor)
                return@Canvas
            }
            val top = barTop.toPx()
            val centerX = size.width / 2f
            val halfNotch = NOTCH_WIDTH.toPx() / 2f
            val notchBottom = top + NOTCH_DEPTH.toPx()
            notchPath.rewind()
            notchPath.moveTo(0f, top)
            notchPath.lineTo(centerX - halfNotch, top)
            notchPath.cubicTo(
                centerX - halfNotch + 16.dp.toPx(),
                top,
                centerX - halfNotch + 13.dp.toPx(),
                notchBottom,
                centerX,
                notchBottom
            )
            notchPath.cubicTo(
                centerX + halfNotch - 13.dp.toPx(),
                notchBottom,
                centerX + halfNotch - 16.dp.toPx(),
                top,
                centerX + halfNotch,
                top
            )
            notchPath.lineTo(size.width, top)
            notchPath.lineTo(size.width, size.height)
            notchPath.lineTo(0f, size.height)
            notchPath.close()
            drawPath(notchPath, barColor)
        }

        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .padding(top = barTop)
                .height(BOTTOM_BAR_HEIGHT)
        ) {
            destinations.take(2).forEach { destination ->
                RatbNavItem(
                    destination = destination,
                    selected = currentRoute == destination.route,
                    onClick = { onNavigate(destination) }
                )
            }
            if (showMic) Spacer(Modifier.width(NOTCH_WIDTH))
            destinations.drop(2).forEach { destination ->
                RatbNavItem(
                    destination = destination,
                    selected = currentRoute == destination.route,
                    onClick = { onNavigate(destination) }
                )
            }
        }

        AnimatedVisibility(
            visible = showMic,
            modifier = Modifier.align(Alignment.TopCenter),
            enter = scaleIn(
                initialScale = 0.4f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            ) + fadeIn(),
            exit = scaleOut(targetScale = 0.6f) + fadeOut()
        ) {
            RatbMicButton(
                active = micActive,
                onClick = onMicClick,
                contentDescription = micDescription,
                modifier = Modifier.testTag("mic_button")
            )
        }
    }
}

@Composable
private fun RowScope.RatbNavItem(
    destination: RatbDestination,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val iconTint = if (selected) {
        MaterialTheme.colorScheme.onSecondaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    val labelColor = if (selected) {
        MaterialTheme.colorScheme.onSurface
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    Column(
        modifier = Modifier
            .weight(1f)
            .fillMaxHeight()
            .clickable(onClickLabel = null, role = Role.Tab, onClick = onClick)
            .semantics {
                this.selected = selected
                role = Role.Tab
            }
            .padding(top = 10.dp)
            .testTag("nav_${destination.route}"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(width = 56.dp, height = 30.dp)
                .background(
                    color = if (selected) {
                        MaterialTheme.colorScheme.secondaryContainer
                    } else {
                        Color.Transparent
                    },
                    shape = RoundedCornerShape(15.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = destination.icon,
                contentDescription = stringResource(destination.contentDescriptionRes),
                tint = iconTint,
                modifier = Modifier.size(22.dp)
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = stringResource(destination.labelRes),
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            color = labelColor
        )
    }
}

@Composable
private fun RatbMainPager(
    navController: NavHostController,
    settings: AppSettings,
    onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit,
    pagerState: PagerState,
    modifier: Modifier = Modifier,
) {
    val destinations = RatbDestination.entries
    val onAzkarGroupClick = remember(navController) {
        { group: AzkarGroup -> navController.navigate(RatbRoutes.azkarGroup(group.name)) }
    }
    val onAzkarCategoryClick = remember(navController) {
        { categoryKey: String -> navController.navigate(RatbRoutes.azkarCategory(categoryKey)) }
    }
    val onBookClick = remember(navController) {
        { bookId: String -> navController.navigate(RatbRoutes.book(bookId)) }
    }
    val onAddBook = remember(navController) {
        { navController.navigate(RatbRoutes.bookEditor()) }
    }
    val onEditBook = remember(navController) {
        { bookId: String -> navController.navigate(RatbRoutes.bookEditor(bookId)) }
    }
    val onImport = remember(navController) {
        { navController.navigate(RatbRoutes.IMPORT) }
    }
    val onOpenAsrTest = remember(navController) {
        { navController.navigate(RatbRoutes.ASR_TEST) }
    }

    HorizontalPager(
        state = pagerState,
        key = { page -> page },
        beyondViewportPageCount = 1,
        modifier = modifier
    ) { page ->
        when (destinations[page % destinations.size]) {
            RatbDestination.AZKAR -> {
                AzkarScreen(
                    onGroupClick = onAzkarGroupClick,
                    onCategoryClick = onAzkarCategoryClick
                )
            }
            RatbDestination.LIBRARY -> {
                LibraryScreen(
                    onBookClick = onBookClick,
                    onAddBook = onAddBook,
                    onEditBook = onEditBook,
                    onImport = onImport
                )
            }
            RatbDestination.TASBIH -> {
                TasbihScreen()
            }
            RatbDestination.SETTINGS -> {
                SettingsScreen(
                    settings = settings,
                    onUpdateSettings = onUpdateSettings,
                    onOpenAsrTest = onOpenAsrTest
                )
            }
        }
    }
}

@Composable
private fun RatbNavHost(
    navController: NavHostController,
    settings: AppSettings,
    onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit,
    pagerState: PagerState,
    startDestination: String,
    modifier: Modifier = Modifier,
) {
    NavHost(
        navController = navController,
        startDestination = startDestination,
        modifier = modifier,
        enterTransition = { slideInHorizontally(initialOffsetX = { it }) + fadeIn() },
        exitTransition = { slideOutHorizontally(targetOffsetX = { -it }) + fadeOut() },
        popEnterTransition = { slideInHorizontally(initialOffsetX = { -it }) + fadeIn() },
        popExitTransition = { slideOutHorizontally(targetOffsetX = { it }) + fadeOut() }
    ) {
        composable(ONBOARDING_ROUTE) {
            OnboardingScreen(
                onStart = {
                    onUpdateSettings { it.copy(onboardingCompleted = true) }
                    navController.navigate(MAIN_PAGER_ROUTE) {
                        popUpTo(ONBOARDING_ROUTE) { inclusive = true }
                    }
                }
            )
        }
        composable(MAIN_PAGER_ROUTE) {
            RatbMainPager(
                navController = navController,
                settings = settings,
                onUpdateSettings = onUpdateSettings,
                pagerState = pagerState
            )
        }
        composable(
            route = RatbRoutes.AZKAR_GROUP,
            arguments = listOf(
                navArgument(AzkarGroupViewModel.GROUP_ARG) {
                    type = NavType.StringType
                }
            )
        ) {
            AzkarGroupScreen(
                onOpenZekr = { bookId, zekrId ->
                    navController.navigate(RatbRoutes.reader(bookId, zekrId))
                },
                zekrFontSizeSp = settings.zekrFontSizeSp
            )
        }
        composable(
            route = RatbRoutes.AZKAR_CATEGORY,
            arguments = listOf(
                navArgument(AzkarCategoryViewModel.CATEGORY_ARG) {
                    type = NavType.StringType
                }
            )
        ) {
            AzkarCategoryScreen(
                onOpenZekr = { bookId, zekrId ->
                    navController.navigate(RatbRoutes.reader(bookId, zekrId))
                },
                zekrFontSizeSp = settings.zekrFontSizeSp
            )
        }
        composable(RatbRoutes.ASR_TEST) {
            AsrTestScreen()
        }
        composable(
            route = RatbRoutes.BOOK,
            arguments = listOf(navArgument("bookId") { type = NavType.StringType })
        ) {
            BookDetailScreen(
                onEditBook = { bookId ->
                    navController.navigate(RatbRoutes.bookEditor(bookId))
                },
                onAddZekr = { bookId ->
                    navController.navigate(RatbRoutes.zekrEditor(bookId))
                },
                onEditZekr = { bookId, zekrId ->
                    navController.navigate(RatbRoutes.zekrEditor(bookId, zekrId))
                },
                onReadZekr = { bookId, zekrId ->
                    navController.navigate(RatbRoutes.reader(bookId, zekrId))
                },
                onReciteZekr = { bookId, zekrId ->
                    navController.navigate(RatbRoutes.recite(bookId, zekrId))
                }
            )
        }
        composable(
            route = RatbRoutes.READER,
            arguments = listOf(
                navArgument("bookId") { type = NavType.StringType },
                navArgument("zekrId") { type = NavType.StringType }
            )
        ) {
            ReaderScreen(
                onRecite = { bookId, zekrId ->
                    navController.navigate(RatbRoutes.recite(bookId, zekrId))
                }
            )
        }
        composable(
            route = RatbRoutes.RECITE,
            arguments = listOf(
                navArgument("bookId") { type = NavType.StringType },
                navArgument("zekrId") { type = NavType.StringType }
            )
        ) {
            ReciteScreen()
        }
        composable(
            route = RatbRoutes.BOOK_EDITOR,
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
            route = RatbRoutes.ZEKR_EDITOR,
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
        composable(RatbRoutes.IMPORT) {
            ImportScreen(
                onImported = { bookId ->
                    navController.navigate(RatbRoutes.book(bookId)) {
                        popUpTo(RatbRoutes.IMPORT) { inclusive = true }
                    }
                }
            )
        }
    }
}

private const val ONBOARDING_ROUTE = "onboarding"
private const val MAIN_PAGER_ROUTE = "main_pager"
private val BACK_BUTTON_SPACE = 48.dp

private val BOTTOM_BAR_HEIGHT = 80.dp
private val NOTCH_WIDTH = 96.dp
private val NOTCH_DEPTH = 40.dp
private val MIC_CENTER_FROM_BAR_TOP = 8.dp
private val MIC_OVERHANG = MIC_HALO_DIAMETER / 2 - MIC_CENTER_FROM_BAR_TOP

@Suppress("UnusedPrivateMember")
@Preview(showBackground = true)
@Composable
private fun RatbAppPreview() {
    RatbTheme {
        RatbApp(
            settings = AppSettings.Default.copy(onboardingCompleted = true),
            onUpdateSettings = {}
        )
    }
}
