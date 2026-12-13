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
const ADMIN_UID = "admin_789";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function adminContext() {
  return testEnv.authenticatedContext(ADMIN_UID, {
    email: "paihi171@gmail.com",
    email_verified: true,
  });
}

function spoofedAdminContext() {
  return testEnv.authenticatedContext("spoof_999", {
    email: "paihi171@gmail.com",
    email_verified: false,
  });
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

test("Unauthenticated users are denied across all collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("servers").where("publicVisible", "==", true).get());
  await assertFails(unauthDb.collection("queue_tickets").where("activeQueue", "==", true).get());
  await assertFails(unauthDb.collection("sessions").where("userId", "==", ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
});

test("Email spoofing with unverified admin email is rejected", async () => {
  const spoofDb = spoofedAdminContext().firestore();
  const now = new Date(Date.now() - 1000);
  await assertFails(
    spoofDb.collection("servers").doc("srv_1").set({
      name: "US-WEST-01",
      region: "US-West",
      gpuModel: "RTX 4090",
      tier: "ULTRA",
      status: "ONLINE",
      maxCapacity: 4,
      activeSessionsCount: 0,
      avgSessionSeconds: 90,
      publicVisible: true,
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("Admin can create servers, tier configs, system config, and adjust capacity", async () => {
  const adminDb = adminContext().firestore();
  const now = new Date(Date.now() - 1000);

  await assertSucceeds(
    adminDb.collection("servers").doc("srv_us_west_1").set({
      name: "US-WEST-RTX4090-01",
      region: "US-West",
      gpuModel: "NVIDIA RTX 4090",
      tier: "ULTRA",
      status: "ONLINE",
      maxCapacity: 2,
      activeSessionsCount: 0,
      avgSessionSeconds: 60,
      publicVisible: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    adminDb.collection("tier_configs").doc("ULTRA").set({
      tierId: "ULTRA",
      label: "CloudPlay Ultra",
      priorityWeight: 100,
      maxSessionMinutes: 360,
      allowedServerTiers: "STANDARD,PRO,ULTRA",
      description: "Highest queue priority and 4K HDR servers",
      publicVisible: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    adminDb.collection("system_config").doc("queue_settings").set({
      gracePeriodSeconds: 60,
      heartbeatIntervalSeconds: 10,
      agingBoostPerMinute: 5,
      autoAllocateEnabled: true,
      publicVisible: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    adminDb.collection("servers").doc("srv_us_west_1").update({
      maxCapacity: 6,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("User profile isolation and membership tier updates", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 1000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      gamerTag: "AlicePlayer",
      membershipTier: "FREE",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Bob cannot read or update Alice's profile
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      membershipTier: "ULTRA",
      updatedAt: now,
    })
  );

  // Alice can upgrade tier, cannot mutate userId/createdAt
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      membershipTier: "PRO",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      userId: BOB_UID,
      updatedAt: now,
    })
  );
});

test("Queue anti-manipulation: rejects forged priorityWeight, ghost fields, and cross-user tampering", async () => {
  const adminDb = adminContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 1000);

  await adminDb.collection("tier_configs").doc("FREE").set({
    tierId: "FREE",
    label: "Free",
    priorityWeight: 10,
    maxSessionMinutes: 30,
    allowedServerTiers: "STANDARD",
    description: "Standard queue",
    publicVisible: true,
    createdAt: now,
    updatedAt: now,
  });

  // Forged priorityWeight (999 instead of 10) must fail
  await assertFails(
    aliceDb.collection("queue_tickets").doc("t_forged").set({
      userId: ALICE_UID,
      gamerTag: "Alice",
      gameId: "cyber_drift",
      gameTitle: "Cyber Drift",
      membershipTier: "FREE",
      priorityWeight: 999,
      status: "WAITING",
      activeQueue: true,
      gracePeriodSeconds: 60,
      lastHeartbeatAt: now,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Ghost field / @DocumentId "id" field must fail
  await assertFails(
    aliceDb.collection("queue_tickets").doc("t_ghost").set({
      id: "t_ghost",
      userId: ALICE_UID,
      gamerTag: "Alice",
      gameId: "cyber_drift",
      gameTitle: "Cyber Drift",
      membershipTier: "FREE",
      priorityWeight: 10,
      status: "WAITING",
      activeQueue: true,
      gracePeriodSeconds: 60,
      lastHeartbeatAt: now,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Valid create succeeds
  await assertSucceeds(
    aliceDb.collection("queue_tickets").doc("t_alice").set({
      userId: ALICE_UID,
      gamerTag: "Alice",
      gameId: "cyber_drift",
      gameTitle: "Cyber Drift",
      membershipTier: "FREE",
      priorityWeight: 10,
      status: "WAITING",
      activeQueue: true,
      gracePeriodSeconds: 60,
      lastHeartbeatAt: now,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Bob cannot cancel or evict Alice's fresh ticket
  await assertFails(
    bobDb.collection("queue_tickets").doc("t_alice").update({
      status: "CANCELLED",
      activeQueue: false,
      updatedAt: now,
    })
  );
  await assertFails(
    bobDb.collection("queue_tickets").doc("t_alice").update({
      status: "EXPIRED",
      activeQueue: false,
      updatedAt: now,
    })
  );

  // Alice can cancel her own ticket
  await assertSucceeds(
    aliceDb.collection("queue_tickets").doc("t_alice").update({
      status: "CANCELLED",
      activeQueue: false,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Grace-period eviction succeeds only after gracePeriodSeconds elapses", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const staleTime = new Date(Date.now() - 120000); // 120s ago

  await assertSucceeds(
    aliceDb.collection("queue_tickets").doc("t_stale").set({
      userId: ALICE_UID,
      gamerTag: "Alice",
      gameId: "cyber_drift",
      gameTitle: "Cyber Drift",
      membershipTier: "FREE",
      priorityWeight: 10,
      status: "WAITING",
      activeQueue: true,
      gracePeriodSeconds: 45,
      lastHeartbeatAt: staleTime,
      createdAt: staleTime,
      updatedAt: staleTime,
    })
  );

  await assertSucceeds(
    bobDb.collection("queue_tickets").doc("t_stale").update({
      status: "EXPIRED",
      activeQueue: false,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Query alignment: Kotlin-mirrored queries succeed, unfiltered list queries fail", async () => {
  const adminDb = adminContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 1000);

  await adminDb.collection("servers").doc("srv_1").set({
    name: "EU-CENTRAL-01",
    region: "EU-Central",
    gpuModel: "RTX 4090",
    tier: "STANDARD",
    status: "ONLINE",
    maxCapacity: 2,
    activeSessionsCount: 0,
    avgSessionSeconds: 60,
    publicVisible: true,
    createdAt: now,
    updatedAt: now,
  });

  // Filtered queries match Kotlin repositories
  await assertSucceeds(aliceDb.collection("servers").where("publicVisible", "==", true).get());
  await assertSucceeds(aliceDb.collection("queue_tickets").where("activeQueue", "==", true).get());
  await assertSucceeds(aliceDb.collection("queue_tickets").where("userId", "==", ALICE_UID).get());
  await assertSucceeds(aliceDb.collection("sessions").where("userId", "==", ALICE_UID).get());

  // Unfiltered queries by non-admin must fail
  await assertFails(aliceDb.collection("servers").get());
  await assertFails(aliceDb.collection("queue_tickets").get());
  await assertFails(aliceDb.collection("sessions").get());

  // Non-admin can increment server activeSessionsCount by 1 when starting session, but cannot change maxCapacity
  await assertSucceeds(
    aliceDb.collection("servers").doc("srv_1").update({
      activeSessionsCount: 1,
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    aliceDb.collection("servers").doc("srv_1").update({
      maxCapacity: 20,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});
