const test = require("node:test");
const assert = require("node:assert/strict");
const {
  CACHE_TTL_MS,
  checkDateHolidayStatus,
  getAllowedYearRange,
  getCurrentYearWib,
  getHolidaysForYear,
  getMonthlyHolidays,
  normalizeGlianaResponse,
  validateAllowedYear,
} = require("../lib/holiday-service");

function createFakeDb(initialDocs = {}) {
  const store = new Map(Object.entries(initialDocs));
  let reads = 0;
  let writes = 0;
  return {
    get stats() {
      return { reads, writes, store };
    },
    collection(name) {
      assert.equal(name, "holidays_cache");
      return {
        doc(id) {
          return {
            async get() {
              reads += 1;
              const data = store.get(id);
              return {
                exists: data !== undefined,
                data: () => data,
              };
            },
            async set(value) {
              writes += 1;
              store.set(id, value);
            },
          };
        },
      };
    },
  };
}

test("year validation locks past years and limits to current & next year", () => {
  const nowMs = Date.parse("2026-12-20T05:00:00.000Z");
  const cur = getCurrentYearWib(nowMs);
  assert.equal(cur, 2026);
  assert.deepEqual(getAllowedYearRange(nowMs).years, [2026, 2027]);

  assert.equal(validateAllowedYear(2025, nowMs).ok, false);
  assert.equal(validateAllowedYear(2025, nowMs).status, 403);
  assert.equal(validateAllowedYear(2028, nowMs).ok, false);
  assert.equal(validateAllowedYear(2028, nowMs).status, 400);
  assert.equal(validateAllowedYear(2026, nowMs).ok, true);
  assert.equal(validateAllowedYear(2027, nowMs).ok, true);
});

test("cache-first returns fresh Firestore doc with 1 read and 0 external fetches", async () => {
  const nowMs = Date.parse("2026-12-20T05:00:00.000Z");
  const db = createFakeDb({
    "2026": {
      year: 2026,
      provider: "apiindonesia",
      updatedAt: new Date(nowMs - 2 * 24 * 60 * 60 * 1000).toISOString(),
      holidays: [
        { date: "2026-01-01", name: "Tahun Baru 2026 Masehi", isJointLeave: false },
        { date: "2026-12-24", name: "Cuti Bersama Natal", isJointLeave: true },
      ],
    },
  });

  let fetchCalls = 0;
  const result = await getHolidaysForYear({
    db,
    year: 2026,
    nowMs,
    env: { API_KEY_KALENDER_INDONESIA: "secret-test" },
    fetchImpl: async () => {
      fetchCalls += 1;
      throw new Error("Should not be called on fresh cache");
    },
  });

  assert.equal(result.cacheStatus, "fresh");
  assert.equal(result.provider, "apiindonesia");
  assert.equal(result.holidays.length, 2);
  assert.equal(fetchCalls, 0);
  assert.equal(db.stats.reads, 1);
  assert.equal(db.stats.writes, 0);
});

test("expired cache calls primary API Indonesia with x-api-key and normalizes 1 doc write", async () => {
  const nowMs = Date.parse("2026-12-20T05:00:00.000Z");
  const db = createFakeDb({
    "2026": {
      year: 2026,
      provider: "apiindonesia",
      updatedAt: new Date(nowMs - (CACHE_TTL_MS + 1000)).toISOString(),
      holidays: [{ date: "2026-01-01", name: "Lama", isJointLeave: false }],
    },
  });

  let seenUrl = "";
  let seenKey = "";
  const result = await getHolidaysForYear({
    db,
    year: 2026,
    nowMs,
    env: { API_KEY_KALENDER_INDONESIA: "key-123" },
    fetchImpl: async (url, opts) => {
      seenUrl = url;
      seenKey = opts.headers["x-api-key"];
      return {
        ok: true,
        status: 200,
        async json() {
          return {
            data: [
              {
                id: "hol_2026_001",
                date: "2026-01-01",
                name: "Tahun Baru 2026 Masehi",
                type: "nasional",
                is_joint_leave: 0,
                source: "SKB 3 Menteri",
              },
              {
                id: "hol_2026_019",
                date: "2026-12-24",
                name: "Cuti Bersama Natal",
                type: "cuti_bersama",
                is_joint_leave: 1,
                source: "SKB 3 Menteri",
              },
            ],
          };
        },
      };
    },
  });

  assert.equal(seenUrl, "https://use.apiindonesia.id/api/v1/libur?tahun=2026");
  assert.equal(seenKey, "key-123");
  assert.equal(result.cacheStatus, "updated");
  assert.equal(result.provider, "apiindonesia");
  assert.equal(result.holidays[1].isJointLeave, true);
  assert.equal(db.stats.reads, 1);
  assert.equal(db.stats.writes, 1);
});

