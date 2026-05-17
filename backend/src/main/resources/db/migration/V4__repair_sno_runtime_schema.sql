ALTER TABLE snos
    ADD COLUMN IF NOT EXISTS profile_image_url VARCHAR(500),
    ADD COLUMN IF NOT EXISTS social_links TEXT NOT NULL DEFAULT '[]',
    ADD COLUMN IF NOT EXISTS category VARCHAR(100),
    ADD COLUMN IF NOT EXISTS tags TEXT NOT NULL DEFAULT '[]',
    ADD COLUMN IF NOT EXISTS pinned_post_id VARCHAR(36),
    ADD COLUMN IF NOT EXISTS updated_at TIMESTAMP;

CREATE TABLE IF NOT EXISTS sno_subscriptions (
    id VARCHAR(36) PRIMARY KEY DEFAULT uuid_generate_v4()::text,
    sno_id VARCHAR(36) NOT NULL REFERENCES snos(id) ON DELETE CASCADE,
    user_id VARCHAR(36) NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    created_at TIMESTAMP NOT NULL DEFAULT NOW(),
    UNIQUE (sno_id, user_id)
);

CREATE INDEX IF NOT EXISTS sno_subscriptions_sno_id_created_at_idx
    ON sno_subscriptions(sno_id, created_at);

CREATE INDEX IF NOT EXISTS sno_subscriptions_user_id_created_at_idx
    ON sno_subscriptions(user_id, created_at);

ALTER TABLE events
    ADD COLUMN IF NOT EXISTS approval_status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    ADD COLUMN IF NOT EXISTS visibility VARCHAR(20) NOT NULL DEFAULT 'VISIBLE',
    ADD COLUMN IF NOT EXISTS deleted_at TIMESTAMP;
