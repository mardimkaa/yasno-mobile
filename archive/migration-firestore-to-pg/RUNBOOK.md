# Firestore → PostgreSQL Migration Runbook

> **Source**: ARCHITECTURE.md §4, data_model/ddl.sql, data_model/pii_security_matrix.md,
> data_model/json_schemas.json, data_model/erd.mmd, technical_specification.json §deprecated_patterns
>
> **См. также**: [Backend API](../backend/API.md) | [Data Model](../data_model/DATA_MODEL.md) | [Архитектура](../architecture/ARCHITECTURE.md)

## Assumptions

| # | Assumption | Rationale |
|---|-----------|-----------|
| M1 | Firebase Auth remains for auth (Phase 2 uses custom JWT later) | `firebase_uid` column preserved as foreign key bridge |
| M2 | Firestore has < 100K documents per collection | University-scale app; export fits in memory |
| M3 | Zero-downtime not required; maintenance window acceptable (2-4h) | Single dev team, limited user base |
| M4 | PostgreSQL 15+ with pgcrypto extension available | DDL uses TIMESTAMPTZ, GIN indexes, tsvector |
| M5 | Android client will use repository pattern (feature → domain → data) | ARCHITECTURE.md §4: only `core:data` changes. Currently `:app` is the only Gradle module; skeleton modules under `architecture/skeleton/` need to be extracted first. |
| M6 | Rollback = switch `FeatureFlag.USE_REST_API` back to false | Hybrid architecture allows instant rollback |

## Summary

Six-phase migration: Export → ETL → Hybrid operation → Delta sync → Cutover → Cleanup.
Total estimated time: **3-4 weeks** (including 1 week of hybrid burn-in).

```
Week 1: Phases 1-2 (Export + ETL + PostgreSQL seeding)
Week 2: Phase 3 (Hybrid architecture, dual-write)
Week 3: Phase 4 (Burn-in, delta sync, monitoring)
Week 4: Phase 5-6 (Cutover + cleanup)
```

---

## Phase 1: Firestore Export (Day 1-2)

### 1.1 Pre-export Snapshot

```bash
# Authenticate with GCP project
gcloud auth login
gcloud config set project yasno-firebase-project

# List collections to confirm scope
gcloud firestore indexes list

# Create GCS bucket for export
gsutil mb -l europe-west1 gs://yasno-firestore-export-$(date +%Y%m%d)
```

### 1.2 Full Export to GCS

```bash
# Export ALL collections to GCS (native Firestore backup)
gcloud firestore export gs://yasno-firestore-export-$(date +%Y%m%d)/full \
  --collection-ids=users,events,applications,sno

# Verify export
gsutil ls -l gs://yasno-firestore-export-$(date +%Y%m%d)/full/
```

**Time estimate**: 5-15 min for < 100K docs.

### 1.3 Export to JSON (for ETL processing)

Use the Node.js export script: `migration/scripts/firestore_export.js`

```bash
cd migration/scripts
npm install firebase-admin
export GOOGLE_APPLICATION_CREDENTIALS="/path/to/service-account.json"
node firestore_export.js
```

This produces:
```
output/
├── users.json          # Array of user documents
├── events.json         # Array of event documents
├── applications.json   # Array of application documents
└── sno.json            # Array of SNO documents
```

### 1.4 Rollback (Phase 1)

No changes made to production — nothing to roll back.
Delete GCS bucket if needed: `gsutil rm -r gs://yasno-firestore-export-*`

---

## Phase 2: ETL — Document → Relational (Day 2-4)

### 2.1 Firestore → PostgreSQL Mapping

