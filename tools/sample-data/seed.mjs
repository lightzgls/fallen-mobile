// Run with the sibling backend's tsx runtime. Firebase writes are emulator-only.
import { createRequire } from "node:module";
import { readFile, writeFile } from "node:fs/promises";
import { resolve, dirname } from "node:path";
import { fileURLToPath, pathToFileURL } from "node:url";
import assert from "node:assert/strict";
import { createHash } from "node:crypto";
import { backendRoot } from "../backend-root.mjs";

const root = resolve(dirname(fileURLToPath(import.meta.url)), "../..");
const backend = backendRoot();
const require = createRequire(resolve(backend, "package.json"));
const { initializeApp } = require("firebase-admin/app");
const { getAuth } = require("firebase-admin/auth");
const { getFirestore, Timestamp } = require("firebase-admin/firestore");
const { getStorage } = require("firebase-admin/storage");
const sharp = require("sharp");
for (const [key, value] of Object.entries({
  GCLOUD_PROJECT: "demo-fallen",
  FIREBASE_AUTH_EMULATOR_HOST: "127.0.0.1:9099",
  FIRESTORE_EMULATOR_HOST: "127.0.0.1:8080",
  STORAGE_EMULATOR_HOST: "http://127.0.0.1:9199",
  FIREBASE_STORAGE_EMULATOR_HOST: "127.0.0.1:9199",
})) {
  if (process.env[key] && process.env[key] !== value)
    throw new Error(`Refusing non-local ${key}`);
  process.env[key] = value;
}
initializeApp({
  projectId: "demo-fallen",
  storageBucket: "demo-fallen.firebasestorage.app",
});
const { publishDictionaryManifest } = await import(
  pathToFileURL(resolve(backend, "tools/dictionary/publish.ts")).href
);
const { hash } = await import(
  pathToFileURL(resolve(backend, "functions/src/shared/values.ts")).href
);
// The Google Storage client expects a scheme, unlike Firebase's host variable.
process.env.STORAGE_EMULATOR_HOST = "http://127.0.0.1:9199";
const db = getFirestore(),
  auth = getAuth(),
  bucket = getStorage().bucket();
const dir = resolve(root, ".local/sample-data");
const manifest = JSON.parse(
  await readFile(resolve(dir, "manifest.json"), "utf8"),
);
manifest.releaseId = "fallen-sample-v4";
const decks = JSON.parse(await readFile(resolve(dir, "decks.json"), "utf8"));
const now = new Date(),
  today = new Intl.DateTimeFormat("en-CA", {
    timeZone: "Asia/Ho_Chi_Minh",
    year: "numeric",
    month: "2-digit",
    day: "2-digit",
  }).format(now);
const day = (offset) =>
  new Date(Date.parse(today + "T12:00:00+07:00") + offset * 86400000)
    .toISOString()
    .slice(0, 10);
const stamp = (offset = 0, sequence = 0) =>
  Timestamp.fromMillis(
    Date.parse(day(offset) + "T10:00:00+07:00") + sequence * 1000,
  );
const password = "Local-demo-2026!";
export const profiles = [
  {
    key: "active",
    uid: "demo-learner",
    email: "learner@fallen.local",
    name: "Minh Anh",
    saved: 80,
    learned: 120,
    due: 24,
    history: 8,
  },
  {
    key: "new",
    uid: "sample-new",
    email: "new@fallen.local",
    name: "Người học mới",
    saved: 0,
    learned: 0,
    due: 0,
    history: 0,
  },
  {
    key: "done",
    uid: "sample-done",
    email: "done@fallen.local",
    name: "Khánh Linh",
    saved: 24,
    learned: 40,
    due: 0,
    history: 4,
  },
  {
    key: "returning",
    uid: "sample-returning",
    email: "returning@fallen.local",
    name: "Tuấn · quay lại học",
    saved: 50,
    learned: 80,
    due: 40,
    history: 4,
  },
  {
    key: "stress",
    uid: "sample-stress",
    email: "stress@fallen.local",
    name: "Nguyễn Hoàng Minh Anh · Học tiếng Anh mỗi ngày",
    saved: 200,
    learned: 180,
    due: 80,
    history: 25,
  },
  {
    key: "disposable",
    uid: "sample-disposable",
    email: "disposable@fallen.local",
    name: "Tài khoản thử xóa",
    saved: 5,
    learned: 5,
    due: 0,
    history: 1,
  },
];
const selected = process.argv
  .find((x) => x.startsWith("--profile="))
  ?.split("=")[1];
