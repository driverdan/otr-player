# Design

## Context

`MiniPlayer` in `PlayerScreen.kt` sets no height. Its size comes from two lines of text (`titleSmall`, `bodySmall`), 8dp of vertical padding and a 2dp progress line. It sits in the `Scaffold` bottom bar in `App.kt`, which passes the bar's measured height to the screens as padding, so a taller bar needs no change there. The app uses the default Material type scale. See proposal.md for motivation.

## Goals / Non-Goals

**Goals:**
- Confine the change to `MiniPlayer` and its button.

**Non-Goals:**
- Changing the app-wide type scale, which would alter every screen.
- Adding controls such as skip or next to the bar.

## Decisions

**Minimum height, not fixed.** The content row gets a minimum height of 72dp, with text centered vertically and 8dp of vertical padding. The end padding is 8dp, which suits the larger button. With a 4dp progress line, the bar is about 76dp. A fixed height would clip text at large system font sizes.

**Text styles.** The title uses `titleMedium` with its size set to 18sp and line height to 24sp. The show name and problem message use `bodyMedium` (14sp). The nearest stock title sizes are 16sp, a slight increase, and 22sp, which cuts off far more titles.

**One-line title.** Wrapping to two lines would shift the lists above whenever the episode changed. The full title is one tap away in the player.

**Progress line.** Its 4dp is always reserved, because recordings without a catalog duration get one only after loading, and the lists above would shift. Material's stop dot is turned off: at 4dp it stands out, and the track behind it is the same color as the bar.

**Problem messages wrap.** The longest message is 61 characters and would be cut off on one line at 14sp. At the default font size it needs two lines, and the bar grows by about 8dp while it is shown. `maxLines` is 3 when a problem is shown, to leave room for larger system fonts, and 1 otherwise.

**Button.** A 56dp `IconButton` with a 36dp icon, matching the icon size in the full player.

## Risks / Trade-offs

- [Less room for lists] → About 22dp, only while an episode is loaded.
- [Fewer title characters fit] → Accepted; the full player shows the whole title.
