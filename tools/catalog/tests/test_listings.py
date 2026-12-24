import json
import tempfile
import threading
import unittest
import urllib.parse
from collections import Counter
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path

import context  # noqa: F401
from errors import BuildError
from listings import Archive, load_listings

ITEMS = ["OTRR_Suspense_Singles", "OTRR_Jack_Benny_Singles_1932-1934", "Otrr_Escape_singles"]


class FakeArchive(BaseHTTPRequestHandler):
    def do_GET(self):
        s = self.server
        s.requests[self.path.split("?")[0]] += 1
        if self.path.startswith("/advancedsearch.php"):
            names = ITEMS + ["OTRR_Suspense_Certified", "Other_Singles"]
            return self.reply({"response": {"numFound": len(names),
                                            "docs": [{"identifier": i} for i in names]}})
        name = urllib.parse.unquote(self.path.rsplit("/", 1)[-1])
        if s.failures.get(name, 0) > 0:
            s.failures[name] -= 1
            return self.send_error(503)
        self.reply({"metadata": {"title": name}, "files": [
            {"name": "b é.mp3", "size": "20", "length": "1:00", "md5": "b", "source": "original"},
            {"name": "a.MP3", "size": "10", "length": "60", "md5": "a", "source": "derivative"},
            {"name": "cover.png", "size": "5"}]})

    def reply(self, data):
        body = json.dumps(data).encode()
        self.send_response(200)
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)

    def log_message(self, *args):
        pass


class ListingsTest(unittest.TestCase):
    def setUp(self):
        self.server = ThreadingHTTPServer(("127.0.0.1", 0), FakeArchive)
        self.server.requests, self.server.failures = Counter(), {}
        threading.Thread(target=self.server.serve_forever, args=(0.01,), daemon=True).start()
        self.addCleanup(self.server.server_close)
        self.addCleanup(self.server.shutdown)
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.dir = Path(temp.name)
        self.archive = Archive(f"http://127.0.0.1:{self.server.server_port}", 3, 0)

    def load(self, **options):
        return load_listings(self.dir, self.archive, log=lambda *_: None, **options)

    def test_finds_all_singles_sets_and_keeps_only_mp3s(self):
        listings = self.load()
        self.assertEqual(sorted(ITEMS), sorted(listings))
        files = listings["OTRR_Suspense_Singles"]["files"]
        self.assertEqual(["a.MP3", "b é.mp3"], [f["name"] for f in files])
        self.assertEqual([False, True], [f["original"] for f in files])

    def test_saved_listings_are_reused_until_refreshed(self):
        first = self.load()
        count = self.server.requests.total()
        self.assertEqual(first, self.load())
        self.assertEqual(count, self.server.requests.total())
        self.load(refresh=True)
        self.assertEqual(2 * count, self.server.requests.total())

    def test_retries_temporary_failures(self):
        self.server.failures[ITEMS[0]] = 2
        self.assertIn(ITEMS[0], self.load())
        self.assertEqual(3, self.server.requests[f"/metadata/{ITEMS[0]}"])

    def test_reports_the_item_that_cannot_be_fetched(self):
        self.server.failures[ITEMS[1]] = 99
        with self.assertRaisesRegex(BuildError, ITEMS[1]):
            self.load()
        self.server.failures.clear()
        self.server.requests.clear()
        self.load()
        self.assertEqual({f"/metadata/{ITEMS[1]}": 1}, dict(self.server.requests))


if __name__ == "__main__":
    unittest.main()