| Firestore Collection | Doc Field | PostgreSQL Table.Column | Transform |
|---------------------|-----------|------------------------|-----------|
| `users/{uid}` | `uid` | `users.firebase_uid` | Copy as-is |
| `users/{uid}` | `email` | `users.email` | AES-256-GCM encrypt |
| `users/{uid}` | `firstName` | `users.first_name` | camelCase → snake_case |
| `users/{uid}` | `lastName` | `users.last_name` | camelCase → snake_case |
| `users/{uid}` | `middleName` | `users.middle_name` | Nullable |
| `users/{uid}` | `gender` | `users.gender` | Validate enum |
| `users/{uid}` | `dateOfBirth` | `users.date_of_birth` | Firestore Timestamp → DATE, encrypt |
| `users/{uid}` | `sno` (string) | `sno_memberships` | Lookup SNO id, create membership row |
| `users/{uid}` | `role` (string) | `users.role_id` | Map: "student"→1, "member"→2, "leader"→3 |
| `users/{uid}` | `university` (string) | `users.university_id` | Lookup/create university, store FK |
| `users/{uid}` | `socialLinks[]` | `user_social_links` | Explode array → separate rows |
| `events/{id}` | `organizerName` | *(dropped)* | Denormalized; use JOIN |
| `events/{id}` | `tags[]` | `event_tags` | Lookup/create tags, insert junction rows |
| `events/{id}` | `startDateTime` | `events.start_date_time` | String/Timestamp → TIMESTAMPTZ |
| `events/{id}` | `type` | `events.event_type` | Validate enum |
| `events/{id}` | `status` | `events.status` | Validate enum; default "planned" |
| `events/{id}` | `approvalStatus` | `events.approval_status` | May not exist → default "pending" |
| `sno/{id}` | `numberOfMembers` | *(dropped)* | Computed via COUNT(*) |
| `sno/{id}` | `numberOfEvents` | *(dropped)* | Computed via COUNT(*) |
| `sno/{id}` | `headId` | `sno.head_id` | Lookup user by firebase_uid → uuid |
| `applications/{id}` | `userName` | *(dropped)* | Denormalized; use JOIN |
| `applications/{id}` | `timestamp` | `event_applications.created_at` | Rename |

### 2.2 Run DDL on Target PostgreSQL

```bash
# Connect to target database
psql -h $PG_HOST -U yasno_admin -d yasno

# Run DDL
\i /path/to/data_model/ddl.sql

# Verify tables
\dt+

# Install pgcrypto for encryption
CREATE EXTENSION IF NOT EXISTS pgcrypto;
```

### 2.3 Run ETL Script

```bash
cd migration/scripts
pip install -r requirements.txt  # psycopg2, cryptography, orjson

# Dry run (validates data, prints SQL, does NOT insert)
python etl_firestore_to_pg.py \
  --input-dir ./output \
  --pg-host $PG_HOST \
  --pg-db yasno \
  --pg-user yasno_admin \
  --encryption-key $ENCRYPTION_KEY \
  --dry-run

# Actual run
python etl_firestore_to_pg.py \
  --input-dir ./output \
  --pg-host $PG_HOST \
  --pg-db yasno \
  --pg-user yasno_admin \
  --encryption-key $ENCRYPTION_KEY
```

### 2.4 Key SQL Transforms

**Seed lookup tables first:**

```sql
-- roles (idempotent)
INSERT INTO roles (id, code, display_name) VALUES
  (1, 'student', 'Студент'),
  (2, 'member', 'Активный член СНО'),
  (3, 'leader', 'Руководитель СНО')
ON CONFLICT (id) DO NOTHING;

-- event_categories (idempotent)
INSERT INTO event_categories (id, code, display_name) VALUES
  (1, 'seminar', 'Научный семинар'),
  (2, 'conference', 'Конференция'),
  (3, 'workshop', 'Мастер-класс'),
  (4, 'hackathon', 'Хакатон'),
  (5, 'lecture', 'Лекция'),
  (6, 'other', 'Другое')
ON CONFLICT (id) DO NOTHING;
```

**User migration (single document → users + user_social_links + sno_memberships):**

```sql
-- 1. Insert user
INSERT INTO users (
  id, firebase_uid, email, first_name, last_name, middle_name,
  gender, date_of_birth, role_id, university_id,
  scientific_supervisor, profile_description, profile_image_url,
  is_active, created_at, updated_at
) VALUES (
  gen_random_uuid(),                          -- new PG uuid
  :firebase_uid,                              -- preserved for auth bridge
  pgp_sym_encrypt(:email, :enc_key),          -- PII encrypted
  :first_name,
  :last_name,
  :middle_name,
  :gender,
  pgp_sym_encrypt(:dob::text, :enc_key),      -- PII encrypted
  (SELECT id FROM roles WHERE code = :role),
  (SELECT id FROM universities WHERE short_name = :university),
  :scientific_supervisor,
  :profile_description,
  :profile_image_url,
  true,
  COALESCE(:created_at, NOW()),
  NOW()
)
RETURNING id;

-- 2. Explode social_links array → rows
INSERT INTO user_social_links (id, user_id, platform, url, created_at)
SELECT gen_random_uuid(), :user_id, link->>'platform', link->>'url', NOW()
FROM jsonb_array_elements(:social_links::jsonb) AS link;

-- 3. If user had SNO membership string → create membership
INSERT INTO sno_memberships (id, sno_id, user_id, position, status, joined_at, created_at, updated_at)
VALUES (
  gen_random_uuid(),
  (SELECT id FROM sno WHERE full_name = :sno_name),
  :user_id,
  'member',     -- default; leader role inferred from sno.head_id match
  'approved',   -- existing members are pre-approved
  :created_at,
  :created_at,
  NOW()
);
```

