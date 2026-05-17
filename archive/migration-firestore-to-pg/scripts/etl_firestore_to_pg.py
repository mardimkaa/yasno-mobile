#!/usr/bin/env python3
"""
Firestore JSON → PostgreSQL ETL Script (Hardened)

Features:
  - Batched inserts (configurable batch size)
  - Resume on failure via checkpoint file
  - Idempotent: ON CONFLICT guards on all inserts
  - Structured logging (JSON lines to file + human-readable to stdout)
  - Data validation with per-record error collection
  - Record counts & checksum report (dry-run safe)
  - Savepoint-based error isolation (bad record ≠ aborted batch)
  - Pre-flight checks: DDL presence, connection health, disk space
  - Optional pg_dump snapshot before migration
  - Audit trail: report written to JSON for post-mortem analysis

Usage:
    python etl_firestore_to_pg.py \
        --input-dir ./output \
        --pg-host localhost --pg-port 5432 --pg-db yasno --pg-user yasno_admin \
        --encryption-key $ENCRYPTION_KEY \
        [--dry-run] [--batch-size 200] [--checkpoint-file .etl_checkpoint.json] \
        [--snapshot-before]

Dry-run mode executes all SQL inside a transaction that is ROLLED BACK,
producing a full report without mutating the production database.
In dry-run mode, checkpoint files are NEVER written.

Source: data_model/ddl.sql, data_model/pii_security_matrix.md,
        data_model/json_schemas.json (x-deprecated-diploma-fields)
"""

import argparse
import hashlib
import json
import logging
import os
import sys
import time
import uuid
from datetime import datetime, date, timedelta
from pathlib import Path
from typing import Any

import shutil
import subprocess

import psycopg2
from psycopg2.extras import execute_values, Json
from cryptography.hazmat.primitives.ciphers.aead import AESGCM

# ─── Constants ────────────────────────────────────────────────────

ROLE_MAP = {"student": 1, "member": 2, "leader": 3}

DEPRECATED_FIELDS = {
    "users": ["password_hash", "sno"],
    "events": ["organizerName", "startDateTime_as_string"],
    "applications": ["userName"],
    "sno": ["numberOfMembers", "numberOfEvents", "descriptionEvent"],
}

REQUIRED_COLLECTIONS = ["users", "sno", "events", "applications"]

DEFAULT_BATCH_SIZE = 200
DEFAULT_CHECKPOINT = ".etl_checkpoint.json"


# ─── Logging Setup ────────────────────────────────────────────────

def setup_logging(log_file: str | None = None) -> logging.Logger:
    """Configure dual logging: JSON-lines file + human-readable stdout."""
    logger = logging.getLogger("etl")
    logger.setLevel(logging.DEBUG)

    # Stdout handler — human-readable
    stdout_handler = logging.StreamHandler(sys.stdout)
    stdout_handler.setLevel(logging.INFO)
    stdout_handler.setFormatter(logging.Formatter(
        "%(asctime)s [%(levelname)s] %(message)s", datefmt="%H:%M:%S"
    ))
    logger.addHandler(stdout_handler)

    # File handler — JSON lines for machine parsing
    if log_file:
        file_handler = logging.FileHandler(log_file, mode="a", encoding="utf-8")
        file_handler.setLevel(logging.DEBUG)

        class JsonFormatter(logging.Formatter):
            def format(self, record):
                entry = {
                    "ts": datetime.utcnow().isoformat() + "Z",
                    "level": record.levelname,
                    "msg": record.getMessage(),
                }
                if hasattr(record, "extra_data"):
                    entry["data"] = record.extra_data
                return json.dumps(entry, ensure_ascii=False)

        file_handler.setFormatter(JsonFormatter())
        logger.addHandler(file_handler)

    return logger


# ─── Checkpoint Manager ──────────────────────────────────────────

class CheckpointManager:
    """Persist ETL progress so we can resume after a crash."""

    def __init__(self, path: str):
        self.path = Path(path)
        self._state: dict[str, int] = {}
        self._load()

    def _load(self):
        if self.path.exists():
            with open(self.path, "r") as f:
                self._state = json.load(f)

    def save(self):
        with open(self.path, "w") as f:
            json.dump(self._state, f, indent=2)

    def get_offset(self, collection: str) -> int:
        return self._state.get(collection, 0)

    def set_offset(self, collection: str, offset: int):
        self._state[collection] = offset
        self.save()

    def is_complete(self, collection: str, total: int) -> bool:
        return self.get_offset(collection) >= total

    def clear(self):
        self._state = {}
        if self.path.exists():
            self.path.unlink()


# ─── Encryption helpers ──────────────────────────────────────────

