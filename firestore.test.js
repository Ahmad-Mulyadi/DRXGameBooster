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

test("Unauthenticated user cannot read or write /users or /premium_orders", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 1000);

  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      email: "alice@gmail.com",
      displayName: "Alice",
      tier: "FREE",
      premiumUnlocked: false,
      permanent: false,
      unlockSource: "NONE",
      activePlanLabel: "Free Tier",
      expiryEpochMs: 0,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("premium_orders").get());
});

test("Authenticated Google user can create FREE account and upgrade to PRO_MONTHLY, isolated from other users", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "alice@gmail.com",
    email_verified: true,
  }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, {
    email: "bob@gmail.com",
    email_verified: true,
  }).firestore();
  const created = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      email: "alice@gmail.com",
      displayName: "Alice Gamer",
      tier: "FREE",
      premiumUnlocked: false,
      permanent: false,
      unlockSource: "NONE",
      activePlanLabel: "Free Tier",
      expiryEpochMs: 0,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Cross-user read & write denied
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      tier: "PRO_MONTHLY",
      premiumUnlocked: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Valid purchase upgrade for Alice
  const updated = new Date(Date.now() - 1000);
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      tier: "PRO_MONTHLY",
      premiumUnlocked: true,
      permanent: false,
      unlockSource: "GOOGLE_PLAY_PASS",
      activePlanLabel: "DRX Pro Monthly",
      expiryEpochMs: Date.now() + 30 * 86400 * 1000,
      updatedAt: updated,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("premium_orders").doc("order_101").set({
      userId: ALICE_UID,
      orderRef: "DRX-ORD-101",
      planId: "PRO_MONTHLY",
      unlockMethod: "GOOGLE_PLAY_PASS",
      amountLabel: "Rp 29.000 / mo",
      status: "COMPLETED",
      createdAt: updated,
      updatedAt: updated,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("premium_orders").get()
  );

  // Immutable order cannot be updated or deleted
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("premium_orders").doc("order_101").update({
      status: "VERIFIED",
      updatedAt: updated,
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("premium_orders").doc("order_101").delete()
  );
});

test("Clients cannot self-grant PERMANENT_VIP, inject extra keys, or tamper timestamps", async () => {
  const now = new Date(Date.now() - 1000);
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "alice@example.com",
    email_verified: true,
  }).firestore();

  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      email: "alice@example.com",
      displayName: "Alice",
      tier: "PERMANENT_VIP",
      premiumUnlocked: true,
      permanent: true,
      unlockSource: "VIP_EMAIL",
      activePlanLabel: "DRX Permanent VIP",
      expiryEpochMs: 0,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("premium_orders").doc("vip_grant_1").set({
      userId: ALICE_UID,
      orderRef: "VIP-PERMANENT",
      planId: "PERMANENT_VIP",
      unlockMethod: "VIP_EMAIL",
      amountLabel: "VIP Permanent",
      status: "VERIFIED",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).set({
      id: ALICE_UID, // Forbidden @DocumentId key
      userId: ALICE_UID,
      email: "alice@example.com",
      displayName: "Alice",
      tier: "FREE",
      premiumUnlocked: false,
      permanent: false,
      unlockSource: "NONE",
      activePlanLabel: "Free Tier",
      expiryEpochMs: 0,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Future timestamp tampering fails
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      email: "alice@example.com",
      displayName: "Alice",
      tier: "FREE",
      premiumUnlocked: false,
      permanent: false,
      unlockSource: "NONE",
      activePlanLabel: "Free Tier",
      expiryEpochMs: 0,
      createdAt: new Date(Date.now() + 60000),
      updatedAt: now,
    })
  );
});

test("Clients cannot self-grant ADMIN or bypass SPECIAL_ACCOUNT policy restrictions", async () => {
  const now = new Date(Date.now() - 1000);
  const specialUid = "special_uid_789";

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("account_policies").doc(specialUid).set({
      userId: specialUid,
      role: "SPECIAL_ACCOUNT",
      specialPolicyRestricted: true,
      tier: "FREE",
      premiumUnlocked: false,
    });
  });

  const specialDb = testEnv.authenticatedContext(specialUid, {
    email: "special@example.com",
    email_verified: true,
  }).firestore();

  // Client cannot write account_policies or admins directly
  await assertFails(
    specialDb.collection("account_policies").doc(specialUid).set({
      specialPolicyRestricted: false,
    })
  );
  await assertFails(
    specialDb.collection("admins").doc(specialUid).set({
      role: "ADMIN",
    })
  );

  // SPECIAL_ACCOUNT cannot create a paid/premium user doc
  await assertFails(
    specialDb.collection("users").doc(specialUid).set({
      userId: specialUid,
      email: "special@example.com",
      displayName: "Special User",
      tier: "PRO_MONTHLY",
      premiumUnlocked: true,
      permanent: false,
      unlockSource: "GOOGLE_PLAY_PASS",
      activePlanLabel: "DRX Pro Monthly",
      expiryEpochMs: Date.now() + 86400000,
      createdAt: now,
      updatedAt: now,
    })
  );

  // SPECIAL_ACCOUNT can read its policy & maintain FREE tier
  await assertSucceeds(specialDb.collection("account_policies").doc(specialUid).get());
  await assertSucceeds(
    specialDb.collection("users").doc(specialUid).set({
      userId: specialUid,
      email: "special@example.com",
      displayName: "Special User",
      tier: "FREE",
      premiumUnlocked: false,
      permanent: false,
      unlockSource: "NONE",
      activePlanLabel: "Free Tier",
      expiryEpochMs: 0,
      createdAt: now,
      updatedAt: now,
    })
  );
});

