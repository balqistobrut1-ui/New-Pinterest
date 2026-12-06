const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_001";
const BOB_UID = "bob_uid_002";
const DEV_ADMIN_UID = "dev_admin_uid";
const DEV_ADMIN_EMAIL = "dispenserlady@gmail.com";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastDate(msOffset = 2000) {
  return new Date(Date.now() - msOffset);
}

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

test("Unauthenticated users cannot read or write any collection", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauth.collection("pins").where("moderationStatus", "==", "active").get());
  await assertFails(unauth.collection("users").doc(ALICE_UID).get());
  await assertFails(unauth.collection("reports").get());
  await assertFails(unauth.collection("moderation_logs").get());
});

test("User profile isolation and Safe Mode / 18+ update bounds", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "alice@example.com",
    email_verified: true,
  }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, {
    email: "bob@example.com",
    email_verified: true,
  }).firestore();

  const now = pastDate(5000);
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      email: "alice@example.com",
      displayName: "Alice",
      username: "alice_pin",
      safeModeEnabled: true,
      allowAdult18Plus: false,
      ageVerified18Plus: false,
      devModerationAlertsEnabled: true,
      darkThemeMode: "system",
      hasSeededStarterPins: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Alice can toggle Safe Mode OFF and enable 18+
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      safeModeEnabled: false,
      allowAdult18Plus: true,
      ageVerified18Plus: true,
      updatedAt: pastDate(1000),
    })
  );

  // Bob cannot read or modify Alice's profile (PII isolation)
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      safeModeEnabled: false,
      updatedAt: pastDate(1000),
    })
  );

  // Ghost field injection fails
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: pastDate(1000),
    })
  );
});

test("User boards and saved_pins subcollections allow owner access only", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "alice@example.com",
    email_verified: true,
  }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, {
    email: "bob@example.com",
    email_verified: true,
  }).firestore();

  const now = pastDate(5000);
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("boards").doc("board_1").set({
      userId: ALICE_UID,
      title: "Arsitektur Minimalis",
      description: "Inspirasi rumah",
      secretBoard: false,
      pinCount: 0,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("boards").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("boards").get());

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("saved_pins").doc("board_1_pin_1").set({
      userId: ALICE_UID,
      pinId: "pin_1",
      boardId: "board_1",
      title: "Courtyard Villa",
      authorName: "Alice",
      imageSourceType: "drawable",
      imageRef: "pin_art_architecture",
      aspectRatio: 0.75,
      sensitive: false,
      adult18Plus: false,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("saved_pins").get());
});