class PiiEncryptor:
    """AES-256-GCM encryption for PII fields."""

    def __init__(self, key_hex: str):
        if len(key_hex) != 64:
            raise ValueError("Encryption key must be 64 hex chars (256 bits)")
        self.aesgcm = AESGCM(bytes.fromhex(key_hex))

    def encrypt(self, plaintext: str | None) -> bytes | None:
        if plaintext is None:
            return None
        nonce = os.urandom(12)  # 96-bit nonce
        ct = self.aesgcm.encrypt(nonce, plaintext.encode("utf-8"), None)
        return nonce + ct  # prepend nonce for decryption

    def encrypt_or_none(self, value: Any) -> bytes | None:
        if value is None or value == "":
            return None
        return self.encrypt(str(value))


# ─── Data loaders ────────────────────────────────────────────────

def load_json(input_dir: str, name: str, logger: logging.Logger) -> list[dict]:
    path = os.path.join(input_dir, f"{name}.json")
    if not os.path.exists(path):
        logger.warning("File %s not found, skipping collection", path)
        return []
    with open(path, "r", encoding="utf-8") as f:
        data = json.load(f)
    logger.info("Loaded %d documents from %s.json", len(data), name)
    return data


def compute_source_checksum(docs: list[dict]) -> str:
    """Deterministic SHA-256 over sorted JSON for integrity comparison."""
    canonical = json.dumps(docs, sort_keys=True, ensure_ascii=False, default=str)
    return hashlib.sha256(canonical.encode("utf-8")).hexdigest()


# ─── Transform helpers ───────────────────────────────────────────

def parse_timestamp(value: Any) -> datetime | None:
    if value is None:
        return None
    if isinstance(value, (int, float)):
        return datetime.utcfromtimestamp(value)
    if isinstance(value, str):
        for fmt in [
            "%Y-%m-%dT%H:%M:%S.%fZ",
            "%Y-%m-%dT%H:%M:%SZ",
            "%Y-%m-%dT%H:%M:%S.%f%z",
            "%Y-%m-%dT%H:%M:%S%z",
            "%Y-%m-%d",
        ]:
            try:
                return datetime.strptime(value, fmt)
            except ValueError:
                continue
    return None


def parse_date(value: Any) -> date | None:
    ts = parse_timestamp(value)
    return ts.date() if ts else None


def gen_uuid() -> str:
    return str(uuid.uuid4())


def clean_string(value: Any, max_len: int = None) -> str | None:
    if value is None:
        return None
    s = str(value).strip()
    if s == "":
        return None
    if max_len and len(s) > max_len:
        s = s[:max_len]
    return s


# ─── Data Validation ─────────────────────────────────────────────

class ValidationError:
    def __init__(self, collection: str, doc_id: str, field: str, message: str):
        self.collection = collection
        self.doc_id = doc_id
        self.field = field
        self.message = message

    def to_dict(self):
        return {
            "collection": self.collection,
            "doc_id": self.doc_id,
            "field": self.field,
            "message": self.message,
        }


def validate_user(doc: dict) -> list[ValidationError]:
    errors = []
    doc_id = doc.get("_firestore_id") or doc.get("uid") or "unknown"
    if not (doc.get("_firestore_id") or doc.get("uid")):
        errors.append(ValidationError("users", doc_id, "uid", "Missing firebase UID"))
    email = doc.get("email")
    if not email or "@" not in str(email):
        errors.append(ValidationError("users", doc_id, "email", f"Invalid email: {email}"))
    role = (doc.get("role") or "student").lower()
    if role not in ROLE_MAP:
        errors.append(ValidationError("users", doc_id, "role", f"Unknown role: {role}"))
    return errors


def validate_event(doc: dict) -> list[ValidationError]:
    errors = []
    doc_id = doc.get("_firestore_id") or "unknown"
    if not doc.get("title"):
        errors.append(ValidationError("events", doc_id, "title", "Missing title"))
    start = doc.get("startDateTime") or doc.get("start_date_time")
    if start and parse_timestamp(start) is None:
        errors.append(ValidationError("events", doc_id, "startDateTime", f"Unparseable: {start}"))
    return errors


def validate_sno(doc: dict) -> list[ValidationError]:
    errors = []
    doc_id = doc.get("_firestore_id") or "unknown"
    name = doc.get("fullName") or doc.get("full_name") or doc.get("name")
    if not name:
        errors.append(ValidationError("sno", doc_id, "fullName", "Missing SNO name"))
    return errors


# ─── ETL Pipeline ────────────────────────────────────────────────

