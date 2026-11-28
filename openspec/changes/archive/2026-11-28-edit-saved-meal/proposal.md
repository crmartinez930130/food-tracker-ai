# Proposal

## Why

To fix a saved meal today the user has to delete it and log it again, which loses its time and favorite state. The backend and the app's API client already support editing a meal, but no screen uses them (issue #124).

## What Changes

- Tapping a meal on Home or in a day's detail opens an edit screen with the meal's current foods, type and notes, laid out like the review screen.
- In it the user can change each food's name, grams, calories and macros, remove foods, add foods by hand, change the meal type and change the notes. Saving updates the meal in place (same id, time and favorite state), and Home, History and Summary show the new totals.
- Removing every food offers to delete the meal instead of saving an empty one.
- Leaving with unsaved changes asks before discarding them, like the review screen.
- Meals still waiting in the offline queue can't be edited. A failed save (for example, offline) shows an error and keeps the edits on screen.
- The review screen of a new meal also gets the "add a food by hand" action.
- Version bump to 0.4.0 (MINOR).
- Out of scope: changing the meal's time, and editing from the Wear OS app (the watch picks up the edited totals on its next refresh).

## Capabilities

### New Capabilities

_None._

### Modified Capabilities

- `meal-tracking`: a new requirement for editing a saved meal from the app (entry point, what can change, empty meal, unsaved changes, pending and failed saves).
- `meal-capture`: the review screen lets the user add a food by hand.
- `daily-dashboard`: Home's meal list lets the user open a meal to edit it, and its totals follow the edit.
- `meal-history`: the day detail lets the user edit meals too.

## Impact

- App only; no backend change (`PATCH /api/meals/:id` already replaces items, type and notes and recomputes totals). Backend tests for the PATCH get extended if a case is missing (clearing notes, empty items list).
- Shared Kotlin: the update request must be able to send `notes: null` to clear notes (today `UpdateMealRequest` drops null fields).
- App: `ReviewScreen.kt` (edit mode, add food), `AppState.kt` / `App.kt` / `ScreenTransitions.kt` (new edit screen), `home/DayContent.kt` (tap to edit), strings es/en.
- Version files: `version.properties`, `backend/package.json`, `backend/package-lock.json`.
