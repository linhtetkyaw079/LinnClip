package com.linn.linnclip.presentation.navigation

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.navigation
import androidx.navigation.NavType
import androidx.navigation.navArgument
import androidx.navigation.compose.rememberNavController
import com.linn.linnclip.di.AppContainer
import com.linn.linnclip.presentation.common.BottomTab
import com.linn.linnclip.presentation.common.MaintenanceBanner
import com.linn.linnclip.presentation.dhamma.CreateDhammaScreen
import com.linn.linnclip.presentation.dhamma.DhammaFlowViewModel
import com.linn.linnclip.presentation.dhamma.DhammaProcessingScreen
import com.linn.linnclip.presentation.dhamma.DhammaResultScreen
import com.linn.linnclip.presentation.editor.EditorScreen
import com.linn.linnclip.presentation.home.HomeScreen
import com.linn.linnclip.presentation.home.HomeViewModel
import com.linn.linnclip.presentation.longtoshort.CreateLongToShortScreen
import com.linn.linnclip.presentation.longtoshort.LongToShortFlowViewModel
import com.linn.linnclip.presentation.longtoshort.LongToShortProcessingScreen
import com.linn.linnclip.presentation.longtoshort.LongToShortResultScreen
import com.linn.linnclip.presentation.splitter.CreateSplitterScreen
import com.linn.linnclip.presentation.splitter.SplitterFlowViewModel
import com.linn.linnclip.presentation.splitter.SplitterProcessingScreen
import com.linn.linnclip.presentation.splitter.SplitterResultScreen
import com.linn.linnclip.presentation.library.LibraryScreen
import com.linn.linnclip.presentation.library.LibraryViewModel
import com.linn.linnclip.presentation.login.LoginScreen
import com.linn.linnclip.presentation.plans.PlansScreen
import com.linn.linnclip.presentation.plans.PlansViewModel
import com.linn.linnclip.presentation.login.LoginViewModel
import com.linn.linnclip.presentation.clip.CreateClipScreen
import com.linn.linnclip.presentation.clip.ProcessingScreen
import com.linn.linnclip.presentation.clip.LinnClipFlowViewModel
import com.linn.linnclip.presentation.clip.ClipPreviewScreen
import com.linn.linnclip.presentation.clip.ClipSettingsScreen
import com.linn.linnclip.presentation.clip.TranscriptScreen
import com.linn.linnclip.presentation.settings.DebugScreen
import com.linn.linnclip.presentation.settings.FeedbackScreen
import com.linn.linnclip.presentation.settings.PrivacyPolicyScreen
import com.linn.linnclip.presentation.settings.SettingsPrefs
import com.linn.linnclip.presentation.settings.SettingsScreen
import com.linn.linnclip.presentation.settings.SettingsViewModel
import com.linn.linnclip.presentation.splash.SplashScreen
import com.linn.linnclip.presentation.subtitles.CreateSubtitlesScreen
import com.linn.linnclip.presentation.subtitles.SubtitlesFlowViewModel
import com.linn.linnclip.presentation.subtitles.SubtitlesProcessingScreen
import com.linn.linnclip.presentation.subtitles.SubtitlesResultScreen
import com.linn.linnclip.presentation.translate.CreateTranslateScreen
import com.linn.linnclip.presentation.translate.TranslateFlowViewModel
import com.linn.linnclip.presentation.translate.TranslateProcessingScreen
import com.linn.linnclip.presentation.translate.TranslateResultScreen
import com.linn.linnclip.presentation.tutorial.TutorialScreen
import com.linn.linnclip.presentation.voiceover.CreateVoiceoverScreen
import com.linn.linnclip.presentation.voiceover.VoiceoverFlowViewModel
import com.linn.linnclip.presentation.voiceover.VoiceoverProcessingScreen
import com.linn.linnclip.presentation.voiceover.VoiceoverResultScreen
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

