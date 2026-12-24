"""Fetch and store the MP3 listings of archive.org's OTRR singles sets."""
import json
import os
import re
import time
import urllib.error
import urllib.parse
import urllib.request
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

from errors import BuildError

ARCHIVE = "https://archive.org"
ITEM_PATTERN = re.compile(r"OTRR_.*Singles.*", re.IGNORECASE)
SAFE_IDENTIFIER = re.compile(r"[A-Za-z0-9][A-Za-z0-9._-]*")
MAX_PARALLEL = 3
SEARCH_ROWS = 1000
INDEX = "items.json"


class Archive:
    """The two archive.org endpoints the build uses."""

    def __init__(self, base=ARCHIVE, attempts=4, delay=2.0, timeout=60):
        self.base, self.attempts, self.delay, self.timeout = base, attempts, delay, timeout

    def _get(self, path):
        for attempt in range(1, self.attempts + 1):
            try:
                with urllib.request.urlopen(self.base + path, timeout=self.timeout) as response:
                    return json.load(response)
            except (OSError, ValueError) as error:    # includes HTTP and JSON errors
                permanent = isinstance(error, urllib.error.HTTPError) and error.code == 404
                if permanent or attempt == self.attempts:
                    raise BuildError(f"cannot fetch {self.base + path}: {error}") from error
                time.sleep(self.delay * attempt)

    def search(self):
        """Identifiers of every OTRR singles set, sorted."""
        query = urllib.parse.urlencode({
            "q": "identifier:OTRR_*Singles*", "fl[]": "identifier",
            "rows": SEARCH_ROWS, "output": "json"})
        response = self._get(f"/advancedsearch.php?{query}").get("response") or {}
        docs = response.get("docs") or []
        if not docs or response.get("numFound") != len(docs):
            raise BuildError(f"archive.org search returned {len(docs)} of "
                             f"{response.get('numFound')} items")
        found = {doc["identifier"] for doc in docs}
        return sorted(i for i in found
                      if ITEM_PATTERN.fullmatch(i) and SAFE_IDENTIFIER.fullmatch(i))

    def listing(self, identifier):
        """The item's title and MP3 files, reduced to what the build needs."""
        data = self._get(f"/metadata/{urllib.parse.quote(identifier)}")
        if not data.get("files"):
            raise BuildError(f"archive.org returned no files for {identifier}")
        title = (data.get("metadata") or {}).get("title") or ""
        if isinstance(title, list):
            title = title[0]
        files = [{
            "name": f["name"],
            "size": int(f.get("size") or 0),
            "length": f.get("length"),
            "md5": f.get("md5"),
            "format": f.get("format"),
            "original": f.get("source") == "original",
        } for f in data["files"] if f["name"].lower().endswith(".mp3")]
        files.sort(key=lambda f: f["name"])
        return {"identifier": identifier, "title": title, "files": files}


def _write(path, text):
    temp = path.with_name(f".{path.name}.{os.getpid()}.tmp")
    temp.write_text(text, encoding="utf-8")
    os.replace(temp, path)


def format_listing(listing):
    """JSON with one file per line, so that refreshes give readable diffs."""
    def dump(value):
        return json.dumps(value, ensure_ascii=False)
    lines = ",\n".join("  " + dump(f) for f in listing["files"])
    return (f'{{"identifier": {dump(listing["identifier"])},\n'
            f' "title": {dump(listing["title"])},\n'
            f' "files": [\n{lines}\n]}}\n')


def load_listings(directory, archive, refresh=False, log=print):
    """Return all listings by identifier, fetching those that are not saved."""
    directory = Path(directory)
    directory.mkdir(parents=True, exist_ok=True)
    index = directory / INDEX
    if refresh or not index.exists():
        identifiers = archive.search()
        _write(index, json.dumps(identifiers, indent=1) + "\n")
    else:
        identifiers = json.loads(index.read_text(encoding="utf-8"))

    missing = [i for i in identifiers if refresh or not (directory / f"{i}.json").exists()]
    if missing:
        log(f"Fetching {len(missing)} of {len(identifiers)} listings")

    def fetch(identifier):
        try:
            _write(directory / f"{identifier}.json", format_listing(archive.listing(identifier)))
        except BuildError as error:
            return f"{identifier}: {error}"

    with ThreadPoolExecutor(MAX_PARALLEL) as pool:
        failures = [f for f in pool.map(fetch, missing) if f]
    if failures:
        raise BuildError("could not fetch these listings:\n  " + "\n  ".join(failures))
    return {i: json.loads((directory / f"{i}.json").read_text(encoding="utf-8"))
            for i in identifiers}
