const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, describe, before, after, beforeEach } = require("node:test");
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
  await assertSucceeds(
    creatorDb.collection("system_config").doc("branding").set({
      schoolLogoBase64: "iVBORw0KGgo=",
    })
  );
  await assertSucceeds(unauthDb.collection("system_config").doc("branding").get());
  await assertFails(unauthDb.collection("system_config").doc("general_info").get());
  await assertSucceeds(stafDb.collection("system_config").doc("general_info").get());
  await assertFails(
    stafDb.collection("system_config").doc("general_info").set({
      schoolName: "Hacked School",
      timeZoneId: "Asia/Jakarta",
    })
  );
});

test("Stock Opname: staf scoped to assigned lab can create/check/finalize, finalized session is immutable, cross-lab denied", async () => {
  await seedLabAndUsers();
  const stafDb = testEnv
    .authenticatedContext(STAF_UID, {
      email: STAF_EMAIL,
      email_verified: true,
    })
    .firestore();

  const sessionRef = stafDb.collection("stock_opname_sessions").doc("opn_tkj1");
  await assertSucceeds(
    sessionRef.set({
      labId: "TKJ1",
      labName: "Lab TKJ 1",
      title: "Opname Semester Ganjil",
      status: "DRAFT",
      totalItems: 1,
      checkedItems: 0,
      discrepancyItems: 0,
      createdBy: STAF_UID,
    })
  );

  // Cross-lab creation denied for TKJ staff
  await assertFails(
    stafDb.collection("stock_opname_sessions").doc("opn_tkr1").set({
      labId: "TKR1",
      labName: "Lab TKR 1",
      title: "Opname TKR Illegal",
      status: "DRAFT",
      totalItems: 1,
      checkedItems: 0,
      discrepancyItems: 0,
      createdBy: STAF_UID,
    })
  );

  const itemRef = sessionRef.collection("items").doc("asset_tkj_1");
  await assertSucceeds(
    itemRef.set({
      sessionId: "opn_tkj1",
      assetId: "asset_tkj_1",
      labId: "TKJ1",
      physicalGoodCount: 8,
      physicalMinorCount: 1,
      physicalHeavyCount: 1,
      physicalLostCount: 0,
      checkStatus: "ADJUSTED",
    })
  );

  // Finalize session
  await assertSucceeds(
    sessionRef.update({
      status: "FINALIZED",
      checkedItems: 1,
      discrepancyItems: 1,
    })
  );

  // Mutating finalized session or items must fail
  await assertFails(
    sessionRef.update({
      title: "Tampered Title",
    })
  );
  await assertFails(
    itemRef.update({
      physicalGoodCount: 99,
    })
  );
  await assertFails(sessionRef.delete());
});

test("Maintenance Tasks: enforces lab scope and requires unit labels when scopeType is SPECIFIC_UNITS", async () => {
  await seedLabAndUsers();
  const stafDb = testEnv
    .authenticatedContext(STAF_UID, {
      email: STAF_EMAIL,
      email_verified: true,
    })
    .firestore();
  const nowMs = Date.now() + 86400000;

  // SPECIFIC_UNITS without targetUnitLabels must fail
  await assertFails(
    stafDb.collection("maintenance_tasks").doc("maint_invalid").set({
      labId: "TKJ1",
      title: "Maintenance PC-01",
      scopeType: "SPECIFIC_UNITS",
      targetUnitLabels: [],
      status: "SCHEDULED",
      scheduledAtMs: nowMs,
      intervalDays: 30,
      recurring: true,
      createdBy: STAF_UID,
    })
  );

  // Valid SPECIFIC_UNITS in own lab succeeds
  await assertSucceeds(
    stafDb.collection("maintenance_tasks").doc("maint_valid_pc").set({
      labId: "TKJ1",
      title: "Thermal Paste PC-01 & PC-02",
      scopeType: "SPECIFIC_UNITS",
      targetUnitLabels: ["PC-01", "PC-02"],
      status: "SCHEDULED",
      scheduledAtMs: nowMs,
      intervalDays: 90,
      recurring: true,
      createdBy: STAF_UID,
    })
  );

  // Cross-lab maintenance task denied
  await assertFails(
    stafDb.collection("maintenance_tasks").doc("maint_cross_lab").set({
      labId: "TKR1",
      title: "Maintenance Engine Stand",
      scopeType: "ALL_UNITS",
      targetUnitLabels: [],
      status: "SCHEDULED",
      scheduledAtMs: nowMs,
      intervalDays: 30,
      recurring: false,
      createdBy: STAF_UID,
    })
  );
});

