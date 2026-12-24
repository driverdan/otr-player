import unittest

import context  # noqa: F401
from errors import BuildError
from matching import (Corrections, Episode, Show, ShowFinder, agrees, match_file, parse_length,
                      read_filename, select_recordings)


def episode(id, date, number, title):
    return Episode(id, date, number, title, date or "xxxx-xx-xx")


def show(name, *episodes):
    return Show(0, name, [episode(*e) for e in episodes])


def match(show, name):
    return match_file(show, read_filename(name, [show.norm]))


class ShowFinderTest(unittest.TestCase):
    SHOWS = {1: "Suspense", 2: "The Jack Benny Program", 3: "Catholic Hour, The",
             4: "The Catholic Hour", 5: "Fibber McGee And Molly"}

    def find(self, identifier, title="", aliases={}):
        return ShowFinder(self.SHOWS, aliases).find(identifier, title)

    def test_identifier(self):
        self.assertEqual((1, None), self.find("OTRR_Suspense_Singles"))
        self.assertEqual((1, None), self.find("OTRR_Suspense_Singles_By_Year_1942"))

    def test_title(self):
        self.assertEqual((5, None), self.find("OTRR_FMM_Singles",
                                              "OTRR Fibber McGee & Molly Singles"))

    def test_alias(self):
        aliases = {"OTRR_Jack_Benny_Singles*": {"show": "The Jack Benny Program"},
                   "OTRR_Jack_Benny_Singles_Extra": {"exclude": "test"}}
        self.assertEqual((2, None), self.find("OTRR_Jack_Benny_Singles_1932", aliases=aliases))
        self.assertEqual((None, "excluded: test"),
                         self.find("OTRR_Jack_Benny_Singles_Extra", aliases=aliases))

    def test_no_match(self):
        self.assertEqual((None, "no show has this name"), self.find("OTRR_BCRC_Singles"))

    def test_two_shows(self):
        self.assertEqual((None, "the name fits several shows"),
                         self.find("OTRR_Catholic_Hour_Singles"))

    def test_bad_aliases(self):
        with self.assertRaisesRegex(BuildError, "unknown show"):
            self.find("x", aliases={"x": {"show": "Nope"}})
        with self.assertRaisesRegex(BuildError, "matches no item"):
            ShowFinder(self.SHOWS, {"y*": {"exclude": "r"}}).check_used(["x"])


class FileNameTest(unittest.TestCase):
    def test_run_together_date_and_number(self):
        f = read_filename("TheLoneRanger55-08-083266SarsaparillaKid.mp3", ["loneranger"])
        self.assertEqual((["1955-08-08"], {3266}, "sarsaparillakid"),
                         (f.dates, f.numbers, f.norm))

    def test_date_formats(self):
        for name in ("Suspense 420617 001 X.mp3", "Suspense 42-06-17 (001) X.mp3",
                     "Suspense_1942-06-17__001_X.mp3", "Suspense 19420617 ep001 X.MP3"):
            f = read_filename(name, ["suspense"])
            self.assertEqual((["1942-06-17"], {1}), (f.dates, f.numbers), name)

    def test_partly_known_dates_are_not_numbers(self):
        for name in ("Tarzan 36-xx-xx (06) Fires 06.mp3", "Tarzan 46xxxx (06) x.mp3",
                     "Tarzan 1951-08-xx (06) x.mp3"):
            f = read_filename(name, [])
            self.assertEqual(([], {6}), (f.dates, f.numbers), name)

    def test_impossible_dates_are_not_dates(self):
        self.assertEqual([], read_filename("Show 991399 28390.mp3", []).dates)

    def test_show_name_is_removed_only_as_a_prefix(self):
        f = read_filename("Lone Ranger - Death of the Lone Ranger.mp3", ["loneranger"])
        self.assertEqual("deathofloneranger", f.norm)


class TitleTest(unittest.TestCase):
    def agree(self, title, name, show="loneranger"):
        return agrees(episode(1, None, 1, title), read_filename(name, [show]))

    def test_show_name_does_not_count(self):
        self.assertFalse(self.agree("Lone Ranger Helps The Law",
                                    "TheLoneRanger55-07-212756LawLady.mp3"))

    def test_bracketed_note(self):
        self.assertTrue(self.agree("Lt. Levinson Kidnapped (repeat 50-10-18)",
                                   "Show 51-08-01 Lt. Levinson Kidnapped.mp3"))

    def test_spelling(self):
        self.assertTrue(self.agree("Hickok", "Gunsmoke 53-07-25 (066) Hickock.mp3"))
        self.assertTrue(self.agree("Don't Say No", "Show 03 DontSayNo.mp3"))
        self.assertFalse(self.agree("Cyclone", "Gunsmoke 53-07-25 (066) Hickock.mp3"))