test("Pin creation, filtered public feed query, and report auto-quarantine", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "alice@example.com",
    email_verified: true,
  }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, {
    email: "bob@example.com",
    email_verified: true,
  }).firestore();

  const now = pastDate(5000);
  await assertSucceeds(
    aliceDb.collection("pins").doc("pin_001").set({
      authorId: ALICE_UID,
      authorName: "Alice",
      title: "Dark Gothic Spire",
      description: "Karya dark art bulan merah",
      category: "Dark Art",
      tags: ["gothic", "darkart"],
      imageSourceType: "drawable",
      imageRef: "pin_art_dark_gothic",
      aspectRatio: 0.75,
      sensitive: true,
      adult18Plus: false,
      moderationStatus: "active",
      reportCount: 0,
      saveCount: 0,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Unfiltered list on /pins fails for normal user; filtered active query succeeds
  await assertFails(bobDb.collection("pins").get());
  await assertSucceeds(
    bobDb.collection("pins").where("moderationStatus", "==", "active").get()
  );

  // Bob reports pin_001 and auto-quarantines it in a batch
  const batch = bobDb.batch();
  batch.set(bobDb.collection("reports").doc("rep_001"), {
    pinId: "pin_001",
    pinTitle: "Dark Gothic Spire",
    pinAuthorId: ALICE_UID,
    pinImageSourceType: "drawable",
    pinImageRef: "pin_art_dark_gothic",
    reporterId: BOB_UID,
    reporterEmail: "bob@example.com",
    reason: "Konten Mengganggu",
    details: "Perlu tinjauan",
    status: "pending",
    createdAt: pastDate(1000),
    updatedAt: pastDate(1000),
  });
  batch.update(bobDb.collection("pins").doc("pin_001"), {
    moderationStatus: "quarantined",
    reportCount: 1,
    lastReportedAt: pastDate(1000),
    updatedAt: pastDate(1000),
  });
  batch.set(bobDb.collection("moderation_logs").doc("log_001"), {
    pinId: "pin_001",
    pinTitle: "Dark Gothic Spire",
    action: "auto_quarantined",
    actorId: BOB_UID,
    actorEmail: "bob@example.com",
    reason: "Konten Mengganggu",
    readByDev: false,
    createdAt: pastDate(1000),
    updatedAt: pastDate(1000),
  });
  await assertSucceeds(batch.commit());

  // Quarantined pin is hidden from normal user direct get
  const charlieDb = testEnv.authenticatedContext("charlie_uid", {
    email: "charlie@example.com",
    email_verified: true,
  }).firestore();
  await assertFails(charlieDb.collection("pins").doc("pin_001").get());

  // Bob cannot hijack pin title or restore his own/Alice's quarantined pin
  await assertFails(
    bobDb.collection("pins").doc("pin_001").update({
      title: "Hijacked",
      updatedAt: pastDate(500),
    })
  );
  await assertFails(
    aliceDb.collection("pins").doc("pin_001").update({
      moderationStatus: "active",
      updatedAt: pastDate(500),
    })
  );
});

test("Developer Admin (dispenserlady@gmail.com with email_verified) enforcement & spoof protection", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    const now = pastDate(5000);
    await db.collection("pins").doc("pin_q").set({
      authorId: ALICE_UID,
      authorName: "Alice",
      title: "Quarantined Pin",
      description: "Waiting review",
      category: "Dark Art",
      tags: ["spoiler"],
      imageSourceType: "drawable",
      imageRef: "pin_art_dark_gothic",
      aspectRatio: 0.75,
      sensitive: true,
      adult18Plus: true,
      moderationStatus: "quarantined",
      reportCount: 1,
      saveCount: 0,
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("reports").doc("rep_q").set({
      pinId: "pin_q",
      pinTitle: "Quarantined Pin",
      pinAuthorId: ALICE_UID,
      pinImageSourceType: "drawable",
      pinImageRef: "pin_art_dark_gothic",
      reporterId: BOB_UID,
      reporterEmail: "bob@example.com",
      reason: "Spoiler",
      details: "Spoiler detail",
      status: "pending",
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("moderation_logs").doc("log_q").set({
      pinId: "pin_q",
      pinTitle: "Quarantined Pin",
      action: "auto_quarantined",
      actorId: BOB_UID,
      actorEmail: "bob@example.com",
      reason: "Spoiler",
      readByDev: false,
      createdAt: now,
      updatedAt: now,
    });
  });

  // Spoofed admin: email matches dispenserlady@gmail.com, but email_verified is false -> MUST FAIL
  const spoofAdminDb = testEnv.authenticatedContext("spoof_uid", {
    email: DEV_ADMIN_EMAIL,
    email_verified: false,
  }).firestore();
  await assertFails(spoofAdminDb.collection("moderation_logs").get());
  await assertFails(spoofAdminDb.collection("reports").get());
  await assertFails(spoofAdminDb.collection("pins").doc("pin_q").get());
  await assertFails(spoofAdminDb.collection("pins").doc("pin_q").delete());

  // Regular user cannot read moderation_logs or list all reports
  const bobDb = testEnv.authenticatedContext(BOB_UID, {
    email: "bob@example.com",
    email_verified: true,
  }).firestore();
  await assertFails(bobDb.collection("moderation_logs").get());
  await assertFails(bobDb.collection("reports").get());
  await assertSucceeds(bobDb.collection("reports").where("reporterId", "==", BOB_UID).get());

  // Verified Developer Admin succeeds: reads logs, reads all reports, restores pin
  const adminDb = testEnv.authenticatedContext(DEV_ADMIN_UID, {
    email: DEV_ADMIN_EMAIL,
    email_verified: true,
  }).firestore();
  await assertSucceeds(adminDb.collection("moderation_logs").get());
  await assertSucceeds(adminDb.collection("reports").get());
  await assertSucceeds(adminDb.collection("pins").get());
  await assertSucceeds(
    adminDb.collection("pins").doc("pin_q").update({
      moderationStatus: "active",
      reportCount: 0,
      updatedAt: pastDate(500),
    })
  );
  await assertSucceeds(
    adminDb.collection("reports").doc("rep_q").update({
      status: "restored",
      reviewedByEmail: DEV_ADMIN_EMAIL,
      updatedAt: pastDate(500),
    })
  );
  // Terminal state lock: once resolved, report cannot be modified again
  await assertFails(
    adminDb.collection("reports").doc("rep_q").update({
      status: "deleted_pin",
      reviewedByEmail: DEV_ADMIN_EMAIL,
      updatedAt: pastDate(200),
    })
  );
  // Verified Developer Admin can permanently delete a pin
  await assertSucceeds(adminDb.collection("pins").doc("pin_q").delete());
});
