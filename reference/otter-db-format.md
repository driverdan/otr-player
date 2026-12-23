# `otter.db` Format Specification

Specification of the `otter.db` Old Time Radio catalog database, the data file of
**OTTER**, a Windows program whose database is maintained by the Old Time Radio
Researchers Group (OTRR).

Status: verified against

- the sample file (9,020,969 bytes, SHA-256
  `ef274bb472d9c401b6cbcdd44a52cad69338c92ee634a8face034946f436eea0`), called
  "the sample" below;
- an older database (2004, 4,229,261 bytes) bundled with the OTTER download, which
  follows the same layout and rules;
- static disassembly of `otter.exe` (2003): its database writer, date parser and
  date-index code.

Counts refer to the sample unless stated otherwise.

---

## 1. Overview

`otter.db` is a self-contained, single-file binary database of radio program
metadata (no audio, not SQLite).

| Content | Count |
|---|---|
| Programs (shows) | 2,296 |
| Episode records | 212,886 |
| — in the date index | 174,739 |
| — flagged as known to exist | 126,044 |
| — with an empty title | 35,411 |
| Date index entries | 23,512 (1924-06-26 to 2018-11-11) |

Conventions:

- All integers are **little-endian** with no alignment padding. OTTER treats them as
  signed, so `0xFFFF` and `0xFFFFFFFF` are −1.
- Strings are **NUL-terminated**, mostly ASCII. Non-ASCII title bytes are consistent
  with **CP1252** (smart quotes `0x91–0x94`, `0xE9` é, `0xF1` ñ, …). All show names in
  the sample are ASCII.
- A **slot** is the zero-based position of a record in the episode table.

## 2. Provenance

