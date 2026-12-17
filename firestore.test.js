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

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validProfilePayload(uid, now) {
  return {
    userId: uid,
    callsign: "ApexStriker",
    equippedSkinId: "blaze",
    unlockedSkins: ["blaze", "frost"],
    equippedWeaponId: "ak47",
    bpCoins: 1500,
    rankPoints: 1200,
    matchesPlayed: 4,
    wins: 1,
    totalKills: 14,
    trustScore: 100,
    antiCheatStatus: "VERIFIED",
    createdAt: now,
    updatedAt: now,
  };
}

function validMatchPayload(hostId, now) {
  return {
    hostId,
    roomCode: "APEX42",
    mode: "SQUAD_BR",
    mapName: "Bermuda Ridge",
    status: "waiting",
    maxPlayers: 16,
    playerCount: 1,
    memberUids: [hostId],
    zoneRadius: 220.0,
    createdAt: now,
    updatedAt: now,
  };
}

function validMatchPlayerPayload(matchId, uid, now) {
  return {
    matchId,
    userId: uid,
    callsign: "ApexStriker",
    skinId: "blaze",
    weaponId: "ak47",
    x: 12.5,
    y: 0.0,
    z: -18.0,
    yaw: 45.0,
    hp: 100,
    armor: 50,
    kills: 0,
    alive: true,
    voiceActive: false,
    voiceMuted: false,
    seq: 1,
    createdAt: now,
    updatedAt: now,
  };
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

test("Unauthenticated user: denied all reads and writes", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 1000);

  await assertFails(unauthDb.collection("players").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("players").doc(ALICE_UID).set(validProfilePayload(ALICE_UID, now)));
  await assertFails(unauthDb.collection("matches").where("status", "==", "waiting").get());
  await assertFails(unauthDb.collection("matches").doc("m1").set(validMatchPayload(ALICE_UID, now)));
});

