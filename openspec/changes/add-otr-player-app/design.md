# Design

## Context

See proposal.md for motivation. Facts that shape the approach:

- `otter.sqlite` (23.7 MB, about 9 MB compressed) has `shows` and `episodes`. Its episode `id` is a row position in `otter.db`, so it can shift between OTTER releases. 478 groups of episodes are identical in show, date, number and title.
- `otter.db` and its converter are in `reference/`. This change reads only `otter.sqlite` at the repository root. The upstream `otter.db` was last modified in 2017, so source catalog updates are expected to be rare.
- A trial over the 237 sets named exactly `OTRR_*_Singles` measured these results for the 162 sets whose names matched a show automatically (19,966 files):

  | Evidence | Files |
  |---|---|
  | Date, title agrees | 15,958 |
  | Date, title differs or missing, one candidate | 724 |
  | Number with agreeing title | 2,112 |
  | Title unique within the show | 296 |
  | Date fits several episodes, no title agrees | 15 |
  | Unmatched | 861 |

- The trial compared filenames only and trusted dates over titles. Some of the 724 date links without an agreeing title are wrong: a Lone Ranger file titled "Sarsaparilla Kid" and numbered 3266 was linked to number 3258, "Strange Allies". An independent review estimated 50 to 100 such errors. The rest appear to be mostly alternate titles.
- In an earlier trial that accepted episode numbers alone, 4,498 of 5,570 comparable matches had a different title. About half came from misreading years as episode numbers in Lone Ranger filenames, but the remainder still justify the ban on number-only links.
- About 60 further singles sets have identifiers that continue after "Singles" and were not in the trial. They include most of Jack Benny, year-by-year Suspense sets that probably repeat the main set, and Yours Truly, Johnny Dollar.
- Installed tooling: JDK 21, Android SDK platform 35, build-tools 35, Gradle 8.11.1, one Android TV emulator and no phone image.

## Goals / Non-Goals

**Goals:**
- All matching happens at build time, where it can be reviewed; the phone never guesses.
- Builds are repeatable from saved archive.org listings.
- The app works with only the bundled catalog and direct file downloads: no server and no archive.org API calls.

**Non-Goals:**
- Updating the catalog without installing a new app version.
- Joining multi-part recordings into one continuous episode. Parts are offered as separate recordings.
- Tablet, TV or Wear layouts.

## Decisions

### Repository layout

```
otter.sqlite              input, unchanged
tools/catalog/            Python build tool, tests, aliases.json, corrections.json
tools/catalog/listings/   MP3 entries from archive.org listings (committed)
tools/catalog/report/     generated match report (gitignored)
app/                      Android application module
app/src/main/assets/      generated catalog.db (committed)
```

The listings keep only the item identifier and title and, for each MP3, its name, size, duration, checksum, format and whether it is an original. Committing them as sorted text makes builds repeatable and shows what changed after a refresh. The generated catalog is committed so the app builds from a clean checkout. That adds roughly 9 MB or more to git history per rebuild, acceptable for an occasional rebuild.

### Build tool: Python, standard library only

This matches the existing converter and needs no environment setup. A Gradle task was rejected because it would tie app builds to network access and slow matching.

The tool saves one listing per item, fetches missing ones with at most three parallel requests and retries, and only refetches when asked. Output goes to a temporary file that replaces the old catalog after validation, as the converter already does.

### Matching rules

**Items.** The search accepts identifiers that start with `OTRR_` and contain `Singles`, ignoring case. For each item, `aliases.json` is tried first, then the identifier, then the title. Names are compared after lowercasing, replacing `&`, and removing punctuation, spaces and articles. A name that fits two shows needs an alias. `aliases.json` can also mark an item as excluded with a reason, which is how compilations are handled; single files from them can still be linked in `corrections.json`.

**Reading filenames.** The show name is removed first, so that "Lone Ranger" in a filename cannot agree with "Lone Ranger Helps The Law".

- Dates: all overlapping six- and eight-digit candidates are tried.
- Numbers: only whole delimited numbers, plus the digits left after a run-together date. `55-08-083266` therefore yields 1955-08-08 and 3266, never 0832.

**Comparing titles.** Bracketed notes such as "(repeat 50-10-18)" are removed from catalog titles. Titles agree when at least 60% of the catalog title's three-character sequences occur in the filename, which tolerates "Hickock" and "Hickok". The threshold is a starting value to be checked in the link review.

