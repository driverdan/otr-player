# Proposal

## Why

Finished downloads can only be deleted one at a time. Because a whole show can be downloaded at once, freeing the storage again can take hundreds of taps.

## What Changes

- Add a "Delete all" button to the "Downloaded" heading on the Downloads screen. It deletes every finished download. The user chose this over also clearing downloads in progress.
- Ask for confirmation first, showing how many downloads will be deleted and how much storage that frees.
- Warn in the confirmation when some of the episodes cannot be downloaded again because the catalog no longer offers them. The user chose to keep this warning. An episode that is still offered, but with a different recording, does not count.

These details were proposed to the user and are assumptions, as the user did not comment on them individually:

- The confirmation says that listening history and favorites are kept.
- Only the downloads that had finished when the user tapped "Delete all" are counted and deleted. One that finishes later is kept.
- The button moves below the heading when large text leaves no room beside it.
- The button is absent when nothing has finished downloading, as is the heading it belongs to.
- Deleting the download of the episode being played has the same effect as deleting it individually.

Deleting a single download stays immediate. Canceling everything in progress, selecting several downloads and deleting by show are out of scope.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `audio-downloads`: adds deleting all finished downloads at once, after confirmation. Existing requirements do not change.

## Impact

- `app/src/main/java/app/otrplayer/ui/Lists.kt`: the button and confirmation in `DownloadsScreen`.
- `app/src/main/java/app/otrplayer/ui/Common.kt`: `SectionTitle`, if it needs to share its row with a button. Other headings keep their appearance.
- `app/src/main/java/app/otrplayer/downloads/Downloads.kt`: removing several downloads in one call.
- `DownloadTest.kt` and `UiTest.kt` in `app/src/androidTest/java/app/otrplayer/`: new checks.
- No new dependencies, and no changes to stored data or the catalog.
