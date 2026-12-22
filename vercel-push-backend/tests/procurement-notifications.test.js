const test = require("node:test");
const assert = require("node:assert/strict");
const {
  CREATOR_GLOBAL_TOPIC,
  AUDIENCE_ROLES,
  buildRoleBuckets,
} = require("../lib/procurement-notifications");
const { createHandler } = require("../api/dispatch-notification");

const TKJ_LAB = {
  code: "LAB_TKJ_1",
  name: "Lab TKJ 1",
  majorId: "major_tkj",
  majorCode: "TKJ",
  isSharedRoom: false,
};

const SHARED_LAB = {
  code: "LAB_UMUM",
  name: "Lab Umum",
  majorId: "ALL_MAJORS",
  majorCode: "UMUM",
  isSharedRoom: true,
};

const BASE_USERS = [
  { id: "staff_1", role: "staf_lab", status: "ACTIVE", banned: false, assignedLabIds: ["LAB_TKJ_1"], assignedMajorCode: "TKJ", name: "Staf Satu" },
  { id: "staff_2", role: "staf_lab", status: "ACTIVE", banned: false, assignedLabIds: ["LAB_TKJ_1"], assignedMajorCode: "TKJ", name: "Staf Dua" },
  { id: "kalab_1", role: "kepala_lab", status: "ACTIVE", banned: false, assignedLabIds: ["LAB_TKJ_1"], assignedMajorCode: "TKJ", name: "Kepala Lab TKJ" },
  { id: "kaprog_1", role: "kaprog", status: "ACTIVE", banned: false, assignedLabIds: [], assignedMajorCode: "TKJ", name: "Kaprog TKJ" },
  { id: "rpl_kalab", role: "kepala_lab", status: "ACTIVE", banned: false, assignedLabIds: ["LAB_RPL_1"], assignedMajorCode: "RPL", name: "Kepala Lab RPL" },
  { id: "banned_kalab", role: "kepala_lab", status: "ACTIVE", banned: true, assignedLabIds: ["LAB_TKJ_1"], assignedMajorCode: "TKJ", name: "Banned" },
  { id: "pending_staff", role: "staf_lab", status: "PENDING", banned: false, assignedLabIds: ["LAB_TKJ_1"], assignedMajorCode: "TKJ", name: "Pending" },
  { id: "creator_1", role: "creator_web", email: "muhamadfahmi3240@gmail.com", status: "ACTIVE", banned: false, assignedLabIds: [], assignedMajorCode: "" },
];

const BASE_REQUEST = {
  requestNo: "REQ-2026-001",
  title: "Switch Gigabit 24 Port",
  labId: "LAB_TKJ_1",
  labName: "Lab TKJ 1",
  majorId: "major_tkj",
  majorCode: "TKJ",
  status: "SUBMITTED",
  createdBy: "staff_1",
  items: [{ name: "Switch" }, { name: "Kabel Cat6" }],
  revisionCount: 0,
};

test("staff submit sends APPROVAL to Kepala Lab & Kaprog, and FILTER to Creator Web", () => {
  const buckets = buildRoleBuckets({
    event: "SUBMIT",
    requestId: "req1",
    eventKey: "req1_sub_0",
    requestData: BASE_REQUEST,
    labData: TKJ_LAB,
    actorUid: "staff_1",
    actorName: "Staf Satu",
    actorRole: "staf_lab",
    activeUsers: BASE_USERS,
  });

  assert.equal(buckets.length, 2);
  const approval = buckets.find((b) => b.audienceRole === AUDIENCE_ROLES.APPROVAL);
  const filter = buckets.find((b) => b.audienceRole === AUDIENCE_ROLES.FILTER);

  assert.ok(approval);
  assert.deepEqual(approval.targetUserIds.sort(), ["kalab_1", "kaprog_1"]);
  assert.deepEqual(approval.targetKeys.sort(), ["USER_kalab_1", "USER_kaprog_1"]);
  assert.match(approval.summary, /Mohon approval/i);

  assert.ok(filter);
  assert.deepEqual(filter.targetKeys, [CREATOR_GLOBAL_TOPIC]);
  assert.match(filter.summary, /difilter/i);
});

