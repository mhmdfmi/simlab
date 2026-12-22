const test = require("node:test");
const assert = require("node:assert/strict");
const { createHandler: rawCreateCompleteInviteHandler } = require("../api/complete-invite");
const { createHandler: rawCreateAccessRequestsHandler } = require("../api/access-requests");

const createCompleteInviteHandler = (deps = {}) =>
  rawCreateCompleteInviteHandler({ appCheckMode: "off", ...deps });
const createAccessRequestsHandler = (deps = {}) =>
  rawCreateAccessRequestsHandler({ appCheckMode: "off", ...deps });

const SAMPLE_ADDRESS_DETAIL = {
  provinceId: "32",
  provinceName: "JAWA BARAT",
  regencyId: "32.01",
  regencyName: "KAB. BOGOR",
  districtId: "32.01.07",
  districtName: "CILEUNGSI",
  villageId: "32.01.07.2001",
  villageName: "CILEUNGSI KIDUL",
  postalCode: "16820",
  street: "Jl. Raya Cileungsi - Jonggol",
  houseNumber: "12",
  rt: "4",
  rw: "12",
  notes: "Dekat gerbang utama",
};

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

function createInMemoryFirestore(seed = {}) {
  const store = new Map();
  for (const [colName, docs] of Object.entries(seed)) {
    const colMap = new Map();
    for (const [id, data] of Object.entries(docs)) {
      colMap.set(id, { ...data });
    }
    store.set(colName, colMap);
  }

  function getCol(name) {
    if (!store.has(name)) store.set(name, new Map());
    return store.get(name);
  }

  function makeDocRef(colName, docId) {
    return {
      id: docId,
      _colName: colName,
      async get() {
        const data = getCol(colName).get(docId);
        return {
          id: docId,
          ref: this,
          exists: data !== undefined,
          data: () => (data ? { ...data } : undefined),
          get: (field) => (data ? data[field] : undefined),
        };
      },
      async set(payload, opts = {}) {
        const prev = getCol(colName).get(docId);
        if (opts && opts.merge && prev) {
          getCol(colName).set(docId, { ...prev, ...payload });
        } else {
          getCol(colName).set(docId, { ...payload });
        }
      },
      async update(updates) {
        const prev = getCol(colName).get(docId) || {};
        getCol(colName).set(docId, { ...prev, ...updates });
      },
      async delete() {
        getCol(colName).delete(docId);
      },
    };
  }

  function makeQuery(colName, filters = [], limitVal = null) {
    return {
      where(field, op, val) {
        return makeQuery(colName, [...filters, { field, op, val }], limitVal);
      },
      limit(n) {
        return makeQuery(colName, filters, n);
      },
      async get() {
        const docs = [];
        for (const [id, data] of getCol(colName).entries()) {
          const matched = filters.every((f) => f.op === "==" && data[f.field] === f.val);
          if (matched) {
            const ref = makeDocRef(colName, id);
            docs.push({
              id,
              ref,
              exists: true,
              data: () => ({ ...data }),
              get: (k) => data[k],
            });
          }
        }
        const sliced = limitVal ? docs.slice(0, limitVal) : docs;
        return { empty: sliced.length === 0, docs: sliced };
      },
    };
  }

  const db = {
    _store: store,
    collection(colName) {
      return {
        doc(docId) {
          return makeDocRef(colName, docId);
        },
        where(field, op, val) {
          return makeQuery(colName, [{ field, op, val }], null);
        },
      };
    },
    async runTransaction(fn) {
      const ops = [];
      const tx = {
        get: (ref) => ref.get(),
        set: (ref, data, opts) => ops.push(() => ref.set(data, opts)),
        update: (ref, data) => ops.push(() => ref.update(data)),
        delete: (ref) => ops.push(() => ref.delete()),
      };
      await fn(tx);
      for (const op of ops) {
        await op();
      }
    },
    batch() {
      const ops = [];
      return {
        set: (ref, data, opts) => ops.push(() => ref.set(data, opts)),
        update: (ref, data) => ops.push(() => ref.update(data)),
        delete: (ref) => ops.push(() => ref.delete()),
        async commit() {
          for (const op of ops) {
            await op();
          }
        },
      };
    },
  };
  return db;
}

const fakeFieldValue = {
  serverTimestamp: () => "__SERVER_TIMESTAMP__",
  increment: (n) => n,
};

test("complete-invite rejects email mismatch with 403", async () => {
  const db = createInMemoryFirestore({
    user_invitations: {
      inv1: {
        email: "invited.user@gmail.com",
        role: "staf_lab",
        assignedMajorId: "major_tkj",
        assignedMajorCode: "TKJ",
        assignedLabIds: ["TKJ1"],
        status: "INVITED",
        expiresAtMs: Date.now() + 60000,
      },
    },
  });

  const handler = createCompleteInviteHandler({
    FieldValue: fakeFieldValue,
    ensureAdminInitialized: () => ({
      db,
      FieldValue: fakeFieldValue,
      auth: {
        verifyIdToken: async () => ({
          uid: "uid_other",
          email: "intruder@gmail.com",
          email_verified: true,
        }),
      },
    }),
  });

  const res = createMockRes();
  await handler(
    {
      method: "GET",
      headers: { authorization: "Bearer token" },
      query: { inviteId: "inv1" },
    },
    res
  );
  assert.equal(res.statusCode, 403);
  assert.equal(res.body.ok, false);
});

test("complete-invite activates user profile with Creator-locked scope and blocks client role spoofing", async () => {
  const db = createInMemoryFirestore({
    user_invitations: {
      inv1: {
        email: "budi@gmail.com",
        role: "staf_lab",
        assignedMajorId: "major_tkj",
        assignedMajorCode: "TKJ",
        assignedLabIds: ["TKJ1"],
        positionHint: "Teknisi Lab",
        invitedByUid: "creator_uid",
        status: "INVITED",
        expiresAtMs: Date.now() + 3600000,
      },
    },
    access_requests: {
      uid_budi: { uid: "uid_budi", email: "budi@gmail.com", status: "PENDING" },
    },
  });

  const handler = createCompleteInviteHandler({
    FieldValue: fakeFieldValue,
    ensureAdminInitialized: () => ({
      db,
      FieldValue: fakeFieldValue,
      auth: {
        verifyIdToken: async () => ({
          uid: "uid_budi",
          email: "budi@gmail.com",
          email_verified: true,
        }),
      },
    }),
  });

  const res = createMockRes();
  await handler(
    {
      method: "POST",
      headers: { authorization: "Bearer token" },
      body: {
        inviteId: "inv1",
        name: "Budi Santoso",
        nipNim: "1234",
        username: "budi_tkj",
        phone: "08123456789",
        addressDetail: SAMPLE_ADDRESS_DETAIL,
        role: "creator_web",
        assignedMajorId: "ALL",
      },
    },
    res
  );

  assert.equal(res.statusCode, 200);
  assert.equal(res.body.ok, true);
  assert.equal(res.body.status, "ACTIVE");

  const savedUser = db._store.get("users").get("uid_budi");
  assert.equal(savedUser.status, "ACTIVE");
  assert.equal(savedUser.role, "staf_lab");
  assert.equal(savedUser.nipNim, "1234");
  assert.equal(savedUser.assignedMajorId, "major_tkj");
  assert.deepEqual(savedUser.assignedLabIds, ["TKJ1"]);
  assert.equal(savedUser.position, "Staff Lab");
  assert.equal(savedUser.addressDetail.rt, "004");
  assert.equal(savedUser.addressDetail.rw, "012");
  assert.equal(savedUser.addressDetail.postalCode, "16820");
  assert.match(savedUser.address, /RT 004\/RW 012/);
  assert.equal(savedUser.isSystemOwner, false);
  assert.match(savedUser.username, /^SLB-[23456789ABCDEFGHJKLMNPQRSTUVWXYZ]{6}$/);
  assert.notEqual(savedUser.username, "budi_tkj");
  assert.equal(res.body.username, savedUser.username);
  assert.equal(db._store.get("user_invitations").get("inv1").status, "COMPLETED");
  assert.equal(db._store.get("access_requests").get("uid_budi"), undefined);
});

