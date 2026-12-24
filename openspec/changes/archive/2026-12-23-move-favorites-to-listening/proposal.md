# Proposal

## Why

The "Downloads" tab label is cut off, appearing as "Downloa", on a 360dp-wide phone at the default text size. Five tabs leave each label 57.6dp, and "Downloads" needs about 65dp. Four tabs leave 76dp. Favorites are a way back to something to listen to, so they fit in the Listening pane, and moving them there leaves room for the remaining labels.

## What Changes

- Remove the Favorites tab and its pane, leaving four tabs: Listening, Shows, Search and Downloads.
- Show favorites in the Listening pane, below "Continue listening" and above "History", as "Favorite shows" and "Favorite episodes". When nothing is in progress, favorites come first.
- When there are no favorites but other entries exist, show a "Favorites" heading with the text "Tap the heart on a show or an episode to add it here."
- When the pane has nothing at all to show, use one message: "Episodes you play and your favorites appear here. Choose an episode under Shows to begin, or tap the heart on a show or an episode to add it to your favorites."
- Keep "No longer in the catalog" as the last section. It holds only listening records; missing favorites stay in the favorites sections with their remove button.

Assumptions:

- The "Favorites" heading and explanation stay in the pane, between "Continue listening" and "History", until the user adds a favorite.
- An episode that is in progress and also a favorite appears in both places.
- Favorites are listed in full, so a long list pushes "History" down. Collapsing the list is left until it proves necessary.

Out of scope: tab labels at enlarged text sizes. "Downloads" is estimated to be cut off again from about 1.15 times the default size on a 360dp-wide phone.

Marking favorites, their saved data, and export and restore do not change.

## Capabilities

### New Capabilities

- `app-navigation`: The bottom tabs: which panes they open and the legibility of their labels.

### Modified Capabilities

- `favorites`: Adds where favorites are listed and how they are arranged with the other Listening sections. This capability is defined by the completed change `add-otr-player-app`, which is not yet archived, so it is not under `openspec/specs/` yet. Its existing requirements stay as they are.

## Impact

- `app/src/main/java/app/otrplayer/ui/Lists.kt`: `ListeningScreen` gains the favorites sections, and `FavoritesScreen` is removed.
- `app/src/main/java/app/otrplayer/ui/App.kt`: the Favorites tab, route and destination are removed.
- `app/src/androidTest/java/app/otrplayer/UiTest.kt`: tests that open the Favorites tab or expect the old empty message change.
- `add-otr-player-app` must be archived before this change is archived. Implementation does not depend on it.
- No new dependencies, and no database or backup format changes.
