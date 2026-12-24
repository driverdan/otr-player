# Tasks

## 1. Titles and headings

- [x] 1.1 In `UiTest.kt`, move the `layout()` helper out of `MiniPlayerTest` so other test classes can read a text's style, looking in the unmerged tree because rows merge their children; verify the existing `MiniPlayerTest` checks still pass
- [x] 1.2 Make the title bold in `EpisodeRow` and `MissingEpisodeRow` (`Common.kt`), and in `DownloadRow` (`EpisodeScreen.kt`) only when `showEpisode` is true; verify UI tests find bold titles and regular details, including the show name, in Listening, Search, a show's episode list and Downloads, including an episode no longer in the catalog, and that the title of a catalog episode without audio keeps its muted color; use titles that appear once on screen, or select among the matches
- [x] 1.3 Make the show name bold in `ShowRow` (`Browse.kt`) and in the Listening pane's row for a favorite show no longer in the catalog (`Lists.kt`); verify a UI test finds both in bold
- [x] 1.4 Change `SectionTitle` (`Common.kt`) to 18sp bold in the current accent color, with a line height to suit and more space above, and mark it as a heading in its semantics; verify a UI test of `SectionTitle` alone confirms the size, weight, heading semantics and color (compared with the theme's primary color read in the same composition), and that a long heading at 360dp wide and twice the default font size is not cut off

## 2. Lines in the Listening pane

- [x] 2.1 In `Lists.kt`, draw a `HorizontalDivider` below every row except the last in each section, including favorite shows and entries no longer in the catalog, without changing the list keys or the shared rows, and give each line a test tag so tests can count it; verify a UI test with one section, short enough to fit on screen, finds two lines for three entries, one after the bottom entry is removed, and none for a single entry. Use favorite episodes for this, because removing one does not move it to another section

## 3. Integration checks

- [x] 3.1 On an emulator, view Listening with every section filled, plus Shows, Search, a show's episode list, Downloads and an episode's details, in light and dark themes and at the largest system font size; verify from screenshots that headings outrank the titles below them but not the top bar title or the title in episode details, unplayable episodes still look unavailable, the lines are visible in both themes, and no text is clipped
- [x] 3.2 Run `./gradlew test lint` and `./gradlew connectedDebugAndroidTest`; verify all pass, including existing tests that expect entries to be on screen below the taller headings
