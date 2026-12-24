#!/usr/bin/env python3
"""Build the app's catalog from otter.sqlite and archive.org's OTRR singles sets."""
import argparse
import json
import sys
from pathlib import Path

from errors import BuildError
from listings import Archive, load_listings
from output import build, sample_links

HERE = Path(__file__).resolve().parent
ROOT = HERE.parent.parent


def read_json(path):
    try:
        return json.loads(path.read_text(encoding="utf-8"))
    except (OSError, ValueError) as error:
        raise BuildError(f"cannot read {path}: {error}") from error


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    commands = parser.add_subparsers(dest="command", required=True)
    fetch = commands.add_parser("fetch", help="save the archive.org listings")
    fetch.add_argument("--refresh", action="store_true", help="fetch all listings again")
    make = commands.add_parser("build", help="write catalog.db and the match report")
    make.add_argument("--output", type=Path,
                      default=ROOT / "app/src/main/assets/catalog.db", help="default: %(default)s")
    sample = commands.add_parser("sample", help="print random links for review")
    sample.add_argument("--count", type=int, default=100)
    sample.add_argument("--seed", type=int, default=1)
    args = parser.parse_args()

    try:
        listings = load_listings(HERE / "listings", Archive(),
                                 refresh=getattr(args, "refresh", False))
        if args.command == "fetch":
            files = sum(len(listing["files"]) for listing in listings.values())
            print(f"{len(listings)} listings with {files:,} MP3 files")
            return
        inputs = (ROOT / "otter.sqlite", listings, read_json(HERE / "aliases.json"),
                  dict(read_json(HERE / "corrections.json"),
                       lengths=read_json(HERE / "lengths.json")))
        if args.command == "sample":
            print("\n".join(sample_links(*inputs, args.count, args.seed)))
            return
        totals = build(*inputs, args.output, HERE / "report/report.md")
        for name, value in totals.items():
            if isinstance(value, int):
                print(f"{name}: {value:,}")
        print(f"Wrote {args.output} and {HERE / 'report/report.md'}")
    except BuildError as error:
        sys.exit(f"error: {error}")


if __name__ == "__main__":
    main()
