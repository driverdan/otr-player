# mini-player Specification

## Purpose

Keeps the current episode visible and controllable from a play bar at the bottom of the app while the user is on other screens.

## Requirements

### Requirement: Readable play bar
While an episode is loaded, every screen except the full player SHALL show a play bar with the episode title and show name. At the default system font size, the bar SHALL be at least 72dp tall, with the title at 18sp and the show name at 14sp.

#### Scenario: Browsing during playback
- **WHEN** an episode is loaded and the user is on a screen other than the full player
- **THEN** the play bar shows its title and show name at the specified sizes

#### Scenario: Long title
- **WHEN** the episode title is too long for one line
- **THEN** it stays on one line and ends with an ellipsis, and the bar's height does not change

#### Scenario: Duration not yet known
- **WHEN** an episode's duration becomes known after the bar appears
- **THEN** the progress line appears and the bar's height does not change

#### Scenario: Large system font
- **WHEN** the user has chosen a larger system font size
- **THEN** the bar's text scales with it and the bar grows so that no line is clipped vertically

### Requirement: Play bar controls
The play bar SHALL offer a play/pause button with a touch area of at least 56dp by 56dp. Tapping elsewhere on the bar SHALL open the full player.

#### Scenario: Pause from the bar
- **WHEN** the user taps the button during playback
- **THEN** playback pauses and the full player does not open

#### Scenario: Open the player
- **WHEN** the user taps the title or show name
- **THEN** the full player opens

### Requirement: Playback problems in the play bar
When playback fails, the play bar SHALL show the problem message in place of the show name, using up to three lines.

#### Scenario: Message longer than one line
- **WHEN** a problem message does not fit on one line at the default font size on a phone at least 360dp wide
- **THEN** it wraps to a second line, the bar grows if needed, and the whole message is readable

#### Scenario: Message in larger text
- **WHEN** a problem message is shown at 1.5 times the default font size on a phone at least 360dp wide
- **THEN** the whole message is readable
