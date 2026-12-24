# catalog-data Specification

## Purpose

Connects the episodes in the OTTER catalog to audio files in archive.org's OTRR sets, and produces the catalog the app ships with. Favors leaving a file out over linking it to the wrong episode.

## Requirements

### Requirement: Complete episode catalog
The produced catalog SHALL contain every show and episode in the source catalog, including episodes with no matched audio, and SHALL preserve each show's episode order. The source catalog MUST NOT be modified.

#### Scenario: Episode without audio
- **WHEN** the catalog is built and no audio file matches an episode
- **THEN** the episode is still present and is marked as having no audio

#### Scenario: Source unchanged
- **WHEN** a build finishes
- **THEN** the source catalog file is byte-identical to what it was before

### Requirement: Audio source scope
The build SHALL take audio only from archive.org items whose identifier starts with `OTRR_` and contains `Singles`, ignoring case, and only from MP3 files in those items.

#### Scenario: Text after "Singles"
- **WHEN** an item's identifier continues after "Singles", such as with a range of years
- **THEN** its MP3 files are considered for matching

#### Scenario: Other file types
- **WHEN** an item contains images, text files and MP3 files
- **THEN** only the MP3 files are considered for matching

### Requirement: Show identification
The build SHALL associate each item with one catalog show by comparing names, and SHALL let a manual mapping supply or replace that association. Files in an item with no associated show SHALL be linked only by manual correction.

#### Scenario: Abbreviated item name
- **WHEN** an item's name does not match any show and the manual mapping names its show
- **THEN** the item's files are matched against that show's episodes

#### Scenario: No show found
- **WHEN** an item matches no show and has no manual mapping or corrections
- **THEN** none of its files are linked and the item appears in the report

#### Scenario: Name fits two shows
- **WHEN** an item's name fits two catalog shows equally well
- **THEN** the item is treated as having no associated show until it is mapped manually

#### Scenario: Compilation of several shows
- **WHEN** an item combines several shows
- **THEN** it can be recorded as excluded, with the reason shown in the report

### Requirement: Corroborated matching
Without a manual correction, the build SHALL link a file to an episode only when one episode of the show is identified by a full air date, by an episode number together with an agreeing title, or by a title unique within the show. An episode number alone MUST NOT create a link.

#### Scenario: Date match
- **WHEN** a filename contains an air date on which the show has exactly one episode, and its title does not identify a different episode
- **THEN** the file is linked to that episode

#### Scenario: Several episodes on one date
- **WHEN** a show has two episodes on the date in the filename and the filename agrees with one title
- **THEN** the file is linked to the episode with the agreeing title

#### Scenario: Number without agreeing title
- **WHEN** a filename's only evidence is an episode number and its title disagrees with that episode's title
- **THEN** the file is not linked and appears in the report

#### Scenario: Number and part of the title disagree
- **WHEN** a filename's number belongs to one episode, and another episode's title makes up only part of the title in the filename
- **THEN** the file is not linked and appears in the report

#### Scenario: Ambiguous evidence
- **WHEN** the evidence fits more than one episode equally well
- **THEN** the file is not linked and appears in the report

#### Scenario: Repeated catalog entries
- **WHEN** the only episodes that fit are catalog entries with the same date, number and title
- **THEN** they count as one episode and the file is linked to the first of them

### Requirement: Conflicting evidence
When a filename's date points to one episode and its title to another, the build MUST NOT link the file by date. It SHALL link the file only if the title and episode number together identify exactly one episode, and SHALL report the conflict either way.

#### Scenario: Title and number identify one episode
- **WHEN** an Escape file is dated 1954-05-06 but is numbered 211 and titled "The Adversary", which fits only the episode of 1954-05-20
- **THEN** the file is linked to the episode of 1954-05-20 and the conflict is reported

#### Scenario: Title and number fit several episodes
- **WHEN** a Lone Ranger file's title and number fit both an original broadcast and a repeat, and neither has the date in the filename
- **THEN** the file is not linked and the conflict is reported

### Requirement: Title comparison
Titles SHALL be compared without the show's name and without bracketed notes, and SHALL tolerate small spelling differences.

#### Scenario: Title resembles the show name
- **WHEN** a Lone Ranger filename shares only the words "Lone Ranger" with an episode title
- **THEN** the titles do not agree

#### Scenario: Catalog note
- **WHEN** the catalog title is "Lt. Levinson Kidnapped (repeat 50-10-18)" and the filename contains "Lt. Levinson Kidnapped"
- **THEN** the titles agree

### Requirement: Manual corrections
The build SHALL apply manual corrections that link a file to a chosen episode, exclude a file or give a file's length, and these SHALL take precedence over automatic matching and archive.org's listing on every later build.

#### Scenario: Wrong match corrected
- **WHEN** a correction assigns a file to a different episode and the catalog is rebuilt
- **THEN** the file is linked only to the episode named in the correction

#### Scenario: Wrong length corrected
- **WHEN** a correction gives a length for a file and the catalog is rebuilt
- **THEN** the catalog has that length for the file and uses it to choose the default recording

#### Scenario: Correction no longer applies
- **WHEN** a correction names a file or episode that does not exist
- **THEN** the build fails and identifies that correction

### Requirement: Multiple recordings
When several files match one episode, the catalog SHALL keep each distinct recording and designate one default. A file labeled as a partial recording MUST NOT be the default if a complete recording is available.

#### Scenario: Partial and complete files
- **WHEN** an episode matches both an "act 1" file and a complete file
- **THEN** the complete file is the default and the other remains available

#### Scenario: Same file in two sets
- **WHEN** two items contain files with identical content that match the same episode
- **THEN** the recording is listed once

### Requirement: Match report
Each build SHALL produce a report with coverage totals, unmatched and excluded items, unlinked files with the reason, conflicting evidence, and date-based links whose titles do not agree.

#### Scenario: Alternate title
- **WHEN** a file is linked by date, its title does not agree with the catalog title, and the title identifies no other episode
- **THEN** the link is kept and the report lists the file with both titles

### Requirement: Failed builds
If the build cannot obtain or validate its inputs, it SHALL exit with an error and leave any previously produced catalog unchanged.

#### Scenario: archive.org unavailable
- **WHEN** an item listing is not saved locally and cannot be downloaded
- **THEN** the build reports the failed item and the previous catalog remains in place

### Requirement: Stable identity
The catalog SHALL give every show and every episode a unique identity that does not depend on its row number in the source catalog. Shows and episodes whose details are unchanged SHALL keep the same identity across builds.

#### Scenario: Source rows shift
- **WHEN** a newer source catalog inserts shows and episodes before existing ones
- **THEN** the existing shows and episodes keep their identities

#### Scenario: Similar show names
- **WHEN** the source catalog contains both "Catholic Hour, The" and "The Catholic Hour"
- **THEN** each show has its own identity
