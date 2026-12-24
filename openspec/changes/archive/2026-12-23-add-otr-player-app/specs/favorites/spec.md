# Spec Delta

## Purpose

Lets the user mark shows and episodes they like so they can return to them quickly.

## ADDED Requirements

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