**Event migration (document → events + event_tags):**

```sql
-- 1. Insert event
INSERT INTO events (
  id, title, description, start_date_time, end_date_time,
  location, is_online, online_link, organizer_id, sno_id,
  event_type, status, approval_status, is_archived,
  banner_image_url, created_at, updated_at
) VALUES (
  gen_random_uuid(),
  :title,
  :description,
  :start_date_time::timestamptz,
  :end_date_time::timestamptz,
  :location,
  COALESCE(:is_online, false),
  :online_link,
  (SELECT id FROM users WHERE firebase_uid = :organizer_uid),
  (SELECT id FROM sno WHERE full_name = :sno_name),
  COALESCE(:event_type, 'open'),
  COALESCE(:status, 'planned'),
  COALESCE(:approval_status, 'approved'),  -- existing events assumed approved
  COALESCE(:is_archived, false),
  :banner_image_url,
  COALESCE(:created_at, NOW()),
  NOW()
)
RETURNING id;

-- 2. Tags: upsert into tags table, then junction
WITH tag_row AS (
  INSERT INTO tags (name) VALUES (:tag_name)
  ON CONFLICT (name) DO UPDATE SET name = EXCLUDED.name
  RETURNING id
)
INSERT INTO event_tags (event_id, tag_id)
SELECT :event_id, id FROM tag_row;
```

### 2.5 Rollback (Phase 2)

```bash
# Drop all tables and re-run DDL
psql -h $PG_HOST -U yasno_admin -d yasno -c "
  DROP SCHEMA public CASCADE;
  CREATE SCHEMA public;
  GRANT ALL ON SCHEMA public TO yasno_admin;
"
# Re-import from Firestore backup if needed
gcloud firestore import gs://yasno-firestore-export-YYYYMMDD/full
```

---

## Phase 3: Hybrid Architecture — Dual-Write (Week 2)

### 3.1 Architecture Diagram

```
┌──────────────────────────────────────────────────────┐
│                  Android Client                       │
│                                                      │
│  FeatureFlag.USE_REST_API = false (Phase 3)          │
│                                                      │
│  ┌──────────────────────────────────────────────┐    │
│  │           Repository Interface               │    │
│  │  (core:domain:repository)                    │    │
│  └──────────┬───────────────┬───────────────────┘    │
│             │               │                        │
│     ┌───────▼───────┐  ┌───▼───────────────┐        │
│     │ FirebaseRepo  │  │  RetrofitRepo      │        │
│     │ (core:firebase)│  │  (core:network)    │        │
│     └───────┬───────┘  └───┬───────────────┘        │
│             │               │                        │
└─────────────┼───────────────┼────────────────────────┘
              │               │
    ┌─────────▼───┐    ┌─────▼─────────────┐
    │  Firestore  │    │  REST API          │
    │  (read+write│    │  (PostgreSQL)      │
    │   primary)  │    │  shadow-write only │
    └─────────────┘    └───────────────────┘
```

### 3.2 Feature Flag Implementation (Kotlin)

```kotlin
// core/common/src/.../FeatureFlags.kt
object FeatureFlags {
    /** Source of truth: Firebase Remote Config or local BuildConfig */
    val USE_REST_API: Boolean
        get() = FirebaseRemoteConfig.getInstance()
            .getBoolean("use_rest_api")
}

// core/data/src/.../HybridRepository.kt
class HybridEventRepository @Inject constructor(
    private val firebaseRepo: FirebaseEventRepository,
    private val restRepo: RestEventRepository,
    private val flags: FeatureFlags,
) : EventRepository {

    override fun getEvents(filter: EventFilter): Flow<List<Event>> =
        if (flags.USE_REST_API) {
            restRepo.getEvents(filter)
        } else {
            firebaseRepo.getEvents(filter)
        }

    override suspend fun createEvent(event: Event): Result<Event> {
        // Primary write to current source of truth
        val primary = if (flags.USE_REST_API) {
            restRepo.createEvent(event)
        } else {
            firebaseRepo.createEvent(event)
        }

        // Shadow write to secondary (best effort, log errors)
        primary.onSuccess { created ->
            try {
                if (flags.USE_REST_API) {
                    firebaseRepo.createEvent(created)
                } else {
                    restRepo.createEvent(created)
                }
            } catch (e: Exception) {
                Timber.w(e, "Shadow write failed for event ${created.id}")
            }
        }

        return primary
    }
}
```

