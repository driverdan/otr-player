# audio-downloads Specification

## Purpose

Lets the user keep episodes on the device for listening without a connection, and control the network data and storage this uses.

## Requirements

### Requirement: Download an episode
The app SHALL let the user download any playable episode, show its progress, and continue the download while the app is in the background.

#### Scenario: Completed download
- **WHEN** a download finishes
- **THEN** the episode is marked as downloaded and plays without a network connection

#### Scenario: Interrupted download
- **WHEN** the connection drops during a download and later returns
- **THEN** the download continues without user action, keeping the data already received

#### Scenario: Stopped by the system
- **WHEN** Android stops background downloads
- **THEN** unfinished downloads stay queued and continue no later than the next time the app is opened

### Requirement: Download a show
The app SHALL let the user download all playable episodes of a show that are not already downloaded, after showing the number of episodes and their total size.

#### Scenario: Confirm a large download
- **WHEN** the user chooses to download a whole show
- **THEN** the app shows the episode count and total size and starts only after confirmation

### Requirement: Network preference
Downloads SHALL use only unmetered networks by default, and the user SHALL be able to allow metered networks.

#### Scenario: Mobile data
- **WHEN** a download is requested on mobile data with the default setting
- **THEN** it waits and starts when an unmetered network is available

### Requirement: Manage downloads
The app SHALL list downloaded and pending episodes with the total storage used, and SHALL let the user cancel pending downloads and delete completed ones. Deleting a download MUST NOT change listening history or favorites.

#### Scenario: Delete a download
- **WHEN** the user deletes a downloaded episode
- **THEN** its storage is freed, its heard state and position remain, and it can still be streamed

### Requirement: Downloads across catalog updates
Installing a newer catalog SHALL keep completed downloads. A download whose recording is no longer in the catalog SHALL remain playable from the downloads list until the user deletes it.

#### Scenario: Recording removed from catalog
- **WHEN** an update removes a downloaded recording from the catalog
- **THEN** it is still listed among downloads, where it can be played or deleted

### Requirement: Insufficient storage
If a download fails because the device is out of space, the app SHALL say so and MUST NOT mark the episode as downloaded.

#### Scenario: Storage full
- **WHEN** the device runs out of space during a download
- **THEN** the download is shown as failed because of low storage and can be retried

### Requirement: Delete all finished downloads
The app SHALL let the user delete all finished downloads at once, after showing how many there are and how much storage deleting them frees. It MUST delete only the downloads counted there, and MUST NOT change unfinished or failed downloads, listening history or favorites.

#### Scenario: Ask first
- **WHEN** the user chooses to delete all finished downloads
- **THEN** the app shows how many there are and how much storage deleting them frees, and deletes nothing until the user confirms

#### Scenario: Confirm
- **WHEN** the user confirms deleting all finished downloads
- **THEN** they are removed from the list, their storage is freed, and their heard states, positions and favorites remain

#### Scenario: Cancel
- **WHEN** the user chooses to delete all finished downloads and dismisses the confirmation
- **THEN** nothing is deleted

#### Scenario: Other downloads present
- **WHEN** the user deletes all finished downloads while others are waiting, downloading or failed
- **THEN** those others stay in the list, and the unfinished ones still complete

#### Scenario: Download finishes during confirmation
- **WHEN** a download finishes while the confirmation is open and the user then confirms
- **THEN** that download is kept

#### Scenario: Nothing finished
- **WHEN** no download has finished
- **THEN** the app does not offer to delete all

#### Scenario: Large text
- **WHEN** the system font size is at its largest on a narrow phone
- **THEN** the section heading and the button to delete all are both shown in full

### Requirement: Warning about irreplaceable downloads
Before deleting all finished downloads, the app SHALL say how many of them are of episodes that the catalog no longer offers for download, if there are any.

#### Scenario: Episode no longer available
- **WHEN** the user chooses to delete all and one downloaded episode is no longer in the catalog, or is listed there without audio
- **THEN** the confirmation says that one of the downloads cannot be downloaded again

#### Scenario: Only the recording changed
- **WHEN** the user chooses to delete all and the catalog offers every downloaded episode, one of them with a different recording
- **THEN** the confirmation has no such warning
