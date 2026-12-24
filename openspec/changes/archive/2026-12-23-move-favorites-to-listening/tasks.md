# Tasks

## 1. Tab label test

- [x] 1.1 Move the tab row in `App.kt` into its own composable without changing its behavior, and add a UI test that shows it 360dp wide with the font scale set to 1 and checks that each label's laid-out line reaches its last character (looking a label up by its text does not detect clipping); verify the test fails on "Downloads" while there are five tabs

## 2. Favorites in the Listening pane

- [x] 2.1 In `Lists.kt`, add "Favorite shows" and "Favorite episodes" to `ListeningScreen`, giving the order "Continue listening", "Favorite shows", "Favorite episodes", "History", "No longer in the catalog"; reuse the rows and remove buttons from `FavoritesScreen`, use list keys that cannot clash with the history's, and wait for both history and favorites before showing content; verify new UI tests cover the section order, favorites first when nothing is in progress, only one kind of favorite, and an in-progress favorite listed twice
- [x] 2.2 Add the "Favorites" heading and explanation for when there are no favorites, and the combined message for an empty pane, using the text in proposal.md; verify UI tests cover both, including a pane with only "No longer in the catalog" records, and update the message expected by `listeningShowsStartedAndPlayedEpisodes`

## 3. Remove the Favorites tab

- [x] 3.1 Remove `FavoritesScreen` and the Favorites tab, route and destination, and point `tabsRememberTheirPageAndReturnToTheirStart`, `favoritesPersistAndOpen` and `missingFavoritesCanBeRemoved` at their new places, scrolling where needed; verify these tests pass, the label test from 1.1 now passes, a UI test finds exactly the four tabs in order, and no reference to the removed route remains

## 4. Integration checks

- [x] 4.1 On an emulator, open the Favorites tab in the previous debug build, go to the home screen, install the new build over it and reopen the app from the recent apps list; verify it opens on Listening without crashing. If it crashes, stop and report it instead of adding a fix that is not planned here
- [x] 4.2 View the app on the phone where the label was cut off; verify from a screenshot at the default text size that "Downloads" is shown in full
- [x] 4.3 Run `./gradlew test lint` and `./gradlew connectedDebugAndroidTest`; verify all pass

## Workflow follow-up

- Archive `add-otr-player-app` before archiving this change, so that the `favorites` spec exists when this change adds to it. Implementation does not depend on this.