test("kepala lab submit sends APPROVAL_OPTIONAL to Kaprog, INFO to Staff, and FILTER to Creator Web", () => {
  const buckets = buildRoleBuckets({
    event: "SUBMIT",
    requestId: "req2",
    eventKey: "req2_sub_0",
    requestData: { ...BASE_REQUEST, createdBy: "kalab_1" },
    labData: TKJ_LAB,
    actorUid: "kalab_1",
    actorName: "Kepala Lab TKJ",
    actorRole: "kepala_lab",
    activeUsers: BASE_USERS,
  });

  assert.equal(buckets.length, 3);
  const optApproval = buckets.find((b) => b.audienceRole === AUDIENCE_ROLES.APPROVAL_OPTIONAL);
  const info = buckets.find((b) => b.audienceRole === AUDIENCE_ROLES.INFO);
  const filter = buckets.find((b) => b.audienceRole === AUDIENCE_ROLES.FILTER);

  assert.deepEqual(optApproval.targetUserIds, ["kaprog_1"]);
  assert.match(optApproval.summary, /opsional/i);
  assert.deepEqual(info.targetUserIds.sort(), ["staff_1", "staff_2"]);
  assert.match(info.summary, /Tidak memerlukan approval/i);
  assert.deepEqual(filter.targetKeys, [CREATOR_GLOBAL_TOPIC]);
});

test("kaprog revise sends APPROVAL_OPTIONAL to Kepala Lab, INFO to Staff, and FILTER to Creator Web", () => {
  const buckets = buildRoleBuckets({
    event: "REVISE",
    requestId: "req3",
    eventKey: "req3_rev_1",
    requestData: { ...BASE_REQUEST, createdBy: "kaprog_1", revisionCount: 1 },
    labData: TKJ_LAB,
    actorUid: "kaprog_1",
    actorName: "Kaprog TKJ",
    actorRole: "kaprog",
    activeUsers: BASE_USERS,
  });

  assert.equal(buckets.length, 3);
  const optApproval = buckets.find((b) => b.audienceRole === AUDIENCE_ROLES.APPROVAL_OPTIONAL);
  const info = buckets.find((b) => b.audienceRole === AUDIENCE_ROLES.INFO);
  const filter = buckets.find((b) => b.audienceRole === AUDIENCE_ROLES.FILTER);

  assert.deepEqual(optApproval.targetUserIds, ["kalab_1"]);
  assert.equal(optApproval.action, "UPDATE");
  assert.deepEqual(info.targetUserIds.sort(), ["staff_1", "staff_2"]);
  assert.deepEqual(filter.targetKeys, [CREATOR_GLOBAL_TOPIC]);
});

test("full approval sends INFO to team & requester plus FILTER ready-to-screen to Creator Web", () => {
  const buckets = buildRoleBuckets({
    event: "APPROVE",
    requestId: "req4",
    eventKey: "req4_app_1",
    requestData: { ...BASE_REQUEST, status: "APPROVED" },
    labData: TKJ_LAB,
    actorUid: "kalab_1",
    actorName: "Kepala Lab TKJ",
    actorRole: "kepala_lab",
    note: "Sesuai kebutuhan praktikum",
    activeUsers: BASE_USERS,
  });

  const info = buckets.find((b) => b.audienceRole === AUDIENCE_ROLES.INFO);
  const filter = buckets.find((b) => b.audienceRole === AUDIENCE_ROLES.FILTER);

  assert.deepEqual(info.targetUserIds.sort(), ["kaprog_1", "staff_1", "staff_2"]);
  assert.match(info.summary, /disetujui penuh/i);
  assert.ok(filter);
  assert.match(filter.summary, /Siap difilter/i);
});

