import hashlib
import sqlite3
import tempfile
import unittest
from pathlib import Path

import context
from errors import BuildError
from output import Catalog, build, episode_keys, search_text, show_key, sort_name

SOURCE = Path(context.__file__).resolve().parents[3] / "otter.sqlite"

SHOWS = [(0, "Escape"), (1, "The Lone Ranger"), (2, "Quiet, The")]
EPISODES = [    # id, show, position, number, title, known, air date, date text
    (0, 0, 1, None, "Pre-empted for Senate Hearings", 0, "1954-05-06", "1954-05-06"),
    (1, 0, 2, 211, "The Adversary", 1, "1954-05-20", "1954-05-20"),
    (2, 0, 3, 212, "Sabotage", 1, "1954-05-27", "1954-05-27"),
    (4, 1, 1, 2, None, 1, None, "193x-xx-xx"),
    (3, 1, 2, 1, "Hi-Yo (Part 1)", 1, "1933-01-30", "1933-01-30"),
]


def make_source(path, shows=SHOWS, episodes=EPISODES):
    db = sqlite3.connect(path)
    db.execute("CREATE TABLE shows (id INTEGER PRIMARY KEY, name TEXT, episode_count INTEGER)")
    db.execute("CREATE TABLE episodes (id INTEGER PRIMARY KEY, show_id, position, "
               "episode_number, title, known_to_exist, air_date, date_text)")
    db.executemany("INSERT INTO shows VALUES (?, ?, 0)", shows)
    db.executemany("INSERT INTO episodes VALUES (?, ?, ?, ?, ?, ?, ?, ?)", episodes)
    db.commit()
    db.close()


def item(identifier, *names, title=""):
    return {"identifier": identifier, "title": title, "files": [
        {"name": n, "size": 10, "length": "1800", "md5": f"{identifier}/{n}",
         "format": "VBR MP3", "original": not n.endswith("_64kb.mp3")} for n in names]}


LISTINGS = {i["identifier"]: i for i in [
    item("OTRR_Escape_Singles", "Escape 54-05-06 (211) The Adversary.mp3",
         "Escape 54-05-27 (212) Something Else.mp3", "Escape 54-05-27 (212) Something Else_64kb.mp3",
         "Escape 999 Nonsense.mp3"),
    item("OTRR_Mystery_Singles", "x.mp3"),
    item("OTRR_Mixed_Singles", "y.mp3")]}
ALIASES = {"OTRR_Mixed_Singles": {"exclude": "several shows"}}


