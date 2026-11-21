import importlib.util
from pathlib import Path
import unittest


def load(name, filename):
    spec = importlib.util.spec_from_file_location(name, Path(__file__).with_name(filename))
    result = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(result)
    return result


structure = load("structure_test", "kala_entry_structure.py")
helpers = load("relation_helpers_test", "prepare-dictionary-preview.py")


class TypedEntryTest(unittest.TestCase):
    def test_numbered_english_definitions_keep_pos_examples_and_usage_separate(self):
        html = '''<div class="w">complete adjective</div>
            1. Having all necessary parts: a complete set.<br>
            2. a. Finished. b. Whole.<br>Usage Note: Can be qualified as more or less.'''
        senses, notes, phrases, forms = structure.english_definitions(html, "complete", helpers.plain, helpers.groups)
        self.assertEqual(["Having all necessary parts", "Finished.", "Whole."], [sense["text"] for sense in senses])
        self.assertTrue(all(sense["partOfSpeech"] == "adjective" for sense in senses))
        self.assertEqual("a complete set.", senses[0]["examples"][0]["text"])
        self.assertEqual(["Can be qualified as more or less."], notes)
        self.assertEqual([], phrases)

    def test_conjugations_plurals_and_comparisons_are_individual_rows(self):
        html = '''<h4>Tense</h4><p><i>quá khứ</i><br><a>completed</a> [ipa]<a><img_s></a></p>
            <h4>Plural</h4><p><i>số nhiều</i><br><a>computers</a></p>
            <h4>Compare</h4><p><i>so sánh</i><br><a>more complete</a></p>'''
        forms = structure.word_forms(html, helpers.plain, helpers.groups)
        self.assertEqual(["completed", "computers", "more complete"], [form["spelling"] for form in forms])
        self.assertEqual("quá khứ", forms[0]["label"])
        self.assertEqual("[ipa]", forms[0]["phonetic"])

    def test_bilingual_gloss_stays_with_its_meaning_and_reference_is_not_a_definition(self):
        word = {"spelling": "word", "meanings": [{"text": "nghĩa", "partOfSpeech": "noun"}],
                "supplements": [{"title": "Định nghĩa tiếng Anh · nghĩa", "text": "English gloss"}]}
        structure.structure_word(word, [], helpers.plain, helpers.groups)
        self.assertEqual(["English gloss"], word["meanings"][0]["englishGlosses"])
        self.assertEqual([], word["supplements"])
        empty = {"spelling": "alias", "meanings": [], "supplements": []}
        structure.structure_word(empty, [{"mean": "@target", "entry_text": "@target"}], helpers.plain, helpers.groups)
        self.assertEqual(["target"], empty["references"])
        self.assertEqual([], empty["meanings"])


if __name__ == "__main__":
    unittest.main()
