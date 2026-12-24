# app-navigation Specification

## Purpose

Lets the user move between the main panes of the app using a row of labeled tabs at the bottom of the screen.

## Requirements

### Requirement: Bottom tabs
The app SHALL offer four bottom tabs, in this order: Listening, Shows, Search and Downloads.

#### Scenario: Switch panes
- **WHEN** the user taps a tab other than the selected one
- **THEN** that tab's pane opens and the tab is shown as selected

### Requirement: Readable tab labels
At the default system text size, every tab label SHALL be shown in full on phones at least 360dp wide.

#### Scenario: Longest label
- **WHEN** the tabs are shown at the default text size on a phone 360dp wide
- **THEN** "Downloads" is shown in full, as are the other labels
