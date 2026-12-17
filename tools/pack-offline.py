import gzip
import hashlib
import json
import sqlite3
import sys
from pathlib import Path

source, backend, storage = map(Path, sys.argv[1:])
topics = backend / ".local/kala-topics-v3"
relations = backend / "tools/personalization/data/kala-tu-dien-day-du-v2/connections.review.json"
out = Path("build/offline/assets")
out.mkdir(parents=True, exist_ok=True)
db = sqlite3.connect(":memory:", uri=True)
db.execute("attach database ? as published", (source.resolve().as_uri()+"?mode=ro",))
release, target = db.execute("select base,target from published.checkpoint").fetchone()
if not release.startswith("kala-local-") or target:
    raise ValueError("A complete published KALA dictionary is required")
db.executescript("""
create table topic(id text primary key,title text);
create table sense(id text,word text,topic text,level text,review integer,example integer,primary key(id,topic));
create table synonym(id text,other text,primary key(id,other)) without rowid;
""")
db.executemany("insert into topic values(?,?)", [r[:2] for r in json.loads((topics/"kala-topics.json").read_bytes())])
meanings = {}
for word, payload in db.execute("select id,payload from published.word where slot=0"):
    for item in json.loads(payload)["meanings"]:
        meanings[item["id"]] = word, bool(item["example"])
with (topics/"goi-y.jsonl").open(encoding="utf8") as rows:
    for row in rows:
        label = json.loads(row)
        mid = label["meaningId"]
        if mid not in meanings:
            continue
        word, example = meanings[mid]
        for topic in label["topicIds"]:
            db.execute("insert or ignore into sense values(?,?,?,?,?,?)", (mid,word,topic,label["cefr"],label["topicNeedsReview"],example))
for link in json.loads(relations.read_bytes())["connections"]:
    a,b = link["sourceMeaningId"],link["targetMeaningId"]
    if a in meanings and b in meanings:
        db.executemany("insert or ignore into synonym values(?,?)", [(a,b),(b,a)])
def published_version():
    versions = {k:json.loads(v)["version"] for k,v in db.execute("select id,payload from published.word where slot=0")}
    for file in sorted(storage.glob("*"),key=lambda path:path.stat().st_size, reverse=True):
        if file.stat().st_size < 1000000:
            continue
        with file.open("rb") as stream:
            if stream.read(1) != b"{":
                continue
        index = json.loads(file.read_bytes())
        if not index.get("releaseId","").startswith("kala-local-"):
            continue
        if {row["wordId"]:row["wordVersion"] for row in index["entries"]} == versions:
            return index["releaseId"]
    raise ValueError("Release does not match SQLite versions")

release = published_version()
print(release)
db.executescript("""
create index by_topic on sense(topic,level,review);
create index by_word on sense(word);
create table checkpoint as select * from published.checkpoint;
create table word(id text primary key,payload text) without rowid;
insert into word select id,payload from published.word where slot=0;
create table lookup(lookup text collate nocase,word_id text,primary key(lookup,word_id)) without rowid;
insert or ignore into lookup select lookup,word_id from published.lookup where slot=0 and kind=0;
""")
db.execute("update checkpoint set base=?", (release,))
db.commit()
for table in ("word","sense","topic","synonym"):
    print(table,db.execute("select count(*) from "+table).fetchone()[0])
data = db.serialize()
with gzip.open(out/"kala.db.gz","wb",compresslevel=4) as stream:
    stream.write(data)
(out/"kala.sha256").write_text(hashlib.sha256(data).hexdigest(),encoding="ascii")