assert(
  !selected || profiles.some((p) => p.key === selected),
  "Unknown profile",
);
const reset = process.argv.includes("--reset");
const words = manifest.words;
// Preserve the backend's global canonical identities for already registered words.
const idMap = new Map();
for (const word of words) {
  const original = word.wordId;
  const normalized = word.spelling
    .normalize("NFKC")
    .trim()
    .toLowerCase()
    .replace(/\s+/g, " ");
  const key = createHash("sha256").update(normalized).digest("hex");
  const existing = (await db.doc(`wordKeys/${key}`).get()).data();
  if (existing) word.wordId = existing.wordId;
  idMap.set(original, word.wordId);
  const versions = await db.collection(`words/${word.wordId}/versions`).get();
  const latest = versions.docs.sort((a, b) => Number(b.id) - Number(a.id))[0];
  word.meanings.forEach(
    (meaning, i) => (meaning.id = word.wordId + `-m${i + 1}`),
  );
  word.meanings[0].imageAssetId = "sample-photo-word-" + word.wordId;
  word.meanings[0].imageAlt = "Thẻ minh họa từ " + word.spelling;
  word.version = latest ? Number(latest.id) : 1;
  const { active, listenAllowed, ...lexical } = word;
  if (
    latest &&
    hash(latest.data()) !== hash({ ...lexical, searchKey: normalized })
  )
    word.version++;
}
for (const deck of decks)
  deck.wordIds = deck.wordIds.map((id) => idMap.get(id));
for (const c of manifest.connections)
  for (const side of ["source", "target"]) {
    c[side + "WordId"] = idMap.get(c[side + "WordId"]);
    const word = words.find((w) => w.wordId === c[side + "WordId"]);
    c[side + "WordVersion"] = word.version;
    c[side + "MeaningId"] = word.meanings[0].id;
  }
const versionOf = (id) => words.find((w) => w.wordId === id).version;
const meaningOf = (id) => words.find((w) => w.wordId === id).meanings[0].id;
const topics = [
  [
    "station",
    "Ở nhà ga",
    "Buy a train ticket",
    "Traveler",
    "Station staff",
    "Ask for a ticket and the platform.",
    "Hello! Where would you like to travel?",
  ],
  [
    "cafe",
    "Một buổi ở quán cà phê",
    "Order a drink at a cafe",
    "Customer",
    "Barista",
    "Order a drink and ask about the menu.",
    "Hi! What would you like to drink?",
  ],
  [
    "work",
    "Ngày đầu đi làm",
    "Meet a new colleague",
    "New employee",
    "Colleague",
    "Introduce yourself and discuss a project.",
    "Welcome to the team! What are you working on?",
  ],
  [
    "weekend",
    "Kế hoạch cuối tuần",
    "Plan a weekend with a friend",
    "Friend",
    "Friend",
    "Suggest a plan and agree on a time.",
    "What would you like to do this weekend?",
  ],
  [
    "library",
    "Ở thư viện",
    "Find a book at the library",
    "Reader",
    "Librarian",
    "Ask for a recommendation and borrow a book.",
    "Hello! Can I help you find a book?",
  ],
  [
    "feelings",
    "Hôm nay bạn thế nào?",
    "Talk about your day",
    "Learner",
    "Supportive friend",
    "Describe how you feel and explain why.",
    "How has your day been so far?",
  ],
].map(([id, name, context, learnerRole, aiRole, goal, openingLine], index) => ({
  id: "sample-" + id,
  name,
  context,
  learnerRole,
  aiRole,
  goal,
  openingLine,
  imageUrl: `http://127.0.0.1:9199/v0/b/${bucket.name}/o/${encodeURIComponent("sample-data/covers/" + ["sample-travel", "sample-food", "sample-work", "sample-nature", "sample-study", "sample-feelings"][index] + "-photo-cover.jpg")}?alt=media&token=${["sample-travel", "sample-food", "sample-work", "sample-nature", "sample-study", "sample-feelings"][index]}-photo-cover`,
  guide:
    "Use clear, friendly English and invite the learner to use the reference words.",
  active: true,
  version: 1,
}));