test("automatic fallback to GlianaAI succeeds when primary fails", async () => {
  const nowMs = Date.parse("2026-12-20T05:00:00.000Z");
  const db = createFakeDb();

  const result = await getHolidaysForYear({
    db,
    year: 2027,
    nowMs,
    env: { API_KEY_KALENDER_INDONESIA: "rate-limited-key" },
    fetchImpl: async (url) => {
      if (url.includes("apiindonesia.id")) {
        return { ok: false, status: 429, async json() { return {}; } };
      }
      return {
        ok: true,
        status: 200,
        async json() {
          return {
            data: {
              holidays: [
                { tanggal: "2027-01-01", nama: "Tahun Baru 2027 Masehi", is_joint_leave: false },
                { date: "2027-12-24", keterangan: "Cuti Bersama Hari Raya Natal" },
              ],
            },
          };
        },
      };
    },
  });

  assert.equal(result.provider, "glianalabs");
  assert.equal(result.cacheStatus, "updated");
  assert.equal(result.holidays.length, 2);
  assert.equal(result.holidays[1].isJointLeave, true);
  assert.ok(result.warning.includes("fallback GlianaAI"));
});

test("stale-if-error returns expired Firestore cache when both APIs fail", async () => {
  const nowMs = Date.parse("2026-12-20T05:00:00.000Z");
  const staleAt = new Date(nowMs - 20 * 24 * 60 * 60 * 1000).toISOString();
  const db = createFakeDb({
    "2026": {
      year: 2026,
      provider: "apiindonesia",
      updatedAt: staleAt,
      holidays: [{ date: "2026-12-25", name: "Hari Raya Natal", isJointLeave: false }],
    },
  });

  const result = await getHolidaysForYear({
    db,
    year: 2026,
    nowMs,
    env: { API_KEY_KALENDER_INDONESIA: "key-abc" },
    fetchImpl: async () => {
      throw new Error("Network down");
    },
  });

  assert.equal(result.cacheStatus, "stale_fallback");
  assert.equal(result.updatedAt, staleAt);
  assert.equal(result.holidays[0].date, "2026-12-25");
  assert.equal(db.stats.writes, 0);
});

test("monthly filter and date status helper reuse 1 Firestore read", async () => {
  const nowMs = Date.parse("2026-12-20T05:00:00.000Z");
  const db = createFakeDb({
    "2026": {
      year: 2026,
      provider: "apiindonesia",
      updatedAt: new Date(nowMs - 3600 * 1000).toISOString(),
      holidays: [
        { date: "2026-12-24", name: "Cuti Bersama Natal", isJointLeave: true },
        { date: "2026-12-25", name: "Hari Raya Natal", isJointLeave: false },
        { date: "2026-08-17", name: "HUT RI", isJointLeave: false },
      ],
    },
  });

  const dec = await getMonthlyHolidays({ db, year: 2026, month: 12, nowMs });
  assert.equal(dec.holidays.length, 2);

  const christmas = await checkDateHolidayStatus({ db, dateIso: "2026-12-25", nowMs });
  assert.equal(christmas.isHoliday, true);
  assert.equal(christmas.isNationalHoliday, true);
  assert.equal(christmas.isWorkingDay, false);

  const jointLeave = await checkDateHolidayStatus({ db, dateIso: "2026-12-24", nowMs });
  assert.equal(jointLeave.isJointLeave, true);
  assert.equal(jointLeave.isWorkingDay, false);
});

test("defensive GlianaAI parser handles object map format", () => {
  const parsed = normalizeGlianaResponse(
    {
      "2026-01-01": "Tahun Baru Masehi",
      "2026-03-23": { name: "Cuti Bersama Idul Fitri", type: "cuti_bersama" },
      "2025-01-01": "Should be filtered out",
    },
    2026
  );
  assert.equal(parsed.length, 2);
  assert.equal(parsed[0].date, "2026-01-01");
  assert.equal(parsed[1].isJointLeave, true);
});
