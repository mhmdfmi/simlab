const test = require("node:test");
const assert = require("node:assert/strict");
const { createHandler: createAccessRequestsHandler } = require("../api/access-requests");
const {
  NOTIF_READ_RETENTION_MS,
  LOG_ARCHIVE_AFTER_MS,
  LOG_PURGE_AFTER_MS,
} = require("../lib/retention-cleanup");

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

function toMs(v) {
  if (v instanceof Date) return v.getTime();
  if (typeof v === "number") return v;
  return 0;
}

function createRetentionFirestore(seed = {}) {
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
      async delete() {
        getCol(colName).delete(docId);
      },
    };
  }

  function matchFilter(data, f) {
    const rawVal = data[f.field];
    const targetVal = f.val;
    if (f.op === "==") return rawVal === targetVal;
    const lhs = toMs(rawVal);
    const rhs = toMs(targetVal);
    if (f.op === ">") return lhs > rhs;
    if (f.op === "<=") return lhs > 0 && lhs <= rhs;
    return false;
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
          if (filters.every((f) => matchFilter(data, f))) {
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

  return {
    _store: store,
    collection(colName) {
      return {
        doc(docId) {
          return makeDocRef(colName, docId);
        },
        where(field, op, val) {
          return makeQuery(colName, [{ field, op, val }], null);
        },
        limit(n) {
          return makeQuery(colName, [], n);
        },
      };
    },
    batch() {
      const ops = [];
      return {
        set: (ref, data, opts) => ops.push(() => ref.set(data, opts)),
        delete: (ref) => ops.push(() => ref.delete()),
        async commit() {
          for (const op of ops) {
            await op();
          }
        },
      };
    },
  };
}

const fakeFieldValue = {
  serverTimestamp: () => "__SERVER_TIMESTAMP__",
};

test("cron cleanup removes read notifications >24h, archives logs >30d, and purges logs >90d", async () => {
  const nowMs = 1_800_000_000_000;
  const db = createRetentionFirestore({
    access_requests: {},
    lab_notifications: {
      notif_read_old: {
        summary: "Sudah dibaca > 24 jam",
        firstReadAtMs: nowMs - NOTIF_READ_RETENTION_MS - 60_000,
      },
      notif_read_recent: {
        summary: "Baru dibaca 2 jam lalu",
        firstReadAtMs: nowMs - 2 * 60 * 60 * 1000,
      },
      notif_unread: {
        summary: "Belum dibaca",
      },
    },
    audit_logs: {
      log_recent: {
        actorId: "u1",
        action: "UPDATE_ASSET",
        createdAt: new Date(nowMs - 5 * 24 * 60 * 60 * 1000),
      },
      log_45d: {
        actorId: "u1",
        action: "CREATE_ASSET",
        labId: "TKJ1",
        createdAt: new Date(nowMs - LOG_ARCHIVE_AFTER_MS - 15 * 24 * 60 * 60 * 1000),
      },
      log_100d_unarchived: {
        actorId: "u1",
        action: "LOGIN",
        createdAt: new Date(nowMs - LOG_PURGE_AFTER_MS - 10 * 24 * 60 * 60 * 1000),
      },
    },
    audit_logs_archive: {
      arch_40d: {
        actorId: "u2",
        action: "DELETE_ASSET",
        createdAt: new Date(nowMs - 40 * 24 * 60 * 60 * 1000),
      },
      arch_95d: {
        actorId: "u2",
        action: "UPDATE_ASSET",
        createdAt: new Date(nowMs - LOG_PURGE_AFTER_MS - 5 * 24 * 60 * 60 * 1000),
      },
    },
  });

  const prevSecret = process.env.CRON_SECRET;
  process.env.CRON_SECRET = "test-cron-secret-123";
  try {
    const handler = createAccessRequestsHandler({
      FieldValue: fakeFieldValue,
      nowMs: () => nowMs,
      ensureAdminInitialized: () => ({
        db,
        FieldValue: fakeFieldValue,
        auth: {
          verifyIdToken: async () => {
            throw new Error("Should not verify user token on CRON_SECRET");
          },
        },
      }),
    });

    const res = createMockRes();
    await handler(
      {
        method: "GET",
        headers: { authorization: "Bearer test-cron-secret-123" },
      },
      res
    );

    assert.equal(res.statusCode, 200);
    assert.equal(res.body.ok, true);
    assert.equal(res.body.purgedNotifCount, 1);
    assert.equal(res.body.archivedLogCount, 1);
    assert.equal(res.body.purgedLogCount, 2);

    const notifs = db._store.get("lab_notifications");
    assert.equal(notifs.has("notif_read_old"), false);
    assert.equal(notifs.has("notif_read_recent"), true);
    assert.equal(notifs.has("notif_unread"), true);

    const activeLogs = db._store.get("audit_logs");
    assert.equal(activeLogs.has("log_recent"), true);
    assert.equal(activeLogs.has("log_45d"), false);
    assert.equal(activeLogs.has("log_100d_unarchived"), false);

    const archivedLogs = db._store.get("audit_logs_archive");
    assert.equal(archivedLogs.has("log_45d"), true);
    assert.equal(archivedLogs.get("log_45d").originalLogId, "log_45d");
    assert.equal(archivedLogs.has("arch_40d"), true);
    assert.equal(archivedLogs.has("arch_95d"), false);
  } finally {
    if (prevSecret === undefined) {
      delete process.env.CRON_SECRET;
    } else {
      process.env.CRON_SECRET = prevSecret;
    }
  }
});