### 3.3 Hilt Module for Hybrid Binding

```kotlin
@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {

    // Each repo implementation has its own @Named binding
    @Binds @Named("firebase")
    abstract fun bindFirebaseEventRepo(impl: FirebaseEventRepository): EventRepository

    @Binds @Named("rest")
    abstract fun bindRestEventRepo(impl: RestEventRepository): EventRepository

    companion object {
        @Provides
        fun provideEventRepository(
            @Named("firebase") firebase: EventRepository,
            @Named("rest") rest: EventRepository,
            flags: FeatureFlags,
        ): EventRepository = HybridEventRepository(firebase, rest, flags)
    }
}
```

### 3.4 Rollback (Phase 3)

```
Set FeatureFlags.USE_REST_API = false via Firebase Remote Config.
All traffic returns to Firestore immediately. No code deploy needed.
```

---

## Phase 4: Offline Sync — Delta Sync + Conflict Resolution (Week 2-3)

### 4.1 Strategy: Replace Firestore Offline Cache with Room + Delta Sync

Firestore's built-in offline cache is replaced with:

```
┌─────────────┐     ┌──────────────┐     ┌──────────┐
│ REST API    │────▶│ Room (local) │◀────│ UI Layer │
│ (Postgres)  │     │ + SQLCipher  │     │ (Compose)│
└──────┬──────┘     └──────┬───────┘     └──────────┘
       │                   │
       │  delta_token       │  pending_ops queue
       │  (last_synced_at)  │  (WorkManager)
       ▼                   ▼
  Server tracks         Client queues
  updated_at >          offline mutations
  client's token        for replay
```

### 4.2 Delta Sync Protocol

**Server-side**: Every entity has `updated_at` column (auto-updated via trigger in DDL).

```
GET /api/v1/events/sync?since=2025-03-15T10:30:00Z&limit=100

Response:
{
  "data": [...changed events...],
  "deleted_ids": ["uuid1", "uuid2"],
  "sync_token": "2025-03-16T14:00:00Z",
  "has_more": false
}
```

**Client-side (Room DAO):**

```kotlin
@Dao
interface EventSyncDao {
    @Query("SELECT MAX(server_updated_at) FROM events_cache")
    suspend fun getLastSyncToken(): Instant?

    @Upsert
    suspend fun upsertEvents(events: List<EventEntity>)

    @Query("DELETE FROM events_cache WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<String>)
}
```

**WorkManager sync worker:**

```kotlin
class DeltaSyncWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val api: YasnoApi,
    private val dao: EventSyncDao,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val since = dao.getLastSyncToken() ?: Instant.EPOCH
        val response = api.syncEvents(since = since.toString())

        if (response.isSuccessful) {
            val body = response.body()!!
            dao.upsertEvents(body.data.map { it.toEntity() })
            dao.deleteByIds(body.deletedIds)
            return Result.success()
        }
        return Result.retry()
    }
}
```

### 4.3 Conflict Resolution Strategy

| Scenario | Resolution | Rationale |
|----------|-----------|-----------|
| Client edits event, server has newer version | **Server wins** (LWW — Last Write Wins) | Server is single source of truth |
| Client creates event offline | Queue in `pending_operations` Room table; replay on connectivity | Idempotency key prevents duplicates |
| Client deletes, server has newer edit | **Server wins**; re-fetch shows updated entity | Prevents accidental data loss |
| Two clients edit same event | Server `updated_at` breaks tie; second writer gets 409 Conflict | Client re-fetches, merges, retries |

**Pending operations table (Room):**

