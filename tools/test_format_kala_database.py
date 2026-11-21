import importlib.util
from contextlib import closing
import json
from pathlib import Path
import sqlite3
import tempfile
import unittest

spec = importlib.util.spec_from_file_location("full_formatter", Path(__file__).with_name("format-kala-database.py"))
formatter = importlib.util.module_from_spec(spec)
spec.loader.exec_module(formatter)
PARSER = Path(__file__).resolve().parents[2] / "fallEN/tools/dictionary/kala/lexical.py"


class FullDatabaseTest(unittest.TestCase):
    def test_all_rows_survive_aliases_missing_redirects_and_both_directions(self):
        with tempfile.TemporaryDirectory() as directory:
            source = Path(directory) / "source.sqlite"
            output = Path(directory) / "formatted.sqlite"
            with closing(sqlite3.connect(source)) as database, database:
                database.executescript("CREATE TABLE av(word TEXT PRIMARY KEY,pro TEXT,mean TEXT,entry_html TEXT,entry_text TEXT);"
                                       "CREATE TABLE va(word TEXT PRIMARY KEY,word_ko_dau TEXT,mean TEXT,entry_html TEXT,entry_text TEXT);")
                html = '<section data-section-index="0"><div class="m">hoàn thành</div><div class="e">complete a task</div><div class="em">hoàn thành nhiệm vụ</div><div class="e">complete a course</div><div class="em">hoàn thành khóa học</div></section>'
                database.executemany("INSERT INTO av VALUES (?,?,?,?,?)", [
                    ("complete", "adj", "hoàn thành", html, "all text"),
                    ("completed", "", "@complete", "", ""),
                    ("dangling", "", "@absent", "", "@absent"),
                    ("cycle-a", "", "@cycle-b", "", ""), ("cycle-b", "", "@cycle-a", "", ""),
                ])
                database.execute("INSERT INTO va VALUES (?,?,?,?,?)", ("chạy", "chay", "to run", '<div class="m">to run</div>', "to run"))
            report = formatter.format_database(source, output, PARSER)
            self.assertEqual(6, report["sourceRowsPreserved"])
            with closing(sqlite3.connect(output)) as database:
                self.assertEqual(6, database.execute("SELECT count(*) FROM source_entry").fetchone()[0])
                payload = json.loads(database.execute("SELECT payload FROM entry WHERE headword='complete'").fetchone()[0])
                self.assertEqual(2, len(payload["meanings"][0]["examples"]))
                self.assertEqual(1, database.execute("SELECT count(DISTINCT entry_id) FROM lookup WHERE lookup IN ('complete','completed')").fetchone()[0])
                self.assertEqual(1, database.execute("SELECT count(*) FROM lookup WHERE direction='va' AND lookup='chay'").fetchone()[0])
                self.assertEqual("ok", database.execute("PRAGMA quick_check").fetchone()[0])


if __name__ == "__main__":
    unittest.main()
