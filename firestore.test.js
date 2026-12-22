const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_123";
const BOB_UID = "bob_456";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

test("Unauthenticated user cannot read or write /users", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      chatDateKey: "2026-12-19",
      chatCountToday: 0,
      createdAt: new Date(Date.now() - 2000),
      updatedAt: new Date(Date.now() - 2000),
    })
  );
});

test("Authenticated owner can create, read, update quota and profile; cannot exceed 25 or roll date back", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      email: "alice@example.com",
      chatDateKey: "2026-12-19",
      chatCountToday: 1,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).get());

  // Quota increment within 0..25 succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      chatDateKey: "2026-12-19",
      chatCountToday: 25,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Exceeding daily limit of 25 fails
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      chatDateKey: "2026-12-19",
      chatCountToday: 26,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Rolling chatDateKey backward fails
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      chatDateKey: "2026-12-18",
      chatCountToday: 0,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Profile update succeeds without touching quota
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      displayName: "Alice K",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Shadow update with extra field fails
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      displayName: "Alice",
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Immutable createdAt mutation fails
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      displayName: "Alice",
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Cross-user read, list, and write are denied", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("users").doc(BOB_UID).set({
      userId: BOB_UID,
      displayName: "Bob",
      email: "bob@example.com",
      chatDateKey: "2026-12-19",
      chatCountToday: 5,
      createdAt: new Date(Date.now() - 10000),
      updatedAt: new Date(Date.now() - 10000),
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(aliceDb.collection("users").doc(BOB_UID).get());
  await assertFails(aliceDb.collection("users").get());
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).update({
      chatDateKey: "2026-12-19",
      chatCountToday: 0,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Cannot create document with extra id field or future timestamp", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).set({
      id: ALICE_UID,
      userId: ALICE_UID,
      displayName: "Alice",
      chatDateKey: "2026-12-19",
      chatCountToday: 0,
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      chatDateKey: "2026-12-19",
      chatCountToday: 0,
      createdAt: new Date(Date.now() + 60000),
      updatedAt: new Date(Date.now() + 60000),
    })
  );
});

test("Authenticated owner can submit valid AI report; invalid reasons, edits, and cross-user reads fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 1000);

  await assertSucceeds(
    aliceDb.collection("ai_reports").doc("rep_1").set({
      userId: ALICE_UID,
      reason: "INACCURATE",
      messageSnippet: "Some flagged reply text",
      note: "Wrong calculation",
      createdAt: created,
    })
  );

  await assertSucceeds(aliceDb.collection("ai_reports").doc("rep_1").get());
  await assertFails(bobDb.collection("ai_reports").doc("rep_1").get());
  await assertFails(aliceDb.collection("ai_reports").get());
  await assertFails(
    aliceDb.collection("ai_reports").doc("rep_1").update({ reason: "OTHER" })
  );
  await assertFails(aliceDb.collection("ai_reports").doc("rep_1").delete());
  await assertFails(
    aliceDb.collection("ai_reports").doc("rep_2").set({
      userId: ALICE_UID,
      reason: "INVALID_REASON",
      messageSnippet: "Bad reason",
      createdAt: created,
    })
  );
});

test("Device lock can be claimed once per deviceId and cannot be overwritten or deleted by another user", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const devId = "a1b2c3d4e5f60718293a4b5c";
  const created = new Date(Date.now() - 1000);

  await assertFails(unauthDb.collection("device_locks").doc(devId).get());
  await assertFails(aliceDb.collection("device_locks").get());

  // Spoofing another UID is denied
  await assertFails(
    aliceDb.collection("device_locks").doc(devId).set({
      deviceId: devId,
      ownerUid: BOB_UID,
      ownerEmailMasked: "al***@gmail.com",
      createdAt: created,
    })
  );

  // Alice claims deviceId once
  await assertSucceeds(
    aliceDb.collection("device_locks").doc(devId).set({
      deviceId: devId,
      ownerUid: ALICE_UID,
      ownerEmailMasked: "al***@gmail.com",
      createdAt: created,
    })
  );

  // Signed-in Bob can inspect lock by ID, but CANNOT overwrite, update, or delete it
  await assertSucceeds(bobDb.collection("device_locks").doc(devId).get());
  await assertFails(
    bobDb.collection("device_locks").doc(devId).set({
      deviceId: devId,
      ownerUid: BOB_UID,
      ownerEmailMasked: "bo***@gmail.com",
      createdAt: created,
    })
  );
  await assertFails(
    bobDb.collection("device_locks").doc(devId).update({ ownerUid: BOB_UID })
  );
  await assertFails(aliceDb.collection("device_locks").doc(devId).delete());
});
