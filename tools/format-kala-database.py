"""Convert every KALA row in both directions into an indexed fallEN offline database."""

import argparse
from collections import Counter, defaultdict
import hashlib
import importlib.util
import json
from pathlib import Path
import re
import sqlite3
import sys

sys.dont_write_bytecode = True


def module(name, path):
    spec = importlib.util.spec_from_file_location(name, path)
    result = importlib.util.module_from_spec(spec)
    sys.modules[name] = result
    spec.loader.exec_module(result)
    return result


related = module("kala_preview_relations", Path(__file__).with_name("prepare-dictionary-preview.py"))
structure = module("kala_entry_structure", Path(__file__).with_name("kala_entry_structure.py"))


def encoded(value):
    return json.dumps(value, ensure_ascii=False, separators=(",", ":"))


def identifier(prefix, value):
    return prefix + hashlib.sha256(value.encode("utf-8")).hexdigest()[:24]


def resolve(groups, normalize):
    targets = {}
    for key, rows in groups.items():
        names = {normalize(row["mean"].strip()[1:]) for row in rows
                 if not row["has_body"] and row["mean"].strip().startswith("@")}
        if len(names) == 1 and all(not row["has_body"] and row["mean"].strip().startswith("@") for row in rows):
            targets[key] = next(iter(names))
    roots = {}
    for key in groups:
        trail, seen, cursor = [], set(), key
        while cursor not in roots and cursor in targets and cursor not in seen:
            trail.append(cursor)
            seen.add(cursor)
            cursor = targets[cursor]
        root = roots.get(cursor, cursor)
        valid = cursor in groups and cursor not in seen
        # Retain unresolved redirects as independent entries, with original source data.
        for item in trail:
            roots[item] = root if valid else item
        roots.setdefault(key, root if valid else key)
    return roots