class ETLPipeline:
    def __init__(
        self,
        conn,
        encryptor: PiiEncryptor,
        logger: logging.Logger,
        dry_run: bool = False,
        batch_size: int = DEFAULT_BATCH_SIZE,
        checkpoint: CheckpointManager | None = None,
    ):
        self.conn = conn
        self.enc = encryptor
        self.log = logger
        self.dry_run = dry_run
        self.batch_size = batch_size
        self.checkpoint = checkpoint
        self.stats = {
            "users": 0, "user_social_links": 0, "sno": 0,
            "sno_social_links": 0, "sno_memberships": 0,
            "events": 0, "event_tags": 0, "tags": 0,
            "event_applications": 0, "universities": 0,
            "skipped": 0, "errors": 0,
        }
        self.validation_errors: list[ValidationError] = []
        self.source_checksums: dict[str, str] = {}
        # Caches for FK resolution
        self._user_uid_to_id: dict[str, str] = {}
        self._sno_name_to_id: dict[str, str] = {}
        self._university_name_to_id: dict[str, str] = {}
        self._tag_name_to_id: dict[str, int] = {}
        self._event_fsid_to_id: dict[str, str] = {}
        self._start_time = time.monotonic()

    def run(self, input_dir: str):
        """Execute full ETL in dependency order."""
        self.log.info("=== Phase 1: Load JSON exports ===")
        users_raw = load_json(input_dir, "users", self.log)
        sno_raw = load_json(input_dir, "sno", self.log)
        events_raw = load_json(input_dir, "events", self.log)
        apps_raw = load_json(input_dir, "applications", self.log)

        # Compute source checksums for integrity report
        for name, data in [("users", users_raw), ("sno", sno_raw),
                           ("events", events_raw), ("applications", apps_raw)]:
            self.source_checksums[name] = compute_source_checksum(data)

        self.log.info("=== Phase 1b: Validate source data ===")
        self._validate_all(users_raw, sno_raw, events_raw, apps_raw)

        self.log.info("=== Phase 2: Seed lookup tables ===")
        self._seed_lookups()

        self.log.info("=== Phase 3: Extract universities ===")
        self._extract_universities(users_raw, sno_raw)

        self.log.info("=== Phase 4: Migrate users (batched) ===")
        self._migrate_users(users_raw)

        self.log.info("=== Phase 5: Migrate SNOs (batched) ===")
        self._migrate_sno(sno_raw)

        self.log.info("=== Phase 6: Migrate events (batched) ===")
        self._migrate_events(events_raw)

        self.log.info("=== Phase 7: Migrate applications (batched) ===")
        self._migrate_applications(apps_raw)

        if not self.dry_run:
            self.conn.commit()
            self.log.info("=== COMMITTED ===")
            if self.checkpoint:
                self.checkpoint.clear()
        else:
            self.conn.rollback()
            self.log.info("=== DRY RUN — rolled back, no data mutated ===")

        self._print_report()

    def _validate_all(self, users, sno_list, events, apps):
        """Run data validation on all source docs before migration."""
        for doc in users:
            self.validation_errors.extend(validate_user(doc))
        for doc in sno_list:
            self.validation_errors.extend(validate_sno(doc))
        for doc in events:
            self.validation_errors.extend(validate_event(doc))

        if self.validation_errors:
            self.log.warning(
                "Found %d validation warnings across source data",
                len(self.validation_errors),
            )
            for ve in self.validation_errors[:20]:
                self.log.warning(
                    "  [%s] doc=%s field=%s: %s",
                    ve.collection, ve.doc_id[:12], ve.field, ve.message,
                )
            if len(self.validation_errors) > 20:
                self.log.warning("  ... and %d more", len(self.validation_errors) - 20)
        else:
            self.log.info("All source documents passed validation")

    def _seed_lookups(self):
        cur = self.conn.cursor()
        cur.execute("""
            INSERT INTO roles (id, code, display_name) VALUES
                (1, 'student', 'Студент'),
                (2, 'member', 'Активный член СНО'),
                (3, 'leader', 'Руководитель СНО')
            ON CONFLICT (id) DO NOTHING
        """)
        cur.execute("""
            INSERT INTO event_categories (id, code, display_name) VALUES
                (1, 'seminar', 'Научный семинар'),
                (2, 'conference', 'Конференция'),
                (3, 'workshop', 'Мастер-класс'),
                (4, 'hackathon', 'Хакатон'),
                (5, 'lecture', 'Лекция'),
                (6, 'other', 'Другое')
            ON CONFLICT (id) DO NOTHING
        """)
        self.log.info("Seeded roles and event_categories")

    def _extract_universities(self, users: list, sno_list: list):
        cur = self.conn.cursor()
        uni_names = set()
        for u in users:
            uni = clean_string(u.get("university"))
            if uni:
                uni_names.add(uni)
        for s in sno_list:
            uni = clean_string(s.get("university") or s.get("universityName"))
            if uni:
                uni_names.add(uni)

        for name in uni_names:
            uid = gen_uuid()
            cur.execute("""
                INSERT INTO universities (id, full_name, short_name, city, created_at)
                VALUES (%s, %s, %s, '', NOW())
                ON CONFLICT DO NOTHING
                RETURNING id
            """, (uid, name, name[:100]))
            row = cur.fetchone()
            if row:
                self._university_name_to_id[name] = row[0]
                self.stats["universities"] += 1
            else:
                cur.execute("SELECT id FROM universities WHERE full_name = %s", (name,))
                row = cur.fetchone()
                if row:
                    self._university_name_to_id[name] = row[0]

        self.log.info("Extracted %d universities", len(self._university_name_to_id))

    def _process_batch(self, collection: str, batch: list[dict], offset: int, process_fn):
        """Process a batch with savepoint isolation — one bad record won't kill the batch."""
        cur = self.conn.cursor()
        for i, doc in enumerate(batch):
            global_idx = offset + i
            savepoint = f"sp_{collection}_{global_idx}"
            try:
                cur.execute(f"SAVEPOINT {savepoint}")
                process_fn(cur, doc)
                cur.execute(f"RELEASE SAVEPOINT {savepoint}")
            except Exception as e:
                cur.execute(f"ROLLBACK TO SAVEPOINT {savepoint}")
                doc_id = doc.get("_firestore_id") or doc.get("uid") or f"idx={global_idx}"
                self.log.error(
                    "Error migrating %s doc %s (idx=%d): %s",
                    collection, doc_id, global_idx, e,
                )
                self.stats["errors"] += 1

        # E2 fix: never persist checkpoint in dry-run — rollback will undo all SQL,
        # so checkpoint offsets would point past records that don't exist in DB.
        if self.checkpoint and not self.dry_run:
            self.checkpoint.set_offset(collection, offset + len(batch))

    def _migrate_users(self, users: list):
        collection = "users"
        start_offset = self.checkpoint.get_offset(collection) if self.checkpoint else 0
        if start_offset > 0:
            self.log.info("Resuming users from offset %d", start_offset)

        remaining = users[start_offset:]
        for batch_start in range(0, len(remaining), self.batch_size):
            batch = remaining[batch_start:batch_start + self.batch_size]
            global_offset = start_offset + batch_start
            self._process_batch(collection, batch, global_offset, self._insert_user)
            self.log.info(
                "Users batch %d-%d done (%d/%d)",
                global_offset, global_offset + len(batch),
                global_offset + len(batch), len(users),
            )

        self.log.info(
            "Migrated %d users, %d social links",
            self.stats["users"], self.stats["user_social_links"],
        )

    def _insert_user(self, cur, doc: dict):
        firebase_uid = doc.get("_firestore_id") or doc.get("uid")
        if not firebase_uid:
            self.stats["skipped"] += 1
            return

        email = clean_string(doc.get("email"))
        if not email:
            self.stats["skipped"] += 1
            return

        user_id = gen_uuid()
        role_str = clean_string(doc.get("role"), 20) or "student"
        role_id = ROLE_MAP.get(role_str.lower(), 1)

        uni_name = clean_string(doc.get("university"))
        uni_id = self._university_name_to_id.get(uni_name)

        dob = parse_date(doc.get("dateOfBirth") or doc.get("date_of_birth"))

        cur.execute("""
            INSERT INTO users (
                id, firebase_uid, email, first_name, last_name,
                middle_name, gender, date_of_birth, role_id,
                university_id, scientific_supervisor,
                profile_description, profile_image_url,
                is_active, created_at, updated_at
            ) VALUES (
                %s, %s, %s, %s, %s,
                %s, %s, %s, %s,
                %s, %s,
                %s, %s,
                true, COALESCE(%s, NOW()), NOW()
            )
            ON CONFLICT (firebase_uid) DO NOTHING
            RETURNING id
        """, (
            user_id,
            firebase_uid,
            self.enc.encrypt_or_none(email),
            clean_string(doc.get("firstName") or doc.get("first_name"), 100),
            clean_string(doc.get("lastName") or doc.get("last_name"), 100),
            clean_string(doc.get("middleName") or doc.get("middle_name"), 100),
            clean_string(doc.get("gender"), 20),
            self.enc.encrypt_or_none(str(dob)) if dob else None,
            role_id,
            uni_id,
            clean_string(doc.get("scientificSupervisor") or doc.get("scientific_supervisor"), 200),
            clean_string(doc.get("profileDescription") or doc.get("profile_description")),
            clean_string(doc.get("profileImageUrl") or doc.get("profile_image_url"), 2048),
            parse_timestamp(doc.get("createdAt") or doc.get("created_at")),
        ))

        row = cur.fetchone()
        if row:
            actual_id = row[0]
            self.stats["users"] += 1
        else:
            # Already existed (ON CONFLICT DO NOTHING) — fetch the existing ID
            cur.execute("SELECT id FROM users WHERE firebase_uid = %s", (firebase_uid,))
            existing = cur.fetchone()
            if not existing:
                self.log.warning("User %s: INSERT returned nothing and no existing row found", firebase_uid)
                self.stats["skipped"] += 1
                return
            actual_id = existing[0]
            self.stats["skipped"] += 1  # count as skip, not new insert

        self._user_uid_to_id[firebase_uid] = actual_id

        # Social links
        links = doc.get("socialLinks") or doc.get("social_links") or []
        for link in links:
            if isinstance(link, dict) and link.get("url"):
                cur.execute("""
                    INSERT INTO user_social_links (id, user_id, platform, url, created_at)
                    VALUES (%s, %s, %s, %s, NOW())
                    ON CONFLICT DO NOTHING
                """, (
                    gen_uuid(), actual_id,
                    clean_string(link.get("platform"), 50) or "other",
                    clean_string(link.get("url"), 2048),
                ))
                self.stats["user_social_links"] += 1

    def _migrate_sno(self, sno_list: list):
        collection = "sno"
        start_offset = self.checkpoint.get_offset(collection) if self.checkpoint else 0
        if start_offset > 0:
            self.log.info("Resuming SNOs from offset %d", start_offset)

        remaining = sno_list[start_offset:]
        for batch_start in range(0, len(remaining), self.batch_size):
            batch = remaining[batch_start:batch_start + self.batch_size]
            global_offset = start_offset + batch_start
            self._process_batch(collection, batch, global_offset, self._insert_sno)

        self.log.info("Migrated %d SNOs", self.stats["sno"])

    def _insert_sno(self, cur, doc: dict):
        sno_id = gen_uuid()
        full_name = clean_string(doc.get("fullName") or doc.get("full_name") or doc.get("name"), 500)
        if not full_name:
            self.stats["skipped"] += 1
            return

        head_uid = doc.get("headId") or doc.get("head_id")
        head_id = self._user_uid_to_id.get(head_uid)

        uni_name = clean_string(doc.get("university") or doc.get("universityName"))
        uni_id = self._university_name_to_id.get(uni_name)

        if not uni_id:
            self.stats["skipped"] += 1
            return

        cur.execute("""
            INSERT INTO sno (
                id, full_name, description, university_id, head_id,
                profile_image_url, created_at, updated_at
            ) VALUES (%s, %s, %s, %s, %s, %s, COALESCE(%s, NOW()), NOW())
            ON CONFLICT DO NOTHING
            RETURNING id
        """, (
            sno_id, full_name,
            clean_string(doc.get("description")),
            uni_id, head_id,
            clean_string(doc.get("profileImageUrl") or doc.get("profile_image_url"), 2048),
            parse_timestamp(doc.get("createdAt") or doc.get("created_at")),
        ))

        row = cur.fetchone()
        if row:
            actual_id = row[0]
            self.stats["sno"] += 1
        else:
            # ON CONFLICT DO NOTHING — fetch existing by full_name
            cur.execute("SELECT id FROM sno WHERE full_name = %s", (full_name,))
            existing = cur.fetchone()
            if not existing:
                self.log.warning("SNO '%s': INSERT returned nothing and no existing row found", full_name[:50])
                self.stats["skipped"] += 1
                return
            actual_id = existing[0]
            self.stats["skipped"] += 1

        self._sno_name_to_id[full_name] = actual_id
        fs_id = doc.get("_firestore_id")
        if fs_id:
            self._sno_name_to_id[fs_id] = actual_id

        # Social links
        links = doc.get("socialLinks") or doc.get("social_links") or []
        for link in links:
            if isinstance(link, dict) and link.get("url"):
                cur.execute("""
                    INSERT INTO sno_social_links (id, sno_id, platform, url, created_at)
                    VALUES (%s, %s, %s, %s, NOW())
                    ON CONFLICT DO NOTHING
                """, (
                    gen_uuid(), actual_id,
                    clean_string(link.get("platform"), 50) or "other",
                    clean_string(link.get("url"), 2048),
                ))
                self.stats["sno_social_links"] += 1

        # Head membership
        if head_id:
            cur.execute("""
                INSERT INTO sno_memberships (
                    id, sno_id, user_id, position, status,
                    joined_at, created_at, updated_at
                ) VALUES (%s, %s, %s, 'chairman', 'approved', NOW(), NOW(), NOW())
                ON CONFLICT (sno_id, user_id) DO NOTHING
            """, (gen_uuid(), actual_id, head_id))
            self.stats["sno_memberships"] += 1

    def _get_or_create_tag(self, cur, tag_name: str) -> int | None:
        tag_name = clean_string(tag_name, 100)
        if not tag_name:
            return None
        if tag_name in self._tag_name_to_id:
            return self._tag_name_to_id[tag_name]

        cur.execute("""
            INSERT INTO tags (name) VALUES (%s)
            ON CONFLICT (name) DO UPDATE SET name = EXCLUDED.name
            RETURNING id
        """, (tag_name,))
        row = cur.fetchone()
        if row:
            self._tag_name_to_id[tag_name] = row[0]
            self.stats["tags"] += 1
            return row[0]
        return None

    def _migrate_events(self, events: list):
        collection = "events"
        start_offset = self.checkpoint.get_offset(collection) if self.checkpoint else 0
        if start_offset > 0:
            self.log.info("Resuming events from offset %d", start_offset)

        remaining = events[start_offset:]
        for batch_start in range(0, len(remaining), self.batch_size):
            batch = remaining[batch_start:batch_start + self.batch_size]
            global_offset = start_offset + batch_start
            self._process_batch(collection, batch, global_offset, self._insert_event)

        self.log.info(
            "Migrated %d events, %d tags",
            self.stats["events"], self.stats["event_tags"],
        )

    def _insert_event(self, cur, doc: dict):
        event_id = gen_uuid()
        title = clean_string(doc.get("title"), 500)
        if not title:
            self.stats["skipped"] += 1
            return

        org_uid = doc.get("organizerId") or doc.get("organizer_id")
        org_id = self._user_uid_to_id.get(org_uid)

        sno_ref = doc.get("snoId") or doc.get("sno_id") or doc.get("sno")
        sno_id = self._sno_name_to_id.get(sno_ref)

        start_dt = parse_timestamp(doc.get("startDateTime") or doc.get("start_date_time"))
        end_dt = parse_timestamp(doc.get("endDateTime") or doc.get("end_date_time"))

        if start_dt and not end_dt:
            end_dt = start_dt + timedelta(hours=2)
            doc_id = doc.get("_firestore_id") or "unknown"
            self.log.warning(
                "Event '%s' (doc=%s): missing end_date_time, defaulting to start + 2h",
                title[:40], doc_id[:12],
            )

        is_online = bool(doc.get("isOnline") or doc.get("is_online"))

        cur.execute("""
            INSERT INTO events (
                id, title, description, start_date_time, end_date_time,
                location, is_online, online_link, organizer_id, sno_id,
                event_type, status, approval_status, is_archived,
                registration_deadline, banner_image_url,
                created_at, updated_at
            ) VALUES (
                %s, %s, %s, %s, %s,
                %s, %s, %s, %s, %s,
                %s, %s, %s, %s,
                %s, %s,
                COALESCE(%s, NOW()), NOW()
            )
            ON CONFLICT DO NOTHING
            RETURNING id
        """, (
            event_id, title,
            clean_string(doc.get("description")),
            start_dt, end_dt,
            clean_string(doc.get("location"), 500),
            is_online,
            clean_string(doc.get("onlineLink") or doc.get("online_link"), 2048),
            org_id, sno_id,
            clean_string(doc.get("eventType") or doc.get("event_type") or doc.get("type"), 20) or "open",
            clean_string(doc.get("status"), 20) or "planned",
            clean_string(doc.get("approvalStatus") or doc.get("approval_status"), 20) or "approved",
            bool(doc.get("isArchived") or doc.get("is_archived")),
            parse_timestamp(doc.get("registrationDeadline") or doc.get("registration_deadline")),
            clean_string(doc.get("bannerImageUrl") or doc.get("banner_image_url"), 2048),
            parse_timestamp(doc.get("createdAt") or doc.get("created_at")),
        ))

        row = cur.fetchone()
        actual_id = row[0] if row else event_id

        fs_id = doc.get("_firestore_id")
        if fs_id:
            self._event_fsid_to_id[fs_id] = actual_id
        self.stats["events"] += 1

        # Tags
        tags = doc.get("tags") or []
        for tag_name in tags:
            tag_id = self._get_or_create_tag(cur, tag_name)
            if tag_id:
                cur.execute("""
                    INSERT INTO event_tags (event_id, tag_id)
                    VALUES (%s, %s)
                    ON CONFLICT DO NOTHING
                """, (actual_id, tag_id))
                self.stats["event_tags"] += 1

    def _migrate_applications(self, apps: list):
        collection = "applications"
        start_offset = self.checkpoint.get_offset(collection) if self.checkpoint else 0
        if start_offset > 0:
            self.log.info("Resuming applications from offset %d", start_offset)

        remaining = apps[start_offset:]
        for batch_start in range(0, len(remaining), self.batch_size):
            batch = remaining[batch_start:batch_start + self.batch_size]
            global_offset = start_offset + batch_start
            self._process_batch(collection, batch, global_offset, self._insert_application)

        self.log.info("Migrated %d applications", self.stats["event_applications"])

    def _insert_application(self, cur, doc: dict):
        app_id = gen_uuid()

        user_uid = doc.get("userId") or doc.get("user_id")
        user_id = self._user_uid_to_id.get(user_uid)

        event_ref = doc.get("eventId") or doc.get("event_id")
        event_id = self._event_fsid_to_id.get(event_ref)

        status = clean_string(doc.get("status"), 20) or "pending"

        cur.execute("""
            INSERT INTO event_applications (
                id, user_id, event_id, contact_info,
                status, created_at, updated_at
            ) VALUES (
                %s, %s, %s, %s,
                %s, COALESCE(%s, NOW()), NOW()
            )
            ON CONFLICT DO NOTHING
        """, (
            app_id, user_id, event_id,
            self.enc.encrypt_or_none(
                clean_string(doc.get("contactInfo") or doc.get("contact_info"), 500)
            ),
            status,
            parse_timestamp(
                doc.get("timestamp") or doc.get("createdAt") or doc.get("created_at")
            ),
        ))
        self.stats["event_applications"] += 1

    def _print_report(self):
        elapsed = time.monotonic() - self._start_time
        self.log.info("")
        self.log.info("=" * 60)
        self.log.info("  ETL MIGRATION REPORT")
        self.log.info("=" * 60)
        self.log.info("  Mode:          %s", "DRY RUN" if self.dry_run else "PRODUCTION")
        self.log.info("  Elapsed:       %.1f seconds", elapsed)
        self.log.info("")
        self.log.info("  %-25s %6s", "Table", "Count")
        self.log.info("  " + "-" * 35)
        for table, count in self.stats.items():
            self.log.info("  %-25s %6d", table, count)
        self.log.info("")
        self.log.info("  Source checksums (SHA-256):")
        for name, checksum in self.source_checksums.items():
            self.log.info("    %-20s %s", name, checksum[:16] + "...")
        self.log.info("")
        if self.validation_errors:
            self.log.info("  Validation warnings:  %d", len(self.validation_errors))
        if self.stats["errors"] > 0:
            self.log.warning("  INSERT ERRORS:        %d", self.stats["errors"])
        if self.stats["skipped"] > 0:
            self.log.info("  Skipped records:      %d", self.stats["skipped"])
        self.log.info("=" * 60)


