# Design

## Context

See proposal.md for motivation. Current state that shapes the approach:

- `PATCH /api/meals/:id` (`backend/src/routes/meals.ts`) takes optional `items`, `notes` (nullable), `mealType` (nullable), `occurredAt` and `isFavorite`. When `items` is sent it replaces all of them and recomputes the totals; omitted fields keep their value.
- The shared `FoodTrackerApiClient.updateMeal(id, UpdateMealRequest)` exists, but `UpdateMealRequest` never encodes null fields (`@EncodeDefault(NEVER)`), so it can't clear the notes.
- `ReviewScreen` already edits a list of foods (`EditableItemState`), removes foods, picks the type, edits notes, shows the live total and the fixed save pill, and asks before discarding. It only creates meals (through `OutboxRepository.saveMeal`).
- Navigation is a hand-rolled `AppState.screen` (`Screen` sealed interface) with `screenDepth` driving the slide direction. `DayDetail` already carries a `returnTo`.
- `DayContent` (shared by Home and the day detail) re-runs `dayRepository.refresh(date)` whenever it enters composition, so coming back from another screen reloads the day and the cache.

## Goals / Non-Goals

**Goals:**
- One editing UI for new and saved meals, so both keep the same look and behavior.
- Edits go straight to the backend and the day refreshes on return.

**Non-Goals:**
- Offline edits (queuing a PATCH in the outbox). Editing needs the backend; a failure keeps the screen open.
- Editing a meal's time or its photos.
- Wear OS changes.

## Decisions

1. **Reuse `ReviewScreen` with a mode instead of a new screen.** A `ReviewMode` (sealed: `New(occurredAt, clientId)` / `Edit(meal: MealEntry)`) decides the initial state, the title ("Revisar comida" / "Editar comida"), the type preselection (suggested by time for new, the meal's own type for edit; an untagged meal starts with nothing selected) and what save does (`outbox.saveMeal` vs. `apiClient.updateMeal`). Alternative: a separate `EditMealScreen` — rejected, it would duplicate the item cards, total card and save pill and drift over time.

2. **New `Screen.EditMeal(meal: MealEntry, returnTo: Screen)`**, opened by `AppState.openEditMeal(meal)` from the current screen (Main on Home, or `DayDetail`), closed by `closeEditMeal()` which restores `returnTo`. Depth 2, like Review: deeper than both Main (0) and DayDetail (1), so it slides in from either and back slides it out. Passing the whole `MealEntry` avoids a fetch and a loading state; the data is what the user just saw. Alternative: pass only the id and `getMeal` — rejected for the extra round trip.

3. **Tap the meal row to edit.** `MealRow`'s text column becomes clickable (with ripple and a "Editar" content description); the star and delete buttons stay. Pending rows aren't clickable. Alternative: a third pencil icon — rejected, the row is already busy and tapping the row is the expected pattern.

4. **Dirty tracking by value.** The screen keeps the initial `(items, mealType, notes)` snapshot and compares it with the current one (`toMealItem()` list, type, trimmed notes). Back/close asks only when they differ. For new meals the review keeps asking always, as today (an unsaved analysis is always worth confirming).

5. **Edit sends a full replacement.** The PATCH sends `items`, `mealType` and `notes` every time (not a diff). For clearing notes, a dedicated `EditMealRequest` in the shared models encodes `notes` always (null clears it), keeping `UpdateMealRequest`'s omit-null behavior for `setFavorite`. Alternative: send `""` — rejected, it would store an empty string instead of no notes.

6. **Empty meal → delete.** With zero foods in edit mode the pill becomes "Eliminar comida" (error colors) and opens a confirmation dialog; confirming calls `apiClient.deleteMeal` and closes. In new-meal mode zero foods keeps today's behavior (the save stays available as before, nothing changes there).

7. **Add a food by hand.** A "+ Agregar alimento" button after the food cards appends an `EditableItemState` with empty name, zeros as blank fields and `confidence = HIGH`, and scrolls to it. Save is blocked while any name is blank: the field shows a "Requerido" supporting text in error and the list scrolls to the first one. This lives in the shared screen, so both modes get it.

## Risks / Trade-offs

- [The `MealEntry` passed in is stale if the meal changed elsewhere (another device, the MCP is read-only so only the app writes)] → acceptable for a single user; the PATCH replaces items with what the user sees, which is the intended result.
- [A failed save in edit mode isn't queued] → error text with the reason; the user can retry when online. Documented as a non-goal.
- [`EditableItemState` ids come from a process-wide counter] → unchanged; new hand-added cards just take the next id, keeping LazyColumn keys unique.

## Migration Plan

App-only. Version 0.4.0 in `version.properties` and backend `package.json`/lock (kept in lockstep per the versioning rule). No backend redeploy needed for the feature, though deploying keeps "Servidor" showing 0.4.0. Rollback: reinstall the previous APK.
