"""Second step of content.sqlite: which words open each topic, and which words are close in meaning.

Usage: python tools/offline/rank-topics.py <backend checkout>      (needs numpy; can run again on its own output)

KALA files every sense under one automatic topic, in alphabetical order and without the most basic words, so a
topic used to open with "able, act, add". This step compares the E5 vectors of the senses (the backend's FAISS
index, an exact inner product index, read here with numpy) with the words of topic-core.txt and rewrites:

  sense  review 0: fits the topic, best first (rowid order): topic-core.txt, then by closeness. 1: not clearly.
  near   for each word the numbers of the closest topic words, closest first. The widget suggests from it.
"""

from collections import defaultdict
import hashlib
import json
from pathlib import Path
import re
import shutil
import sqlite3
import sys

import numpy as np

CORE = Path(__file__).with_name("topic-core.txt")
CONTENT = Path(".local/offline/assets/content.sqlite")
LEVELS = ("A1", "A2", "B1")
DIMENSION = 768
MARGIN = 0.015  # How much closer to its topic than to any other a word has to be.
NEAR_PER_LEVEL = {"A1": 25, "A2": 80, "B1": 200}  # Besides the core words, the words the widget may suggest.
NEAR = 5  # After these the words of a rare topic get far-fetched.
SAME_TOPIC = 0.04
BLOCK = 4096

FIELD = re.compile(r"\((Kinh tế|Vật lý|Xây dựng|Kỹ thuật|Hoá học|Sinh học|Toán học|Tin học)")
POOR = re.compile(r"từ cổ|từ lóng|nghĩa bóng|thơ ca|tiếng địa phương|hiếm")
CLASSIFIER = re.compile(r"^(?:sự|con|cái|quả|người|chiếc|cây|bệnh|chứng|nhà|màu|môn|việc|lễ|món|có|đàn|bộ)\s+")
NOTE = re.compile(r"\([^)]*\)")


def read_core():
    """(topic, level, spelling, Vietnamese hint) in the order of the file."""
    for line in CORE.read_text(encoding="utf8").splitlines():
        if line and not line.startswith("#"):
            head, words = line.split(": ", 1)
            topic, level = head.split()
            for item in words.split(", "):
                yield topic, level, *item.split("=", 1)


def pick(entries, hint):
    """The (word number, meaning) of a spelling whose Vietnamese text matches the hint best."""
    hint = hint.lower()
    whole = re.compile(r"(?<!\w)" + re.escape(hint) + r"(?!\w)")
    best = None
    for number, meanings in entries:
        for place, meaning in enumerate(meanings):
            text = meaning["text"].lower()
            if not whole.search(text):
                continue
            parts = [part.strip() for part in re.split(r"[,;\n]", NOTE.sub("", text))]
            fit = min(
                (0 if hint in (part, CLASSIFIER.sub("", part)) else 1 if part.startswith(hint) else 2) + (0.5 if index else 0)
                for index, part in enumerate(parts))
            key = (meaning["partOfSpeech"] == "idiom", bool(POOR.search(text)), meaning["partOfSpeech"] == "other",
                   fit + 1.4 * bool(FIELD.match(meaning["text"])), number, place)
            if best is None or key < best[0]:
                best = key, number, meaning
    return best and best[1:]


def plain(spelling, meaning):
    """A word worth suggesting in this meaning: not an idiom, an abbreviation, an old or a technical sense."""
    text = meaning["text"]
    return (re.fullmatch(r"[a-z]{3,}( [a-z]+)?", spelling) and meaning["partOfSpeech"] not in ("idiom", "other")
            and not POOR.search(text) and not FIELD.match(text) and "viết tắt" not in text and not text.startswith("như "))


def same_family(a, b):
    return a in b or b in a or (len(a) > 4 and a[:5] == b[:5])


