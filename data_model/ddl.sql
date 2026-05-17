-- ============================================================
-- ЯСНО — PostgreSQL DDL (Production Backend)
-- ============================================================
-- Source: Дипл.docx §2.2.1–§2.2.6, §3.2–§3.4
--         technical_specification.json
--         obilka.MOV (UI observations)
--
-- Prerequisites:
--   CREATE EXTENSION IF NOT EXISTS "uuid-ossp";
--   CREATE EXTENSION IF NOT EXISTS "pgcrypto";
--
-- PII Encryption Strategy:
--   Columns marked [ENC] use pgcrypto (pgp_sym_encrypt/decrypt)
--   or application-level AES-256-GCM before INSERT.
--   At minimum, enable Transparent Data Encryption (TDE) on the
--   Postgres instance or use a KMS-backed envelope encryption.
--
-- DEPRECATED fields from diploma (NOT included here):
--   - password (plaintext/hash in users table) → Firebase Auth only
--   - organizerName (denorm) → JOIN users ON organizer_id
--   - userName in applications → JOIN users ON user_id
--   - numberOfMembers / numberOfEvents in sno → computed via COUNT()
-- ============================================================

BEGIN;

CREATE EXTENSION IF NOT EXISTS "uuid-ossp";
CREATE EXTENSION IF NOT EXISTS "pgcrypto";

-- ────────────────────────────────────────────────────────────
-- Lookup: roles
-- Diploma §2.2.1 — Role: student | member | leader
-- ────────────────────────────────────────────────────────────
CREATE TABLE roles (
    id           SERIAL       PRIMARY KEY,
    code         VARCHAR(20)  NOT NULL UNIQUE,
    display_name VARCHAR(100) NOT NULL
);

INSERT INTO roles (code, display_name) VALUES
    ('student', 'Студент'),
    ('member',  'Активный член СНО'),
    ('leader',  'Руководитель СНО');