class RulesTest(unittest.TestCase):
    def check(self, show, name, id, rule, conflict=False):
        m = match(show, name)
        self.assertEqual((id, rule, conflict),
                         (m.episode.id if m.episode else None, m.rule, m.conflict), name)

    def test_date_and_title(self):
        suspense = show("Suspense", (1, "1942-06-17", 1, "The Burning Court"))
        self.check(suspense, "Suspense 420617 001 The Burning Court (128-44) 28455 30m00s.mp3",
                   1, "date and title")
        x = show("Dimension X", (1, "1950-04-15", 2, "With Folded Hands"))
        self.check(x, "Dimension_X_1950-04-15__02_WithFoldedHands.mp3", 1, "date and title")

    def test_shared_date(self):
        gunsmoke = show("Gunsmoke", (1, "1952-04-26", 1, "Billy the Kid"),
                        (2, "1952-04-26", None, "Jaliscoe"))
        self.check(gunsmoke, "Gunsmoke 52-04-26 (001) Billy the Kid.mp3", 1, "date and title")
        self.check(gunsmoke, "Gunsmoke 52-04-26 Carmen.mp3", None,
                   "several episodes on this date, and no title agrees")

    def test_alternate_title(self):
        dangerous = show("Dangerous Assignment", (1, "1950-05-03", 18, "Sabotage in Paris"))
        self.check(dangerous, "Dangerous Assignment 50-05-03 (018) Find Szabo.mp3", 1, "date only")

    def test_conflict_settled_by_number_and_title(self):
        escape = show("Escape", (1, "1954-05-06", None, "Pre-empted for Senate Hearings"),
                      (2, "1954-05-20", 211, "The Adversary"))
        self.check(escape, "Escape_54-05-06_-211-_The_Adversary.mp3",
                   2, "number and title, against the date", True)

    def test_conflict_with_repeats_is_left_out(self):
        ranger = show("The Lone Ranger", (1, "1953-12-18", 3266, "Sarsaparilla Kid"),
                      (2, "1955-08-08", 3258, "Strange Allies"),
                      (3, "1955-08-26", 3266, "Sasparilla Kid"),
                      (4, "1953-02-06", 3131, "Tom Fillmore's Claim"),
                      (5, "1954-10-13", 3130, "Rookie Texas Ranger"),
                      (6, "1954-10-15", 3131, "Tom Filmore's Claim"))
        for name in ("TheLoneRanger55-08-083266SarsaparillaKid.mp3",
                     "TheLoneRanger54-10-133131TomFillmoresClaim.mp3"):
            self.check(ranger, name, None, "date and title point to different episodes", True)

    def test_without_a_date(self):
        s = show("Show", (1, "1940-01-01", 5, "The Golden Idol"), (2, None, 6, "Lost Mine"),
                 (3, None, 7, "Halloween Party"), (4, None, 8, "Halloween Party"))
        self.check(s, "Show 05 Golden Idol.mp3", 1, "number and title")
        self.check(s, "Show - Golden Idol.mp3", 1, "unique title")
        self.check(s, "Show 99 Halloween Party.mp3", None, "several episodes have this title")
        self.check(s, "Show 06 Series Synopsis.mp3", None,
                   "only an episode number, without an agreeing title")
        self.check(s, "Show.mp3", None, "nothing matches")

    def test_title_within_another_episodes_title(self):
        s = show("Firefighters", (1, None, 2, "False Alarms"),
                 (2, None, 59, "Pranks Being Turned In"))
        reason = "the number and part of the title point to different episodes"
        self.check(s, "Firefighters 49-xx-xx (059) Two Men Start Turning in False Alarms.mp3",
                   None, reason)
        # The whole title outweighs a number from another way of counting.
        self.check(s, "Firefighters 49-xx-xx (059) False Alarms.mp3", 1, "unique title")
        self.check(s, "Firefighters (077) Two Men Start Turning in False Alarms.mp3", 1,
                   "unique title")


    def test_notes_settle_ties(self):
        dollar = show("Johnny Dollar", (1, "1960-07-03", 695, "The Collector's Matter [AFRTS]"),
                      (2, "1960-07-03", 695, "The Collector's Matter [Network]"))
        self.check(dollar, "YTJD 1960-07-03 695 The Collector's Matter [Network].mp3",
                   2, "date and title")
        history = show("History", (1, None, None, "1745 Deerslayer (Part 01)"),
                       (2, None, None, "1745 Deerslayer (Part 02)"))
        self.check(history, "AHTER_xx-xx-xx_1745_Deerslayer_The_Part_02.mp3", 2, "unique title")
        self.check(history, "AHTER_1745_Deerslayer.mp3", None, "several episodes have this title")

    def test_repeated_catalog_entries_are_one_episode(self):
        s = show("Romance", (1, "1949-01-08", 233, "Pirate of Orleans"),
                 (2, "1949-01-08", 233, "Pirate of Orleans"))
        self.check(s, "Romance_49-01-08_ep233_Pirate_of_Orleans.mp3", 1, "date and title")
        self.check(s, "Romance_49-01-08_ep233_Something_Else.mp3", 1, "date only")


