const test = require("node:test");
const assert = require("node:assert/strict");
const {
  AUTO_USERNAME_REGEX,
  isValidAutoUsername,
  generateAutoUsernameCandidate,
  generateUniqueUsername,
  validateAndSanitizeProfileInput,
} = require("../lib/profile-validation");

test("generateAutoUsernameCandidate emits valid SLB-XXXXXX safe code", () => {
  const code = generateAutoUsernameCandidate();
  assert.match(code, AUTO_USERNAME_REGEX);
  assert.equal(isValidAutoUsername(code), true);
  assert.equal(isValidAutoUsername("SLB-0O1I23"), false);
  assert.equal(isValidAutoUsername("manual_user"), false);
});

test("generateUniqueUsername retries when Firestore reports collision", async () => {
  const sequence = [
    Buffer.from([0, 0, 0, 0, 0, 0]), // SLB-222222 (taken)
    Buffer.from([1, 1, 1, 1, 1, 1]), // SLB-333333 (free)
  ];
  let idx = 0;
  const fakeDb = {
    collection(name) {
      assert.equal(name, "users");
      return {
        where(field, op, value) {
          assert.equal(field, "username");
          assert.equal(op, "==");
          return {
            limit() {
              return {
                async get() {
                  return { empty: value !== "SLB-222222" };
                },
              };
            },
          };
        },
      };
    },
  };

  const username = await generateUniqueUsername(fakeDb, {
    randomBytesFn: () => sequence[idx++],
  });
  assert.equal(username, "SLB-333333");
  assert.equal(idx, 2);
});

test("validateAndSanitizeProfileInput validates required fields and allows optional blanks", () => {
  const ok = validateAndSanitizeProfileInput({
    name: "  Rina   Wijaya, S.Kom. ",
    phone: "62 812-3456-7890",
    nipNim: "19920101 202201 2 003",
    position: "",
    address: "   ",
  });
  assert.equal(ok.ok, true);
  assert.deepEqual(ok.profile, {
    name: "Rina Wijaya, S.Kom.",
    phone: "+6281234567890",
    nipNim: "19920101 202201 2 003",
    position: "",
    address: "",
  });

  assert.equal(
    validateAndSanitizeProfileInput({ name: "Al", phone: "081234567890", nipNim: "12345" }).field,
    "name"
  );
  assert.equal(
    validateAndSanitizeProfileInput({ name: "Budi", phone: "", nipNim: "12345" }).field,
    "phone"
  );
  assert.equal(
    validateAndSanitizeProfileInput({ name: "Budi", phone: "081234567890", nipNim: "12" }).field,
    "nipNim"
  );
  assert.equal(
    validateAndSanitizeProfileInput({
      name: "<script>alert(1)</script>",
      phone: "081234567890",
      nipNim: "12345",
    }).ok,
    false
  );
  assert.equal(
    validateAndSanitizeProfileInput({
      name: "Budi Santoso",
      phone: "081234567890",
      nipNim: "12345",
      position: "Guru {admin}",
    }).field,
    "position"
  );
  assert.equal(
    validateAndSanitizeProfileInput({
      name: "Budi Santoso",
      phone: "081234567890",
      nipNim: "12345",
      address: "Jl. Raya; rm -rf",
    }).field,
    "address"
  );
});