test("access-requests blocks non-Creator from approving or rejecting", async () => {
  const db = createInMemoryFirestore({
    access_requests: {
      uid_stranger: { uid: "uid_stranger", email: "stranger@gmail.com", status: "PENDING" },
    },
  });

  const handler = createAccessRequestsHandler({
    FieldValue: fakeFieldValue,
    ensureAdminInitialized: () => ({
      db,
      FieldValue: fakeFieldValue,
      auth: {
        verifyIdToken: async () => ({
          uid: "uid_regular",
          email: "kaprog@school.sch.id",
          email_verified: true,
        }),
        deleteUser: async () => {},
      },
    }),
  });

  const res = createMockRes();
  await handler(
    {
      method: "POST",
      headers: { authorization: "Bearer token" },
      body: {
        action: "approve",
        targetUid: "uid_stranger",
        role: "staf_lab",
        assignedMajorId: "major_tkj",
        assignedMajorCode: "TKJ",
        assignedLabIds: ["TKJ1"],
      },
    },
    res
  );
  assert.equal(res.statusCode, 403);
});

test("access-requests Creator approve sets user ACTIVE and marks request APPROVED", async () => {
  const db = createInMemoryFirestore({
    users: {
      uid_stranger: {
        email: "stranger@gmail.com",
        name: "Calon Staf",
        role: "pending",
        status: "PENDING_APPROVAL",
      },
    },
    access_requests: {
      uid_stranger: {
        uid: "uid_stranger",
        email: "stranger@gmail.com",
        displayName: "Calon Staf",
        status: "PENDING",
        expiresAtMs: Date.now() + 100000,
      },
    },
  });

  const handler = createAccessRequestsHandler({
    FieldValue: fakeFieldValue,
    ensureAdminInitialized: () => ({
      db,
      FieldValue: fakeFieldValue,
      auth: {
        verifyIdToken: async () => ({
          uid: "uid_creator",
          email: "muhamadfahmi3240@gmail.com",
          email_verified: true,
          name: "Creator Web",
        }),
        deleteUser: async () => {},
      },
    }),
  });

  const res = createMockRes();
  await handler(
    {
      method: "POST",
      headers: { authorization: "Bearer token" },
      body: {
        action: "approve",
        targetUid: "uid_stranger",
        role: "staf_lab",
        assignedMajorId: "major_tkj",
        assignedMajorCode: "TKJ",
        assignedLabIds: ["TKJ1"],
      },
    },
    res
  );

  assert.equal(res.statusCode, 200);
  const updatedUser = db._store.get("users").get("uid_stranger");
  assert.equal(updatedUser.status, "ACTIVE");
  assert.equal(updatedUser.role, "staf_lab");
  assert.deepEqual(updatedUser.assignedLabIds, ["TKJ1"]);
  assert.equal(db._store.get("access_requests").get("uid_stranger").status, "APPROVED");
});

test("access-requests expire_self enforces 24h boundary and deletes Auth + Firestore when expired", async () => {
  const deletedAuthUids = [];
  const nowBase = 1_700_000_000_000;
  let clock = nowBase;

  const db = createInMemoryFirestore({
    users: {
      uid_waiter: {
        email: "waiter@gmail.com",
        role: "pending",
        status: "PENDING_APPROVAL",
        expiresAtMs: nowBase + 86_400_000,
      },
    },
    access_requests: {
      uid_waiter: {
        uid: "uid_waiter",
        email: "waiter@gmail.com",
        status: "PENDING",
        expiresAtMs: nowBase + 86_400_000,
      },
    },
  });

  const handler = createAccessRequestsHandler({
    FieldValue: fakeFieldValue,
    nowMs: () => clock,
    ensureAdminInitialized: () => ({
      db,
      FieldValue: fakeFieldValue,
      auth: {
        verifyIdToken: async () => ({
          uid: "uid_waiter",
          email: "waiter@gmail.com",
          email_verified: true,
        }),
        deleteUser: async (uid) => deletedAuthUids.push(uid),
      },
    }),
  });

  const resEarly = createMockRes();
  await handler(
    { method: "POST", headers: { authorization: "Bearer token" }, body: { action: "expire_self" } },
    resEarly
  );
  assert.equal(resEarly.statusCode, 403);
  assert.equal(deletedAuthUids.length, 0);

  clock = nowBase + 86_400_000 + 1000;
  const resExpired = createMockRes();
  await handler(
    { method: "POST", headers: { authorization: "Bearer token" }, body: { action: "expire_self" } },
    resExpired
  );
  assert.equal(resExpired.statusCode, 200);
  assert.equal(resExpired.body.expiredDeleted, true);
  assert.deepEqual(deletedAuthUids, ["uid_waiter"]);
  assert.equal(db._store.get("users").get("uid_waiter"), undefined);
  assert.equal(db._store.get("access_requests").get("uid_waiter"), undefined);
});

