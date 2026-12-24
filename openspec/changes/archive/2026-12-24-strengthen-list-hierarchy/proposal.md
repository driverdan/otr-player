# Proposal

## Why

Episodes in the Listening pane run together. Their titles have the same regular weight as the details below them, their rows vary in height, and nothing separates one from the next. The section headings are smaller than the episode titles, so they do little to break up the list.

## What Changes

- Show episode titles in bold wherever episodes are listed: Listening, Search, a show's episode list and Downloads. This includes episodes no longer in the catalog.
- Make section headings larger and bolder on every screen that has them: Listening, Search, Downloads and episode details.
- Separate neighboring rows within each section of the Listening pane with a thin line.
- Mark section headings as headings for screen readers, so users can jump between sections.

Headings are 18sp bold in the current accent color, with more space above them. The user chose this size over 22sp, which would match the title in the top bar and look stronger than it.

These details were proposed to the user and are assumptions, as the user did not comment on them individually:

- The lines appear only in the Listening pane, include favorite shows, and are omitted after a section's last row.
- The name of a listed show is bold too, because Listening and Search list shows and episodes together. This also affects the Shows tab. The show name in an episode's details stays regular.

Recording file names, download status lines in episode details, settings rows, the play bar and the full player do not change.

## Capabilities

### New Capabilities

- `list-presentation`: How lists of shows and episodes are laid out so that titles, sections and neighboring entries are easy to tell apart.

### Modified Capabilities

None. The contents and order of the lists do not change.

## Impact

- `app/src/main/java/app/otrplayer/ui/Common.kt`: `SectionTitle`, `EpisodeRow` and `MissingEpisodeRow`.
- `app/src/main/java/app/otrplayer/ui/Browse.kt`: `ShowRow`.
- `app/src/main/java/app/otrplayer/ui/EpisodeScreen.kt`: `DownloadRow`, only where it shows an episode title.
- `app/src/main/java/app/otrplayer/ui/Lists.kt`: the Listening pane's sections and its row for favorite shows no longer in the catalog.
- `app/src/androidTest/java/app/otrplayer/UiTest.kt`: new checks for the text styles, headings and lines.
- Slightly fewer entries fit on screen because headings are taller.
- No new dependencies, and no data or playback changes.
