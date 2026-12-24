# Tasks

## 1. Catalog matching

- [x] 1.1 Create `tools/catalog/` with a command that finds all items starting with `OTRR_` and containing `Singles`, ignoring case, and saves their MP3 listings as sorted text, with limited parallelism, retries and a refresh option; add `.gitignore` entries for generated reports; verify tests using a fake server cover identifiers that continue after "Singles", retry, reuse and failure
- [x] 1.2 Implement name normalization and show identification with `aliases.json`, including excluded items; verify tests cover identifier, title, alias, excluded, no-match and two-show cases
- [x] 1.3 Implement filename reading and title comparison; verify tests cover run-together dates and numbers (`55-08-083266`), show-name removal, bracketed catalog notes and spelling differences
- [x] 1.4 Implement the linking rules, including conflicts; verify tests use real filenames from Suspense, Gunsmoke, Dimension X, The Lone Ranger (1954 and 1955 rebroadcasts) and Escape (1954-05-06), and cover shared dates, alternate titles and rejected number-only matches
- [x] 1.5 Implement `corrections.json` for links and exclusions; verify tests cover precedence and that a correction naming a missing file or episode fails the build
- [x] 1.6 Implement recording grouping and default selection; verify tests cover identical checksums, partial versus complete files, both duration formats and repeatable tie-breaking

## 2. Catalog output

- [x] 2.1 Generate stable show and episode keys; verify all 2,296 show keys and 212,886 episode keys are unique, and that inserting rows before a show or episode does not change its key
- [x] 2.2 Write `catalog.db` with shows, episodes, recordings and the search index through a temporary file; verify tests confirm row counts and order match `otter.sqlite`, the source is unchanged, and a failed build keeps the old output
- [x] 2.3 Write the match report with totals, unmatched and excluded items, unlinked files with reasons, conflicts and title differences grouped by show; verify a test covers each section
- [x] 2.4 Fetch all listings and resolve every unmatched item in `aliases.json` by mapping it or excluding it with a reason; verify the report lists no unexplained item
- [x] 2.5 Review every date link whose title does not agree, plus a random sample of 100 other links, by comparing filename and catalog details; fix errors through rules or corrections, and exclude files that cannot be settled; verify the counts and error rates are recorded in `tools/catalog/README.md`
- [x] 2.6 Generate the final catalog, compare its coverage with the trial's 17,641 known episodes and explain the difference, and document the commands in `tools/catalog/README.md`; verify they work as written and that building twice gives identical content

## 3. Android project

- [x] 3.1 Create the Gradle project and `app` module with Compose, Media3, Room and DataStore, target SDK 34 and a separate debug application ID; verify `./gradlew assembleDebug` succeeds
- [x] 3.2 Install a phone system image and create an emulator; verify the empty app starts on it
- [x] 3.3 Add release signing that reads a key from outside the repository; verify a signed release build installs over an earlier one and beside a debug build, and the README explains key backup
- [x] 3.4 Build a minimal playback service that queues two archive.org episodes; verify on the emulator, with the screen off and idle mode forced, that playback moves from one to the other, and record any design change needed in design.md

## 4. Data layer

- [x] 4.1 Install the bundled catalog by content hash into the no-backup directory and open it read-only; verify instrumented tests cover first launch, replacement by a new version and recovery from an interrupted copy
- [x] 4.2 Implement catalog queries for shows, episodes, recordings, previous and next playable episodes, and search; verify instrumented tests cover sorting leading and trailing articles, partial dates, availability states, and searching "hitch", "duffys" and "duffy's"
- [x] 4.3 Create `user.db` for episode state and favorites with stored episode details; verify instrumented tests cover reads, writes and independence of show and episode favorites
- [x] 4.4 Keep and expose records whose episode or show is missing from the catalog; verify tests cover unchanged, changed and removed episodes and a removed favorite show
- [x] 4.5 Add the settings store for speed, continuous play, metered downloads and the show-list filter; verify a test confirms values persist after a restart
- [x] 4.6 Add automatic backup rules in both formats for `user.db`, its log files and settings; verify with `bmgr` on an emulator that recent history is restored after a reinstall and that the catalog is not in the backup