test("access-requests cron cleanup purges only requests past 24h and keeps valid pending requests", async () => {
  const prevCron = process.env.CRON_SECRET;
  process.env.CRON_SECRET = "test-cron-secret-value";
  try {
    const deletedAuthUids = [];
    const nowMs = 2_000_000_000_000;
    const db = createInMemoryFirestore({
      users: {
        uid_old: { email: "old@gmail.com", status: "PENDING_APPROVAL" },
        uid_fresh: { email: "fresh@gmail.com", status: "PENDING_APPROVAL" },
      },
      access_requests: {
        uid_old: { uid: "uid_old", email: "old@gmail.com", status: "PENDING", expiresAtMs: nowMs - 1000 },
        uid_fresh: { uid: "uid_fresh", email: "fresh@gmail.com", status: "PENDING", expiresAtMs: nowMs + 50000 },
      },
    });

    const handler = createAccessRequestsHandler({
      FieldValue: fakeFieldValue,
      nowMs: () => nowMs,
      ensureAdminInitialized: () => ({
        db,
        FieldValue: fakeFieldValue,
        auth: {
          verifyIdToken: async () => ({}),
          deleteUser: async (uid) => deletedAuthUids.push(uid),
        },
      }),
    });

    const res = createMockRes();
    await handler(
      { method: "GET", headers: { authorization: "Bearer test-cron-secret-value" } },
      res
    );

    assert.equal(res.statusCode, 200);
    assert.equal(res.body.scannedCount, 2);
    assert.equal(res.body.deletedCount, 1);
    assert.deepEqual(deletedAuthUids, ["uid_old"]);
    assert.equal(db._store.get("access_requests").get("uid_old"), undefined);
    assert.ok(db._store.get("access_requests").get("uid_fresh"));
  } finally {
    if (prevCron === undefined) delete process.env.CRON_SECRET;
    else process.env.CRON_SECRET = prevCron;
  }
});

test("access-requests send_invite_email blocks non-Creator caller with 403", async () => {
  const db = createInMemoryFirestore();
  let fetchCalled = false;
  const handler = createAccessRequestsHandler({
    FieldValue: fakeFieldValue,
    fetch: async () => {
      fetchCalled = true;
      return { ok: true, status: 200, json: async () => ({}) };
    },
    ensureAdminInitialized: () => ({
      db,
      projectId: "demo-project",
      FieldValue: fakeFieldValue,
      auth: {
        verifyIdToken: async () => ({
          uid: "uid_staf",
          email: "staf@school.sch.id",
          email_verified: true,
        }),
      },
    }),
  });

  const res = createMockRes();
  await handler(
    {
      method: "POST",
      headers: { authorization: "Bearer token" },
      body: {
        action: "send_invite_email",
        email: "new.staf@gmail.com",
        continueUrl: "https://simlab-vercel-push-backend.vercel.app/invite?inviteId=inv1",
      },
    },
    res
  );

  assert.equal(res.statusCode, 403);
  assert.equal(fetchCalled, false);
});

test("access-requests send_invite_email invokes accounts:sendOobCode and maps OPERATION_NOT_ALLOWED cleanly", async () => {
  const prevApiKey = process.env.FIREBASE_WEB_API_KEY;
  process.env.FIREBASE_WEB_API_KEY = "AIzaSyTestWebKey123";
  try {
    const capturedCalls = [];
    const db = createInMemoryFirestore();

    const okHandler = createAccessRequestsHandler({
      FieldValue: fakeFieldValue,
      fetch: async (url, init) => {
        capturedCalls.push({ url, init: { ...init, body: JSON.parse(init.body) } });
        return { ok: true, status: 200, json: async () => ({ email: "new.staf@gmail.com" }) };
      },
      ensureAdminInitialized: () => ({
        db,
        projectId: "demo-project",
        FieldValue: fakeFieldValue,
        auth: {
          verifyIdToken: async () => ({
            uid: "uid_creator",
            email: "muhamadfahmi3240@gmail.com",
            email_verified: true,
          }),
        },
      }),
    });

    const okRes = createMockRes();
    await okHandler(
      {
        method: "POST",
        headers: { authorization: "Bearer token" },
        body: {
          action: "send_invite_email",
          email: "New.Staf@gmail.com",
          continueUrl: "https://simlab-vercel-push-backend.vercel.app/invite?inviteId=inv1",
        },
      },
      okRes
    );

    assert.equal(okRes.statusCode, 200);
    assert.equal(okRes.body.ok, true);
    assert.equal(okRes.body.email, "new.staf@gmail.com");
    assert.equal(capturedCalls.length, 1);
    assert.match(capturedCalls[0].url, /accounts:sendOobCode\?key=AIzaSyTestWebKey123/);
    assert.equal(capturedCalls[0].init.body.requestType, "EMAIL_SIGNIN");
    assert.equal(capturedCalls[0].init.body.canHandleCodeInApp, true);

    const errHandler = createAccessRequestsHandler({
      FieldValue: fakeFieldValue,
      fetch: async () => ({
        ok: false,
        status: 400,
        json: async () => ({ error: { message: "OPERATION_NOT_ALLOWED" } }),
      }),
      ensureAdminInitialized: () => ({
        db,
        projectId: "demo-project",
        FieldValue: fakeFieldValue,
        auth: {
          verifyIdToken: async () => ({
            uid: "uid_creator",
            email: "muhamadfahmi3240@gmail.com",
            email_verified: true,
          }),
        },
      }),
    });

    const errRes = createMockRes();
    await errHandler(
      {
        method: "POST",
        headers: { authorization: "Bearer token" },
        body: {
          action: "send_invite_email",
          email: "new.staf@gmail.com",
          continueUrl: "https://simlab-vercel-push-backend.vercel.app/invite?inviteId=inv1",
        },
      },
      errRes
    );

    assert.equal(errRes.statusCode, 400);
    assert.equal(errRes.body.ok, false);
    assert.equal(errRes.body.code, "OPERATION_NOT_ALLOWED");
    assert.match(errRes.body.error, /Email link \(passwordless sign-in\)/i);
  } finally {
    if (prevApiKey === undefined) delete process.env.FIREBASE_WEB_API_KEY;
    else process.env.FIREBASE_WEB_API_KEY = prevApiKey;
  }
});

