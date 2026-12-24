# Tasks

Device tests must run on an emulator only. With a phone connected as well, `connectedDebugAndroidTest` runs on both and then uninstalls the test version from the phone. Set `ANDROID_SERIAL` to the emulator's serial.

## 1. Earlier first save

- [x] 1.1 In the `saving` loop of `onIsPlayingChanged` in `PlaybackService.kt`, save once 1 second after playback starts, then every `SAVE_INTERVAL_MS` as now. Start this over when another episode follows without a pause, because `onIsPlayingChanged` does not report that. Save still through `savePosition()` so that nothing is saved before a stored position is restored. Verify in `PlaybackTest.kt` that `a1`, never played before, is among the started episodes of `library.history()` within 3 seconds of playing, while it still plays; that the same holds for `a4` when it follows `a1` by itself; that the missing file `b2` is not there after it fails; and that the existing tests, including `positionIsSavedWhilePlaying` and `aNewEpisodeResumesWhereItWasLeft`, pass
- [x] 1.2 In `savePosition()`, save nothing while the player has no episode loaded. Otherwise starting an episode after the player was stopped and emptied saves position 0 for the previous one. Verify in `PlaybackTest.kt` that `a4`, stopped that way at 30 seconds, still has that position after `a1` starts

## 2. Position of the Listening pane

- [x] 2.1 In `ListeningScreen` (`Lists.kt`), give the `LazyColumn` its own list state. When the history or favorites change while the list is at its very top, call `requestScrollToItem(0)` before the new contents are laid out, reading the state without observing it so that scrolling does not recompose the screen. Verify by running `favoritesAreExplainedUntilOneIsAdded` at least 15 times on an emulator without a failure; before this change it failed in about a third of runs
- [x] 2.2 Verify in `UiTest.kt` that, with enough favorites to fill more than the screen and the list scrolled down, saving progress for an episode adds "Continue listening" without moving the entry that was in view

## 3. Integration checks

- [x] 3.1 On an emulator, start an episode from Shows and open Listening at once, with favorites already there; verify that it appears at the top shortly after the sound starts, without scrolling
- [x] 3.2 Run `./gradlew test lint` and `./gradlew connectedDebugAndroidTest`; verify all pass

## Workflow follow-up

- Once 3.2 passes, task 3.3 of `delete-all-downloads` can be completed too.
