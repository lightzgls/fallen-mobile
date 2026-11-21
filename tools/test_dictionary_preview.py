import importlib.util
from pathlib import Path
import sqlite3
import unittest

spec = importlib.util.spec_from_file_location("preview", Path(__file__).with_name("prepare-dictionary-preview.py"))
preview = importlib.util.module_from_spec(spec)
spec.loader.exec_module(preview)


class PreviewRelationsTest(unittest.TestCase):
    def test_source_sections_keep_all_four_types_separate(self):
        html = '''<section data-section-index="3"><div class="w">complete (adj)</div>
            finished, done<br><i>&bull; Từ trái nghĩa</i>: unfinished<br>whole
            </section><section data-section-index="4"><h4>Family word</h4>
            <a>completion</a><h4>Tense</h4>completed<h4>Collocations</h4>complete a task</section>'''
        result = preview.related_groups(html)
        self.assertEqual("finished, done\nwhole", result["SYNONYM"][0]["text"])
        self.assertEqual("unfinished", result["ANTONYM"][0]["text"])
        self.assertEqual("completion", result["WORD_FAMILY"][0]["text"])
        self.assertEqual("complete a task", result["COLLOCATION"][0]["text"])

    def test_inflections_and_empty_family_headers_do_not_become_relations(self):
        result = preview.related_groups('''<section data-section-index="4">
            <h4>Family word</h4><div class="collocate"><h4>Plural</h4>apples</div>
            <h4>Tense</h4>completed</section>''')
        self.assertEqual({}, result)

    def test_alias_provenance_and_explicit_idioms_are_preserved(self):
        database = sqlite3.connect(":memory:")
        self.addCleanup(database.close)
        database.execute("CREATE TABLE av(word TEXT, entry_html TEXT)")
        database.execute("INSERT INTO av VALUES (?, ?)", ("book", '''<section data-section-index="3">
            <div class="w">book (v)</div>reserve</section>'''))
        word = {"spelling": "Book", "dictionaryRefs": [{"sourceEntryId": "av:book"}],
                "meanings": [{"partOfSpeech": "idiom", "text": "by the book: đúng luật"}]}
        preview.enrich({"words": [word]}, database)
        self.assertEqual("reserve", word["related"]["SYNONYM"][0]["text"])
        self.assertEqual("by the book: đúng luật", word["related"]["COLLOCATION"][0]["text"])
        self.assertNotIn("ANTONYM", word["related"])


if __name__ == "__main__":
    unittest.main()
