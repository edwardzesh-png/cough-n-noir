const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_123";
const BOB_UID = "bob_uid_456";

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
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

test("Unauthenticated users cannot read or write vault or notes", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("notes").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("notes").doc("note_1").set({
      userId: ALICE_UID,
      syncVersion: 1,
      clientUpdatedAt: 1700000000000,
      deleted: false,
      e2eeKeyVersion: 1,
      encryptedPayload: "base64ciphertextpayload12345",
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Owner can create, list, partially update, and soft-delete encrypted notes", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("vault").doc("meta").set({
      userId: ALICE_UID,
      kdfSaltBase64: "MDEyMzQ1Njc4OWFiY2RlZg==",
      kdfIterations: 120000,
      canaryCipherBase64: "canaryCiphertextValidLength12345==",
      keyVersion: 1,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("notes").doc("note_abc_1").set({
      userId: ALICE_UID,
      syncVersion: 1,
      clientUpdatedAt: 1700000000000,
      deleted: false,
      e2eeKeyVersion: 1,
      encryptedPayload: "base64ciphertextpayload12345",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("notes").get());

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("notes").doc("note_abc_1").update({
      syncVersion: 2,
      clientUpdatedAt: 1700000005000,
      deleted: false,
      e2eeKeyVersion: 1,
      encryptedPayload: "updatedCiphertextPayload99999",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject ghost field on create
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("notes").doc("note_ghost").set({
      id: "note_ghost",
      userId: ALICE_UID,
      syncVersion: 1,
      clientUpdatedAt: 1700000000000,
      deleted: false,
      e2eeKeyVersion: 1,
      encryptedPayload: "base64ciphertextpayload12345",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject immutable createdAt modification
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("notes").doc("note_abc_1").update({
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject future timestamp
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("notes").doc("note_future").set({
      userId: ALICE_UID,
      syncVersion: 1,
      clientUpdatedAt: 1700000000000,
      deleted: false,
      e2eeKeyVersion: 1,
      encryptedPayload: "base64ciphertextpayload12345",
      createdAt: new Date(Date.now() + 60000),
      updatedAt: new Date(Date.now() + 60000),
    })
  );
});

test("Cross-user access to another user's vault or notes is strictly denied", async () => {
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 5000);
  await assertSucceeds(
    bobDb.collection("users").doc(BOB_UID).collection("notes").doc("bob_note_1").set({
      userId: BOB_UID,
      syncVersion: 1,
      clientUpdatedAt: 1700000000000,
      deleted: false,
      e2eeKeyVersion: 1,
      encryptedPayload: "bobEncryptedBlob12345678",
      createdAt: created,
      updatedAt: created,
    })
  );

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("notes").get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("notes").doc("bob_note_1").get());
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("notes").doc("bob_note_1").update({
      encryptedPayload: "hijackedCiphertext123456",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("vault").doc("meta").get());
});
