# Spec Delta

## ADDED Requirements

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
