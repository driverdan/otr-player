#!/usr/bin/env python3
"""Convert an OTTER otter.db file to a SQLite database.

Usage: otter_to_sqlite.py [INPUT] [OUTPUT] [--force]

The input format is described in otter-db-format.md.
"""
import argparse
import datetime
import os
import sqlite3
import struct
import sys
from pathlib import Path

END = 0xFFFFFFFF
NO_EPISODE_NUMBER = 0xFFFF

SCHEMA = """
CREATE TABLE shows (
    id             INTEGER PRIMARY KEY,   -- zero-based index in otter.db
    name           TEXT NOT NULL,
    episode_count  INTEGER NOT NULL
);

CREATE TABLE episodes (
    id              INTEGER PRIMARY KEY,  -- zero-based slot in otter.db
    show_id         INTEGER NOT NULL REFERENCES shows(id),
    position        INTEGER NOT NULL,     -- 1-based order within the show's log
    episode_number  INTEGER,              -- NULL if none
    title           TEXT,                 -- NULL if unknown
    known_to_exist  INTEGER NOT NULL CHECK (known_to_exist IN (0, 1)),
    air_date        TEXT,                 -- YYYY-MM-DD, NULL unless a complete, real date
    date_text       TEXT NOT NULL,        -- as logged, x = unknown digit: 1943-07-xx, 193x-xx-xx
    year            INTEGER,              -- NULL unless fully known, as are month and day
    month           INTEGER,
    day             INTEGER
);
"""

INDEXES = """
CREATE INDEX shows_name ON shows(name COLLATE NOCASE);
CREATE UNIQUE INDEX episodes_show_position ON episodes(show_id, position);
CREATE INDEX episodes_air_date ON episodes(air_date);
CREATE INDEX episodes_year_month_day ON episodes(year, month, day);
"""


class FormatError(Exception):
    """The input is not a valid otter.db file."""


def part_text(value):
    """Date part as log text: 43 -> '43', 130 -> '3x', 208 -> 'x8', 300 -> 'xx'."""
    if value >= 300:
        return "xx"
    if value >= 200:
        return f"x{value - 200}"
    if value >= 100:
        return f"{(value - 100) // 10}x"
    return f"{value:02d}"


def decode_date(year, month, day):
    """Return (air_date, date_text, year, month, day) for the stored date codes."""
    yy = part_text(year)
    if yy[0] == "x":
        century = "xx"
    else:
        century = "20" if yy[0] in "01" else "19"    # 00-19 are 2000-2019
    date_text = f"{century}{yy}-{part_text(month)}-{part_text(day)}"

    full_year = int(century + yy) if year < 100 else None
    month = month if month < 100 else None
    day = day if day < 100 else None
    air_date = None
    if None not in (full_year, month, day):
        try:
            air_date = datetime.date(full_year, month, day).isoformat()
        except ValueError:
            pass    # the logs contain a few impossible dates, e.g. 1954-02-30
    return air_date, date_text, full_year, month, day


def parse(data):
    """Return (shows, episodes) as lists of rows matching the SQLite tables."""
    zero, n_shows, n_episodes, n_dates = struct.unpack_from("<BIII", data, 0)
    if zero != 0:
        raise FormatError("unexpected first byte")
    pos = 13

    shows, heads = [], []
    for show_id in range(n_shows):
        end = data.index(b"\0", pos)
        count, head = struct.unpack_from("<HI", data, end + 1)
        shows.append((show_id, data[pos:end].decode("cp1252", "replace"), count))
        heads.append(head)
        pos = end + 7

    records = []
    for _ in range(n_episodes):
        show_id, exists, year, month, day, number = struct.unpack_from("<HBHHHH", data, pos)
        end = data.index(b"\0", pos + 11)
        next_in_show, _next_on_date = struct.unpack_from("<II", data, end + 1)
        title = data[pos + 11:end].decode("cp1252", "replace")
        records.append((show_id, exists, year, month, day, number, title, next_in_show))
        pos = end + 9

    if pos + 9 * n_dates != len(data):
        raise FormatError("file size does not match the header counts")

    # The date index is not converted; SQLite's own indexes replace it.
    # Each show's episode order is a linked list, not necessarily slot order.
    positions = [None] * n_episodes
    for show_id, name, count in shows:
        slot, position = heads[show_id], 0
        while slot != END:
            if (slot >= n_episodes or positions[slot] is not None
                    or records[slot][0] != show_id):
                raise FormatError(f"broken episode list for show {name!r}")
            position += 1
            positions[slot] = position
            slot = records[slot][7]
        if position != count:
            raise FormatError(f"wrong episode count for show {name!r}")
    if None in positions:
        raise FormatError("some episodes are not in any show's list")

    episodes = []
    for slot, (show_id, exists, year, month, day, number, title, _) in enumerate(records):
        episodes.append((
            slot, show_id, positions[slot],
            None if number == NO_EPISODE_NUMBER else number,
            title or None, int(bool(exists)), *decode_date(year, month, day)))
    return shows, episodes


def write_sqlite(path, shows, episodes):
    db = sqlite3.connect(path)
    try:
        db.executescript(SCHEMA)
        with db:
            db.executemany("INSERT INTO shows VALUES (?, ?, ?)", shows)
            db.executemany(
                "INSERT INTO episodes VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)", episodes)
        db.executescript(INDEXES)
        db.execute("ANALYZE")
        db.commit()
    finally:
        db.close()


def main():
    parser = argparse.ArgumentParser(description="Convert an OTTER otter.db file to SQLite.")
    parser.add_argument("input", nargs="?", type=Path, default=Path("otter.db"),
                        help="OTTER database (default: otter.db)")
    parser.add_argument("output", nargs="?", type=Path,
                        help="SQLite file to create (default: input name with .sqlite)")
    parser.add_argument("-f", "--force", action="store_true",
                        help="replace the output file if it exists")
    args = parser.parse_args()
    output = args.output or args.input.with_suffix(".sqlite")

    if output.exists():
        if args.input.exists() and output.samefile(args.input):
            sys.exit("error: input and output are the same file")
        if not args.force:
            sys.exit(f"error: {output} already exists (use --force to replace it)")

    # Build beside the output and rename, so a failure never leaves a partial file.
    temp = output.with_name(f".{output.name}.{os.getpid()}.tmp")
    try:
        shows, episodes = parse(args.input.read_bytes())
        write_sqlite(temp, shows, episodes)
        os.replace(temp, output)
    except (FormatError, ValueError, struct.error) as e:
        sys.exit(f"error: {args.input} is not a valid otter.db file: {e}")
    except (OSError, sqlite3.Error) as e:
        sys.exit(f"error: {e}")
    finally:
        temp.unlink(missing_ok=True)
    print(f"Wrote {len(shows):,} shows and {len(episodes):,} episodes to {output}")


if __name__ == "__main__":
    main()
