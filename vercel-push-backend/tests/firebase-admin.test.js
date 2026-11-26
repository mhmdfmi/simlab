const test = require("node:test");
const assert = require("node:assert/strict");
const {
  DATABASE_ID,
  normalizePrivateKey,
  parseServiceAccountFromEnv,
  parseWebClientConfigFromEnv,
} = require("../lib/firebase-admin");

test("DATABASE_ID matches Android firestore_database_id", () => {
  assert.equal(
    DATABASE_ID,
    "ai-studio-android-simlabtk-13ff2da3-0298-4a32-999a-c12ddfa9c3a1"
  );
});

test("parseServiceAccountFromEnv fails clearly when unset", () => {
  const result = parseServiceAccountFromEnv({});
  assert.equal(result.configured, false);
  assert.match(result.error, /FIREBASE_SERVICE_ACCOUNT_JSON/);
});

test("parseServiceAccountFromEnv parses plain JSON and normalizes private_key newlines", () => {
  const raw = JSON.stringify({
    type: "service_account",
    project_id: "gen-lang-client-0379675393",
    client_email: "firebase-adminsdk@gen-lang-client-0379675393.iam.gserviceaccount.com",
    private_key: "-----BEGIN PRIVATE KEY-----\\nABC123\\n-----END PRIVATE KEY-----\\n",
  });
  const result = parseServiceAccountFromEnv({ FIREBASE_SERVICE_ACCOUNT_JSON: raw });
  assert.equal(result.configured, true);
  assert.equal(result.projectId, "gen-lang-client-0379675393");
  assert.equal(
    result.serviceAccount.private_key,
    "-----BEGIN PRIVATE KEY-----\nABC123\n-----END PRIVATE KEY-----"
  );
});

test("parseServiceAccountFromEnv repairs unescaped raw newlines from mobile clipboard", () => {
  const malformedMultiline = `{
    "project_id": "gen-lang-client-0379675393",
    "client_email": "bot@gen-lang-client-0379675393.iam.gserviceaccount.com",
    "private_key": "-----BEGIN PRIVATE KEY-----
LINE1
LINE2
-----END PRIVATE KEY-----"
  }`;
  const result = parseServiceAccountFromEnv({
    FIREBASE_SERVICE_ACCOUNT_JSON: `'${malformedMultiline}'`,
  });
  assert.equal(result.configured, true);
  assert.equal(
    result.serviceAccount.private_key,
    normalizePrivateKey("-----BEGIN PRIVATE KEY-----\nLINE1\nLINE2\n-----END PRIVATE KEY-----")
  );
});

test("parseServiceAccountFromEnv supports Base64 JSON and split env vars", () => {
  const raw = JSON.stringify({
    project_id: "gen-lang-client-0379675393",
    client_email: "bot@gen-lang-client-0379675393.iam.gserviceaccount.com",
    private_key: "-----BEGIN PRIVATE KEY-----\\nXYZ\\n-----END PRIVATE KEY-----",
  });
  const b64 = Buffer.from(raw, "utf8").toString("base64");
  const fromB64 = parseServiceAccountFromEnv({ FIREBASE_SERVICE_ACCOUNT_JSON: b64 });
  assert.equal(fromB64.configured, true);
  assert.equal(fromB64.projectId, "gen-lang-client-0379675393");

  const fromSplit = parseServiceAccountFromEnv({
    FIREBASE_PROJECT_ID: "gen-lang-client-0379675393",
    FIREBASE_CLIENT_EMAIL: "bot@gen-lang-client-0379675393.iam.gserviceaccount.com",
    FIREBASE_PRIVATE_KEY: "-----BEGIN PRIVATE KEY-----\\nXYZ\\n-----END PRIVATE KEY-----",
  });
  assert.equal(fromSplit.configured, true);
  assert.equal(fromSplit.projectId, "gen-lang-client-0379675393");
});

test("parseWebClientConfigFromEnv supports FIREBASE_WEB_CONFIG JSON and FIREBASE_WEB_API_KEY", () => {
  const fromConfig = parseWebClientConfigFromEnv({
    FIREBASE_WEB_CONFIG: JSON.stringify({
      apiKey: "AIzaSyWebConfigKey",
      authDomain: "custom.firebaseapp.com",
      projectId: "gen-lang-client-0379675393",
    }),
  });
  assert.equal(fromConfig.configured, true);
  assert.equal(fromConfig.apiKey, "AIzaSyWebConfigKey");
  assert.equal(fromConfig.authDomain, "custom.firebaseapp.com");
  assert.equal(fromConfig.projectId, "gen-lang-client-0379675393");

  const fromApiKey = parseWebClientConfigFromEnv(
    { FIREBASE_WEB_API_KEY: "AIzaSyDirectKey" },
    "gen-lang-client-0379675393"
  );
  assert.equal(fromApiKey.configured, true);
  assert.equal(fromApiKey.apiKey, "AIzaSyDirectKey");
  assert.equal(fromApiKey.authDomain, "gen-lang-client-0379675393.firebaseapp.com");

  const empty = parseWebClientConfigFromEnv({});
  assert.equal(empty.configured, false);
});
