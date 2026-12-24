"""Build the app's catalog.db and the match report."""
import hashlib
import os
import random
import re
import sqlite3
import unicodedata
from collections import Counter, defaultdict
from pathlib import Path

from errors import BuildError
from matching import (Corrections, Episode, Show, ShowFinder, item_names, match_file, normalize,
                      parse_length, read_filename, select_recordings)

SCHEMA_VERSION = 1

SCHEMA = """
CREATE TABLE shows (
    id              INTEGER PRIMARY KEY,
    key             TEXT NOT NULL UNIQUE,   -- stable across builds
    name            TEXT NOT NULL,
    sort_name       TEXT NOT NULL,          -- lowercase, without a leading or trailing article
    episode_count   INTEGER NOT NULL,
    playable_count  INTEGER NOT NULL
);
CREATE TABLE episodes (
    id              INTEGER PRIMARY KEY,
    key             TEXT NOT NULL UNIQUE,   -- stable across builds
    show_id         INTEGER NOT NULL REFERENCES shows(id),
    position        INTEGER NOT NULL,       -- order within the show
    episode_number  INTEGER,
    title           TEXT,
    date_text       TEXT NOT NULL,          -- YYYY-MM-DD, with x for unknown digits
    known_to_exist  INTEGER NOT NULL,
    playable        INTEGER NOT NULL
);
CREATE TABLE recordings (
    id              INTEGER PRIMARY KEY,
    episode_id      INTEGER NOT NULL REFERENCES episodes(id),
    rank            INTEGER NOT NULL,       -- 0 is the default recording
    item            TEXT NOT NULL,          -- archive.org identifier
    file            TEXT NOT NULL,          -- path within the item
    duration_ms     INTEGER,
    size            INTEGER NOT NULL
);
CREATE VIRTUAL TABLE show_search USING fts4(content="", name);
CREATE VIRTUAL TABLE episode_search USING fts4(content="", title);
"""

INDEXES = """
CREATE INDEX shows_sort_name ON shows(sort_name);
CREATE UNIQUE INDEX episodes_show_position ON episodes(show_id, position);
CREATE INDEX episodes_playable ON episodes(show_id, position) WHERE playable;
CREATE UNIQUE INDEX recordings_episode ON recordings(episode_id, rank);
CREATE UNIQUE INDEX recordings_file ON recordings(item, file);
"""


def _hash(*parts):
    text = "\x1f".join("" if p is None else str(p) for p in parts)
    return hashlib.sha256(text.encode()).hexdigest()[:16]


def show_key(name):
    return _hash("show", name.strip().lower())


def episode_keys(rows):
    """Keys for one show's episodes: (show key, date text, number, title) in catalog order."""
    seen = Counter()
    for show, date_text, number, title in rows:
        identity = (show, date_text, number, normalize(title or ""))
        yield _hash("episode", *identity, seen[identity])
        seen[identity] += 1


def sort_name(name):
    name = re.sub(r"\s+", " ", name.strip().lower())
    name = re.sub(r"^(?:the|an|a) (?=.)", "", name)
    return re.sub(r", ?(?:the|an|a)$", "", name)


def search_text(text):
    """Lowercase words; the app prepares queries in the same way."""
    text = unicodedata.normalize("NFKD", text)
    text = "".join(c for c in text if not unicodedata.combining(c)).lower()
    text = re.sub(r"['’‘`]", "", text)
    return re.sub(r"[^a-z0-9]+", " ", text).strip()


class Catalog:
    """The source catalog in memory."""

    def __init__(self, path):
        if not Path(path).is_file():
            raise BuildError(f"no source catalog at {path}")
        try:
            db = sqlite3.connect(f"{Path(path).resolve().as_uri()}?mode=ro", uri=True)
            try:
                self.shows = {id: name.strip() for id, name in
                              db.execute("SELECT id, name FROM shows ORDER BY id")}
                rows = db.execute(
                    "SELECT id, show_id, position, episode_number, title, known_to_exist, "
                    "air_date, date_text FROM episodes ORDER BY show_id, position").fetchall()
            finally:
                db.close()
        except sqlite3.Error as error:
            raise BuildError(f"cannot read {path}: {error}") from error
        self.show_keys = {id: show_key(name) for id, name in self.shows.items()}
        self.by_show = defaultdict(list)
        for row in rows:
            self.by_show[row[1]].append(row)
        self.episodes = {row[0]: row for row in rows}
        self.keys = {}
        for show_id, episodes in self.by_show.items():
            if show_id not in self.shows:
                raise BuildError(f"episodes belong to an unknown show: {show_id}")
            keys = episode_keys((self.show_keys[show_id], e[7], e[3], e[4]) for e in episodes)
            self.keys.update(zip((e[0] for e in episodes), keys))
        if len(set(self.show_keys.values())) != len(self.shows):
            raise BuildError("two shows have the same key")
        if len(set(self.keys.values())) != len(self.episodes):
            raise BuildError("two episodes have the same key")
        self._matching = {}

    def show(self, id):
        """The show prepared for matching."""
        if id not in self._matching:
            self._matching[id] = Show(id, self.shows[id], [
                Episode(e[0], e[6], e[3], e[4], e[7]) for e in self.by_show[id]])
        return self._matching[id]


