// Optional backend boundary cases. Defaults remain valid, image-rich demo content.
import { createRequire } from "node:module";
import { resolve, dirname } from "node:path";
import { fileURLToPath } from "node:url";
import assert from "node:assert/strict";
import { backendRoot } from "../backend-root.mjs";
const root = resolve(dirname(fileURLToPath(import.meta.url)), "../..");
const require = createRequire(resolve(backendRoot(), "package.json"));
assert(
  !process.env.FIRESTORE_EMULATOR_HOST ||
    process.env.FIRESTORE_EMULATOR_HOST === "127.0.0.1:8080",
);
process.env.FIRESTORE_EMULATOR_HOST = "127.0.0.1:8080";
const { initializeApp } = require("firebase-admin/app");
const { getFirestore, Timestamp } = require("firebase-admin/firestore");
initializeApp({ projectId: "demo-fallen" });
const db = getFirestore();
const mode = process.argv[2];
assert(
  [
    "boundaries-on",
    "boundaries-off",
    "quota-exhausted",
    "quota-reset",
    "unavailable-on",
    "unavailable-off",
  ].includes(mode),
  "Unknown backend scenario",
);
if (mode.startsWith("boundaries-")) {
  for (const id of [
    "sample-boundary-empty",
    "sample-boundary-one",
    "sample-boundary-four",
  ])
    await db
      .doc(`systemDecks/${id}`)
      .update({ active: mode === "boundaries-on" });
} else if (mode.startsWith("quota-")) {
  const day = new Intl.DateTimeFormat("en-CA", {
    timeZone: "Asia/Ho_Chi_Minh",
    year: "numeric",
    month: "2-digit",
    day: "2-digit",
  }).format(new Date());
  await db
    .doc(`users/demo-learner/aiDailyUsage/${day}`)
    .set({
      dayKey: day,
      successfulSessionCount: mode === "quota-exhausted" ? 3 : 0,
    });
} else {
  const ref = db.doc(
    "users/sample-stress/personalWords/sample-unavailable-word",
  );
  await ref.set({
    wordId: "sample-unavailable-word",
    active: mode === "unavailable-on",
    membershipVersion: mode === "unavailable-on" ? 1 : 2,
    addedAt: Timestamp.now(),
    source: "DICTIONARY",
  });
}
console.log("Applied local scenario: " + mode);
await db.terminate();
