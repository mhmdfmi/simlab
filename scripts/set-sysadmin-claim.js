#!/usr/bin/env node
/**
 * SIMLAB FASE B Admin Script — Set or Revoke `sysadmin` Firebase Auth Custom Claim (S-01).
 *
 * Prasyarat:
 *   1. Siapkan kredensial service account Firebase via GOOGLE_APPLICATION_CREDENTIALS
 *      atau argumen `--service-account=/path/to/serviceAccountKey.json`.
 *   2. Pastikan dependencies terpasang (`npm ci --prefix firebase-functions` atau `firebase-admin` tersedia).
 *
 * Contoh pemakaian:
 *   node scripts/set-sysadmin-claim.js --email=admin@sekolah.sch.id
 *   node scripts/set-sysadmin-claim.js --uid=abc123xyz --service-account=./sa.json
 *   node scripts/set-sysadmin-claim.js --email=lama@sekolah.sch.id --revoke
 */

"use strict";

const fs = require("node:fs");
const path = require("node:path");

function loadFirebaseAdmin() {
  const candidates = [
    "firebase-admin",
    path.resolve(__dirname, "..", "firebase-functions", "node_modules", "firebase-admin"),
  ];
  for (const modPath of candidates) {
    try {
      return require(modPath);
    } catch (_) {
      // try next candidate
    }
  }
  console.error(
    "ERROR: Modul 'firebase-admin' tidak ditemukan. Jalankan 'npm ci --prefix firebase-functions' terlebih dahulu."
  );
  process.exit(1);
}

function printUsage() {
  console.log(
    [
      "Pemakaian:",
      "  node scripts/set-sysadmin-claim.js --email=<email> [--service-account=<file.json>] [--revoke] [--dry-run]",
      "  node scripts/set-sysadmin-claim.js --uid=<uid>     [--service-account=<file.json>] [--revoke] [--dry-run]",
      "",
      "Opsi:",
      "  --email=<email>           Target user berdasarkan email Firebase Auth (boleh diulang)",
      "  --uid=<uid>               Target user berdasarkan UID Firebase Auth (boleh diulang)",
      "  --service-account=<path>  Path JSON service account (default: GOOGLE_APPLICATION_CREDENTIALS)",
      "  --revoke                  Hapus claim sysadmin dari user target",
      "  --dry-run                 Tampilkan rencana perubahan tanpa menulis ke Firebase Auth",
      "  --help, -h                Tampilkan bantuan ini",
    ].join("\n")
  );
}

function parseArgs(argv) {
  const opts = {
    emails: [],
    uids: [],
    serviceAccount: process.env.GOOGLE_APPLICATION_CREDENTIALS || "",
    revoke: false,
    dryRun: false,
    help: false,
  };

  for (let i = 0; i < argv.length; i++) {
    const arg = argv[i];
    if (arg === "--help" || arg === "-h") {
      opts.help = true;
    } else if (arg === "--revoke") {
      opts.revoke = true;
    } else if (arg === "--dry-run") {
      opts.dryRun = true;
    } else if (arg.startsWith("--email=")) {
      const val = arg.slice("--email=".length).trim().toLowerCase();
      if (val) opts.emails.push(val);
    } else if (arg === "--email" && argv[i + 1]) {
      const val = argv[++i].trim().toLowerCase();
      if (val) opts.emails.push(val);
    } else if (arg.startsWith("--uid=")) {
      const val = arg.slice("--uid=".length).trim();
      if (val) opts.uids.push(val);
    } else if (arg === "--uid" && argv[i + 1]) {
      const val = argv[++i].trim();
      if (val) opts.uids.push(val);
    } else if (arg.startsWith("--service-account=")) {
      opts.serviceAccount = arg.slice("--service-account=".length).trim();
    } else if (arg === "--service-account" && argv[i + 1]) {
      opts.serviceAccount = argv[++i].trim();
    } else {
      console.error(`ERROR: Argumen tidak dikenal: ${arg}`);
      printUsage();
      process.exit(1);
    }
  }

  return opts;
}

async function applyClaimToUser(auth, userRecord, grantSysadmin, dryRun) {
  const existingClaims = userRecord.customClaims || {};
  const nextClaims = { ...existingClaims };
  if (grantSysadmin) {
    nextClaims.sysadmin = true;
  } else {
    delete nextClaims.sysadmin;
  }

  const label = `${userRecord.uid} (${userRecord.email || "no-email"})`;
  if (dryRun) {
    console.log(
      `[DRY-RUN] ${label}: claims sebelum=${JSON.stringify(existingClaims)} -> sesudah=${JSON.stringify(nextClaims)}`
    );
    return;
  }

  await auth.setCustomUserClaims(
    userRecord.uid,
    Object.keys(nextClaims).length > 0 ? nextClaims : null
  );
  console.log(
    `[OK] ${label}: sysadmin=${grantSysadmin} (claims=${JSON.stringify(nextClaims)})`
  );
}

async function main() {
  const opts = parseArgs(process.argv.slice(2));
  if (opts.help) {
    printUsage();
    process.exit(0);
  }

  if (opts.emails.length === 0 && opts.uids.length === 0) {
    console.error("ERROR: Berikan minimal satu --email=<email> atau --uid=<uid>.");
    printUsage();
    process.exit(1);
  }

  const admin = loadFirebaseAdmin();
  if (!admin.apps.length) {
    if (opts.serviceAccount) {
      const resolvedPath = path.resolve(opts.serviceAccount);
      if (!fs.existsSync(resolvedPath)) {
        console.error(`ERROR: Berkas service account tidak ditemukan: ${resolvedPath}`);
        process.exit(1);
      }
      const serviceAccount = JSON.parse(fs.readFileSync(resolvedPath, "utf8"));
      admin.initializeApp({
        credential: admin.credential.cert(serviceAccount),
      });
    } else {
      admin.initializeApp({
        credential: admin.credential.applicationDefault(),
      });
    }
  }

  const auth = admin.auth();
  const grantSysadmin = !opts.revoke;
  let hadError = false;

  for (const email of [...new Set(opts.emails)]) {
    try {
      const userRecord = await auth.getUserByEmail(email);
      await applyClaimToUser(auth, userRecord, grantSysadmin, opts.dryRun);
    } catch (err) {
      hadError = true;
      console.error(`ERROR memproses email '${email}': ${err.message}`);
    }
  }

  for (const uid of [...new Set(opts.uids)]) {
    try {
      const userRecord = await auth.getUser(uid);
      await applyClaimToUser(auth, userRecord, grantSysadmin, opts.dryRun);
    } catch (err) {
      hadError = true;
      console.error(`ERROR memproses uid '${uid}': ${err.message}`);
    }
  }

  if (hadError) {
    process.exit(1);
  }

  console.log(
    opts.dryRun
      ? "Selesai (dry-run). Tidak ada perubahan yang ditulis."
      : "Selesai. Pengguna perlu refresh token (keluar/masuk ulang atau getIdToken(true)) agar claim aktif."
  );
}

main().catch((err) => {
  console.error("FATAL:", err);
  process.exit(1);
});
