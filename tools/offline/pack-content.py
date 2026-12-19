"""Build content.sqlite: everything the app teaches from, read on the phone without a network.

Usage: python tools/offline/pack-content.py <published.sqlite> <backend checkout>

published.sqlite is the backend's own export of one complete KALA release (npm run kala:sqlite). This adds
the topics with their word senses, the game synonyms, the related words and a Vietnamese index to it.
rank-topics.py then rewrites the sense table and adds the table near. The Kotlin reader is ContentDatabase; change SCHEMA there and here together.
"""

from collections import Counter, defaultdict
import hashlib
import json
from math import log2
from pathlib import Path
import re
import sqlite3
import sys
import unicodedata

SCHEMA = 3
NOTE = re.compile(r"\([^()]*\)")
SPLIT = re.compile(r"[,;\n/]")
EDGES = " .…!?:\"'“”-–"
MAX_PHRASE = 40

published, backend = map(Path, sys.argv[1:3])
labels = backend / ".local/kala-topics-v3"
data = backend / "tools/personalization/data/kala-tu-dien-day-du-v2"
output = Path(".local/offline/assets/content.sqlite")


def normalize(text):
    """Same key as ContentDatabase.normalize."""
    return re.sub(r"[ \t\n\x0b\f\r]+", " ", unicodedata.normalize("NFKC", text).strip()).lower()


def fold(text):
    """Vietnamese without its marks, same as ContentDatabase.fold: "hạnh phúc" and "hanh phuc" share one key."""
    marks = unicodedata.normalize("NFD", text.replace("đ", "d"))
    return "".join(letter for letter in marks if not unicodedata.combining(letter))


def phrases(meanings):
    """The separate Vietnamese phrases of a word, in the order the dictionary gives them."""
    found = {}
    for meaning in meanings:
        for part in SPLIT.split(NOTE.sub("", meaning["text"])):
            phrase = normalize(part).strip(EDGES)
            if phrase and len(phrase) <= MAX_PHRASE:
                found.setdefault(phrase, len(found))
    return found


def read_json(path):
    return json.loads(path.read_bytes())


def commonness(words, sense_labels, related):
    """Word ids, everyday words first. Search results, suggestions and Vietnamese matches follow this order."""
    # Ids without the KALA prefix are the everyday words of the backend's sample release.
    levels = {word: "A1" for word in words if not word.startswith("kala_w_")}
    for word, _, label in sense_labels:
        if label["cefrSource"].startswith(("englishcue", "e5")):
            levels[word] = min(levels.get(word, "Z"), label["cefr"])
    listed = Counter(term for kinds in related.values() for groups in kinds.values() for _, terms in groups for term in terms)
    return sorted(words, key=lambda word: (
        levels.get(word, "Z"), -listed[normalize(words[word]["spelling"])], len(words[word]["spelling"]), words[word]["spelling"], word))