**Rules**, in order, for each file:

1. An entry in `corrections.json` decides.
2. The date gives one or more episodes:
   - exactly one of them has an agreeing title: link it;
   - none agrees, but the title identifies other episodes of the show: this is a conflict. Link only if title and number together fit exactly one episode; otherwise leave the file out. Report it either way;
   - none agrees, the title identifies nothing else, and the date has one episode: link it and report the title difference;
   - otherwise leave the file out and report it.
3. No date matches: link by episode number with an agreeing title, if exactly one episode fits.
4. Otherwise link by a title of at least eight normalized characters that belongs to one episode of the show. If the number in the filename belongs to a different episode, the filename may have no more than half the title's length in other text. A short title such as "False Alarms" also occurs inside other episodes' titles, while a file with exactly the episode's title is usually just numbered another way. The report lists the links made despite such a number.

In rule 2, a title "identifies" an episode if it is at least eight normalized characters and occurs in full in the filename, or if it agrees and the number matches too. Requiring that much avoids false conflicts from short or similar titles. Rebroadcasts are why a conflict is often left out: the catalog lists "Sarsaparilla Kid" as number 3266 in both 1953 and 1955, and neither date is the one in the filename.

If several episodes fit a rule, ties are settled by the episode number, then by how well the title agrees, then by how well it agrees with its bracketed notes included, which separates "(Part 1)" from "(Part 2)". Catalog entries with the same date, number and title are one broadcast entered more than once, and the first is used.

**Recordings.** Archive.org's automatic low-bitrate copies are skipped when the item has the original. Files with the same checksum are listed once. The default is chosen by: not labeled as a part or act, then longest duration, then largest file, then item and file name so the choice is repeatable. Durations appear in the listings both as seconds and as `mm:ss`, and both are read.

### Show and episode identity

- `show_key` is a hash of the show's name after lowercasing and trimming spaces. Punctuation and articles are kept, because the catalog contains near-duplicates such as "Catholic Hour, The" and "The Catholic Hour". Names prepared this way are unique across all 2,296 shows.
- `episode_key` is a hash of the show key, `date_text`, episode number and normalized title, plus a counter in catalog order among episodes with the same values.

The alternative, a committed table of assigned identifiers, survives every edit but adds a 212,886-row file to maintain.

A corrected title, date or number changes the key. Each user record therefore also stores the show, title, date and number. If its key is missing from a new catalog, the record is kept with those details: played episodes in the history, favorites in the favorites list, and other records in a "no longer in the catalog" section of the history. Moving such records to the corrected episode automatically was considered and deferred, because the source has not changed since 2017.

### Two databases

- **`catalog.db`**: read-only, opened directly with Android's SQLite API. It is copied from assets into the app's no-backup directory under a name containing its content hash, so a new version replaces it cleanly. It holds shows with sort names, episodes, recordings and an FTS4 index over show names and titles. Indexed text and queries drop apostrophes and treat other punctuation as spaces.
- **`user.db`**: Room, with migrations. It holds episode state (heard, position, last played, selected recording), favorites, and the stored details above.

One combined database was rejected because replacing the catalog would put history at risk. Room was rejected for the catalog because it adds schema validation and versioning to a file that is only ever read. Queries spanning both are joined in memory by key, one show or one short list at a time. The show list instead loads the keys of all heard episodes in one query and counts them per show.

FTS4 is used because it is available on every supported Android version, unlike FTS5.

### App stack

Kotlin, Jetpack Compose and a single activity, with `minSdk` 26, `compileSdk` 35 and `targetSdk` 34. Dependencies are created in one small container class; a dependency-injection framework adds little in a one-module app. Settings live in one DataStore file. Debug builds use a separate application ID so they can be installed beside the real app without touching its history.

Android 15 limits data-sync foreground services to 6 hours in 24 for apps targeting SDK 35, and Media3's download service is one. Whole shows can exceed 25 GB, so the app targets 34, where that limit does not apply. Google Play's target requirements are irrelevant to a directly installed app.

A cross-platform framework was rejected because background audio and downloads depend on Android services either way.

### Playback: Media3

Media3 provides ExoPlayer, `MediaSessionService` for background and lock-screen controls, and audio focus.

