# Spec Delta

## ADDED Requirements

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