## 5. Browsing

- [x] 5.1 Build navigation and the show list with playable counts and the all-shows option; verify UI tests cover the default and full lists
- [x] 5.2 Build the episode list with availability, heard state and the playable filter; verify UI tests cover missing titles, partial dates and each availability state
- [x] 5.3 Build search with the playable filter; verify UI tests cover results and the empty state
- [x] 5.4 Build episode details with recordings and their sources; verify a UI test covers an episode with several recordings

## 6. Playback

- [x] 6.1 Extend the playback service to play any recording by its archive.org URL; verify unit tests cover filenames with spaces, `#`, `%`, `?`, `/`, apostrophes and accented letters, and a real episode streams on the emulator
- [x] 6.2 Build the player screen and mini player with seek, skip, previous, next and remembered speed; verify UI tests cover the controls
- [x] 6.3 Add notification, lock-screen and headset controls, the notification permission request, audio focus and headphone-disconnect handling; verify each on the emulator using simulated key events, a simulated call and a simulated headphone disconnect, including with the permission declined
- [x] 6.4 Implement continuing through a series with the previous, current and next playlist, and its setting; verify tests cover gaps, the last episode, the setting turned off and an unreachable next episode
- [x] 6.5 Implement recording selection; verify tests confirm that switching starts from the beginning, the choice is remembered, and the default is used if the chosen recording is gone
- [x] 6.6 Implement failure messages and retry; verify tests cover a lost connection and a missing file, and confirm position is kept with no automatic advance or heard mark
- [x] 6.7 Check seeking in files from at least five sets, including a VBR file; verify the results and any extractor setting are recorded in design.md
- [x] 6.8 Add the sleep timer with timed and end-of-episode options; verify tests cover both, cancellation, and that no further episode starts

## 7. Listening history

- [x] 7.1 Save and restore positions from the playback service; verify tests cover switching episodes and that killing the app loses no more than 15 seconds
- [x] 7.2 Implement automatic and manual heard state; verify tests cover the last 30 seconds, recordings under two minutes, unknown duration, automatic moves to the next episode, replay from the beginning, an interrupted replay and episodes without audio
- [x] 7.3 Add series progress and the continue-series action; verify tests confirm that unplayable heard episodes do not affect the count
- [x] 7.4 Build the continue-listening and history lists, including records missing from the catalog; verify UI tests cover order, removal once heard and the absence of episodes only marked by hand
- [x] 7.5 Implement export and restore of history and favorites; verify tests cover a full round trip into an empty installation, a damaged file leaving data unchanged, and the confirmation step

## 8. Favorites

- [x] 8.1 Add favorite controls to shows and episodes; verify UI tests confirm the state persists after a restart
- [x] 8.2 Build the favorites screen with separate shows and episodes, entries missing from the catalog and an empty state; verify UI tests cover navigation, removal of a missing entry and the empty state

## 9. Downloads

- [x] 9.1 Implement episode downloads sharing the playback cache, with progress, background operation and `WorkManagerScheduler`; verify a downloaded episode plays in airplane mode
- [x] 9.2 Implement whole-show download with count, size and confirmation; verify tests confirm that already downloaded episodes are excluded
- [x] 9.3 Add the metered-network setting; verify a download waits on a metered network and starts on an unmetered one
- [x] 9.4 Build download management with storage used, cancel and delete, including recordings no longer in the catalog; verify tests confirm that deletion keeps history and favorites and that a recording missing from the catalog still plays
- [x] 9.5 Handle interrupted downloads and full storage; verify by dropping the network, by stopping the service and reopening the app, and by using a simulated out-of-space failure

## 10. Integration checks

- [x] 10.1 Install an app build with a changed catalog over one with history, favorites and downloads; verify all three are intact
- [x] 10.2 On the emulator, with the screen off and idle mode forced, play through an episode change, use the sleep timer, and download a whole show in the background; verify all complete, or that unfinished downloads resume when the app is opened
- [x] 10.3 Run the build tool tests, app unit tests, instrumented tests and Android lint; verify all pass
