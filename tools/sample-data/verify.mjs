import { createRequire } from "node:module";
import { readFile, writeFile } from "node:fs/promises";
import { resolve, dirname } from "node:path";
import { fileURLToPath } from "node:url";
import assert from "node:assert/strict";
import { backendRoot } from "../backend-root.mjs";
const root = resolve(dirname(fileURLToPath(import.meta.url)), "../..");
const require = createRequire(resolve(backendRoot(), "package.json"));
process.env.GCLOUD_PROJECT = "demo-fallen";
process.env.FIRESTORE_EMULATOR_HOST = "127.0.0.1:8080";
const { initializeApp } = require("firebase-admin/app");
const { getFirestore } = require("firebase-admin/firestore");
initializeApp({ projectId: "demo-fallen" });
const db = getFirestore();
const fixture = JSON.parse(
  await readFile(resolve(root, ".local/sample-data/device.json"), "utf8"),
);
const results = [];
for (const profile of fixture.profiles) {
  const signIn = await fetch(
    "http://127.0.0.1:9099/identitytoolkit.googleapis.com/v1/accounts:signInWithPassword?key=fake-api-key",
    {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({
        email: profile.email,
        password: "Local-demo-2026!",
        returnSecureToken: true,
      }),
    },
  );
  const signed = await signIn.json();
  assert(signed.idToken, `Sign-in ${profile.key}`);
  const call = async (name, data = {}) => {
    const response = await fetch(
      `http://127.0.0.1:5001/demo-fallen/asia-southeast1/${name}`,
      {
        method: "POST",
        headers: {
          "Content-Type": "application/json",
          Authorization: "Bearer " + signed.idToken,
        },
        body: JSON.stringify({ data }),
      },
    );
    const json = await response.json();
    assert(
      !json.error,
      `${profile.key}/${name}: ${JSON.stringify(json.error)}`,
    );
    return json.result;
  };
  const dashboard = await call("getDashboard");
  assert.equal(dashboard.learnedCount, profile.learned);
  assert.equal(dashboard.dueCount, profile.due);
  assert.equal((await call("getSavedWordCount")).count, profile.saved);
  const memories = await db
    .collection(`users/${profile.uid}/wordProgress`)
    .where("everRemembered", "==", true)
    .get();
  assert.equal(memories.size, profile.learned);
  const days = await db.collection(`users/${profile.uid}/learningDays`).get();
  for (const row of days.docs) {
    const d = row.data();
    assert.equal(
      d.totalCount,
      d.flashcardCount + d.srsCount + d.matchCount + d.listenCount,
    );
  }
  const publicDecks = await call("getPublishedDecks");
  assert.equal(publicDecks.items.length, 10);
  const topics = await call("getTopics");
  assert.equal(topics.items.length, 6);
  assert(topics.items.every((t) => t.imageUrl));
  const history = await call("getChatHistory");
  assert.equal(history.items.length, Math.min(20, profile.history));
  if (profile.history > 20) {
    assert(history.cursor);
    assert.equal(
      (await call("getChatHistory", { cursor: history.cursor })).items.length,
      profile.history - 20,
    );
  }
  const reports = await call("getMyReports");
  assert.equal(
    reports.items.length,
    profile.key === "stress" ? 20 : profile.learned ? 5 : 0,
  );
  if (profile.key === "active") {
    const source = await call("getStudySource", {
      source: {
        sourceType: "SYSTEM_DECK",
        wordSetId: "sample-travel",
        revisionId: "sample-travel-v1",
      },
    });
    assert.equal(source.wordRefs.length, 20);
    assert.equal(source.bookmark.nextWordId, fixture.decks[0].wordIds[12]);
    for (const deck of fixture.decks.filter((d) => d.coverImageAssetId)) {
      const grant = await call("getImageAsset", {
        assetId: deck.coverImageAssetId,
        wordSetId: deck.id,
        revisionId: deck.id + "-v1",
      });
      const image = await fetch(grant.url);
      assert(image.ok, "Cover " + deck.id);
      assert((await image.arrayBuffer()).byteLength > 100);
    }
    for (const word of fixture.words.slice(0, 5)) {
      const grant = await call("getImageAsset", {
        assetId: "sample-photo-word-" + word.id,
        wordId: word.id,
        wordVersion: word.version,
        releaseId: fixture.releaseId,
      });
      assert((await fetch(grant.url)).ok, "Flashcard " + word.spelling);
    }
  }
  results.push({
    profile: profile.key,
    saved: profile.saved,
    learned: profile.learned,
    due: profile.due,
    activityDays: days.size,
    status: "PASS",
  });
  console.log(
    `PASS ${profile.key}: dashboard, vocabulary, topics, histories, activity totals`,
  );
}
assert.equal(fixture.words.length, 200);
assert(
  fixture.words.every((word) => word.phonetic?.trim()),
  "All sample words have phonetics",
);
assert(
  fixture.words.every((w) => w.meanings[0].image),
  "All flashcards have image URLs",
);
for (let offset = 0; offset < fixture.words.length; offset += 8) {
  await Promise.all(
    fixture.words.slice(offset, offset + 8).map(async (word) => {
      const url = new URL(word.meanings[0].image);
      url.hostname = "127.0.0.1";
      const response = await fetch(url, { method: "HEAD" });
      assert(
        response.ok &&
          response.headers.get("content-type")?.startsWith("image/"),
        "Image " + word.spelling,
      );
    }),
  );
}
console.log("PASS all 200 flashcard image URLs");
await writeFile(
  resolve(root, ".local/sample-data/verification.json"),
  JSON.stringify(
    {
      checkedAt: new Date().toISOString(),
      releaseId: fixture.releaseId,
      results,
    },
    null,
    2,
  ),
);
await db.terminate();
