const test = require("node:test");
const assert = require("node:assert/strict");
const { createHandler: rawCreateHandler } = require("../api/dispatch-notification");
const createHandler = (deps = {}) => rawCreateHandler({ appCheckMode: "off", ...deps });

function createMockRes() {
  return {
    statusCode: 200,
    headers: {},
    body: null,
    setHeader(k, v) {
      this.headers[k] = v;
    },
    status(code) {
      this.statusCode = code;
      return this;
    },
    json(payload) {
      this.body = payload;
      return this;
    },
  };
}

test("dispatch handler rejects non-POST with 405", async () => {
  const handler = createHandler();
  const res = createMockRes();
  await handler({ method: "GET", headers: {} }, res);
  assert.equal(res.statusCode, 405);
  assert.equal(res.body.ok, false);
});

test("dispatch handler returns 401 when Firebase ID token header is missing", async () => {
  const handler = createHandler({
    ensureAdminInitialized: () => ({
      auth: { verifyIdToken: async () => ({ uid: "u1" }) },
      db: {},
      messaging: {},
    }),
  });
  const res = createMockRes();
  await handler({ method: "POST", headers: {}, body: { notifId: "n1" } }, res);
  assert.equal(res.statusCode, 401);
});

test("dispatch handler test_self sends FCM data payload to caller token and USER_<uid> topic", async () => {
  const sentTopics = [];
  let multicastPayload = null;
  const handler = createHandler({
    ensureAdminInitialized: () => ({
      auth: {
        verifyIdToken: async () => ({
          uid: "uid_creator_123",
          name: "Creator Web",
          email: "muhamadfahmi3240@gmail.com",
        }),
      },
      db: {
        collection: () => ({
          doc: () => ({
            collection: () => ({
              get: async () => ({ empty: true, docs: [] }),
            }),
          }),
        }),
      },
      messaging: {
        sendEachForMulticast: async (msg) => {
          multicastPayload = msg;
          return { responses: msg.tokens.map(() => ({ success: true })) };
        },
        send: async (msg) => {
          sentTopics.push(msg);
          return "msg-id-1";
        },
      },
    }),
  });

  const res = createMockRes();
  await handler(
    {
      method: "POST",
      headers: { authorization: "Bearer fake-token" },
      body: { mode: "test_self", testToken: "valid_device_fcm_token_string_1234567890" },
    },
    res
  );

  assert.equal(res.statusCode, 200);
  assert.equal(res.body.ok, true);
  assert.equal(res.body.status, "test_dispatched");
  assert.equal(res.body.tokenSent, true);
  assert.equal(res.body.topicSent, true);
  assert.equal(multicastPayload.data.isTest, "true");
  assert.equal(multicastPayload.android.priority, "high");
  assert.equal(sentTopics[0].topic, "USER_uid_creator_123");
});

function createDispatchMockDb({ users = {}, labs = {}, notifications = {} }) {
  const notifStore = new Map(Object.entries(notifications).map(([k, v]) => [k, { ...v }]));
  const userStore = new Map(Object.entries(users).map(([k, v]) => [k, { ...v }]));
  const labStore = new Map(Object.entries(labs).map(([k, v]) => [k, { ...v }]));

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
        doc(docId) {
          const ref = {
            id: docId,
            async get() {
              const map =
                colName === "lab_notifications"
                  ? notifStore
                  : colName === "users"
                  ? userStore
                  : colName === "labs"
                  ? labStore
                  : new Map();
              return makeSnap(docId, map.get(docId), ref);
            },
            async update(updates) {
              if (colName === "lab_notifications") {
                const prev = notifStore.get(docId) || {};
                notifStore.set(docId, { ...prev, ...updates });
              }
            },
            collection() {
              return {
                get: async () => ({ empty: true, docs: [] }),
              };
            },
          };
          return ref;
        },
      };
    },
    async runTransaction(fn) {
      const updates = [];
      const tx = {
        get: (ref) => ref.get(),
        update: (ref, data) => updates.push(() => ref.update(data)),
      };
      await fn(tx);
      for (const u of updates) await u();
    },
  };
}