test("Workstations, Consumables, Consumable Logs, and Shift Logs enforce lab scope and ledger immutability", async () => {
  await seedLabAndUsers();
  const stafDb = testEnv
    .authenticatedContext(STAF_UID, {
      email: STAF_EMAIL,
      email_verified: true,
    })
    .firestore();
  const now = new Date(Date.now() - 1000);

  // 1. WorkstationUnit in own lab succeeds; cross-lab denied
  await assertSucceeds(
    stafDb.collection("asset_workstations").doc("ws_pc01").set({
      assetId: "asset_tkj_1",
      assetCode: "PC-TKJ1-01",
      assetName: "PC Praktik",
      labId: "TKJ1",
      majorId: "MAJOR_TKJ",
      majorCode: "TKJ",
      unitLabel: "PC-01",
      serialNumber: "SN-001",
      specsSummary: "i5 / 16GB / SSD 512GB",
      condition: "GOOD",
      notes: "Normal",
      lastMaintenanceAtMs: Date.now() - 10000,
      createdBy: STAF_UID,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    stafDb.collection("asset_workstations").doc("ws_tkr01").set({
      assetId: "asset_tkr_1",
      assetName: "Engine Stand",
      labId: "TKR1",
      unitLabel: "UNIT-01",
      condition: "GOOD",
      createdBy: STAF_UID,
      createdAt: now,
      updatedAt: now,
    })
  );

  // 2. Consumables + Consumable Logs (logs are immutable after create)
  await assertSucceeds(
    stafDb.collection("consumables").doc("cons_utp_1").set({
      labId: "TKJ1",
      majorId: "MAJOR_TKJ",
      majorCode: "TKJ",
      code: "UTP-CAT6",
      name: "Kabel UTP Cat6",
      category: "Jaringan",
      unit: "meter",
      currentStock: 100,
      minStock: 25,
      notes: "Stok semester genap",
      createdBy: STAF_UID,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    stafDb.collection("consumable_logs").doc("clog_1").set({
      consumableId: "cons_utp_1",
      consumableName: "Kabel UTP Cat6",
      labId: "TKJ1",
      majorId: "MAJOR_TKJ",
      majorCode: "TKJ",
      txType: "OUT",
      quantity: 10,
      beforeStock: 100,
      afterStock: 90,
      purposeOrSource: "Praktikum Crimping XI TKJ",
      actorId: STAF_UID,
      actorName: "Staf TKJ 1",
      createdAt: now,
    })
  );
  await assertFails(
    stafDb.collection("consumable_logs").doc("clog_1").update({
      quantity: 999,
    })
  );

  // 3. Lab Shift Logs
  await assertSucceeds(
    stafDb.collection("lab_shift_logs").doc("shift_1").set({
      labId: "TKJ1",
      labName: "Lab TKJ 1",
      majorId: "MAJOR_TKJ",
      majorCode: "TKJ",
      dateString: "2026-11-28",
      shiftPeriod: "MORNING",
      powerOk: true,
      networkOk: true,
      acOk: true,
      cleanlinessOk: true,
      securityLockOk: true,
      summaryNotes: "Semua workstation normal selama praktikum pagi.",
      handoverNotes: "Lanjutkan pengecekan PC-14 di shift siang.",
      createdBy: STAF_UID,
      createdByName: "Staf TKJ 1",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    stafDb.collection("lab_shift_logs").doc("shift_tkr").set({
      labId: "TKR1",
      dateString: "2026-11-28",
      shiftPeriod: "MORNING",
      powerOk: true,
      networkOk: true,
      acOk: true,
      cleanlinessOk: true,
      securityLockOk: true,
      summaryNotes: "Cross-lab forbidden",
      createdBy: STAF_UID,
      createdByName: "Staf TKJ 1",
    })
  );
});

test("Global Announcements: writable only by Permanent Creator, active announcements readable by approved users", async () => {
  await seedLabAndUsers();
  const creatorDb = testEnv
    .authenticatedContext(CREATOR_UID, {
      email: CREATOR_EMAIL,
      email_verified: true,
    })
    .firestore();
  const stafDb = testEnv
    .authenticatedContext(STAF_UID, {
      email: STAF_EMAIL,
      email_verified: true,
    })
    .firestore();
  const now = new Date(Date.now() - 1000);

  await assertSucceeds(
    creatorDb.collection("global_announcements").doc("ann_active").set({
      title: "Stock Opname Akhir Semester",
      message: "Harap seluruh staf lab menyelesaikan pengecekan fisik sebelum Jumat.",
      priority: "URGENT",
      targetScope: "ALL",
      targetId: "",
      targetLabel: "Semua Pengguna",
      isPinned: true,
      isActive: true,
      expiresAtMs: Date.now() + 86400000 * 5,
      createdBy: CREATOR_UID,
      createdByName: "Creator Web",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    creatorDb.collection("global_announcements").doc("ann_draft").set({
      title: "Draft Internal",
      message: "Belum dirilis",
      priority: "INFO",
      targetScope: "ALL",
      isPinned: false,
      isActive: false,
      expiresAtMs: 0,
      createdBy: CREATOR_UID,
      createdByName: "Creator Web",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Approved staff can query active announcements and get active announcement
  await assertSucceeds(
    stafDb.collection("global_announcements").where("isActive", "==", true).get()
  );
  await assertSucceeds(stafDb.collection("global_announcements").doc("ann_active").get());

  // Approved staff cannot read inactive drafts or write announcements
  await assertFails(stafDb.collection("global_announcements").doc("ann_draft").get());
  await assertFails(
    stafDb.collection("global_announcements").doc("ann_spoof").set({
      title: "Fake Broadcast",
      message: "Unauthorized",
      priority: "URGENT",
      targetScope: "ALL",
      isPinned: true,
      isActive: true,
      expiresAtMs: 0,
      createdBy: STAF_UID,
      createdByName: "Staf TKJ 1",
    })
  );
});

test("System Policies (Creator Web): operational_policy, numbering_qr_policy, maintenance_mode, report_signatory enforce schema and Creator-only writes", async () => {
  await seedLabAndUsers();
  const creatorDb = testEnv
    .authenticatedContext(CREATOR_UID, {
      email: CREATOR_EMAIL,
      email_verified: true,
    })
    .firestore();
  const stafDb = testEnv
    .authenticatedContext(STAF_UID, {
      email: STAF_EMAIL,
      email_verified: true,
    })
    .firestore();

  // Valid operational_policy write by Creator succeeds
  await assertSucceeds(
    creatorDb.collection("system_config").doc("operational_policy").set({
      maxLoanDurationDays: 14,
      requireApprovalForLoans: true,
      autoApproveSameDayLoans: true,
      defaultConsumableMinStock: 10,
      holidays: [{ dateIso: "2026-12-25", label: "Hari Raya Natal" }],
      updatedBy: CREATOR_UID,
      updatedByName: "Creator Web",
    })
  );
  // Invalid operational_policy (duration > 30) fails
  await assertFails(
    creatorDb.collection("system_config").doc("operational_policy").set({
      maxLoanDurationDays: 99,
      requireApprovalForLoans: false,
      autoApproveSameDayLoans: false,
      defaultConsumableMinStock: 5,
      holidays: [],
    })
  );

  // Valid numbering_qr_policy succeeds; invalid preset fails
  await assertSucceeds(
    creatorDb.collection("system_config").doc("numbering_qr_policy").set({
      assetCodePrefix: "LAB",
      loanCodePrefix: "PNJ",
      bookingCodePrefix: "BKG",
      defaultQrPreset: "A4_3X8",
      showSchoolLogoOnQr: true,
      showConditionBadgeOnQr: true,
    })
  );
  await assertFails(
    creatorDb.collection("system_config").doc("numbering_qr_policy").set({
      assetCodePrefix: "TOOLONGPREFIX",
      loanCodePrefix: "PNJ",
      bookingCodePrefix: "BKG",
      defaultQrPreset: "INVALID",
      showSchoolLogoOnQr: false,
      showConditionBadgeOnQr: true,
    })
  );

  // Valid maintenance_mode succeeds; non-creator cannot modify
  await assertSucceeds(
    creatorDb.collection("system_config").doc("maintenance_mode").set({
      enabled: true,
      readOnlyForNonCreator: true,
      title: "Sinkronisasi Semester",
      message: "Sedang pemeliharaan sebentar.",
      estimatedEndLabel: "15:30 WIB",
    })
  );
  await assertFails(
    stafDb.collection("system_config").doc("maintenance_mode").set({
      enabled: false,
      readOnlyForNonCreator: false,
      title: "Bypass",
      message: "Unauthorized",
    })
  );

  // Valid report_signatory succeeds; staff can read but cannot write
  await assertSucceeds(
    creatorDb.collection("system_config").doc("report_signatory").set({
      headOfLabName: "Budi Santoso, S.Kom",
      headOfLabNip: "198501012010011001",
      headOfLabTitle: "Kepala Lab TIK",
      signLocationCity: "Cileungsi, Kab. Bogor",
      stampImageBase64: "data:image/png;base64,iVBORw0KGgo=",
      includeSignatoryInPdf: true,
    })
  );
  await assertSucceeds(stafDb.collection("system_config").doc("report_signatory").get());
  await assertFails(
    stafDb.collection("system_config").doc("report_signatory").set({
      headOfLabName: "Palsu",
      includeSignatoryInPdf: true,
    })
  );
});

test("Audit V2 Hardening (S-01..S-06, T-02): field validators, maintenance lock, users list/avatar cap, per-lab audit, notif target lock", async () => {
  await seedLabAndUsers();
  const creatorDb = testEnv
    .authenticatedContext(CREATOR_UID, {
      email: CREATOR_EMAIL,
      email_verified: true,
    })
    .firestore();
  const stafDb = testEnv
    .authenticatedContext(STAF_UID, {
      email: STAF_EMAIL,
      email_verified: true,
    })
    .firestore();
  const now = new Date(Date.now() - 1000);

  // S-03: staf cannot list users or upload oversized avatar (> 60,000 chars); creator can list
  await assertFails(stafDb.collection("users").get());
  await assertSucceeds(creatorDb.collection("users").get());
  await assertFails(
    stafDb.collection("users").doc(STAF_UID).update({
      avatarBase64: "A".repeat(60001),
    })
  );
  await assertSucceeds(
    stafDb.collection("users").doc(STAF_UID).update({
      avatarBase64: "A".repeat(12000),
    })
  );

  // S-01: inconsistent asset breakdown rejected; consistent breakdown accepted
  await assertFails(
    stafDb.collection("assets").doc("bad_asset").set({
      labId: "TKJ1",
      code: "AST-TKJ1-999",
      name: "Router",
      condition: "GOOD",
      status: "AVAILABLE",
      totalStock: 10,
      availableStock: 10,
      goodCount: 9,
      minorDamageCount: 0,
      heavyDamageCount: 0,
      lostCount: 0,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    stafDb.collection("assets").doc("good_asset").set({
      labId: "TKJ1",
      code: "AST-TKJ1-998",
      name: "Router Mikrotik",
      condition: "GOOD",
      status: "AVAILABLE",
      totalStock: 10,
      availableStock: 10,
      goodCount: 10,
      minorDamageCount: 0,
      heavyDamageCount: 0,
      lostCount: 0,
      createdAt: now,
      updatedAt: now,
    })
  );

  // T-02: staf cannot spoof targetKeys cross-lab, targetUserIds, or creator_web actorRole
  await assertFails(
    stafDb.collection("lab_notifications").doc("notif_spoof").set({
      actorId: STAF_UID,
      actorName: "Staf TKJ 1",
      actorRole: "creator_web",
      action: "CREATE",
      entityType: "ASSET",
      entityTitle: "Spoof",
      summary: "Fake",
      labId: "TKJ1",
      topicKey: "LAB_TKR1_TKR",
      targetKeys: ["LAB_TKR1_TKR"],
      targetUserIds: [],
      createdAt: now,
    })
  );
  await assertFails(
    stafDb.collection("lab_notifications").doc("notif_uid_spoof").set({
      actorId: STAF_UID,
      actorName: "Staf TKJ 1",
      actorRole: "staf_lab",
      action: "CREATE",
      entityType: "ASSET",
      entityTitle: "Spoof",
      summary: "Fake",
      labId: "TKJ1",
      topicKey: "LAB_TKJ1_TKJ",
      targetKeys: ["LAB_TKJ1_TKJ"],
      targetUserIds: [CREATOR_UID],
      createdAt: now,
    })
  );
  await assertSucceeds(
    stafDb.collection("lab_notifications").doc("notif_ok").set({
      actorId: STAF_UID,
      actorName: "Staf TKJ 1",
      actorRole: "staf_lab",
      action: "CREATE",
      entityType: "ASSET",
      entityTitle: "Tambah Switch",
      summary: "Staf TKJ 1 menambah Switch",
      labId: "TKJ1",
      topicKey: "LAB_TKJ1_TKJ",
      targetKeys: ["LAB_TKJ1_TKJ", "SIMLAB_ALL_CREATOR"],
      targetUserIds: [],
      createdAt: now,
    })
  );

  // S-06: Staf TKJ1 can read TKJ1 logs (even created by Creator) but not TKR1 logs
  await assertSucceeds(
    creatorDb.collection("audit_logs").doc("log_tkj1").set({
      actorId: CREATOR_UID,
      actorName: "Creator Web",
      actorRole: "creator_web",
      action: "UPDATE_ASSET",
      entityType: "ASSET",
      labId: "TKJ1",
      details: "Creator edited TKJ1 asset",
      createdAt: now,
    })
  );
  await assertSucceeds(
    creatorDb.collection("audit_logs").doc("log_tkr1").set({
      actorId: CREATOR_UID,
      actorName: "Creator Web",
      actorRole: "creator_web",
      action: "UPDATE_ASSET",
      entityType: "ASSET",
      labId: "TKR1",
      details: "Creator edited TKR1 asset",
      createdAt: now,
    })
  );
  await assertSucceeds(stafDb.collection("audit_logs").doc("log_tkj1").get());
  await assertFails(stafDb.collection("audit_logs").doc("log_tkr1").get());
  await assertSucceeds(stafDb.collection("audit_logs").where("labId", "==", "TKJ1").get());
  await assertFails(
    stafDb.collection("audit_logs").doc("log_role_spoof").set({
      actorId: STAF_UID,
      actorName: "Staf TKJ 1",
      actorRole: "creator_web",
      action: "UPDATE_ASSET",
      entityType: "ASSET",
      labId: "TKJ1",
      details: "Role spoof",
      createdAt: now,
    })
  );

  // S-02: Maintenance readOnlyForNonCreator blocks non-creator writes while creator can still write
  await assertSucceeds(
    creatorDb.collection("system_config").doc("maintenance_mode").set({
      enabled: true,
      readOnlyForNonCreator: true,
      title: "Maintenance",
      message: "Read only active",
      estimatedEndLabel: "",
    })
  );
  await assertFails(
    stafDb.collection("assets").doc("blocked_during_maint").set({
      labId: "TKJ1",
      code: "AST-TKJ1-777",
      name: "Blocked",
      condition: "GOOD",
      status: "AVAILABLE",
      totalStock: 1,
      availableStock: 1,
      goodCount: 1,
      minorDamageCount: 0,
      heavyDamageCount: 0,
      lostCount: 0,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    creatorDb.collection("assets").doc("creator_during_maint").set({
      labId: "TKJ1",
      code: "AST-TKJ1-778",
      name: "Allowed For Creator",
      condition: "GOOD",
      status: "AVAILABLE",
      totalStock: 1,
      availableStock: 1,
      goodCount: 1,
      minorDamageCount: 0,
      heavyDamageCount: 0,
      lostCount: 0,
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("Client Version Policy (system_config/client_policy): unauthenticated get allowed, general_info stays protected, Creator-only strict write", async () => {
  await seedLabAndUsers();
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const creatorDb = testEnv
    .authenticatedContext(CREATOR_UID, {
      email: CREATOR_EMAIL,
      email_verified: true,
    })
    .firestore();
  const stafDb = testEnv
    .authenticatedContext(STAF_UID, {
      email: STAF_EMAIL,
      email_verified: true,
    })
    .firestore();

  // Creator sets valid client_policy
  await assertSucceeds(
    creatorDb.collection("system_config").doc("client_policy").set({
      minSupportedVersionCode: 16,
      latestVersionCode: 16,
      message: "Versi 3.3 sudah usang, perbarui ke v3.4.1.",
      updateUrl: "https://github.com/fahmi/simlab/releases",
      updatedBy: CREATOR_UID,
      updatedByName: "Creator Web",
    })
  );

  // Unauthenticated client can get client_policy before login, while general_info stays protected
  await assertSucceeds(unauthDb.collection("system_config").doc("client_policy").get());
  await assertFails(unauthDb.collection("system_config").doc("general_info").get());
  await assertFails(unauthDb.collection("system_config").get());

  // Non-creator cannot write client_policy
  await assertFails(
    stafDb.collection("system_config").doc("client_policy").set({
      minSupportedVersionCode: 1,
      latestVersionCode: 1,
      message: "Spoof",
      updateUrl: "https://github.com/fahmi/simlab/releases",
    })
  );

  // Invalid client_policy payloads are rejected even for Creator
  await assertFails(
    creatorDb.collection("system_config").doc("client_policy").set({
      minSupportedVersionCode: 0,
      latestVersionCode: 16,
      message: "Invalid min version",
      updateUrl: "https://github.com/fahmi/simlab/releases",
    })
  );
  await assertFails(
    creatorDb.collection("system_config").doc("client_policy").set({
      minSupportedVersionCode: 17,
      latestVersionCode: 16,
      message: "latest < min",
      updateUrl: "https://github.com/fahmi/simlab/releases",
    })
  );
  await assertFails(
    creatorDb.collection("system_config").doc("client_policy").set({
      minSupportedVersionCode: 16,
      latestVersionCode: 16,
      message: "Insecure HTTP",
      updateUrl: "http://github.com/fahmi/simlab/releases",
    })
  );
  await assertFails(
    creatorDb.collection("system_config").doc("client_policy").set({
      minSupportedVersionCode: 16,
      latestVersionCode: 16,
      message: "M".repeat(301),
      updateUrl: "https://github.com/fahmi/simlab/releases",
    })
  );
});

test("v3.4 Rules Compatibility: existing scoped staf_lab & creator_web workflows remain functional", async () => {
  await seedLabAndUsers();
  const stafDb = testEnv
    .authenticatedContext(STAF_UID, {
      email: STAF_EMAIL,
      email_verified: true,
    })
    .firestore();
  const now = new Date(Date.now() - 1000);

  // Self profile get remains fast and permitted
  await assertSucceeds(stafDb.collection("users").doc(STAF_UID).get());
  await assertSucceeds(stafDb.collection("labs").doc("TKJ1").get());

  // Legacy booking / loan create in assigned TKJ1 lab works as in v3.4
  await assertSucceeds(
    stafDb.collection("lab_bookings").doc("compat_bkg_1").set({
      labId: "TKJ1",
      labName: "Lab TKJ 1",
      majorId: "MAJOR_TKJ",
      majorCode: "TKJ",
      scopeType: "LAB",
      borrowerName: "Guru TKJ",
      borrowerType: "TEACHER",
      purpose: "Praktikum Jaringan",
      dateString: "2026-12-08",
      status: "APPROVED",
      createdBy: STAF_UID,
      createdByName: "Staf TKJ 1",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    stafDb.collection("equipment_loans").doc("compat_loan_1").set({
      labId: "TKJ1",
      labName: "Lab TKJ 1",
      majorId: "MAJOR_TKJ",
      majorCode: "TKJ",
      borrowerName: "Siswa TKJ",
      borrowerType: "STUDENT",
      items: [
        { assetId: "asset_tkj_1", assetName: "PC Praktik", quantity: 1, conditionOut: "GOOD", conditionIn: "GOOD" },
      ],
      status: "BORROWED",
      createdBy: STAF_UID,
      createdByName: "Staf TKJ 1",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Cross-lab booking in TKR1 remains denied.
  // Payload sengaja valid secara skema (borrowerType dll.) supaya penolakan murni karena lingkup lab,
  // dibuktikan oleh kontrol positif: payload identik dengan labId TKJ1 harus lolos.
  const crossLabPayload = (labId, majorId, majorCode) => ({
    labId,
    labName: labId === "TKJ1" ? "Lab TKJ 1" : "Lab TKR 1",
    majorId,
    majorCode,
    scopeType: "LAB",
    borrowerName: "Guru TKJ",
    borrowerType: "TEACHER",
    purpose: "Uji lingkup lab",
    dateString: "2026-12-08",
    status: "PENDING",
    createdBy: STAF_UID,
    createdByName: "Staf TKJ 1",
    createdAt: now,
    updatedAt: now,
  });
  await assertSucceeds(
    stafDb.collection("lab_bookings").doc("compat_bkg_control").set(crossLabPayload("TKJ1", "MAJOR_TKJ", "TKJ"))
  );
  await assertFails(
    stafDb.collection("lab_bookings").doc("compat_bkg_tkr").set(crossLabPayload("TKR1", "MAJOR_TKR", "TKR"))
  );
});

test("v3.4.3 Staf CRUD (live rules): scoped 9-module CRUD allowed, guards & unrelated collections stay strict", async () => {
  await seedLabAndUsers();
  const stafDb = testEnv
    .authenticatedContext(STAF_UID, {
      email: STAF_EMAIL,
      email_verified: true,
    })
    .firestore();
  const now = new Date(Date.now() - 1000);
  const laterMs = Date.now() + 86400000;

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("assets").doc("asset_other").set({
      labId: "TKJ1",
      code: "AST-TKJ1-099",
      name: "Router Lain",
      condition: "GOOD",
      status: "AVAILABLE",
      totalStock: 2,
      availableStock: 2,
      createdBy: CREATOR_UID,
    });
    await db.collection("consumables").doc("bhp_other").set({
      labId: "TKJ1",
      code: "BHP-01",
      name: "Konektor RJ45",
      category: "Jaringan",
      unit: "pcs",
      currentStock: 100,
      minStock: 20,
      createdBy: CREATOR_UID,
    });
    await db.collection("consumable_logs").doc("clog_other").set({
      consumableId: "bhp_other",
      consumableName: "Konektor RJ45",
      labId: "TKJ1",
      txType: "IN",
      quantity: 10,
      beforeStock: 90,
      afterStock: 100,
      actorId: CREATOR_UID,
      actorName: "Creator",
    });
    await db.collection("asset_workstations").doc("ws_other").set({
      assetId: "asset_tkj_1",
      assetName: "PC Lab",
      labId: "TKJ1",
      unitLabel: "PC-05",
      condition: "GOOD",
      createdBy: CREATOR_UID,
    });
    await db.collection("lab_shift_logs").doc("shift_other").set({
      labId: "TKJ1",
      dateString: "2026-12-08",
      shiftPeriod: "MORNING",
      powerOk: true,
      networkOk: true,
      acOk: true,
      cleanlinessOk: true,
      securityLockOk: true,
      summaryNotes: "Catatan shift awal",
      createdBy: CREATOR_UID,
      createdByName: "Creator",
    });
    await db.collection("lab_bookings").doc("kbm_other").set({
      labId: "TKJ1",
      labName: "Lab TKJ 1",
      borrowerName: "Guru TKJ",
      borrowerType: "TEACHER",
      bookingType: "KBM_TETAP",
      purpose: "KBM Jaringan",
      status: "APPROVED",
      createdBy: CREATOR_UID,
    });
    await db.collection("damage_reports").doc("rep_other").set({
      labId: "TKJ1",
      assetId: "asset_tkj_1",
      description: "Rusak awal",
      severity: "LOW",
      status: "PENDING",
      reportedBy: CREATOR_UID,
    });
    await db.collection("equipment_loans").doc("loan_active_other").set({
      labId: "TKJ1",
      borrowerName: "Siswa 1",
      borrowerType: "STUDENT",
      items: [{ assetId: "asset_tkj_1", assetName: "PC", quantity: 1 }],
      status: "BORROWED",
      createdBy: CREATOR_UID,
    });
    await db.collection("equipment_loans").doc("loan_returned_other").set({
      labId: "TKJ1",
      borrowerName: "Siswa 2",
      borrowerType: "STUDENT",
      items: [{ assetId: "asset_tkj_1", assetName: "PC", quantity: 1 }],
      status: "RETURNED",
      createdBy: CREATOR_UID,
    });
    await db.collection("stock_opname_sessions").doc("opn_draft_other").set({
      labId: "TKJ1",
      title: "Opname Draft Lain",
      status: "DRAFT",
      totalItems: 1,
      checkedItems: 0,
      discrepancyItems: 0,
      createdBy: CREATOR_UID,
    });
    await db.collection("stock_opname_sessions").doc("opn_draft_other").collection("items").doc("item_1").set({
      assetId: "asset_tkj_1",
      labId: "TKJ1",
      physicalGoodCount: 1,
      physicalMinorCount: 0,
      physicalHeavyCount: 0,
      physicalLostCount: 0,
      checkStatus: "PENDING",
    });
    await db.collection("stock_opname_sessions").doc("opn_final_other").set({
      labId: "TKJ1",
      title: "Opname Final",
      status: "FINALIZED",
      totalItems: 1,
      checkedItems: 1,
      discrepancyItems: 0,
      createdBy: CREATOR_UID,
    });
    await db.collection("stock_opname_sessions").doc("opn_final_other").collection("items").doc("item_1").set({
      assetId: "asset_tkj_1",
      labId: "TKJ1",
      physicalGoodCount: 1,
      physicalMinorCount: 0,
      physicalHeavyCount: 0,
      physicalLostCount: 0,
      checkStatus: "MATCH",
    });
    await db.collection("maintenance_tasks").doc("maint_other_tkj").set({
      labId: "TKJ1",
      title: "Perawatan TKJ",
      scopeType: "ALL_UNITS",
      targetUnitLabels: [],
      status: "SCHEDULED",
      scheduledAtMs: laterMs,
      intervalDays: 30,
      createdBy: CREATOR_UID,
    });
    await db.collection("maintenance_tasks").doc("maint_other_tkr").set({
      labId: "TKR1",
      title: "Perawatan TKR",
      scopeType: "ALL_UNITS",
      targetUnitLabels: [],
      status: "SCHEDULED",
      scheduledAtMs: laterMs,
      intervalDays: 30,
      createdBy: CREATOR_UID,
    });
  });

  // Positive CRUD on scoped TKJ1 across 9 modules
  await assertSucceeds(stafDb.collection("assets").doc("asset_other").update({ name: "Router Diubah Staf", updatedAt: now }));
  await assertSucceeds(stafDb.collection("assets").doc("asset_other").delete());
  await assertSucceeds(stafDb.collection("consumables").doc("bhp_other").delete());
  await assertSucceeds(stafDb.collection("asset_workstations").doc("ws_other").delete());
  await assertSucceeds(stafDb.collection("lab_shift_logs").doc("shift_other").update({ summaryNotes: "Diperbarui staf", updatedAt: now }));
  await assertSucceeds(stafDb.collection("lab_shift_logs").doc("shift_other").delete());
  await assertSucceeds(stafDb.collection("lab_bookings").doc("kbm_other").update({ subjectName: "Mapel Baru", updatedAt: now }));
  await assertSucceeds(stafDb.collection("lab_bookings").doc("kbm_other").delete());
  await assertSucceeds(
    stafDb.collection("lab_bookings").doc("kbm_staf_new").set({
      labId: "TKJ1",
      borrowerName: "Guru",
      borrowerType: "TEACHER",
      bookingType: "KBM_TETAP",
      status: "APPROVED",
      createdBy: STAF_UID,
    })
  );
  await assertSucceeds(stafDb.collection("damage_reports").doc("rep_other").update({ status: "VERIFIED", updatedAt: now }));
  await assertSucceeds(stafDb.collection("damage_reports").doc("rep_other").delete());
  await assertSucceeds(stafDb.collection("equipment_loans").doc("loan_returned_other").delete());

  // Opname DRAFT items & session created by another user can be deleted by scoped Staf; FINALIZED stays immutable
  await assertSucceeds(stafDb.collection("stock_opname_sessions").doc("opn_draft_other").collection("items").doc("item_1").delete());
  await assertSucceeds(stafDb.collection("stock_opname_sessions").doc("opn_draft_other").delete());
  await assertFails(stafDb.collection("stock_opname_sessions").doc("opn_final_other").update({ title: "Illegal" }));
  await assertFails(stafDb.collection("stock_opname_sessions").doc("opn_final_other").delete());
  await assertFails(stafDb.collection("stock_opname_sessions").doc("opn_final_other").collection("items").doc("item_1").delete());

  // Maintenance delete allowed in TKJ1, denied in TKR1
  await assertSucceeds(stafDb.collection("maintenance_tasks").doc("maint_other_tkj").delete());
  await assertFails(stafDb.collection("maintenance_tasks").doc("maint_other_tkr").delete());

  // Preserved guards: active loan cannot be deleted, school_classes denied, consumable_logs delete denied, unassigned lab denied
  await assertFails(stafDb.collection("equipment_loans").doc("loan_active_other").delete());
  await assertFails(stafDb.collection("school_classes").doc("cls_illegal").set({ name: "X TKJ 9", gradeLevel: "X", majorId: "MAJOR_TKJ", majorCode: "TKJ", section: "A" }));
  await assertFails(stafDb.collection("consumable_logs").doc("clog_other").delete());
  await assertFails(stafDb.collection("assets").doc("asset_tkr_1").delete());

  // Maintenance read-only locks out non-Creator writes
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("system_config").doc("maintenance_mode").set({
      enabled: true,
      readOnlyForNonCreator: true,
    });
  });
  await assertFails(stafDb.collection("lab_bookings").doc("kbm_staf_ro").set({
    labId: "TKJ1",
    borrowerName: "Guru",
    borrowerType: "TEACHER",
    bookingType: "REGULAR",
    status: "APPROVED",
    createdBy: STAF_UID,
  }));
});

test("Procurement requests (live rules): lifecycle, dual parallel approval, creator screening & guards (a-i)", async () => {
  await seedLabAndUsers();
  const KEPALA_UID = "kepala_proc_uid";
  const KEPALA_EMAIL = "kepala.proc@smk.sch.id";
  const KAPROG_UID = "kaprog_proc_uid";
  const KAPROG_EMAIL = "kaprog.proc@smk.sch.id";
  const KEPALA_TKR_UID = "kepala_tkr_proc_uid";
  const KEPALA_TKR_EMAIL = "kepala.tkr.proc@smk.sch.id";
  const now = new Date(Date.now() - 1000);

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    for (const [uid, email, role, labs, majorId, majorCode] of [
      [KEPALA_UID, KEPALA_EMAIL, "kepala_lab_tik", ["TKJ1"], "MAJOR_TKJ", "TKJ"],
      [KAPROG_UID, KAPROG_EMAIL, "kaprog", ["TKJ1"], "MAJOR_TKJ", "TKJ"],
      [KEPALA_TKR_UID, KEPALA_TKR_EMAIL, "kepala_lab_tik", ["TKR1"], "MAJOR_TKR", "TKR"],
    ]) {
      await db.collection("users").doc(uid).set({
        email,
        name: uid,
        role,
        status: "ACTIVE",
        assignedMajorId: majorId,
        assignedMajorCode: majorCode,
        assignedLabIds: labs,
        banned: false,
        createdAt: now,
        updatedAt: now,
      });
    }
  });

  const stafDb = testEnv.authenticatedContext(STAF_UID, { email: STAF_EMAIL, email_verified: true }).firestore();
  const kepalaDb = testEnv.authenticatedContext(KEPALA_UID, { email: KEPALA_EMAIL, email_verified: true }).firestore();
  const kaprogDb = testEnv.authenticatedContext(KAPROG_UID, { email: KAPROG_EMAIL, email_verified: true }).firestore();
  const kepalaTkrDb = testEnv.authenticatedContext(KEPALA_TKR_UID, { email: KEPALA_TKR_EMAIL, email_verified: true }).firestore();
  const creatorDb = testEnv.authenticatedContext(CREATOR_UID, { email: CREATOR_EMAIL, email_verified: true }).firestore();

  const makePayload = (uid, role, labId = "TKJ1", status = "SUBMITTED", kepalaState = "PENDING", kaprogState = "PENDING") => ({
    requestNo: `PGJ-20261209-${uid.slice(0, 4).toUpperCase()}`,
    labId,
    labName: labId === "TKJ1" ? "Lab TKJ 1" : "Lab TKR 1",
    majorId: labId === "TKJ1" ? "MAJOR_TKJ" : "MAJOR_TKR",
    majorCode: labId === "TKJ1" ? "TKJ" : "TKR",
    title: "Pengadaan Switch Managed",
    reason: "Kebutuhan praktikum routing",
    priority: "HIGH",
    items: [{ name: "Switch 24 Port", itemType: "EQUIPMENT", category: "Jaringan", quantity: 2, unit: "unit", estUnitPrice: 1200000, specification: "Gigabit" }],
    status,
    approvals: {
      kepalaLab: { state: kepalaState, byUid: kepalaState === "APPROVED" ? uid : "", byName: "", byRole: kepalaState === "APPROVED" ? role : "", at: kepalaState === "APPROVED" ? now : null, note: "" },
      kaprog: { state: kaprogState, byUid: kaprogState === "APPROVED" ? uid : "", byName: "", byRole: kaprogState === "APPROVED" ? role : "", at: kaprogState === "APPROVED" ? now : null, note: "" },
    },
    itemDecisions: {},
    creatorReview: { state: "", byUid: "", byName: "", byRole: "", at: null, note: "" },
    timeline: [{ action: status, byUid: uid, byName: uid, byRole: role, at: now, note: "" }],
    revisionCount: 0,
    createdBy: uid,
    createdByName: uid,
    createdByRole: role,
    submittedAt: status === "SUBMITTED" ? now : null,
    createdAt: now,
    updatedAt: now,
  });

  // (a) Staf, Kepala Lab, Kaprog, Creator can create
  await assertSucceeds(stafDb.collection("procurement_requests").doc("proc_staf_submit").set(makePayload(STAF_UID, "staf_lab", "TKJ1", "SUBMITTED")));
  await assertSucceeds(kepalaDb.collection("procurement_requests").doc("proc_kep_draft").set(makePayload(KEPALA_UID, "kepala_lab_tik", "TKJ1", "DRAFT", "APPROVED", "PENDING")));
  await assertSucceeds(kaprogDb.collection("procurement_requests").doc("proc_kap_submit").set(makePayload(KAPROG_UID, "kaprog", "TKJ1", "SUBMITTED", "PENDING", "APPROVED")));
  await assertSucceeds(creatorDb.collection("procurement_requests").doc("proc_creator_submit").set(makePayload(CREATOR_UID, "creator_web", "TKJ1", "SUBMITTED", "PENDING", "PENDING")));

  // (g) Cross-lab create and read denied
  await assertFails(stafDb.collection("procurement_requests").doc("proc_tkr_denied").set(makePayload(STAF_UID, "staf_lab", "TKR1", "SUBMITTED")));
  await assertFails(kepalaTkrDb.collection("procurement_requests").doc("proc_staf_submit").get());

  // Staf cannot self-approve on create; Creator cannot self-approve on create
  await assertFails(stafDb.collection("procurement_requests").doc("proc_staf_forge").set(makePayload(STAF_UID, "staf_lab", "TKJ1", "SUBMITTED", "APPROVED", "PENDING")));
  await assertFails(creatorDb.collection("procurement_requests").doc("proc_creator_forge").set(makePayload(CREATOR_UID, "creator_web", "TKJ1", "SUBMITTED", "APPROVED", "PENDING")));

  // (b) Staf cannot approve, reject, or screen
  await assertFails(stafDb.collection("procurement_requests").doc("proc_staf_submit").update({
    "approvals.kepalaLab": { state: "APPROVED", byUid: STAF_UID, byName: "Staf", byRole: "staf_lab", at: now, note: "" },
    status: "SUBMITTED",
    updatedAt: now,
  }));
  await assertFails(stafDb.collection("procurement_requests").doc("proc_staf_submit").update({
    "approvals.kepalaLab": { state: "REJECTED", byUid: STAF_UID, byName: "Staf", byRole: "staf_lab", at: now, note: "Ditolak" },
    status: "REJECTED",
    updatedAt: now,
  }));

  // (c) Kepala Lab cannot write kaprog stage; (d) wrong parent status (APPROVED on 1 stage) rejected
  await assertFails(kepalaDb.collection("procurement_requests").doc("proc_staf_submit").update({
    "approvals.kaprog": { state: "APPROVED", byUid: KEPALA_UID, byName: "Kepala", byRole: "kepala_lab_tik", at: now, note: "" },
    status: "SUBMITTED",
    updatedAt: now,
  }));
  await assertFails(kepalaDb.collection("procurement_requests").doc("proc_staf_submit").update({
    "approvals.kepalaLab": { state: "APPROVED", byUid: KEPALA_UID, byName: "Kepala", byRole: "kepala_lab_tik", at: now, note: "" },
    status: "APPROVED",
    updatedAt: now,
  }));

  // (f) Requester cannot edit content while SUBMITTED (only cancel allowed)
  await assertFails(stafDb.collection("procurement_requests").doc("proc_staf_submit").update({
    title: "Judul Diubah Saat Submitted",
    updatedAt: now,
  }));

  // Valid parallel approvals: Kepala Lab -> SUBMITTED, then Kaprog -> APPROVED
  await assertSucceeds(kepalaDb.collection("procurement_requests").doc("proc_staf_submit").update({
    "approvals.kepalaLab": { state: "APPROVED", byUid: KEPALA_UID, byName: "Kepala", byRole: "kepala_lab_tik", at: now, note: "OK" },
    status: "SUBMITTED",
    updatedAt: now,
  }));
  // Cross-lab Kepala Lab (TKR1) cannot approve TKJ1
  await assertFails(kepalaTkrDb.collection("procurement_requests").doc("proc_staf_submit").update({
    "approvals.kaprog": { state: "APPROVED", byUid: KEPALA_TKR_UID, byName: "TKR", byRole: "kaprog", at: now, note: "" },
    status: "APPROVED",
    updatedAt: now,
  }));
  // Creator cannot screen BEFORE both approved (currently SUBMITTED)
  await assertFails(creatorDb.collection("procurement_requests").doc("proc_staf_submit").update({
    itemDecisions: { "0": { decision: "ACCEPTED", note: "" } },
    status: "SCREENED",
    creatorReview: { state: "SCREENED", byUid: CREATOR_UID, byName: "Creator", byRole: "creator_web", at: now, note: "" },
    updatedAt: now,
  }));

  await assertSucceeds(kaprogDb.collection("procurement_requests").doc("proc_staf_submit").update({
    "approvals.kaprog": { state: "APPROVED", byUid: KAPROG_UID, byName: "Kaprog", byRole: "kaprog", at: now, note: "Setuju" },
    status: "APPROVED",
    updatedAt: now,
  }));

  // Staf cannot screen an APPROVED request; Requester cannot cancel after APPROVED
  await assertFails(stafDb.collection("procurement_requests").doc("proc_staf_submit").update({
    itemDecisions: { "0": { decision: "ACCEPTED", note: "" } },
    status: "SCREENED",
    creatorReview: { state: "SCREENED", byUid: STAF_UID, byName: "Staf", byRole: "staf_lab", at: now, note: "" },
    updatedAt: now,
  }));
  await assertFails(stafDb.collection("procurement_requests").doc("proc_staf_submit").update({
    status: "CANCELLED",
    updatedAt: now,
  }));

  // (e) Creator cannot modify items or approvals during screening, then succeeds with valid screening
  await assertFails(creatorDb.collection("procurement_requests").doc("proc_staf_submit").update({
    items: [{ name: "Switch Diubah", itemType: "EQUIPMENT", category: "Jaringan", quantity: 99, unit: "unit", estUnitPrice: 100, specification: "" }],
    itemDecisions: { "0": { decision: "ACCEPTED", note: "" } },
    status: "SCREENED",
    creatorReview: { state: "SCREENED", byUid: CREATOR_UID, byName: "Creator", byRole: "creator_web", at: now, note: "" },
    updatedAt: now,
  }));
  await assertFails(creatorDb.collection("procurement_requests").doc("proc_staf_submit").update({
    "approvals.kaprog": { state: "PENDING", byUid: "", byName: "", byRole: "", at: null, note: "" },
    itemDecisions: { "0": { decision: "ACCEPTED", note: "" } },
    status: "SCREENED",
    creatorReview: { state: "SCREENED", byUid: CREATOR_UID, byName: "Creator", byRole: "creator_web", at: now, note: "" },
    updatedAt: now,
  }));
  await assertSucceeds(creatorDb.collection("procurement_requests").doc("proc_staf_submit").update({
    itemDecisions: { "0": { decision: "ACCEPTED", note: "Disetujui pengadaan" } },
    status: "SCREENED",
    creatorReview: { state: "SCREENED", byUid: CREATOR_UID, byName: "Creator", byRole: "creator_web", at: now, note: "Masuk RAB" },
    updatedAt: now,
  }));

  // Revision request -> requester resubmit (revisionCount 0 -> 1, approvals reset) -> dual approve -> cancel guard
  await assertSucceeds(stafDb.collection("procurement_requests").doc("proc_rev_flow").set(makePayload(STAF_UID, "staf_lab", "TKJ1", "SUBMITTED")));
  await assertSucceeds(kepalaDb.collection("procurement_requests").doc("proc_rev_flow").update({
    "approvals.kepalaLab": { state: "REVISION", byUid: KEPALA_UID, byName: "Kepala", byRole: "kepala_lab_tik", at: now, note: "Lengkapi spesifikasi teknis" },
    status: "REVISION_REQUESTED",
    updatedAt: now,
  }));
  // Staf resubmits with revisionCount incremented and fresh PENDING approvals
  const resubPayload = {
    ...makePayload(STAF_UID, "staf_lab", "TKJ1", "SUBMITTED"),
    requestNo: `PGJ-20261209-${STAF_UID.slice(0, 4).toUpperCase()}`,
    title: "Pengadaan Switch Managed Rev 1",
    revisionCount: 1,
  };
  await assertSucceeds(stafDb.collection("procurement_requests").doc("proc_rev_flow").set(resubPayload));
  await assertSucceeds(stafDb.collection("procurement_requests").doc("proc_rev_flow").update({
    status: "CANCELLED",
    updatedAt: now,
  }));
  await assertFails(kepalaDb.collection("procurement_requests").doc("proc_rev_flow").update({
    "approvals.kepalaLab": { state: "APPROVED", byUid: KEPALA_UID, byName: "Kepala", byRole: "kepala_lab_tik", at: now, note: "" },
    status: "SUBMITTED",
    updatedAt: now,
  }));

  // (i) Delete only Creator or requester while DRAFT
  await assertSucceeds(stafDb.collection("procurement_requests").doc("proc_staf_draft").set(makePayload(STAF_UID, "staf_lab", "TKJ1", "DRAFT")));
  await assertFails(kepalaDb.collection("procurement_requests").doc("proc_staf_draft").delete());
  await assertFails(stafDb.collection("procurement_requests").doc("proc_staf_submit").delete());
  await assertSucceeds(stafDb.collection("procurement_requests").doc("proc_staf_draft").delete());
  await assertSucceeds(creatorDb.collection("procurement_requests").doc("proc_staf_submit").delete());

  // (h) Maintenance read-only blocks non-Creator writes but allows Creator
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("system_config").doc("maintenance_mode").set({
      enabled: true,
      readOnlyForNonCreator: true,
    });
  });
  await assertFails(stafDb.collection("procurement_requests").doc("proc_ro_staf").set(makePayload(STAF_UID, "staf_lab", "TKJ1", "DRAFT")));
  await assertSucceeds(creatorDb.collection("procurement_requests").doc("proc_ro_creator").set(makePayload(CREATOR_UID, "creator_web", "TKJ1", "DRAFT")));
});

test("Procurement requests (live rules): creator bypass & screening metadata guards", async () => {
  await seedLabAndUsers();
  const KEPALA_UID = "kepala_bypass_uid";
  const KEPALA_EMAIL = "kepala.bypass@smk.sch.id";
  const KAPROG_UID = "kaprog_bypass_uid";
  const KAPROG_EMAIL = "kaprog.bypass@smk.sch.id";
  const now = new Date(Date.now() - 2000);

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    for (const [uid, email, role] of [
      [KEPALA_UID, KEPALA_EMAIL, "kepala_lab_tik"],
      [KAPROG_UID, KAPROG_EMAIL, "kaprog"],
    ]) {
      await db.collection("users").doc(uid).set({
        email,
        name: uid,
        role,
        status: "ACTIVE",
        assignedMajorId: "MAJOR_TKJ",
        assignedMajorCode: "TKJ",
        assignedLabIds: ["TKJ1"],
        banned: false,
        createdAt: now,
        updatedAt: now,
      });
    }
  });

  const stafDb = testEnv.authenticatedContext(STAF_UID, { email: STAF_EMAIL, email_verified: true }).firestore();
  const kepalaDb = testEnv.authenticatedContext(KEPALA_UID, { email: KEPALA_EMAIL, email_verified: true }).firestore();
  const kaprogDb = testEnv.authenticatedContext(KAPROG_UID, { email: KAPROG_EMAIL, email_verified: true }).firestore();
  const creatorDb = testEnv.authenticatedContext(CREATOR_UID, { email: CREATOR_EMAIL, email_verified: true }).firestore();

  const makeSubmitted = (suffix) => ({
    requestNo: `PGJ-20261216-${suffix}`,
    labId: "TKJ1",
    labName: "Lab TKJ 1",
    majorId: "MAJOR_TKJ",
    majorCode: "TKJ",
    title: "Pengadaan Alat Bypass",
    reason: "Kebutuhan praktik jaringan",
    priority: "HIGH",
    items: [{ name: "MikroTik Router", itemType: "EQUIPMENT", category: "Jaringan", quantity: 2, unit: "unit", estUnitPrice: 950000, specification: "RB4011" }],
    status: "SUBMITTED",
    approvalMode: "REQUIRED_BOTH",
    approvals: {
      kepalaLab: { state: "PENDING", byUid: "", byName: "", byRole: "", at: null, note: "" },
      kaprog: { state: "PENDING", byUid: "", byName: "", byRole: "", at: null, note: "" },
    },
    itemDecisions: {},
    creatorReview: { state: "", byUid: "", byName: "", byRole: "", at: null, note: "" },
    timeline: [{ action: "SUBMITTED", byUid: STAF_UID, byName: "Staf", byRole: "staf_lab", at: now, note: "" }],
    revisionCount: 0,
    createdBy: STAF_UID,
    createdByName: "Staf TKJ",
    createdByRole: "staf_lab",
    submittedAt: now,
    approvedAt: null,
    createdAt: now,
    updatedAt: now,
  });

  const validBypassStage = (uid = CREATOR_UID, role = "creator_web", note = "Dilanjutkan langsung oleh Creator Web Permanen", at = now, byName = "Creator") => ({
    state: "SKIPPED",
    byUid: uid,
    byName,
    byRole: role,
    at,
    note,
  });

  // Seed dual-PENDING doc, partial-APPROVED doc, revision doc, and fully-APPROVED doc
  await assertSucceeds(stafDb.collection("procurement_requests").doc("proc_bypass_both_pending").set(makeSubmitted("BP01")));
  await assertSucceeds(stafDb.collection("procurement_requests").doc("proc_bypass_one_pending").set(makeSubmitted("BP02")));
  await assertSucceeds(kepalaDb.collection("procurement_requests").doc("proc_bypass_one_pending").update({
    "approvals.kepalaLab": { state: "APPROVED", byUid: KEPALA_UID, byName: "Kepala", byRole: "kepala_lab_tik", at: now, note: "ACC" },
    status: "SUBMITTED",
    updatedAt: now,
  }));
  await assertSucceeds(stafDb.collection("procurement_requests").doc("proc_bypass_revision").set(makeSubmitted("BP03")));
  await assertSucceeds(kepalaDb.collection("procurement_requests").doc("proc_bypass_revision").update({
    "approvals.kepalaLab": { state: "REVISION", byUid: KEPALA_UID, byName: "Kepala", byRole: "kepala_lab_tik", at: now, note: "Perlu rincian" },
    status: "REVISION_REQUESTED",
    updatedAt: now,
  }));
  await assertSucceeds(stafDb.collection("procurement_requests").doc("proc_normal_screen").set(makeSubmitted("BP04")));
  await assertSucceeds(kepalaDb.collection("procurement_requests").doc("proc_normal_screen").update({
    "approvals.kepalaLab": { state: "APPROVED", byUid: KEPALA_UID, byName: "Kepala", byRole: "kepala_lab_tik", at: now, note: "OK" },
    status: "SUBMITTED",
    updatedAt: now,
  }));
  await assertSucceeds(kaprogDb.collection("procurement_requests").doc("proc_normal_screen").update({
    "approvals.kaprog": { state: "APPROVED", byUid: KAPROG_UID, byName: "Kaprog", byRole: "kaprog", at: now, note: "OK" },
    status: "APPROVED",
    approvedAt: now,
    updatedAt: now,
  }));

  // 1. Negative: Screening when BOTH kepalaLab & kaprog are PENDING (without valid SKIPPED bypass) must fail
  await assertFails(creatorDb.collection("procurement_requests").doc("proc_bypass_both_pending").update({
    itemDecisions: { "0": { decision: "ACCEPTED", note: "" } },
    status: "SCREENED",
    creatorReview: { state: "SCREENED", byUid: CREATOR_UID, byName: "Creator", byRole: "creator_web", at: now, note: "Bypass ilegal" },
    updatedAt: now,
  }));

  // 2. Negative: Screening when ONE stage is APPROVED and ONE stage remains PENDING must fail
  await assertFails(creatorDb.collection("procurement_requests").doc("proc_bypass_one_pending").update({
    itemDecisions: { "0": { decision: "ACCEPTED", note: "" } },
    status: "SCREENED",
    creatorReview: { state: "SCREENED", byUid: CREATOR_UID, byName: "Creator", byRole: "creator_web", at: now, note: "Setengah" },
    updatedAt: now,
  }));

  // 3. Negative: Forged SKIPPED metadata must fail (SYSTEM_POLICY uid, empty note, wrong byRole, non-timestamp at, tampering APPROVED stage, non-creator)
  await assertFails(creatorDb.collection("procurement_requests").doc("proc_bypass_both_pending").update({
    approvals: {
      kepalaLab: validBypassStage("SYSTEM_POLICY"),
      kaprog: validBypassStage("SYSTEM_POLICY"),
    },
    itemDecisions: { "0": { decision: "ACCEPTED", note: "" } },
    status: "SCREENED",
    creatorReview: { state: "SCREENED", byUid: CREATOR_UID, byName: "Creator", byRole: "creator_web", at: now, note: "" },
    updatedAt: now,
  }));
  await assertFails(creatorDb.collection("procurement_requests").doc("proc_bypass_both_pending").update({
    approvals: {
      kepalaLab: validBypassStage(CREATOR_UID, "creator_web", ""),
      kaprog: validBypassStage(CREATOR_UID, "creator_web", ""),
    },
    itemDecisions: { "0": { decision: "ACCEPTED", note: "" } },
    status: "SCREENED",
    creatorReview: { state: "SCREENED", byUid: CREATOR_UID, byName: "Creator", byRole: "creator_web", at: now, note: "" },
    updatedAt: now,
  }));
  await assertFails(creatorDb.collection("procurement_requests").doc("proc_bypass_both_pending").update({
    approvals: {
      kepalaLab: validBypassStage(CREATOR_UID, "staf_lab"),
      kaprog: validBypassStage(CREATOR_UID, "creator_web"),
    },
    itemDecisions: { "0": { decision: "ACCEPTED", note: "" } },
    status: "SCREENED",
    creatorReview: { state: "SCREENED", byUid: CREATOR_UID, byName: "Creator", byRole: "creator_web", at: now, note: "" },
    updatedAt: now,
  }));
  await assertFails(creatorDb.collection("procurement_requests").doc("proc_bypass_both_pending").update({
    approvals: {
      kepalaLab: validBypassStage(CREATOR_UID, "creator_web", "Sah", null),
      kaprog: validBypassStage(CREATOR_UID, "creator_web", "Sah", now),
    },
    itemDecisions: { "0": { decision: "ACCEPTED", note: "" } },
    status: "SCREENED",
    creatorReview: { state: "SCREENED", byUid: CREATOR_UID, byName: "Creator", byRole: "creator_web", at: now, note: "" },
    updatedAt: now,
  }));
  await assertFails(creatorDb.collection("procurement_requests").doc("proc_bypass_one_pending").update({
    approvals: {
      kepalaLab: validBypassStage(), // Tampering already-APPROVED kepalaLab into SKIPPED must fail
      kaprog: validBypassStage(),
    },
    itemDecisions: { "0": { decision: "ACCEPTED", note: "" } },
    status: "SCREENED",
    creatorReview: { state: "SCREENED", byUid: CREATOR_UID, byName: "Creator", byRole: "creator_web", at: now, note: "" },
    updatedAt: now,
  }));
  await assertFails(stafDb.collection("procurement_requests").doc("proc_bypass_both_pending").update({
    approvals: {
      kepalaLab: validBypassStage(STAF_UID, "creator_web"),
      kaprog: validBypassStage(STAF_UID, "creator_web"),
    },
    itemDecisions: { "0": { decision: "ACCEPTED", note: "" } },
    status: "SCREENED",
    creatorReview: { state: "SCREENED", byUid: STAF_UID, byName: "Staf", byRole: "creator_web", at: now, note: "" },
    updatedAt: now,
  }));

  // 4. Positive: Creator bypass with valid SKIPPED metadata succeeds for dual-PENDING, partial-APPROVED, and REVISION_REQUESTED
  await assertSucceeds(creatorDb.collection("procurement_requests").doc("proc_bypass_both_pending").update({
    approvals: {
      kepalaLab: validBypassStage(),
      kaprog: validBypassStage(),
    },
    itemDecisions: { "0": { decision: "ACCEPTED", note: "Prioritas mendesak" } },
    status: "SCREENED",
    creatorReview: { state: "SCREENED", byUid: CREATOR_UID, byName: "Creator", byRole: "creator_web", at: now, note: "Disetujui cepat" },
    timeline: [
      { action: "SUBMITTED", byUid: STAF_UID, byName: "Staf", byRole: "staf_lab", at: now, note: "" },
      { action: "CREATOR_BYPASS_SCREENED", byUid: CREATOR_UID, byName: "Creator", byRole: "creator_web", at: now, note: "Disetujui cepat" },
    ],
    updatedAt: now,
  }));
  await assertSucceeds(creatorDb.collection("procurement_requests").doc("proc_bypass_one_pending").update({
    approvals: {
      kepalaLab: { state: "APPROVED", byUid: KEPALA_UID, byName: "Kepala", byRole: "kepala_lab_tik", at: now, note: "ACC" },
      kaprog: validBypassStage(),
    },
    itemDecisions: { "0": { decision: "ACCEPTED", note: "" } },
    status: "SCREENED",
    creatorReview: { state: "SCREENED", byUid: CREATOR_UID, byName: "Creator", byRole: "creator_web", at: now, note: "Bypass kaprog" },
    updatedAt: now,
  }));
  await assertSucceeds(creatorDb.collection("procurement_requests").doc("proc_bypass_revision").update({
    approvals: {
      kepalaLab: validBypassStage(),
      kaprog: validBypassStage(),
    },
    itemDecisions: { "0": { decision: "REJECTED", note: "Tunda" } },
    status: "SCREENED",
    creatorReview: { state: "SCREENED", byUid: CREATOR_UID, byName: "Creator", byRole: "creator_web", at: now, note: "Ditutup Creator" },
    updatedAt: now,
  }));

  // 5. Positive: Normal screening after full approval succeeds
  await assertSucceeds(creatorDb.collection("procurement_requests").doc("proc_normal_screen").update({
    itemDecisions: { "0": { decision: "ACCEPTED", note: "Lengkap" } },
    status: "SCREENED",
    creatorReview: { state: "SCREENED", byUid: CREATOR_UID, byName: "Creator", byRole: "creator_web", at: now, note: "Masuk RAB" },
    updatedAt: now,
  }));
});

test("Procurement requests (live rules): read authorization & query scope matrix (9 scenarios)", async () => {
  await seedLabAndUsers();
  const assert = require("node:assert/strict");
  const now = new Date(Date.now() - 2000);
  const EMPTY_LAB_UID = "staf_empty_lab_uid";
  const ALL_LAB_UID = "staf_all_lab_uid";
  const PENDING_UID = "pending_proc_uid";
  const REJECTED_UID = "rejected_proc_uid";
  const BANNED_UID = "banned_proc_uid";
  const SYSADMIN_CLAIM_OTHER_UID = "sysadmin_claim_non_perm_uid";

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    const seedUser = (uid, email, overrides = {}) =>
      db.collection("users").doc(uid).set({
        email,
        name: uid,
        role: "staf_lab",
        status: "ACTIVE",
        assignedMajorId: "MAJOR_TKJ",
        assignedMajorCode: "TKJ",
        assignedLabIds: ["TKJ1"],
        banned: false,
        isSystemOwner: false,
        createdAt: now,
        updatedAt: now,
        ...overrides,
      });

    await seedUser(EMPTY_LAB_UID, "empty.lab@smk.sch.id", { assignedLabIds: [] });
    await seedUser(ALL_LAB_UID, "all.lab@smk.sch.id", { assignedLabIds: ["ALL"] });
    await seedUser(PENDING_UID, "pending.proc@smk.sch.id", { status: "PENDING_APPROVAL", assignedLabIds: ["TKJ1"] });
    await seedUser(REJECTED_UID, "rejected.proc@smk.sch.id", { status: "REJECTED", assignedLabIds: ["TKJ1"] });
    await seedUser(BANNED_UID, "banned.proc@smk.sch.id", { status: "ACTIVE", banned: true, assignedLabIds: ["TKJ1"] });
    await seedUser(SYSADMIN_CLAIM_OTHER_UID, "sysadmin.fake@smk.sch.id", {
      role: "creator_web",
      assignedMajorId: "ALL",
      assignedMajorCode: "ALL",
      assignedLabIds: ["ALL"],
    });

    const baseReq = (id, labId, status) => ({
      requestNo: `PGJ-20261210-${id}`,
      labId,
      labName: labId === "TKJ1" ? "Lab TKJ 1" : "Lab TKR 1",
      majorId: labId === "TKJ1" ? "MAJOR_TKJ" : "MAJOR_TKR",
      majorCode: labId === "TKJ1" ? "TKJ" : "TKR",
      title: `Pengadaan ${labId}`,
      reason: "Praktikum",
      priority: "NORMAL",
      items: [{ name: "Kabel UTP", itemType: "CONSUMABLE", category: "Jaringan", quantity: 2, unit: "box", estUnitPrice: 350000, specification: "Cat6" }],
      status,
      approvals: {
        kepalaLab: { state: status === "APPROVED" ? "APPROVED" : "PENDING", byUid: "", byName: "", byRole: "", at: null, note: "" },
        kaprog: { state: status === "APPROVED" ? "APPROVED" : "PENDING", byUid: "", byName: "", byRole: "", at: null, note: "" },
      },
      itemDecisions: {},
      creatorReview: { state: "", byUid: "", byName: "", byRole: "", at: null, note: "" },
      timeline: [],
      revisionCount: 0,
      createdBy: CREATOR_UID,
      createdByName: "Creator",
      createdByRole: "creator_web",
      submittedAt: now,
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("procurement_requests").doc("proc_read_tkj").set(baseReq("TKJ", "TKJ1", "APPROVED"));
    await db.collection("procurement_requests").doc("proc_read_tkr").set(baseReq("TKR", "TKR1", "SUBMITTED"));
  });

  const creatorVerifiedDb = testEnv.authenticatedContext(CREATOR_UID, { email: CREATOR_EMAIL, email_verified: true }).firestore();
  const creatorUnverifiedDb = testEnv.authenticatedContext(CREATOR_UID, { email: CREATOR_EMAIL, email_verified: false }).firestore();
  const sysadminNonPermDb = testEnv.authenticatedContext(SYSADMIN_CLAIM_OTHER_UID, { email: "sysadmin.fake@smk.sch.id", email_verified: true, sysadmin: true }).firestore();
  const stafDb = testEnv.authenticatedContext(STAF_UID, { email: STAF_EMAIL, email_verified: true }).firestore();
  const emptyLabDb = testEnv.authenticatedContext(EMPTY_LAB_UID, { email: "empty.lab@smk.sch.id", email_verified: true }).firestore();
  const allLabDb = testEnv.authenticatedContext(ALL_LAB_UID, { email: "all.lab@smk.sch.id", email_verified: true }).firestore();
  const pendingDb = testEnv.authenticatedContext(PENDING_UID, { email: "pending.proc@smk.sch.id", email_verified: true }).firestore();
  const rejectedDb = testEnv.authenticatedContext(REJECTED_UID, { email: "rejected.proc@smk.sch.id", email_verified: true }).firestore();
  const bannedDb = testEnv.authenticatedContext(BANNED_UID, { email: "banned.proc@smk.sch.id", email_verified: true }).firestore();

  // 1. Verified Permanent Creator reads cross-lab via global query & doc gets
  const globalSnap = await assertSucceeds(
    creatorVerifiedDb.collection("procurement_requests").orderBy("createdAt", "desc").limit(200).get()
  );
  assert.equal(globalSnap.docs.length, 2);
  const statusSnap = await assertSucceeds(
    creatorVerifiedDb.collection("procurement_requests").where("status", "==", "APPROVED").orderBy("updatedAt", "desc").limit(200).get()
  );
  assert.equal(statusSnap.docs.length, 1);
  await assertSucceeds(creatorVerifiedDb.collection("procurement_requests").doc("proc_read_tkj").get());
  await assertSucceeds(creatorVerifiedDb.collection("procurement_requests").doc("proc_read_tkr").get());

  // 2. Unverified Permanent Creator & non-perm sysadmin claim denied global list & doc get
  await assertFails(creatorUnverifiedDb.collection("procurement_requests").orderBy("createdAt", "desc").limit(200).get());
  await assertFails(creatorUnverifiedDb.collection("procurement_requests").doc("proc_read_tkj").get());
  await assertFails(sysadminNonPermDb.collection("procurement_requests").orderBy("createdAt", "desc").limit(200).get());
  await assertFails(sysadminNonPermDb.collection("procurement_requests").doc("proc_read_tkj").get());

  // 3. Active non-permanent user reads assigned lab (TKJ1)
  await assertSucceeds(stafDb.collection("procurement_requests").doc("proc_read_tkj").get());
  const tkjQuery = await assertSucceeds(
    stafDb.collection("procurement_requests").where("labId", "==", "TKJ1").orderBy("createdAt", "desc").limit(150).get()
  );
  assert.equal(tkjQuery.docs.length, 1);

  // 4. Non-permanent user denied unassigned lab (TKR1)
  await assertFails(stafDb.collection("procurement_requests").doc("proc_read_tkr").get());

  // 5. User with assignedLabIds: [] or ["ALL"] denied reading/listing procurement_requests
  for (const deniedDb of [emptyLabDb, allLabDb]) {
    await assertFails(deniedDb.collection("procurement_requests").doc("proc_read_tkj").get());
    await assertFails(deniedDb.collection("procurement_requests").where("labId", "==", "TKJ1").get());
    await assertFails(deniedDb.collection("procurement_requests").where("labId", "==", "ALL").get());
    await assertFails(deniedDb.collection("procurement_requests").orderBy("createdAt", "desc").limit(200).get());
  }

  // 6. PENDING_APPROVAL, REJECTED, and banned users denied
  for (const inactiveDb of [pendingDb, rejectedDb, bannedDb]) {
    await assertFails(inactiveDb.collection("procurement_requests").doc("proc_read_tkj").get());
    await assertFails(inactiveDb.collection("procurement_requests").where("labId", "==", "TKJ1").get());
  }

  // 7. Non-permanent user global queries rejected (mirrors observeRecentForCreator & observeAwaitingScreening)
  await assertFails(stafDb.collection("procurement_requests").orderBy("createdAt", "desc").limit(200).get());
  await assertFails(stafDb.collection("procurement_requests").where("status", "==", "APPROVED").orderBy("updatedAt", "desc").limit(200).get());

  // 8. Scoped filter where labId == TKJ1 succeeds, TKR1 fails, mixed `in` fails
  await assertSucceeds(stafDb.collection("procurement_requests").where("labId", "in", ["TKJ1"]).get());
  await assertFails(stafDb.collection("procurement_requests").where("labId", "==", "TKR1").get());
  await assertFails(stafDb.collection("procurement_requests").where("labId", "in", ["TKJ1", "TKR1"]).get());

  // 9. Account switch from verified Permanent Creator -> non-permanent user drops global read access
  const switchedStafDb = testEnv.authenticatedContext(STAF_UID, { email: STAF_EMAIL, email_verified: true }).firestore();
  await assertFails(switchedStafDb.collection("procurement_requests").orderBy("createdAt", "desc").limit(200).get());
  const switchedScoped = await assertSucceeds(
    switchedStafDb.collection("procurement_requests").where("labId", "==", "TKJ1").get()
  );
  assert.equal(switchedScoped.docs.length, 1);
});

test("Report Signatures (live rules v3.5.0): opt-in owner write, operator-only get, no list, payload/key/uid guards", async () => {
  await seedLabAndUsers();
  const KEPALA_SIG_UID = "kepala_sig_uid";
  const KEPALA_SIG_EMAIL = "kepala.sig@smk.sch.id";
  const PENDING_SIG_UID = "pending_sig_uid";
  const PENDING_SIG_EMAIL = "pending.sig@smk.sch.id";
  const BANNED_SIG_UID = "banned_sig_uid";
  const BANNED_SIG_EMAIL = "banned.sig@smk.sch.id";
  const now = new Date(Date.now() - 1000);

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(KEPALA_SIG_UID).set({
      email: KEPALA_SIG_EMAIL,
      name: "Kepala Lab Sig",
      role: "kepala_lab_tik",
      status: "ACTIVE",
      assignedMajorId: "MAJOR_TKJ",
      assignedMajorCode: "TKJ",
      assignedLabIds: ["TKJ1"],
      banned: false,
      isSystemOwner: false,
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("users").doc(PENDING_SIG_UID).set({
      email: PENDING_SIG_EMAIL,
      name: "Pending User",
      role: "staf_lab",
      status: "PENDING_APPROVAL",
      assignedMajorId: "MAJOR_TKJ",
      assignedMajorCode: "TKJ",
      assignedLabIds: ["TKJ1"],
      banned: false,
      isSystemOwner: false,
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("users").doc(BANNED_SIG_UID).set({
      email: BANNED_SIG_EMAIL,
      name: "Banned User",
      role: "staf_lab",
      status: "ACTIVE",
      assignedMajorId: "MAJOR_TKJ",
      assignedMajorCode: "TKJ",
      assignedLabIds: ["TKJ1"],
      banned: true,
      isSystemOwner: false,
      createdAt: now,
      updatedAt: now,
    });
  });

  const stafDb = testEnv.authenticatedContext(STAF_UID, { email: STAF_EMAIL, email_verified: true }).firestore();
  const kepalaDb = testEnv.authenticatedContext(KEPALA_SIG_UID, { email: KEPALA_SIG_EMAIL, email_verified: true }).firestore();
  const creatorDb = testEnv.authenticatedContext(CREATOR_UID, { email: CREATOR_EMAIL, email_verified: true }).firestore();
  const pendingDb = testEnv.authenticatedContext(PENDING_SIG_UID, { email: PENDING_SIG_EMAIL, email_verified: true }).firestore();
  const bannedDb = testEnv.authenticatedContext(BANNED_SIG_UID, { email: BANNED_SIG_EMAIL, email_verified: true }).firestore();
  const strangerDb = testEnv.authenticatedContext(STRANGER_UID, { email: STRANGER_EMAIL, email_verified: true }).firestore();

  const validSig = (uid, allowReportUse = false, b64Len = 256) => ({
    uid,
    name: "Staf TKJ 1",
    nip: "199001012015011001",
    role: "staf_lab",
    signatureBase64: "A".repeat(b64Len),
    widthPx: 320,
    heightPx: 140,
    allowReportUse,
    updatedAt: now,
  });

  // 1. Owner (approved operator) can create and update own signature
  await assertSucceeds(stafDb.collection("report_signatures").doc(STAF_UID).set(validSig(STAF_UID, false)));
  await assertSucceeds(stafDb.collection("report_signatures").doc(STAF_UID).update({
    allowReportUse: true,
    updatedAt: now,
  }));

  // 2. Another non-creator user (e.g. Kepala Lab) cannot write under another uid,
  //    while Permanent Creator Web can manage (upload/update) signatures for any operator
  await assertFails(kepalaDb.collection("report_signatures").doc(STAF_UID).set(validSig(STAF_UID, true)));
  await assertSucceeds(creatorDb.collection("report_signatures").doc(STAF_UID).set(validSig(STAF_UID, true)));
  await assertSucceeds(creatorDb.collection("report_signatures").doc(STAF_UID).update({
    allowReportUse: false,
    updatedAt: now,
  }));
  // Creator still rejected if d.uid != doc uid or payload violates size/schema limits
  await assertFails(creatorDb.collection("report_signatures").doc(STAF_UID).set(validSig(KEPALA_SIG_UID, true)));
  await assertFails(creatorDb.collection("report_signatures").doc(STAF_UID).set(validSig(STAF_UID, true, 90001)));

  // 3. Another active approved operator & Creator can get (read single doc)
  await assertSucceeds(kepalaDb.collection("report_signatures").doc(STAF_UID).get());
  await assertSucceeds(creatorDb.collection("report_signatures").doc(STAF_UID).get());

  // 4. Non-operator (pending/stranger) and banned user denied get and writes
  await assertFails(pendingDb.collection("report_signatures").doc(STAF_UID).get());
  await assertFails(bannedDb.collection("report_signatures").doc(STAF_UID).get());
  await assertFails(strangerDb.collection("report_signatures").doc(STAF_UID).get());
  await assertFails(pendingDb.collection("report_signatures").doc(PENDING_SIG_UID).set(validSig(PENDING_SIG_UID)));
  await assertFails(bannedDb.collection("report_signatures").doc(BANNED_SIG_UID).set(validSig(BANNED_SIG_UID)));
  await assertFails(strangerDb.collection("report_signatures").doc(STRANGER_UID).set(validSig(STRANGER_UID)));

  // 5. Collection list denied for everyone (even Creator)
  await assertFails(stafDb.collection("report_signatures").get());
  await assertFails(kepalaDb.collection("report_signatures").get());
  await assertFails(creatorDb.collection("report_signatures").get());

  // 6. Oversized (> 90,000) or too-short (< 100) base64 rejected
  await assertFails(kepalaDb.collection("report_signatures").doc(KEPALA_SIG_UID).set(validSig(KEPALA_SIG_UID, false, 90001)));
  await assertFails(kepalaDb.collection("report_signatures").doc(KEPALA_SIG_UID).set(validSig(KEPALA_SIG_UID, false, 50)));

  // 7. Extra unexpected keys rejected (hasOnly)
  await assertFails(
    kepalaDb.collection("report_signatures").doc(KEPALA_SIG_UID).set({
      ...validSig(KEPALA_SIG_UID, false),
      extraField: "not_allowed",
    })
  );

  // 8. Mismatched d.uid != uid rejected
  await assertFails(
    kepalaDb.collection("report_signatures").doc(KEPALA_SIG_UID).set(validSig(STAF_UID, false))
  );

  // 9. Owner or Creator can delete; another non-creator operator cannot delete
  await assertSucceeds(kepalaDb.collection("report_signatures").doc(KEPALA_SIG_UID).set(validSig(KEPALA_SIG_UID, true)));
  await assertFails(kepalaDb.collection("report_signatures").doc(STAF_UID).delete());
  await assertSucceeds(stafDb.collection("report_signatures").doc(STAF_UID).delete());
  await assertSucceeds(creatorDb.collection("report_signatures").doc(KEPALA_SIG_UID).delete());
});

test("School Majors Logo & Report Verifications (live rules): logo limit, immutable code ledger, bounded list", async () => {
  await seedLabAndUsers();
  const PENDING_UID = "pending_verif_uid";
  const PENDING_EMAIL = "pending.verif@smk.sch.id";
  const BANNED_UID = "banned_verif_uid";
  const BANNED_EMAIL = "banned.verif@smk.sch.id";
  const now = new Date(Date.now() - 1000);

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(PENDING_UID).set({
      email: PENDING_EMAIL,
      name: "Pending Verifier",
      role: "staf_lab",
      status: "PENDING_APPROVAL",
      assignedMajorId: "MAJOR_TKJ",
      assignedMajorCode: "TKJ",
      assignedLabIds: ["TKJ1"],
      banned: false,
      isSystemOwner: false,
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("users").doc(BANNED_UID).set({
      email: BANNED_EMAIL,
      name: "Banned Verifier",
      role: "staf_lab",
      status: "ACTIVE",
      assignedMajorId: "MAJOR_TKJ",
      assignedMajorCode: "TKJ",
      assignedLabIds: ["TKJ1"],
      banned: true,
      isSystemOwner: false,
      createdAt: now,
      updatedAt: now,
    });
  });

  const stafDb = testEnv.authenticatedContext(STAF_UID, { email: STAF_EMAIL, email_verified: true }).firestore();
  const creatorDb = testEnv.authenticatedContext(CREATOR_UID, { email: CREATOR_EMAIL, email_verified: true }).firestore();
  const pendingDb = testEnv.authenticatedContext(PENDING_UID, { email: PENDING_EMAIL, email_verified: true }).firestore();
  const bannedDb = testEnv.authenticatedContext(BANNED_UID, { email: BANNED_EMAIL, email_verified: true }).firestore();
  const strangerDb = testEnv.authenticatedContext(STRANGER_UID, { email: STRANGER_EMAIL, email_verified: true }).firestore();

  // 1. SchoolMajor logoBase64: Creator can write valid logo; > 250KB rejected; non-creator rejected
  await assertSucceeds(
    creatorDb.collection("school_majors").doc("MAJOR_TKJ").set({
      code: "TKJ",
      name: "Teknik Komputer dan Jaringan",
      description: "Prodi TKJ",
      logoBase64: "A".repeat(2048),
      updatedAt: now,
    })
  );
  await assertFails(
    creatorDb.collection("school_majors").doc("MAJOR_TKJ").set({
      code: "TKJ",
      name: "Teknik Komputer dan Jaringan",
      description: "Oversize logo",
      logoBase64: "A".repeat(250001),
      updatedAt: now,
    })
  );
  await assertFails(
    stafDb.collection("school_majors").doc("MAJOR_TKJ").set({
      code: "TKJ",
      name: "TKJ",
      logoBase64: "A".repeat(512),
    })
  );

  // 2. Report Verifications: valid immutable record creation
  const CODE_1 = "SLV-A7K9M2P4";
  const CODE_2 = "SLV-B8N4P3Q7";
  const validVerification = (code, uid, docNo = "INV/TKJ1/20261213-0800") => ({
    verificationCode: code,
    docNo,
    reportType: "INVENTORY",
    format: "PDF",
    fileName: "Laporan_Inventaris_TKJ1_20261213.pdf",
    fileSha256: "a".repeat(64),
    labId: "TKJ1",
    labName: "Lab TKJ 1",
    majorId: "MAJOR_TKJ",
    majorCode: "TKJ",
    title: "Laporan Inventaris Lab TKJ 1",
    issuedByUid: uid,
    issuedByName: "Operator Lab",
    issuedByRole: "staf_lab",
    issuedAtMs: Date.now(),
    signerSummary: "Pengelola: Staf TKJ (Digital)",
    itemCount: 12,
    createdAt: now,
  });

  // Operator can create valid record for own uid; Creator can create too
  await assertSucceeds(stafDb.collection("report_verifications").doc(CODE_1).set(validVerification(CODE_1, STAF_UID)));
  await assertSucceeds(creatorDb.collection("report_verifications").doc(CODE_2).set(validVerification(CODE_2, CREATOR_UID, "PGJ-2026-001")));

  // Invalid verification codes, spoofed uid, bad sha256, or extra fields rejected
  await assertFails(stafDb.collection("report_verifications").doc("BADCODE").set(validVerification("BADCODE", STAF_UID)));
  await assertFails(stafDb.collection("report_verifications").doc("SLV-C1D2E3F4").set(validVerification("SLV-C1D2E3F4", CREATOR_UID)));
  await assertFails(
    stafDb.collection("report_verifications").doc("SLV-C1D2E3F4").set({
      ...validVerification("SLV-C1D2E3F4", STAF_UID),
      fileSha256: "short",
    })
  );
  await assertFails(
    stafDb.collection("report_verifications").doc("SLV-C1D2E3F4").set({
      ...validVerification("SLV-C1D2E3F4", STAF_UID),
      tampered: true,
    })
  );

  // Pending, banned, or stranger cannot create or read
  await assertFails(pendingDb.collection("report_verifications").doc("SLV-P1D2E3F4").set(validVerification("SLV-P1D2E3F4", PENDING_UID)));
  await assertFails(bannedDb.collection("report_verifications").doc("SLV-B1D2E3F4").set(validVerification("SLV-B1D2E3F4", BANNED_UID)));
  await assertFails(strangerDb.collection("report_verifications").doc("SLV-S1D2E3F4").set(validVerification("SLV-S1D2E3F4", STRANGER_UID)));

  // Active approved user can get by code and list with limit <= 10; unbounded list fails
  await assertSucceeds(stafDb.collection("report_verifications").doc(CODE_1).get());
  await assertSucceeds(
    stafDb.collection("report_verifications").where("docNo", "==", "INV/TKJ1/20261213-0800").limit(10).get()
  );
  await assertFails(stafDb.collection("report_verifications").get());
  await assertFails(stafDb.collection("report_verifications").where("docNo", "==", "INV/TKJ1/20261213-0800").limit(11).get());
  await assertFails(pendingDb.collection("report_verifications").doc(CODE_1).get());
  await assertFails(bannedDb.collection("report_verifications").doc(CODE_1).get());
  await assertFails(strangerDb.collection("report_verifications").doc(CODE_1).get());

  // Core metadata immutable: nobody (even Creator) can tamper with title/sha256/docNo
  await assertFails(creatorDb.collection("report_verifications").doc(CODE_1).update({ title: "Tampered Title" }));
  await assertFails(creatorDb.collection("report_verifications").doc(CODE_1).update({ fileSha256: "b".repeat(64) }));
  await assertFails(stafDb.collection("report_verifications").doc(CODE_1).set(validVerification(CODE_1, STAF_UID)));

  // Legacy record (no verificationStatus field) defaults to ACTIVE -> non-creator cannot delete
  await assertFails(stafDb.collection("report_verifications").doc(CODE_1).delete());
  await assertSucceeds(creatorDb.collection("report_verifications").doc(CODE_1).delete());
  await assertSucceeds(creatorDb.collection("report_verifications").doc(CODE_2).delete());

  // 3. PENDING -> ACTIVE lifecycle tests
  const CODE_PEND_DEL = "SLV-P9K2M4N8";
  const CODE_PEND_ACT = "SLV-Q7R3T5V9";
  const pendingPayload = (code, uid) => ({
    ...validVerification(code, uid, "INV/TKJ1/20261223-0900"),
    verificationStatus: "PENDING",
    savedToDevice: false,
    sharedConfirmed: false,
    openedExternally: false,
    deliveryTarget: "",
    deliveryConfirmedAtMs: 0,
  });

  // Cannot create PENDING with pre-confirmed delivery flags or non-zero timestamp
  await assertFails(
    stafDb.collection("report_verifications").doc("SLV-BADPEND1").set({
      ...pendingPayload("SLV-BADPEND1", STAF_UID),
      savedToDevice: true,
    })
  );
  await assertFails(
    stafDb.collection("report_verifications").doc("SLV-BADPEND2").set({
      ...pendingPayload("SLV-BADPEND2", STAF_UID),
      deliveryConfirmedAtMs: Date.now(),
    })
  );
  // Cannot create explicitly ACTIVE without any delivery proof flag
  await assertFails(
    stafDb.collection("report_verifications").doc("SLV-BADACT01").set({
      ...pendingPayload("SLV-BADACT01", STAF_UID),
      verificationStatus: "ACTIVE",
    })
  );

  // Valid PENDING create succeeds
  await assertSucceeds(stafDb.collection("report_verifications").doc(CODE_PEND_DEL).set(pendingPayload(CODE_PEND_DEL, STAF_UID)));
  await assertSucceeds(stafDb.collection("report_verifications").doc(CODE_PEND_ACT).set(pendingPayload(CODE_PEND_ACT, STAF_UID)));

  // Another non-creator operator cannot update or delete creator's PENDING doc
  await assertFails(
    pendingDb.collection("report_verifications").doc(CODE_PEND_DEL).delete()
  );
  // Creator (owner) CAN delete own PENDING record
  await assertSucceeds(stafDb.collection("report_verifications").doc(CODE_PEND_DEL).delete());

  // Cannot flip PENDING -> ACTIVE without at least one delivery proof flag
  await assertFails(
    stafDb.collection("report_verifications").doc(CODE_PEND_ACT).update({
      verificationStatus: "ACTIVE",
      deliveryConfirmedAtMs: Date.now(),
    })
  );
  // Owner can activate PENDING -> ACTIVE when savedToDevice is true
  await assertSucceeds(
    stafDb.collection("report_verifications").doc(CODE_PEND_ACT).update({
      verificationStatus: "ACTIVE",
      savedToDevice: true,
      deliveryTarget: "Penyimpanan Perangkat",
      deliveryConfirmedAtMs: Date.now(),
    })
  );
  // Cannot downgrade ACTIVE -> PENDING or flip monotonic proof flags back to false
  await assertFails(
    stafDb.collection("report_verifications").doc(CODE_PEND_ACT).update({
      verificationStatus: "PENDING",
    })
  );
  await assertFails(
    stafDb.collection("report_verifications").doc(CODE_PEND_ACT).update({
      verificationStatus: "ACTIVE",
      savedToDevice: false,
      sharedConfirmed: true,
    })
  );
  // Owner can add secondary proof (sharedConfirmed) while keeping savedToDevice true
  await assertSucceeds(
    stafDb.collection("report_verifications").doc(CODE_PEND_ACT).update({
      verificationStatus: "ACTIVE",
      sharedConfirmed: true,
      deliveryTarget: "WhatsApp (com.whatsapp)",
      deliveryConfirmedAtMs: Date.now(),
    })
  );
  // Owner CANNOT delete once ACTIVE; Permanent Creator Web CAN delete
  await assertFails(stafDb.collection("report_verifications").doc(CODE_PEND_ACT).delete());
  await assertSucceeds(creatorDb.collection("report_verifications").doc(CODE_PEND_ACT).delete());
});

describe("FASE B Hardened Rules (firestore.rules.next)", () => {
  let nextEnv;
  const NEXT_PROJECT_ID = `${PROJECT_ID}-fase-b`;
  const SYSADMIN_UID = "sysadmin_claim_uid";
  const SYSADMIN_EMAIL = "sysadmin.claim@smk.sch.id";
  const FAKE_CREATOR_UID = "fake_creator_uid";
  const FAKE_CREATOR_EMAIL = "fake.creator@smk.sch.id";
  const KEPALA_UID = "kepala_tkj_uid";
  const KEPALA_EMAIL = "kepala.tkj@smk.sch.id";

  async function seedNextFixtures() {
    const now = new Date(Date.now() - 5000);
    await nextEnv.withSecurityRulesDisabled(async (ctx) => {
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
      await db.collection("users").doc(SYSADMIN_UID).set({
        email: SYSADMIN_EMAIL,
        name: "Sysadmin Claim",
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
      await db.collection("users").doc(FAKE_CREATOR_UID).set({
        email: FAKE_CREATOR_EMAIL,
        name: "Creator Role No Claim",
        role: "creator_web",
        status: "ACTIVE",
        assignedMajorId: "MAJOR_TKJ",
        assignedMajorCode: "TKJ",
        assignedLabIds: ["TKJ1"],
        banned: false,
        isSystemOwner: false,
        createdAt: now,
        updatedAt: now,
      });
      await db.collection("users").doc(KEPALA_UID).set({
        email: KEPALA_EMAIL,
        name: "Kepala Lab TKJ",
        role: "kepala_lab_tik",
        status: "ACTIVE",
        assignedMajorId: "MAJOR_TKJ",
        assignedMajorCode: "TKJ",
        assignedLabIds: ["TKJ1"],
        banned: false,
        isSystemOwner: false,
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
      await db.collection("assets").doc("asset_tkj_1").set({
        labId: "TKJ1",
        majorId: "MAJOR_TKJ",
        majorCode: "TKJ",
        code: "AST-TKJ1-001",
        name: "Switch Cisco",
        condition: "GOOD",
        status: "AVAILABLE",
        totalStock: 10,
        availableStock: 10,
        goodCount: 10,
        minorDamageCount: 0,
        heavyDamageCount: 0,
        lostCount: 0,
        createdAt: now,
        updatedAt: now,
      });
    });
  }

  before(async () => {
    const rules = fs.readFileSync("./firestore.rules.next", "utf8");
    nextEnv = await initializeTestEnvironment({
      projectId: NEXT_PROJECT_ID,
      firestore: {
        rules,
        host: emulatorHost,
        port: emulatorPort,
      },
    });
  });

  after(async () => {
    if (nextEnv) {
      await nextEnv.cleanup();
    }
  });

  beforeEach(async () => {
    if (nextEnv) {
      await nextEnv.clearFirestore();
    }
  });

  test("S-01 + S-12: sysadmin custom claim grants admin without hardcoded email; creator_web without claim cannot list/read user PII", async () => {
    await seedNextFixtures();
    const sysadminDb = nextEnv
      .authenticatedContext(SYSADMIN_UID, {
        email: SYSADMIN_EMAIL,
        email_verified: true,
        sysadmin: true,
      })
      .firestore();
    const fakeCreatorDb = nextEnv
      .authenticatedContext(FAKE_CREATOR_UID, {
        email: FAKE_CREATOR_EMAIL,
        email_verified: true,
      })
      .firestore();
    const stafDb = nextEnv
      .authenticatedContext(STAF_UID, {
        email: STAF_EMAIL,
        email_verified: true,
      })
      .firestore();

    await assertSucceeds(sysadminDb.collection("users").get());
    await assertSucceeds(sysadminDb.collection("users").doc(STAF_UID).get());
    await assertSucceeds(
      sysadminDb.collection("labs").doc("TKJ2").set({
        code: "TKJ2",
        name: "Lab TKJ 2",
        majorId: "MAJOR_TKJ",
        majorCode: "TKJ",
        capacity: 32,
      })
    );

    await assertFails(fakeCreatorDb.collection("users").get());
    await assertFails(fakeCreatorDb.collection("users").doc(STAF_UID).get());
    await assertFails(
      fakeCreatorDb.collection("labs").doc("TKJ3").set({
        code: "TKJ3",
        name: "Unauthorized Lab",
        capacity: 20,
      })
    );

    await assertSucceeds(stafDb.collection("users").doc(STAF_UID).get());
    await assertFails(stafDb.collection("users").doc(KEPALA_UID).get());
    await assertFails(stafDb.collection("users").get());
  });

  test("S-03 + D-04 + D-08: documents enforce allowed extensions & allow reviewDueAtMs / folder allowExport", async () => {
    await seedNextFixtures();
    const stafDb = nextEnv
      .authenticatedContext(STAF_UID, {
        email: STAF_EMAIL,
        email_verified: true,
      })
      .firestore();
    const sysadminDb = nextEnv
      .authenticatedContext(SYSADMIN_UID, {
        email: SYSADMIN_EMAIL,
        email_verified: true,
        sysadmin: true,
      })
      .firestore();
    const now = new Date();

    await assertSucceeds(
      stafDb.collection("document_folders").doc("fld_restricted").set({
        name: "SOP Rahasia",
        labId: "TKJ1",
        category: "SOP",
        allowedRoles: ["kepala_lab_tik", "staf_lab", "creator_web"],
        accessKeys: [`USER:${STAF_UID}:TKJ1`, "ROLE:staf_lab:TKJ1", "ROLE:creator_web:TKJ1"],
        allowExport: false,
        createdBy: STAF_UID,
      })
    );

    await assertSucceeds(
      stafDb.collection("documents").doc("doc_valid_pdf").set({
        title: "SOP Lab TKJ 1",
        labId: "TKJ1",
        folderId: "fld_restricted",
        category: "SOP",
        fileName: "sop_router.pdf",
        reviewDueAtMs: Date.now() + 86400000,
        chunkCount: 0,
        fileSizeBytes: 1024,
        uploadedBy: STAF_UID,
        accessKeys: [`USER:${STAF_UID}:TKJ1`, "ROLE:staf_lab:TKJ1"],
        createdAt: now,
        updatedAt: now,
      })
    );

    await assertSucceeds(
      stafDb.collection("documents").doc("doc_valid_pkt").set({
        title: "Topologi Packet Tracer",
        labId: "TKJ1",
        category: "PANDUAN",
        fileName: "vlan_lab.pkt",
        chunkCount: 0,
        fileSizeBytes: 2048,
        uploadedBy: STAF_UID,
        accessKeys: [`USER:${STAF_UID}:TKJ1`],
        createdAt: now,
        updatedAt: now,
      })
    );

    await assertFails(
      stafDb.collection("documents").doc("doc_bad_exe").set({
        title: "Malware",
        labId: "TKJ1",
        fileName: "payload.exe",
        uploadedBy: STAF_UID,
        createdAt: now,
      })
    );
    await assertFails(
      sysadminDb.collection("documents").doc("doc_bad_noext").set({
        title: "Tanpa Ekstensi",
        labId: "TKJ1",
        fileName: "README",
        uploadedBy: SYSADMIN_UID,
        createdAt: now,
      })
    );
  });

  test("S-10 + S-11: audit_logs isolate staf reads to own logs and reject forged GLOBAL/sysadmin actions", async () => {
    await seedNextFixtures();
    const stafDb = nextEnv
      .authenticatedContext(STAF_UID, {
        email: STAF_EMAIL,
        email_verified: true,
      })
      .firestore();
    const kepalaDb = nextEnv
      .authenticatedContext(KEPALA_UID, {
        email: KEPALA_EMAIL,
        email_verified: true,
      })
      .firestore();

    await nextEnv.withSecurityRulesDisabled(async (ctx) => {
      const db = ctx.firestore();
      await db.collection("audit_logs").doc("log_staf_tkj").set({
        actorId: STAF_UID,
        actorName: "Staf TKJ 1",
        actorRole: "staf_lab",
        action: "CREATE_LOAN",
        entityType: "EQUIPMENT_LOAN",
        labId: "TKJ1",
        details: "Membuat pinjaman",
      });
      await db.collection("audit_logs").doc("log_kepala_tkj").set({
        actorId: KEPALA_UID,
        actorName: "Kepala Lab TKJ",
        actorRole: "kepala_lab_tik",
        action: "UPDATE_ASSET",
        entityType: "ASSET",
        labId: "TKJ1",
        details: "Mengubah aset",
      });
      await db.collection("audit_logs").doc("log_tkr").set({
        actorId: "other_tkr_uid",
        actorName: "Kepala TKR",
        actorRole: "kepala_lab_tik",
        action: "UPDATE_ASSET",
        entityType: "ASSET",
        labId: "TKR1",
        details: "TKR",
      });
    });

    await assertSucceeds(stafDb.collection("audit_logs").doc("log_staf_tkj").get());
    await assertFails(stafDb.collection("audit_logs").doc("log_kepala_tkj").get());
    await assertSucceeds(kepalaDb.collection("audit_logs").doc("log_staf_tkj").get());
    await assertFails(kepalaDb.collection("audit_logs").doc("log_tkr").get());

    await assertSucceeds(
      stafDb.collection("audit_logs").doc("log_staf_download_global").set({
        actorId: STAF_UID,
        actorName: "Staf TKJ 1",
        actorRole: "staf_lab",
        action: "DOWNLOAD_DOCUMENT",
        entityType: "DOCUMENT",
        labId: "ALL",
        details: "Mengunduh panduan",
      })
    );
    await assertSucceeds(
      stafDb.collection("audit_logs").doc("log_staf_lab_valid").set({
        actorId: STAF_UID,
        actorName: "Staf TKJ 1",
        actorRole: "staf_lab",
        action: "CREATE_LOAN",
        entityType: "EQUIPMENT_LOAN",
        labId: "TKJ1",
        details: "Mencatat peminjaman",
      })
    );
    await assertFails(
      stafDb.collection("audit_logs").doc("log_staf_forged_global").set({
        actorId: STAF_UID,
        actorName: "Staf TKJ 1",
        actorRole: "staf_lab",
        action: "CREATE_LOAN",
        entityType: "EQUIPMENT_LOAN",
        labId: "GLOBAL",
        details: "Mencoba labId GLOBAL",
      })
    );
    await assertFails(
      stafDb.collection("audit_logs").doc("log_staf_forged_sysadmin_act").set({
        actorId: STAF_UID,
        actorName: "Staf TKJ 1",
        actorRole: "staf_lab",
        action: "CLEAR_DUMMY_DATA",
        entityType: "SYSTEM",
        labId: "TKJ1",
        details: "Mencoba aksi sysadmin",
      })
    );
  });

  test("v3.4.3 S-02 reconciled (.next): staf operator parity across scoped lab CRUD while cross-lab & guards stay strict", async () => {
    await seedNextFixtures();
    const now = new Date();
    const stafDb = nextEnv
      .authenticatedContext(STAF_UID, {
        email: STAF_EMAIL,
        email_verified: true,
      })
      .firestore();

    // Assets: staf operator CAN create, edit, and delete in assigned TKJ1; cross-lab TKR1 denied
    await assertSucceeds(
      stafDb.collection("assets").doc("asset_staf_create").set({
        labId: "TKJ1",
        code: "AST-TKJ1-999",
        name: "Mikrotik Baru",
        condition: "GOOD",
        status: "AVAILABLE",
        totalStock: 5,
        availableStock: 5,
        goodCount: 5,
        minorDamageCount: 0,
        heavyDamageCount: 0,
        lostCount: 0,
        createdAt: now,
        updatedAt: now,
      })
    );
    await assertSucceeds(
      stafDb.collection("assets").doc("asset_tkj_1").update({
        name: "Renamed By Staf",
        totalStock: 12,
        availableStock: 12,
        goodCount: 12,
        minorDamageCount: 0,
        heavyDamageCount: 0,
        lostCount: 0,
        updatedAt: now,
      })
    );
    await assertSucceeds(stafDb.collection("assets").doc("asset_staf_create").delete());
    await assertFails(
      stafDb.collection("assets").doc("asset_tkr_illegal").set({
        labId: "TKR1",
        code: "AST-TKR1-999",
        name: "Unauthorized",
        condition: "GOOD",
        status: "AVAILABLE",
        totalStock: 1,
        availableStock: 1,
        createdAt: now,
        updatedAt: now,
      })
    );

    // Equipment loans: staf CAN update others' loans, return, and delete RETURNED only
    await nextEnv.withSecurityRulesDisabled(async (ctx) => {
      const db = ctx.firestore();
      await db.collection("equipment_loans").doc("loan_active_kepala").set({
        labId: "TKJ1",
        labName: "Lab TKJ 1",
        borrowerName: "Siswa A",
        borrowerType: "STUDENT",
        status: "BORROWED",
        items: [{ assetId: "asset_tkj_1", assetName: "Switch Cisco", quantity: 1, conditionOut: "GOOD", conditionIn: "GOOD" }],
        notes: "",
        createdBy: KEPALA_UID,
      });
    });
    await assertFails(stafDb.collection("equipment_loans").doc("loan_active_kepala").delete());
    await assertSucceeds(
      stafDb.collection("equipment_loans").doc("loan_active_kepala").update({
        borrowerName: "Siswa B",
        status: "RETURNED",
        items: [{ assetId: "asset_tkj_1", assetName: "Switch Cisco", quantity: 1, conditionOut: "GOOD", conditionIn: "GOOD" }],
        returnedAt: now,
        archivedAt: now,
        updatedAt: now,
      })
    );
    await assertSucceeds(stafDb.collection("equipment_loans").doc("loan_active_kepala").delete());

    // Damage reports: staf CAN create, edit, resolve, and delete in assigned TKJ1
    await assertSucceeds(
      stafDb.collection("damage_reports").doc("rep_staf_1").set({
        labId: "TKJ1",
        assetId: "asset_tkj_1",
        description: "Port 1 rusak",
        severity: "LOW",
        status: "VERIFIED",
        actionTaken: "Sedang dicek",
        reportedBy: STAF_UID,
        reportedCondition: "MINOR_DAMAGE",
        affectedQuantity: 1,
        stockSyncState: "APPLIED",
      })
    );
    await assertSucceeds(
      stafDb.collection("damage_reports").doc("rep_staf_1").update({
        status: "RESOLVED",
        actionTaken: "Diganti baru",
        stockSyncState: "RESTORED",
        updatedAt: now,
      })
    );
    await assertSucceeds(stafDb.collection("damage_reports").doc("rep_staf_1").delete());
  });

  test("S-13: global_announcements enforce targetScope isolation on reads", async () => {
    await seedNextFixtures();
    const stafDb = nextEnv
      .authenticatedContext(STAF_UID, {
        email: STAF_EMAIL,
        email_verified: true,
      })
      .firestore();

    await nextEnv.withSecurityRulesDisabled(async (ctx) => {
      const db = ctx.firestore();
      await db.collection("global_announcements").doc("ann_all").set({
        title: "Umum",
        message: "Untuk semua",
        priority: "INFO",
        targetScope: "ALL",
        targetId: "",
        isPinned: false,
        isActive: true,
        expiresAtMs: 0,
        createdBy: SYSADMIN_UID,
        createdByName: "Sysadmin",
      });
      await db.collection("global_announcements").doc("ann_tkr1").set({
        title: "Khusus TKR1",
        message: "Internal TKR1",
        priority: "WARNING",
        targetScope: "LAB",
        targetId: "TKR1",
        isPinned: false,
        isActive: true,
        expiresAtMs: 0,
        createdBy: SYSADMIN_UID,
        createdByName: "Sysadmin",
      });
    });

    await assertSucceeds(stafDb.collection("global_announcements").doc("ann_all").get());
    await assertFails(stafDb.collection("global_announcements").doc("ann_tkr1").get());
  });

  test("Procurement requests (.next rules): sysadmin screening, dual approval & strict guards (a-i)", async () => {
    await seedNextFixtures();
    const KAPROG_UID = "kaprog_next_uid";
    const KAPROG_EMAIL = "kaprog.next@smk.sch.id";
    const now = new Date(Date.now() - 1000);

    await nextEnv.withSecurityRulesDisabled(async (ctx) => {
      await ctx.firestore().collection("users").doc(KAPROG_UID).set({
        email: KAPROG_EMAIL,
        name: "Kaprog Next",
        role: "kaprog",
        status: "ACTIVE",
        assignedMajorId: "MAJOR_TKJ",
        assignedMajorCode: "TKJ",
        assignedLabIds: ["TKJ1"],
        banned: false,
        isSystemOwner: false,
        createdAt: now,
        updatedAt: now,
      });
    });

    const stafDb = nextEnv.authenticatedContext(STAF_UID, { email: STAF_EMAIL, email_verified: true }).firestore();
    const kepalaDb = nextEnv.authenticatedContext(KEPALA_UID, { email: KEPALA_EMAIL, email_verified: true }).firestore();
    const kaprogDb = nextEnv.authenticatedContext(KAPROG_UID, { email: KAPROG_EMAIL, email_verified: true }).firestore();
    const fakeCreatorDb = nextEnv.authenticatedContext(FAKE_CREATOR_UID, { email: FAKE_CREATOR_EMAIL, email_verified: true }).firestore();
    const sysadminDb = nextEnv.authenticatedContext(SYSADMIN_UID, { email: SYSADMIN_EMAIL, email_verified: true, sysadmin: true }).firestore();

    const makeDoc = (uid, role, labId = "TKJ1", status = "SUBMITTED") => ({
      requestNo: `PGJ-20261209-${uid.slice(0, 4).toUpperCase()}`,
      labId,
      labName: "Lab TKJ 1",
      majorId: "MAJOR_TKJ",
      majorCode: "TKJ",
      title: "Pengadaan Tang Crimping",
      reason: "Praktik LAN",
      priority: "NORMAL",
      items: [{ name: "Tang Crimping", itemType: "EQUIPMENT", category: "Alat", quantity: 5, unit: "unit", estUnitPrice: 150000, specification: "RJ45" }],
      status,
      approvals: {
        kepalaLab: { state: "PENDING", byUid: "", byName: "", byRole: "", at: null, note: "" },
        kaprog: { state: "PENDING", byUid: "", byName: "", byRole: "", at: null, note: "" },
      },
      itemDecisions: {},
      creatorReview: { state: "", byUid: "", byName: "", byRole: "", at: null, note: "" },
      timeline: [],
      revisionCount: 0,
      createdBy: uid,
      createdByName: uid,
      createdByRole: role,
      submittedAt: status === "SUBMITTED" ? now : null,
      createdAt: now,
      updatedAt: now,
    });

    // Staf create & cross-lab denied
    await assertSucceeds(stafDb.collection("procurement_requests").doc("next_req_1").set(makeDoc(STAF_UID, "staf_lab", "TKJ1", "SUBMITTED")));
    await assertFails(stafDb.collection("procurement_requests").doc("next_req_tkr").set(makeDoc(STAF_UID, "staf_lab", "TKR1", "SUBMITTED")));

    // Staf & Kepala cannot cross-approve stages
    await assertFails(stafDb.collection("procurement_requests").doc("next_req_1").update({
      "approvals.kepalaLab": { state: "APPROVED", byUid: STAF_UID, byName: "Staf", byRole: "staf_lab", at: now, note: "" },
      status: "SUBMITTED",
    }));
    await assertFails(kepalaDb.collection("procurement_requests").doc("next_req_1").update({
      "approvals.kaprog": { state: "APPROVED", byUid: KEPALA_UID, byName: "Kepala", byRole: "kepala_lab_tik", at: now, note: "" },
      status: "SUBMITTED",
    }));

    // Parallel approval to APPROVED
    await assertSucceeds(kepalaDb.collection("procurement_requests").doc("next_req_1").update({
      "approvals.kepalaLab": { state: "APPROVED", byUid: KEPALA_UID, byName: "Kepala", byRole: "kepala_lab_tik", at: now, note: "" },
      status: "SUBMITTED",
      updatedAt: now,
    }));
    await assertSucceeds(kaprogDb.collection("procurement_requests").doc("next_req_1").update({
      "approvals.kaprog": { state: "APPROVED", byUid: KAPROG_UID, byName: "Kaprog", byRole: "kaprog", at: now, note: "" },
      status: "APPROVED",
      updatedAt: now,
    }));

    // creator_web without sysadmin claim CANNOT screen; sysadmin CAN screen; sysadmin CANNOT tamper items
    await assertFails(fakeCreatorDb.collection("procurement_requests").doc("next_req_1").update({
      itemDecisions: { "0": { decision: "ACCEPTED", note: "" } },
      status: "SCREENED",
      creatorReview: { state: "SCREENED", byUid: FAKE_CREATOR_UID, byName: "Fake", byRole: "creator_web", at: now, note: "" },
      updatedAt: now,
    }));
    await assertFails(sysadminDb.collection("procurement_requests").doc("next_req_1").update({
      items: [{ name: "Tampered", itemType: "EQUIPMENT", category: "Alat", quantity: 1, unit: "unit", estUnitPrice: 0, specification: "" }],
      itemDecisions: { "0": { decision: "ACCEPTED", note: "" } },
      status: "SCREENED",
      creatorReview: { state: "SCREENED", byUid: SYSADMIN_UID, byName: "Sysadmin", byRole: "creator_web", at: now, note: "" },
      updatedAt: now,
    }));
    await assertSucceeds(sysadminDb.collection("procurement_requests").doc("next_req_1").update({
      itemDecisions: { "0": { decision: "ACCEPTED", note: "OK" } },
      status: "SCREENED",
      creatorReview: { state: "SCREENED", byUid: SYSADMIN_UID, byName: "Sysadmin", byRole: "creator_web", at: now, note: "Approved" },
      updatedAt: now,
    }));

    // Draft delete only by owner or sysadmin
    await assertSucceeds(stafDb.collection("procurement_requests").doc("next_draft").set(makeDoc(STAF_UID, "staf_lab", "TKJ1", "DRAFT")));
    await assertFails(stafDb.collection("procurement_requests").doc("next_req_1").delete());
    await assertSucceeds(stafDb.collection("procurement_requests").doc("next_draft").delete());

    // Sysadmin bypass & negative guards on .next rules
    await assertSucceeds(stafDb.collection("procurement_requests").doc("next_bypass").set(makeDoc(STAF_UID, "staf_lab", "TKJ1", "SUBMITTED")));
    await assertFails(sysadminDb.collection("procurement_requests").doc("next_bypass").update({
      itemDecisions: { "0": { decision: "ACCEPTED", note: "" } },
      status: "SCREENED",
      creatorReview: { state: "SCREENED", byUid: SYSADMIN_UID, byName: "Sysadmin", byRole: "creator_web", at: now, note: "Tanpa skip" },
      updatedAt: now,
    }));
    await assertFails(sysadminDb.collection("procurement_requests").doc("next_bypass").update({
      approvals: {
        kepalaLab: { state: "SKIPPED", byUid: "SYSTEM_POLICY", byName: "Fake", byRole: "creator_web", at: now, note: "Palsu" },
        kaprog: { state: "SKIPPED", byUid: "SYSTEM_POLICY", byName: "Fake", byRole: "creator_web", at: now, note: "Palsu" },
      },
      itemDecisions: { "0": { decision: "ACCEPTED", note: "" } },
      status: "SCREENED",
      creatorReview: { state: "SCREENED", byUid: SYSADMIN_UID, byName: "Sysadmin", byRole: "creator_web", at: now, note: "Palsu" },
      updatedAt: now,
    }));
    await assertFails(fakeCreatorDb.collection("procurement_requests").doc("next_bypass").update({
      approvals: {
        kepalaLab: { state: "SKIPPED", byUid: FAKE_CREATOR_UID, byName: "Fake", byRole: "creator_web", at: now, note: "No claim" },
        kaprog: { state: "SKIPPED", byUid: FAKE_CREATOR_UID, byName: "Fake", byRole: "creator_web", at: now, note: "No claim" },
      },
      itemDecisions: { "0": { decision: "ACCEPTED", note: "" } },
      status: "SCREENED",
      creatorReview: { state: "SCREENED", byUid: FAKE_CREATOR_UID, byName: "Fake", byRole: "creator_web", at: now, note: "No claim" },
      updatedAt: now,
    }));
    await assertSucceeds(sysadminDb.collection("procurement_requests").doc("next_bypass").update({
      approvals: {
        kepalaLab: { state: "SKIPPED", byUid: SYSADMIN_UID, byName: "Sysadmin", byRole: "creator_web", at: now, note: "Bypass sah" },
        kaprog: { state: "SKIPPED", byUid: SYSADMIN_UID, byName: "Sysadmin", byRole: "creator_web", at: now, note: "Bypass sah" },
      },
      itemDecisions: { "0": { decision: "ACCEPTED", note: "OK" } },
      status: "SCREENED",
      creatorReview: { state: "SCREENED", byUid: SYSADMIN_UID, byName: "Sysadmin", byRole: "creator_web", at: now, note: "Bypass sah" },
      updatedAt: now,
    }));
  });
});

test("holidays_cache: active authenticated users can read 4-digit year docs, all client writes denied", async () => {
  await seedLabAndUsers();
  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context.firestore().collection("holidays_cache").doc("2026").set({
      year: 2026,
      provider: "apiindonesia",
      updatedAt: "2026-12-20T05:00:00.000Z",
      holidays: [{ date: "2026-01-01", name: "Tahun Baru 2026 Masehi", isJointLeave: false }],
    });
  });

  const stafDb = testEnv.authenticatedContext(STAF_UID, { email: STAF_EMAIL, email_verified: true }).firestore();
  const creatorDb = testEnv.authenticatedContext(CREATOR_UID, { email: CREATOR_EMAIL, email_verified: true }).firestore();
  const unauthDb = testEnv.unauthenticatedContext().firestore();

  await assertSucceeds(stafDb.collection("holidays_cache").doc("2026").get());
  await assertSucceeds(creatorDb.collection("holidays_cache").doc("2026").get());
  await assertFails(unauthDb.collection("holidays_cache").doc("2026").get());
  await assertFails(stafDb.collection("holidays_cache").doc("bad-id").get());

  // Seluruh operasi tulis dari klien ditolak (hanya Admin SDK server-side)
  await assertFails(creatorDb.collection("holidays_cache").doc("2026").set({
    year: 2026,
    provider: "apiindonesia",
    updatedAt: "2026-12-20T06:00:00.000Z",
    holidays: [],
  }));
  await assertFails(stafDb.collection("holidays_cache").doc("2027").set({ year: 2027, holidays: [] }));
  await assertFails(creatorDb.collection("holidays_cache").doc("2026").delete());
});

test("users legal consent: active user can update own valid consent fields without privilege escalation", async () => {
  await seedLabAndUsers();
  const stafDb = testEnv.authenticatedContext(STAF_UID, { email: STAF_EMAIL, email_verified: true }).firestore();
  const nowMs = Date.now();

  // Allowed: active user records own valid legal acceptance
  await assertSucceeds(
    stafDb.collection("users").doc(STAF_UID).update({
      legalAcceptedVersion: 1,
      acceptedTermsVersion: "1.0",
      acceptedPrivacyVersion: "1.0",
      legalAcceptedAtMs: nowMs,
    })
  );

  // Denied: privilege escalation alongside legal consent
  await assertFails(
    stafDb.collection("users").doc(STAF_UID).update({
      legalAcceptedVersion: 2,
      role: "creator_web",
    })
  );
  await assertFails(
    stafDb.collection("users").doc(STAF_UID).update({
      legalAcceptedVersion: 2,
      assignedLabIds: ["LAB-TKJ-1", "LAB-TKR-1"],
    })
  );

  // Denied: updating another user's legal consent
  await assertFails(
    stafDb.collection("users").doc(CREATOR_UID).update({
      legalAcceptedVersion: 1,
      acceptedTermsVersion: "1.0",
      acceptedPrivacyVersion: "1.0",
      legalAcceptedAtMs: nowMs,
    })
  );

  // Denied: invalid types or out-of-range version/timestamp
  await assertFails(
    stafDb.collection("users").doc(STAF_UID).update({
      legalAcceptedVersion: -1,
    })
  );
  await assertFails(
    stafDb.collection("users").doc(STAF_UID).update({
      legalAcceptedVersion: 1001,
    })
  );
  await assertFails(
    stafDb.collection("users").doc(STAF_UID).update({
      legalAcceptedVersion: "1",
    })
  );
  await assertFails(
    stafDb.collection("users").doc(STAF_UID).update({
      legalAcceptedAtMs: -100,
    })
  );
  await assertFails(
    stafDb.collection("users").doc(STAF_UID).update({
      acceptedTermsVersion: "x".repeat(33),
    })
  );
});