def match_all(catalog, listings, aliases, corrections):
    """Return (items, results).

    items: (identifier, show id, reason without one, number of files).
    results: (file, show id, Match or None, manual decision or None, linked episode id or None).
    """
    finder = ShowFinder(catalog.shows, aliases)
    finder.check_used(listings)
    manual = Corrections(corrections, {k: id for id, k in catalog.keys.items()}, listings)
    items, results = [], []
    for identifier, listing in sorted(listings.items()):
        show_id, reason = finder.find(identifier, listing["title"])
        files = distinct_files(listing["files"])
        items.append((identifier, show_id, reason, len(files)))
        show = catalog.show(show_id) if show_id is not None else None
        names = {normalize(n) for n in item_names(identifier, listing["title"])}
        if show:
            names.add(show.norm)
        for f in files:
            f = dict(f, item=identifier)
            place = (identifier, f["name"])
            if place in manual.lengths:
                f["length"] = manual.lengths[place]
            if place in manual.links:
                results.append((f, show_id, None, "linked manually", manual.links[place]))
            elif place in manual.excluded:
                results.append((f, show_id, None, f"excluded: {manual.excluded[place]}", None))
            elif show:
                match = match_file(show, read_filename(f["name"], names))
                results.append((f, show_id, match, None, match.episode and match.episode.id))
    return items, results


def distinct_files(files):
    """Leave out archive.org's automatic low-bitrate copies of files in the same item."""
    names = {f["name"].lower() for f in files}
    return [f for f in files if f["original"]
            or re.sub(r"_(?:64kb|vbr)\.mp3$", ".mp3", f["name"].lower()) not in
            names - {f["name"].lower()}]


def build(source, listings, aliases, corrections, output, report):
    """Match everything and replace the catalog and report. Returns the totals."""
    catalog = Catalog(source)
    items, results = match_all(catalog, listings, aliases, corrections)
    files = defaultdict(list)
    for f, _, _, _, episode_id in results:
        if episode_id is not None:
            files[episode_id].append(f)
    recordings = {id: select_recordings(fs, catalog.episodes[id][4])
                  for id, fs in sorted(files.items())}

    output = Path(output)
    output.parent.mkdir(parents=True, exist_ok=True)
    temp = output.with_name(f".{output.name}.{os.getpid()}.tmp")
    try:
        _write_database(temp, catalog, recordings)
        _validate(temp, catalog, recordings)
        totals = _totals(catalog, items, results, recordings)
        _write_report(Path(report), catalog, items, results, totals)
        os.replace(temp, output)
    except sqlite3.Error as error:
        raise BuildError(f"cannot write the catalog: {error}") from error
    finally:
        temp.unlink(missing_ok=True)
    return totals


def _write_database(path, catalog, recordings):
    path.unlink(missing_ok=True)
    db = sqlite3.connect(path)
    try:
        db.executescript(f"PRAGMA journal_mode=OFF; PRAGMA user_version={SCHEMA_VERSION};{SCHEMA}")
        for id, name in catalog.shows.items():
            episodes = catalog.by_show[id]
            db.execute("INSERT INTO shows VALUES (?, ?, ?, ?, ?, ?)", (
                id, catalog.show_keys[id], name, sort_name(name), len(episodes),
                sum(e[0] in recordings for e in episodes)))
            db.execute("INSERT INTO show_search(docid, name) VALUES (?, ?)", (id, search_text(name)))
        db.executemany("INSERT INTO episodes VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)", (
            (id, catalog.keys[id], show, position, number, (title or "").strip() or None,
             date_text, known, id in recordings)
            for id, show, position, number, title, known, _, date_text
            in (catalog.episodes[id] for id in sorted(catalog.episodes))))
        db.executemany("INSERT INTO episode_search(docid, title) VALUES (?, ?)", (
            (id, search_text(catalog.episodes[id][4])) for id in sorted(catalog.episodes)
            if catalog.episodes[id][4]))
        db.executemany(
            "INSERT INTO recordings(episode_id, rank, item, file, duration_ms, size) "
            "VALUES (?, ?, ?, ?, ?, ?)", (
                (id, rank, f["item"], f["name"], parse_length(f["length"]), f["size"])
                for id, fs in recordings.items() for rank, f in enumerate(fs)))
        db.executescript(INDEXES)
        db.execute("INSERT INTO show_search(show_search) VALUES ('optimize')")
        db.execute("INSERT INTO episode_search(episode_search) VALUES ('optimize')")
        db.commit()
        db.execute("ANALYZE")
        db.commit()
        db.execute("VACUUM")
    finally:
        db.close()