test("delete_user permanently removes Auth, users, access_requests, and completed/active user_invitations so deleted user cannot reclaim access", async () => {
  const deletedAuthUids = [];
  const db = createInMemoryFirestore({
    users: {
      uid_abdhfz: {
        email: "abdhfz132@gmail.com",
        name: "Abd Hafiz",
        role: "staf_lab",
        status: "ACTIVE",
        assignedMajorId: "major_tkj",
        assignedMajorCode: "TKJ",
        assignedLabIds: ["TKJ1"],
      },
    },
    user_invitations: {
      inv_abdhfz: {
        email: "abdhfz132@gmail.com",
        role: "staf_lab",
        assignedMajorId: "major_tkj",
        assignedMajorCode: "TKJ",
        assignedLabIds: ["TKJ1"],
        status: "COMPLETED",
        claimedUid: "uid_abdhfz",
      },
    },
    access_requests: {
      uid_abdhfz: {
        uid: "uid_abdhfz",
        email: "abdhfz132@gmail.com",
        status: "APPROVED",
      },
    },
  });

  const sharedAdmin = () => ({
    db,
    FieldValue: fakeFieldValue,
    auth: {
      verifyIdToken: async (tok) => {
        if (tok === "creator_tok") {
          return {
            uid: "uid_creator",
            email: "muhamadfahmi3240@gmail.com",
            email_verified: true,
            name: "Creator Web",
          };
        }
        return {
          uid: "uid_abdhfz_new_login",
          email: "abdhfz132@gmail.com",
          email_verified: true,
          name: "Abd Hafiz",
        };
      },
      getUserByEmail: async (em) => (em === "abdhfz132@gmail.com" ? { uid: "uid_abdhfz_secondary" } : null),
      deleteUser: async (uid) => deletedAuthUids.push(uid),
    },
  });

  const accessHandler = createAccessRequestsHandler({
    FieldValue: fakeFieldValue,
    ensureAdminInitialized: sharedAdmin,
  });
  const delRes = createMockRes();
  await accessHandler(
    {
      method: "POST",
      headers: { authorization: "Bearer creator_tok" },
      body: { action: "delete_user", targetUid: "uid_abdhfz" },
    },
    delRes
  );

  assert.equal(delRes.statusCode, 200);
  assert.equal(delRes.body.deleted, true);
  assert.ok(deletedAuthUids.includes("uid_abdhfz"));
  assert.ok(deletedAuthUids.includes("uid_abdhfz_secondary"));
  assert.equal(db._store.get("users").get("uid_abdhfz"), undefined);
  assert.equal(db._store.get("access_requests").get("uid_abdhfz"), undefined);
  assert.equal(db._store.get("user_invitations").get("inv_abdhfz"), undefined);

  const inviteHandler = createCompleteInviteHandler({
    FieldValue: fakeFieldValue,
    ensureAdminInitialized: sharedAdmin,
  });
  const claimRes = createMockRes();
  await inviteHandler(
    {
      method: "POST",
      headers: { authorization: "Bearer deleted_user_new_tok" },
      body: { mode: "claim_by_email" },
    },
    claimRes
  );

  assert.equal(claimRes.statusCode, 200);
  assert.equal(claimRes.body.claimed, false);
  assert.equal(db._store.get("users").get("uid_abdhfz_new_login"), undefined);
});

test("access-requests expire_self rejects banned user and missing expiresAtMs (S-07)", async () => {
  const deletedAuthUids = [];
  const db = createInMemoryFirestore({
    users: {
      uid_banned: {
        email: "banned@gmail.com",
        role: "pending",
        status: "PENDING_APPROVAL",
        banned: true,
        expiresAtMs: 1_000,
      },
      uid_no_expiry: {
        email: "noexpiry@gmail.com",
        role: "pending",
        status: "PENDING_APPROVAL",
      },
    },
    access_requests: {
      uid_banned: {
        uid: "uid_banned",
        email: "banned@gmail.com",
        status: "PENDING",
        expiresAtMs: 1_000,
      },
      uid_no_expiry: {
        uid: "uid_no_expiry",
        email: "noexpiry@gmail.com",
        status: "PENDING",
      },
    },
  });

  const bannedHandler = createAccessRequestsHandler({
    FieldValue: fakeFieldValue,
    nowMs: () => 2_000_000_000_000,
    ensureAdminInitialized: () => ({
      db,
      FieldValue: fakeFieldValue,
      auth: {
        verifyIdToken: async () => ({
          uid: "uid_banned",
          email: "banned@gmail.com",
          email_verified: true,
        }),
        deleteUser: async (uid) => deletedAuthUids.push(uid),
      },
    }),
  });

  const bannedRes = createMockRes();
  await bannedHandler(
    { method: "POST", headers: { authorization: "Bearer tok" }, body: { action: "expire_self" } },
    bannedRes
  );
  assert.equal(bannedRes.statusCode, 403);
  assert.equal(deletedAuthUids.length, 0);

  const noExpiryHandler = createAccessRequestsHandler({
    FieldValue: fakeFieldValue,
    nowMs: () => 2_000_000_000_000,
    ensureAdminInitialized: () => ({
      db,
      FieldValue: fakeFieldValue,
      auth: {
        verifyIdToken: async () => ({
          uid: "uid_no_expiry",
          email: "noexpiry@gmail.com",
          email_verified: true,
        }),
        deleteUser: async (uid) => deletedAuthUids.push(uid),
      },
    }),
  });

  const noExpiryRes = createMockRes();
  await noExpiryHandler(
    { method: "POST", headers: { authorization: "Bearer tok" }, body: { action: "expire_self" } },
    noExpiryRes
  );
  assert.equal(noExpiryRes.statusCode, 403);
  assert.equal(deletedAuthUids.length, 0);
});

test("complete-invite rejects unverified email tokens and downgrades creator_web invite role (S-09)", async () => {
  const db = createInMemoryFirestore({
    user_invitations: {
      inv_unverified: {
        email: "staff@gmail.com",
        role: "creator_web",
        assignedMajorId: "major_tkj",
        assignedMajorCode: "TKJ",
        assignedLabIds: ["TKJ1"],
        status: "INVITED",
        expiresAtMs: Date.now() + 60000,
      },
    },
  });

  const unverifiedHandler = createCompleteInviteHandler({
    FieldValue: fakeFieldValue,
    ensureAdminInitialized: () => ({
      db,
      FieldValue: fakeFieldValue,
      auth: {
        verifyIdToken: async () => ({
          uid: "uid_unverified",
          email: "staff@gmail.com",
          email_verified: false,
        }),
      },
    }),
  });

  const getRes = createMockRes();
  await unverifiedHandler(
    { method: "GET", headers: { authorization: "Bearer tok" }, query: { inviteId: "inv_unverified" } },
    getRes
  );
  assert.equal(getRes.statusCode, 403);

  const verifiedHandler = createCompleteInviteHandler({
    FieldValue: fakeFieldValue,
    ensureAdminInitialized: () => ({
      db,
      FieldValue: fakeFieldValue,
      auth: {
        verifyIdToken: async () => ({
          uid: "uid_staff_verified",
          email: "staff@gmail.com",
          email_verified: true,
        }),
      },
    }),
  });

  const postRes = createMockRes();
  await verifiedHandler(
    {
      method: "POST",
      headers: { authorization: "Bearer tok" },
      body: {
        inviteId: "inv_unverified",
        name: "Staf Baru",
        phone: "081298765432",
        nipNim: "19900101 202001 1 001",
        addressDetail: SAMPLE_ADDRESS_DETAIL,
      },
    },
    postRes
  );
  assert.equal(postRes.statusCode, 200);
  const saved = db._store.get("users").get("uid_staff_verified");
  assert.equal(saved.role, "staf_lab");
  assert.equal(saved.isSystemOwner, false);
});

