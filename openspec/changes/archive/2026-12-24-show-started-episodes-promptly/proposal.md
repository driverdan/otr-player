# Proposal

## Why

An episode the user starts can take a long time to appear under "Continue listening". On a phone it took about 19 seconds. It can also be added out of sight, so that the user has to scroll up to find it.

Both have a known cause:

- An episode is listed once a position is saved for it, and the first save during playback comes 10 seconds after the sound starts. Loading time comes on top.
- When a section is added at the top of the Listening pane, the list sometimes keeps showing what was at the top before, which leaves the new section above the visible part. This happened in 5 of 13 runs on an emulator. It is also why the test `favoritesAreExplainedUntilOneIsAdded` fails now and then.

## What Changes

- Save the position about 1 second after the sound starts, then every 10 seconds as now. The episode then appears under "Continue listening" and in the history almost as soon as it is heard.
- Keep the Listening pane at its top when entries are added there, if the user has not scrolled down. If they have, what they are looking at stays in place.
- Do not overwrite an episode's position with 0 when another is started after the player was stopped and emptied. The app does this only while restoring a backup, when saving is off, so users are not known to be affected. It was found because it made a test fail during this change.

These details are assumptions the user has not commented on:

- The episode still does not appear while it is loading, because nothing has been heard yet and playback may fail.
- An episode played for only a second or so is listed. This is already the case when it is paused or left early, because that saves its position.

Loading time, the order and contents of the sections, and the other screens do not change.

A trial of both fixes kept the section visible in 16 of 16 runs and passed the existing playback tests.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `listening-history`: "Continue listening" also says how soon a started episode appears.
- `list-presentation`: adds how the Listening pane behaves when its contents change while it is open.

## Impact

- `app/src/main/java/app/otrplayer/playback/PlaybackService.kt`: when the position is saved during playback.
- `app/src/main/java/app/otrplayer/ui/Lists.kt`: the scroll position in `ListeningScreen`.
- `PlaybackTest.kt` and `UiTest.kt` in `app/src/androidTest/java/app/otrplayer/`: new checks.
- One more small database write each time playback starts or continues after a pause or loading.
- No new dependencies, and no changes to stored data.
- Lets the last task of `delete-all-downloads`, which needs the whole device suite to pass, be completed.
