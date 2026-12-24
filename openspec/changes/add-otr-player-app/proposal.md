# Proposal

## Why

`otter.sqlite` catalogs 212,886 Old Time Radio episodes but contains no audio, and generic podcast or music apps cannot show which episodes of a series survive, which have been heard, or where to resume. A personal Android app can join this catalog to the OTRR sets on archive.org to find, play and track shows in one place.

## What Changes

- Add a catalog build tool that runs on a computer, matches audio files in archive.org's OTRR singles sets to catalog episodes, and produces the catalog bundled with the app plus a report of uncertain and unmatched files.
- Add an Android app that:
  - browses and searches the full catalog, marking which episodes have audio;
  - streams episodes, with background playback, system media controls and a sleep timer;
  - downloads episodes for offline listening;
  - tracks heard state, resume position and progress through each series;
  - marks favorite shows and episodes;
  - exports and restores history and favorites as a file.
- Keep personal data separate from the catalog so that catalog updates do not erase it.

Out of scope for this change:

- archive.org items other than OTRR singles sets, OTRR sets that combine several shows, and importing the user's own audio files
- ratings, notes, and tracking of an owned collection
- accounts, sync between devices, and public distribution
- automatically moving history to an episode whose catalog details have changed
- custom playlists, browsing by calendar date, Android Auto and casting

## Capabilities

### New Capabilities

- `catalog-data`: matching archive.org audio to catalog episodes and producing the app's catalog, including match quality rules and reporting
- `catalog-browsing`: browsing and searching shows and episodes, and showing audio availability
- `audio-playback`: streaming, playback controls, background playback, continuing through a series and a sleep timer
- `audio-downloads`: saving, playing and removing episodes on the device
- `listening-history`: heard state, resume positions, series progress, keeping this data across catalog updates, and export and restore
- `favorites`: marking and listing favorite shows and episodes

### Modified Capabilities

None. The project has no existing specs.

## Impact

- **New code**: an Android project and a Python catalog build tool. The repository currently has only the catalog, its source data and a converter.
- **Existing data**: `otter.sqlite` is read as input and is not modified.
- **External service**: archive.org's search, metadata and download endpoints. The build tool uses the first two; the app uses only downloads.
- **Coverage**: a trial over 237 OTRR sets (25,392 MP3 files) reached 17,641 of the 126,044 episodes known to exist, about 14%. That figure includes some wrong links that the final rules will reject. The trial missed about 60 further sets, including most of Jack Benny. It also left out 75 sets (5,426 files) whose names did not match a show; some of those are compilations or likely duplicates, so they will add fewer episodes than files.
- **Licensing**: most sets carry Creative Commons non-commercial licenses and 73 state none. This suits personal use; public distribution would need a separate review.
