#!/usr/bin/env node
/**
 * Firestore → JSON Export Script
 *
 * Exports all documents from specified collections to JSON files.
 * Handles Firestore Timestamps, GeoPoints, References gracefully.
 *
 * Usage:
 *   export GOOGLE_APPLICATION_CREDENTIALS="/path/to/service-account.json"
 *   node firestore_export.js [--output-dir ./output] [--collections users,events,sno,applications]
 *
 * Source: data_model/pii_security_matrix.md (Firestore → PostgreSQL Migration Map)
 */

const admin = require("firebase-admin");
const fs = require("fs");
const path = require("path");

// --- Configuration ---
const COLLECTIONS = ["users", "events", "applications", "sno"];
const DEFAULT_OUTPUT_DIR = path.join(__dirname, "output");
const BATCH_SIZE = 500; // Firestore batch read limit

// --- Parse CLI args ---
const args = process.argv.slice(2);
let outputDir = DEFAULT_OUTPUT_DIR;
let collections = COLLECTIONS;

for (let i = 0; i < args.length; i++) {
  if (args[i] === "--output-dir" && args[i + 1]) {
    outputDir = args[++i];
  } else if (args[i] === "--collections" && args[i + 1]) {
    collections = args[++i].split(",").map((c) => c.trim());
  }
}

// --- Initialize Firebase Admin ---
admin.initializeApp({
  credential: admin.credential.applicationDefault(),
});
const db = admin.firestore();

/**
 * Recursively serialize Firestore-specific types to JSON-safe values.
 */
function serializeValue(value) {
  if (value === null || value === undefined) return null;

  // Firestore Timestamp → ISO string
  if (value instanceof admin.firestore.Timestamp) {
    return value.toDate().toISOString();
  }

  // Firestore GeoPoint → {lat, lng}
  if (value instanceof admin.firestore.GeoPoint) {
    return { lat: value.latitude, lng: value.longitude };
  }

  // Firestore DocumentReference → path string
  if (value instanceof admin.firestore.DocumentReference) {
    return value.path;
  }

  // Array
  if (Array.isArray(value)) {
    return value.map(serializeValue);
  }

  // Nested object
  if (typeof value === "object") {
    const result = {};
    for (const [k, v] of Object.entries(value)) {
      result[k] = serializeValue(v);
    }
    return result;
  }

  return value;
}

/**
 * Export a single collection with pagination.
 * Returns array of { _firestore_id, ...fields }.
 */
async function exportCollection(collectionName) {
  const docs = [];
  let lastDoc = null;
  let batchCount = 0;

  console.log(`  Exporting '${collectionName}'...`);

  while (true) {
    let query = db.collection(collectionName).limit(BATCH_SIZE);
    if (lastDoc) {
      query = query.startAfter(lastDoc);
    }

    const snapshot = await query.get();
    if (snapshot.empty) break;

    for (const doc of snapshot.docs) {
      const data = serializeValue(doc.data());
      docs.push({
        _firestore_id: doc.id,
        ...data,
      });
    }

    lastDoc = snapshot.docs[snapshot.docs.length - 1];
    batchCount++;
    process.stdout.write(`    Batch ${batchCount}: ${docs.length} docs\r`);
  }

  console.log(`    Total: ${docs.length} documents`);
  return docs;
}

/**
 * Write documents to JSON file with consistent formatting.
 */
function writeJsonFile(filePath, data) {
  fs.writeFileSync(filePath, JSON.stringify(data, null, 2), "utf-8");
  const sizeKB = (fs.statSync(filePath).size / 1024).toFixed(1);
  console.log(`    Written: ${filePath} (${sizeKB} KB)`);
}

// --- Main ---
async function main() {
  console.log("=== Firestore Export ===");
  console.log(`Output directory: ${outputDir}`);
  console.log(`Collections: ${collections.join(", ")}`);
  console.log();

  // Create output directory
  fs.mkdirSync(outputDir, { recursive: true });

  const summary = {};

  for (const collection of collections) {
    try {
      const docs = await exportCollection(collection);
      const outPath = path.join(outputDir, `${collection}.json`);
      writeJsonFile(outPath, docs);
      summary[collection] = docs.length;
    } catch (error) {
      console.error(`  ERROR exporting '${collection}': ${error.message}`);
      summary[collection] = `ERROR: ${error.message}`;
    }
  }

  // Write summary manifest
  const manifest = {
    exported_at: new Date().toISOString(),
    collections: summary,
    total_documents: Object.values(summary)
      .filter((v) => typeof v === "number")
      .reduce((a, b) => a + b, 0),
  };
  writeJsonFile(path.join(outputDir, "_manifest.json"), manifest);

  console.log("\n=== Export Summary ===");
  console.table(summary);
  console.log(`Manifest: ${path.join(outputDir, "_manifest.json")}`);
}

main()
  .then(() => process.exit(0))
  .catch((err) => {
    console.error("Fatal error:", err);
    process.exit(1);
  });
