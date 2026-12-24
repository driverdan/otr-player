# favorites Specification

## Purpose

Lets the user mark shows and episodes they like so they can return to them quickly.

## Requirements

### Requirement: Mark favorites
The user SHALL be able to add any show or episode to favorites and remove it, whether or not it has audio. The current state SHALL be visible wherever the show's or episode's details are displayed.

#### Scenario: Add an episode
- **WHEN** the user marks an episode as a favorite and reopens the app
- **THEN** the episode is still a favorite

#### Scenario: Show and episodes are independent
- **WHEN** the user marks a show as a favorite
- **THEN** its episodes are not individually marked as favorites

### Requirement: List favorites
The app SHALL list favorite shows and favorite episodes separately, and SHALL let the user open any of them from the list.

#### Scenario: Open a favorite show
- **WHEN** the user selects a show in the favorites list
- **THEN** its episode list opens

#### Scenario: No favorites
- **WHEN** nothing has been marked as a favorite
- **THEN** the app explains how to add favorites

### Requirement: Favorites missing from the catalog
If a favorite show or episode is no longer in the catalog, the app SHALL keep it in the list with its original details and let the user remove it.

#### Scenario: Favorite removed by an update
- **WHEN** a catalog update removes a favorite episode
- **THEN** it is still listed and is marked as no longer in the catalog

### Requirement: Favorites in the Listening pane
The Listening pane SHALL list favorite shows and then favorite episodes, each under its own heading, after the episodes to continue and before the history.

#### Scenario: Episodes in progress
- **WHEN** the user has episodes in progress, favorites and a history
- **THEN** the pane shows "Continue listening", "Favorite shows", "Favorite episodes" and "History" in that order

#### Scenario: Listening records missing from the catalog
- **WHEN** the pane also has a "No longer in the catalog" section
- **THEN** that section comes last

#### Scenario: Nothing in progress
- **WHEN** the user has favorites and no episode is in progress
- **THEN** the favorites are the first entries in the pane

#### Scenario: Only one kind of favorite
- **WHEN** the user has favorite episodes but no favorite shows
- **THEN** the "Favorite episodes" heading is shown and the "Favorite shows" heading is not

#### Scenario: Favorite in progress
- **WHEN** a favorite episode is in progress
- **THEN** it is listed under both "Continue listening" and "Favorite episodes"

### Requirement: Guidance in the Listening pane
When there are no favorites, the Listening pane SHALL explain how to add them without hiding its other entries.

#### Scenario: History but no favorites
- **WHEN** the user has any listening records, including only ones no longer in the catalog, and has no favorites
- **THEN** a "Favorites" heading with the explanation is shown where the favorites would be, and the records are still listed

#### Scenario: Nothing to show
- **WHEN** the user has no favorites and no listening records
- **THEN** a single message explains that played episodes and favorites appear in the pane and how to add each