test("bypass screen sends INFO with accepted/total summary to lab users and requester", () => {
  const buckets = buildRoleBuckets({
    event: "BYPASS_SCREEN",
    requestId: "req5",
    eventKey: "req5_byp_1",
    requestData: {
      ...BASE_REQUEST,
      status: "SCREENED",
      itemDecisions: { "0": { decision: "ACCEPTED" }, "1": { decision: "REJECTED" } },
    },
    labData: TKJ_LAB,
    actorUid: "creator_1",
    actorName: "Creator Web",
    actorRole: "creator_web",
    note: "Prioritas tinggi",
    activeUsers: BASE_USERS,
  });

  assert.equal(buckets.length, 1);
  assert.equal(buckets[0].audienceRole, AUDIENCE_ROLES.INFO);
  assert.deepEqual(buckets[0].targetUserIds.sort(), ["kalab_1", "kaprog_1", "staff_1", "staff_2"]);
  assert.match(buckets[0].summary, /1\/2 item diterima/i);
});

test("shared lab only targets users explicitly assigned to that lab", () => {
  const sharedUsers = [
    { id: "u_shared", role: "kepala_lab", status: "ACTIVE", banned: false, assignedLabIds: ["LAB_UMUM"], assignedMajorCode: "TKJ" },
    { id: "u_not_assigned", role: "kaprog", status: "ACTIVE", banned: false, assignedLabIds: ["LAB_RPL_1"], assignedMajorCode: "UMUM" },
  ];
  const buckets = buildRoleBuckets({
    event: "SUBMIT",
    requestId: "req6",
    eventKey: "req6_sub_0",
    requestData: { ...BASE_REQUEST, labId: "LAB_UMUM", majorId: "ALL_MAJORS", majorCode: "UMUM", createdBy: "u_staff" },
    labData: SHARED_LAB,
    actorUid: "u_staff",
    actorName: "Staf Umum",
    actorRole: "staf_lab",
    activeUsers: sharedUsers,
  });

  const approval = buckets.find((b) => b.audienceRole === AUDIENCE_ROLES.APPROVAL);
  assert.deepEqual(approval.targetUserIds, ["u_shared"]);
});

test("large recipient lists chunk targetKeys to stay within Firestore 16-key limit", () => {
  const manyStaff = Array.from({ length: 18 }, (_, i) => ({
    id: `staff_${i}`,
    role: "staf_lab",
    status: "ACTIVE",
    banned: false,
    assignedLabIds: ["LAB_TKJ_1"],
    assignedMajorCode: "TKJ",
  }));
  const buckets = buildRoleBuckets({
    event: "SUBMIT",
    requestId: "req7",
    eventKey: "req7_sub_0",
    requestData: { ...BASE_REQUEST, createdBy: "kalab_1" },
    labData: TKJ_LAB,
    actorUid: "kalab_1",
    actorName: "Kepala Lab",
    actorRole: "kepala_lab",
    activeUsers: manyStaff,
  });

  const infoBuckets = buckets.filter((b) => b.audienceRole === AUDIENCE_ROLES.INFO);
  assert.equal(infoBuckets.length, 2);
  assert.equal(infoBuckets[0].targetKeys.length, 15);
  assert.equal(infoBuckets[1].targetKeys.length, 3);
});

function createProcurementMockDb({ users = [], labs = {}, requests = {} }) {
  const notifStore = new Map();
  const userMap = new Map(users.map((u) => [u.id, { ...u }]));
  const labMap = new Map(Object.entries(labs));
  const reqMap = new Map(Object.entries(requests));

  function makeSnap(id, data, ref) {
    return {
      id,
      ref,
      exists: data !== undefined,
      data: () => (data ? { ...data } : undefined),
      get: (field) => (data ? data[field] : undefined),
    };
  }

  return {
    _notifications: notifStore,
    collection(colName) {
      return {
        where(field, op, val) {
          return {
            async get() {
              if (colName !== "users" || op !== "==") return { empty: true, docs: [] };
              const docs = [];
              for (const [id, data] of userMap.entries()) {
                if (data[field] === val) docs.push(makeSnap(id, data, { id }));
              }
              return { empty: docs.length === 0, docs };
            },
          };
        },
        doc(docId) {
          const ref = {
            id: docId,
            async get() {
              if (colName === "users") return makeSnap(docId, userMap.get(docId), ref);
              if (colName === "labs") return makeSnap(docId, labMap.get(docId), ref);
              if (colName === "procurement_requests") return makeSnap(docId, reqMap.get(docId), ref);
              if (colName === "lab_notifications") return makeSnap(docId, notifStore.get(docId), ref);
              return makeSnap(docId, undefined, ref);
            },
            async set(data) {
              if (colName === "lab_notifications") notifStore.set(docId, { ...data });
            },
            async update(data) {
              if (colName === "lab_notifications") {
                notifStore.set(docId, { ...(notifStore.get(docId) || {}), ...data });
              }
            },
            collection() {
              return {
                async get() {
                  return { empty: true, docs: [] };
                },
              };
            },
          };
          return ref;
        },
      };
    },
    async runTransaction(fn) {
      const tx = {
        get: async (ref) => ref.get(),
        set: (ref, data) => notifStore.set(ref.id, { ...data }),
        update: (ref, data) => notifStore.set(ref.id, { ...(notifStore.get(ref.id) || {}), ...data }),
      };
      return fn(tx);
    },
  };
}