- URLs are built as `https://archive.org/download/<item>/<path>`, percent-encoding each path segment so that a `/` inside a file name is kept as a separator. The redirect to a storage host is followed at play time and never stored, because hosts change.
- The player holds a short playlist of the previous, current and next playable episodes, updated as playback moves. Queuing the next episode before the current one ends keeps the service in the foreground with the screen off, and gives system controls working previous and next buttons. Starting the next episode only after playback ends was rejected because the service could be stopped in between.
- An early trial on the Android 15 emulator confirmed this: with the screen off and deep idle forced, playback moved from one archive.org episode to the next. Playback must be started through a `MediaController`. Starting the service directly gave it no session to show, and Android ended the app for not entering the foreground.
- Turning off continuous play, and the sleep timer's end-of-episode option, both make the player pause at the end of the current item.
- A file archive.org has withdrawn is reported at once instead of being retried, both when playing and when downloading. Full storage also ends a download at once. Other download errors are retried up to 20 times.
- A player error stops playback, so errors cannot skip through a series. If the next episode cannot be reached offline, the error handling reports it without moving further.
- The service owns saving state. It saves the position every 10 seconds and on pause, seek, episode change and stop. An automatic move to the next item marks the previous one as heard.
- The heard threshold uses the player's duration, or the catalog's if the player has none.

### Downloads: Media3

`DownloadService` and one non-evicting cache store downloads. Playback reads from that cache first but does not write streamed audio to it. Files are kept outside backed-up storage.

- Downloads are identified by item and file name and store the episode's details, so they survive catalog updates.
- `WorkManagerScheduler` restarts the service when its network requirement is met again. Requirements use unmetered networks unless the user allows others.
- Opening the app also resumes unfinished downloads, which covers cases where Android stopped the service or refused to restart it in the background.
- The manifest declares the media-playback and data-sync foreground service permissions. On Android 13 and later, the app asks for notification permission before the first download or playback; both still work if the user declines.

### Installation and backup

The app is installed as a release build signed with one long-lived key kept outside the repository. Android refuses to update an app signed with a different key, and uninstalling it erases the history.

Two protections cover the history:

- **Manual export and restore** through Android's file picker, as a versioned JSON file. A restore validates the whole file and then replaces the data in one transaction. This works without a Google account.
- **Android's automatic backup**, limited to 25 MB per app. The rules include only `user.db`, its write-ahead log files and settings, in both the format for Android 12 and later and the older one. The catalog copy and downloads are in locations that are never backed up, so a rule mistake cannot push the app over the limit.

## Risks / Trade-offs

- [Date links with differing titles may be wrong] → Conflicts are left out, and every remaining link of this kind is reviewed before the catalog is accepted.
- [Matching reads filenames, not audio, so a mislabeled file is linked wrongly] → Accepted; mistakes noticed while listening are fixed in `corrections.json`.
- [Audio reaches only about 14% of surviving episodes] → The app defaults to playable content and shows availability clearly. The recordings table can take other sources later.
- [archive.org may be slow, unavailable, or rename files] → Failures are reported without losing position, downloads allow offline use, and a rebuild refreshes listings.
- [VBR MP3 files without an index seek imprecisely] → A few files are like this: 3 of 231 sampled across all sets, whatever archive.org's "VBR MP3" label says. Media3 assumes the first frame's bitrate for the whole file, so one 13-minute episode showed as 29 minutes and would have resumed in the wrong place. The app recognizes these files from their first 32 KB and has Media3 build an exact index for them while reading. Seeking ahead in them must first load everything before that point. Constant bitrate seeking needs no setting for the others: seeking to 12 seconds before the end left 12.0 to 12.1 seconds in constant and newly indexed files, and 14.1 to 14.5 in files with their own, coarser index.
- [A lost signing key prevents updates] → Document where it is kept and that it needs a backup.
- [Android may stop long background downloads] → Unfinished downloads stay queued and resume by the next time the app is opened. Test a whole-show download on the emulator with the screen off.
- [All testing is on an emulator, which does not reproduce a phone maker's battery management or real headphones and Bluetooth] → Force idle mode and simulate disconnects during testing. Problems specific to a phone may appear only in everyday use; fix them then.
- [Android may warn about or eventually refuse apps with an older target SDK] → The gap is one version. Raise it later by handling the service time limit.
