const test = require("node:test");
const assert = require("node:assert/strict");
const {
  getAppCheckMode,
  parseRecaptchaConfigFromEnv,
  extractAppCheckToken,
  verifyAppCheckRequest,
} = require("../lib/firebase-admin");
const { createHandler: createAccessRequestsHandler } = require("../api/access-requests");
const { createHandler: createCompleteInviteHandler } = require("../api/complete-invite");
const { createHandler: createDispatchHandler } = require("../api/dispatch-notification");
const healthHandler = require("../api/health");
const invitePageHandler = require("../api/invite-page");

function createMockRes() {
  return {
    statusCode: 200,
    headers: {},
    body: null,
    setHeader(k, v) {
      this.headers[String(k).toLowerCase()] = v;
    },
    status(code) {
      this.statusCode = code;
      return this;
    },
    json(payload) {
      this.body = payload;
      return this;
    },
    send(payload) {
      this.body = payload;
      return this;
    },
  };
}

test("getAppCheckMode defaults to monitor and supports enforce and off", () => {
  assert.equal(getAppCheckMode({}), "monitor");
  assert.equal(getAppCheckMode({ APP_CHECK_MODE: "" }), "monitor");
  assert.equal(getAppCheckMode({ APP_CHECK_MODE: "unknown" }), "monitor");
  assert.equal(getAppCheckMode({ APP_CHECK_MODE: "enforce" }), "enforce");
  assert.equal(getAppCheckMode({ APP_CHECK_MODE: "STRICT" }), "enforce");
  assert.equal(getAppCheckMode({ APP_CHECK_MODE: "monitor" }), "monitor");
  assert.equal(getAppCheckMode({ APP_CHECK_MODE: "WARN" }), "monitor");
  assert.equal(getAppCheckMode({ APP_CHECK_MODE: "off" }), "off");
  assert.equal(getAppCheckMode({ APP_CHECK_MODE: "disabled" }), "off");
  assert.equal(getAppCheckMode({ APP_CHECK_MODE: "false" }), "off");
});

test("parseRecaptchaConfigFromEnv reads RECAPTCHA_SITE_KEY safely", () => {
  assert.deepEqual(parseRecaptchaConfigFromEnv({}), { configured: false, siteKey: "" });
  assert.deepEqual(
    parseRecaptchaConfigFromEnv({ RECAPTCHA_SITE_KEY: "  6LcTestKey123  " }),
    { configured: true, siteKey: "6LcTestKey123" }
  );
});

test("extractAppCheckToken reads X-Firebase-AppCheck header case-insensitively", () => {
  assert.equal(extractAppCheckToken({ headers: { "x-firebase-appcheck": "tok1" } }), "tok1");
  assert.equal(extractAppCheckToken({ headers: { "X-Firebase-AppCheck": "tok2" } }), "tok2");
  assert.equal(extractAppCheckToken({ headers: { "X-FIREBASE-APPCHECK": "tok3" } }), "tok3");
  assert.equal(extractAppCheckToken({ headers: {} }), "");
});

test("verifyAppCheckRequest handles enforce, monitor, off, and missing verifier", async () => {
  const validAdmin = {
    appCheck: {
      verifyToken: async (tok) => {
        if (tok === "good-token") return { appId: "simlab-app" };
        throw new Error("Invalid App Check token");
      },
    },
  };

  // enforce: missing token -> 401 APP_CHECK_REQUIRED
  const resMissing = createMockRes();
  const rMissing = await verifyAppCheckRequest({
    req: { headers: {} },
    admin: validAdmin,
    mode: "enforce",
    res: resMissing,
    routeLabel: "test",
  });
  assert.equal(rMissing.ok, false);
  assert.equal(resMissing.statusCode, 401);
  assert.equal(resMissing.body.code, "APP_CHECK_REQUIRED");

  // enforce: invalid token -> 401 APP_CHECK_INVALID
  const resInvalid = createMockRes();
  const rInvalid = await verifyAppCheckRequest({
    req: { headers: { "x-firebase-appcheck": "bad-token" } },
    admin: validAdmin,
    mode: "enforce",
    res: resInvalid,
    routeLabel: "test",
  });
  assert.equal(rInvalid.ok, false);
  assert.equal(resInvalid.statusCode, 401);
  assert.equal(resInvalid.body.code, "APP_CHECK_INVALID");

  // enforce: missing verifier -> 503 APP_CHECK_UNAVAILABLE
  const resUnavail = createMockRes();
  const rUnavail = await verifyAppCheckRequest({
    req: { headers: { "x-firebase-appcheck": "good-token" } },
    admin: {},
    mode: "enforce",
    res: resUnavail,
    routeLabel: "test",
  });
  assert.equal(rUnavail.ok, false);
  assert.equal(resUnavail.statusCode, 503);
  assert.equal(resUnavail.body.code, "APP_CHECK_UNAVAILABLE");

  // enforce: valid token -> ok
  const resValid = createMockRes();
  const rValid = await verifyAppCheckRequest({
    req: { headers: { "x-firebase-appcheck": "good-token" } },
    admin: validAdmin,
    mode: "enforce",
    res: resValid,
    routeLabel: "test",
  });
  assert.equal(rValid.ok, true);
  assert.equal(rValid.claims.appId, "simlab-app");

  // monitor: missing token -> ok (monitored)
  const resMonitor = createMockRes();
  const rMonitor = await verifyAppCheckRequest({
    req: { headers: {} },
    admin: validAdmin,
    mode: "monitor",
    res: resMonitor,
    routeLabel: "test",
  });
  assert.equal(rMonitor.ok, true);
  assert.equal(rMonitor.monitored, true);

  // off: bypasses completely
  const resOff = createMockRes();
  const rOff = await verifyAppCheckRequest({
    req: { headers: {} },
    admin: null,
    mode: "off",
    res: resOff,
    routeLabel: "test",
  });
  assert.equal(rOff.ok, true);
  assert.equal(rOff.bypassed, true);
});

