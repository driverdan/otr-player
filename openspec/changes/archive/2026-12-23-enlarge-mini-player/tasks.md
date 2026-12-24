# Tasks

## 1. Play bar

- [x] 1.1 Enlarge `MiniPlayer` text, minimum height and progress line as set out in design.md; verify a UI test confirms the bar is at least 72dp tall and the title and show name are 18sp and 14sp
- [x] 1.2 Enlarge the play/pause button to 56dp with a 36dp icon; verify a UI test confirms its size, and that tapping it pauses without opening the player
- [x] 1.3 Let problem messages wrap to two lines; verify a UI test shows the longest `PlaybackProblem` message in the bar at 360dp wide without truncation

## 2. Integration checks

- [x] 2.1 On an emulator, view the bar with a short title, a long title, and the largest system font size; verify from screenshots that long titles end in "…", no line is clipped vertically, and the end of a list can still be scrolled into view above the bar
- [x] 2.2 Run `./gradlew test lint` and `./gradlew connectedDebugAndroidTest`; verify all pass

## 3. Review fixes

- [x] 3.1 Always reserve the progress line's height and remove its stop dot; verify a UI test confirms the bar is 76dp with and without a duration
- [x] 3.2 Allow three lines for problem messages; verify a UI test shows every message in full at 360dp wide and 1.5 times the default font size
- [x] 3.3 Rerun unit tests, lint and all instrumented tests; verify all pass, and confirm from a screenshot that the stop dot is gone