def main():
    labels = Path(sys.argv[1]) / ".local/kala-topics-v3"
    temporary = CONTENT.with_suffix(".tmp")
    temporary.unlink(missing_ok=True)
    shutil.copyfile(CONTENT, temporary)
    db = sqlite3.connect(temporary)

    spelling, numbers, entries, meanings = {}, {}, defaultdict(list), {}
    for number, word, payload in db.execute("select number, id, payload from word order by number"):
        payload = json.loads(payload)
        spelling[number], numbers[word] = payload["spelling"], number
        entries[payload["spelling"].lower()].append((number, payload["meanings"]))
        for place, meaning in enumerate(payload["meanings"]):
            meanings[meaning["id"]] = number, place, meaning
    topics = [row[0] for row in db.execute("select id from topic order by rowid")]

    with (labels / "goi-y.jsonl").open(encoding="utf8") as rows:
        senses = [json.loads(row) for row in rows]
    index = labels / "meanings.faiss"
    size = len(senses) * DIMENSION * 4
    if index.stat().st_size < size or index.open("rb").read(4) != b"IxFI":
        raise SystemExit("meanings.faiss is not the flat E5 index of goi-y.jsonl.")
    vectors = np.fromfile(index, dtype="<f4", offset=index.stat().st_size - size).reshape(-1, DIMENSION)
    senses_of = defaultdict(list)  # word number -> rows of its senses, in dictionary order
    for row, sense in enumerate(senses):
        if sense["meaningId"] in meanings:
            senses_of[meanings[sense["meaningId"]][0]].append(row)
    for rows in senses_of.values():
        rows.sort(key=lambda row: meanings[senses[row]["meaningId"]][1])
    row_of = {sense["meaningId"]: row for row, sense in enumerate(senses)}

    # The opening words. The sample words (bread, bus, bank…) carry no vector of their own: the KALA senses of the
    # same word do, and the one closest to the rest of the topic stands in.
    core, unknown = [], []
    for topic, level, word, hint in read_core():
        found = pick(entries[word.lower()], hint)
        if topic not in topics or level not in LEVELS or not found:
            unknown.append(f"{topic}: {word}={hint}")
        else:
            core.append((topic, level, *found))
    if unknown:
        raise SystemExit("topic-core.txt names words the dictionary does not have: " + ", ".join(unknown))
    anchors = {}
    for topic in topics:
        own = [(number, row_of.get(meaning["id"])) for name, _, number, meaning in core if name == topic]
        known = [row for _, row in own if row is not None]
        center = vectors[known].mean(0)
        for number, row in own:
            if row is None and senses_of[number]:
                known.append(max(senses_of[number], key=lambda other: vectors[other] @ center))
        anchors[topic] = known

    closeness = np.empty((len(senses), len(topics)), "f4")
    for column, topic in enumerate(topics):
        closeness[:, column] = np.sort(vectors @ vectors[anchors[topic]].T, axis=1)[:, -3:].mean(1)
    best = closeness.argmax(1)
    ranked = np.sort(closeness, axis=1)
    margin = ranked[:, -1] - ranked[:, -2]

    rows, taken = [], set()  # (meaning, word, topic, level, review, example)
    core_words = {(topic, number) for topic, _, number, _ in core}
    for topic, level, number, meaning in core:
        if (meaning["id"], topic) not in taken:
            taken.add((meaning["id"], topic))
            rows.append((meaning["id"], number, topic, level, 0, bool(meaning["example"])))
    core_senses = {row[0] for row in rows}
    fitting = []
    for row in np.flatnonzero(margin >= MARGIN):
        sense = senses[row]
        if sense["meaningId"] not in meanings or sense["cefr"] not in LEVELS or sense["meaningId"] in core_senses:
            continue
        number, place, meaning = meanings[sense["meaningId"]]
        topic = topics[best[row]]
        if (topic, number) not in core_words and plain(spelling[number], meaning):
            score = closeness[row].max() + margin[row] - 0.012 * np.log2(number) - 0.005 * place + 0.005 * bool(meaning["example"])
            fitting.append((float(score), row, number, topic, sense["cefr"], bool(meaning["example"])))
    fitting.sort(reverse=True)
    used, kept = set(), defaultdict(int)
    suggested = {}  # word number -> (vector row or None, topic)
    for topic, _, number, _ in core:
        suggested.setdefault(number, (None, topic))
    for _, row, number, topic, level, example in fitting:
        if (topic, number) in used:  # One sense of a word is enough for a topic.
            continue
        used.add((topic, number))
        taken.add((senses[row]["meaningId"], topic))
        rows.append((senses[row]["meaningId"], number, topic, level, 0, example))
        kept[topic, level] += 1
        if kept[topic, level] <= NEAR_PER_LEVEL[level]:
            suggested.setdefault(number, (row, topic))
    for row, sense in enumerate(senses):
        if sense["meaningId"] in meanings and sense["meaningId"] not in core_senses:
            number, _, meaning = meanings[sense["meaningId"]]
            rows.extend((sense["meaningId"], number, topic, sense["cefr"], 1, bool(meaning["example"]))
                        for topic in sense["topicIds"] if (sense["meaningId"], topic) not in taken)

    # Closest words: up to two everyday senses of each word against the words above.
    anchor_rows = {}
    for topic, _, number, meaning in core:
        row = row_of.get(meaning["id"])
        if row is None:
            row = next((other for other in anchors[topic] if other in senses_of[number]), None)
        anchor_rows.setdefault(number, row)
    candidates = [(number, anchor_rows.get(number) if row is None else row, topic) for number, (row, topic) in suggested.items()]
    candidates = [candidate for candidate in candidates if candidate[1] is not None]
    candidate_vectors = vectors[[row for _, row, _ in candidates]].T
    # Some vectors are close to everything; count closeness against what is usual for the candidate. A word of the
    # same topic goes first, and so does a more common one.
    usual = np.sort(candidate_vectors.T @ candidate_vectors, axis=1)[:, -11:-1].mean(1)
    handicap = usual / 2 + 0.003 * np.log2([number for number, _, _ in candidates])
    topic_column = np.array([topics.index(topic) for _, _, topic in candidates])
    sources = []
    for number, own in senses_of.items():
        usable = [row for row in own if plain("word", meanings[senses[row]["meaningId"]][2])] or own
        chosen = [anchor_rows.get(number), *usable[:2]]  # The meaning the topics teach, then the dictionary's first two.
        sources.extend((number, row) for row in dict.fromkeys(chosen) if row is not None)
    near = defaultdict(dict)
    for start in range(0, len(sources), BLOCK):
        block = sources[start:start + BLOCK]
        block_rows = [row for _, row in block]
        scores = vectors[block_rows] @ candidate_vectors - handicap
        scores += SAME_TOPIC * (best[block_rows][:, None] == topic_column)
        top = np.argpartition(-scores, 4 * NEAR, axis=1)[:, :4 * NEAR]
        for line, (number, _) in enumerate(block):
            for column in top[line]:
                other = candidates[column][0]
                if other != number and not same_family(spelling[number].lower(), spelling[other].lower()):
                    near[number][other] = max(near[number].get(other, 0), float(scores[line, column]))

    db.executescript("""
    drop table sense;
    drop table if exists near;
    create table sense(id text, word integer, topic text, level text, review integer, example integer, primary key(id, topic));
    create table near(word integer primary key, others text not null);
    """)
    db.executemany("insert into sense values(?,?,?,?,?,?)", rows)
    db.executemany("insert into near values(?,?)", (
        (number, ",".join(str(other) for other in sorted(found, key=found.get, reverse=True)[:NEAR])) for number, found in near.items() if found))
    db.executescript("create index by_topic on sense(topic, level, review); create index by_word on sense(word); pragma user_version = 4;")
    db.commit()
    db.execute("vacuum")
    if db.execute("pragma integrity_check").fetchone()[0] != "ok":
        raise SystemExit("SQLite integrity check failed.")
    for topic in topics:
        print(topic, *(f"{level}:{db.execute('select count(*) from sense where topic=? and level=? and review=0', (topic, level)).fetchone()[0]}" for level in LEVELS))
    print("near", len(near), "words, from", len(candidates), "suggestions")
    db.close()
    with temporary.open("rb") as stream:
        digest = hashlib.file_digest(stream, "sha256").hexdigest()
    temporary.replace(CONTENT)
    CONTENT.with_suffix(".sha256").write_text(digest, encoding="ascii")


if __name__ == "__main__":
    main()
