# Tasks

## 1. Shared model and backend coverage

- [x] 1.1 Add `EditMealRequest(items, mealType, notes)` with `notes` always encoded and `FoodTrackerApiClient.editMeal(id, request)`; verify with a `FoodTrackerApiClientTest` case that the PATCH body contains `"notes":null` when notes are cleared and all three fields otherwise.
- [x] 1.2 Check backend `PATCH /api/meals/:id` tests cover `notes: null` clearing notes, replacing items with a hand-added one and changing `mealType`; add the missing cases and run `npm test` in `backend/`.

## 2. Review screen: add food by hand

- [x] 2.1 Add the "Agregar alimento" action (empty card, high confidence, scrolls to it) and the blank-name check that blocks save and marks the field; extract the validation (`firstBlankItemIndex` or similar) as a pure function with a unit test in `commonTest`.
- [x] 2.2 Add the strings in es/en (`review_add_food`, `review_name_required`) and verify the new-meal flow still saves on the emulator with an added food included in the total.

## 3. Review screen: edit mode

- [x] 3.1 Introduce `ReviewMode` (`New` / `Edit`) and route `ReviewScreen`'s initial state, title, type preselection and save action through it; existing callers pass `New` and keep their behavior (verify the existing `commonTest` suite and a new capture on the emulator).
- [x] 3.2 Implement dirty tracking (pure `hasUnsavedChanges(initial, current)` with unit tests) and ask-before-discard only when dirty in edit mode; extend `reviewBackAction`'s tests for the edit case.
- [x] 3.3 Implement edit save via `editMeal` with error text on failure (screen stays open), and the empty-meal delete pill with confirmation dialog via `deleteMeal`; strings es/en (`edit_meal_title`, `edit_delete_meal`, `edit_delete_confirm_*`, `error_update_meal`).

## 4. Navigation and entry point

- [x] 4.1 Add `Screen.EditMeal(meal, returnTo)`, `AppState.openEditMeal` / `closeEditMeal`, depth 2 in `screenDepth`, and wire it in `App.kt`; cover with `AppStateTest` (returns to Home and to a DayDetail that still returns to History) and `MotionRulesTest`/transition tests.
- [x] 4.2 Make `MealRow`'s content clickable for saved meals only (not pending), passing an `onEditMeal` callback through `DayContent`, `HomeScreen`/`MainScreen` and `DayDetailScreen`; verify a pending row isn't clickable on the emulator.

## 5. Version and docs

- [x] 5.1 Bump to 0.4.0 in `version.properties`, `backend/package.json` and `backend/package-lock.json`; verify Options shows 0.4.0.
- [x] 5.2 Update README's feature list (if it lists meal actions) to mention editing meals.

## 6. Integration check

- [x] 6.1 On the Pixel_9 emulator against the local backend: edit today's meal (change calories, remove a food, add one, change type) and see Home's groups and totals update; edit a past day's meal from History and see the calendar status update and back go History → same month; remove all foods and delete; back with and without changes; save with the backend stopped shows an error and keeps the edits.
- [x] 6.2 Run the full test suites: `./gradlew :composeApp:testDebugUnitTest :shared:allTests` (or the project's usual task) and `npm test` in `backend/`.