-- ────────────────────────────────────────────────────────────
-- Lookup: universities
-- ────────────────────────────────────────────────────────────
CREATE TABLE universities (
    id         UUID         PRIMARY KEY DEFAULT uuid_generate_v4(),
    full_name  VARCHAR(500) NOT NULL,
    short_name VARCHAR(100),
    city       VARCHAR(200),
    created_at TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE INDEX idx_universities_name ON universities (full_name);

-- ────────────────────────────────────────────────────────────
-- Lookup: event_categories
-- Diploma §2.2.5 — Category: семинар, конференция, мастер-класс
-- ────────────────────────────────────────────────────────────
CREATE TABLE event_categories (
    id           SERIAL       PRIMARY KEY,
    code         VARCHAR(50)  NOT NULL UNIQUE,
    display_name VARCHAR(200) NOT NULL
);

INSERT INTO event_categories (code, display_name) VALUES
    ('seminar',    'Научный семинар'),
    ('conference', 'Конференция'),
    ('workshop',   'Мастер-класс'),
    ('hackathon',  'Хакатон'),
    ('lecture',    'Лекция'),
    ('other',      'Другое');

-- ────────────────────────────────────────────────────────────
-- Lookup: tags
-- Diploma §2.2.5 — Tags: Array<String>
-- ────────────────────────────────────────────────────────────
CREATE TABLE tags (
    id   SERIAL      PRIMARY KEY,
    name VARCHAR(100) NOT NULL UNIQUE
);

CREATE INDEX idx_tags_name ON tags (name);

-- ────────────────────────────────────────────────────────────
-- Users
-- Diploma §2.2.1 (User) + §2.2.2 (Student) — flattened
--
-- PII fields: email, first_name, last_name, middle_name,
--             gender, date_of_birth, scientific_supervisor
-- ────────────────────────────────────────────────────────────
CREATE TABLE users (
    id                    UUID         PRIMARY KEY DEFAULT uuid_generate_v4(),
    -- Auth: Firebase UID stored as external reference
    firebase_uid          VARCHAR(128) UNIQUE,
    -- PII block (encrypt at rest via TDE + application-level for email/dob)
    email                 VARCHAR(320) NOT NULL UNIQUE, -- [PII][ENC]
    first_name            VARCHAR(100) NOT NULL,        -- [PII]
    last_name             VARCHAR(100) NOT NULL,        -- [PII]
    middle_name           VARCHAR(100),                 -- [PII]
    gender                VARCHAR(20),                  -- [PII] male|female|other|prefer_not_to_say
    date_of_birth         DATE,                         -- [PII][ENC]
    -- Profile
    role_id               INT          NOT NULL REFERENCES roles(id) DEFAULT 1,
    university_id         UUID         REFERENCES universities(id),
    scientific_supervisor VARCHAR(200),                  -- [PII]
    profile_description   TEXT,
    profile_image_url     VARCHAR(2048),
    -- Push
    fcm_token             VARCHAR(512),                 -- rotated; do NOT log
    -- Status
    is_active             BOOLEAN      NOT NULL DEFAULT true,
    -- Audit
    created_at            TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at            TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE INDEX idx_users_email         ON users (email);
CREATE INDEX idx_users_firebase_uid  ON users (firebase_uid);
CREATE INDEX idx_users_university    ON users (university_id);
CREATE INDEX idx_users_role          ON users (role_id);

-- ────────────────────────────────────────────────────────────
-- User social links
-- Diploma §2.2.2 — SocialLinks: Array<String>
-- Normalized into separate table; video shows Telegram + VK
-- ────────────────────────────────────────────────────────────
CREATE TABLE user_social_links (
    id         UUID         PRIMARY KEY DEFAULT uuid_generate_v4(),
    user_id    UUID         NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    platform   VARCHAR(50)  NOT NULL, -- telegram|vk|github|website|other
    url        VARCHAR(2048) NOT NULL, -- [PII]
    created_at TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE INDEX idx_user_social_links_user ON user_social_links (user_id);

-- ────────────────────────────────────────────────────────────
-- СНО (Student Scientific Society)
-- Diploma §2.2.6 — 9 attributes
--
-- REMOVED from diploma (computed instead):
--   numberOfMembers → SELECT COUNT(*) FROM sno_memberships WHERE status='approved'
--   numberOfEvents  → SELECT COUNT(*) FROM events WHERE sno_id = ?
-- ────────────────────────────────────────────────────────────
CREATE TABLE sno (
    id                UUID         PRIMARY KEY DEFAULT uuid_generate_v4(),
    full_name         VARCHAR(500) NOT NULL,
    description       TEXT,
    university_id     UUID         NOT NULL REFERENCES universities(id),
    head_id           UUID         NOT NULL REFERENCES users(id),
    profile_image_url VARCHAR(2048),
    created_at        TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at        TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE INDEX idx_sno_university ON sno (university_id);
CREATE INDEX idx_sno_head       ON sno (head_id);
CREATE INDEX idx_sno_name       ON sno (full_name);

-- ────────────────────────────────────────────────────────────
-- SNO social links
-- ────────────────────────────────────────────────────────────
CREATE TABLE sno_social_links (
    id         UUID         PRIMARY KEY DEFAULT uuid_generate_v4(),
    sno_id     UUID         NOT NULL REFERENCES sno(id) ON DELETE CASCADE,
    platform   VARCHAR(50)  NOT NULL,
    url        VARCHAR(2048) NOT NULL,
    created_at TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE INDEX idx_sno_social_links_sno ON sno_social_links (sno_id);

-- ────────────────────────────────────────────────────────────
-- SNO Memberships (User ↔ SNO many-to-many)
-- Diploma §2.2.6 ManageMembers, диаграмма состояний «Добавление студента»
-- ────────────────────────────────────────────────────────────
CREATE TABLE sno_memberships (
    id          UUID        PRIMARY KEY DEFAULT uuid_generate_v4(),
    sno_id      UUID        NOT NULL REFERENCES sno(id) ON DELETE CASCADE,
    user_id     UUID        NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    position    VARCHAR(50) NOT NULL DEFAULT 'member', -- chairman|deputy|secretary|member
    status      VARCHAR(20) NOT NULL DEFAULT 'pending', -- pending|approved|rejected
    reviewed_by UUID        REFERENCES users(id),
    joined_at   TIMESTAMPTZ, -- set when status → approved
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (sno_id, user_id) -- one membership per user per SNO
);

CREATE INDEX idx_sno_memberships_sno    ON sno_memberships (sno_id);
CREATE INDEX idx_sno_memberships_user   ON sno_memberships (user_id);
CREATE INDEX idx_sno_memberships_status ON sno_memberships (status);

-- ────────────────────────────────────────────────────────────
-- Events
-- Diploma §2.2.5 — 19 attributes (class Мероприятие)
--
-- REMOVED denormalized fields from diploma:
--   organizerName → JOIN users ON organizer_id
-- CHANGED from diploma:
--   startDateTime String → TIMESTAMPTZ (proper type)
--   tags Array<String> → event_tags junction table
-- ────────────────────────────────────────────────────────────
CREATE TABLE events (
    id                    UUID         PRIMARY KEY DEFAULT uuid_generate_v4(),
    title                 VARCHAR(500) NOT NULL,
    description           TEXT,
    start_date_time       TIMESTAMPTZ  NOT NULL,
    end_date_time         TIMESTAMPTZ  NOT NULL,
    location              VARCHAR(500),
    is_online             BOOLEAN      NOT NULL DEFAULT false,
    online_link           VARCHAR(2048),
    organizer_id          UUID         NOT NULL REFERENCES users(id),
    sno_id                UUID         NOT NULL REFERENCES sno(id),
    category_id           INT          REFERENCES event_categories(id),
    event_type            VARCHAR(20)  NOT NULL DEFAULT 'open', -- open|closed|internal
    status                VARCHAR(20)  NOT NULL DEFAULT 'planned', -- planned|in_progress|completed|cancelled
    approval_status       VARCHAR(20)  NOT NULL DEFAULT 'pending', -- pending|approved|rejected
    is_archived           BOOLEAN      NOT NULL DEFAULT false,
    registration_deadline TIMESTAMPTZ,
    banner_image_url      VARCHAR(2048),
    approved_by           UUID         REFERENCES users(id),
    created_at            TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at            TIMESTAMPTZ  NOT NULL DEFAULT now(),
    -- Constraints
    CONSTRAINT chk_event_dates CHECK (end_date_time > start_date_time),
    CONSTRAINT chk_event_deadline CHECK (
        registration_deadline IS NULL OR registration_deadline <= start_date_time
    ),
    CONSTRAINT chk_online_link CHECK (
        (is_online = false) OR (is_online = true AND online_link IS NOT NULL)
    )
);

CREATE INDEX idx_events_start       ON events (start_date_time);
CREATE INDEX idx_events_sno         ON events (sno_id);
CREATE INDEX idx_events_organizer   ON events (organizer_id);
CREATE INDEX idx_events_approval    ON events (approval_status);
CREATE INDEX idx_events_status      ON events (status);
CREATE INDEX idx_events_archived    ON events (is_archived);
-- Composite for home feed query: approved + not archived + ordered by date
CREATE INDEX idx_events_feed        ON events (approval_status, is_archived, start_date_time DESC)
    WHERE approval_status = 'approved' AND is_archived = false;

-- Full-text search on title + description (FR-12: Поиск мероприятий)
CREATE INDEX idx_events_fts ON events
    USING gin (to_tsvector('russian', coalesce(title,'') || ' ' || coalesce(description,'')));

-- ────────────────────────────────────────────────────────────
-- Event tags (junction)
-- ────────────────────────────────────────────────────────────
CREATE TABLE event_tags (
    event_id UUID NOT NULL REFERENCES events(id) ON DELETE CASCADE,
    tag_id   INT  NOT NULL REFERENCES tags(id)   ON DELETE CASCADE,
    PRIMARY KEY (event_id, tag_id)
);

CREATE INDEX idx_event_tags_tag ON event_tags (tag_id);

-- ────────────────────────────────────────────────────────────
-- Event applications (registration for events)
-- Diploma §3.3 — applicationData
--
-- REMOVED denormalized field from diploma:
--   userName → JOIN users ON user_id
-- ────────────────────────────────────────────────────────────
CREATE TABLE event_applications (
    id          UUID        PRIMARY KEY DEFAULT uuid_generate_v4(),
    user_id     UUID        NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    event_id    UUID        NOT NULL REFERENCES events(id) ON DELETE CASCADE,
    contact_info VARCHAR(500), -- [PII] optional extra contact
    status      VARCHAR(20) NOT NULL DEFAULT 'pending', -- pending|approved|rejected
    reviewed_by UUID        REFERENCES users(id),
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (user_id, event_id) -- one application per user per event
);

CREATE INDEX idx_event_applications_event  ON event_applications (event_id);
CREATE INDEX idx_event_applications_user   ON event_applications (user_id);
CREATE INDEX idx_event_applications_status ON event_applications (status);

-- ────────────────────────────────────────────────────────────
-- Notifications
-- Diploma §2.1 component diagram (FCM), §3.3
-- ────────────────────────────────────────────────────────────
CREATE TABLE notifications (
    id         UUID        PRIMARY KEY DEFAULT uuid_generate_v4(),
    user_id    UUID        NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    type       VARCHAR(50) NOT NULL, -- event_new|application_status|membership_status|system
    title      VARCHAR(500) NOT NULL,
    body       TEXT,
    payload    JSONB,      -- deep-link data: {"event_id":"...","screen":"event_detail"}
    is_read    BOOLEAN     NOT NULL DEFAULT false,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX idx_notifications_user    ON notifications (user_id);
CREATE INDEX idx_notifications_unread  ON notifications (user_id, is_read) WHERE is_read = false;
CREATE INDEX idx_notifications_created ON notifications (created_at DESC);

-- ────────────────────────────────────────────────────────────
-- Audit log (security / compliance)
-- ────────────────────────────────────────────────────────────
CREATE TABLE audit_log (
    id          BIGSERIAL    PRIMARY KEY,
    actor_id    UUID         REFERENCES users(id),
    action      VARCHAR(50)  NOT NULL, -- create|update|delete|login|logout|role_change
    entity_type VARCHAR(50)  NOT NULL, -- user|event|sno|application|membership
    entity_id   UUID,
    diff        JSONB,       -- {"before":{...},"after":{...}}
    ip_address  INET,        -- [PII]
    user_agent  VARCHAR(500),
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE INDEX idx_audit_log_actor   ON audit_log (actor_id);
CREATE INDEX idx_audit_log_entity  ON audit_log (entity_type, entity_id);
CREATE INDEX idx_audit_log_created ON audit_log (created_at DESC);

-- ────────────────────────────────────────────────────────────
-- Auto-update updated_at trigger
-- ────────────────────────────────────────────────────────────
CREATE OR REPLACE FUNCTION trigger_set_updated_at()
RETURNS TRIGGER AS $$
BEGIN
    NEW.updated_at = now();
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_users_updated_at
    BEFORE UPDATE ON users FOR EACH ROW EXECUTE FUNCTION trigger_set_updated_at();

CREATE TRIGGER trg_sno_updated_at
    BEFORE UPDATE ON sno FOR EACH ROW EXECUTE FUNCTION trigger_set_updated_at();

CREATE TRIGGER trg_sno_memberships_updated_at
    BEFORE UPDATE ON sno_memberships FOR EACH ROW EXECUTE FUNCTION trigger_set_updated_at();

CREATE TRIGGER trg_events_updated_at
    BEFORE UPDATE ON events FOR EACH ROW EXECUTE FUNCTION trigger_set_updated_at();

CREATE TRIGGER trg_event_applications_updated_at
    BEFORE UPDATE ON event_applications FOR EACH ROW EXECUTE FUNCTION trigger_set_updated_at();

COMMIT;
