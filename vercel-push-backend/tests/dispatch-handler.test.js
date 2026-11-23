const test = require("node:test");
const assert = require("node:assert/strict");
const { createHandler } = require("../api/dispatch-notification");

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
