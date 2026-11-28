package com.foodtracker.app

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.unit.IntOffset
import com.foodtracker.app.data.FoodTrackerApiClient
import com.foodtracker.app.data.cache.CacheDatabase
import com.foodtracker.app.data.cache.CapturePhotoStore
import com.foodtracker.app.data.cache.CaptureQueueRepository
import com.foodtracker.app.data.cache.DayRepository
import com.foodtracker.app.data.cache.FavoritesRepository
import com.foodtracker.app.data.cache.OutboxRepository
import com.foodtracker.app.data.cache.SnapshotRepository
import com.foodtracker.app.data.createHttpClient
import com.foodtracker.app.ui.AppState
import com.foodtracker.app.ui.CaptureScreen
import com.foodtracker.app.ui.GoalsScreen
import com.foodtracker.app.ui.MainScreen
import com.foodtracker.app.ui.ReviewCapture
import com.foodtracker.app.ui.ReviewMode
import com.foodtracker.app.ui.ReviewScreen
import com.foodtracker.app.ui.Screen
import com.foodtracker.app.ui.TransitionDirection
import com.foodtracker.app.ui.components.DesignSampleScreen
import com.foodtracker.app.ui.components.LocalReduceMotion
import com.foodtracker.app.ui.history.DayDetailScreen
import com.foodtracker.app.ui.reminders.RemindersScreen
import com.foodtracker.app.ui.settings.AppEnvironment
import com.foodtracker.app.ui.settings.AppPreferences
import com.foodtracker.app.ui.settings.SettingsScreen
import com.foodtracker.app.ui.settings.deviceLanguage
import com.foodtracker.app.ui.settings.resolveDarkTheme
import com.foodtracker.app.ui.settings.resolveLanguage
import com.foodtracker.app.ui.systemAnimationsDisabled
import com.foodtracker.app.ui.theme.FoodTrackerTheme
import com.foodtracker.app.ui.transitionDirection
import kotlinx.coroutines.launch

/**
 * [database] is the platform's local database: the days already seen (offline-cache) and what waits
 * to be sent (offline-queue); [capturePhotos] keeps the photos of captures waiting for analysis.
 * [requestSync] asks the platform to send the queue and analyze captures in the background.
 * [openCaptureRequests] is bumped by the platform each time a meal reminder is tapped; every new
 * value asks to open Capture (see AppState.openCaptureFromReminder).
 */