def main():
    source = sqlite3.connect(published.resolve().as_uri() + "?mode=ro", uri=True)
    release, target = source.execute("select base,target from checkpoint").fetchone()
    if not release.startswith("kala-local-") or target:
        raise SystemExit("A complete published KALA dictionary is required.")
    words = {word: json.loads(payload) for word, payload in source.execute("select id,payload from word where slot=0")}
    lookups = source.execute("select kind,lookup,word_id from lookup where slot=0").fetchall()
    source.close()
    meanings = {item["id"]: (word, bool(item["example"])) for word, entry in words.items() for item in entry["meanings"]}

    sense_labels = []
    with (labels / "goi-y.jsonl").open(encoding="utf8") as rows:
        for label in map(json.loads, rows):
            if label["meaningId"] in meanings:
                word, example = meanings[label["meaningId"]]
                sense_labels.append((word, example, label))

    related = read_json(data / "related.review.json")["entries"]
    number = {word: index for index, word in enumerate(commonness(words, sense_labels, related), 1)}
    spelled, sources = defaultdict(set), {}
    for kind, key, word in lookups:
        if kind == 0:
            spelled[key].add(word)
        else:
            sources[key] = word
    for headword, kinds in related.items():
        word = sources.get(normalize("av:" + headword))
        if word is None:
            continue
        # Every term shown opens an entry, and never the one it is shown on.
        groups = {
            kind: kept for kind, rows in kinds.items()
            if (kept := [
                {"label": pos, "text": ", ".join(found)} for pos, terms in rows
                if (found := [term for term in terms if spelled.get(term) and word not in spelled[term]])
            ])
        }
        if groups:
            words[word]["related"] = groups

    output.parent.mkdir(parents=True, exist_ok=True)
    temporary = output.with_suffix(".tmp")
    temporary.unlink(missing_ok=True)
    db = sqlite3.connect(temporary)
    db.executescript(f"""
    pragma page_size = 4096;
    pragma journal_mode = off;
    pragma synchronous = off;
    pragma user_version = {SCHEMA};
    create table android_metadata(locale text);
    insert into android_metadata values('en_US');
    create table release(id text not null);
    -- number runs from the most to the least common word.
    create table word(number integer primary key, id text not null unique, payload text not null);
    -- kind 0: a spelling; kind 1: the KALA entry a word came from.
    create table lookup(kind integer, key text, word integer, primary key(kind, key, word)) without rowid;
    -- key is the phrase without marks. rank is low for common words that list the phrase early.
    create table vietnamese(key text, rank integer, word integer, phrase text, primary key(key, rank, word, phrase)) without rowid;
    create table topic(id text primary key, title text not null);
    create table sense(id text, word integer, topic text, level text, review integer, example integer, primary key(id, topic));
    create table synonym(id text, other text, primary key(id, other)) without rowid;
    """)
    db.execute("insert into release values(?)", (release,))
    db.executemany("insert into word values(?,?,?)", (
        (number[word], word, json.dumps(words[word], ensure_ascii=False, separators=(",", ":"))) for word in sorted(number, key=number.get)))
    db.executemany("insert or ignore into lookup values(?,?,?)", ((kind, key, number[word]) for kind, key, word in lookups))
    db.executemany("insert into vietnamese values(?,?,?,?)", (
        (fold(phrase), round(10 * log2(number[word]) + 8 * place), number[word], phrase) for word, entry in words.items() for phrase, place in phrases(entry["meanings"]).items()))
    db.executemany("insert into topic values(?,?)", (row[:2] for row in read_json(labels / "kala-topics.json")))
    db.executemany("insert or ignore into sense values(?,?,?,?,?,?)", (
        (label["meaningId"], number[word], topic, label["cefr"], label["topicNeedsReview"], example)
        for word, example, label in sense_labels for topic in label["topicIds"]))
    for link in read_json(data / "connections.review.json")["connections"]:
        a, b = link["sourceMeaningId"], link["targetMeaningId"]
        if a in meanings and b in meanings:
            db.executemany("insert or ignore into synonym values(?,?)", [(a, b), (b, a)])
    db.executescript("create index by_topic on sense(topic, level, review); create index by_word on sense(word);")
    db.commit()
    db.execute("vacuum")
    if db.execute("pragma integrity_check").fetchone()[0] != "ok":
        raise SystemExit("SQLite integrity check failed.")
    print(release)
    for table in ("word", "lookup", "vietnamese", "topic", "sense", "synonym"):
        print(table, db.execute("select count(*) from " + table).fetchone()[0])
    print("words with related words", sum(bool(entry["related"]) for entry in words.values()))
    db.close()
    with temporary.open("rb") as stream:
        digest = hashlib.file_digest(stream, "sha256").hexdigest()
    size = temporary.stat().st_size
    temporary.replace(output)
    output.with_suffix(".sha256").write_text(digest, encoding="ascii")
    print(f"{output}: {size / 1e6:.0f} MB")


if __name__ == "__main__":
    main()
