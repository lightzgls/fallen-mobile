"""Typed dictionary sections: definitions, glosses, forms, usage notes and references."""

import hashlib
import re


POS = re.compile(r"\b(phrasal verb|adjective|adverb|pronoun|preposition|conjunction|interjection|determiner|noun|verb)\b", re.I)
FORM_TITLES = {"tense", "plural", "compare"}


def unique_add(items, value):
    if value and value not in items:
        items.append(value)


def meaning(text, pos, spelling):
    definition, colon, examples = text.partition(": ")
    pairs = [{"text": item.strip(), "translation": ""} for item in examples.split("; ") if item.strip()] if colon else []
    return {"id": "kala_en_" + hashlib.sha256((spelling + "\0" + pos + "\0" + text).encode()).hexdigest()[:24],
            "partOfSpeech": pos, "text": definition if colon else text, "examples": pairs,
            "example": pairs[0]["text"] if pairs else "", "translation": ""}


def english_definitions(html, spelling, plain, groups):
    senses, notes, phrases, forms = [], [], [], []
    heading = r"<div\b[^>]*class\s*=\s*['\"]w['\"][^>]*>([\s\S]*?)</div>"
    current_pos = "other"
    for label, text in groups(html, heading):
        found = POS.search(label)
        if found:
            current_pos = found[1].lower()
        # English source markers identify phrase blocks separately from ordinary definitions.
        phrase_mode = current_pos == "phrasal verb"
        phrase_name, phrase_lines = "", []

        def flush_phrase():
            nonlocal phrase_lines
            if phrase_lines:
                unique_add(phrases, {"label": phrase_name or "Thành ngữ", "text": "\n".join(phrase_lines)})
            phrase_lines = []

        lines = list(text.splitlines())
        for line in lines:
            line = line.strip()
            if not line or line.lower() == spelling.lower():
                continue
            if re.match(r"^(?:Usage Note|Usage|Note)\s*:", line, re.I):
                unique_add(notes, re.sub(r"^(?:Usage Note|Usage|Note)\s*:\s*", "", line, flags=re.I))
                continue
            if re.match(r"^(?:Often used|Also used|Abbr\.|Informal\.$|Slang\.$)", line, re.I):
                unique_add(notes, line)
                continue
            if re.fullmatch(r"(?:idiom|phrasal verb)s?\.?", line, re.I):
                phrase_mode = True
                continue
            pos_line = POS.fullmatch(line.rstrip("."))
            if pos_line:
                current_pos = pos_line[1].lower()
                continue
            if re.fullmatch(r"(?:noun|verb),\s*(?:attributive|transitive|intransitive)\.?", line, re.I):
                current_pos = line.split(",")[0].lower()
                continue
            if phrase_mode:
                if len(line.split()) <= 7 and not re.search(r"[.:;!?]", line) and spelling.lower() in line.lower().split():
                    flush_phrase()
                    phrase_name = line
                else:
                    phrase_lines.append(re.sub(r"^\d+\.\s+", "", line))
                continue
            # Inflection lists are metadata, not definitions.
            tokens = [item.strip() for item in line.split(",")]
            if len(tokens) > 1 and len(line) < 90 and all(len(item.split()) <= 2 and not re.search(r"[.:;!?]", item) for item in tokens):
                for token in tokens:
                    unique_add(forms, {"label": "Biến thể", "spelling": token, "phonetic": ""})
                continue
            line = re.sub(r"^\d+\.\s+", "", line)
            clauses = re.split(r"(?:^|(?<=\s))[a-z]\.\s+", line)
            for clause in clauses:
                if clause.strip():
                    unique_add(senses, meaning(clause.strip(), current_pos, spelling))
        flush_phrase()
    return senses, notes, phrases, forms


def word_forms(html, plain, groups):
    result = []
    for label, body in groups(html, r"<h4\b[^>]*>([\s\S]*?)</h4>"):
        if label.lower() not in FORM_TITLES:
            continue
        # Recover the HTML for this exact heading, up to the next h4.
        headings = list(re.finditer(r"<h4\b[^>]*>([\s\S]*?)</h4>", html, re.I))
        for index, heading in enumerate(headings):
            if plain(heading[1]) != label:
                continue
            end = headings[index + 1].start() if index + 1 < len(headings) else len(html)
            section = html[heading.end():end]
            for paragraph in re.findall(r"<p\b[^>]*>([\s\S]*?)</p>", section, re.I):
                descriptor = re.search(r"<i\b[^>]*>([\s\S]*?)</i>", paragraph, re.I)
                caption = plain(descriptor[1]) if descriptor else {"plural": "Số nhiều", "compare": "So sánh", "tense": "Dạng động từ"}[label.lower()]
                for anchor in re.finditer(r"<a\b[^>]*>([\s\S]*?)</a>([^<]*)", paragraph, re.I):
                    spelling = plain(anchor[1])
                    if not spelling:
                        continue
                    phonetic = anchor[2].strip()
                    unique_add(result, {"label": caption, "spelling": spelling, "phonetic": phonetic})
    return result


def structure_word(word, source_rows, plain, groups):
    english, notes, forms, references = [], [], [], []
    related = word.setdefault("related", {})
    # A bilingual gloss belongs to its original sense.
    for section in word.get("supplements", []):
        if " · " in section["title"]:
            text = section["title"].split(" · ", 1)[1]
            for sense in word["meanings"]:
                if sense["text"] == text:
                    unique_add(sense.setdefault("englishGlosses", []), section["text"])
    for row in source_rows:
        for attrs, body in re.findall(r"<section\b([^>]*)>([\s\S]*?)</section>", row.get("entry_html") or "", re.I):
            index = re.search(r"data-section-index\s*=\s*['\"](\d+)", attrs, re.I)
            if not index:
                continue
            if index[1] == "1":
                definitions, usage, phrases, variants = english_definitions(body, word["spelling"], plain, groups)
                for item in definitions:
                    unique_add(english, item)
                for item in usage:
                    unique_add(notes, item)
                for item in variants:
                    unique_add(forms, item)
                for item in phrases:
                    unique_add(related.setdefault("COLLOCATION", []), item)
            elif index[1] == "4":
                for form in word_forms(body, plain, groups):
                    unique_add(forms, form)
        if not word["meanings"] and not english:
            raw_mean = (row.get("mean") or "").strip()
            if raw_mean.startswith("@"):
                unique_add(references, raw_mean[1:].strip())
            else:
                # Source-only headword/IPA headers are not definitions.
                for line in (row.get("entry_text") or "").replace("\\n", "\n").splitlines():
                    line = line.strip()
                    if not line or line.lower() == word["spelling"].lower() or re.fullmatch(r"[\[/].*[\]/]", line):
                        continue
                    unique_add(word["meanings"], meaning(line, "other", word["spelling"]))
    specific = {form["spelling"] for form in forms if form["label"] != "Biến thể"}
    word.update(englishMeanings=english, usageNotes=notes,
                forms=[form for form in forms if form["label"] != "Biến thể" or form["spelling"] not in specific],
                references=references, supplements=[])
    return word