test("access-requests cron cleanup auto-passes APPROVED procurements >=24h to SCREENED and records audit_logs when enabled", async () => {
  const prevCron = process.env.CRON_SECRET;
  process.env.CRON_SECRET = "test-cron-secret-value";
  try {
    const nowMs = 2_000_000_000_000;
    const oldMs = nowMs - 25 * 60 * 60 * 1000;
    const freshMs = nowMs - 2 * 60 * 60 * 1000;

    const db = createInMemoryFirestore({
      system_config: {
        operational_policy: {
          autoPassProcurementAfter24h: true,
        },
      },
      procurement_requests: {
        proc_approved_old: {
          requestNo: "PGJ-20261201-OLD1",
          title: "Switch 24 Port",
          labId: "TKJ1",
          majorId: "MAJOR_TKJ",
          majorCode: "TKJ",
          status: "APPROVED",
          approvedAt: { toMillis: () => oldMs },
          items: [{ name: "Switch 24P", quantity: 2 }],
          approvals: {
            kepalaLab: { state: "APPROVED", byName: "Kepala Lab" },
            kaprog: { state: "APPROVED", byName: "Kaprog" },
          },
          timeline: [],
        },
        proc_approved_fresh: {
          requestNo: "PGJ-20261215-NEW1",
          title: "Router Board",
          labId: "TKJ1",
          status: "APPROVED",
          approvedAt: { toMillis: () => freshMs },
          items: [{ name: "Mikrotik", quantity: 1 }],
          approvals: {
            kepalaLab: { state: "APPROVED", byName: "Kepala Lab" },
            kaprog: { state: "APPROVED", byName: "Kaprog" },
          },
          timeline: [],
        },
        proc_submitted_old: {
          requestNo: "PGJ-20261201-SUB1",
          title: "Kabel UTP",
          labId: "TKJ1",
          status: "SUBMITTED",
          submittedAt: { toMillis: () => oldMs },
          items: [{ name: "UTP Cat6", quantity: 5 }],
          approvals: {
            kepalaLab: { state: "PENDING" },
            kaprog: { state: "PENDING" },
          },
          timeline: [],
        },
      },
    });

    const handler = createAccessRequestsHandler({
      FieldValue: fakeFieldValue,
      nowMs: () => nowMs,
      ensureAdminInitialized: () => ({
        db,
        FieldValue: fakeFieldValue,
        auth: {
          verifyIdToken: async () => ({}),
          deleteUser: async () => {},
        },
      }),
    });

    const res = createMockRes();
    await handler(
      { method: "GET", headers: { authorization: "Bearer test-cron-secret-value" } },
      res
    );

    assert.equal(res.statusCode, 200);
    assert.equal(res.body.autoPassedProcurementCount, 1);

    const oldDoc = db._store.get("procurement_requests").get("proc_approved_old");
    assert.equal(oldDoc.status, "SCREENED");
    assert.equal(oldDoc.creatorReview.state, "SCREENED");
    assert.equal(oldDoc.creatorReview.byRole, "system");
    assert.equal(oldDoc.itemDecisions["0"].decision, "ACCEPTED");
    assert.equal(oldDoc.timeline.length, 1);
    assert.equal(oldDoc.timeline[0].action, "AUTO_PASSED_CREATOR_24H");

    const auditEntries = Array.from((db._store.get("audit_logs") || new Map()).values());
    const procAudit = auditEntries.find(
      (entry) => entry.action === "AUTO_PASS_PROCUREMENT_24H" && entry.entityId === "proc_approved_old"
    );
    assert.ok(procAudit, "Expected audit_logs entry for AUTO_PASS_PROCUREMENT_24H");
    assert.equal(procAudit.actorRole, "system");
    assert.equal(procAudit.labId, "TKJ1");

    const freshDoc = db._store.get("procurement_requests").get("proc_approved_fresh");
    assert.equal(freshDoc.status, "APPROVED");

    const submittedDoc = db._store.get("procurement_requests").get("proc_submitted_old");
    assert.equal(submittedDoc.status, "SUBMITTED");
  } finally {
    if (prevCron === undefined) delete process.env.CRON_SECRET;
    else process.env.CRON_SECRET = prevCron;
  }
});

test("access-requests cron cleanup does not auto-pass APPROVED procurements when autoPassProcurementAfter24h is false", async () => {
  const prevCron = process.env.CRON_SECRET;
  process.env.CRON_SECRET = "test-cron-secret-value";
  try {
    const nowMs = 2_000_000_000_000;
    const oldMs = nowMs - 48 * 60 * 60 * 1000;

    const db = createInMemoryFirestore({
      system_config: {
        operational_policy: {
          autoPassProcurementAfter24h: false,
        },
      },
      procurement_requests: {
        proc_old: {
          status: "APPROVED",
          approvedAt: { toMillis: () => oldMs },
          items: [{ name: "Switch", quantity: 1 }],
          approvals: {
            kepalaLab: { state: "APPROVED" },
            kaprog: { state: "APPROVED" },
          },
          timeline: [],
        },
      },
    });

    const handler = createAccessRequestsHandler({
      FieldValue: fakeFieldValue,
      nowMs: () => nowMs,
      ensureAdminInitialized: () => ({
        db,
        FieldValue: fakeFieldValue,
        auth: {
          verifyIdToken: async () => ({}),
          deleteUser: async () => {},
        },
      }),
    });

    const res = createMockRes();
    await handler(
      { method: "GET", headers: { authorization: "Bearer test-cron-secret-value" } },
      res
    );

    assert.equal(res.statusCode, 200);
    assert.equal(res.body.autoPassedProcurementCount, 0);
    const oldDoc = db._store.get("procurement_requests").get("proc_old");
    assert.equal(oldDoc.status, "APPROVED");
  } finally {
    if (prevCron === undefined) delete process.env.CRON_SECRET;
    else process.env.CRON_SECRET = prevCron;
  }
});

test("revoke_invite rejects non-Permanent Creator callers with 403", async () => {
  const deletedAuthUids = [];
  const db = createInMemoryFirestore({
    users: {
      uid_staff: {
        email: "staff.caller@gmail.com",
        role: "creator_web",
        status: "ACTIVE",
      },
    },
    user_invitations: {
      inv_target: {
        email: "invited.staff@gmail.com",
        role: "staf_lab",
        status: "INVITED",
        claimedUid: "",
      },
    },
  });

  const handler = createAccessRequestsHandler({
    FieldValue: fakeFieldValue,
    ensureAdminInitialized: () => ({
      db,
      FieldValue: fakeFieldValue,
      auth: {
        verifyIdToken: async () => ({
          uid: "uid_staff",
          email: "staff.caller@gmail.com",
          email_verified: true,
        }),
        getUserByEmail: async () => ({ uid: "uid_orphaned_auth" }),
        deleteUser: async (uid) => deletedAuthUids.push(uid),
      },
    }),
  });

  const res = createMockRes();
  await handler(
    {
      method: "POST",
      headers: { authorization: "Bearer staff_tok" },
      body: { action: "revoke_invite", inviteId: "inv_target" },
    },
    res
  );

  assert.equal(res.statusCode, 403);
  assert.equal(deletedAuthUids.length, 0);
  assert.ok(db._store.get("user_invitations").get("inv_target"));
});