```sql
CREATE TABLE pending_operations (
    id          TEXT PRIMARY KEY,
    entity_type TEXT NOT NULL,    -- 'event', 'application', etc.
    entity_id   TEXT,
    operation   TEXT NOT NULL,    -- 'CREATE', 'UPDATE', 'DELETE'
    payload     TEXT NOT NULL,    -- JSON serialized request body
    idempotency_key TEXT UNIQUE,
    retry_count INTEGER DEFAULT 0,
    created_at  INTEGER NOT NULL  -- epoch millis
);
```

### 4.4 Rollback (Phase 4)

Disable delta sync worker, revert to Firestore snapshot listeners via `FeatureFlags.USE_REST_API = false`.

---

## Phase 5: Data Cleanup Rules (Week 3)

### 5.1 Fields to Drop (from Firestore)

| Collection | Field | Reason | DDL Reference |
|-----------|-------|--------|---------------|
| `events` | `organizerName` | Denormalized; stale on rename | pii_security_matrix.md §Deprecated #7 |
| `events` | `startDateTime` (string) | Replaced by TIMESTAMPTZ | json_schemas.json x-deprecated |
| `applications` | `userName` | Denormalized; stale on rename | pii_security_matrix.md §Deprecated #8 |
| `sno` | `numberOfMembers` | Computed via COUNT(*) | json_schemas.json x-deprecated |
| `sno` | `numberOfEvents` | Computed via COUNT(*) | json_schemas.json x-deprecated |
| `sno` | `descriptionEvent` | Unclear field; not in new schema | json_schemas.json x-deprecated |
| `users` | `sno` (string) | Replaced by sno_memberships junction | pii_security_matrix.md Migration Map |
| `users` | `password_hash` | Should never have existed | json_schemas.json x-deprecated |

### 5.2 Collections to Drop

| Collection | Reason |
|-----------|--------|
| `_test_*` | Test/development data; match by prefix |
| `admin_tokens` | Replaced by JWT custom claims |
| Any collection not in: users, events, applications, sno | Likely dev artifacts |

### 5.3 Cleanup Script

```bash
# Run AFTER cutover is confirmed stable (Phase 6)
# WARNING: destructive — only run after verification
node migration/scripts/firestore_cleanup.js --dry-run
node migration/scripts/firestore_cleanup.js --execute
```

---

## Phase 6: Cutover (Week 4, Day 1)

### 6.1 Cutover Checklist

```
Pre-cutover (T-24h):
  [ ] All verification checks pass (Phase 2.6)
  [ ] Hybrid mode stable for 7+ days with 0 shadow-write errors
  [ ] REST API load tested (k6/locust) at 2x expected traffic
  [ ] Database backups configured (pg_dump cron)
  [ ] Monitoring dashboards ready (Grafana/Cloud Monitoring)
  [ ] Rollback tested: flip flag → verify Firestore reads work

Cutover (maintenance window):
  [ ] Announce maintenance to users (in-app banner)
  [ ] Run final delta sync: Firestore → PostgreSQL
  [ ] Flip FeatureFlags.USE_REST_API = true
  [ ] Monitor error rates for 30 minutes
  [ ] Run verification script against PostgreSQL
  [ ] If errors > threshold: ROLLBACK (flip flag back)

Post-cutover (T+24h):
  [ ] Confirm all Android clients have pulled new Remote Config
  [ ] Monitor crash-free rate in Crashlytics
  [ ] Disable dual-write (remove HybridRepository, bind REST directly)
  [ ] Schedule Firestore cleanup (Phase 5.3) for T+7d
```

### 6.2 Final Rollback

```
IF critical issues after cutover:
  1. Set USE_REST_API = false (Firebase Remote Config, instant)
  2. All clients revert to Firestore reads
  3. Investigate PostgreSQL issues
  4. Re-sync any data written to PostgreSQL during outage back to Firestore
```

---

## Migration Verification Checks

### V1: Document Count Parity

```bash
python migration/scripts/verify_migration.py --check counts \
  --firestore-export ./output \
  --pg-host $PG_HOST --pg-db yasno --pg-user yasno_admin
```

Expected output:
```
Collection/Table         Firestore    PostgreSQL   Delta    Status
─────────────────────────────────────────────────────────────────
users                    1,234        1,234        0        ✓ PASS
events                   567          567          0        ✓ PASS
applications             2,345        2,345        0        ✓ PASS
sno                      45           45           0        ✓ PASS
event_tags               -            1,890        -        ✓ NEW
sno_memberships          -            890          -        ✓ NEW
user_social_links        -            2,100        -        ✓ NEW
notifications            -            0            -        ✓ NEW (empty)
```

