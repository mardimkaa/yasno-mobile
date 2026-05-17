#!/usr/bin/env node
/**
 * Firestore Cleanup Script (Post-Cutover)
 *
 * Removes deprecated fields and test collections from Firestore
 * after successful migration to PostgreSQL.
 *
 * WARNING: Destructive operation! Run with --dry-run first.
 *
 * Usage:
 *   node firestore_cleanup.js --dry-run          # Preview changes
 *   node firestore_cleanup.js --execute           # Actually delete
 *   node firestore_cleanup.js --execute --phase 1 # Only phase 1
 *
 * Source: data_model/json_schemas.json (x-deprecated-diploma-fields),
 *         data_model/pii_security_matrix.md (Firestore → PostgreSQL Migration Map)
 */

const admin = require("firebase-admin");

admin.initializeApp({
  credential: admin.credential.applicationDefault(),
});
const db = admin.firestore();

// ─── Configuration ──────────────────────────────────────────

/**
 * Phase 1: Remove deprecated FIELDS from existing documents.
 * These are denormalized/obsolete fields identified in json_schemas.json.
 */
const DEPRECATED_FIELDS = {
  events: ["organizerName", "startDateTime_as_string"],
  applications: ["userName"],
  sno: ["numberOfMembers", "numberOfEvents", "descriptionEvent"],
  users: ["password_hash"],
};

/**
 * Phase 2: Delete entire TEST collections (prefixed with _test_ or known dev collections).
 */
const TEST_COLLECTION_PREFIXES = ["_test_", "debug_", "dev_"];
const COLLECTIONS_TO_DELETE = ["admin_tokens"]; // Known obsolete collections

// ─── Helpers ─────────────────────────────────────────────────

const BATCH_SIZE = 500;

async function deleteFieldsFromCollection(
  collectionName,
  fieldsToRemove,
  dryRun
) {
  let processed = 0;
  let modified = 0;
  let lastDoc = null;

  while (true) {
    let query = db.collection(collectionName).limit(BATCH_SIZE);
    if (lastDoc) query = query.startAfter(lastDoc);

    const snapshot = await query.get();
    if (snapshot.empty) break;

    const batch = db.batch();
    let batchOps = 0;

    for (const doc of snapshot.docs) {
      const data = doc.data();
      const updates = {};
      let hasDeprecated = false;

      for (const field of fieldsToRemove) {
        if (field in data) {
          updates[field] = admin.firestore.FieldValue.delete();
          hasDeprecated = true;
        }
      }

      if (hasDeprecated) {
        if (dryRun) {
          const foundFields = fieldsToRemove.filter((f) => f in data);
          console.log(
            `    [DRY] ${collectionName}/${doc.id}: would remove [${foundFields.join(", ")}]`
          );
        } else {
          batch.update(doc.ref, updates);
          batchOps++;
        }
        modified++;
      }
      processed++;
    }

    if (!dryRun && batchOps > 0) {
      await batch.commit();
    }

    lastDoc = snapshot.docs[snapshot.docs.length - 1];
  }

  return { processed, modified };
}

async function deleteCollection(collectionName, dryRun) {
  let deleted = 0;
  let lastDoc = null;

  while (true) {
    let query = db.collection(collectionName).limit(BATCH_SIZE);
    if (lastDoc) query = query.startAfter(lastDoc);

    const snapshot = await query.get();
    if (snapshot.empty) break;

    if (dryRun) {
      console.log(
        `    [DRY] Would delete ${snapshot.size} docs from '${collectionName}'`
      );
      deleted += snapshot.size;
      lastDoc = snapshot.docs[snapshot.docs.length - 1];
      continue;
    }

    const batch = db.batch();
    for (const doc of snapshot.docs) {
      batch.delete(doc.ref);
    }
    await batch.commit();
    deleted += snapshot.size;
    lastDoc = snapshot.docs[snapshot.docs.length - 1];
  }

  return deleted;
}

// ─── Main ────────────────────────────────────────────────────

async function main() {
  const args = process.argv.slice(2);
  const dryRun = args.includes("--dry-run");
  const execute = args.includes("--execute");
  const phaseArg = args.find((a) => a.startsWith("--phase"));
  const phase = phaseArg ? parseInt(args[args.indexOf(phaseArg) + 1]) : null;

  if (!dryRun && !execute) {
    console.error("ERROR: Must specify --dry-run or --execute");
    process.exit(1);
  }

  if (execute && !dryRun) {
    console.log("⚠ WARNING: DESTRUCTIVE MODE — changes will be permanent!");
    console.log("  Waiting 5 seconds... (Ctrl+C to abort)");
    await new Promise((r) => setTimeout(r, 5000));
  }

  console.log(`\n=== Firestore Cleanup (${dryRun ? "DRY RUN" : "EXECUTE"}) ===\n`);

  // Phase 1: Remove deprecated fields
  if (!phase || phase === 1) {
    console.log("--- Phase 1: Remove deprecated fields ---");
    for (const [collection, fields] of Object.entries(DEPRECATED_FIELDS)) {
      console.log(`\n  Collection: ${collection}`);
      console.log(`  Fields to remove: ${fields.join(", ")}`);
      const result = await deleteFieldsFromCollection(
        collection,
        fields,
        dryRun
      );
      console.log(
        `  Result: ${result.modified}/${result.processed} docs had deprecated fields`
      );
    }
  }

  // Phase 2: Delete test/obsolete collections
  if (!phase || phase === 2) {
    console.log("\n--- Phase 2: Delete test/obsolete collections ---");

    // List all collections to find test ones
    const allCollections = await db.listCollections();
    for (const collRef of allCollections) {
      const name = collRef.id;
      const isTest = TEST_COLLECTION_PREFIXES.some((prefix) =>
        name.startsWith(prefix)
      );
      const isObsolete = COLLECTIONS_TO_DELETE.includes(name);

      if (isTest || isObsolete) {
        console.log(`\n  Deleting collection: '${name}' (${isTest ? "test" : "obsolete"})`);
        const deleted = await deleteCollection(name, dryRun);
        console.log(`  Deleted: ${deleted} documents`);
      }
    }
  }

  console.log("\n=== Cleanup complete ===");
}

main()
  .then(() => process.exit(0))
  .catch((err) => {
    console.error("Fatal:", err);
    process.exit(1);
  });
