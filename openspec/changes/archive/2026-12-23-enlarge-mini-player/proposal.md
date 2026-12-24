# Proposal

## Why

The play bar above the bottom tabs is thin (about 54dp) and uses small text (14sp title, 12sp show name). It is hard to read and a small target for a control that is used constantly.

## What Changes

- Make the play bar taller, about 76dp at the default font size.
- Show the episode title at 18sp and the show name at 14sp.
- Enlarge the play/pause button and thicken the progress line to suit the taller bar.
- Keep the bar the same height whether or not the episode's duration is known, and remove the dot at the end of the progress line.
- Keep the title on one line, shortened with "…" when it does not fit. This is an assumption: wrapping to two lines was considered and the user has not stated a preference.
- Let playback problem messages use up to three lines, so the larger text does not cut them off.

The full player screen, the bottom tabs and the bar's behavior when tapped do not change.

## Capabilities

### New Capabilities

- `mini-player`: The play bar shown above the bottom tabs: its contents, legibility and controls.

### Modified Capabilities

None.

## Impact

- `app/src/main/java/app/otrplayer/ui/PlayerScreen.kt`: the `MiniPlayer` composable and its play/pause button.
- `app/src/androidTest/java/app/otrplayer/UiTest.kt`: new checks for the bar's size and its messages.
- Lists have about 22dp less visible height while an episode is loaded.
- No new dependencies, and no data or playback changes.
