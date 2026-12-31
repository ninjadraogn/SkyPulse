const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "user_alpha_101";
const BOB_UID = "user_beta_202";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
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

test("Unauthenticated user: denied across all collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 1000);
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/saved_locations`).get());
  await assertFails(
    unauthDb.doc(`users/${ALICE_UID}/saved_locations/loc_1`).set({
      userId: ALICE_UID,
      name: "Denver",
      region: "Colorado",
      country: "United States",
      latitude: 39.7392,
      longitude: -104.9903,
      pinned: true,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(unauthDb.doc(`users/${ALICE_UID}/preferences/settings`).get());
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/chat_messages`).get());
});

test("SavedLocation: owner create, list, partial update, delete succeed; ghost fields & @DocumentId 'id' rejected", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/saved_locations/loc_sfo`).set({
      userId: ALICE_UID,
      name: "San Francisco",
      region: "California",
      country: "United States",
      latitude: 37.7749,
      longitude: -122.4194,
      pinned: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/saved_locations`).get()
  );

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/saved_locations/loc_sfo`).update({
      pinned: false,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject immutable createdAt modification
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/saved_locations/loc_sfo`).update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject ghost field / @DocumentId "id" key in body
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/saved_locations/loc_ghost`).set({
      id: "loc_ghost",
      userId: ALICE_UID,
      name: "Seattle",
      region: "Washington",
      country: "United States",
      latitude: 47.6062,
      longitude: -122.3321,
      pinned: false,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject future timestamp
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/saved_locations/loc_future`).set({
      userId: ALICE_UID,
      name: "Miami",
      region: "Florida",
      country: "United States",
      latitude: 25.7617,
      longitude: -80.1918,
      pinned: false,
      createdAt: new Date(Date.now() + 60000),
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/saved_locations/loc_sfo`).delete()
  );
});

test("Cross-user isolation: Bob cannot read, write, or delete Alice's data", async () => {
  const created = new Date(Date.now() - 5000);
  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context.firestore().doc(`users/${ALICE_UID}/saved_locations/loc_1`).set({
      userId: ALICE_UID,
      name: "Chicago",
      region: "Illinois",
      country: "United States",
      latitude: 41.8781,
      longitude: -87.6298,
      pinned: true,
      createdAt: created,
      updatedAt: created,
    });
    await context.firestore().doc(`users/${ALICE_UID}/preferences/settings`).set({
      userId: ALICE_UID,
      useFahrenheit: true,
      useMph: true,
      voiceAutoRead: true,
      alertLevel: "ALL",
      createdAt: created,
      updatedAt: created,
    });
  });

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(bobDb.collection(`users/${ALICE_UID}/saved_locations`).get());
  await assertFails(bobDb.doc(`users/${ALICE_UID}/saved_locations/loc_1`).get());
  await assertFails(
    bobDb.doc(`users/${ALICE_UID}/saved_locations/loc_1`).update({
      pinned: false,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(bobDb.doc(`users/${ALICE_UID}/saved_locations/loc_1`).delete());
  await assertFails(bobDb.doc(`users/${ALICE_UID}/preferences/settings`).get());
});

test("ChatMessage: create & list succeed; updates rejected; invalid role/mode rejected", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/chat_messages/msg_1`).set({
      userId: ALICE_UID,
      role: "user",
      text: "Any thunderstorms approaching in the next two hours?",
      mode: "SEARCH",
      createdAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/chat_messages/msg_2`).set({
      userId: ALICE_UID,
      role: "model",
      text: "Radar shows light scattered showers 35 km west.",
      mode: "SEARCH",
      sourceTitles: ["National Weather Service"],
      sourceUris: ["https://weather.gov"],
      createdAt: created,
    })
  );

  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/chat_messages`).get());

  // Chat messages are append-only (no update)
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/chat_messages/msg_1`).update({
      text: "Tampered history",
    })
  );

  // Invalid mode rejected
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/chat_messages/msg_bad`).set({
      userId: ALICE_UID,
      role: "user",
      text: "Hello",
      mode: "UNKNOWN_MODE",
      createdAt: created,
    })
  );
});

