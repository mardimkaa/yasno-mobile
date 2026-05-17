ALTER TABLE event_applications
    ADD COLUMN full_name VARCHAR(255),
    ADD COLUMN university_id VARCHAR(36),
    ADD COLUMN university_name VARCHAR(255),
    ADD COLUMN group_or_course VARCHAR(120),
    ADD COLUMN email VARCHAR(255),
    ADD COLUMN contact VARCHAR(120),
    ADD COLUMN sno_id VARCHAR(36),
    ADD COLUMN comment TEXT,
    ADD COLUMN personal_data_consent BOOLEAN NOT NULL DEFAULT FALSE;
