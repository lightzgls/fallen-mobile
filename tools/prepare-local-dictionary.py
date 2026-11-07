#!/usr/bin/env python3
"""Validate and stage the optional sibling KALA SQLite database as an ignored Android asset."""

from __future__ import annotations

import argparse
import shutil
import sqlite3
import sys
from pathlib import Path


ROOT = Path(__file__).resolve().parents[1]
DEFAULT_SOURCE = ROOT.parent / "kala-dictionary" / "dictionary-full.sqlite"
DEFAULT_DESTINATION = (
    ROOT
    / "app"
    / "src"
    / "localDictionary"
    / "assets"
    / "dictionary"
    / "kala-9.5.2.sqlite"
)
EXPECTED_COLUMNS = {
    "av": {"word", "pro", "mean", "entry_html", "entry_text", "content_source"},
    "va": {"word", "word_ko_dau", "mean", "entry_html", "entry_text", "content_source"},
}


def validate_database(source: Path) -> None:
    uri = source.resolve().as_uri() + "?mode=ro"
    with sqlite3.connect(uri, uri=True) as database:
        tables = {
            row[0]
            for row in database.execute(
                "SELECT name FROM sqlite_master WHERE type = 'table'"
            )
        }
        for table, required_columns in EXPECTED_COLUMNS.items():
            if table not in tables:
                raise ValueError(f"Source database is missing table {table!r}")
            actual_columns = {
                row[1] for row in database.execute(f"PRAGMA table_info({table})")
            }
            if not required_columns.issubset(actual_columns):
                missing = ", ".join(sorted(required_columns - actual_columns))
                raise ValueError(f"Table {table!r} is missing columns: {missing}")
        integrity = database.execute("PRAGMA quick_check").fetchone()
        if not integrity or integrity[0] != "ok":
            raise ValueError(f"SQLite quick_check failed: {integrity!r}")


def parse_arguments() -> argparse.Namespace:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--source", type=Path, default=DEFAULT_SOURCE)
    parser.add_argument("--destination", type=Path, default=DEFAULT_DESTINATION)
    parser.add_argument(
        "--force",
        action="store_true",
        help="replace an existing generated asset; the source is never changed",
    )
    return parser.parse_args()


def main() -> int:
    args = parse_arguments()
    source = args.source.resolve()
    destination = args.destination.resolve()
    if not source.is_file():
        print(f"Source database not found: {source}", file=sys.stderr)
        return 2
    if source == destination:
        print("Source and destination must be different files", file=sys.stderr)
        return 2
    if destination.exists() and not args.force:
        print(
            f"Generated asset already exists: {destination}\n"
            "Use --force to replace the generated copy.",
            file=sys.stderr,
        )
        return 2

    print("Checking KALA database schema and SQLite integrity (read-only)...")
    validate_database(source)
    destination.parent.mkdir(parents=True, exist_ok=True)
    temporary = destination.with_name(destination.name + ".tmp")
    if temporary.exists():
        temporary.unlink()
    try:
        shutil.copyfile(source, temporary)
        temporary.replace(destination)
    finally:
        if temporary.exists():
            temporary.unlink()

    size_mib = destination.stat().st_size / (1024 * 1024)
    print(f"Staged unchanged {size_mib:.1f} MiB asset at {destination}")
    print(
        "RIGHTS: KALA 9.5.2 APK data has no verified redistribution license in this workspace. "
        "Keep this asset local; do not distribute the database or an APK containing it "
        "until permission and attribution are confirmed."
    )
    print("To include it in a local build, pass -PincludeLocalDictionary=true to Gradle.")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