def format_database(source_path, output_path, parser_path):
    lexical = module("kala_full_lexical", parser_path)
    source_path, output_path = Path(source_path).resolve(), Path(output_path).resolve()
    if output_path.exists():
        raise FileExistsError(f"Choose a new output path: {output_path}")
    output_path.parent.mkdir(parents=True, exist_ok=True)
    source = sqlite3.connect(source_path.as_uri() + "?mode=ro", uri=True)
    source.row_factory = sqlite3.Row
    target = sqlite3.connect(output_path)
    counts = Counter()
    release = "kala-9.5.2-formatted-v2"
    try:
        target.executescript('''
            PRAGMA journal_mode=DELETE;
            CREATE TABLE metadata(key TEXT PRIMARY KEY, value TEXT NOT NULL) WITHOUT ROWID;
            CREATE TABLE entry(direction TEXT, id TEXT, headword TEXT, phonetic TEXT, short_mean TEXT,
                payload TEXT NOT NULL, PRIMARY KEY(direction,id)) WITHOUT ROWID;
            CREATE TABLE lookup(direction TEXT, lookup TEXT COLLATE NOCASE, entry_id TEXT,
                PRIMARY KEY(direction,lookup,entry_id)) WITHOUT ROWID;
            CREATE TABLE source_entry(direction TEXT, headword TEXT, entry_id TEXT, payload TEXT NOT NULL,
                PRIMARY KEY(direction,headword)) WITHOUT ROWID;
        ''')
        for direction in ("av", "va"):
            groups = defaultdict(list)
            for row in source.execute(f"SELECT word,coalesce(mean,'') AS mean,length(coalesce(entry_html,''))>0 AS has_body FROM {direction} ORDER BY word"):
                groups[lexical.normalize_key(row["word"])].append(dict(row))
            roots = resolve(groups, lexical.normalize_key)
            aliases = defaultdict(list)
            for key, root in roots.items():
                aliases[root].extend(groups[key])
            for index, key in enumerate(sorted(set(roots.values()))):
                rows = [dict(source.execute(f"SELECT * FROM {direction} WHERE word=?", (item["word"],)).fetchone()) for item in groups[key]]
                word_id = identifier("kala_w_" if direction == "av" else "kala_va_w_", key)
                meanings, relations, supplements = {}, {}, []
                phonetics = []
                for row in rows:
                    html = row.get("entry_html") or ""
                    pro = row.get("pro") or ""
                    phonetic = lexical.phonetic(pro)
                    if phonetic and phonetic not in phonetics:
                        phonetics.append(phonetic)
                    senses = lexical.parse_entry(html, pro, row.get("mean") or "")
                    if not senses:
                        fallback = row.get("mean") or ""
                        if not fallback.strip().startswith("@"):
                            fallback = lexical.clean(fallback.replace("#", "; "))
                            if fallback:
                                senses = [lexical.Sense("other", fallback)]
                                counts[f"{direction}.short_fallbacks"] += 1
                    for sense in senses:
                        sense_key = (sense.pos, sense.text)
                        meaning = meanings.setdefault(sense_key, {
                            "id": identifier("kala_m_", encoded([direction, key, sense.pos, sense.text])),
                            "partOfSpeech": sense.pos, "text": sense.text, "examples": [],
                        })
                        for pair in sense.examples + sense.unpaired:
                            example = {"text": pair.get("example", ""), "translation": pair.get("exampleTranslation", "")}
                            if example not in meaning["examples"]:
                                meaning["examples"].append(example)
                        for gloss in sense.glosses:
                            supplement = {"title": f"Định nghĩa tiếng Anh · {sense.text}", "text": gloss}
                            if supplement not in supplements:
                                supplements.append(supplement)
                    for kind, items in related.related_groups(html).items():
                        for item in items:
                            if item not in relations.setdefault(kind, []):
                                relations[kind].append(item)
                    for attrs, body in re.findall(r"<section\b([^>]*)>([\s\S]*?)</section>", html, re.I):
                        section = re.search(r"data-section-index\s*=\s*['\"](\d+)", attrs, re.I)
                        section_index = section[1] if section else "0"
                        if section_index == "1" or section_index not in {"0", "2", "3", "4"}:
                            text = related.plain(body)
                            if text:
                                supplements.append({"title": "Định nghĩa tiếng Anh" if section_index == "1" else "Thông tin từ điển", "text": text})
                        elif section_index == "4":
                            for label, text in related.groups(body, r"<h4\b[^>]*>([\s\S]*?)</h4>"):
                                if label and label.lower() not in {"family word", "changing", "derivation", "collocation", "collocations"}:
                                    title = {"tense": "Dạng động từ", "plural": "Số nhiều", "compare": "So sánh"}.get(label.lower(), label)
                                    supplements.append({"title": title, "text": text})
                    if not senses and not supplements and not meanings:
                        text = row.get("entry_text") or related.plain(html) or row.get("mean") or ""
                        if text:
                            supplements.append({"title": "Nội dung nguồn", "text": text})
                phrases = [meaning["text"] for meaning in meanings.values()
                           if meaning["partOfSpeech"] in {"idiom", "phrase", "phrasal verb", "verb phrase", "noun phrase"}]
                if phrases:
                    relations.setdefault("COLLOCATION", []).append({"label": "Thành ngữ và cụm từ", "text": "\n".join(dict.fromkeys(phrases))})
                for meaning in meanings.values():
                    first = next((example for example in meaning["examples"] if example["text"]), {})
                    meaning.update(example=first.get("text", ""), translation=first.get("translation", ""))
                phonetic = " ".join(phonetics)
                spelling = rows[0]["word"]
                word = {"id": word_id, "version": 1, "spelling": spelling, "phonetic": phonetic,
                        "releaseId": release, "speechText": spelling, "meanings": list(meanings.values()),
                        "related": relations, "supplements": supplements}
                structure.structure_word(word, rows, related.plain, related.groups)
                short_mean = next((meaning["text"] for meaning in meanings.values()), rows[0].get("mean") or "")
                target.execute("INSERT INTO entry VALUES (?,?,?,?,?,?)", (direction, word_id, spelling, phonetic, short_mean, encoded(word)))
                for item in aliases[key]:
                    original = dict(source.execute(f"SELECT * FROM {direction} WHERE word=?", (item["word"],)).fetchone())
                    target.execute("INSERT INTO source_entry VALUES (?,?,?,?)", (direction, original["word"], word_id, encoded(original)))
                    search_keys = {lexical.normalize_key(original["word"])}
                    if direction == "va" and original.get("word_ko_dau"):
                        search_keys.add(lexical.normalize_key(original["word_ko_dau"]))
                    target.executemany("INSERT OR IGNORE INTO lookup VALUES (?,?,?)", [(direction, value, word_id) for value in search_keys if value])
                    counts[f"{direction}.source_rows"] += 1
                counts[f"{direction}.entries"] += 1
                counts[f"{direction}.meanings"] += len(word["meanings"])
                counts[f"{direction}.english_meanings"] += len(word["englishMeanings"])
                counts[f"{direction}.forms"] += len(word["forms"])
                counts[f"{direction}.examples"] += sum(len(meaning["examples"]) for meaning in meanings.values())
                counts[f"{direction}.supplements"] += len(word["supplements"])
                counts[f"{direction}.without_meanings"] += not meanings
                for kind, items in relations.items():
                    counts[f"{direction}.{kind.lower()}_groups"] += len(items)
                if (index + 1) % 10000 == 0:
                    target.commit()
                    print(f"{direction}: {index + 1:,} entries formatted", flush=True)
            expected = source.execute(f"SELECT count(*) FROM {direction}").fetchone()[0]
            if counts[f"{direction}.source_rows"] != expected:
                raise ValueError(f"Source coverage mismatch for {direction}: {counts[f'{direction}.source_rows']} != {expected}")
        with source_path.open("rb") as stream:
            source_hash = hashlib.file_digest(stream, "sha256").hexdigest()
        report = {"releaseId": release, "inputSha256": source_hash, "counts": dict(counts),
                  "sourceRowsPreserved": sum(counts[f"{direction}.source_rows"] for direction in ("av", "va")),
                  "redistributionAllowed": False, "formatVersion": 2}
        target.executemany("INSERT INTO metadata VALUES (?,?)", [(key, encoded(value)) for key, value in report.items()])
        target.execute("CREATE INDEX lookup_entry ON lookup(direction,entry_id)")
        target.execute("CREATE INDEX lookup_key ON lookup(lookup,direction,entry_id)")
        target.commit()
        if target.execute("PRAGMA quick_check").fetchone()[0] != "ok":
            raise ValueError("Output SQLite integrity check failed")
        missing = target.execute("SELECT count(*) FROM source_entry s LEFT JOIN entry e ON e.direction=s.direction AND e.id=s.entry_id WHERE e.id IS NULL").fetchone()[0]
        if missing:
            raise ValueError(f"Source rows without formatted entries: {missing}")
        report["outputBytes"] = output_path.stat().st_size
        output_path.with_suffix(".report.json").write_text(json.dumps(report, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
        print(encoded(report), flush=True)
        return report
    finally:
        target.close()
        source.close()


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--input", required=True, type=Path)
    parser.add_argument("--output", required=True, type=Path)
    parser.add_argument("--parser", type=Path, default=Path(__file__).resolve().parents[2] / "fallEN/tools/dictionary/kala/lexical.py")
    args = parser.parse_args()
    format_database(args.input, args.output, args.parser)