test("dispatch handler ignores forged client targetKeys/targetUserIds/actorRole and recomputes server targets (T-02)", async () => {
  const sentMessages = [];
  const db = createDispatchMockDb({
    users: {
      uid_staf_t02: {
        email: "staf.tkj@school.sch.id",
        name: "Staf TKJ Asli",
        role: "staf_lab",
        status: "ACTIVE",
        assignedMajorCode: "TKJ",
        assignedLabIds: ["TKJ1"],
      },
    },
    labs: {
      TKJ1: {
        name: "Lab TKJ 1",
        majorCode: "TKJ",
        isSharedRoom: false,
      },
    },
    notifications: {
      notif_forged_1: {
        actorId: "uid_staf_t02",
        actorName: "Spoofed Admin",
        actorRole: "creator_web",
        entityType: "EQUIPMENT_LOAN",
        entityId: "loan_1",
        labId: "TKJ1",
        targetKeys: ["USER_victim_123", "LAB_RPL1_RPL", "SIMLAB_ALL_CREATOR"],
        targetUserIds: ["victim_123", "victim_456"],
      },
    },
  });

  const handler = createHandler({
    ensureAdminInitialized: () => ({
      auth: {
        verifyIdToken: async () => ({
          uid: "uid_staf_t02",
          email: "staf.tkj@school.sch.id",
        }),
      },
      db,
      FieldValue: {
        serverTimestamp: () => "__TS__",
        increment: (n) => n,
      },
      messaging: {
        send: async (msg) => {
          sentMessages.push(msg);
          return "msg-ok";
        },
        sendEachForMulticast: async () => ({ responses: [] }),
      },
    }),
  });

  const res = createMockRes();
  await handler(
    {
      method: "POST",
      headers: { authorization: "Bearer token" },
      body: { notifId: "notif_forged_1" },
    },
    res
  );

  assert.equal(res.statusCode, 200);
  assert.equal(res.body.ok, true);
  assert.equal(res.body.status, "dispatched");
  const sentTopics = sentMessages.map((m) => m.topic).sort();
  assert.deepEqual(sentTopics, ["LAB_TKJ1_TKJ", "SIMLAB_ALL_CREATOR"]);
  assert.equal(sentTopics.includes("USER_victim_123"), false);
  assert.equal(sentTopics.includes("LAB_RPL1_RPL"), false);
  assert.equal(sentMessages[0].data.actorRole, "staf_lab");
  assert.equal(sentMessages[0].data.actorName, "Staf TKJ Asli");
  assert.equal(sentMessages[0].data.targetUserIds, "");
});

test("dispatch handler rejects out-of-scope labId with 403 and releases claim lock (T-02)", async () => {
  let sendCalled = false;
  const db = createDispatchMockDb({
    users: {
      uid_staf_tkj: {
        email: "staf.tkj@school.sch.id",
        name: "Staf TKJ",
        role: "staf_lab",
        status: "ACTIVE",
        assignedMajorCode: "TKJ",
        assignedLabIds: ["TKJ1"],
      },
    },
    labs: {
      RPL1: {
        name: "Lab RPL 1",
        majorCode: "RPL",
        isSharedRoom: false,
      },
    },
    notifications: {
      notif_cross_lab: {
        actorId: "uid_staf_tkj",
        entityType: "ASSET",
        entityId: "asset_1",
        labId: "RPL1",
      },
    },
  });

  const handler = createHandler({
    ensureAdminInitialized: () => ({
      auth: {
        verifyIdToken: async () => ({
          uid: "uid_staf_tkj",
          email: "staf.tkj@school.sch.id",
        }),
      },
      db,
      messaging: {
        send: async () => {
          sendCalled = true;
          return "should-not-send";
        },
        sendEachForMulticast: async () => ({ responses: [] }),
      },
    }),
  });

  const res = createMockRes();
  await handler(
    {
      method: "POST",
      headers: { authorization: "Bearer token" },
      body: { notifId: "notif_cross_lab" },
    },
    res
  );

  assert.equal(res.statusCode, 403);
  assert.equal(sendCalled, false);
  assert.equal(db._notifications.get("notif_cross_lab").fcmDispatchClaimedMs, 0);
});

test("dispatch handler enforces rate limit on repeated test_self calls (T-02)", async () => {
  const handler = createHandler({
    ensureAdminInitialized: () => ({
      auth: {
        verifyIdToken: async () => ({
          uid: "uid_ratelimit_test_self",
          email: "muhamadfahmi3240@gmail.com",
        }),
      },
      db: createDispatchMockDb({}),
      messaging: {
        send: async () => "msg-id",
        sendEachForMulticast: async () => ({ responses: [] }),
      },
    }),
  });

  for (let i = 0; i < 6; i += 1) {
    const res = createMockRes();
    await handler(
      {
        method: "POST",
        headers: { authorization: "Bearer token" },
        body: { mode: "test_self" },
      },
      res
    );
    assert.equal(res.statusCode, 200);
  }

  const limitedRes = createMockRes();
  await handler(
    {
      method: "POST",
      headers: { authorization: "Bearer token" },
      body: { mode: "test_self" },
    },
    limitedRes
  );
  assert.equal(limitedRes.statusCode, 429);
});

