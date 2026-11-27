const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const CREATOR_UID = "creator_fahmi_uid";
const CREATOR_EMAIL = "muhamadfahmi3240@gmail.com";
const STRANGER_UID = "stranger_999";
const STRANGER_EMAIL = "orang.asing@gmail.com";
const STAF_UID = "staf_tkj_101";
const STAF_EMAIL = "staf.tkj@smk.sch.id";
const LEGACY_UID = "legacy_tkj_202";
const LEGACY_EMAIL = "legacy.tkj@smk.sch.id";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

async function seedLabAndUsers() {
  const now = new Date(Date.now() - 5000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("labs").doc("TKJ1").set({
      code: "TKJ1",
      name: "Lab TKJ 1",
      majorId: "MAJOR_TKJ",
      majorCode: "TKJ",
      isSharedRoom: false,
      capacity: 36,
      isActive: true,
    });
    await db.collection("labs").doc("TKR1").set({
      code: "TKR1",
      name: "Lab TKR 1",
      majorId: "MAJOR_TKR",
      majorCode: "TKR",
      isSharedRoom: false,
      capacity: 30,
      isActive: true,
    });
    await db.collection("assets").doc("asset_tkj_1").set({
      labId: "TKJ1",
      majorId: "MAJOR_TKJ",
      majorCode: "TKJ",
      code: "PC-01",
      name: "PC Praktik",
      condition: "GOOD",
      status: "AVAILABLE",
      totalStock: 10,
      availableStock: 10,
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("assets").doc("asset_tkr_1").set({
      labId: "TKR1",
      majorId: "MAJOR_TKR",
      majorCode: "TKR",
      code: "ENG-01",
      name: "Engine Stand",
      condition: "GOOD",
      status: "AVAILABLE",
      totalStock: 4,
      availableStock: 4,
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("users").doc(CREATOR_UID).set({
      email: CREATOR_EMAIL,
      name: "Creator Web",
      role: "creator_web",
      status: "ACTIVE",
      assignedMajorId: "ALL",
      assignedMajorCode: "ALL",
      assignedLabIds: ["ALL"],
      banned: false,
      isSystemOwner: true,
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("users").doc(STAF_UID).set({
      email: STAF_EMAIL,
      name: "Staf TKJ 1",
      role: "staf_lab",
      status: "ACTIVE",
      assignedMajorId: "MAJOR_TKJ",
      assignedMajorCode: "TKJ",
      assignedLabIds: ["TKJ1"],
      banned: false,
      isSystemOwner: false,
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("users").doc(LEGACY_UID).set({
      email: LEGACY_EMAIL,
      name: "Legacy Staf TKJ",
      role: "staf_lab",
      assignedMajorId: "MAJOR_TKJ",
      assignedMajorCode: "TKJ",
      assignedLabIds: ["TKJ1"],
      banned: false,
      isSystemOwner: false,
      createdAt: now,
      updatedAt: now,
    });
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

test("Unauthenticated user: denied across all protected collections", async () => {
  await seedLabAndUsers();
  const db = testEnv.unauthenticatedContext().firestore();
  await assertFails(db.collection("users").get());
  await assertFails(db.collection("labs").get());
  await assertFails(db.collection("assets").get());
  await assertFails(db.collection("user_invitations").get());
  await assertFails(db.collection("access_requests").get());
});

test("Stranger self-registration: cannot assign staf_lab or ACTIVE or labs or >24h window", async () => {
  await seedLabAndUsers();
  const db = testEnv
    .authenticatedContext(STRANGER_UID, {
      email: STRANGER_EMAIL,
      email_verified: true,
    })
    .firestore();
  const now = new Date(Date.now() - 1000);
  const nowMs = Date.now();

  // Attempt role privilege escalation to staf_lab + ACTIVE
  await assertFails(
    db.collection("users").doc(STRANGER_UID).set({
      email: STRANGER_EMAIL,
      name: "Attacker",
      role: "staf_lab",
      status: "ACTIVE",
      assignedMajorId: "MAJOR_TKJ",
      assignedMajorCode: "TKJ",
      assignedLabIds: ["TKJ1"],
      banned: false,
      isSystemOwner: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Attempt pending stub with pre-populated lab scope
  await assertFails(
    db.collection("users").doc(STRANGER_UID).set({
      email: STRANGER_EMAIL,
      name: "Attacker",
      role: "pending",
      status: "PENDING_APPROVAL",
      requestedAtMs: nowMs,
      expiresAtMs: nowMs + 86400000,
      assignedMajorId: "",
      assignedMajorCode: "",
      assignedLabIds: ["TKJ1"],
      banned: false,
      isSystemOwner: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Attempt access_requests with > 24h expiry window
  await assertFails(
    db.collection("access_requests").doc(STRANGER_UID).set({
      uid: STRANGER_UID,
      email: STRANGER_EMAIL,
      displayName: "Attacker",
      photoUrl: "",
      status: "PENDING",
      requestedAtMs: nowMs,
      expiresAtMs: nowMs + 86400000 * 7,
      decidedByUid: "",
      decidedByName: "",
      rejectionReason: "",
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("Stranger 24h queue: valid locked PENDING_APPROVAL creation succeeds, but all operational reads/writes are blocked", async () => {
  await seedLabAndUsers();
  const db = testEnv
    .authenticatedContext(STRANGER_UID, {
      email: STRANGER_EMAIL,
      email_verified: true,
    })
    .firestore();
  const now = new Date(Date.now() - 1000);
  const nowMs = Date.now();
  const expiresAtMs = nowMs + 86400000;

  // Exact Kotlin AuthRepository batch payload
  const batch = db.batch();
  batch.set(db.collection("users").doc(STRANGER_UID), {
    email: STRANGER_EMAIL,
    name: "Pemohon Akses",
    role: "pending",
    status: "PENDING_APPROVAL",
    requestedAtMs: nowMs,
    expiresAtMs,
    assignedMajorId: "",
    assignedMajorCode: "",
    assignedLabIds: [],
    phone: "",
    position: "",
    nipNim: "",
    username: "",
    address: "",
    avatarBase64: "",
    banned: false,
    isSystemOwner: false,
    createdAt: now,
    updatedAt: now,
  });
  batch.set(db.collection("access_requests").doc(STRANGER_UID), {
    uid: STRANGER_UID,
    email: STRANGER_EMAIL,
    displayName: "Pemohon Akses",
    photoUrl: "",
    status: "PENDING",
    requestedAtMs: nowMs,
    expiresAtMs,
    decidedByUid: "",
    decidedByName: "",
    rejectionReason: "",
    createdAt: now,
    updatedAt: now,
  });
  await assertSucceeds(batch.commit());

  // Allowed: get own user stub & own access request
  await assertSucceeds(db.collection("users").doc(STRANGER_UID).get());
  await assertSucceeds(db.collection("access_requests").doc(STRANGER_UID).get());

  // Denied: listing users, reading labs, reading assets, listing access_requests, reading invitations
  await assertFails(db.collection("users").get());
  await assertFails(db.collection("labs").get());
  await assertFails(db.collection("assets").doc("asset_tkj_1").get());
  await assertFails(db.collection("access_requests").get());
  await assertFails(db.collection("user_invitations").get());

  // Denied: self-escalating or self-updating user stub or access_requests
  await assertFails(
    db.collection("users").doc(STRANGER_UID).update({
      status: "ACTIVE",
      role: "staf_lab",
    })
  );
  await assertFails(
    db.collection("users").doc(STRANGER_UID).update({
      name: "Bypass Name",
    })
  );
  await assertFails(
    db.collection("access_requests").doc(STRANGER_UID).update({
      status: "APPROVED",
    })
  );
  // Denied: registering FCM tokens while pending
  await assertFails(
    db
      .collection("users")
      .doc(STRANGER_UID)
      .collection("fcmTokens")
      .doc("tok_1")
      .set({
        token: "a_valid_fcm_token_string_with_enough_length_12345",
        platform: "android",
        topics: [],
      })
  );
});

test("Email spoofing test: unverified Creator email is denied privileged operations", async () => {
  await seedLabAndUsers();
  const spoofDb = testEnv
    .authenticatedContext("spoof_uid", {
      email: CREATOR_EMAIL,
      email_verified: false,
    })
    .firestore();

  await assertFails(spoofDb.collection("access_requests").get());
  await assertFails(spoofDb.collection("user_invitations").get());
  await assertFails(spoofDb.collection("labs").get());
  await assertFails(
    spoofDb.collection("user_invitations").doc("inv_spoof").set({
      email: "target@smk.sch.id",
      role: "staf_lab",
      assignedMajorId: "MAJOR_TKJ",
      assignedMajorCode: "TKJ",
      assignedLabIds: ["TKJ1"],
      positionHint: "",
      status: "INVITED",
      invitedByUid: "spoof_uid",
      invitedByName: "Spoof",
      inviteUrl: "https://simlab.vercel.app/invite?inviteId=inv_spoof",
      claimedUid: "",
      expiresAtMs: Date.now() + 86400000,
    })
  );
});

test("Verified Permanent Creator: can manage invitations and read access requests", async () => {
  await seedLabAndUsers();
  const creatorDb = testEnv
    .authenticatedContext(CREATOR_UID, {
      email: CREATOR_EMAIL,
      email_verified: true,
    })
    .firestore();
  const now = new Date(Date.now() - 1000);
  const expiresAtMs = Date.now() + 7 * 86400000;

  await assertSucceeds(creatorDb.collection("access_requests").get());
  await assertSucceeds(creatorDb.collection("user_invitations").get());

  // Create invite mirroring UserRepository.createInvitationAndSendLink
  await assertSucceeds(
    creatorDb.collection("user_invitations").doc("inv_tkj_1").set({
      email: "guru.baru@smk.sch.id",
      role: "staf_lab",
      assignedMajorId: "MAJOR_TKJ",
      assignedMajorCode: "TKJ",
      assignedLabIds: ["TKJ1"],
      positionHint: "Teknisi Lab",
      status: "INVITED",
      invitedByUid: CREATOR_UID,
      invitedByName: "Creator Web",
      inviteUrl: "https://simlab.vercel.app/invite?inviteId=inv_tkj_1&email=guru.baru%40smk.sch.id",
      claimedUid: "",
      expiresAtMs,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Query active invites mirroring UserRepository
  await assertSucceeds(
    creatorDb
      .collection("user_invitations")
      .where("email", "==", "guru.baru@smk.sch.id")
      .where("status", "==", "INVITED")
      .get()
  );

  // Revoke invite mirroring UserRepository.revokeInvitation
  await assertSucceeds(
    creatorDb.collection("user_invitations").doc("inv_tkj_1").update({
      status: "REVOKED",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Active approved & legacy users: retain scoped lab access while blocked from privilege escalation", async () => {
  await seedLabAndUsers();
  const stafDb = testEnv
    .authenticatedContext(STAF_UID, {
      email: STAF_EMAIL,
      email_verified: true,
    })
    .firestore();

  // Allowed: read/update asset in assigned TKJ1 lab + read own profile + update profile fields
  await assertSucceeds(stafDb.collection("assets").doc("asset_tkj_1").get());
  await assertSucceeds(
    stafDb.collection("users").doc(STAF_UID).update({
      name: "Staf TKJ Updated",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Denied: read cross-major TKR1 asset, escalate role, read invites/requests
  await assertFails(stafDb.collection("assets").doc("asset_tkr_1").get());
  await assertFails(
    stafDb.collection("users").doc(STAF_UID).update({
      role: "creator_web",
    })
  );
  await assertFails(stafDb.collection("access_requests").get());
  await assertFails(stafDb.collection("user_invitations").get());

  // Legacy user without status field keeps valid scoped access
  const legacyDb = testEnv
    .authenticatedContext(LEGACY_UID, {
      email: LEGACY_EMAIL,
      email_verified: true,
    })
    .firestore();
  await assertSucceeds(legacyDb.collection("labs").get());
  await assertSucceeds(legacyDb.collection("assets").doc("asset_tkj_1").get());
  await assertFails(legacyDb.collection("assets").doc("asset_tkr_1").get());
});

test("Security subcollections: user can manage own login_history and sessions but is isolated from other users", async () => {
  await seedLabAndUsers();
  const stafDb = testEnv
    .authenticatedContext(STAF_UID, {
      email: STAF_EMAIL,
      email_verified: true,
    })
    .firestore();
  const creatorDb = testEnv
    .authenticatedContext(CREATOR_UID, {
      email: CREATOR_EMAIL,
      email_verified: true,
    })
    .firestore();
  const nowMs = Date.now();

  await assertSucceeds(
    stafDb.collection("users").doc(STAF_UID).update({
      lastLoginAtMs: nowMs,
      lastLoginDevice: "Pixel 8",
    })
  );

  await assertSucceeds(
    stafDb
      .collection("users")
      .doc(STAF_UID)
      .collection("login_history")
      .doc("hist_1")
      .set({
        sessionId: "sess-abc-123",
        deviceName: "Pixel 8",
        osVersion: "Android 15",
        appVersion: "1.0.0",
        provider: "Google",
        timestampMs: nowMs,
      })
  );

  await assertSucceeds(
    stafDb
      .collection("users")
      .doc(STAF_UID)
      .collection("sessions")
      .doc("sess-abc-123")
      .set({
        sessionId: "sess-abc-123",
        deviceName: "Pixel 8",
        osVersion: "Android 15",
        appVersion: "1.0.0",
        lastActiveMs: nowMs,
        isActive: true,
      })
  );

  // Cross-user isolation: staf cannot read or delete creator's sessions or login history
  await assertFails(
    stafDb.collection("users").doc(CREATOR_UID).collection("sessions").get()
  );
  await assertFails(
    stafDb.collection("users").doc(CREATOR_UID).collection("login_history").get()
  );
  // Owner can delete own session
  await assertSucceeds(
    stafDb.collection("users").doc(STAF_UID).collection("sessions").doc("sess-abc-123").delete()
  );
  // Creator cannot write arbitrary sessions into another user's subcollection
  await assertFails(
    creatorDb
      .collection("users")
      .doc(STAF_UID)
      .collection("sessions")
      .doc("sess-hijack")
      .set({
        sessionId: "sess-hijack",
        deviceName: "Spoof",
        osVersion: "Android 15",
        appVersion: "1.0.0",
        lastActiveMs: nowMs,
        isActive: true,
      })
  );
});

test("System General Info: readable for branding/info, writable only by Permanent Creator", async () => {
  await seedLabAndUsers();
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const stafDb = testEnv
    .authenticatedContext(STAF_UID, {
      email: STAF_EMAIL,
      email_verified: true,
    })
    .firestore();
  const creatorDb = testEnv
    .authenticatedContext(CREATOR_UID, {
      email: CREATOR_EMAIL,
      email_verified: true,
    })
    .firestore();

  await assertSucceeds(
    creatorDb.collection("system_config").doc("general_info").set({
      schoolName: "SMK Muhammadiyah 2 Cileungsi",
      appTitle: "SIMLAB",
      npsn: "20232445",
      schoolAddress: "Jl. Raya Cileungsi",
      city: "Bogor",
      schoolPhone: "021-123456",
      schoolEmail: "info@smkm2.sch.id",
      principalName: "Kepala Sekolah",
      academicYear: "2026/2027",
      semester: "Ganjil",
      timeZoneId: "Asia/Jakarta",
    })
  );

  await assertSucceeds(unauthDb.collection("system_config").doc("general_info").get());
  await assertSucceeds(stafDb.collection("system_config").doc("general_info").get());
  await assertFails(
    stafDb.collection("system_config").doc("general_info").set({
      schoolName: "Hacked School",
      timeZoneId: "Asia/Jakarta",
    })
  );
});