def _validate(path, catalog, recordings):
    db = sqlite3.connect(path)
    try:
        counts = [db.execute(q).fetchone()[0] for q in (
            "SELECT count(*) FROM shows", "SELECT count(*) FROM episodes",
            "SELECT count(*) FROM recordings", "SELECT sum(playable_count) FROM shows")]
        expected = [len(catalog.shows), len(catalog.episodes),
                    sum(map(len, recordings.values())), len(recordings)]
        if counts != expected:
            raise BuildError(f"the new catalog has the wrong counts: {counts}, not {expected}")
        # SQLite cannot check a full-text table without stored content, so check that by searching.
        for table in ("shows", "episodes", "recordings"):
            problem = db.execute(f"PRAGMA integrity_check({table})").fetchone()[0]
            if problem != "ok":
                raise BuildError(f"the new catalog is damaged: {problem}")
        id, name = next(iter(catalog.shows.items()))
        found = db.execute("SELECT docid FROM show_search WHERE show_search MATCH ?",
                           (f'"{search_text(name)}"',)).fetchall()
        if (id,) not in found:
            raise BuildError("the new catalog's search index does not work")
    finally:
        db.close()


def _totals(catalog, items, results, recordings):
    known = {id for id, e in catalog.episodes.items() if e[5]}
    rules = Counter(match.rule if match else manual.split(":")[0]
                    for _, _, match, manual, _ in results)
    return {
        "Items": len(items),
        "Items with a show": sum(show is not None for _, show, _, _ in items),
        "Files in those items or corrected": len(results),
        "Files linked": sum(r[4] is not None for r in results),
        "Playable episodes": len(recordings),
        "Playable episodes known to exist": len(known & set(recordings)),
        "Episodes known to exist": len(known),
        "Files by rule": rules,
    }


def _describe(episode):
    _, _, _, number, title, known, _, date_text = episode
    text = f"{date_text} #{number if number is not None else '-'} {title or '(no title)'}"
    return text if known else text + " [not known to exist]"


def _write_report(path, catalog, items, results, totals):
    """One Markdown file; the sections match the catalog-data specification."""
    out = ["# Match report", "", "## Totals", ""]
    for name, value in totals.items():
        if isinstance(value, Counter):
            out += ["", f"### {name}", ""]
            out += [f"- {rule}: {count:,}" for rule, count in value.most_common()]
        else:
            out.append(f"- {name}: {value:,}")

    def item_section(title, wanted):
        out.extend(["", f"## {title}", ""])
        rows = [f"- {i} ({n} files): {reason}" for i, show, reason, n in items
                if show is None and reason.startswith("excluded") == wanted]
        out.extend(rows or ["None."])

    item_section("Unmatched items", False)
    item_section("Excluded items", True)

    def file_section(title, rows):
        out.extend(["", f"## {title}"])
        groups = defaultdict(list)
        for show_id, line in rows:
            groups["(no show)" if show_id is None else catalog.shows[show_id]].append(line)
        for show in sorted(groups):
            out.extend(["", f"### {show} ({len(groups[show])})", ""] + groups[show])
        if not groups:
            out.extend(["", "None."])

    unlinked, conflicts, numbers, differences = [], [], [], []
    for f, show_id, match, manual, episode_id in results:
        place = f"{f['item']}/{f['name']}"
        reason = manual or match.rule
        if episode_id is None:
            unlinked.append((show_id, f"- {place}: {reason}"))
        if match and match.conflict:
            linked = _describe(catalog.episodes[episode_id]) if episode_id is not None else "nothing"
            conflicts.append((show_id, f"- {place}\n  - date: "
                              f"{_describe(catalog.episodes[match.dated.id])}\n"
                              f"  - linked to: {linked}"))
        elif match and match.numbered and episode_id is not None:
            numbers.append((show_id, f"- {place}\n  - linked to: "
                            f"{_describe(catalog.episodes[episode_id])}\n  - its number: "
                            f"{_describe(catalog.episodes[match.numbered.id])}"))
        elif match and match.rule == "date only":
            differences.append((show_id, f"- {place}\n  - catalog: "
                                f"{_describe(catalog.episodes[episode_id])}\n"
                                f"  - key: {catalog.keys[episode_id]}"))
    file_section("Unlinked files", unlinked)
    file_section("Conflicts between date and title", conflicts)
    file_section("Linked by title with another episode's number", numbers)
    file_section("Linked by date with a different title", differences)

    path.parent.mkdir(parents=True, exist_ok=True)
    temp = path.with_name(f".{path.name}.{os.getpid()}.tmp")
    temp.write_text("\n".join(out) + "\n", encoding="utf-8")
    os.replace(temp, path)


def sample_links(source, listings, aliases, corrections, count, seed):
    """Random links other than 'date only', for manual review."""
    catalog = Catalog(source)
    _, results = match_all(catalog, listings, aliases, corrections)
    links = [r for r in results if r[4] is not None and r[2] and r[2].rule != "date only"]
    for f, show_id, match, _, id in random.Random(seed).sample(links, min(count, len(links))):
        yield f"{f['name']}\n    {catalog.shows[show_id]}: {_describe(catalog.episodes[id])}" \
              f"  [{match.rule}]"
