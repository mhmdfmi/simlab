const test = require("node:test");
const assert = require("node:assert/strict");
const { createHandler } = require("../api/index");

function createMockRes() {
  return {
    statusCode: 200,
    headers: {},
    body: null,
    isJson: false,
    setHeader(k, v) {
      this.headers[k] = v;
    },
    status(code) {
      this.statusCode = code;
      return this;
    },
    json(payload) {
      this.isJson = true;
      this.body = payload;
      return this;
    },
    send(payload) {
      this.body = payload;
      return this;
    },
  };
}

test("root handler shows clean normal status HTML without sensitive Firebase info", async () => {
  const handler = createHandler({
    getEnv: () => ({
      FIREBASE_WEB_API_KEY: "AIzaSySecretKey123",
      CRON_SECRET: "super-secret-cron-token",
    }),
    parseServiceAccountFromEnv: () => ({
      configured: true,
      projectId: "gen-lang-client-0379675393",
    }),
    ensureAdminInitialized: () => ({ db: {} }),
    probeFirestoreAccess: async () => ({ ok: true, error: "" }),
  });

  const res = createMockRes();
  await handler({ headers: { accept: "text/html" } }, res);

  assert.equal(res.statusCode, 200);
  assert.match(res.body, /BERJALAN NORMAL/);
  assert.match(res.body, /Backend berjalan dengan normal/);
  assert.doesNotMatch(res.body, /gen-lang-client-0379675393/);
  assert.doesNotMatch(res.body, /ai-studio-android-simlabtk/);
  assert.doesNotMatch(res.body, /FIREBASE_WEB_API_KEY/);
  assert.doesNotMatch(res.body, /CRON_SECRET/);
  assert.doesNotMatch(res.body, /\/api\/health/);
});

test("root handler shows brief non-sensitive problem summary without leaking raw error details", async () => {
  const handler = createHandler({
    getEnv: () => ({}),
    parseServiceAccountFromEnv: () => ({
      configured: true,
      projectId: "gen-lang-client-0379675393",
    }),
    ensureAdminInitialized: () => ({ db: {} }),
    probeFirestoreAccess: async () => ({
      ok: false,
      error: "PERMISSION_DENIED: sensitive internal stack detail",
    }),
  });

  const htmlRes = createMockRes();
  await handler({ headers: { accept: "text/html" } }, htmlRes);
  assert.equal(htmlRes.statusCode, 200);
  assert.match(htmlRes.body, /PERLU PERHATIAN/);
  assert.match(htmlRes.body, /konfigurasi environment server belum lengkap/i);
  assert.match(htmlRes.body, /layanan database sedang mengalami gangguan/i);
  assert.doesNotMatch(htmlRes.body, /PERMISSION_DENIED/);
  assert.doesNotMatch(htmlRes.body, /sensitive internal stack detail/);
  assert.doesNotMatch(htmlRes.body, /gen-lang-client-0379675393/);

  const jsonRes = createMockRes();
  await handler({ headers: { accept: "application/json" } }, jsonRes);
  assert.equal(jsonRes.statusCode, 200);
  assert.equal(jsonRes.body.ok, false);
  assert.equal(jsonRes.body.status, "degraded");
  assert.equal(jsonRes.body.issues.length, 2);
  assert.equal("projectId" in jsonRes.body, false);
  assert.equal("databaseId" in jsonRes.body, false);
  assert.equal("firestoreError" in jsonRes.body, false);
});