test("revoke_invite deletes Firebase Auth account created during email-link verification, user_invitations, access_requests, and pending users while blocking subsequent complete-invite", async () => {
  const deletedAuthUids = [];
  const db = createInMemoryFirestore({
    user_invitations: {
      inv_mid_setup: {
        email: "mid.setup@gmail.com",
        role: "staf_lab",
        assignedMajorId: "major_tkj",
        assignedMajorCode: "TKJ",
        assignedLabIds: ["TKJ1"],
        status: "INVITED",
        claimedUid: "",
        expiresAtMs: Date.now() + 60000,
      },
      inv_mid_setup_old: {
        email: "mid.setup@gmail.com",
        role: "staf_lab",
        status: "REVOKED",
        claimedUid: "",
      },
    },
    access_requests: {
      uid_mid_auth: {
        uid: "uid_mid_auth",
        email: "mid.setup@gmail.com",
        status: "PENDING",
      },
    },
    users: {
      uid_mid_auth: {
        email: "mid.setup@gmail.com",
        role: "pending",
        status: "PENDING_APPROVAL",
      },
      uid_unrelated_active: {
        email: "other.active@gmail.com",
        role: "staf_lab",
        status: "ACTIVE",
      },
    },
  });

  const sharedAdmin = () => ({
    db,
    FieldValue: fakeFieldValue,
    auth: {
      verifyIdToken: async (tok) => {
        if (tok === "creator_tok") {
          return {
            uid: "uid_creator",
            email: "muhamadfahmi3240@gmail.com",
            email_verified: true,
            name: "Creator Web",
          };
        }
        return {
          uid: "uid_mid_auth",
          email: "mid.setup@gmail.com",
          email_verified: true,
        };
      },
      getUserByEmail: async (em) =>
        em === "mid.setup@gmail.com" ? { uid: "uid_mid_auth" } : null,
      deleteUser: async (uid) => deletedAuthUids.push(uid),
    },
  });

  const accessHandler = createAccessRequestsHandler({
    FieldValue: fakeFieldValue,
    ensureAdminInitialized: sharedAdmin,
  });

  const revokeRes = createMockRes();
  await accessHandler(
    {
      method: "POST",
      headers: { authorization: "Bearer creator_tok" },
      body: { action: "revoke_invite", inviteId: "inv_mid_setup" },
    },
    revokeRes
  );

  assert.equal(revokeRes.statusCode, 200);
  assert.equal(revokeRes.body.ok, true);
  assert.equal(revokeRes.body.deleted, true);
  assert.equal(revokeRes.body.authDeleted, true);
  assert.deepEqual(deletedAuthUids, ["uid_mid_auth"]);
  assert.equal(db._store.get("user_invitations").get("inv_mid_setup"), undefined);
  assert.equal(db._store.get("user_invitations").get("inv_mid_setup_old"), undefined);
  assert.equal(db._store.get("access_requests").get("uid_mid_auth"), undefined);
  assert.equal(db._store.get("users").get("uid_mid_auth"), undefined);
  assert.ok(db._store.get("users").get("uid_unrelated_active"));

  const auditEntries = Array.from((db._store.get("audit_logs") || new Map()).values());
  assert.ok(
    auditEntries.some((a) => a.action === "REVOKE_INVITE" && a.entityId === "inv_mid_setup"),
    "Expected REVOKE_INVITE audit log"
  );

  const inviteHandler = createCompleteInviteHandler({
    FieldValue: fakeFieldValue,
    ensureAdminInitialized: sharedAdmin,
  });
  const postCompleteRes = createMockRes();
  await inviteHandler(
    {
      method: "POST",
      headers: { authorization: "Bearer mid_user_tok" },
      body: {
        inviteId: "inv_mid_setup",
        name: "User Telat",
        phone: "081234567899",
        nipNim: "19910202 202101 1 009",
        addressDetail: SAMPLE_ADDRESS_DETAIL,
      },
    },
    postCompleteRes
  );
  assert.equal(postCompleteRes.statusCode, 404);
});

test("revoke_invite cleans up expired invite idempotently when Auth user is absent, and aborts Firestore delete when Auth delete fails", async () => {
  const db = createInMemoryFirestore({
    user_invitations: {
      inv_expired_no_auth: {
        email: "expired.none@gmail.com",
        role: "staf_lab",
        status: "INVITED",
        claimedUid: "",
        expiresAtMs: Date.now() - 10_000,
      },
      inv_auth_error: {
        email: "fail.auth@gmail.com",
        role: "staf_lab",
        status: "INVITED",
        claimedUid: "",
        expiresAtMs: Date.now() + 60_000,
      },
    },
  });

  const handler = createAccessRequestsHandler({
    FieldValue: fakeFieldValue,
    ensureAdminInitialized: () => ({
      db,
      FieldValue: fakeFieldValue,
      auth: {
        verifyIdToken: async () => ({
          uid: "uid_creator",
          email: "muhamadfahmi3240@gmail.com",
          email_verified: true,
        }),
        getUserByEmail: async (em) => {
          if (em === "expired.none@gmail.com") {
            const err = new Error("User not found");
            err.code = "auth/user-not-found";
            throw err;
          }
          if (em === "fail.auth@gmail.com") {
            return { uid: "uid_fail_auth" };
          }
          return null;
        },
        deleteUser: async (uid) => {
          if (uid === "uid_fail_auth") {
            const err = new Error("Internal auth error");
            err.code = "auth/internal-error";
            throw err;
          }
        },
      },
    }),
  });

  const expiredRes = createMockRes();
  await handler(
    {
      method: "POST",
      headers: { authorization: "Bearer creator_tok" },
      body: { action: "revoke_invite", inviteId: "inv_expired_no_auth" },
    },
    expiredRes
  );
  assert.equal(expiredRes.statusCode, 200);
  assert.equal(expiredRes.body.authDeleted, false);
  assert.equal(db._store.get("user_invitations").get("inv_expired_no_auth"), undefined);

  const failRes = createMockRes();
  await handler(
    {
      method: "POST",
      headers: { authorization: "Bearer creator_tok" },
      body: { action: "revoke_invite", inviteId: "inv_auth_error" },
    },
    failRes
  );
  assert.equal(failRes.statusCode, 500);
  assert.ok(
    db._store.get("user_invitations").get("inv_auth_error"),
    "Invitation doc must NOT be deleted when Firebase Auth deletion fails"
  );
});