@Composable
fun App(
    database: CacheDatabase,
    capturePhotos: CapturePhotoStore,
    requestSync: () -> Unit,
    preferences: AppPreferences = AppPreferences(),
    onPreferencesChange: (AppPreferences) -> Unit = {},
    openCaptureRequests: Int = 0,
) {
    val apiClient = remember { FoodTrackerApiClient(createHttpClient()) }
    val dayRepository = remember(database) { DayRepository(apiClient, database.dayCacheDao()) }
    val captureRepository = remember(database) {
        CaptureQueueRepository(apiClient, database.captureDao(), capturePhotos, requestSync)
    }
    val snapshotRepository = remember(database) { SnapshotRepository(database.snapshotDao()) }
    val favoritesRepository = remember(database) { FavoritesRepository(apiClient, database.favoritesCacheDao()) }
    val outboxRepository = remember(database) {
        OutboxRepository(apiClient, database.outboxDao(), database.dayCacheDao(), requestSync)
    }
    // Outside AppEnvironment's language key, so switching language keeps the current screen.
    val appState = remember { AppState() }
    // Outlives the screens: completing a reviewed capture must finish after Review is gone.
    val appScope = rememberCoroutineScope()
    val language = resolveLanguage(preferences.language, deviceLanguage())
    val darkTheme = resolveDarkTheme(preferences.theme, isSystemInDarkTheme())

    LaunchedEffect(openCaptureRequests) {
        if (openCaptureRequests > 0) appState.openCaptureFromReminder()
    }

    AppEnvironment(language) {
        FoodTrackerTheme(darkTheme = darkTheme) {
            val reduceMotion = systemAnimationsDisabled()
            CompositionLocalProvider(LocalReduceMotion provides reduceMotion) {
                // Keyed by screen type, so a tab change inside Main isn't a screen transition.
                AnimatedContent(
                    targetState = appState.screen,
                    contentKey = { it::class },
                    transitionSpec = { screenTransition(reduceMotion) },
                    label = "screen",
                ) { screen ->
                    when (screen) {
                        is Screen.Capture -> CaptureScreen(
                            apiClient = apiClient,
                            favoritesRepository = favoritesRepository,
                            captureRepository = captureRepository,
                            onAnalyzed = { analysis -> appState.openReview(analysis) },
                            onKept = { appState.openMain() },
                            onCancel = { appState.openMain() },
                        )

                        is Screen.Review -> {
                            // Captured on entry: leaving clears pendingAnalysis, and Review must keep its
                            // content while it animates out.
                            val analysis = remember { appState.pendingAnalysis }
                            val capture = remember { appState.pendingCapture }
                            if (analysis != null) {
                                ReviewScreen(
                                    mode = remember { ReviewMode.New(analysis, occurredAt = capture?.capturedAt, clientId = capture?.clientId) },
                                    outbox = outboxRepository,
                                    apiClient = apiClient,
                                    onSaved = {
                                        // Saved or queued as a meal: the capture and its photo aren't needed anymore.
                                        capture?.let { appScope.launch { captureRepository.complete(it.id) } }
                                        appState.openMain()
                                    },
                                    onCancel = { appState.openMain() },
                                )
                            }
                        }

                        is Screen.EditMeal -> ReviewScreen(
                            mode = remember(screen.meal) { ReviewMode.Edit(screen.meal) },
                            outbox = outboxRepository,
                            apiClient = apiClient,
                            onSaved = { appState.closeEditMeal() },
                            onCancel = { appState.closeEditMeal() },
                        )

                        is Screen.Goals -> GoalsScreen(
                            apiClient = apiClient,
                            onBack = { appState.closeGoals() },
                        )

                        is Screen.DayDetail -> DayDetailScreen(
                            apiClient = apiClient,
                            dayRepository = dayRepository,
                            outbox = outboxRepository,
                            captureRepository = captureRepository,
                            onReviewCapture = { analysis, capture -> appState.openReview(analysis, capture) },
                            onEditMeal = { appState.openEditMeal(it) },
                            date = screen.date,
                            onBack = { appState.closeDayDetail() },
                            onEditGoal = { appState.openGoals() },
                        )

                        is Screen.Settings -> SettingsScreen(
                            preferences = preferences,
                            onPreferencesChange = onPreferencesChange,
                            onOpenReminders = { appState.openReminders() },
                            onOpenDesignSample = { appState.openDesignSample() },
                            onBack = { appState.openMain() },
                        )

                        is Screen.DesignSample -> DesignSampleScreen(onBack = { appState.openSettings() })

                        is Screen.Reminders -> RemindersScreen(onBack = { appState.openSettings() })

                        is Screen.Main -> MainScreen(
                            tab = screen.tab,
                            onTabChange = { appState.selectMainTab(it) },
                            apiClient = apiClient,
                            dayRepository = dayRepository,
                            outbox = outboxRepository,
                            captureRepository = captureRepository,
                            onReviewCapture = { analysis, capture -> appState.openReview(analysis, capture) },
                            onEditMeal = { appState.openEditMeal(it) },
                            snapshots = snapshotRepository,
                            historyMonth = appState.historyMonth,
                            onHistoryMonthChange = { appState.historyMonth = it },
                            summaryView = appState.summaryView,
                            onSummaryViewChange = { appState.summaryView = it },
                            onOpenDay = { appState.openDayDetail(it) },
                            onStartCapture = { appState.openCapture() },
                            onEditGoal = { appState.openGoals() },
                            onOpenSettings = { appState.openSettings() },
                        )
                    }
                }
            }
        }
    }
}

/**
 * Deeper screens slide in from the right over a fade, going back slides them out to the right,
 * and screens at the same depth cross-fade. Instant under reduce motion.
 */
private fun AnimatedContentTransitionScope<Screen>.screenTransition(reduceMotion: Boolean): ContentTransform {
    if (reduceMotion) return EnterTransition.None togetherWith ExitTransition.None
    val slide = spring(stiffness = Spring.StiffnessMediumLow, visibilityThreshold = IntOffset.VisibilityThreshold)
    val fade = tween<Float>(durationMillis = 220)
    return when (transitionDirection(initialState, targetState)) {
        TransitionDirection.FORWARD ->
            (slideInHorizontally(slide) { it / 3 } + fadeIn(fade)) togetherWith (slideOutHorizontally(slide) { -it / 8 } + fadeOut(fade))
        // The leaving (deeper) screen stays on top while it slides away.
        TransitionDirection.BACK ->
            ((slideInHorizontally(slide) { -it / 8 } + fadeIn(fade)) togetherWith (slideOutHorizontally(slide) { it / 3 } + fadeOut(fade)))
                .apply { targetContentZIndex = -1f }
        TransitionDirection.FADE -> fadeIn(fade) togetherWith fadeOut(fade)
    }
}
