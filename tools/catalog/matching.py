"""Match audio files to catalog episodes. The rules are described in README.md."""
import fnmatch
import re
import unicodedata
from collections import defaultdict
from dataclasses import dataclass, field

from errors import BuildError

TITLE_AGREEMENT = 0.6       # share of a title's three-character sequences found in the filename
MIN_TITLE_LENGTH = 8        # normalized characters needed for a title to identify an episode


# --- Names and titles ---

def split_words(text):
    """Separate words that are run together: 'TheLawLady' -> 'The Law Lady'."""
    text = re.sub(r"(?<=[a-z])(?=[A-Z])|(?<=[A-Z])(?=[A-Z][a-z])", " ", text)
    return re.sub(r"(?<=\d)(?=[A-Z])", " ", text)


def normalize(text):
    """Lowercase letters and digits only, without articles or accents."""
    text = unicodedata.normalize("NFKD", split_words(text))
    text = "".join(c for c in text if not unicodedata.combining(c)).lower()
    text = re.sub(r"['’‘`]", "", text.replace("&", " and "))
    words = re.sub(r"[^a-z0-9]+", " ", text).split()
    return "".join(w for w in words if w not in ("the", "a", "an"))


def clean_title(title):
    """A catalog title without bracketed notes and log artifacts."""
    title = re.sub(r"^\s*(?:X+\)|-{2,})\s*", "", title, flags=re.IGNORECASE)
    cleaned = re.sub(r"\([^()]*\)|\[[^\[\]]*\]", " ", title)
    return cleaned if normalize(cleaned) else title


def _sequences(text):
    return {text[i:i + 3] for i in range(len(text) - 2)} or {text}


@dataclass
class Episode:
    id: int
    air_date: str | None
    number: int | None
    title: str | None
    date_text: str = ""
    norm: str = field(init=False)           # without bracketed notes
    full: str = field(init=False)           # with them
    sequences: set = field(init=False)

    def __post_init__(self):
        self.norm = normalize(clean_title(self.title)) if self.title else ""
        self.full = normalize(self.title) if self.title else ""
        self.sequences = _sequences(self.norm) if self.norm else set()


class Show:
    def __init__(self, id, name, episodes):
        self.id, self.name = id, name
        self.norm = normalize(name)
        self.by_date, self.by_number = defaultdict(list), defaultdict(list)
        self.by_title = defaultdict(list)
        for e in episodes:
            if e.air_date:
                self.by_date[e.air_date].append(e)
            if e.number is not None:
                self.by_number[e.number].append(e)
            if len(e.norm) >= MIN_TITLE_LENGTH:
                self.by_title[e.norm].append(e)


# --- Filenames ---

@dataclass
class FileName:
    dates: list         # possible air dates, in filename order
    numbers: set        # possible episode numbers
    norm: str           # normalized text without the show name
    sequences: set


_DATE = [re.compile(r"(?<!\d)(19|20)(\d\d)([-_. ]?)(\d\d)\3(\d\d)"),
         re.compile(r"(?<!\d)()(\d\d)([-_. ]?)(\d\d)\3(\d\d)")]
_PARTIAL_DATE = re.compile(r"(?<!\d)(?:19|20)?\d[\dx]([-_. ]?)(?:xx\1(?:xx|\d\d)|\d\d\1xx)(?!x)",
                           re.IGNORECASE)


def read_filename(name, show_names):
    """Read dates, episode numbers and title text from an MP3's name."""
    stem = re.sub(r"\.mp3$", "", name.rsplit("/", 1)[-1], flags=re.IGNORECASE)
    dates, numbers, spans = [], set(), []
    for pattern in _DATE:
        for m in pattern.finditer(stem):
            century, yy, _, month, day = m.groups()
            if not (1 <= int(month) <= 12 and 1 <= int(day) <= 31):
                continue
            century = century or ("20" if int(yy) < 20 else "19")
            rest = re.match(r"\d*", stem[m.end():]).group()
            if len(rest) > 4:
                continue        # a long number, not a date
            if rest:
                numbers.add(int(rest))
            spans.append((m.start(), m.end() + len(rest)))
            dates.append((m.start(), f"{century}{yy}-{month}-{day}"))
    spans += [m.span() for m in _PARTIAL_DATE.finditer(stem)]
    masked = list(stem)
    for start, end in spans:
        masked[start:end] = " " * (end - start)
    text = split_words("".join(masked))
    for m in re.finditer(r"(?<![A-Za-z0-9])(?:ep|no|episode)?(\d{1,4})(?![A-Za-z0-9])",
                         text, re.IGNORECASE):
        numbers.add(int(m[1]))

    norm = normalize(text)
    for show in sorted(filter(None, show_names), key=len, reverse=True):
        at = norm.find(show)
        if 0 <= at <= 8:        # only as a prefix; a title may also contain the show's name
            norm = norm[:at] + norm[at + len(show):]
            break
    ordered = list(dict.fromkeys(d for _, d in sorted(dates)))
    return FileName(ordered, numbers, norm, _sequences(norm))


