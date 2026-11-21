"""Preserve KALA's related-word sections alongside a converted local preview manifest."""

import argparse
from html.parser import HTMLParser
import json
from pathlib import Path
import re
import sqlite3


class PlainText(HTMLParser):
    def __init__(self, html):
        super().__init__(convert_charrefs=True)
        self.parts = []
        self.hidden = 0
        self.feed(html.replace("\\n", "\n"))

    def handle_starttag(self, tag, attrs):
        if tag in {"script", "style"}:
            self.hidden += 1
        if not self.hidden and tag in {"br", "p", "div", "hr"}:
            self.parts.append("\n")

    def handle_endtag(self, tag):
        if tag in {"script", "style"}:
            self.hidden = max(0, self.hidden - 1)
        if not self.hidden and tag in {"p", "div", "h4"}:
            self.parts.append("\n")

    def handle_data(self, data):
        if not self.hidden:
            self.parts.append(data)

    def text(self):
        return "\n".join(line for raw in "".join(self.parts).splitlines()
                         if (line := re.sub(r"[\t \xa0]+", " ", raw).strip()))


def plain(html):
    return PlainText(html).text()


def groups(html, heading):
    matches = list(re.finditer(heading, html, re.I))
    prefix = plain(html[:matches[0].start()] if matches else html)
    if prefix:
        yield "", prefix
    for index, match in enumerate(matches):
        end = matches[index + 1].start() if index + 1 < len(matches) else len(html)
        text = plain(html[match.end():end])
        if text:
            yield plain(match.group(1)), text


def related_groups(html):
    related = {}

    def add(kind, label, text):
        group = {"label": label, "text": text}
        if text and group not in related.setdefault(kind, []):
            related[kind].append(group)

    antonym = re.compile(r"^\s*[•·]?\s*(?:từ trái nghĩa|antonyms?)\s*:\s*", re.I)
    sections = re.findall(r"<section\b([^>]*)>([\s\S]*?)</section>", html, re.I)
    for attrs, body in sections:
        index = re.search(r"\bdata-section-index\s*=\s*['\"](\d+)['\"]", attrs, re.I)
        if not index:
            continue
        if index[1] == "3":
            for label, text in groups(body, r"<div\b[^>]*class\s*=\s*['\"]w['\"][^>]*>([\s\S]*?)</div>"):
                synonyms, antonyms = [], []
                for line in text.splitlines():
                    if antonym.match(line):
                        antonyms.append(antonym.sub("", line))
                    else:
                        synonyms.append(line)
                add("SYNONYM", label, "\n".join(synonyms))
                add("ANTONYM", label, "\n".join(antonyms))
        elif index[1] == "4":
            for label, text in groups(body, r"<h4\b[^>]*>([\s\S]*?)</h4>"):
                if label.lower() in {"family word", "changing", "derivation"}:
                    add("WORD_FAMILY", "", text)
                elif label.lower() in {"collocation", "collocations"}:
                    add("COLLOCATION", "", text)
    return {kind: items for kind, items in related.items() if items}


def enrich(manifest, database):
    counts = dict.fromkeys(["SYNONYM", "ANTONYM", "COLLOCATION", "WORD_FAMILY"], 0)
    for word in manifest["words"]:
        related = {}
        keys = [ref["sourceEntryId"][3:] for ref in word.get("dictionaryRefs", [])
                if ref.get("sourceEntryId", "").startswith("av:")]
        for key in dict.fromkeys(keys or [word["spelling"]]):
            for (html,) in database.execute("SELECT entry_html FROM av WHERE word = ?", (key,)):
                for kind, items in related_groups(html or "").items():
                    for item in items:
                        if item not in related.setdefault(kind, []):
                            related[kind].append(item)
        # These are explicitly labeled phrases in the source, not inferred collocations.
        phrases = list(dict.fromkeys(meaning["text"] for meaning in word["meanings"]
                       if meaning["partOfSpeech"] in {"idiom", "phrase", "phrasal verb", "verb phrase", "noun phrase"}))
        if phrases:
            related.setdefault("COLLOCATION", []).append({"label": "Thành ngữ và cụm từ", "text": "\n".join(phrases)})
        word["related"] = related
        for kind, items in related.items():
            counts[kind] += len(items)
    return counts


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--manifest", required=True, type=Path)
    parser.add_argument("--input", required=True, type=Path, help="Decoded KALA SQLite database")
    parser.add_argument("--output", required=True, type=Path)
    args = parser.parse_args()
    if args.output.resolve() == args.manifest.resolve() or args.output.resolve() == args.input.resolve():
        parser.error("Output must be separate from the source manifest and database")
    manifest = json.loads(args.manifest.read_text(encoding="utf-8-sig"))
    with sqlite3.connect(args.input.resolve().as_uri() + "?mode=ro", uri=True) as database:
        counts = enrich(manifest, database)
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(manifest, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(json.dumps({"output": str(args.output), "words": len(manifest["words"]), "relatedGroups": counts}))


if __name__ == "__main__":
    main()
