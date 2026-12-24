# list-presentation Specification

## Purpose

Makes lists of shows and episodes easy to scan by giving titles, section headings and the breaks between entries a clear visual hierarchy.

## Requirements

### Requirement: Prominent titles in lists
The app SHALL show the name of each listed show and the title of each listed episode in bold. Everything else in the entry, including the show name given with an episode, SHALL be in regular weight.

#### Scenario: Episode in any list
- **WHEN** an episode is listed in Listening, Search, a show's episode list or Downloads
- **THEN** its title is bold and its other details, including any show name, are not

#### Scenario: Show in a list
- **WHEN** a show is listed in Listening, Shows or Search
- **THEN** its name is bold and its other details are not

#### Scenario: No longer in the catalog
- **WHEN** a listed show or episode is no longer in the catalog
- **THEN** its name or title is bold, like those of other entries

#### Scenario: Episode without audio
- **WHEN** an episode that is in the catalog but has no audio is listed among playable ones
- **THEN** its title is bold and in a more muted color than theirs

### Requirement: Prominent section headings
Section headings SHALL be bold, in the app's accent color and larger than the titles listed below them. At the default system font size they SHALL be 18sp.

#### Scenario: Sections in the Listening pane
- **WHEN** the Listening pane has several sections
- **THEN** each heading is larger than the show names and episode titles below it

#### Scenario: Other screens
- **WHEN** Search, Downloads or an episode's details show section headings
- **THEN** those headings have the same style as in the Listening pane

#### Scenario: Large system font
- **WHEN** the user has chosen a larger system font size
- **THEN** headings scale with it and wrap if needed, without being cut off

### Requirement: Section headings for screen readers
Section headings SHALL be identified as headings to accessibility services.

#### Scenario: Move between sections
- **WHEN** a screen reader user navigates by headings in a list with several sections
- **THEN** the focus moves from one section heading to the next

### Requirement: Separated entries in the Listening pane
The Listening pane SHALL show a thin line between neighboring entries of the same section. There SHALL be no line after a section's last entry.

#### Scenario: Several entries
- **WHEN** a section has three entries
- **THEN** there is a line between the first and second and between the second and third, and none after the third

#### Scenario: Single entry
- **WHEN** a section has one entry
- **THEN** the section has no line

#### Scenario: Last entry removed
- **WHEN** the last of several entries leaves a section
- **THEN** the entry that is now last has no line after it

### Requirement: Steady position in the Listening pane
When the contents of the Listening pane change while it is open, it SHALL stay at its top if the user has not scrolled down. If they have, the entries they are looking at SHALL stay in view.

#### Scenario: Section added at the top
- **WHEN** the pane is at its top and "Continue listening" is added above the other sections
- **THEN** its heading and first entry are visible without scrolling

#### Scenario: Scrolled down
- **WHEN** the user has scrolled down and "Continue listening" is added at the top
- **THEN** the entries they were looking at are still visible
