# meal-capture Specification

## Purpose

Covers how the app gathers what will be analyzed: a photo shot with the in-app camera or chosen from the gallery and confirmed first, an optional typed or dictated description, an optional portion size, or a description alone when there is no photo.

## Requirements

### Requirement: Take a photo with the in-app camera
The app SHALL let the user take a meal photo with the device camera without leaving the app, by showing a live camera preview with a shutter control and a way to cancel.

#### Scenario: Capture a photo
- **WHEN** the user chooses to take a photo and presses the shutter
- **THEN** the app captures the photo and shows it on the capture screen for confirmation

#### Scenario: Cancel the camera
- **WHEN** the user cancels from the camera preview
- **THEN** the app returns to the capture screen without a photo and without calling the analysis service

### Requirement: Camera permission handling
The app SHALL request the camera permission when the user first opens the camera without it being granted, and SHALL handle a denial without crashing, explaining why it is needed and offering the gallery as an alternative.

#### Scenario: Permission not yet granted
- **WHEN** the user opens the camera and the permission has not been granted
- **THEN** the app asks for the camera permission, and shows the camera preview once it is granted

#### Scenario: Permission denied
- **WHEN** the user denies the camera permission
- **THEN** the app shows a message explaining that the camera is needed to take photos and offers to choose from the gallery instead, without crashing

### Requirement: Choose a photo from the gallery
The app SHALL keep letting the user pick an existing photo from the device gallery as an alternative to the camera.

#### Scenario: Pick from gallery
- **WHEN** the user chooses a photo from the gallery
- **THEN** the app shows it on the capture screen for confirmation, the same way as a camera photo

### Requirement: Confirm the photo before analysis
The app SHALL show the selected or captured photo before analyzing it, and SHALL let the user replace it (retake or choose again) or send it for analysis, together with the optional description and portion. Camera and gallery photos SHALL follow the same analysis path afterwards.

#### Scenario: Analyze a confirmed camera photo
- **WHEN** the user confirms a captured photo for analysis
- **THEN** the app sends it to the analysis service and shows the review screen with the returned analysis

#### Scenario: Retake
- **WHEN** the user chooses to retake a captured photo
- **THEN** the app discards it and opens the camera again

### Requirement: Re-log a favorite meal without analysis
The capture screen SHALL list the user's favorite meals as an alternative to taking or choosing a photo. Choosing one SHALL open the review screen pre-filled with that meal's foods, quantities, macros and notes, without calling the photo analysis service, and confirming SHALL save a new meal entry timestamped now, leaving the original favorite unchanged.

#### Scenario: Re-log a favorite
- **WHEN** the user picks a favorite on the capture screen and confirms the pre-filled review
- **THEN** a new meal entry is saved for the current date and time with the favorite's foods and macros, the original entry is unchanged, and the photo analysis service is not called

#### Scenario: Edit before re-logging
- **WHEN** the user changes quantities or macros in the pre-filled review before confirming
- **THEN** the new entry is saved with the edited values, and the original favorite keeps its own values

#### Scenario: Re-logged copy is not a favorite
- **WHEN** a favorite has been re-logged
- **THEN** the new entry is not itself a favorite, so the favorites list does not gain a duplicate

#### Scenario: No favorites yet
- **WHEN** the user has no favorite meals
- **THEN** the capture screen shows the photo options and a short hint that starring a meal on Home makes it available here

#### Scenario: Remove a favorite from the capture screen
- **WHEN** the user unmarks a favorite from the capture screen's list
- **THEN** it disappears from the list and the original meal is no longer a favorite

### Requirement: Leave the logging flow safely
While logging a meal, the system back action SHALL navigate within the app instead of closing it. Leaving the review screen, by system back or by its cancel action, SHALL ask for confirmation first, so an unsaved analysis and its edits are not lost by accident.

#### Scenario: Back from the capture screen without a photo
- **WHEN** the user presses system back on the capture screen with no photo selected
- **THEN** the app returns to Home without closing

#### Scenario: Back from the capture screen with a photo awaiting confirmation
- **WHEN** the user presses system back while a captured or chosen photo is shown for confirmation
- **THEN** the photo is discarded and the capture screen shows the photo options again, and a further back returns to Home

#### Scenario: Back while the photo is being analyzed
- **WHEN** the user presses system back while the chosen photo is being analyzed
- **THEN** the app ignores it, so it doesn't discard the photo while the analysis still completes and opens the review

#### Scenario: Back or cancel on the review screen
- **WHEN** the user presses system back or the cancel action on the review screen
- **THEN** the app asks whether to discard the meal, and nothing is discarded yet

