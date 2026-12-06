const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_driver_123";
const BOB_UID = "bob_driver_456";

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

test("users/{uid}: owner can start trial once and sync server clock, but cannot write pro/proUntil/trialEnds or reset trial", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 2000);

  // Unauthenticated cannot read or write
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      plan: "trial",
      trialStart: now,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Client CANNOT create with plan='pro', proUntil, or trialEnds
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      plan: "pro",
      trialStart: now,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      plan: "trial",
      trialStart: now,
      trialEnds: new Date(Date.now() + 86400000 * 30),
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      plan: "trial",
      trialStart: now,
      proUntil: new Date(Date.now() + 86400000 * 365),
      createdAt: now,
      updatedAt: now,
    })
  );

  // Valid one-time trial start succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      plan: "trial",
      trialStart: now,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Owner can read own document; Bob cannot read Alice's document; listing users is forbidden
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(aliceDb.collection("users").get());

  // Server-clock ping (updating only updatedAt) succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Client CANNOT update plan, trialStart, trialEnds, or proUntil
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      plan: "pro",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      trialStart: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      proUntil: new Date(Date.now() + 86400000 * 30),
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      trialEnds: new Date(Date.now() + 86400000 * 30),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Client CANNOT delete own plan doc to reset trial
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).delete());
});

test("pro_waitlist: owner can create and update waitlist entry; cross-user PII read is denied", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertFails(
    unauthDb.collection("pro_waitlist").doc(ALICE_UID).set({
      userId: ALICE_UID,
      email: "alice@example.com",
      selectedTier: "yearly",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("pro_waitlist").doc(ALICE_UID).set({
      userId: ALICE_UID,
      email: "alice@example.com",
      selectedTier: "yearly",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("pro_waitlist").doc(ALICE_UID).update({
      selectedTier: "monthly",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Invalid tier rejected
  await assertFails(
    aliceDb.collection("pro_waitlist").doc(ALICE_UID).update({
      selectedTier: "lifetime_free",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Cross-user read/list rejected
  await assertFails(bobDb.collection("pro_waitlist").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("pro_waitlist").get());
  await assertSucceeds(
    aliceDb.collection("pro_waitlist").where("userId", "==", ALICE_UID).get()
  );
});

test("saved_places and recent_searches remain strictly isolated per owner", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("saved_places")
      .doc("home")
      .set({
        userId: ALICE_UID,
        label: "Home",
        address: "Connaught Place, New Delhi",
        category: "HOME",
        latitude: 28.6315,
        longitude: 77.2167,
        createdAt: created,
        updatedAt: created,
      })
  );

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("recent_searches")
      .doc("loc_1")
      .set({
        userId: ALICE_UID,
        queryText: "Cyber Hub",
        placeName: "DLF Cyber Hub",
        address: "Gurugram",
        latitude: 28.495,
        longitude: 77.0895,
        createdAt: created,
        updatedAt: created,
      })
  );

  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("saved_places").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("recent_searches").get()
  );
});

test("community_reports: signed-in create, single peer confirm/dismiss vote, tamper & unauth denial, owner-only delete", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 2000);

  const validReport = {
    userId: ALICE_UID,
    reportType: "MOBILE_CAMERA",
    latitude: 28.5672,
    longitude: 77.21,
    speedLimitKmh: 70,
    roadName: "Ring Road, AIIMS",
    confirmCount: 1,
    dismissCount: 0,
    voterUids: [ALICE_UID],
    createdAt: now,
    updatedAt: now,
  };

  // Unauthenticated read & create fail
  await assertFails(unauthDb.collection("community_reports").get());
  await assertFails(
    unauthDb.collection("community_reports").doc("rep_1").set(validReport)
  );

  // Spoofed initial confirmCount or forged userId fails
  await assertFails(
    aliceDb.collection("community_reports").doc("rep_bad").set({
      ...validReport,
      confirmCount: 5,
    })
  );
  await assertFails(
    aliceDb.collection("community_reports").doc("rep_spoof").set({
      ...validReport,
      userId: BOB_UID,
      voterUids: [BOB_UID],
    })
  );

  // Valid create by Alice succeeds
  await assertSucceeds(
    aliceDb.collection("community_reports").doc("rep_1").set(validReport)
  );

  // Bob can list and read community reports
  await assertSucceeds(bobDb.collection("community_reports").get());
  await assertSucceeds(bobDb.collection("community_reports").doc("rep_1").get());

  // Alice cannot double-vote on her own report
  await assertFails(
    aliceDb.collection("community_reports").doc("rep_1").update({
      confirmCount: 2,
      voterUids: [ALICE_UID, ALICE_UID],
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Bob cannot jump confirmCount by +2 or mutate roadName
  await assertFails(
    bobDb.collection("community_reports").doc("rep_1").update({
      confirmCount: 3,
      voterUids: [ALICE_UID, BOB_UID],
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    bobDb.collection("community_reports").doc("rep_1").update({
      confirmCount: 2,
      roadName: "Tampered Street",
      voterUids: [ALICE_UID, BOB_UID],
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Bob's valid single confirm vote succeeds
  await assertSucceeds(
    bobDb.collection("community_reports").doc("rep_1").update({
      confirmCount: 2,
      voterUids: [ALICE_UID, BOB_UID],
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Bob cannot vote a second time
  await assertFails(
    bobDb.collection("community_reports").doc("rep_1").update({
      dismissCount: 1,
      voterUids: [ALICE_UID, BOB_UID, "fake_uid"],
      updatedAt: new Date(Date.now() - 200),
    })
  );

  // Bob cannot delete Alice's report; Alice can delete her own report
  await assertFails(bobDb.collection("community_reports").doc("rep_1").delete());
  await assertSucceeds(aliceDb.collection("community_reports").doc("rep_1").delete());
});
