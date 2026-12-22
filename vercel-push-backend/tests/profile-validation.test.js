const test = require("node:test");
const assert = require("node:assert/strict");
const {
  AUTO_USERNAME_REGEX,
  MIN_NIP_DIGITS,
  isValidAutoUsername,
  generateAutoUsernameCandidate,
  generateUniqueUsername,
  formatStructuredAddress,
  validateAndSanitizeAddressDetail,
  validateAndSanitizeProfileInput,
} = require("../lib/profile-validation");

const VALID_ADDRESS_DETAIL = {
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
  houseNumber: "12A",
  rt: "4",
  rw: "12",
  notes: "Depan gerbang utama",
};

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

test("validateAndSanitizeProfileInput enforces 4-digit minimum NIP and required 10-field structured address", () => {
  assert.equal(MIN_NIP_DIGITS, 4);

  const ok = validateAndSanitizeProfileInput({
    name: "  Rina   Wijaya, S.Kom. ",
    phone: "62 812-3456-7890",
    nipNim: "1234",
    position: "",
    addressDetail: VALID_ADDRESS_DETAIL,
  });
  assert.equal(ok.ok, true);
  assert.deepEqual(ok.profile, {
    name: "Rina Wijaya, S.Kom.",
    phone: "+6281234567890",
    nipNim: "1234",
    position: "",
    address:
      "Jl. Raya Cileungsi - Jonggol No. 12A, RT 004/RW 012, Kel. CILEUNGSI KIDUL, Kec. CILEUNGSI, KAB. BOGOR, JAWA BARAT 16820 (Patokan: Depan gerbang utama)",
    addressDetail: {
      ...VALID_ADDRESS_DETAIL,
      rt: "004",
      rw: "012",
    },
  });

  // Optional houseNumber & notes omitted
  const okMinimal = validateAndSanitizeAddressDetail({
    ...VALID_ADDRESS_DETAIL,
    houseNumber: "  ",
    notes: "",
  });
  assert.equal(okMinimal.ok, true);
  assert.equal(
    okMinimal.formattedAddress,
    formatStructuredAddress(okMinimal.addressDetail)
  );
  assert.equal(okMinimal.formattedAddress.includes("No."), false);
  assert.equal(okMinimal.formattedAddress.includes("Patokan"), false);

  assert.equal(
    validateAndSanitizeProfileInput({
      name: "Al",
      phone: "081234567890",
      nipNim: "1234",
      addressDetail: VALID_ADDRESS_DETAIL,
    }).field,
    "name"
  );
  assert.equal(
    validateAndSanitizeProfileInput({
      name: "Budi",
      phone: "",
      nipNim: "1234",
      addressDetail: VALID_ADDRESS_DETAIL,
    }).field,
    "phone"
  );
  assert.equal(
    validateAndSanitizeProfileInput({
      name: "Budi",
      phone: "081234567890",
      nipNim: "123",
      addressDetail: VALID_ADDRESS_DETAIL,
    }).field,
    "nipNim"
  );
  assert.equal(
    validateAndSanitizeProfileInput({
      name: "<script>alert(1)</script>",
      phone: "081234567890",
      nipNim: "1234",
      addressDetail: VALID_ADDRESS_DETAIL,
    }).ok,
    false
  );
  assert.equal(
    validateAndSanitizeProfileInput({
      name: "Budi Santoso",
      phone: "081234567890",
      nipNim: "1234",
      position: "Guru {admin}",
      addressDetail: VALID_ADDRESS_DETAIL,
    }).field,
    "position"
  );
  assert.equal(
    validateAndSanitizeProfileInput({
      name: "Budi Santoso",
      phone: "081234567890",
      nipNim: "1234",
    }).field,
    "addressDetail"
  );
  assert.equal(
    validateAndSanitizeAddressDetail({ ...VALID_ADDRESS_DETAIL, postalCode: "1682" }).field,
    "addressDetail.postalCode"
  );
  assert.equal(
    validateAndSanitizeAddressDetail({ ...VALID_ADDRESS_DETAIL, rt: "1234" }).field,
    "addressDetail.rt"
  );
  assert.equal(
    validateAndSanitizeAddressDetail({ ...VALID_ADDRESS_DETAIL, rw: "AB" }).field,
    "addressDetail.rw"
  );
  assert.equal(
    validateAndSanitizeAddressDetail({ ...VALID_ADDRESS_DETAIL, street: "Jl. Raya; rm -rf" }).field,
    "addressDetail.street"
  );
});
