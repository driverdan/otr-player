# catalog-browsing Specification

## Purpose

Lets the user find shows and episodes in the full Old Time Radio catalog and see at a glance which ones can be played.

## Requirements

### Requirement: Offline catalog
The app SHALL provide browsing and search without a network connection.

#### Scenario: First launch offline
- **WHEN** the app is opened for the first time with no network connection
- **THEN** the user can browse shows and episodes

### Requirement: Show list
The app SHALL list shows alphabetically, ignoring case and a leading or trailing article ("The", "A" or "An"), with each show's number of playable episodes. The list SHALL initially contain only shows with playable episodes, and the user SHALL be able to include all shows.

#### Scenario: Default list
- **WHEN** the user opens the show list for the first time
- **THEN** only shows with at least one playable episode are listed

#### Scenario: All shows
- **WHEN** the user chooses to include shows without audio
- **THEN** every show in the catalog is listed

#### Scenario: Leading article
- **WHEN** the list contains "The Lone Ranger"
- **THEN** it is sorted under L

#### Scenario: Trailing article
- **WHEN** the list contains "Bob Burns Show, The"
- **THEN** it is sorted under B

### Requirement: Episode list
The app SHALL list a show's episodes in catalog order with title, air date and episode number where known, and SHALL let the user limit the list to playable episodes.

#### Scenario: Unknown title
- **WHEN** an episode has no title in the catalog
- **THEN** it is shown with a placeholder and its other known details

#### Scenario: Partly known date
- **WHEN** only the year and month of an episode's air date are known
- **THEN** the app shows the year and month without inventing a day

### Requirement: Availability status
The app SHALL distinguish episodes that are playable, known to survive but without audio in the app, and not known to survive. An episode with audio SHALL be shown as playable even if the catalog does not list it as surviving.

#### Scenario: Surviving episode without audio
- **WHEN** the catalog marks an episode as known to exist and no audio is linked
- **THEN** the app shows that it survives but cannot be played here

#### Scenario: Audio contradicts catalog
- **WHEN** audio is linked to an episode the catalog does not mark as existing
- **THEN** the episode is shown as playable

### Requirement: Search
The app SHALL search show names and episode titles by the beginnings of words, ignoring case and punctuation, and SHALL let the user limit results to playable episodes. Matching shows SHALL be listed before matching episodes.

#### Scenario: Partial word
- **WHEN** the user searches for "hitch"
- **THEN** the results include the Suspense episode "The Hitch-Hiker"

#### Scenario: Apostrophe
- **WHEN** the user searches for either "duffys" or "duffy's"
- **THEN** the results include "Duffy's Tavern"

#### Scenario: No results
- **WHEN** nothing matches the search
- **THEN** the app says that nothing was found

### Requirement: Episode details
The app SHALL show an episode's show, title, date, number, availability and heard state, and for each recording its file name, duration when known and archive.org item.

#### Scenario: Several recordings
- **WHEN** an episode has more than one recording
- **THEN** all are listed and the default is indicated