def agreement(episode, filename):
    if not episode.norm:
        return 0.0
    if len(episode.norm) < 3:
        return 0.0
    return len(episode.sequences & filename.sequences) / len(episode.sequences)


def agrees(episode, filename):
    return agreement(episode, filename) >= TITLE_AGREEMENT


# --- Rules ---

@dataclass
class Match:
    episode: Episode | None
    rule: str                       # how it was linked, or why it was not
    conflict: bool = False          # the date and the title name different episodes
    dated: Episode | None = None    # the episode the date points to, if the title differs
    numbered: Episode | None = None  # the episode the number points to, if the title differs


def _best(episodes, filename):
    """The one episode whose title agrees best, or None if none or several do."""
    fits = [e for e in episodes if agrees(e, filename)]
    if len(fits) > 1:
        numbered = [e for e in fits if e.number in filename.numbers]
        fits = numbered or fits
    return _settle(fits, filename)


def _settle(episodes, filename):
    """The one episode that fits best, first without and then with the notes in its title."""
    for score in (agreement, _full_agreement):
        if len(episodes) > 1:
            scores = [score(e, filename) for e in episodes]
            episodes = [e for e, s in zip(episodes, scores) if s == max(scores)]
    return _same_episode(episodes)


def _settle_numbered(episodes, filename):
    """Like _settle, but never chooses between a broadcast and its repeat by spelling."""
    best = _settle(episodes, filename) if episodes else None
    if best and any(e.number == best.number and e.date_text != best.date_text for e in episodes):
        return None
    return best


def _full_agreement(episode, filename):
    sequences = _sequences(episode.full)
    return len(sequences & filename.sequences) / len(sequences)


def _same_episode(episodes):
    """The first episode if all are repeated catalog entries for one broadcast, else None."""
    if len({(e.date_text, e.number, e.full) for e in episodes}) == 1:
        return episodes[0]
    return None


def _full_titles(show, filename):
    """Episodes whose whole title is in the filename, ignoring titles within longer ones."""
    found = [t for t in show.by_title if t in filename.norm]
    return [t for t in found if not any(t != other and t in other for other in found)]


def _other_number(show, filename, episode):
    """The episode the filename's number belongs to, if that is not the given one."""
    if episode.number in filename.numbers:
        return None
    return next((e for n in sorted(filename.numbers) for e in show.by_number.get(n, ())), None)


def _is_most_of(title, filename):
    """Whether the filename has little text besides the title."""
    rest = re.sub(r"\d|x{2,}", "", filename.norm.replace(title, "", 1))
    return 2 * len(rest) < len(title)


def _by_number(show, filename):
    return [e for n in sorted(filename.numbers) for e in show.by_number.get(n, ())
            if agrees(e, filename)]


def match_file(show, filename):
    dated = [d for d in filename.dates if d in show.by_date]
    for date in dated:
        episode = _best(show.by_date[date], filename)
        if episode:
            return Match(episode, "date and title")

    numbered = _by_number(show, filename)
    titles = _full_titles(show, filename)
    if dated:
        episodes = show.by_date[dated[0]]
        repeated = _same_episode(episodes)
        if any(agrees(e, filename) for e in episodes):
            return Match(None, "several episodes on this date fit the title")
        if numbered or titles:
            episode = _settle_numbered(numbered, filename)
            if episode:
                return Match(episode, "number and title, against the date", True, episodes[0])
            return Match(None, "date and title point to different episodes", True, episodes[0])
        if repeated:
            return Match(repeated, "date only", dated=repeated)
        return Match(None, "several episodes on this date, and no title agrees")

    if numbered:
        episode = _settle_numbered(numbered, filename)
        if episode:
            return Match(episode, "number and title")
        return Match(None, "several episodes fit the number and title")
    if len(titles) == 1:
        episodes = show.by_title[titles[0]]
        noted = [e for e in episodes if e.full != e.norm and e.full in filename.norm]
        episode = _same_episode(episodes) or _same_episode(noted)
        if episode:
            other = _other_number(show, filename, episode)
            if other and not _is_most_of(titles[0], filename):
                return Match(None, "the number and part of the title point to different episodes",
                             numbered=other)
            return Match(episode, "unique title", numbered=other)
        return Match(None, "several episodes have this title")
    if titles:
        return Match(None, "the filename contains several titles")
    if any(n in show.by_number for n in filename.numbers):
        return Match(None, "only an episode number, without an agreeing title")
    return Match(None, "nothing matches")


# --- Items ---