const queue = [];
const put = (path, data) => queue.push([path, data]);
async function flush() {
  while (queue.length) {
    const batch = db.batch();
    for (const [path, data] of queue.splice(0, 350))
      batch.set(db.doc(path), data);
    await batch.commit();
  }
}
async function media() {
  const photoKeys = {
    travel: "travel",
    everyday: "breakfast",
    work: "work",
    study: "study",
    feelings: "feelings",
    technology: "technology",
    food: "breakfast",
    nature: "nature",
    conversation: "conversation",
    "small-steps": "feelings",
  };
  const photo = (key) => readFile(resolve(dir, "photos", key + ".jpg"));
  for (const deck of decks) {
    const id = deck.id + "-photo-cover",
      storagePath = `sample-data/covers/${id}.jpg`;
    const bytes = await sharp(
      await photo(photoKeys[deck.id.replace("sample-", "")]),
    )
      .resize(600, 450, { fit: "cover" })
      .jpeg({ quality: 82 })
      .toBuffer();
    await bucket.file(storagePath).save(bytes, {
      metadata: {
        contentType: "image/jpeg",
        metadata: { firebaseStorageDownloadTokens: id },
      },
    });
    put(`imageAssets/${id}`, {
      id,
      assetId: id,
      storagePath,
      contentType: "image/jpeg",
      byteSize: bytes.length,
      width: 600,
      height: 450,
      state: "VALIDATED",
      kind: "IMAGE",
      checksum: createHash("sha256").update(bytes).digest("hex"),
      createdBy: "demo-admin",
      dictionaryRefs: words[0].dictionaryRefs,
    });
    deck.coverImageAssetId = id;
  }
  for (const word of words) {
    const deck = decks.find((d) => d.wordIds.includes(word.wordId)) ?? decks[3];
    const key =
      word.spelling === "breakfast"
        ? "breakfast"
        : photoKeys[deck.id.replace("sample-", "")];
    const id = word.meanings[0].imageAssetId,
      storagePath = `sample-data/words/${id}.jpg`,
      bytes = await sharp(await photo(key))
        .resize(600, 450, { fit: "cover" })
        .jpeg({ quality: 82 })
        .toBuffer();
    await bucket.file(storagePath).save(bytes, {
      metadata: {
        contentType: "image/jpeg",
        metadata: { firebaseStorageDownloadTokens: id },
      },
    });
    put(`imageAssets/${id}`, {
      id,
      assetId: id,
      storagePath,
      contentType: "image/jpeg",
      byteSize: bytes.length,
      width: 600,
      height: 450,
      state: "VALIDATED",
      kind: "IMAGE",
      checksum: createHash("sha256").update(bytes).digest("hex"),
      createdBy: "demo-admin",
      dictionaryRefs: word.dictionaryRefs,
    });
  }
  await flush();
}
async function content() {
  await media();
  const unfinished = db.doc(`dictionaryReleases/${manifest.releaseId}`);
  if (["STAGING", "READY"].includes((await unfinished.get()).data()?.state))
    await db.recursiveDelete(unfinished);
  const config = (await db.doc("config/dictionary").get()).data();
  const published = await publishDictionaryManifest(
    manifest,
    config?.version ?? 0,
    "sample-publish-v4",
  );
  if (
    config?.activeReleaseId &&
    config.activeReleaseId !== manifest.releaseId &&
    (await db.doc(`dictionaryReleases/${manifest.releaseId}`).get()).data()
      ?.state === "RETIRED"
  )
    throw new Error(
      "Sample release retired. Use a new fixture release version.",
    );
  assert(published.releaseId === manifest.releaseId);
  // Hide the legacy sample shelf while keeping its immutable revisions readable.
  if ((await db.doc("systemDecks/travel").get()).exists)
    put("systemDecks/travel", {
      ...(await db.doc("systemDecks/travel").get()).data(),
      active: false,
    });
  for (const deck of decks) {
    const revisionId = deck.id + "-v1";
    const metadata = {
      name: deck.name,
      topic: deck.topic,
      description: deck.description,
      ...(deck.coverImageAssetId
        ? { coverImageAssetId: deck.coverImageAssetId }
        : {}),
    };
    put(`systemDecks/${deck.id}`, {
      id: deck.id,
      ...metadata,
      active: true,
      version: 1,
      publishedRevisionId: revisionId,
      wordCount: deck.wordIds.length,
    });
    put(`systemDecks/${deck.id}/revisions/${revisionId}`, {
      id: revisionId,
      wordSetId: deck.id,
      ...metadata,
      state: "PUBLISHED",
      version: 1,
      createdBy: "demo-admin",
      createdAt: stamp(-365),
    });
    deck.wordIds.forEach((id, position) =>
      put(`systemDecks/${deck.id}/revisions/${revisionId}/words/${id}`, {
        wordSetId: deck.id,
        revisionId,
        wordId: id,
        wordVersion: versionOf(id),
        position,
        focusMeaningId: meaningOf(id),
      }),
    );
  }
  // Separate explicit empty/undersized sources, not presented as normal learning decks.
  for (const [id, ids] of [
    ["sample-boundary-empty", []],
    ["sample-boundary-one", [words[0].wordId]],
    ["sample-boundary-four", words.slice(0, 4).map((w) => w.wordId)],
  ]) {
    put(`systemDecks/${id}`, {
      id,
      name: id.endsWith("empty") ? "Bộ trống · kiểm tra" : "Ít từ · kiểm tra",
      topic: "Kiểm tra giới hạn",
      description: "Nguồn dành cho kiểm tra trạng thái thiếu từ.",
      active: false,
      version: 1,
      publishedRevisionId: id + "-v1",
    });
    put(`systemDecks/${id}/revisions/${id}-v1`, {
      id: id + "-v1",
      wordSetId: id,
      name: id,
      topic: "Kiểm tra",
      description: "",
      state: "PUBLISHED",
      version: 1,
      createdBy: "demo-admin",
      createdAt: stamp(),
    });
    ids.forEach((wordId, position) =>
      put(`systemDecks/${id}/revisions/${id}-v1/words/${wordId}`, {
        wordId,
        wordVersion: versionOf(wordId),
        position,
        focusMeaningId: meaningOf(wordId),
      }),
    );
  }
  for (const topic of topics) put(`aiScenarios/${topic.id}`, topic);
  if ((await db.doc("aiScenarios/station").get()).exists)
    put("aiScenarios/station", {
      ...(await db.doc("aiScenarios/station").get()).data(),
      active: false,
    });
  put("config/ai", { maxSessionsPerDay: 3, version: 1 });
  await flush();
}

