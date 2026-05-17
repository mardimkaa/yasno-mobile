-- V6: configurable registration fields for events
-- Adds registration_fields JSON column to events table
-- Adds passport_data and snils columns to event_applications

ALTER TABLE events
    ADD COLUMN registration_fields TEXT NOT NULL DEFAULT '[]';

ALTER TABLE event_applications
    ADD COLUMN passport_data TEXT,
    ADD COLUMN snils VARCHAR(14);