class CorrectionsTest(unittest.TestCase):
    LISTINGS = {"item": {"files": [{"name": "a.mp3"}, {"name": "b.mp3"}]}}

    def test_valid(self):
        c = Corrections({"links": [{"item": "item", "file": "a.mp3", "episode": "k"}],
                         "exclude": [{"item": "item", "file": "b.mp3", "reason": "noise"}]},
                        {"k": 7}, self.LISTINGS)
        self.assertEqual({("item", "a.mp3"): 7}, c.links)
        self.assertEqual({("item", "b.mp3"): "noise"}, c.excluded)

    def test_missing_file_or_episode(self):
        for entry, message in (({"item": "item", "file": "z.mp3", "episode": "k"}, "z.mp3"),
                               ({"item": "item", "file": "a.mp3", "episode": "gone"}, "gone")):
            with self.assertRaisesRegex(BuildError, message):
                Corrections({"links": [entry]}, {"k": 7}, self.LISTINGS)

    def test_lengths(self):
        c = Corrections({"links": [{"item": "item", "file": "a.mp3", "episode": "k"}],
                         "lengths": {"item": {"a.mp3": 12.5}}}, {"k": 7}, self.LISTINGS)
        self.assertEqual({("item", "a.mp3"): 12.5}, c.lengths)
        for lengths, message in (({"z.mp3": 12.5}, "z.mp3"), ({"a.mp3": 0}, "valid length"),
                                 ({"a.mp3": None}, "valid length")):
            with self.assertRaisesRegex(BuildError, message):
                Corrections({"lengths": {"item": lengths}}, {}, self.LISTINGS)


class RecordingsTest(unittest.TestCase):
    def order(self, *files, title="Ben Thompson"):
        rows = [dict(item=i, name=n, size=s, length=l, md5=m) for i, n, s, l, m in files]
        orders = {tuple(f["name"] for f in select_recordings(r, title))
                  for r in (rows, rows[::-1])}
        self.assertEqual(1, len(orders))
        return list(orders.pop())

    def test_complete_file_before_a_longer_part(self):
        self.assertEqual(["full.mp3", "Ben Thompson (act 1).mp3"], self.order(
            ("i", "Ben Thompson (act 1).mp3", 9, "900", "a"), ("i", "full.mp3", 5, "800", "b")))

    def test_part_in_the_episode_title_is_not_partial(self):
        self.assertEqual(["Matter Part 1.mp3", "x.mp3"], self.order(
            ("i", "Matter Part 1.mp3", 9, "900", "a"), ("i", "x.mp3", 5, "800", "b"),
            title="The Matter (Part 1)"))

    def test_identical_files_are_listed_once(self):
        self.assertEqual(["a.mp3"], self.order(("i", "a.mp3", 5, "60", "same"),
                                               ("j", "b.mp3", 5, "60", "same")))

    def test_length_then_size_then_name(self):
        self.assertEqual(["long.mp3", "big.mp3", "a.mp3", "b.mp3"], self.order(
            ("i", "b.mp3", 1, "60", "1"), ("i", "a.mp3", 1, "1:00", "2"),
            ("i", "big.mp3", 2, "60.0", "3"), ("i", "long.mp3", 1, "2:00", "4")))

    def test_lengths(self):
        self.assertEqual([1796870, 1797000, 3723000, None, None],
                         [parse_length(v) for v in ("1796.87", "29:57", "1:02:03", None, "0")])


if __name__ == "__main__":
    unittest.main()
