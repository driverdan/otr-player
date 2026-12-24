# listening-history Specification

## Purpose

Remembers what the user has heard and where they stopped, shows progress through each series, and protects that record as the catalog changes.

## Requirements

### Requirement: Resume position
The app SHALL save the playback position of each episode during playback and resume from it the next time the episode is played. If the app is terminated unexpectedly, no more than 15 seconds of progress SHALL be lost.

#### Scenario: Resume later
- **WHEN** the user stops an episode at 12:00, plays another, and returns to the first
- **THEN** it resumes at about 12:00

#### Scenario: App terminated
- **WHEN** the system terminates the app during playback
- **THEN** the episode resumes within 15 seconds of where it stopped

### Requirement: Automatic heard state
The app SHALL mark an episode as heard when playback reaches its last 30 seconds or its end. For recordings under two minutes or of unknown duration, only reaching the end SHALL count. An episode stays heard when it is played again.

#### Scenario: Stop during closing credits
- **WHEN** the user stops a 30-minute episode with 20 seconds remaining
- **THEN** it is marked as heard

#### Scenario: Short recording
- **WHEN** the user stops a 50-second recording after 25 seconds
- **THEN** it is not marked as heard

### Requirement: Replay heard episodes
Marking an episode as heard SHALL clear its saved position, and positions within the part that counts as heard MUST NOT be saved. Stopping earlier during a replay SHALL save a position as usual.

#### Scenario: Replay
- **WHEN** the user plays an episode they stopped with 20 seconds remaining
- **THEN** it starts from the beginning and is still marked as heard

#### Scenario: Replay interrupted
- **WHEN** the user replays a heard episode, stops at 10:00 and plays it again later
- **THEN** it resumes at about 10:00 and is still marked as heard

### Requirement: Manual heard state
The user SHALL be able to mark any episode as heard or not heard, including episodes without audio in the app. Either change SHALL clear its saved position.

#### Scenario: Heard elsewhere
- **WHEN** the user marks an episode without audio as heard
- **THEN** it is shown as heard

#### Scenario: Mark as not heard
- **WHEN** the user marks a heard episode as not heard and then plays it
- **THEN** it starts from the beginning

### Requirement: Series progress
The app SHALL show, for each show, how many of its playable episodes have been heard and how many are playable, and SHALL offer to play the first playable episode not yet heard.

#### Scenario: Continue a series
- **WHEN** the user has heard the first three playable episodes of a show and chooses to continue it
- **THEN** the fourth playable episode starts

#### Scenario: Unplayable episode marked heard
- **WHEN** the user marks an episode without audio as heard
- **THEN** the show's count of heard playable episodes does not change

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

### Requirement: History list
The app SHALL list episodes played in the app with when each was last played, most recent first. Episodes only marked as heard by hand SHALL NOT appear in this list.

#### Scenario: View history
- **WHEN** the user opens the history
- **THEN** the most recently played episode is first

### Requirement: Data survives catalog updates
Installing an app version with a newer catalog SHALL preserve heard states, positions and favorites. A record whose episode is no longer in the catalog under the same details SHALL be kept and shown with its original details.

#### Scenario: Unchanged episode
- **WHEN** the catalog is updated and a heard episode is unchanged
- **THEN** it is still marked as heard

#### Scenario: Episode changed or removed
- **WHEN** an update removes a played episode or changes its title, date or number
- **THEN** the record remains in the history with its original show, title and date

### Requirement: Export and restore
The user SHALL be able to export heard states, positions, play times, recording choices and favorites to a file of their choosing, and to restore them from such a file. Restoring SHALL replace the current data only after confirmation.

#### Scenario: Move to a new installation
- **WHEN** the user exports, reinstalls the app and restores the file
- **THEN** the history and favorites match those at the time of export

#### Scenario: Invalid file
- **WHEN** the user tries to restore a file that is damaged or not an export
- **THEN** the app reports the problem and the current data is unchanged