class ShowFinder:
    """Finds the catalog show of an archive.org item."""

    def __init__(self, show_names, aliases):
        """show_names: {show id: name}. aliases: the contents of aliases.json."""
        self.aliases = aliases
        self.by_name = {name.strip().lower(): id for id, name in show_names.items()}
        self.by_norm = defaultdict(list)
        for id, name in show_names.items():
            self.by_norm[normalize(name)].append(id)
        for pattern, alias in aliases.items():
            if set(alias) not in ({"show"}, {"exclude"}):
                raise BuildError(f"aliases.json: {pattern} needs either 'show' or 'exclude'")
            if "show" in alias and alias["show"].strip().lower() not in self.by_name:
                raise BuildError(f"aliases.json: {pattern} names an unknown show: {alias['show']}")

    def check_used(self, identifiers):
        for pattern in self.aliases:
            if not any(fnmatch.fnmatchcase(i, pattern) for i in identifiers):
                raise BuildError(f"aliases.json: {pattern} matches no item")

    def _alias(self, identifier):
        if identifier in self.aliases:
            return self.aliases[identifier]
        fits = [p for p in self.aliases if fnmatch.fnmatchcase(identifier, p)]
        return self.aliases[max(fits, key=len)] if fits else None

    def find(self, identifier, title):
        """Return (show id or None, reason if there is none)."""
        alias = self._alias(identifier)
        if alias:
            if "exclude" in alias:
                return None, f"excluded: {alias['exclude']}"
            return self.by_name[alias["show"].strip().lower()], None
        for name in item_names(identifier, title):
            shows = self.by_norm.get(normalize(name), [])
            if len(shows) == 1:
                return shows[0], None
            if shows:
                return None, "the name fits several shows"
        return None, "no show has this name"


def item_names(identifier, title):
    """The show name as given by an item's identifier and title."""
    from_id = re.split(r"[_-]*singles", identifier[len("OTRR_"):], flags=re.IGNORECASE)[0]
    from_title = re.sub(r"(?i)\botrr\b|\bsingles\b.*|[-_]", " ", title or "")
    return [from_id, from_title]


# --- Corrections and recordings ---

_WORDS = "one|two|three|four|five|six|seven|eight|nine|ten"
_PART = re.compile(rf"\b(?:part|pt|act|reel|side|segment)\s*\.?\s*(?:\d+|[ivx]+|{_WORDS})\b"
                   r"|\b(?:incomplete|partial|excerpts?|fragments?|clip)\b", re.IGNORECASE)


def is_partial(name, title):
    """Whether a file is labeled as part of an episode, unless the episode itself is a part."""
    def labeled(text):
        text = re.sub(r"[_\-()\[\]]+", " ", split_words(text or ""))
        return bool(_PART.search(re.sub(r"(?<=[A-Za-z])(?=\d)", " ", text)))
    return labeled(name) and not labeled(title)


def parse_length(value):
    """Milliseconds from '1796.87', '29:57' or '1:02:03'; None if unknown."""
    try:
        seconds = 0.0
        for part in str(value).split(":"):
            seconds = seconds * 60 + float(part)
    except ValueError:
        return None
    return round(seconds * 1000) if 0 < seconds < float("inf") else None


def select_recordings(files, title):
    """Order an episode's files with the default first, listing identical files once.

    files: dicts with item, name, size, length and md5.
    """
    def rank(f):
        return (is_partial(f["name"], title), -(parse_length(f["length"]) or 0),
                -f["size"], f["item"], f["name"])
    result, seen = [], set()
    for f in sorted(files, key=rank):
        if f["md5"] and f["md5"] in seen:
            continue
        seen.add(f["md5"])
        result.append(f)
    return result


class Corrections:
    """Manual decisions and measured lengths, checked against the current data."""

    def __init__(self, data, episode_ids, listings):
        """episode_ids: {episode key: id}."""
        self.links, self.excluded, self.lengths = {}, {}, {}
        files = {(i, f["name"]) for i, listing in listings.items() for f in listing["files"]}
        for kind, entries in (("links", data.get("links", [])),
                              ("exclude", data.get("exclude", []))):
            for entry in entries:
                file = (entry.get("item"), entry.get("file"))
                if file not in files:
                    raise BuildError(f"corrections.json: no such file: {file[0]}/{file[1]}")
                if file in self.links or file in self.excluded:
                    raise BuildError(f"corrections.json: listed twice: {file[0]}/{file[1]}")
                if kind == "exclude":
                    self.excluded[file] = entry.get("reason") or "no reason given"
                elif entry.get("episode") in episode_ids:
                    self.links[file] = episode_ids[entry["episode"]]
                else:
                    raise BuildError(f"corrections.json: no such episode: {entry.get('episode')} "
                                     f"for {file[0]}/{file[1]}")
        for item, lengths in data.get("lengths", {}).items():
            for name, seconds in lengths.items():
                if (item, name) not in files:
                    raise BuildError(f"lengths.json: no such file: {item}/{name}")
                if parse_length(seconds) is None:
                    raise BuildError(f"lengths.json: no valid length for {item}/{name}")
                self.lengths[item, name] = seconds