test("endpoints default to monitor mode while still enforcing ID token auth, and block in explicit enforce mode with cron bypass", async () => {
  const prevCron = process.env.CRON_SECRET;
  const prevMode = process.env.APP_CHECK_MODE;
  process.env.CRON_SECRET = "cron-bypass-secret";
  delete process.env.APP_CHECK_MODE;
  try {
    const makeQuery = () => ({
      where: () => makeQuery(),
      orderBy: () => makeQuery(),
      limit: () => makeQuery(),
      get: async () => ({ empty: true, size: 0, docs: [] }),
    });
    const fakeAdmin = () => ({
      db: {
        collection: () => ({
          where: () => makeQuery(),
          orderBy: () => makeQuery(),
          limit: () => makeQuery(),
          get: async () => ({ empty: true, size: 0, docs: [] }),
          doc: () => ({
            get: async () => ({ exists: false, data: () => ({}), get: () => undefined }),
          }),
        }),
        batch: () => ({
          set: () => {},
          update: () => {},
          delete: () => {},
          commit: async () => {},
        }),
      },
      appCheck: {
        verifyToken: async (tok) => {
          if (tok === "valid-ac") return { appId: "test-app" };
          throw new Error("bad");
        },
      },
      auth: {
        verifyIdToken: async () => ({ uid: "u1", email: "user@gmail.com", email_verified: true }),
      },
      messaging: {},
      FieldValue: { serverTimestamp: () => "__TS__", increment: (n) => n },
    });

    // Default monitor mode: missing App Check does NOT block, but missing ID token STILL returns 401
    const monitorNoIdRes = createMockRes();
    await createAccessRequestsHandler({ ensureAdminInitialized: fakeAdmin })(
      { method: "POST", headers: {}, body: { action: "expire_self" } },
      monitorNoIdRes
    );
    assert.equal(monitorNoIdRes.statusCode, 401);
    assert.notEqual(monitorNoIdRes.body.code, "APP_CHECK_REQUIRED");

    // Default monitor mode: missing App Check with valid Creator ID token reaches authorization handler (not APP_CHECK_REQUIRED)
    const monitorRevokeNonCreatorRes = createMockRes();
    await createAccessRequestsHandler({ ensureAdminInitialized: fakeAdmin })(
      {
        method: "POST",
        headers: { authorization: "Bearer idtok" },
        body: { action: "revoke_invite", inviteId: "inv1" },
      },
      monitorRevokeNonCreatorRes
    );
    assert.equal(monitorRevokeNonCreatorRes.statusCode, 403);

    // Explicit enforce mode blocks missing X-Firebase-AppCheck on all non-cron routes
    process.env.APP_CHECK_MODE = "enforce";

    // access-requests POST without App Check -> 401 APP_CHECK_REQUIRED
    const arRes = createMockRes();
    await createAccessRequestsHandler({ ensureAdminInitialized: fakeAdmin })(
      { method: "POST", headers: { authorization: "Bearer idtok" }, body: { action: "expire_self" } },
      arRes
    );
    assert.equal(arRes.statusCode, 401);
    assert.equal(arRes.body.code, "APP_CHECK_REQUIRED");

    // complete-invite GET without App Check -> 401 APP_CHECK_REQUIRED
    const ciRes = createMockRes();
    await createCompleteInviteHandler({ ensureAdminInitialized: fakeAdmin })(
      { method: "GET", headers: { authorization: "Bearer idtok" }, query: { inviteId: "inv1" } },
      ciRes
    );
    assert.equal(ciRes.statusCode, 401);
    assert.equal(ciRes.body.code, "APP_CHECK_REQUIRED");

    // dispatch-notification POST without App Check -> 401 APP_CHECK_REQUIRED
    const dnRes = createMockRes();
    await createDispatchHandler({ ensureAdminInitialized: fakeAdmin })(
      { method: "POST", headers: { authorization: "Bearer idtok" }, body: { notifId: "n1" } },
      dnRes
    );
    assert.equal(dnRes.statusCode, 401);
    assert.equal(dnRes.body.code, "APP_CHECK_REQUIRED");

    // cron GET on access-requests with CRON_SECRET and NO App Check header -> 200 even in enforce mode
    const cronRes = createMockRes();
    await createAccessRequestsHandler({ ensureAdminInitialized: fakeAdmin })(
      { method: "GET", headers: { authorization: "Bearer cron-bypass-secret" } },
      cronRes
    );
    assert.equal(cronRes.statusCode, 200);
    assert.equal(cronRes.body.ok, true);
  } finally {
    if (prevCron === undefined) delete process.env.CRON_SECRET;
    else process.env.CRON_SECRET = prevCron;
    if (prevMode === undefined) delete process.env.APP_CHECK_MODE;
    else process.env.APP_CHECK_MODE = prevMode;
  }
});