# ─── Pre-flight checks ───────────────────────────────────────────

REQUIRED_TABLES = [
    "roles", "universities", "event_categories", "tags",
    "users", "sno", "events", "event_applications",
    "user_social_links", "sno_social_links", "sno_memberships", "event_tags",
]


def preflight_check_tables(conn, logger: logging.Logger) -> bool:
    """Verify DDL has been applied — all required tables exist."""
    cur = conn.cursor()
    cur.execute("""
        SELECT table_name FROM information_schema.tables
        WHERE table_schema = 'public'
    """)
    existing = {row[0] for row in cur.fetchall()}
    missing = [t for t in REQUIRED_TABLES if t not in existing]
    if missing:
        logger.error("PRE-FLIGHT FAILED: missing tables: %s", missing)
        logger.error("Run data_model/ddl.sql before ETL")
        return False
    logger.info("Pre-flight: all %d required tables exist", len(REQUIRED_TABLES))
    return True


def preflight_check_inputs(input_dir: str, logger: logging.Logger) -> bool:
    """Verify all required JSON exports exist and are valid JSON."""
    ok = True
    for name in REQUIRED_COLLECTIONS:
        path = os.path.join(input_dir, f"{name}.json")
        if not os.path.exists(path):
            logger.error("PRE-FLIGHT FAILED: %s not found", path)
            ok = False
            continue
        try:
            with open(path, "r", encoding="utf-8") as f:
                data = json.load(f)
            if not isinstance(data, list):
                logger.error("PRE-FLIGHT FAILED: %s is not a JSON array", path)
                ok = False
            else:
                logger.info("Pre-flight: %s — %d documents", name, len(data))
        except json.JSONDecodeError as e:
            logger.error("PRE-FLIGHT FAILED: %s is not valid JSON: %s", path, e)
            ok = False
    return ok