OTTER compiles the database from one text log per show. Its 2004 manual says the logs
were based "for the most part" on
[Jerry Haendiges' Vintage Radio Logs](https://otrsite.com/radiolog/index.html). OTRR
[credits](https://otrr.org/pg02d_logCredit.htm) its own researchers with creating or
providing most of the later ones. Haendiges' pages are therefore useful for comparison
but are not the direct source, and rows will not always match.

The sample is byte-identical to the copy OTRR serves at
`https://otrr.org/OTTER/otter.db` (last modified 2017-12-22, checked 2026-12-23).

### 2.1 Text log line format

From the manual, section 15:

```text
* 99/07/11  173 Ulterior Motive and Incident at Crofton Wells
```

| Column | Content | Database field |
|---|---|---|
| 1 | `*` = known to exist, space = not known to exist | `exists` |
| 3–10 | date, `YY/MM/DD` (`x` for unknown digits, see §5.2) | `year`, `month`, `day` |
| 12–15 | episode number, if known | `ep_num` |
| 17– | title | `title` |

The show name comes from the log's file name. On import, a leading "The" is moved to
the end, but the sample is inconsistent: 416 names start with `The ` and 25 end with
`, The`.

## 3. File layout

| Offset (dec) | Offset (hex) | Size | Section |
|---|---|---|---|
| 0 | `0x000000` | 13 B | Header |
| 13 | `0x00000D` | 63,362 B | Program catalog (§4) |
| 63,375 | `0x00F78F` | 8,745,986 B | Episode records (§5) |
| 8,809,361 | `0x866B91` | 211,608 B | Date index (§6) |
| 9,020,969 | `0x89A629` | — | EOF |

Header:

| Offset | Type | Name | Sample value |
|---|---|---|---|
| 0 | u8 | always `0x00` (written as a constant) | 0 |
| 1 | u32 | `show_count` | 2,296 |
| 5 | u32 | `episode_count` | 212,886 |
| 9 | u32 | `date_count` | 23,512 |

Sections are contiguous. The catalog and episode records have variable length, so the
start of the episode table is only known after parsing the catalog. The date index
starts at `EOF − 9 × date_count`.

## 4. Program catalog

`show_count` entries, in approximately case-insensitive name order. The order is not
strict (e.g. `Abbott And Costello Children's Show` precedes `Abbott and Costello`), so
do not binary search it by name.

```text
name         cstring
ep_count     u16       number of episodes in this show
first_slot   u32       slot of the first episode in the show's list (§5.3)
```

`first_slot` is a **list head, not necessarily the start of the show's block**. In 17
shows (e.g. *Duffy's Tavern*) the block starts 1–4 slots earlier. If you need the
block start, use the running sum of `ep_count` over the preceding shows.

## 5. Episode records

`episode_count` variable-length records:

```text
show_id        u16       zero-based index into the program catalog
exists         u8        1 = known to exist, 0 = not
year           u16  ┐
month          u16  ├    see §5.2
day            u16  ┘
ep_num         u16       episode number, 0xFFFF = none
title          cstring   may be empty
next_in_show   u32       slot of the show's next episode, 0xFFFFFFFF = end (§5.3)
next_on_date   u32       slot of the next record on this date, 0xFFFFFFFF = end or
                         not indexed (§5.4)
```

### 5.1 Fields

- `exists` is what OTTER's interface calls "available". It says nothing about whether
  a particular collection or seller has the episode.
- `ep_num` comes from the log. Numbers can have gaps, and 49,154 records have none.
- An empty `title` means the title is unknown. Titles also contain log artifacts such
  as credit lines (`(This Log was originally prepared by …)`), prefixes (`Xxx) `,
  `X) `, `--- `), suffixes (` (2)`) and stray leading or trailing whitespace.

### 5.2 Date encoding

Each part is stored separately. `D` is a known digit:

| Log text | Stored value | Meaning |
|---|---|---|
| `DD` | 0–99 | known |
| `Dx` | 100 + 10 × D | second digit unknown (`3x` → 130) |
| `xD` | 200 + D | first digit unknown (`x8` → 208) |
| `xx` | 300 (`0x012C`) | unknown |

Years have two digits. **0–19 mean 2000–2019 and 20–99 mean 1920–1999.** The same
pivot applies to decades: 130 is the 1930s and 100 is the 2000s.

These must be read as u16. Reading only the low byte turns the unknown value 300 into
44, which looks like the year 1944.

| Parts equal to 300 | Records |
|---|---|
| none | 174,748 |
| month and day | 15,530 |
| day only | 1,424 |
| month only | 15 |
| year and month | 2 |
| year only | 1 |
| all three | 21,166 |

A record with no part equal to 300 can still be partly unknown: nine have a 1xx or 2xx
code in the month or day. Known dates are not validated either, so impossible ones
such as 1954-02-30 occur.

### 5.3 Show lists

Records are grouped into one contiguous block per show, in catalog order. The intended
order **within** a show is the linked list: start at `first_slot` and follow
`next_in_show` until `0xFFFFFFFF`. Each list visits every record in the show's block
exactly once, `ep_count` in total.

In most shows the list is simply slot order, so `next_in_show` is usually `slot + 1`.
In 69 shows some links are reordered, mainly among records with the same date.

### 5.4 Same-date lists

All indexed records with the same date, across all shows, form another linked list. Its
head is in the date index (§6), and it always runs from higher to lower slots because
each record is inserted at the head as the database is built.

A record is indexed only if:

```text
year < 100 and month <= 12 and day <= 31
```

Other records have `next_on_date = 0xFFFFFFFF`. That value alone does not distinguish
an unindexed record from the last one in a list; test the date instead.

### 5.5 Example record

*Death Valley Days*, slot 47667:

```text
e5 01                    show_id 485 = "Death Valley Days"
00                       exists: no
2b 00 07 00 01 00        1943-07-01
91 02                    ep_num 657
"Hidden Treasure of Cucamonga\0"
34 ba 00 00              next_in_show 47668
77 54 00 00              next_on_date 21623 (Bob Burns Show, The)
```

## 6. Date index

`date_count` fixed-size entries of 9 bytes, one per distinct indexed date:

```text
year        u8     two-digit year (0–19 = 2000–2019)
month       u8
day         u8
count       u16    number of records on this date
head_slot   u32    first record in the date's list (§5.4)
```

Entries are **sorted by date** after applying the year pivot: the sample runs from
1924 to 1999 and then from 2000 to 2018. The index can be binary searched. There is no
hashing.

The largest `count` is 90 (1939-09-21, mostly *WJSV Complete Broadcast Day*). Of the
23,512 entries, 23,508 are real calendar dates and 4 are impossible:
1940-09-31, 1954-02-30, 1957-02-29, 1957-09-31.

To list everything aired on a date, find its entry and follow `next_on_date` from
`head_slot`.

## 7. Verified invariants

All of these hold with no exceptions in both the sample and the 2004 database:

1. The three sections parse to exactly the header counts and end exactly at EOF.
2. `Σ ep_count == episode_count`, and every record's `show_id` matches the block it
   is in.
3. Following `next_in_show` from `first_slot` visits every record of the show once.
4. A record's date is in the index if and only if it meets the rule in §5.4.
5. Following `next_on_date` from `head_slot` visits exactly the records with that
   date, `count` in total, in descending slot order.
6. Index dates are unique and strictly ascending after applying the year pivot.

## 8. Reference parser

```python
import struct
from bisect import bisect_left

END = 0xFFFFFFFF


def parse_otter(path):
    with open(path, 'rb') as f:
        data = f.read()
    zero, n_shows, n_eps, n_dates = struct.unpack_from('<BIII', data, 0)
    assert zero == 0
    pos = 13

    shows = []
    for _ in range(n_shows):
        end = data.index(b'\0', pos)
        ep_count, first_slot = struct.unpack_from('<HI', data, end + 1)
        shows.append(dict(name=data[pos:end].decode('cp1252', 'replace'),
                          ep_count=ep_count, first_slot=first_slot))
        pos = end + 7

    episodes = []
    for _ in range(n_eps):
        show_id, exists, year, month, day, ep_num = struct.unpack_from(
            '<HBHHHH', data, pos)
        end = data.index(b'\0', pos + 11)
        next_in_show, next_on_date = struct.unpack_from('<II', data, end + 1)
        episodes.append(dict(
            show_id=show_id, exists=bool(exists),
            year=year, month=month, day=day,        # raw codes, see §5.2
            ep_num=None if ep_num == 0xFFFF else ep_num,
            title=data[pos + 11:end].decode('cp1252', 'replace'),
            next_in_show=next_in_show, next_on_date=next_on_date))
        pos = end + 9

    dates = []
    for _ in range(n_dates):
        year, month, day, count, head_slot = struct.unpack_from('<BBBHI', data, pos)
        dates.append(dict(date=(full_year(year), month, day),
                          count=count, head_slot=head_slot))
        pos += 9
    assert pos == len(data)
    return shows, episodes, dates


def full_year(yy):
    """Two-digit year (0-99) to calendar year."""
    return yy + (2000 if yy < 20 else 1900)


def format_part(value):
    """Date part as log text: 43 -> '43', 130 -> '3x', 208 -> 'x8', 300 -> 'xx'."""
    if value >= 300:
        return 'xx'
    if value >= 200:
        return f'x{value - 200}'
    if value >= 100:
        return f'{(value - 100) // 10}x'
    return f'{value:02d}'


def follow(episodes, slot, link):
    while slot != END:
        yield slot
        slot = episodes[slot][link]


def show_episodes(shows, episodes, show_id):
    """Slots of a show's episodes, in log order."""
    return list(follow(episodes, shows[show_id]['first_slot'], 'next_in_show'))


def same_day(episodes, dates, year, month, day):
    """Slots of all records on a date, e.g. same_day(eps, dates, 1943, 7, 1)."""
    key = (year, month, day)
    i = bisect_left(dates, key, key=lambda d: d['date'])     # Python 3.10+
    if i == len(dates) or dates[i]['date'] != key:
        return []
    return list(follow(episodes, dates[i]['head_slot'], 'next_on_date'))
```

## 9. References

- [OTTER page and downloads](https://otrr.org/pg02b_otter.htm) (OTRR)
- [Unofficial Guide to Otter, v4.0, January 2004](https://www.otrr.org/OTTER/Guide_to_Otter_V4_20040130.pdf) (PDF)
- [OTRR log credits](https://otrr.org/pg02d_logCredit.htm)
- Haendiges logs for comparison:
  [Death Valley Days](https://otrsite.com/logs/logd1015.htm),
  [Meet the Press](https://otrsite.com/logs/logm1041.htm),
  [You Are There / CBS Is There](https://otrsite.com/logs/logy1002.htm)
