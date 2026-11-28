# Spec Delta

## ADDED Requirements

### Requirement: Edit a saved meal in the app
Tapping a saved meal on Home or in a day's detail SHALL open an edit screen pre-filled with that meal's foods (name, grams, calories, protein, fat, carbohydrates), meal type and notes, laid out like the review screen, with the same live total and save action. In it the user SHALL be able to change any food's values, remove foods, add foods by hand, change the meal type and change or clear the notes. Saving SHALL update that same meal, keeping its id, time and favorite state, and SHALL return to the screen the edit was opened from with the day's totals updated.

When every food has been removed, the save action SHALL instead offer to delete the meal, asking for confirmation. Leaving the edit screen with unsaved changes, by its close action or the system back gesture, SHALL ask before discarding them; leaving without changes SHALL not ask. A meal still waiting in the offline queue SHALL not open the edit screen. If saving fails, the screen SHALL stay open with the user's edits and show an error. The texts SHALL be available in Spanish and English.

#### Scenario: Fix a food's calories
- **WHEN** the user opens today's lunch of 700 kcal, changes a food from 300 to 250 kcal and saves
- **THEN** the app returns to Home, the lunch shows 650 kcal and the day's total is 50 kcal lower

#### Scenario: Remove a food
- **WHEN** the user removes one of a meal's foods and saves
- **THEN** the meal no longer lists that food and its totals drop by that food's values

#### Scenario: Add a food by hand
- **WHEN** the user adds a food "Banana" with 120 g and 105 kcal to a saved meal and saves
- **THEN** the meal lists the banana and its total grows by 105 kcal

#### Scenario: Change the meal type
- **WHEN** the user changes a saved meal from snack to dinner and saves
- **THEN** the meal appears in the dinner group and no longer in the snack group

#### Scenario: Edit a past day
- **WHEN** the user edits a meal in yesterday's detail and goes back to History
- **THEN** yesterday's calories and calendar status reflect the edit, and the meal keeps yesterday's time

#### Scenario: Remove every food
- **WHEN** the user removes all foods of a meal
- **THEN** the save action becomes a delete action, and confirming it deletes the meal

#### Scenario: Leave with unsaved changes
- **WHEN** the user changes a food and taps back
- **THEN** the app asks whether to discard the changes, and keeping editing leaves the edits in place

#### Scenario: Leave without changes
- **WHEN** the user opens a meal and taps back without changing anything
- **THEN** the app returns to where the edit was opened from without asking

#### Scenario: Pending meal
- **WHEN** the user taps a meal that is still waiting in the offline queue
- **THEN** no edit screen opens

#### Scenario: Save fails
- **WHEN** the user saves an edit and the backend can't be reached
- **THEN** the edit screen stays open with the edits and shows an error, and the meal is unchanged