test("health endpoint exposes recaptchaConfigured and appCheckMode without leaking RECAPTCHA_SITE_KEY", async () => {
  const prevKey = process.env.RECAPTCHA_SITE_KEY;
  const prevMode = process.env.APP_CHECK_MODE;
  const prevSa = process.env.FIREBASE_SERVICE_ACCOUNT_JSON;
  process.env.RECAPTCHA_SITE_KEY = "6Lc_SECRET_LOOKING_SITE_KEY_VALUE";
  process.env.APP_CHECK_MODE = "monitor";
  delete process.env.FIREBASE_SERVICE_ACCOUNT_JSON;
  try {
    const res = createMockRes();
    await healthHandler({ method: "GET", headers: {} }, res);
    assert.equal(res.statusCode, 200);
    assert.equal(res.body.recaptchaConfigured, true);
    assert.equal(res.body.appCheckMode, "monitor");
    assert.equal(JSON.stringify(res.body).includes("6Lc_SECRET_LOOKING_SITE_KEY_VALUE"), false);
  } finally {
    if (prevKey === undefined) delete process.env.RECAPTCHA_SITE_KEY;
    else process.env.RECAPTCHA_SITE_KEY = prevKey;
    if (prevMode === undefined) delete process.env.APP_CHECK_MODE;
    else process.env.APP_CHECK_MODE = prevMode;
    if (prevSa === undefined) delete process.env.FIREBASE_SERVICE_ACCOUNT_JSON;
    else process.env.FIREBASE_SERVICE_ACCOUNT_JSON = prevSa;
  }
});

test("invite-page integrates Firebase App Check 13.5.1 with ReCaptchaEnterpriseProvider and X-Firebase-AppCheck header", async () => {
  const prevKey = process.env.RECAPTCHA_SITE_KEY;
  const prevMode = process.env.APP_CHECK_MODE;
  process.env.RECAPTCHA_SITE_KEY = "6LcEnterpriseSiteKeyTest";
  process.env.APP_CHECK_MODE = "enforce";
  try {
    const res = createMockRes();
    await invitePageHandler({}, res);
    const html = String(res.body || "");
    assert.equal(res.statusCode, 200);
    assert.match(html, /firebasejs\/13\.5\.1\/firebase-app-check\.js/);
    assert.match(html, /ReCaptchaEnterpriseProvider/);
    assert.match(html, /initializeAppCheck/);
    assert.match(html, /X-Firebase-AppCheck/);
    assert.match(html, /6LcEnterpriseSiteKeyTest/);
    assert.match(html, /APP_CHECK_INVALID/);
    assert.match(html, /"appCheckMode":"enforce"/);
  } finally {
    if (prevKey === undefined) delete process.env.RECAPTCHA_SITE_KEY;
    else process.env.RECAPTCHA_SITE_KEY = prevKey;
    if (prevMode === undefined) delete process.env.APP_CHECK_MODE;
    else process.env.APP_CHECK_MODE = prevMode;
  }
});