test("Player profile: owner create, partial update, cross-user denial, and anti-cheat bounds", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 5000);

  // Valid owner create
  await assertSucceeds(
    aliceDb.collection("players").doc(ALICE_UID).set(validProfilePayload(ALICE_UID, created))
  );

  // Valid partial update (equipping skin & updating stats)
  await assertSucceeds(
    aliceDb.collection("players").doc(ALICE_UID).update({
      equippedSkinId: "phantom",
      unlockedSkins: ["blaze", "frost", "phantom"],
      bpCoins: 1900,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject ghost field (Shadow Update test)
  await assertFails(
    aliceDb.collection("players").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject trustScore > 100 or wins > matchesPlayed
  await assertFails(
    aliceDb.collection("players").doc(ALICE_UID).update({
      trustScore: 150,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject cross-user read and write
  await assertFails(bobDb.collection("players").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("players").doc(ALICE_UID).update({
      bpCoins: 0,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Security events subcollection: owner can append audit event, cannot mutate or forge cross-user", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 1000);

  await assertSucceeds(
    aliceDb.collection("players").doc(ALICE_UID).collection("security_events").doc("evt_1").set({
      userId: ALICE_UID,
      eventType: "INTEGRITY_SCAN",
      severity: "CLEAR",
      details: "APK signature verified and speed-guard nominal",
      trustDelta: 0,
      createdAt: now,
    })
  );

  // Immutable: cannot update security audit event
  await assertFails(
    aliceDb.collection("players").doc(ALICE_UID).collection("security_events").doc("evt_1").update({
      severity: "CLEAR",
    })
  );

  // Cross-user cannot read Alice's security events
  await assertFails(
    bobDb.collection("players").doc(ALICE_UID).collection("security_events").get()
  );
});

test("Multiplayer match room: create, filtered list, join, state transition, terminal lock", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("matches").doc("match_1").set(validMatchPayload(ALICE_UID, created))
  );

  // Filtered query succeeds
  await assertSucceeds(aliceDb.collection("matches").where("status", "==", "waiting").get());
  await assertSucceeds(aliceDb.collection("matches").where("memberUids", "array-contains", ALICE_UID).get());

  // Unfiltered list query fails
  await assertFails(bobDb.collection("matches").get());

  // Bob joins waiting match (preserving Alice in memberUids)
  await assertSucceeds(
    bobDb.collection("matches").doc("match_1").update({
      memberUids: [ALICE_UID, BOB_UID],
      playerCount: 2,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Bob cannot kick Alice while joining
  await assertFails(
    bobDb.collection("matches").doc("match_1").update({
      memberUids: [BOB_UID],
      playerCount: 1,
      updatedAt: new Date(Date.now() - 900),
    })
  );

  // Host advances match to active and shrinks zone
  await assertSucceeds(
    aliceDb.collection("matches").doc("match_1").update({
      status: "active",
      zoneRadius: 140.0,
      updatedAt: new Date(Date.now() - 800),
    })
  );

  // Member finishes match
  await assertSucceeds(
    aliceDb.collection("matches").doc("match_1").update({
      status: "finished",
      winnerId: ALICE_UID,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Terminal state lock: no further updates allowed after finished
  await assertFails(
    aliceDb.collection("matches").doc("match_1").update({
      status: "active",
      updatedAt: new Date(Date.now() - 200),
    })
  );
});

test("Match players & anti-cheat rules: bounded vitals, monotonic seq, and matchId-scoped list", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("matches").doc("match_1").set(validMatchPayload(ALICE_UID, created))
  );

  await assertSucceeds(
    aliceDb.collection("matches").doc("match_1").collection("players").doc(ALICE_UID)
      .set(validMatchPlayerPayload("match_1", ALICE_UID, created))
  );

  // Valid position + voice update with monotonic seq
  await assertSucceeds(
    aliceDb.collection("matches").doc("match_1").collection("players").doc(ALICE_UID).update({
      x: 24.0,
      z: -10.5,
      yaw: 90.0,
      voiceActive: true,
      seq: 2,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Anti-cheat: reject HP > 100 (godmode cheat)
  await assertFails(
    aliceDb.collection("matches").doc("match_1").collection("players").doc(ALICE_UID).update({
      hp: 999,
      seq: 3,
      updatedAt: new Date(Date.now() - 900),
    })
  );

  // Anti-cheat: reject seq regression (replay attack)
  await assertFails(
    aliceDb.collection("matches").doc("match_1").collection("players").doc(ALICE_UID).update({
      x: 30.0,
      seq: 1,
      updatedAt: new Date(Date.now() - 800),
    })
  );

  // Non-member Bob cannot inject player state without joining match
  await assertFails(
    bobDb.collection("matches").doc("match_1").collection("players").doc(BOB_UID)
      .set(validMatchPlayerPayload("match_1", BOB_UID, created))
  );

  // Atomic batch createMatch (mirroring ApexRepository.createMatch)
  const batchCreate = aliceDb.batch();
  batchCreate.set(aliceDb.collection("matches").doc("match_batch"), validMatchPayload(ALICE_UID, created));
  batchCreate.set(
    aliceDb.collection("matches").doc("match_batch").collection("players").doc(ALICE_UID),
    validMatchPlayerPayload("match_batch", ALICE_UID, created)
  );
  await assertSucceeds(batchCreate.commit());

  // Atomic batch joinMatch (mirroring ApexRepository.joinMatch)
  const batchJoin = bobDb.batch();
  batchJoin.update(bobDb.collection("matches").doc("match_batch"), {
    memberUids: [ALICE_UID, BOB_UID],
    playerCount: 2,
    updatedAt: new Date(Date.now() - 1000),
  });
  batchJoin.set(
    bobDb.collection("matches").doc("match_batch").collection("players").doc(BOB_UID),
    validMatchPlayerPayload("match_batch", BOB_UID, created)
  );
  await assertSucceeds(batchJoin.commit());

  // Scoped list query succeeds; unfiltered list fails
  await assertSucceeds(
    aliceDb.collection("matches").doc("match_1").collection("players").where("matchId", "==", "match_1").get()
  );
  await assertFails(
    aliceDb.collection("matches").doc("match_1").collection("players").get()
  );
});