@Composable
fun AppNavHost(
    container: AppContainer,
    modifier: Modifier = Modifier,
) {
    val navController = rememberNavController()
    val context = LocalContext.current

    // Login state: null session = logged out. Loading until DataStore
    // answers, so the splash never routes to the wrong first screen.
    val sessionState by container.authStore.observeSession()
        .map { session -> if (session != null) SessionState.LoggedIn else SessionState.LoggedOut }
        .collectAsStateWithLifecycle(initialValue = SessionState.Loading)
    val loginNotice by container.loginNotice.collectAsStateWithLifecycle()
    val currentRoute = navController.currentBackStackEntryAsState().value
        ?.destination?.route
    var splashFinished by remember { mutableStateOf(false) }

    // Maintenance: non-null message = ON. Shown as a persistent top
    // banner on main screens (no full-screen block); Home/Editor dim
    // their tools. Checked on Home entry and on banner tap.
    var maintenanceMessage by remember { mutableStateOf<String?>(null) }
    var checkingMaintenance by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val checkMaintenance: () -> Unit = {
        if (!checkingMaintenance) {
            checkingMaintenance = true
            scope.launch {
                try {
                    val status = container.linnClipRepository.getAppStatus()
                    maintenanceMessage = if (status.maintenance) {
                        status.maintenanceMessage.orEmpty()
                    } else {
                        null
                    }
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Exception) {
                    // Keep last known state; never block on a failed check.
                } finally {
                    checkingMaintenance = false
                }
            }
        }
    }
    LaunchedEffect(currentRoute) {
        if (currentRoute == AppRoutes.HOME) checkMaintenance()
    }
    val onMainScreen = currentRoute in setOf(
        AppRoutes.HOME, AppRoutes.EDITOR, AppRoutes.LIBRARY,
        AppRoutes.SETTINGS, AppRoutes.PLANS, AppRoutes.PAYMENT_HISTORY,
        AppRoutes.PRIVACY_POLICY, AppRoutes.FEEDBACK, AppRoutes.DEBUG,
    )

    // After the splash: token present -> Home (first use -> Tutorial
    // once), absent -> Login.
    LaunchedEffect(splashFinished, sessionState) {
        if (!splashFinished || sessionState == SessionState.Loading) return@LaunchedEffect
        if (currentRoute != AppRoutes.SPLASH) return@LaunchedEffect
        val target = when {
            sessionState != SessionState.LoggedIn -> AppRoutes.LOGIN
            !SettingsPrefs.tutorialSeen(context) -> AppRoutes.TUTORIAL
            else -> AppRoutes.HOME
        }
        navController.navigate(target) {
            popUpTo(AppRoutes.SPLASH) { inclusive = true }
        }
    }

    // Logout or a 401 (session cleared) anywhere -> back to Login.
    LaunchedEffect(sessionState, currentRoute) {
        if (sessionState != SessionState.LoggedOut) return@LaunchedEffect
        if (currentRoute == null ||
            currentRoute == AppRoutes.SPLASH ||
            currentRoute == AppRoutes.LOGIN
        ) {
            return@LaunchedEffect
        }
        navController.navigate(AppRoutes.LOGIN) {
            popUpTo(0) { inclusive = true }
            launchSingleTop = true
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        val bannerMessage = maintenanceMessage
        if (bannerMessage != null && onMainScreen) {
            MaintenanceBanner(
                adminMessage = bannerMessage,
                checking = checkingMaintenance,
                onRetry = checkMaintenance,
            )
        }
    NavHost(
        navController = navController,
        startDestination = AppRoutes.SPLASH,
        modifier = Modifier.weight(1f),
    ) {
        composable(AppRoutes.SPLASH) {
            SplashScreen(onContinue = { splashFinished = true })
        }

        composable(AppRoutes.LOGIN) {
            val viewModel: LoginViewModel = viewModel(
                factory = AppViewModelFactories.login(container),
            )
            LoginScreen(
                viewModel = viewModel,
                notice = loginNotice,
                onLoggedIn = {
                    container.loginNotice.value = null
                    // First login ever -> tutorial once, then Home.
                    val target = if (SettingsPrefs.tutorialSeen(context)) {
                        AppRoutes.HOME
                    } else {
                        AppRoutes.TUTORIAL
                    }
                    navController.navigate(target) {
                        popUpTo(AppRoutes.LOGIN) { inclusive = true }
                    }
                },
            )
        }

        composable(AppRoutes.TUTORIAL) {
            TutorialScreen(
                onFinish = {
                    SettingsPrefs.setTutorialSeen(context)
                    navController.navigate(AppRoutes.HOME) {
                        popUpTo(AppRoutes.TUTORIAL) { inclusive = true }
                    }
                },
            )
        }

        // Replay from Settings: finishing returns to Settings.
        composable(AppRoutes.TUTORIAL_REPLAY) {
            TutorialScreen(
                onFinish = { navController.popBackStack() },
            )
        }

        composable(AppRoutes.HOME) {
            val viewModel: HomeViewModel = viewModel(
                factory = AppViewModelFactories.home(container),
            )
            HomeScreen(
                viewModel = viewModel,
                maintenanceMessage = maintenanceMessage,
                onCreateClip = { navController.navigate(AppRoutes.CLIP_GRAPH) },
                onOpenSubtitles = { navController.navigate(AppRoutes.SUBTITLES_GRAPH) },
                onOpenTranslate = { navController.navigate(AppRoutes.TRANSLATE_GRAPH) },
                onOpenVoiceover = { navController.navigate(AppRoutes.VOICEOVER_GRAPH) },
                onOpenSplitter = { navController.navigate(AppRoutes.SPLITTER_GRAPH) },
                onOpenLongToShort = {
                    navController.navigate(AppRoutes.LONG_TO_SHORT_GRAPH)
                },
                onOpenDhamma = { navController.navigate(AppRoutes.DHAMMA_GRAPH) },
                onOpenEditor = { navController.navigateToTab(BottomTab.EDITOR) },
                onOpenLibrary = { navController.navigateToTab(BottomTab.LIBRARY) },
                onOpenSettings = { navController.navigateToTab(BottomTab.SETTINGS) },
                onOpenPlans = { navController.navigate(AppRoutes.PLANS) },
                onOpenRecent = { clipId ->
                    navController.navigate(AppRoutes.libraryPreview(clipId))
                },
            )
        }

        composable(AppRoutes.EDITOR) {
            EditorScreen(
                maintenanceMessage = maintenanceMessage,
                onCreateClip = { navController.navigate(AppRoutes.CLIP_GRAPH) },
                onOpenSubtitles = { navController.navigate(AppRoutes.SUBTITLES_GRAPH) },
                onOpenTranslate = { navController.navigate(AppRoutes.TRANSLATE_GRAPH) },
                onOpenVoiceover = { navController.navigate(AppRoutes.VOICEOVER_GRAPH) },
                onOpenSplitter = { navController.navigate(AppRoutes.SPLITTER_GRAPH) },
                onOpenLongToShort = {
                    navController.navigate(AppRoutes.LONG_TO_SHORT_GRAPH)
                },
                onOpenDhamma = { navController.navigate(AppRoutes.DHAMMA_GRAPH) },
                onSelectTab = { tab -> navController.navigateToTab(tab) },
            )
        }

        composable(AppRoutes.LIBRARY) {
            val viewModel: LibraryViewModel = viewModel(
                factory = AppViewModelFactories.library(container),
            )
            LibraryScreen(
                viewModel = viewModel,
                onSelectTab = { tab -> navController.navigateToTab(tab) },
            )
        }

        composable(
            route = AppRoutes.LIBRARY_PREVIEW,
            arguments = listOf(
                navArgument("clipId") { type = NavType.StringType },
            ),
        ) { entry ->
            val viewModel: LibraryViewModel = viewModel(
                factory = AppViewModelFactories.library(container),
            )
            LibraryScreen(
                viewModel = viewModel,
                onSelectTab = { tab -> navController.navigateToTab(tab) },
                initialPreviewId = entry.arguments?.getString("clipId"),
                onPreviewBack = { navController.popBackStack() },
            )
        }

        composable(AppRoutes.SETTINGS) {
            val viewModel: SettingsViewModel = viewModel(
                factory = AppViewModelFactories.settings(container),
            )
            SettingsScreen(
                viewModel = viewModel,
                onSelectTab = { tab -> navController.navigateToTab(tab) },
                onOpenPlans = { navController.navigate(AppRoutes.PLANS) },
                onOpenPaymentHistory = {
                    navController.navigate(AppRoutes.PAYMENT_HISTORY)
                },
                onOpenPrivacyPolicy = {
                    navController.navigate(AppRoutes.PRIVACY_POLICY)
                },
                onOpenFeedback = {
                    navController.navigate(AppRoutes.FEEDBACK)
                },
                onOpenDebug = {
                    navController.navigate(AppRoutes.DEBUG)
                },
                onOpenTutorial = {
                    navController.navigate(AppRoutes.TUTORIAL_REPLAY)
                },
            )
        }

        composable(AppRoutes.PRIVACY_POLICY) {
            PrivacyPolicyScreen(
                onBack = { navController.popBackStack() },
            )
        }

        composable(AppRoutes.FEEDBACK) {
            val viewModel: SettingsViewModel = viewModel(
                factory = AppViewModelFactories.settings(container),
            )
            FeedbackScreen(
                viewModel = viewModel,
                onBack = { navController.popBackStack() },
            )
        }

        composable(AppRoutes.DEBUG) {
            val viewModel: SettingsViewModel = viewModel(
                factory = AppViewModelFactories.settings(container),
            )
            DebugScreen(
                viewModel = viewModel,
                onBack = { navController.popBackStack() },
            )
        }

        // Plans & credits, reached from the Home pill, Settings rows and
        // the insufficient-credits dialog. Bottom nav stays the four tabs.
        composable(AppRoutes.PLANS) {
            val viewModel: PlansViewModel = viewModel(
                factory = AppViewModelFactories.plans(container),
            )
            PlansScreen(
                viewModel = viewModel,
                selectedTab = BottomTab.HOME,
                onBack = { navController.popBackStack() },
                onSelectTab = { tab -> navController.navigateToTab(tab) },
            )
        }

        composable(AppRoutes.PAYMENT_HISTORY) {
            val viewModel: PlansViewModel = viewModel(
                factory = AppViewModelFactories.plans(container),
            )
            PlansScreen(
                viewModel = viewModel,
                selectedTab = BottomTab.SETTINGS,
                startInHistory = true,
                onBack = { navController.popBackStack() },
                onSelectTab = { tab -> navController.navigateToTab(tab) },
            )
        }

        // The clip flow is one nested graph, so every step shares a single LinnClipFlowViewModel.
        // Settings are chosen before the job is submitted to the backend.
        navigation(
            startDestination = AppRoutes.CLIP_CREATE,
            route = AppRoutes.CLIP_GRAPH,
        ) {
            composable(AppRoutes.CLIP_CREATE) { entry ->
                CreateClipScreen(
                    viewModel = recapFlowViewModel(navController, entry, container),
                    onContinue = { navController.navigate(AppRoutes.CLIP_SETTINGS) },
                    onBack = { navController.popBackStack() },
                )
            }

            composable(AppRoutes.CLIP_SETTINGS) { entry ->
                ClipSettingsScreen(
                    viewModel = recapFlowViewModel(navController, entry, container),
                    onStart = { navController.navigate(AppRoutes.CLIP_PROCESSING) },
                    onBack = { navController.popBackStack() },
                )
            }

            composable(AppRoutes.CLIP_PROCESSING) { entry ->
                ProcessingScreen(
                    viewModel = recapFlowViewModel(navController, entry, container),
                    onDone = {
                        navController.navigate(AppRoutes.CLIP_TRANSCRIPT) {
                            popUpTo(AppRoutes.CLIP_PROCESSING) { inclusive = true }
                        }
                    },
                    onBack = { navController.popBackStack() },
                    onOpenPlans = { navController.navigate(AppRoutes.PLANS) },
                )
            }

            composable(AppRoutes.CLIP_TRANSCRIPT) { entry ->
                TranscriptScreen(
                    viewModel = recapFlowViewModel(navController, entry, container),
                    onContinue = { navController.navigate(AppRoutes.CLIP_PREVIEW) },
                    onBack = { navController.popBackStack() },
                )
            }

            composable(AppRoutes.CLIP_PREVIEW) { entry ->
                ClipPreviewScreen(
                    viewModel = recapFlowViewModel(navController, entry, container),
                    onBack = { navController.popBackStack() },
                    onCreateAnother = {
                        navController.popBackStack(AppRoutes.CLIP_CREATE, false)
                    },
                )
            }
        }

        // The subtitles flow is one nested graph, so every step shares a
        // single SubtitlesFlowViewModel.
        navigation(
            startDestination = AppRoutes.SUBTITLES_CREATE,
            route = AppRoutes.SUBTITLES_GRAPH,
        ) {
            composable(AppRoutes.SUBTITLES_CREATE) { entry ->
                CreateSubtitlesScreen(
                    viewModel = subtitlesFlowViewModel(navController, entry, container),
                    onStart = { navController.navigate(AppRoutes.SUBTITLES_PROCESSING) },
                    onBack = { navController.popBackStack() },
                )
            }

            composable(AppRoutes.SUBTITLES_PROCESSING) { entry ->
                SubtitlesProcessingScreen(
                    viewModel = subtitlesFlowViewModel(navController, entry, container),
                    onDone = {
                        navController.navigate(AppRoutes.SUBTITLES_RESULT) {
                            popUpTo(AppRoutes.SUBTITLES_PROCESSING) { inclusive = true }
                        }
                    },
                    onBack = { navController.popBackStack() },
                    onOpenPlans = { navController.navigate(AppRoutes.PLANS) },
                )
            }

            composable(AppRoutes.SUBTITLES_RESULT) { entry ->
                val goHome: () -> Unit = {
                    navController.navigate(AppRoutes.HOME) {
                        popUpTo(AppRoutes.HOME) { inclusive = false }
                        launchSingleTop = true
                    }
                }
                SubtitlesResultScreen(
                    viewModel = subtitlesFlowViewModel(navController, entry, container),
                    onDone = goHome,
                    onBack = goHome,
                )
            }
        }

        // The translate flow is one nested graph, so every step shares a
        // single TranslateFlowViewModel.
        navigation(
            startDestination = AppRoutes.TRANSLATE_CREATE,
            route = AppRoutes.TRANSLATE_GRAPH,
        ) {
            composable(AppRoutes.TRANSLATE_CREATE) { entry ->
                CreateTranslateScreen(
                    viewModel = translateFlowViewModel(navController, entry, container),
                    onStart = { navController.navigate(AppRoutes.TRANSLATE_PROCESSING) },
                    onBack = { navController.popBackStack() },
                )
            }

            composable(AppRoutes.TRANSLATE_PROCESSING) { entry ->
                TranslateProcessingScreen(
                    viewModel = translateFlowViewModel(navController, entry, container),
                    onDone = {
                        navController.navigate(AppRoutes.TRANSLATE_RESULT) {
                            popUpTo(AppRoutes.TRANSLATE_PROCESSING) { inclusive = true }
                        }
                    },
                    onBack = { navController.popBackStack() },
                    onOpenPlans = { navController.navigate(AppRoutes.PLANS) },
                )
            }

            composable(AppRoutes.TRANSLATE_RESULT) { entry ->
                val goHome: () -> Unit = {
                    navController.navigate(AppRoutes.HOME) {
                        popUpTo(AppRoutes.HOME) { inclusive = false }
                        launchSingleTop = true
                    }
                }
                TranslateResultScreen(
                    viewModel = translateFlowViewModel(navController, entry, container),
                    onDone = goHome,
                    onBack = goHome,
                )
            }
        }

        // The voiceover flow is one nested graph, so every step shares a
        // single VoiceoverFlowViewModel.
        navigation(
            startDestination = AppRoutes.VOICEOVER_CREATE,
            route = AppRoutes.VOICEOVER_GRAPH,
        ) {
            composable(AppRoutes.VOICEOVER_CREATE) { entry ->
                CreateVoiceoverScreen(
                    viewModel = voiceoverFlowViewModel(navController, entry, container),
                    onStart = { navController.navigate(AppRoutes.VOICEOVER_PROCESSING) },
                    onBack = { navController.popBackStack() },
                )
            }

            composable(AppRoutes.VOICEOVER_PROCESSING) { entry ->
                VoiceoverProcessingScreen(
                    viewModel = voiceoverFlowViewModel(navController, entry, container),
                    onDone = {
                        navController.navigate(AppRoutes.VOICEOVER_RESULT) {
                            popUpTo(AppRoutes.VOICEOVER_PROCESSING) { inclusive = true }
                        }
                    },
                    onBack = { navController.popBackStack() },
                    onOpenPlans = { navController.navigate(AppRoutes.PLANS) },
                )
            }

            composable(AppRoutes.VOICEOVER_RESULT) { entry ->
                val viewModel = voiceoverFlowViewModel(navController, entry, container)
                val goHome: () -> Unit = {
                    navController.navigate(AppRoutes.HOME) {
                        popUpTo(AppRoutes.HOME) { inclusive = false }
                        launchSingleTop = true
                    }
                }
                VoiceoverResultScreen(
                    viewModel = viewModel,
                    onCreateAnother = {
                        // Processing was popped on the way here, so the
                        // create step is still under the result; return
                        // to it with a cleared source/script.
                        viewModel.resetForCreateAnother()
                        navController.popBackStack(AppRoutes.VOICEOVER_CREATE, false)
                    },
                    onDone = goHome,
                    onBack = goHome,
                )
            }
        }

        // The splitter flow is one nested graph, so every step shares a
        // single SplitterFlowViewModel.
        navigation(
            startDestination = AppRoutes.SPLITTER_CREATE,
            route = AppRoutes.SPLITTER_GRAPH,
        ) {
            composable(AppRoutes.SPLITTER_CREATE) { entry ->
                CreateSplitterScreen(
                    viewModel = splitterFlowViewModel(navController, entry, container),
                    onStart = { navController.navigate(AppRoutes.SPLITTER_PROCESSING) },
                    onBack = { navController.popBackStack() },
                )
            }

            composable(AppRoutes.SPLITTER_PROCESSING) { entry ->
                SplitterProcessingScreen(
                    viewModel = splitterFlowViewModel(navController, entry, container),
                    onDone = {
                        navController.navigate(AppRoutes.SPLITTER_RESULT) {
                            popUpTo(AppRoutes.SPLITTER_PROCESSING) { inclusive = true }
                        }
                    },
                    onBack = { navController.popBackStack() },
                    onOpenPlans = { navController.navigate(AppRoutes.PLANS) },
                )
            }

            composable(AppRoutes.SPLITTER_RESULT) { entry ->
                val viewModel = splitterFlowViewModel(navController, entry, container)
                val goHome: () -> Unit = {
                    navController.navigate(AppRoutes.HOME) {
                        popUpTo(AppRoutes.HOME) { inclusive = false }
                        launchSingleTop = true
                    }
                }
                SplitterResultScreen(
                    viewModel = viewModel,
                    onCreateAnother = {
                        viewModel.resetForCreateAnother()
                        navController.popBackStack(AppRoutes.SPLITTER_CREATE, false)
                    },
                    onDone = goHome,
                    onBack = goHome,
                )
            }
        }

        // The long-to-short flow is one nested graph, so every step
        // shares a single LongToShortFlowViewModel.
        navigation(
            startDestination = AppRoutes.LONG_TO_SHORT_CREATE,
            route = AppRoutes.LONG_TO_SHORT_GRAPH,
        ) {
            composable(AppRoutes.LONG_TO_SHORT_CREATE) { entry ->
                CreateLongToShortScreen(
                    viewModel = longToShortFlowViewModel(navController, entry, container),
                    onStart = {
                        navController.navigate(AppRoutes.LONG_TO_SHORT_PROCESSING)
                    },
                    onBack = { navController.popBackStack() },
                )
            }

            composable(AppRoutes.LONG_TO_SHORT_PROCESSING) { entry ->
                LongToShortProcessingScreen(
                    viewModel = longToShortFlowViewModel(navController, entry, container),
                    onDone = {
                        navController.navigate(AppRoutes.LONG_TO_SHORT_RESULT) {
                            popUpTo(AppRoutes.LONG_TO_SHORT_PROCESSING) {
                                inclusive = true
                            }
                        }
                    },
                    onBack = { navController.popBackStack() },
                    onOpenPlans = { navController.navigate(AppRoutes.PLANS) },
                )
            }

            composable(AppRoutes.LONG_TO_SHORT_RESULT) { entry ->
                val viewModel = longToShortFlowViewModel(navController, entry, container)
                val goHome: () -> Unit = {
                    navController.navigate(AppRoutes.HOME) {
                        popUpTo(AppRoutes.HOME) { inclusive = false }
                        launchSingleTop = true
                    }
                }
                LongToShortResultScreen(
                    viewModel = viewModel,
                    onCreateAnother = {
                        viewModel.resetForCreateAnother()
                        navController.popBackStack(AppRoutes.LONG_TO_SHORT_CREATE, false)
                    },
                    onDone = goHome,
                    onBack = goHome,
                )
            }
        }

        // The Dhamma Studio flow is one nested graph, so every step
        // shares a single DhammaFlowViewModel.
        navigation(
            startDestination = AppRoutes.DHAMMA_CREATE,
            route = AppRoutes.DHAMMA_GRAPH,
        ) {
            composable(AppRoutes.DHAMMA_CREATE) { entry ->
                CreateDhammaScreen(
                    viewModel = dhammaFlowViewModel(navController, entry, container),
                    onStart = { navController.navigate(AppRoutes.DHAMMA_PROCESSING) },
                    onBack = { navController.popBackStack() },
                )
            }

            composable(AppRoutes.DHAMMA_PROCESSING) { entry ->
                DhammaProcessingScreen(
                    viewModel = dhammaFlowViewModel(navController, entry, container),
                    onDone = {
                        navController.navigate(AppRoutes.DHAMMA_RESULT) {
                            popUpTo(AppRoutes.DHAMMA_PROCESSING) { inclusive = true }
                        }
                    },
                    onBack = { navController.popBackStack() },
                    onOpenPlans = { navController.navigate(AppRoutes.PLANS) },
                )
            }

            composable(AppRoutes.DHAMMA_RESULT) { entry ->
                val viewModel = dhammaFlowViewModel(navController, entry, container)
                val goHome: () -> Unit = {
                    navController.navigate(AppRoutes.HOME) {
                        popUpTo(AppRoutes.HOME) { inclusive = false }
                        launchSingleTop = true
                    }
                }
                DhammaResultScreen(
                    viewModel = viewModel,
                    onCreateAnother = {
                        viewModel.resetForCreateAnother()
                        navController.popBackStack(AppRoutes.DHAMMA_CREATE, false)
                    },
                    onDone = goHome,
                    onBack = goHome,
                )
            }
        }
    }
    }
}

/** Moves to a bottom-bar tab. Tabs share one back stack entry for Home, so they never stack. */
private fun NavHostController.navigateToTab(tab: BottomTab) {
    val route = when (tab) {
        BottomTab.HOME -> AppRoutes.HOME
        BottomTab.EDITOR -> AppRoutes.EDITOR
        BottomTab.LIBRARY -> AppRoutes.LIBRARY
        BottomTab.SETTINGS -> AppRoutes.SETTINGS
    }
    navigate(route) {
        popUpTo(AppRoutes.HOME) { inclusive = false }
        launchSingleTop = true
    }
}

/** Returns the flow ViewModel owned by the clip graph, so every step sees the same state. */
@Composable
private fun recapFlowViewModel(
    navController: NavHostController,
    entry: NavBackStackEntry,
    container: AppContainer,
): LinnClipFlowViewModel {
    val graphEntry = remember(entry) { navController.getBackStackEntry(AppRoutes.CLIP_GRAPH) }
    return viewModel(
        viewModelStoreOwner = graphEntry,
        factory = AppViewModelFactories.recapFlow(container),
    )
}

/** Returns the flow ViewModel owned by the subtitles graph, so every step sees the same state. */
@Composable
private fun subtitlesFlowViewModel(
    navController: NavHostController,
    entry: NavBackStackEntry,
    container: AppContainer,
): SubtitlesFlowViewModel {
    val graphEntry = remember(entry) {
        navController.getBackStackEntry(AppRoutes.SUBTITLES_GRAPH)
    }
    return viewModel(
        viewModelStoreOwner = graphEntry,
        factory = AppViewModelFactories.subtitlesFlow(container),
    )
}

/** Returns the flow ViewModel owned by the translate graph, so every step sees the same state. */
@Composable
private fun translateFlowViewModel(
    navController: NavHostController,
    entry: NavBackStackEntry,
    container: AppContainer,
): TranslateFlowViewModel {
    val graphEntry = remember(entry) {
        navController.getBackStackEntry(AppRoutes.TRANSLATE_GRAPH)
    }
    return viewModel(
        viewModelStoreOwner = graphEntry,
        factory = AppViewModelFactories.translateFlow(container),
    )
}

/** Returns the flow ViewModel owned by the voiceover graph, so every step sees the same state. */
@Composable
private fun voiceoverFlowViewModel(
    navController: NavHostController,
    entry: NavBackStackEntry,
    container: AppContainer,
): VoiceoverFlowViewModel {
    val graphEntry = remember(entry) {
        navController.getBackStackEntry(AppRoutes.VOICEOVER_GRAPH)
    }
    return viewModel(
        viewModelStoreOwner = graphEntry,
        factory = AppViewModelFactories.voiceoverFlow(container),
    )
}

/** Whether a login session exists; [Loading] until DataStore answers. */
private enum class SessionState { Loading, LoggedIn, LoggedOut }

/** Returns the flow ViewModel owned by the splitter graph. */
@Composable
private fun splitterFlowViewModel(
    navController: NavHostController,
    entry: NavBackStackEntry,
    container: AppContainer,
): SplitterFlowViewModel {
    val graphEntry = remember(entry) {
        navController.getBackStackEntry(AppRoutes.SPLITTER_GRAPH)
    }
    return viewModel(
        viewModelStoreOwner = graphEntry,
        factory = AppViewModelFactories.splitterFlow(container),
    )
}

/** Returns the flow ViewModel owned by the long-to-short graph. */
@Composable
private fun longToShortFlowViewModel(
    navController: NavHostController,
    entry: NavBackStackEntry,
    container: AppContainer,
): LongToShortFlowViewModel {
    val graphEntry = remember(entry) {
        navController.getBackStackEntry(AppRoutes.LONG_TO_SHORT_GRAPH)
    }
    return viewModel(
        viewModelStoreOwner = graphEntry,
        factory = AppViewModelFactories.longToShortFlow(container),
    )
}

/** Returns the flow ViewModel owned by the Dhamma Studio graph. */
@Composable
private fun dhammaFlowViewModel(
    navController: NavHostController,
    entry: NavBackStackEntry,
    container: AppContainer,
): DhammaFlowViewModel {
    val graphEntry = remember(entry) {
        navController.getBackStackEntry(AppRoutes.DHAMMA_GRAPH)
    }
    return viewModel(
        viewModelStoreOwner = graphEntry,
        factory = AppViewModelFactories.dhammaFlow(container),
    )
}