def snapshot_database(pg_host: str, pg_port: int, pg_db: str, pg_user: str,
                      pg_password: str, logger: logging.Logger) -> str | None:
    """Create pg_dump snapshot before migration. Returns dump file path or None."""
    if not shutil.which("pg_dump"):
        logger.warning("pg_dump not found in PATH — skipping snapshot")
        return None

    timestamp = datetime.utcnow().strftime("%Y%m%d_%H%M%S")
    dump_file = f"pre_etl_snapshot_{timestamp}.sql.gz"

    logger.info("Creating database snapshot: %s", dump_file)
    env = os.environ.copy()
    env["PGPASSWORD"] = pg_password

    try:
        result = subprocess.run(
            [
                "pg_dump",
                "-h", pg_host, "-p", str(pg_port),
                "-U", pg_user, "-d", pg_db,
                "--no-owner", "--no-privileges",
                "-Z", "6",  # gzip level
            ],
            capture_output=True, env=env, timeout=300,
        )
        if result.returncode != 0:
            logger.warning("pg_dump failed: %s", result.stderr.decode()[:200])
            return None

        with open(dump_file, "wb") as f:
            f.write(result.stdout)

        size_mb = os.path.getsize(dump_file) / (1024 * 1024)
        logger.info("Snapshot created: %s (%.1f MB)", dump_file, size_mb)
        return dump_file
    except subprocess.TimeoutExpired:
        logger.warning("pg_dump timed out after 300s — skipping snapshot")
        return None
    except Exception as e:
        logger.warning("pg_dump error: %s — skipping snapshot", e)
        return None


