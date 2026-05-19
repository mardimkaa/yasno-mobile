-- V7: track whether the user can sign in with a real password and whether
-- their profile is fully filled in. Both flags are needed for OAuth flows:
-- "cannot unlink the last sign-in method" and "redirect to ProfileSetup
-- after Google/VK registration".
--
-- Backfill rules:
--   * has_password         — TRUE for every existing user. The previous
--     OAuth path stored a random BCrypt hash, but those users were created
--     during a phase that did not enforce a separate has_password flag.
--     Keeping them at TRUE avoids accidentally locking anyone out of their
--     account; new Google/VK-only registrations will set FALSE explicitly.
--   * profile_completed    — TRUE for users with first_name, last_name and
--     university_id all filled in. These users have already gone through
--     the registration flow with full data; no need to re-prompt them.
--     New OAuth-only registrations will set FALSE explicitly.

ALTER TABLE users
    ADD COLUMN IF NOT EXISTS has_password BOOLEAN NOT NULL DEFAULT TRUE;

ALTER TABLE users
    ADD COLUMN IF NOT EXISTS profile_completed BOOLEAN NOT NULL DEFAULT FALSE;

UPDATE users
SET profile_completed = TRUE
WHERE COALESCE(first_name, '') <> ''
  AND COALESCE(last_name, '') <> ''
  AND university_id IS NOT NULL;

-- Helpful index when filtering by users that still need to finish onboarding.
CREATE INDEX IF NOT EXISTS idx_users_profile_completed
    ON users(profile_completed);
