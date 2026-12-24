# Catalog build tool

Matches the MP3s in archive.org's OTRR singles sets to the episodes in `otter.sqlite` and
writes the catalog that ships with the app. It needs only Python; it was tested with 3.12.

Run these from the repository root:

```sh
python3 tools/catalog/catalog.py build              # write app/src/main/assets/catalog.db
python3 tools/catalog/catalog.py fetch --refresh    # download all archive.org listings again
python3 tools/catalog/catalog.py sample --count 100 # print random links to check by eye
python3 -m unittest discover -s tools/catalog/tests # run the tests
```

`build` works offline from the saved listings and gives the same file every time. If a refresh
finds new sets, they must be mapped to a show in `aliases.json`
unless their name matches one.

## Files

| Path | Purpose |
|---|---|
| `listings/` | saved archive.org listings, one per set |
| `aliases.json` | the show of each set whose name does not match one, or why a set is excluded |
| `corrections.json` | links and exclusions decided by hand; these override the rules |
| `lengths.json` | measured lengths, in seconds, of files whose length archive.org lists wrongly |
| `report/report.md` | written by each build: totals, unlinked files, conflicts, number and title differences |

To fix a wrong link, find the file in the report and add an entry to `corrections.json`. Under
`links`, give `item`, `file` and `episode`, which is the episode's key. The report shows keys,
and `sqlite3 app/src/main/assets/catalog.db "SELECT key, date_text, title FROM episodes WHERE
title LIKE '%...%'"` finds others. Under `exclude`, give `item`, `file` and `reason`. The build
stops if an entry names a file or episode that does not exist.

## Matching rules

A file is linked if, in this order:

1. `corrections.json` says so;
2. its date and title fit an episode;
3. its date fits one episode and its title does not belong to a different one. If it does, the
   file is linked only when its title and number together identify one episode;
4. its number and title fit one episode;
5. its title belongs to only one episode of the show. If its number belongs to a different one,
   the title must also be most of the filename's text.

An episode number alone is never enough. The full rules are in the change's `design.md`.

## Review, 2026-12-23

The riskiest kinds of link were checked in full and the others by sample, by comparing filenames
with catalog details. Most of the 26,471 links were not looked at one by one. No audio was
played, so a file that is itself mislabeled would not have been noticed.

| Links | Checked | Wrong or unsettled |
|---|---|---|
| Date only | all 850 | 65 (7.6%), corrected or excluded |
| Conflicts between date and title | all 250 | 143 linked by hand, 76 kept as the rules linked them, 31 left out |
| Title only, mixed collection | all 29 | 10, excluded |
| Title only, other sets | all the rest | 11: 7 linked by hand, 4 excluded |
| Title and number, dates over 400 days apart | all | 0 seen; most look like repeats or a differently dated run |
| Random sample of all but date-only links | 100 | 1, excluded |

The result compared with the trial that planned the work:

| | Trial | Final |
|---|---|---|
| Sets with a show | 162 of 237 | 289 of 296 |
| Playable episodes known to exist | 17,641 | 22,586 |

The increase comes from about 60 sets the trial's search missed, including Jack Benny and
Johnny Dollar, and from mapping the sets whose names did not match a show.