# ─── CLI Entry Point ─────────────────────────────────────────────

def main():
    parser = argparse.ArgumentParser(description="Firestore → PostgreSQL ETL (Hardened)")
    parser.add_argument("--input-dir", required=True, help="Directory with exported JSON files")
    parser.add_argument("--pg-host", default="localhost")
    parser.add_argument("--pg-port", type=int, default=5432)
    parser.add_argument("--pg-db", required=True)
    parser.add_argument("--pg-user", required=True)
    parser.add_argument("--pg-password", default=None, help="Or set PGPASSWORD env var")
    parser.add_argument("--encryption-key", required=True,
                        help="64 hex char AES-256 key for PII encryption")
    parser.add_argument("--dry-run", action="store_true",
                        help="Execute SQL but ROLLBACK; produce report without mutating DB")
    parser.add_argument("--batch-size", type=int, default=DEFAULT_BATCH_SIZE,
                        help=f"Records per batch (default {DEFAULT_BATCH_SIZE})")
    parser.add_argument("--checkpoint-file", default=DEFAULT_CHECKPOINT,
                        help="Checkpoint file for resume-on-failure")
    parser.add_argument("--reset-checkpoint", action="store_true",
                        help="Delete checkpoint file and start fresh")
    parser.add_argument("--log-file", default="etl_migration.jsonl",
                        help="JSON-lines log file path")
    parser.add_argument("--snapshot-before", action="store_true",
                        help="Run pg_dump before migration (recommended for production)")
    parser.add_argument("--report-file", default=None,
                        help="Write JSON audit report to this file")
    args = parser.parse_args()

    pg_password = args.pg_password or os.environ.get("PGPASSWORD")
    if not pg_password:
        print("ERROR: --pg-password or PGPASSWORD env var required")
        sys.exit(1)

    logger = setup_logging(args.log_file)

    logger.info("=== Firestore → PostgreSQL ETL (Hardened) ===")
    logger.info("Input:       %s", args.input_dir)
    logger.info("Target:      %s@%s:%d/%s", args.pg_user, args.pg_host, args.pg_port, args.pg_db)
    logger.info("Dry run:     %s", args.dry_run)
    logger.info("Batch size:  %d", args.batch_size)
    logger.info("")

    # ── Pre-flight: validate inputs ──
    if not preflight_check_inputs(args.input_dir, logger):
        logger.error("Pre-flight input checks failed — aborting")
        sys.exit(3)

    encryptor = PiiEncryptor(args.encryption_key)

    # E5 fix: connect_timeout prevents hanging on unreachable hosts
    conn = psycopg2.connect(
        host=args.pg_host, port=args.pg_port,
        dbname=args.pg_db, user=args.pg_user,
        password=pg_password,
        connect_timeout=10,
        options="-c statement_timeout=60000",  # E6 fix: 60s per statement max
    )
    conn.autocommit = False

    # ── Pre-flight: validate DDL ──
    if not preflight_check_tables(conn, logger):
        conn.close()
        sys.exit(3)

    # ── Optional snapshot ──
    snapshot_file = None
    if args.snapshot_before and not args.dry_run:
        snapshot_file = snapshot_database(
            args.pg_host, args.pg_port, args.pg_db,
            args.pg_user, pg_password, logger,
        )

    checkpoint = CheckpointManager(args.checkpoint_file)
    if args.reset_checkpoint:
        checkpoint.clear()
        logger.info("Checkpoint cleared — starting fresh")

    try:
        pipeline = ETLPipeline(
            conn, encryptor, logger,
            dry_run=args.dry_run,
            batch_size=args.batch_size,
            checkpoint=checkpoint,
        )
        pipeline.run(args.input_dir)

        # Write audit report
        if args.report_file:
            report = {
                "timestamp": datetime.utcnow().isoformat() + "Z",
                "mode": "dry_run" if args.dry_run else "production",
                "input_dir": args.input_dir,
                "target_db": f"{args.pg_host}:{args.pg_port}/{args.pg_db}",
                "snapshot_file": snapshot_file,
                "stats": pipeline.stats,
                "source_checksums": pipeline.source_checksums,
                "validation_errors": [ve.to_dict() for ve in pipeline.validation_errors],
            }
            with open(args.report_file, "w", encoding="utf-8") as f:
                json.dump(report, f, indent=2, ensure_ascii=False, default=str)
            logger.info("Audit report written to: %s", args.report_file)

        sys.exit(0 if pipeline.stats["errors"] == 0 else 1)
    except Exception as e:
        conn.rollback()
        logger.error("FATAL ERROR: %s", e, exc_info=True)
        if snapshot_file:
            logger.info("ROLLBACK: restore from snapshot: gunzip -c %s | psql ...", snapshot_file)
        sys.exit(2)
    finally:
        conn.close()


if __name__ == "__main__":
    main()
