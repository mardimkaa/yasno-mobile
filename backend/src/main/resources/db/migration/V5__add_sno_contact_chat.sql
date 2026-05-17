-- Add contact_user_id to chats for SNO_CONTACT type (private user→SNO conversations)
ALTER TABLE chats ADD COLUMN contact_user_id VARCHAR(36) REFERENCES users(id);

-- Remove the single-column UNIQUE constraint on sno_id (one SNO → multiple SNO_CONTACT chats)
ALTER TABLE chats DROP CONSTRAINT IF EXISTS chats_sno_id_key;

-- Partial unique: exactly one GROUP chat per SNO
CREATE UNIQUE INDEX chats_sno_group_unique_idx ON chats(sno_id) WHERE type = 'SNO';

-- Partial unique: one private contact channel per user per SNO
CREATE UNIQUE INDEX chats_sno_contact_unique_idx ON chats(sno_id, contact_user_id) WHERE type = 'SNO_CONTACT';
