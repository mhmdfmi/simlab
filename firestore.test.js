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

  test("S-02: field-level role protection on assets, equipment_loans, and damage_reports preserves Staf transactions", async () => {
    await seedNextFixtures();
    const now = new Date();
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

    // Assets: staf cannot create or rename/alter totalStock, CAN sync stock during transactions
    await assertFails(
      stafDb.collection("assets").doc("asset_staf_create").set({
        labId: "TKJ1",
        code: "AST-TKJ1-999",
        name: "Unauthorized",
        condition: "GOOD",
        status: "AVAILABLE",
        totalStock: 1,
        availableStock: 1,
        createdAt: now,
        updatedAt: now,
      })
    );
    await assertFails(
      stafDb.collection("assets").doc("asset_tkj_1").update({
        name: "Renamed By Staf",
        updatedAt: now,
      })
    );
    await assertFails(
      stafDb.collection("assets").doc("asset_tkj_1").update({
        totalStock: 99,
        availableStock: 99,
        goodCount: 99,
        updatedAt: now,
      })
    );
    await assertSucceeds(
      stafDb.collection("assets").doc("asset_tkj_1").update({
        condition: "MINOR_DAMAGE",
        status: "AVAILABLE",
        totalStock: 10,
        availableStock: 9,
        goodCount: 9,
        minorDamageCount: 1,
        heavyDamageCount: 0,
        lostCount: 0,
        updatedAt: now,
      })
    );
    await assertSucceeds(
      kepalaDb.collection("assets").doc("asset_tkj_2").set({
        labId: "TKJ1",
        code: "AST-TKJ1-002",
        name: "Router Mikrotik",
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

    // Equipment loans: staf can return active loan, cannot reopen RETURNED loan or tamper other's loan metadata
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
    await assertFails(
      stafDb.collection("equipment_loans").doc("loan_active_kepala").update({
        borrowerName: "Tampered",
        updatedAt: now,
      })
    );
    await assertSucceeds(
      stafDb.collection("equipment_loans").doc("loan_active_kepala").update({
        status: "RETURNED",
        items: [{ assetId: "asset_tkj_1", assetName: "Switch Cisco", quantity: 1, conditionOut: "GOOD", conditionIn: "GOOD" }],
        returnedAt: now,
        archivedAt: now,
        updatedAt: now,
      })
    );
    await assertFails(
      stafDb.collection("equipment_loans").doc("loan_active_kepala").update({
        status: "BORROWED",
        updatedAt: now,
      })
    );

    // Damage reports: staf creates PENDING & edits own PENDING desc/severity; only admin resolves
    await assertSucceeds(
      stafDb.collection("damage_reports").doc("rep_staf_1").set({
        labId: "TKJ1",
        assetId: "asset_tkj_1",
        description: "Port 1 rusak",
        severity: "LOW",
        status: "PENDING",
        actionTaken: "",
        reportedBy: STAF_UID,
        reportedCondition: "MINOR_DAMAGE",
        affectedQuantity: 1,
        stockSyncState: "APPLIED",
      })
    );
    await assertSucceeds(
      stafDb.collection("damage_reports").doc("rep_staf_1").update({
        description: "Port 1 & 2 rusak",
        severity: "MEDIUM",
        updatedAt: now,
      })
    );
    await assertFails(
      stafDb.collection("damage_reports").doc("rep_staf_1").update({
        status: "RESOLVED",
        actionTaken: "Self-approved",
        updatedAt: now,
      })
    );
    await assertSucceeds(
      kepalaDb.collection("damage_reports").doc("rep_staf_1").update({
        status: "RESOLVED",
        actionTaken: "Diganti baru",
        stockSyncState: "RESTORED",
        updatedAt: now,
      })
    );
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
});


