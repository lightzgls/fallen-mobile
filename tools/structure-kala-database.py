"""Upgrade the complete KALA database to typed definitions and word forms, with no catch-all text section."""

import argparse
from collections import Counter
import importlib.util
import json
from pathlib import Path
import sqlite3


def load(name, filename):
    spec = importlib.util.spec_from_file_location(name, Path(__file__).with_name(filename))
    result = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(result)
    return result


def upgrade(source_path, output_path):
    sections = load("kala_entry_structure", "kala_entry_structure.py")
    helpers = load("kala_preview_relations", "prepare-dictionary-preview.py")
    source_path, output_path = Path(source_path).resolve(), Path(output_path).resolve()
    if output_path.exists():
        raise FileExistsError(f"Choose a new output path: {output_path}")
    output_path.parent.mkdir(parents=True, exist_ok=True)
    source = sqlite3.connect(source_path.as_uri() + "?mode=ro", uri=True)
    target = sqlite3.connect(output_path)
    counts = Counter()
    try:
        source.backup(target)
        target.execute("CREATE INDEX IF NOT EXISTS source_entry_id ON source_entry(direction,entry_id)")
        target.commit()
        for index, (direction, ident, payload) in enumerate(source.execute("SELECT direction,id,payload FROM entry"), 1):
            word = json.loads(payload)
            rows = [json.loads(row[0]) for row in target.execute("SELECT payload FROM source_entry INDEXED BY source_entry_id WHERE direction=? AND entry_id=?", (direction, ident))]
            sections.structure_word(word, rows, helpers.plain, helpers.groups)
            word["releaseId"] = "kala-9.5.2-formatted-v2"
            counts["entries"] += 1
            counts["englishMeanings"] += len(word["englishMeanings"])
            counts["forms"] += len(word["forms"])
            counts["glosses"] += sum(len(sense.get("englishGlosses", [])) for sense in word["meanings"])
            counts["usageNotes"] += len(word["usageNotes"])
            counts["references"] += len(word["references"])
            counts["unclassifiedSections"] += len(word["supplements"])
            target.execute("UPDATE entry SET payload=? WHERE direction=? AND id=?", (json.dumps(word, ensure_ascii=False, separators=(",", ":")), direction, ident))
            if index % 10000 == 0:
                target.commit()
                print(f"Structured {index:,} dictionary entries", flush=True)
        metadata = {key: json.loads(value) for key, value in source.execute("SELECT key,value FROM metadata")}
        metadata.update(releaseId="kala-9.5.2-formatted-v2", formatVersion=2, structureCounts=dict(counts))
        for key, value in metadata.items():
            target.execute("INSERT OR REPLACE INTO metadata VALUES (?,?)", (key, json.dumps(value, ensure_ascii=False)))
        target.commit()
        assert target.execute("PRAGMA quick_check").fetchone()[0] == "ok"
        assert target.execute("SELECT count(*) FROM source_entry").fetchone()[0] == metadata["sourceRowsPreserved"]
        output_path.with_suffix(".report.json").write_text(json.dumps(metadata, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
        print(json.dumps(metadata, ensure_ascii=True), flush=True)
    finally:
        target.close()
        source.close()


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--input", required=True, type=Path)
    parser.add_argument("--output", required=True, type=Path)
    args = parser.parse_args()
    upgrade(args.input, args.output)