test("create_and_send_invite provisions Firebase Auth user immediately, binds claimedUid, rejects creator_web/untrusted host, and rolls back on send failure", async () => {
  const prevApiKey = process.env.FIREBASE_WEB_API_KEY;
  process.env.FIREBASE_WEB_API_KEY = "AIzaSyTestWebKey123";
  try {
    const createdUsers = [];
    const deletedUsers = [];
    const db = createInMemoryFirestore({
      users: {
        uid_active: {
          email: "active@gmail.com",
          role: "staf_lab",
          status: "ACTIVE",
        },
      },
    });

    const makeAdmin = (authOverrides = {}) => () => ({
      db,
      projectId: "demo-project",
      FieldValue: fakeFieldValue,
      auth: {
        verifyIdToken: async (tok, checkRevoked) => {
          assert.equal(checkRevoked, true);
          return {
            uid: "uid_creator",
            email: "muhamadfahmi3240@gmail.com",
            email_verified: true,
            name: "Creator Web",
          };
        },
        getUserByEmail: async (em) => {
          if (em === "pending.existing@gmail.com") return { uid: "uid_existing_pending", disabled: false };
          const err = new Error("not found");
          err.code = "auth/user-not-found";
          throw err;
        },
        createUser: async (payload) => {
          const uid = `uid_created_${createdUsers.length + 1}`;
          createdUsers.push({ uid, ...payload });
          return { uid, ...payload };
        },
        deleteUser: async (uid) => {
          deletedUsers.push(uid);
        },
        ...authOverrides,
      },
    });

    // Reject creator_web role
    const badRoleRes = createMockRes();
    await createAccessRequestsHandler({
      FieldValue: fakeFieldValue,
      fetch: async () => ({ ok: true, status: 200, json: async () => ({}) }),
      ensureAdminInitialized: makeAdmin(),
    })(
      {
        method: "POST",
        headers: { authorization: "Bearer tok" },
        body: {
          action: "create_and_send_invite",
          email: "new1@gmail.com",
          role: "creator_web",
          assignedMajorId: "major_tkj",
          assignedMajorCode: "TKJ",
          assignedLabIds: ["TKJ1"],
          positionHint: "Staff Lab",
          baseUrl: "https://simlab-vercel-push-backend.vercel.app",
        },
      },
      badRoleRes
    );
    assert.equal(badRoleRes.statusCode, 400);
    assert.equal(createdUsers.length, 0);

    // Reject untrusted baseUrl host
    const badHostRes = createMockRes();
    await createAccessRequestsHandler({
      FieldValue: fakeFieldValue,
      fetch: async () => ({ ok: true, status: 200, json: async () => ({}) }),
      ensureAdminInitialized: makeAdmin(),
    })(
      {
        method: "POST",
        headers: { authorization: "Bearer tok" },
        body: {
          action: "create_and_send_invite",
          email: "new1@gmail.com",
          role: "staf_lab",
          assignedMajorId: "major_tkj",
          assignedMajorCode: "TKJ",
          assignedLabIds: ["TKJ1"],
          positionHint: "Staff Lab",
          baseUrl: "https://evil.example.com",
        },
      },
      badHostRes
    );
    assert.equal(badHostRes.statusCode, 400);

    // Reject already ACTIVE email
    const activeRes = createMockRes();
    await createAccessRequestsHandler({
      FieldValue: fakeFieldValue,
      fetch: async () => ({ ok: true, status: 200, json: async () => ({}) }),
      ensureAdminInitialized: makeAdmin(),
    })(
      {
        method: "POST",
        headers: { authorization: "Bearer tok" },
        body: {
          action: "create_and_send_invite",
          email: "active@gmail.com",
          role: "staf_lab",
          assignedMajorId: "major_tkj",
          assignedMajorCode: "TKJ",
          assignedLabIds: ["TKJ1"],
          positionHint: "Staff Lab",
          baseUrl: "https://simlab-vercel-push-backend.vercel.app",
        },
      },
      activeRes
    );
    assert.equal(activeRes.statusCode, 409);

    // Happy path creates Auth user + invite bound to claimedUid + audit log
    const okRes = createMockRes();
    await createAccessRequestsHandler({
      FieldValue: fakeFieldValue,
      fetch: async () => ({ ok: true, status: 200, json: async () => ({}) }),
      ensureAdminInitialized: makeAdmin(),
    })(
      {
        method: "POST",
        headers: { authorization: "Bearer tok" },
        body: {
          action: "create_and_send_invite",
          email: "new.guru@gmail.com",
          role: "kaprog",
          assignedMajorId: "major_tkj",
          assignedMajorCode: "TKJ",
          assignedLabIds: ["TKJ1"],
          positionHint: "Kepala Program",
          baseUrl: "https://simlab-vercel-push-backend.vercel.app",
        },
      },
      okRes
    );
    assert.equal(okRes.statusCode, 200);
    assert.equal(okRes.body.authUserCreated, true);
    assert.equal(okRes.body.invitation.claimedUid, "uid_created_1");
    assert.equal(okRes.body.invitation.positionHint, "Kepala Program");
    const savedInv = db._store.get("user_invitations").get(okRes.body.invitation.id);
    assert.equal(savedInv.claimedUid, "uid_created_1");

    // Rollback deletes newly created Auth user and invite doc when sendOobCode fails
    const failSendRes = createMockRes();
    await createAccessRequestsHandler({
      FieldValue: fakeFieldValue,
      fetch: async () => ({
        ok: false,
        status: 400,
        json: async () => ({ error: { message: "UNAUTHORIZED_DOMAIN" } }),
      }),
      ensureAdminInitialized: makeAdmin(),
    })(
      {
        method: "POST",
        headers: { authorization: "Bearer tok" },
        body: {
          action: "create_and_send_invite",
          email: "rollback.user@gmail.com",
          role: "staf_lab",
          assignedMajorId: "major_tkj",
          assignedMajorCode: "TKJ",
          assignedLabIds: ["TKJ1"],
          positionHint: "Staff Lab",
          baseUrl: "https://simlab-vercel-push-backend.vercel.app",
        },
      },
      failSendRes
    );
    assert.equal(failSendRes.statusCode, 400);
    assert.deepEqual(deletedUsers, ["uid_created_2"]);
    assert.equal(db._store.get("user_invitations").size, 1);

    // Existing pending Auth user is reused and NOT deleted when email fails
    const reuseFailRes = createMockRes();
    await createAccessRequestsHandler({
      FieldValue: fakeFieldValue,
      fetch: async () => ({
        ok: false,
        status: 400,
        json: async () => ({ error: { message: "TOO_MANY_ATTEMPTS_TRY_LATER" } }),
      }),
      ensureAdminInitialized: makeAdmin(),
    })(
      {
        method: "POST",
        headers: { authorization: "Bearer tok" },
        body: {
          action: "create_and_send_invite",
          email: "pending.existing@gmail.com",
          role: "staf_lab",
          assignedMajorId: "major_tkj",
          assignedMajorCode: "TKJ",
          assignedLabIds: ["TKJ1"],
          positionHint: "Staff Lab",
          baseUrl: "https://simlab-vercel-push-backend.vercel.app",
        },
      },
      reuseFailRes
    );
    assert.equal(reuseFailRes.statusCode, 400);
    assert.deepEqual(deletedUsers, ["uid_created_2"]);
  } finally {
    if (prevApiKey === undefined) delete process.env.FIREBASE_WEB_API_KEY;
    else process.env.FIREBASE_WEB_API_KEY = prevApiKey;
  }
});

