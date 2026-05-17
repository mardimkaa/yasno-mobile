CREATE EXTENSION IF NOT EXISTS "uuid-ossp";

CREATE TABLE users (
    id VARCHAR(36) PRIMARY KEY DEFAULT uuid_generate_v4()::text,
    email VARCHAR(255) NOT NULL UNIQUE,
    google_sub VARCHAR(255) UNIQUE,
    password_hash VARCHAR(255) NOT NULL,
    first_name VARCHAR(100) NOT NULL,
    last_name VARCHAR(100) NOT NULL,
    middle_name VARCHAR(100),
    role VARCHAR(20) NOT NULL DEFAULT 'student',
    university_id VARCHAR(36),
    profile_description TEXT,
    profile_image_url VARCHAR(500),
    social_links TEXT NOT NULL DEFAULT '[]',
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMP NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_users_email ON users(email);
CREATE UNIQUE INDEX idx_users_google_sub ON users(google_sub) WHERE google_sub IS NOT NULL;
CREATE INDEX idx_users_role ON users(role);

CREATE TABLE refresh_tokens (
    id VARCHAR(36) PRIMARY KEY DEFAULT uuid_generate_v4()::text,
    user_id VARCHAR(36) NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    token VARCHAR(500) NOT NULL UNIQUE,
    expires_at TIMESTAMP NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_refresh_tokens_user ON refresh_tokens(user_id);
CREATE INDEX idx_refresh_tokens_token ON refresh_tokens(token);

CREATE TABLE password_reset_tokens (
    id VARCHAR(36) PRIMARY KEY DEFAULT uuid_generate_v4()::text,
    user_id VARCHAR(36) NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    token_hash VARCHAR(128) NOT NULL UNIQUE,
    expires_at TIMESTAMP NOT NULL,
    consumed_at TIMESTAMP,
    requested_ip VARCHAR(255),
    requested_user_agent VARCHAR(1024),
    created_at TIMESTAMP NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_password_reset_tokens_user ON password_reset_tokens(user_id);
CREATE INDEX idx_password_reset_tokens_hash ON password_reset_tokens(token_hash);

CREATE TABLE universities (
    id VARCHAR(36) PRIMARY KEY DEFAULT uuid_generate_v4()::text,
    name VARCHAR(255) NOT NULL UNIQUE,
    city VARCHAR(120),
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    created_at TIMESTAMP NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_universities_name ON universities(name);
CREATE UNIQUE INDEX idx_universities_name_lower ON universities(LOWER(name));

CREATE TABLE snos (
    id VARCHAR(36) PRIMARY KEY DEFAULT uuid_generate_v4()::text,
    full_name VARCHAR(255) NOT NULL,
    description TEXT,
    university_id VARCHAR(36) NOT NULL,
    head_id VARCHAR(36) NOT NULL REFERENCES users(id),
    profile_image_url VARCHAR(500),
    social_links TEXT NOT NULL DEFAULT '[]',
    category VARCHAR(100),
    tags TEXT NOT NULL DEFAULT '[]',
    pinned_post_id VARCHAR(36),
    updated_at TIMESTAMP,
    created_at TIMESTAMP NOT NULL DEFAULT NOW()
);

CREATE TABLE sno_members (
    id VARCHAR(36) PRIMARY KEY DEFAULT uuid_generate_v4()::text,
    sno_id VARCHAR(36) NOT NULL REFERENCES snos(id) ON DELETE CASCADE,
    user_id VARCHAR(36) NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    position VARCHAR(20) NOT NULL DEFAULT 'member',
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    created_at TIMESTAMP NOT NULL DEFAULT NOW(),
    UNIQUE(sno_id, user_id)
);

CREATE INDEX idx_sno_members_sno ON sno_members(sno_id);
CREATE INDEX idx_sno_members_user ON sno_members(user_id);

CREATE TABLE sno_subscriptions (
    id VARCHAR(36) PRIMARY KEY,
    sno_id VARCHAR(36) NOT NULL REFERENCES snos(id),
    user_id VARCHAR(36) NOT NULL REFERENCES users(id),
    created_at TIMESTAMP NOT NULL,
    UNIQUE(sno_id, user_id)
);

CREATE INDEX sno_subscriptions_sno_id_created_at_idx ON sno_subscriptions(sno_id, created_at);
CREATE INDEX sno_subscriptions_user_id_created_at_idx ON sno_subscriptions(user_id, created_at);

CREATE TABLE events (
    id VARCHAR(36) PRIMARY KEY DEFAULT uuid_generate_v4()::text,
    title VARCHAR(255) NOT NULL,
    description TEXT,
    start_date_time TIMESTAMP NOT NULL,
    end_date_time TIMESTAMP NOT NULL,
    location VARCHAR(255),
    is_online BOOLEAN NOT NULL DEFAULT FALSE,
    online_link VARCHAR(500),
    organizer_id VARCHAR(36) NOT NULL REFERENCES users(id),
    sno_id VARCHAR(36) NOT NULL REFERENCES snos(id),
    category VARCHAR(100),
    tags TEXT NOT NULL DEFAULT '[]',
    event_type VARCHAR(20) NOT NULL DEFAULT 'OPEN',
    status VARCHAR(20) NOT NULL DEFAULT 'PLANNED',
    approval_status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    is_archived BOOLEAN NOT NULL DEFAULT FALSE,
    registration_deadline TIMESTAMP,
    banner_image_url VARCHAR(500),
    max_participants INTEGER NOT NULL DEFAULT 0,
    version INTEGER NOT NULL DEFAULT 1,
    responsibilities_version INTEGER NOT NULL DEFAULT 1,
    visibility VARCHAR(20) NOT NULL DEFAULT 'VISIBLE',
    hidden_at TIMESTAMP,
    hidden_by VARCHAR(36) REFERENCES users(id),
    hidden_reason VARCHAR(50),
    deleted_at TIMESTAMP,
    deleted_by VARCHAR(36) REFERENCES users(id),
    created_at TIMESTAMP NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMP NOT NULL DEFAULT NOW(),
    updated_by VARCHAR(36) REFERENCES users(id)
);

CREATE INDEX idx_events_sno ON events(sno_id);
CREATE INDEX idx_events_status ON events(status);
CREATE INDEX idx_events_start ON events(start_date_time DESC);

CREATE TABLE event_applications (
    id VARCHAR(36) PRIMARY KEY DEFAULT uuid_generate_v4()::text,
    user_id VARCHAR(36) NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    event_id VARCHAR(36) NOT NULL REFERENCES events(id) ON DELETE CASCADE,
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    created_at TIMESTAMP NOT NULL DEFAULT NOW(),
    UNIQUE(user_id, event_id)
);

CREATE INDEX idx_event_applications_event ON event_applications(event_id);
CREATE INDEX idx_event_applications_user ON event_applications(user_id);

CREATE TABLE event_responsibilities (
    id VARCHAR(36) PRIMARY KEY,
    event_id VARCHAR(36) NOT NULL REFERENCES events(id),
    sno_id VARCHAR(36) NOT NULL REFERENCES snos(id),
    user_id VARCHAR(36) NOT NULL REFERENCES users(id),
    contribution_order INTEGER NOT NULL,
    created_at TIMESTAMP NOT NULL,
    UNIQUE(event_id, user_id),
    UNIQUE(event_id, contribution_order)
);

CREATE TABLE event_responsibility_invites (
    id VARCHAR(36) PRIMARY KEY,
    event_id VARCHAR(36) NOT NULL REFERENCES events(id),
    sno_id VARCHAR(36) NOT NULL REFERENCES snos(id),
    inviter_user_id VARCHAR(36) NOT NULL REFERENCES users(id),
    invitee_user_id VARCHAR(36) NOT NULL REFERENCES users(id),
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    message TEXT,
    created_at TIMESTAMP NOT NULL,
    resolved_at TIMESTAMP
);

CREATE TABLE notifications (
    id VARCHAR(36) PRIMARY KEY DEFAULT uuid_generate_v4()::text,
    user_id VARCHAR(36) NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    type VARCHAR(30) NOT NULL DEFAULT 'system',
    title VARCHAR(200) NOT NULL,
    body TEXT,
    payload TEXT NOT NULL DEFAULT '{}',
    is_read BOOLEAN NOT NULL DEFAULT FALSE,
    read_at TIMESTAMP,
    target_type VARCHAR(30),
    target_id VARCHAR(36),
    actor_user_id VARCHAR(36) REFERENCES users(id),
    dedupe_key VARCHAR(255) UNIQUE,
    created_at TIMESTAMP NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_notifications_user ON notifications(user_id);
CREATE INDEX idx_notifications_unread ON notifications(user_id, is_read) WHERE NOT is_read;

CREATE TABLE posts (
    id VARCHAR(36) PRIMARY KEY,
    author_user_id VARCHAR(36) NOT NULL REFERENCES users(id),
    sno_id VARCHAR(36) REFERENCES snos(id),
    body TEXT NOT NULL,
    attached_event_id VARCHAR(36) REFERENCES events(id),
    repost_of_post_id VARCHAR(36) REFERENCES posts(id),
    visibility VARCHAR(20) NOT NULL DEFAULT 'VISIBLE',
    hidden_at TIMESTAMP,
    hidden_by VARCHAR(36) REFERENCES users(id),
    hidden_reason VARCHAR(50),
    deleted_at TIMESTAMP,
    deleted_by VARCHAR(36) REFERENCES users(id),
    version INTEGER NOT NULL DEFAULT 1,
    pinned_at TIMESTAMP,
    created_at TIMESTAMP NOT NULL,
    updated_at TIMESTAMP NOT NULL,
    updated_by VARCHAR(36) REFERENCES users(id)
);

CREATE INDEX posts_repost_of_post_id_idx ON posts(repost_of_post_id);

CREATE TABLE post_media (
    id VARCHAR(36) PRIMARY KEY,
    post_id VARCHAR(36) NOT NULL REFERENCES posts(id),
    url VARCHAR(1000) NOT NULL,
    mime_type VARCHAR(100) NOT NULL,
    sha256 VARCHAR(64),
    size_bytes BIGINT,
    width INTEGER,
    height INTEGER,
    sort_order INTEGER NOT NULL,
    created_at TIMESTAMP NOT NULL
);

CREATE INDEX post_media_post_id_sort_order_idx ON post_media(post_id, sort_order);

CREATE TABLE post_reactions (
    id VARCHAR(36) PRIMARY KEY,
    post_id VARCHAR(36) NOT NULL REFERENCES posts(id),
    user_id VARCHAR(36) NOT NULL REFERENCES users(id),
    type VARCHAR(30) NOT NULL,
    created_at TIMESTAMP NOT NULL,
    updated_at TIMESTAMP NOT NULL,
    UNIQUE(post_id, user_id)
);

CREATE INDEX post_reactions_post_id_type_idx ON post_reactions(post_id, type);

CREATE TABLE post_comments (
    id VARCHAR(36) PRIMARY KEY,
    post_id VARCHAR(36) NOT NULL REFERENCES posts(id),
    author_user_id VARCHAR(36) NOT NULL REFERENCES users(id),
    body TEXT NOT NULL,
    visibility VARCHAR(20) NOT NULL DEFAULT 'VISIBLE',
    version INTEGER NOT NULL DEFAULT 1,
    created_at TIMESTAMP NOT NULL,
    updated_at TIMESTAMP NOT NULL,
    deleted_at TIMESTAMP,
    deleted_by VARCHAR(36) REFERENCES users(id)
);

CREATE INDEX post_comments_post_id_created_at_id_idx ON post_comments(post_id, created_at, id);
CREATE INDEX post_comments_author_user_id_idx ON post_comments(author_user_id);

CREATE TABLE post_comment_reactions (
    id VARCHAR(36) PRIMARY KEY,
    comment_id VARCHAR(36) NOT NULL REFERENCES post_comments(id),
    user_id VARCHAR(36) NOT NULL REFERENCES users(id),
    type VARCHAR(30) NOT NULL,
    created_at TIMESTAMP NOT NULL,
    updated_at TIMESTAMP NOT NULL,
    UNIQUE(comment_id, user_id)
);

CREATE INDEX post_comment_reactions_comment_id_type_idx ON post_comment_reactions(comment_id, type);

CREATE TABLE feed_items (
    id VARCHAR(36) PRIMARY KEY,
    recipient_user_id VARCHAR(36) NOT NULL REFERENCES users(id),
    source_type VARCHAR(30) NOT NULL,
    source_id VARCHAR(36) NOT NULL,
    item_type VARCHAR(50) NOT NULL,
    target_type VARCHAR(30) NOT NULL,
    target_id VARCHAR(36) NOT NULL,
    actor_user_id VARCHAR(36) REFERENCES users(id),
    sno_id VARCHAR(36) REFERENCES snos(id),
    event_id VARCHAR(36) REFERENCES events(id),
    post_id VARCHAR(36) REFERENCES posts(id),
    summary TEXT NOT NULL,
    payload TEXT NOT NULL DEFAULT '{}',
    visibility VARCHAR(20) NOT NULL DEFAULT 'VISIBLE',
    created_at TIMESTAMP NOT NULL,
    rank_time TIMESTAMP NOT NULL,
    dedupe_key VARCHAR(255) NOT NULL,
    UNIQUE(recipient_user_id, dedupe_key)
);

CREATE INDEX feed_items_recipient_user_id_rank_time_id_idx ON feed_items(recipient_user_id, rank_time, id);
CREATE INDEX feed_items_target_type_target_id_idx ON feed_items(target_type, target_id);

CREATE TABLE activity_entries (
    id VARCHAR(36) PRIMARY KEY,
    scope_type VARCHAR(30) NOT NULL,
    scope_id VARCHAR(36) NOT NULL,
    actor_user_id VARCHAR(36) REFERENCES users(id),
    type VARCHAR(50) NOT NULL,
    target_type VARCHAR(30) NOT NULL,
    target_id VARCHAR(36) NOT NULL,
    visibility VARCHAR(20) NOT NULL DEFAULT 'PUBLIC',
    payload TEXT NOT NULL DEFAULT '{}',
    created_at TIMESTAMP NOT NULL
);

CREATE INDEX activity_entries_scope_type_scope_id_created_at_id_idx ON activity_entries(scope_type, scope_id, created_at, id);
CREATE INDEX activity_entries_target_type_target_id_idx ON activity_entries(target_type, target_id);

CREATE TABLE audit_entries (
    id VARCHAR(36) PRIMARY KEY,
    actor_user_id VARCHAR(36) REFERENCES users(id),
    action VARCHAR(80) NOT NULL,
    target_type VARCHAR(30) NOT NULL,
    target_id VARCHAR(36) NOT NULL,
    before_json TEXT,
    after_json TEXT,
    metadata_json TEXT NOT NULL DEFAULT '{}',
    created_at TIMESTAMP NOT NULL
);

CREATE INDEX audit_entries_target_type_target_id_created_at_idx ON audit_entries(target_type, target_id, created_at);
CREATE INDEX audit_entries_actor_user_id_created_at_idx ON audit_entries(actor_user_id, created_at);

CREATE TABLE chats (
    id VARCHAR(36) PRIMARY KEY,
    type VARCHAR(20) NOT NULL DEFAULT 'SNO',
    sno_id VARCHAR(36) REFERENCES snos(id) UNIQUE,
    direct_user_a_id VARCHAR(36) REFERENCES users(id),
    direct_user_b_id VARCHAR(36) REFERENCES users(id),
    title VARCHAR(255) NOT NULL,
    created_at TIMESTAMP NOT NULL,
    updated_at TIMESTAMP NOT NULL
);

CREATE UNIQUE INDEX chats_type_direct_pair_idx ON chats(type, direct_user_a_id, direct_user_b_id);
CREATE INDEX chats_type_updated_at_idx ON chats(type, updated_at);

CREATE TABLE chat_messages (
    id VARCHAR(36) PRIMARY KEY,
    chat_id VARCHAR(36) NOT NULL REFERENCES chats(id),
    author_user_id VARCHAR(36) NOT NULL REFERENCES users(id),
    body TEXT NOT NULL,
    client_message_id VARCHAR(80),
    version INTEGER NOT NULL DEFAULT 1,
    updated_at TIMESTAMP,
    visibility VARCHAR(20) NOT NULL DEFAULT 'VISIBLE',
    deleted_at TIMESTAMP,
    deleted_by VARCHAR(36) REFERENCES users(id),
    created_at TIMESTAMP NOT NULL
);

CREATE INDEX chat_messages_chat_id_created_at_id_idx ON chat_messages(chat_id, created_at, id);
CREATE UNIQUE INDEX chat_messages_chat_id_author_user_id_client_message_id_idx
    ON chat_messages(chat_id, author_user_id, client_message_id);
CREATE INDEX chat_messages_chat_id_visibility_idx ON chat_messages(chat_id, visibility);

CREATE TABLE chat_message_attachments (
    id VARCHAR(36) PRIMARY KEY,
    message_id VARCHAR(36) NOT NULL REFERENCES chat_messages(id),
    url VARCHAR(1000) NOT NULL,
    mime_type VARCHAR(100) NOT NULL,
    width INTEGER,
    height INTEGER,
    sort_order INTEGER NOT NULL,
    created_at TIMESTAMP NOT NULL
);

CREATE INDEX chat_message_attachments_message_id_sort_order_idx
    ON chat_message_attachments(message_id, sort_order);

CREATE TABLE chat_read_states (
    chat_id VARCHAR(36) NOT NULL REFERENCES chats(id),
    user_id VARCHAR(36) NOT NULL REFERENCES users(id),
    last_read_message_id VARCHAR(36) REFERENCES chat_messages(id),
    last_read_at TIMESTAMP,
    updated_at TIMESTAMP NOT NULL,
    PRIMARY KEY(chat_id, user_id)
);

CREATE TABLE chat_events (
    id VARCHAR(36) PRIMARY KEY,
    chat_id VARCHAR(36) NOT NULL REFERENCES chats(id),
    type VARCHAR(40) NOT NULL,
    actor_user_id VARCHAR(36) NOT NULL REFERENCES users(id),
    message_id VARCHAR(36) REFERENCES chat_messages(id),
    payload TEXT NOT NULL DEFAULT '{}',
    created_at TIMESTAMP NOT NULL
);

CREATE INDEX chat_events_chat_id_created_at_id_idx ON chat_events(chat_id, created_at, id);

CREATE TABLE moderation_cases (
    id VARCHAR(36) PRIMARY KEY,
    target_type VARCHAR(30) NOT NULL,
    target_id VARCHAR(36) NOT NULL,
    scope_type VARCHAR(30) NOT NULL,
    scope_id VARCHAR(36) NOT NULL,
    status VARCHAR(30) NOT NULL DEFAULT 'OPEN',
    reason VARCHAR(50) NOT NULL,
    created_by VARCHAR(36) NOT NULL REFERENCES users(id),
    version INTEGER NOT NULL DEFAULT 1,
    created_at TIMESTAMP NOT NULL,
    updated_at TIMESTAMP NOT NULL,
    closed_at TIMESTAMP
);

CREATE INDEX moderation_cases_target_type_target_id_idx ON moderation_cases(target_type, target_id);
CREATE INDEX moderation_cases_scope_type_scope_id_status_idx ON moderation_cases(scope_type, scope_id, status);

CREATE TABLE uploaded_images (
    id VARCHAR(36) PRIMARY KEY,
    sha256 VARCHAR(64) NOT NULL UNIQUE,
    url VARCHAR(1000) NOT NULL,
    mime_type VARCHAR(100) NOT NULL,
    size_bytes BIGINT NOT NULL,
    width INTEGER,
    height INTEGER,
    created_by_user_id VARCHAR(36) REFERENCES users(id),
    created_at TIMESTAMP NOT NULL,
    last_used_at TIMESTAMP NOT NULL
);

CREATE TABLE moderation_actions (
    id VARCHAR(36) PRIMARY KEY,
    case_id VARCHAR(36) NOT NULL REFERENCES moderation_cases(id),
    actor_user_id VARCHAR(36) NOT NULL REFERENCES users(id),
    action_type VARCHAR(50) NOT NULL,
    reason VARCHAR(50),
    comment TEXT,
    created_at TIMESTAMP NOT NULL
);

CREATE INDEX moderation_actions_case_id_created_at_idx ON moderation_actions(case_id, created_at);
