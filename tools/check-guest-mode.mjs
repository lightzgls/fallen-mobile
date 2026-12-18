// Runs only against local emulators; creates and removes its own isolated learner.
import { createRequire } from "node:module";
import { randomUUID } from "node:crypto";
import assert from "node:assert/strict";
import { join } from "node:path";
import { backendRoot } from "./backend-root.mjs";
const require = createRequire(join(backendRoot(), "package.json"));
process.env.GCLOUD_PROJECT = "demo-fallen";
process.env.FIRESTORE_EMULATOR_HOST = "127.0.0.1:8080";
process.env.FIREBASE_AUTH_EMULATOR_HOST = "127.0.0.1:9099";
const { initializeApp } = require("firebase-admin/app");
const { getFirestore } = require("firebase-admin/firestore");
const { getAuth } = require("firebase-admin/auth");
initializeApp({ projectId: "demo-fallen" });
const db = getFirestore(),
  auth = getAuth();
const uid = `guest-check-${randomUUID()}`,
  email = `${uid}@fallen.local`;
async function call(name, data = {}, token) {
  const response = await fetch(
    `http://127.0.0.1:5001/demo-fallen/asia-southeast1/${name}`,
    {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        ...(token ? { Authorization: `Bearer ${token}` } : {}),
      },
      body: JSON.stringify({ data }),
    },
  );
  return response.json();
}
const success = (response) => {
  assert(!response.error, JSON.stringify(response.error));
  return response.result;
};
const denied = (response) =>
  assert(response.error, "Expected access to be denied");
try {
  const deck = success(await call("getPublishedDecks")).items.find(
    (row) => row.wordCount >= 5,
  );
  assert(deck);
  const source = {
    sourceType: "SYSTEM_DECK",
    wordSetId: deck.id,
    revisionId: deck.publishedRevisionId,
  };
  const content = success(await call("getPublicDeckSource", { source }));
  assert(content.words.length >= 5);
  denied(
    await call("getPublicDeckSource", {
      source: { sourceType: "PERSONAL_VOCABULARY" },
    }),
  );
  denied(await call("getStudySource", { source }));
  denied(await call("getTopics"));
  denied(
    await call("importGuestProgress", {
      commandId: randomUUID(),
      remembered: [],
      positions: [],
    }),
  );
  const image = success(
    await call("getPublicImageAsset", {
      assetId: deck.coverImageAssetId,
      wordSetId: deck.id,
      revisionId: deck.publishedRevisionId,
    }),
  );
  assert(image.url);
  assert.equal((await fetch(image.url)).status, 200);
  denied(
    await call("getPublicImageAsset", { assetId: deck.coverImageAssetId }),
  );

  await auth.createUser({ uid, email, password: "Guest-test-2026!" });
  await db.doc(`accountStates/${uid}`).set({ uid, status: "ACTIVE" });
  const signed = await (
    await fetch(
      "http://127.0.0.1:9099/identitytoolkit.googleapis.com/v1/accounts:signInWithPassword?key=fake-api-key",
      {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({
          email,
          password: "Guest-test-2026!",
          returnSecureToken: true,
        }),
      },
    )
  ).json();
  assert(signed.idToken);
  const day = new Intl.DateTimeFormat("en-CA", {
    timeZone: "Asia/Ho_Chi_Minh",
    year: "numeric",
    month: "2-digit",
    day: "2-digit",
  }).format(new Date());
  const positions = (nextWordId) => [
    {
      wordSetId: deck.id,
      revisionId: deck.publishedRevisionId,
      nextWordId,
      completed: nextWordId === null,
    },
  ];
  const payload = {
    commandId: randomUUID(),
    remembered: [{ wordId: content.words[0].wordId, day }],
    positions: positions(content.words[2].wordId),
  };
  assert.equal(
    success(await call("importGuestProgress", payload, signed.idToken))
      .importedWords,
    1,
  );
  assert.equal(
    success(await call("importGuestProgress", payload, signed.idToken))
      .importedWords,
    1,
  );
  assert.equal(
    success(
      await call(
        "importGuestProgress",
        {
          ...payload,
          commandId: randomUUID(),
          positions: positions(content.words[1].wordId),
        },
        signed.idToken,
      ),
    ).importedWords,
    0,
  );
  const root = db.doc(`users/${uid}`),
    bookmark = root.collection("flashcardPositions").doc(`deck_${deck.id}`);
  assert.equal(
    (await root.collection("dashboard").doc("summary").get()).data()
      .learnedCount,
    1,
  );
  assert.equal(
    (await bookmark.get()).data().nextWordId,
    content.words[2].wordId,
  );
  success(
    await call(
      "importGuestProgress",
      { ...payload, commandId: randomUUID(), positions: positions(null) },
      signed.idToken,
    ),
  );
  success(
    await call(
      "importGuestProgress",
      { ...payload, commandId: randomUUID() },
      signed.idToken,
    ),
  );
  assert.equal((await bookmark.get()).data().completed, true);
  denied(
    await call(
      "importGuestProgress",
      { ...payload, commandId: randomUUID(), uid: "another-user" },
      signed.idToken,
    ),
  );
  const chart = success(
    await call("getChart", { from: day, to: day }, signed.idToken),
  );
  assert.equal(chart.items[0].learnedCount, 1);
  console.log(
    "PASS: public content/photos, private and AI gates, account import, retry safety, forward-only bookmarks, growth chart.",
  );
} finally {
  await db.recursiveDelete(db.doc(`users/${uid}`));
  await db.doc(`accountStates/${uid}`).delete();
  await auth.deleteUser(uid).catch(() => {});
}