async function user(profile) {
  const { uid, key } = profile,
    marker = db.doc(`sampleDataProfiles/${uid}`);
  if ((await marker.get()).exists && !reset) {
    console.log(`Preserved ${key}; use --reset --profile=${key} to restore.`);
    return;
  }
  if (reset) {
    await db.recursiveDelete(db.doc(`users/${uid}`));
    const reports = await db
      .collection("contentReports")
      .where("ownerUid", "==", uid)
      .get();
    for (const report of reports.docs) await db.recursiveDelete(report.ref);
  }
  const fields = {
    email: profile.email,
    password,
    displayName: profile.name,
    disabled: false,
  };
  try {
    await auth.updateUser(uid, fields);
  } catch (error) {
    if (error.code !== "auth/user-not-found") throw error;
    await auth.createUser({ uid, ...fields });
  }
  await auth.setCustomUserClaims(uid, { contentAdmin: false });
  put(`accountStates/${uid}`, {
    uid,
    status: "ACTIVE",
    version: 1,
    updatedAt: stamp(),
  });
  put(`users/${uid}`, {
    uid,
    displayName: profile.name,
    avatarMode: "DEFAULT",
    profileVersion: 1,
    createdAt: stamp(-365),
    updatedAt: stamp(),
  });
  const p = (collection, id, data) =>
    put(`users/${uid}/${collection}/${id}`, data);
  const days = new Map();
  const activity = (offset, mode, count) => {
    const date = day(offset),
      current = days.get(date) ?? {
        dayKey: date,
        firstResultAt: stamp(offset),
        totalCount: 0,
        flashcardCount: 0,
        srsCount: 0,
        matchCount: 0,
        listenCount: 0,
      };
    current[mode] += count;
    current.totalCount += count;
    days.set(date, current);
  };
  const memoryDates = [];
  for (let i = 0; i < profile.learned; i++) {
    const offset =
      key === "returning"
        ? -180 + Math.floor((i * 150) / Math.max(1, profile.learned - 1))
        : -180 + Math.floor((i * 180) / Math.max(1, profile.learned - 1));
    memoryDates.push(day(offset));
    p("wordProgress", words[i].wordId, {
      wordId: words[i].wordId,
      version: 2,
      everRemembered: true,
      lastChoice: "REMEMBERED",
      firstRememberedAt: stamp(offset, i),
      lastRatedAt: stamp(offset, i),
    });
    const sessionId = `sample-first-${i}`,
      eventId = `sample-rating-${i}`;
    p("assessmentEvents", eventId, {
      id: eventId,
      sessionId,
      wordId: words[i].wordId,
      mode: "FLASHCARD",
      choice: "REMEMBERED",
      savedAt: stamp(offset, i),
      dayKey: day(offset),
    });
    p("studySessions", sessionId, {
      id: sessionId,
      mode: "FLASHCARD",
      source: { sourceType: "PERSONAL_VOCABULARY" },
      startWordId: words[i].wordId,
      plannedCardCount: 1,
      plannedWords: [
        { wordId: words[i].wordId, wordVersion: words[i].version },
      ],
      status: "COMPLETED",
      startedAt: stamp(offset, i),
      endedAt: stamp(offset, i + 1),
    });
    p(`studySessions/${sessionId}/items`, words[i].wordId, {
      wordId: words[i].wordId,
      wordVersion: words[i].version,
      position: 0,
      ratedEventId: eventId,
    });
    activity(offset, "flashcardCount", 1);
  }
  for (let i = 0; i < profile.saved; i++) {
    const wordId = words[i].wordId,
      offset =
        i < profile.due
          ? key === "returning"
            ? -1 - (i % 21)
            : i < 6
              ? -1 - (i % 7)
              : 0
          : 1 + (i % 30);
    p("personalWords", wordId, {
      wordId,
      active: true,
      membershipVersion: 1,
      addedAt: stamp(-30, i),
      source: "DICTIONARY",
    });
    p("srsSchedules", wordId, {
      wordId,
      cycleId: `sample-cycle-${uid}-${i}`,
      level: 1 + (i % 5),
      dueDate: day(offset),
      version: 2,
    });
  }
  if (profile.learned) {
    // Repeated practice contributes activity, never a second learned-word count.
    const last = key === "returning" ? -30 : 0;
    for (let offset = -364; offset <= last; offset++) {
      if ((offset + 364) % 9 === 0 || offset >= last - 6) {
        const index = offset + 364,
          srs = 1 + (index % 9),
          match = index % 2 ? 5 : 0,
          listen = index % 3 ? 3 : 0;
        activity(offset, "srsCount", srs);
        activity(offset, "matchCount", match);
        activity(offset, "listenCount", listen);
        const sessionId = `sample-review-${index}`;
        p("studySessions", sessionId, {
          id: sessionId,
          mode: "SRS",
          source: { sourceType: "PERSONAL_VOCABULARY" },
          startWordId: words[0].wordId,
          plannedCardCount: srs,
          plannedWords: words
            .slice(0, srs)
            .map((w) => ({ wordId: w.wordId, wordVersion: w.version })),
          status: "COMPLETED",
          startedAt: stamp(offset),
          endedAt: stamp(offset, 60),
        });
        for (let j = 0; j < srs; j++) {
          const eventId = `sample-review-${index}-${j}`,
            wordId = words[j].wordId;
          p("assessmentEvents", eventId, {
            id: eventId,
            sessionId,
            wordId,
            mode: "SRS",
            choice: j % 3 ? "REMEMBERED" : "NOT_REMEMBERED",
            savedAt: stamp(offset, j),
            dayKey: day(offset),
            previousLevel: 2,
            level: j % 3 ? 3 : 1,
          });
          p(`studySessions/${sessionId}/items`, wordId, {
            wordId,
            wordVersion: versionOf(wordId),
            position: j,
            ratedEventId: eventId,
          });
        }
        for (const [mode, count] of [
          ["MATCH_MEANINGS", match],
          ["LISTEN_AND_TYPE", listen],
        ])
          if (count)
            p("gameSessions", `sample-game-${index}-${mode}`, {
              id: `sample-game-${index}-${mode}`,
              mode,
              status: "ENDED",
              version: 2,
              source: { sourceType: "PERSONAL_VOCABULARY" },
              startedAt: stamp(offset),
              endedAt: stamp(offset, 60),
              correctCount: count - 1,
              incorrectCount: 1,
              unansweredCount: 0,
              bestStreak: count - 1,
              practicedWordCount: count,
              accuracy: Math.floor(((count - 1) * 100) / count),
            });
      }
    }
  }
  for (const [date, data] of days) p("learningDays", date, data);
  const dates = [...days.keys()].sort();
  let streak = 0;
  if (dates.length) {
    let cursor = dates.at(-1);
    while (days.has(cursor)) {
      streak++;
      cursor = new Date(Date.parse(cursor + "T12:00:00Z") - 86400000)
        .toISOString()
        .slice(0, 10);
    }
  }
  p("dashboard", "summary", {
    learnedCount: profile.learned,
    matchBest: profile.learned ? 4 : 0,
    listenBest: profile.learned ? 2 : 0,
    streakAtLastStudyDay: streak,
    ...(dates.length ? { lastStudyDayKey: dates.at(-1) } : {}),
  });
  for (const [i, deck] of decks.entries()) {
    if (!profile.learned) continue;
    const fraction = [0.6, 0, 1, 0.25, 0.9, 0, 0.4, 1, 0.1, 1][i];
    const position = Math.floor(deck.wordIds.length * fraction),
      completed = position === deck.wordIds.length;
    p("flashcardPositions", "deck_" + deck.id, {
      source: {
        sourceType: "SYSTEM_DECK",
        wordSetId: deck.id,
        revisionId: deck.id + "-v1",
      },
      nextWordId: completed ? null : deck.wordIds[position],
      completed,
      updatedAt: stamp(key === "returning" ? -30 : -i),
      version: 1,
    });
    if (position)
      p("deckActivity", deck.id, {
        wordSetId: deck.id,
        lastActivityAt: stamp(key === "returning" ? -30 : -i),
      });
  }
  for (let i = 0; i < profile.history; i++) {
    const id = `sample-chat-${i}`,
      topic = topics[i % topics.length],
      endedAt = stamp(-1 - i, 20),
      feedbackStatus = ["AVAILABLE", "UNAVAILABLE", "NOT_REQUESTED"][i % 3],
      references = words.slice(0, 5).map((w, wordOrder) => ({
        wordId: w.wordId,
        wordVersion: w.version,
        wordOrder,
      }));
    p("aiSessions", id, {
      id,
      wordSetId: decks[0].id,
      wordSetRevisionId: decks[0].id + "-v1",
      scenarioId: topic.id,
      scenarioSnapshot: topic,
      referenceWordIds: references.map((w) => w.wordId),
      referenceWords: references,
      status: "ENDED",
      completedTurns: 3 + (i % 6),
      version: 2,
      createdAt: stamp(-1 - i),
      endedAt,
    });
    p("aiSummaries", id, {
      sessionId: id,
      wordSetId: decks[0].id,
      scenarioId: topic.id,
      completedTurns: 3 + (i % 6),
      mentionedWordIds: references.slice(0, 2 + (i % 4)).map((w) => w.wordId),
      strengths:
        feedbackStatus === "AVAILABLE"
          ? [
              "Bạn đã diễn đạt yêu cầu rõ ràng.",
              "Bạn đã sử dụng từ trong bộ từ đúng ngữ cảnh.",
            ]
          : [],
      tips:
        feedbackStatus === "AVAILABLE"
          ? ["Thử thêm một câu hỏi tiếp nối để kéo dài cuộc trò chuyện."]
          : [],
      feedbackStatus,
      endedAt,
    });
  }
  for (let i = 0; i < (key === "stress" ? 25 : profile.learned ? 5 : 0); i++) {
    const id = `sample-report-${uid}-${i}`,
      word = words[i],
      status = ["OPEN", "IN_REVIEW", "WAITING_RELEASE", "RESOLVED", "REJECTED"][
        i % 5
      ];
    put(`contentReports/${id}`, {
      reportId: id,
      ownerUid: uid,
      category: [
        "MEANING",
        "EXAMPLE_TRANSLATION",
        "IMAGE",
        "PRONUNCIATION",
        "OTHER",
      ][i % 5],
      description: [
        "Mình muốn kiểm tra lại nghĩa của từ trong ngữ cảnh này.",
        "Bản dịch ví dụ cần rõ hơn.",
        "Ảnh chưa thể hiện đúng nghĩa đang học.",
        "Mình chưa nghe rõ phần phát âm.",
        "Góp ý về cách hiển thị nội dung bộ từ.",
      ][i % 5],
      targetRef: {
        type: "WORD",
        wordId: word.wordId,
        wordVersion: word.version,
        releaseId: manifest.releaseId,
      },
      targetSnapshot: { spelling: word.spelling, wordId: word.wordId },
      status,
      version: 1,
      createdAt: stamp(-i),
      updatedAt: stamp(-i),
      ...(status === "RESOLVED"
        ? { publicResolution: "Đã rà soát và cập nhật học liệu mẫu." }
        : status === "REJECTED"
          ? {
              publicResolution:
                "Nội dung hiện phù hợp với ngữ cảnh đã ghi nhận.",
            }
          : {}),
    });
  }
  if (key === "active") {
    const storagePath = `sample-data/avatars/${uid}.png`,
      bytes = await sharp(await readFile(resolve(dir, "feelings.svg")))
        .resize(256, 256)
        .png()
        .toBuffer();
    await bucket.file(storagePath).save(bytes, {
      metadata: {
        contentType: "image/png",
        metadata: { firebaseStorageDownloadTokens: "sample-avatar" },
      },
    });
    p("profileAssets", "sample-avatar", {
      assetId: "sample-avatar",
      ownerUid: uid,
      state: "ACTIVE",
      stagingPath: storagePath,
      storagePath,
      mimeType: "image/png",
      sizeBytes: bytes.length,
      expiresAt: null,
    });
    put(`users/${uid}`, {
      uid,
      displayName: profile.name,
      avatarMode: "CUSTOM",
      avatarAssetId: "sample-avatar",
      profileVersion: 1,
      createdAt: stamp(-365),
      updatedAt: stamp(),
    });
  }
  put(marker.path, {
    suite: "fallen-sample-v1",
    profile: key,
    asOfDay: today,
    ...profile,
  });
  await flush();
  console.log(
    `Seeded ${key}: ${profile.saved} saved, ${profile.learned} learned, ${profile.due} due.`,
  );
}

await content();
for (const profile of profiles.filter((p) => !selected || p.key === selected))
  await user(profile);
const device = {
  suite: "fallen-sample-v1",
  asOfDay: today,
  releaseId: manifest.releaseId,
  profiles,
  words: words.map((w) => ({
    id: w.wordId,
    version: w.version,
    spelling: w.spelling,
    phonetic: w.phonetic ?? "",
    releaseId: manifest.releaseId,
    speechText: w.spelling,
    meanings: w.meanings.map((m) => ({
      id: m.id,
      partOfSpeech: m.partOfSpeech,
      text: m.text,
      example: m.example ?? "",
      translation: m.exampleTranslation ?? "",
      image: m.imageAssetId
        ? `http://10.0.2.2:9199/v0/b/${bucket.name}/o/${encodeURIComponent("sample-data/words/" + m.imageAssetId + ".jpg")}?alt=media&token=${m.imageAssetId}`
        : null,
    })),
  })),
  decks,
};
await writeFile(resolve(dir, "device.json"), JSON.stringify(device));
await writeFile(
  resolve(dir, "accounts.json"),
  JSON.stringify({ asOfDay: today, profiles }, null, 2),
);
console.log("Sample suite ready; local-only password: " + password);
await db.terminate();
