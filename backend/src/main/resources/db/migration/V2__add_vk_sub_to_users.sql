ALTER TABLE users
    ADD COLUMN IF NOT EXISTS vk_sub VARCHAR(255);

CREATE UNIQUE INDEX IF NOT EXISTS idx_users_vk_sub
    ON users(vk_sub)
    WHERE vk_sub IS NOT NULL;