### V2: Hash-Based Integrity Check

```sql
-- Generate deterministic hash for users table (excluding auto-generated UUIDs)
SELECT md5(string_agg(
  firebase_uid || '|' ||
  pgp_sym_decrypt(email::bytea, :enc_key) || '|' ||
  first_name || '|' ||
  last_name || '|' ||
  COALESCE(role_id::text, ''),
  ',' ORDER BY firebase_uid
)) AS users_hash
FROM users;
```

Compare with hash computed from Firestore JSON export.

### V3: Sample Entity Spot Checks

```bash
python migration/scripts/verify_migration.py --check samples \
  --sample-size 50 \
  --firestore-export ./output \
  --pg-host $PG_HOST --pg-db yasno --pg-user yasno_admin
```

Checks per entity:
- Field-by-field comparison (camelCase source vs snake_case target)
- Date/timestamp precision (no truncation)
- FK integrity (organizer_id resolves, sno_id resolves)
- PII encryption (encrypted fields are NOT plaintext in DB)
- Denormalized fields absent (organizerName, userName not in PG)

### V4: Referential Integrity

```sql
-- Orphan events (organizer deleted)
SELECT e.id FROM events e
LEFT JOIN users u ON e.organizer_id = u.id
WHERE u.id IS NULL;

-- Orphan applications (event or user deleted)
SELECT ea.id FROM event_applications ea
LEFT JOIN events e ON ea.event_id = e.id
LEFT JOIN users u ON ea.user_id = u.id
WHERE e.id IS NULL OR u.id IS NULL;

-- SNO with no head
SELECT s.id, s.full_name FROM sno s
LEFT JOIN users u ON s.head_id = u.id
WHERE u.id IS NULL;

-- All should return 0 rows
```

### V5: Full-Text Search Verification

```sql
-- Verify Russian FTS index works
SELECT id, title, ts_rank(
  to_tsvector('russian', title || ' ' || COALESCE(description, '')),
  plainto_tsquery('russian', 'конференция')
) AS rank
FROM events
WHERE to_tsvector('russian', title || ' ' || COALESCE(description, ''))
  @@ plainto_tsquery('russian', 'конференция')
ORDER BY rank DESC
LIMIT 5;
```

---

## Risks & Mitigations

| # | Risk | Probability | Impact | Mitigation |
|---|------|------------|--------|------------|
| R1 | Data loss during ETL (encoding, truncation) | Medium | Critical | Dry-run mode; hash verification (V2); sample checks (V3) |
| R2 | Firestore schema drift during hybrid period | Medium | High | Dual-write ensures both DBs have latest; delta sync catches gaps |
| R3 | PII leaked in transit during export | Low | Critical | Export to encrypted GCS bucket; use service account (no user creds); delete export after ETL |
| R4 | Timestamp precision loss (Firestore Timestamp → PG TIMESTAMPTZ) | Low | Medium | Both support microsecond; explicit format in ETL: `ISO 8601 with timezone` |
| R5 | FK resolution failures (orphaned references) | Medium | High | ETL inserts in dependency order: universities → roles → users → sno → events → applications |
| R6 | Performance regression (Firestore reads were CDN-cached) | Medium | Medium | Add Redis/CDN cache for hot paths (event feed); load test before cutover |
| R7 | Offline sync regression (Firestore had built-in offline) | High | High | Room + WorkManager delta sync (Phase 4); extensive offline testing |
| R8 | Users on old app version miss cutover | Low | Medium | Force-update via Firebase Remote Config `min_app_version` |

---

## Time Estimates

| Phase | Tasks | Duration | Parallelizable |
|-------|-------|----------|---------------|
| 1. Export | GCS backup + JSON export | 0.5 day | No |
| 2. ETL | DDL deploy + script run + verification | 2 days | Partially (DDL + script dev) |
| 3. Hybrid | Feature flag + dual-write + Hilt wiring | 3 days | Yes (backend + Android) |
| 4. Delta Sync | Room sync DAO + WorkManager + conflict resolution | 3 days | Yes (backend API + Android) |
| 5. Burn-in | Monitor hybrid mode, fix issues | 5-7 days | Ongoing |
| 6. Cutover | Final sync + flag flip + verification | 1 day | No |
| 7. Cleanup | Remove Firebase deps, delete Firestore data | 2 days | Post-cutover |
| **Total** | | **~17-20 working days** | |
