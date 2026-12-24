# Spec Delta

## MODIFIED Requirements

### Requirement: Continue listening
The app SHALL list episodes that have been started but not heard, most recently played first. An episode SHALL appear there within 3 seconds of its sound starting, without the user pausing or leaving it.

#### Scenario: Finished episode
- **WHEN** an episode in the list is marked as heard
- **THEN** it is removed from the list

#### Scenario: Newly started episode
- **WHEN** the user starts an episode they have not played before and it keeps playing
- **THEN** it is at the start of the list within 3 seconds of its sound starting

#### Scenario: Episode that never starts
- **WHEN** the user chooses an episode they have not played before and it fails to load
- **THEN** it is not added to the list
