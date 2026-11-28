# Spec Delta

## ADDED Requirements

### Requirement: Add a food by hand in review
The review screen SHALL offer an action to add a food by hand. It SHALL add an empty food card where the user enters its name, grams, calories, protein, fat and carbohydrates, and the total and save action SHALL include it as soon as its values are entered. A food added by hand SHALL be saved with high confidence. The meal SHALL not be saved while any food has a blank name; the screen SHALL point out the food that needs one. The texts SHALL be available in Spanish and English.

#### Scenario: Add a missing food
- **WHEN** the analysis missed the drink and the user adds a food "Juice" with 150 kcal
- **THEN** the total figure and the save action grow by 150 kcal, and the saved meal includes the juice

#### Scenario: Blank name
- **WHEN** the user adds a food, leaves its name blank and taps save
- **THEN** nothing is saved and that food's name field shows it is required

#### Scenario: Review with no foods
- **WHEN** the analysis returned no foods
- **THEN** the user can still add foods by hand and save the meal

## MODIFIED Requirements

### Requirement: Review shows the total on the save action
The review screen SHALL show the meal's total calories as a large figure and its protein, fat and carbohydrate composition, recomputed as the user edits, adds or removes foods. The save action SHALL show the current total calories ("Save · 736 kcal") and SHALL stay visible at the bottom of the screen while the user scrolls the foods.

#### Scenario: Edit a food's calories
- **WHEN** the user changes a food's calories from 300 to 400 on a meal totalling 736 kcal
- **THEN** the total figure and the save action both show 836 kcal

#### Scenario: Remove a food
- **WHEN** the user removes a food
- **THEN** the total figure, the macro composition and the save action update without it

#### Scenario: Add a food
- **WHEN** the user adds a food by hand with 200 kcal and 10 g of protein
- **THEN** the total figure, the macro composition and the save action include it

#### Scenario: Long list
- **WHEN** the review has more foods than fit on the screen
- **THEN** the save action stays visible at the bottom while the list scrolls under it