test("resend_invite recreates missing Auth user and refreshes claimedUid and expiry", async () => {
  const prevApiKey = process.env.FIREBASE_WEB_API_KEY;
  process.env.FIREBASE_WEB_API_KEY = "AIzaSyTestWebKey123";
  try {
    const db = createInMemoryFirestore({
      user_invitations: {
        inv_resend: {
          email: "resend.target@gmail.com",
          role: "staf_lab",
          assignedMajorId: "major_tkj",
          assignedMajorCode: "TKJ",
          assignedLabIds: ["TKJ1"],
          positionHint: "Staff Lab",
          status: "INVITED",
          inviteUrl: "https://simlab-vercel-push-backend.vercel.app/invite?inviteId=inv_resend&email=resend.target%40gmail.com",
          claimedUid: "",
          expiresAtMs: 1_000,
        },
      },
    });
    const res = createMockRes();
    await createAccessRequestsHandler({
      FieldValue: fakeFieldValue,
      nowMs: () => 5_000_000,
      fetch: async () => ({ ok: true, status: 200, json: async () => ({}) }),
      ensureAdminInitialized: () => ({
        db,
        projectId: "demo-project",
        FieldValue: fakeFieldValue,
        auth: {
          verifyIdToken: async () => ({
            uid: "uid_creator",
            email: "muhamadfahmi3240@gmail.com",
            email_verified: true,
          }),
          getUserByEmail: async () => {
            const err = new Error("not found");
            err.code = "auth/user-not-found";
            throw err;
          },
          createUser: async (payload) => ({ uid: "uid_recreated", ...payload }),
        },
      }),
    })(
      {
        method: "POST",
        headers: { authorization: "Bearer tok" },
        body: { action: "resend_invite", inviteId: "inv_resend" },
      },
      res
    );
    assert.equal(res.statusCode, 200);
    assert.equal(res.body.authUserCreated, true);
    assert.equal(res.body.claimedUid, "uid_recreated");
    const updated = db._store.get("user_invitations").get("inv_resend");
    assert.equal(updated.claimedUid, "uid_recreated");
    assert.ok(updated.expiresAtMs > 5_000_000);
  } finally {
    if (prevApiKey === undefined) delete process.env.FIREBASE_WEB_API_KEY;
    else process.env.FIREBASE_WEB_API_KEY = prevApiKey;
  }
});

test("complete-invite enforces claimedUid binding and server-locked canonical position", async () => {
  const db = createInMemoryFirestore({
    user_invitations: {
      inv_bound: {
        email: "kaprog.tkj@gmail.com",
        role: "kaprog",
        assignedMajorId: "major_tkj",
        assignedMajorCode: "TKJ",
        assignedLabIds: ["TKJ1"],
        positionHint: "Kepala Program",
        claimedUid: "uid_expected",
        status: "INVITED",
        expiresAtMs: Date.now() + 60_000,
      },
    },
  });

  const mismatchRes = createMockRes();
  await createCompleteInviteHandler({
    FieldValue: fakeFieldValue,
    ensureAdminInitialized: () => ({
      db,
      FieldValue: fakeFieldValue,
      auth: {
        verifyIdToken: async () => ({
          uid: "uid_attacker",
          email: "kaprog.tkj@gmail.com",
          email_verified: true,
        }),
      },
    }),
  })(
    {
      method: "GET",
      headers: { authorization: "Bearer tok" },
      query: { inviteId: "inv_bound" },
    },
    mismatchRes
  );
  assert.equal(mismatchRes.statusCode, 403);

  const okRes = createMockRes();
  await createCompleteInviteHandler({
    FieldValue: fakeFieldValue,
    ensureAdminInitialized: () => ({
      db,
      FieldValue: fakeFieldValue,
      auth: {
        verifyIdToken: async () => ({
          uid: "uid_expected",
          email: "kaprog.tkj@gmail.com",
          email_verified: true,
        }),
      },
    }),
  })(
    {
      method: "POST",
      headers: { authorization: "Bearer tok" },
      body: {
        inviteId: "inv_bound",
        name: "Hendra Wijaya",
        nipNim: "19800101 200501 1 001",
        phone: "081234567890",
        position: "Staff Lab",
        addressDetail: SAMPLE_ADDRESS_DETAIL,
      },
    },
    okRes
  );
  assert.equal(okRes.statusCode, 200);
  const savedUser = db._store.get("users").get("uid_expected");
  assert.equal(savedUser.position, "Kepala Program");
});

test("invite-page serves watchdog timeout, retry button, Firebase 13.5.1, security headers, and locked canonical Jabatan dropdown", async () => {
  const invitePageHandler = require("../api/invite-page");
  let html = "";
  const headers = {};
  const res = {
    statusCode: 200,
    setHeader(k, v) {
      headers[k.toLowerCase()] = v;
    },
    status(c) {
      this.statusCode = c;
      return this;
    },
    send(body) {
      html = body;
      return this;
    },
  };
  await invitePageHandler({}, res);
  assert.equal(res.statusCode, 200);
  assert.equal(headers["x-content-type-options"], "nosniff");
  assert.equal(headers["referrer-policy"], "no-referrer");
  assert.equal(headers["x-frame-options"], "DENY");
  assert.match(html, /firebasejs\/13\.5\.1\/firebase-auth\.js/);
  assert.match(html, /btn-retry-verify/);
  assert.match(html, /__simlabWatchdogTimer/);
  assert.match(html, /15000/);
  assert.match(html, /<select id="field-position" disabled>/);
  assert.match(html, /<option value="Staff Lab">Staff Lab<\/option>/);
  assert.match(html, /<option value="Kepala Laboratorium">Kepala Laboratorium<\/option>/);
  assert.match(html, /<option value="Kepala Program">Kepala Program<\/option>/);
  assert.match(html, /emsifa\.com\/api-wilayah-indonesia\/v2/);
  assert.match(html, /id="field-nip"[^>]*minlength="4"/);
  assert.match(html, /id="addr-province"/);
  assert.match(html, /id="addr-regency"/);
  assert.match(html, /id="addr-district"/);
  assert.match(html, /id="addr-village"/);
  assert.match(html, /id="addr-postal"/);
  assert.match(html, /id="addr-street"/);
  assert.match(html, /id="addr-rt"/);
  assert.match(html, /id="addr-rw"/);
});