class BuildTest(unittest.TestCase):
    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.dir = Path(temp.name)
        self.source, self.output = self.dir / "source.sqlite", self.dir / "out/catalog.db"
        self.report = self.dir / "report.md"
        make_source(self.source)

    def build(self, corrections={}, listings=LISTINGS):
        return build(self.source, listings, ALIASES, corrections, self.output, self.report)

    def query(self, sql, *args):
        db = sqlite3.connect(self.output)
        try:
            return db.execute(sql, args).fetchall()
        finally:
            db.close()

    def test_every_episode_is_kept_in_order(self):
        before = self.source.read_bytes()
        self.build()
        self.assertEqual([(e[0], e[1], e[2]) for e in EPISODES], self.query(
            "SELECT id, show_id, position FROM episodes ORDER BY show_id, position"))
        self.assertEqual([(1,), (2,)], self.query("SELECT id FROM episodes WHERE playable"))
        self.assertEqual([("escape", 2), ("lone ranger", 0), ("quiet", 0)],
                         self.query("SELECT sort_name, playable_count FROM shows ORDER BY id"))
        self.assertEqual(before, self.source.read_bytes())

    def test_low_bitrate_copies_are_left_out(self):
        self.build()
        self.assertEqual([("Escape 54-05-27 (212) Something Else.mp3", 0, 1800000)], self.query(
            "SELECT file, rank, duration_ms FROM recordings WHERE episode_id = 2"))

    def test_search_index(self):
        self.build()
        self.assertEqual([(1,)], self.query(
            "SELECT docid FROM episode_search WHERE episode_search MATCH 'advers*'"))

    def test_corrections_take_precedence(self):
        file = LISTINGS["OTRR_Escape_Singles"]["files"][0]["name"]
        key = Catalog(self.source).keys[0]
        self.build({"links": [{"item": "OTRR_Escape_Singles", "file": file, "episode": key}]})
        self.assertEqual([(0,)], self.query(
            "SELECT episode_id FROM recordings WHERE file = ?", file))

    def test_corrected_length_is_stored_and_decides_the_default(self):
        files = item("OTRR_Escape_Singles", "Escape 54-05-20 (211) The Adversary.mp3",
                     "Escape 54-05-20 (211) The Adversary v2.mp3")
        listings = dict(LISTINGS, OTRR_Escape_Singles=files)
        recordings = "SELECT file, duration_ms FROM recordings ORDER BY rank"
        self.build(listings=listings)
        first, second = [f for f, _ in self.query(recordings)]
        self.build({"lengths": {"OTRR_Escape_Singles": {first: 1700.25}}},
                   listings)
        self.assertEqual([(second, 1_800_000), (first, 1_700_250)], self.query(recordings))

    def test_failed_build_keeps_the_old_catalog(self):
        self.build()
        before = self.output.read_bytes()
        with self.assertRaises(BuildError):
            self.build({"exclude": [{"item": "nope", "file": "nope"}]})
        self.source.write_bytes(b"not a database")
        with self.assertRaises(BuildError):
            self.build()
        self.assertEqual(before, self.output.read_bytes())
        self.assertEqual(["catalog.db"], [p.name for p in self.output.parent.iterdir()])

    def test_builds_are_identical(self):
        self.build()
        first = self.output.read_bytes()
        self.build(listings=dict(reversed(LISTINGS.items())))
        self.assertEqual(first, self.output.read_bytes())

    def test_report_sections(self):
        self.build()
        sections = {s.split("\n", 1)[0]: s for s in self.report.read_text().split("\n## ")}
        for name, text in {
            "Totals": "Playable episodes: 2",
            "Unmatched items": "OTRR_Mystery_Singles (1 files): no show has this name",
            "Excluded items": "OTRR_Mixed_Singles (1 files): excluded: several shows",
            "Unlinked files": "Escape 999 Nonsense.mp3: nothing matches",
            "Conflicts between date and title": "linked to: 1954-05-20 #211 The Adversary",
            "Linked by date with a different title": "catalog: 1954-05-27 #212 Sabotage",
        }.items():
            self.assertIn(text, sections[name])


class KeyTest(unittest.TestCase):
    def test_keys_do_not_depend_on_rows(self):
        with tempfile.TemporaryDirectory() as temp:
            make_source(f"{temp}/a")
            shifted = [(id + 10, show + 1, position + (show == 0), *rest)
                       for id, show, position, *rest in EPISODES]
            make_source(f"{temp}/b", [(0, "Aardvark")] + [(i + 1, n) for i, n in SHOWS],
                        [(5, 0, 1, 1, "New", 1, None, "xxxx-xx-xx"),
                         (6, 1, 1, 1, "New", 1, None, "xxxx-xx-xx")] + shifted)
            a, b = Catalog(f"{temp}/a"), Catalog(f"{temp}/b")
            self.assertEqual(a.keys, {i - 10: k for i, k in b.keys.items() if i >= 10})
            self.assertEqual(a.show_keys, {i - 1: k for i, k in b.show_keys.items() if i})

    def test_duplicates_and_similar_names(self):
        rows = [("s", "xxxx-xx-xx", None, None)] * 3
        self.assertEqual(3, len(set(episode_keys(rows))))
        self.assertNotEqual(show_key("Catholic Hour, The"), show_key("The Catholic Hour"))

    def test_real_catalog(self):
        digest = hashlib.sha256(SOURCE.read_bytes()).digest()
        catalog = Catalog(SOURCE)       # raises if keys are not unique
        self.assertEqual((2296, 212886), (len(set(catalog.show_keys.values())),
                                          len(set(catalog.keys.values()))))
        self.assertEqual(digest, hashlib.sha256(SOURCE.read_bytes()).digest())


class TextTest(unittest.TestCase):
    def test_sort_name(self):
        for name, expected in {"The Lone Ranger": "lone ranger", "Bob Burns Show, The":
                               "bob burns show", " A Date With Judy": "date with judy",
                               "Theater Five": "theater five", "A": "a"}.items():
            self.assertEqual(expected, sort_name(name))

    def test_search_text(self):
        self.assertEqual("duffys tavern", search_text("Duffy's Tavern"))
        self.assertEqual("the hitch hiker", search_text("The Hitch-Hiker"))


if __name__ == "__main__":
    unittest.main()