test("UserPreferences: settings create & update succeed; arbitrary doc ID rejected", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 4000);

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/preferences/settings`).set({
      userId: ALICE_UID,
      useFahrenheit: true,
      useMph: true,
      voiceAutoRead: true,
      alertLevel: "ALL",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/preferences/settings`).update({
      useFahrenheit: false,
      alertLevel: "SEVERE",
      portableProfileJson: '{"app":"SkyPulse","schemaVersion":1,"oledTrueBlack":true}',
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Oversized portableProfileJson (> 32768 chars) rejected
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/preferences/settings`).update({
      portableProfileJson: "x".repeat(33000),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Cross-user portableProfileJson update rejected
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(
    bobDb.doc(`users/${ALICE_UID}/preferences/settings`).update({
      portableProfileJson: '{"app":"SkyPulse","schemaVersion":1}',
      updatedAt: new Date(Date.now() - 500),
    })
  );

  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/preferences/other_doc`).set({
      userId: ALICE_UID,
      useFahrenheit: true,
      useMph: true,
      voiceAutoRead: true,
      alertLevel: "ALL",
      createdAt: created,
      updatedAt: created,
    })
  );
});

const nodeCrypto = require("node:crypto");

function sha256Hex(str) {
  return nodeCrypto.createHash("sha256").update(str, "utf8").digest("hex");
}

test("EncryptedWeatherReport: valid E2EE create, bounded cell list, and author-only delete succeed; spoofing & scraping rejected", async () => {
  const cellHash = sha256Hex("test-blind-cell-sf");
  const timeBucket = "80400";
  const aliceAuthorHash = sha256Hex(`${ALICE_UID}:${cellHash}:${timeBucket}`);
  const bobAuthorHash = sha256Hex(`${BOB_UID}:${cellHash}:${timeBucket}`);
  const created = new Date(Date.now() - 2000);

  const validAliceEnvelope = {
    protocolVersion: 1,
    cellHash,
    timeBucket,
    ciphertextB64: "U2t5UHVsc2VFbmNyeXB0ZWRBZWFkUGF5bG9hZEJ5dGVzMTIzNDU2Nzg=",
    ivB64: "MTIzNDU2Nzg5MDEy",
    saltB64: "MTIzNDU2Nzg5MDEyMzQ1Ng==",
    ephemeralAuthorHash: aliceAuthorHash,
    createdAt: created,
  };

  // Unauthenticated access denied
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(
    unauthDb.doc(`weather_cells/${cellHash}/reports/rep_1`).set(validAliceEnvelope)
  );
  await assertFails(
    unauthDb
      .collection(`weather_cells/${cellHash}/reports`)
      .where("cellHash", "==", cellHash)
      .where("protocolVersion", "==", 1)
      .limit(30)
      .get()
  );

  // Alice creates valid E2EE report
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertSucceeds(
    aliceDb.doc(`weather_cells/${cellHash}/reports/rep_1`).set(validAliceEnvelope)
  );

  // Spoofing another user's ephemeralAuthorHash is rejected
  await assertFails(
    aliceDb.doc(`weather_cells/${cellHash}/reports/rep_spoof`).set({
      ...validAliceEnvelope,
      ephemeralAuthorHash: bobAuthorHash,
    })
  );

  // Ghost PII field (e.g. email or lat/lon) rejected
  await assertFails(
    aliceDb.doc(`weather_cells/${cellHash}/reports/rep_pii`).set({
      ...validAliceEnvelope,
      latitude: 37.7749,
    })
  );

  // Parent /weather_cells enumeration is rejected
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(bobDb.collection("weather_cells").get());

  // Unbounded list query (missing limit or > 30) is rejected
  await assertFails(
    bobDb
      .collection(`weather_cells/${cellHash}/reports`)
      .where("cellHash", "==", cellHash)
      .where("protocolVersion", "==", 1)
      .get()
  );
  await assertFails(
    bobDb
      .collection(`weather_cells/${cellHash}/reports`)
      .where("cellHash", "==", cellHash)
      .where("protocolVersion", "==", 1)
      .limit(50)
      .get()
  );

  // Bounded cell-scoped query succeeds for another signed-in user in the same cell
  await assertSucceeds(
    bobDb
      .collection(`weather_cells/${cellHash}/reports`)
      .where("cellHash", "==", cellHash)
      .where("protocolVersion", "==", 1)
      .limit(30)
      .get()
  );

  // Immutable updates are rejected even by author
  await assertFails(
    aliceDb.doc(`weather_cells/${cellHash}/reports/rep_1`).update({
      ciphertextB64: "VGFtcGVyZWRDaXBoZXJ0ZXh0MTIzNDU2Nzg5MDEyMzQ1Njc4OTA=",
    })
  );

  // Cross-user delete is rejected (Bob cannot delete Alice's anonymous report)
  await assertFails(bobDb.doc(`weather_cells/${cellHash}/reports/rep_1`).delete());

  // Original author can cryptographically prove ownership and revoke/delete their report
  await assertSucceeds(aliceDb.doc(`weather_cells/${cellHash}/reports/rep_1`).delete());
});

