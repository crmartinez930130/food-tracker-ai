package com.foodtracker.app.ui

import com.foodtracker.app.data.MealAnalysis
import com.foodtracker.app.data.MealEntry
import com.foodtracker.app.ui.summary.SummaryPeriod
import com.foodtracker.app.ui.summary.SummaryView
import kotlin.test.Test
import kotlin.test.assertEquals

class AppStateTest {

    private val analysis = MealAnalysis(
        items = emptyList(),
        totalCalories = 0.0,
        totalProteinGrams = 0.0,
        totalFatGrams = 0.0,
        totalCarbsGrams = 0.0,
    )

    @Test
    fun `a reminder tap opens capture from Main, Goals and Reminders`() {
        for (open in listOf<AppState.() -> Unit>({ openMain(MainTab.SUMMARY) }, { openGoals() }, { openSettings() }, { openReminders() }, { openDesignSample() }, { openDayDetail("2026-10-12") })) {
            val state = AppState().apply(open)

            state.openCaptureFromReminder()

            assertEquals(Screen.Capture, state.screen)
        }
    }

    @Test
    fun `a reminder tap while capturing stays on capture`() {
        val state = AppState().apply { openCapture() }

        state.openCaptureFromReminder()

        assertEquals(Screen.Capture, state.screen)
    }

    @Test
    fun `a reminder tap while reviewing keeps the review and its analysis`() {
        val state = AppState().apply { openReview(analysis) }

        state.openCaptureFromReminder()

        assertEquals(Screen.Review, state.screen)
        assertEquals(analysis, state.pendingAnalysis)
    }

    @Test
    fun `options leads to reminders and back to options`() {
        val state = AppState()

        state.openSettings()
        assertEquals(Screen.Settings, state.screen)
        state.openReminders()
        assertEquals(Screen.Reminders, state.screen)
        state.openSettings()
        assertEquals(Screen.Settings, state.screen)
    }

    @Test
    fun `a day opened from History goes back to History`() {
        val state = AppState().apply { openMain(MainTab.HOME); selectMainTab(MainTab.HISTORY) }

        state.openDayDetail("2026-10-12")
        assertEquals(Screen.DayDetail("2026-10-12", returnTo = Screen.Main(MainTab.HISTORY)), state.screen)
        state.closeDayDetail()

        assertEquals(Screen.Main(MainTab.HISTORY), state.screen)
    }

    @Test
    fun `goals opened from a day's detail goes back to that detail`() {
        val state = AppState().apply { openMain(MainTab.HISTORY); openDayDetail("2026-10-12") }
        val detail = state.screen

        state.openGoals()
        state.closeGoals()

        assertEquals(detail, state.screen)
        state.closeDayDetail()
        assertEquals(Screen.Main(MainTab.HISTORY), state.screen)
    }

    @Test
    fun `goals opened from Home goes back to Home`() {
        val state = AppState()

        state.openGoals()
        state.closeGoals()

        assertEquals(Screen.Main(MainTab.HOME), state.screen)
    }

    @Test
    fun `a day opened from Summary goes back to Summary with the same view`() {
        val view = SummaryView(SummaryPeriod.MONTH, endDate = "2026-09-13")
        val state = AppState().apply { openMain(MainTab.SUMMARY); summaryView = view }

        state.openDayDetail("2026-09-10")
        state.closeDayDetail()

        assertEquals(Screen.Main(MainTab.SUMMARY), state.screen)
        assertEquals(view, state.summaryView)
    }

    @Test
    fun `review opened from a kept capture carries it until leaving`() {
        val analysis = MealAnalysis(items = emptyList(), totalCalories = 0.0, totalProteinGrams = 0.0, totalFatGrams = 0.0, totalCarbsGrams = 0.0)
        val capture = ReviewCapture(id = 3, capturedAt = "2026-03-05T16:05:00Z", clientId = "c3")
        val state = AppState().apply { openReview(analysis, capture) }

        assertEquals(capture, state.pendingCapture)

        state.openMain()

        assertEquals(null, state.pendingCapture)
        assertEquals(null, state.pendingAnalysis)
    }

    @Test
    fun `review opened from Capture has no capture`() {
        val analysis = MealAnalysis(items = emptyList(), totalCalories = 0.0, totalProteinGrams = 0.0, totalFatGrams = 0.0, totalCarbsGrams = 0.0)

        assertEquals(null, AppState().apply { openReview(analysis) }.pendingCapture)
    }

    private val meal = MealEntry(
        id = 9,
        occurredAt = "2026-10-12T12:00:00.000Z",
        createdAt = "2026-10-12T12:00:01.000Z",
        items = emptyList(),
        totalCalories = 0.0,
        totalProteinGrams = 0.0,
        totalFatGrams = 0.0,
        totalCarbsGrams = 0.0,
    )

    @Test
    fun `a meal edited from Home goes back to Home`() {
        val state = AppState()

        state.openEditMeal(meal)
        assertEquals(Screen.EditMeal(meal, returnTo = Screen.Main()), state.screen)
        state.closeEditMeal()

        assertEquals(Screen.Main(), state.screen)
    }

    @Test
    fun `a meal edited from a day's detail goes back to it, and the detail still goes back to History`() {
        val state = AppState().apply { openMain(MainTab.HISTORY); openDayDetail("2026-10-12") }

        state.openEditMeal(meal)
        state.closeEditMeal()
        assertEquals(Screen.DayDetail("2026-10-12", returnTo = Screen.Main(MainTab.HISTORY)), state.screen)
        state.closeDayDetail()

        assertEquals(Screen.Main(MainTab.HISTORY), state.screen)
    }

    @Test
    fun `a reminder tap while editing a meal keeps the edit`() {
        val state = AppState().apply { openEditMeal(meal) }

        state.openCaptureFromReminder()

        assertEquals(Screen.EditMeal(meal, returnTo = Screen.Main()), state.screen)
    }
}