#### Scenario: Confirm discarding
- **WHEN** the user confirms discarding in that prompt
- **THEN** the app returns to Home and no meal entry is created

#### Scenario: Keep editing
- **WHEN** the user chooses to keep editing in that prompt, or presses back while it is shown
- **THEN** the prompt closes and the review screen keeps the analysis and every edit made so far

#### Scenario: Back while saving
- **WHEN** the user presses system back while the meal is being saved
- **THEN** the app ignores it, neither leaving the screen nor showing the prompt, and the save completes normally

### Requirement: Describe the meal and its portion
Before analyzing, the capture screen SHALL offer an optional description of the meal and an optional portion size: small, medium or large, with none selected by default.
- **Description:** the user SHALL be able to type it, or to dictate it with the device's speech recognition in the app's language. Dictated text SHALL be added to the description so it can be reviewed and edited before analyzing. When the device offers no speech recognition, the dictation action SHALL NOT be shown. The description SHALL be limited to 500 characters.
- **Sending:** the description and portion SHALL be sent with the analysis request.

#### Scenario: Dictate a description
- **WHEN** the user taps the microphone and says "milanesa al horno con puré"
- **THEN** the description field contains that text, which the user can edit before analyzing

#### Scenario: Choose and clear a portion
- **WHEN** the user selects "Small" and then taps it again
- **THEN** no portion is selected and none is sent

### Requirement: Log a meal by description only
The capture screen SHALL allow analyzing a meal without a photo when a description has been entered. Its analysis action SHALL be available whenever there is a meal photo, an ingredient photo or a non-blank description. A meal analyzed from its description SHALL go through the same review and save steps as one analyzed from a photo.

#### Scenario: Snack without a photo
- **WHEN** the user types or dictates "una manzana" without taking a photo and taps analyze
- **THEN** the app shows the review screen with the estimated analysis, and saving logs the meal like any other

#### Scenario: Nothing to analyze
- **WHEN** there is no meal photo, no ingredient photo, and the description is empty or blank
- **THEN** the analysis action is not available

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

### Requirement: Add ingredient photos
The capture screen SHALL offer an optional "Ingredients" section where the user can add photos of the ingredients used, from the in-app camera or from the gallery (choosing several at once), up to 5. Added photos SHALL be shown as thumbnails, each with an action to remove it, and the add actions SHALL disappear once there are 5. The photos SHALL be sent with the analysis. Photos SHALL be reduced on the phone before sending to the size the backend analyzes (a long edge of 1568 px). The texts SHALL be available in Spanish and English.

#### Scenario: Plate and label
- **WHEN** the user takes a photo of the plate, adds a photo of the yogurt's nutrition label and taps analyze
- **THEN** both photos are sent and Review shows the analysis

#### Scenario: Several from the gallery
- **WHEN** the user chooses three photos at once from the gallery for the ingredients
- **THEN** the three appear as thumbnails, and two more can still be added

#### Scenario: Remove one
- **WHEN** the user removes an ingredient thumbnail
- **THEN** it isn't sent with the analysis

### Requirement: Review suggests a meal type by time of day
The review screen SHALL let the user choose the meal's type among pre-workout, breakfast, lunch, dinner and snack, in that order, showing all five options at once with their full labels on a phone-width screen. For a new meal it SHALL preselect a type from the local time of the meal: breakfast before 07:00, pre-workout from 07:00 to 08:59, breakfast from 09:00 to 10:59, lunch from 11:00 to 14:59, snack from 15:00 to 18:59 and dinner from 19:00. The user SHALL be able to change the suggestion before saving, and the chosen type is the one saved. The labels SHALL be available in Spanish ("Preentreno") and English ("Pre-workout").

#### Scenario: Meal at 07:30
- **WHEN** the user reviews a new meal captured at 07:30
- **THEN** pre-workout is preselected

#### Scenario: Meal at 09:30
- **WHEN** the user reviews a new meal captured at 09:30
- **THEN** breakfast is preselected

#### Scenario: Meal at 06:45
- **WHEN** the user reviews a new meal captured at 06:45
- **THEN** breakfast is preselected

#### Scenario: Override the suggestion
- **WHEN** a meal at 07:30 is preselected as pre-workout and the user selects breakfast and saves
- **THEN** the meal is saved as breakfast

#### Scenario: Narrow phone
- **WHEN** the review screen is shown on a 360 dp wide screen in Spanish
- **THEN** all five type options are visible in full, without truncated labels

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