function createMockRes() {
  return {
    statusCode: 200,
    body: null,
    setHeader() {},
    status(c) {
      this.statusCode = c;
      return this;
    },
    json(p) {
      this.body = p;
      return this;
    },
  };
}

test("dispatch-notification procurement_event writes bucket docs and sends tailored FCM topics", async () => {
  const sent = [];
  const db = createProcurementMockDb({
    users: BASE_USERS,
    labs: { LAB_TKJ_1: TKJ_LAB },
    requests: { req_e2e: BASE_REQUEST },
  });

  const handler = createHandler({
    appCheckMode: "off",
    FieldValue: {
      serverTimestamp: () => "TS",
      increment: (n) => n,
    },
    ensureAdminInitialized: () => ({
      auth: {
        verifyIdToken: async () => ({
          uid: "staff_1",
          email: "staff1@example.com",
          name: "Staf Satu",
        }),
      },
      db,
      FieldValue: {
        serverTimestamp: () => "TS",
        increment: (n) => n,
      },
      messaging: {
        send: async (msg) => {
          sent.push(msg);
          return "ok";
        },
        sendEachForMulticast: async (msg) => ({
          responses: msg.tokens.map(() => ({ success: true })),
        }),
      },
    }),
  });

  const res = createMockRes();
  await handler(
    {
      method: "POST",
      headers: { authorization: "Bearer valid" },
      body: {
        mode: "procurement_event",
        requestId: "req_e2e",
        event: "SUBMIT",
        eventKey: "req_e2e_sub_0",
      },
    },
    res
  );

  assert.equal(res.statusCode, 200);
  assert.equal(res.body.ok, true);
  assert.equal(res.body.dispatchedBuckets, 2);
  assert.equal(db._notifications.size, 2);

  const approvalSend = sent.find((m) => m.data.audienceRole === "APPROVAL");
  const filterSend = sent.find((m) => m.data.audienceRole === "FILTER");
  assert.ok(approvalSend);
  assert.ok(filterSend);
  assert.equal(filterSend.topic, CREATOR_GLOBAL_TOPIC);
});

test("dispatch-notification procurement_event rejects non-approver calling APPROVE", async () => {
  const db = createProcurementMockDb({
    users: BASE_USERS,
    labs: { LAB_TKJ_1: TKJ_LAB },
    requests: { req_e2e: BASE_REQUEST },
  });
  const handler = createHandler({
    appCheckMode: "off",
    ensureAdminInitialized: () => ({
      auth: {
        verifyIdToken: async () => ({ uid: "staff_1", email: "staff1@example.com" }),
      },
      db,
      FieldValue: { serverTimestamp: () => "TS", increment: (n) => n },
      messaging: { send: async () => "ok", sendEachForMulticast: async () => ({ responses: [] }) },
    }),
  });

  const res = createMockRes();
  await handler(
    {
      method: "POST",
      headers: { authorization: "Bearer valid" },
      body: {
        mode: "procurement_event",
        requestId: "req_e2e",
        event: "APPROVE",
      },
    },
    res
  );

  assert.equal(res.statusCode, 403);
  assert.equal(res.body.ok, false);
});
