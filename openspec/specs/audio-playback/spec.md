# audio-playback Specification

## Purpose

Plays Old Time Radio episodes from archive.org or from the device, including while the user is doing something else, and carries on through a series.

## Requirements

### Requirement: Play an episode
The app SHALL play the default recording of any playable episode, streaming it unless it is downloaded. Playback SHALL begin without waiting for the whole file to download.

#### Scenario: Stream an episode
- **WHEN** the user plays an episode that is not downloaded and the network is available
- **THEN** its audio streams from archive.org

#### Scenario: Downloaded episode
- **WHEN** the user plays a downloaded episode with no network connection
- **THEN** it plays from the device

### Requirement: Playback controls
The app SHALL offer play, pause, seeking to any point, skipping back and forward by a fixed interval, and moving to the previous or next playable episode. It SHALL show the current position and duration.

#### Scenario: Seek
- **WHEN** the user drags the position control and releases it
- **THEN** playback continues from the chosen point

### Requirement: Playback speed
The app SHALL let the user change playback speed without changing pitch, and SHALL remember the chosen speed.

#### Scenario: Speed remembered
- **WHEN** the user selects 1.25x and later starts another episode
- **THEN** that episode plays at 1.25x

### Requirement: Background playback
Playback SHALL continue when the app is in the background or the screen is off, and SHALL be controllable from the notification, the lock screen and headset buttons.

#### Scenario: Screen off
- **WHEN** the screen turns off during playback
- **THEN** the audio continues and the lock screen offers playback controls

### Requirement: Audio interruptions
The app SHALL pause when headphones are disconnected or another app takes over audio. After a temporary interruption such as a call, it SHALL resume only if it was playing beforehand.

#### Scenario: Headphones unplugged
- **WHEN** headphones are disconnected during playback
- **THEN** playback pauses

#### Scenario: Phone call
- **WHEN** a call interrupts playback and then ends
- **THEN** playback resumes

### Requirement: Continue through a series
When an episode ends, the app SHALL play the next playable episode of the same show in catalog order, including while the screen is off. The user SHALL be able to turn this off.

#### Scenario: Gap in the series
- **WHEN** an episode ends and the following episode has no audio
- **THEN** the app plays the next episode that does

#### Scenario: End of series
- **WHEN** the show's last playable episode ends
- **THEN** playback stops

#### Scenario: Next episode unavailable offline
- **WHEN** an episode ends with no network connection and the next playable episode is not downloaded
- **THEN** playback stops with a connection message and no episode is skipped

### Requirement: Sleep timer
The user SHALL be able to stop playback automatically after a chosen time or at the end of the current episode. The app SHALL show when a timer is active and let the user cancel it.

#### Scenario: Time runs out
- **WHEN** the chosen time passes during an episode
- **THEN** playback pauses, the position is saved and no further episode starts

#### Scenario: End of episode
- **WHEN** the timer is set to the end of the episode and the episode ends
- **THEN** the episode is marked as heard and the next one does not start

### Requirement: Choose a recording
When an episode has several recordings, the user SHALL be able to select which one plays, and the app SHALL remember the choice for that episode.

#### Scenario: Switch recording
- **WHEN** the user selects a different recording
- **THEN** it plays from the beginning and is used the next time that episode is played

#### Scenario: Chosen recording removed
- **WHEN** a catalog update no longer includes the chosen recording
- **THEN** the default recording is used

### Requirement: Playback failures
If audio cannot be played, the app SHALL say why in plain language, keep the user's position, and offer to retry. It MUST NOT mark the episode as heard or skip ahead through the series.

#### Scenario: Connection lost
- **WHEN** the network drops while streaming and buffered audio runs out
- **THEN** the app reports the connection problem, keeps the position and offers to retry

#### Scenario: File removed from archive.org
- **WHEN** archive.org reports that the file does not exist
- **THEN** the app says that the recording is no longer available
