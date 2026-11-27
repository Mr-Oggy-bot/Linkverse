CREATE SEQUENCE short_code_seq START 100000;
CREATE TABLE app_users (
 id UUID PRIMARY KEY, email VARCHAR(254) NOT NULL UNIQUE,
 password_hash VARCHAR(100) NOT NULL, display_name VARCHAR(80) NOT NULL,
 timezone VARCHAR(60) NOT NULL DEFAULT 'UTC', created_at TIMESTAMPTZ NOT NULL
);
CREATE TABLE auth_sessions (
 token_hash VARCHAR(64) PRIMARY KEY, user_id UUID NOT NULL REFERENCES app_users(id) ON DELETE CASCADE,
 expires_at TIMESTAMPTZ NOT NULL
);
CREATE INDEX sessions_expiry_idx ON auth_sessions(expires_at);
CREATE TABLE links (
 id UUID PRIMARY KEY, owner_id UUID NOT NULL REFERENCES app_users(id) ON DELETE CASCADE,
 code VARCHAR(40) NOT NULL UNIQUE, target_url VARCHAR(2048) NOT NULL,
 title VARCHAR(120) NOT NULL, category VARCHAR(60) NOT NULL,
 android_url VARCHAR(2048), ios_url VARCHAR(2048), password_hash VARCHAR(100),
 active BOOLEAN NOT NULL, one_time BOOLEAN NOT NULL, consumed_at TIMESTAMPTZ,
 expires_at TIMESTAMPTZ, created_at TIMESTAMPTZ NOT NULL, updated_at TIMESTAMPTZ NOT NULL,
 algorithm VARCHAR(20) NOT NULL, synthetic BOOLEAN NOT NULL DEFAULT FALSE, version BIGINT NOT NULL DEFAULT 0
);
CREATE INDEX links_owner_created_idx ON links(owner_id,created_at DESC);
CREATE TABLE link_tags (link_id UUID NOT NULL REFERENCES links(id) ON DELETE CASCADE, tag VARCHAR(40) NOT NULL, PRIMARY KEY(link_id,tag));
CREATE TABLE clicks (
 id UUID PRIMARY KEY, link_id UUID NOT NULL REFERENCES links(id) ON DELETE CASCADE,
 clicked_at TIMESTAMPTZ NOT NULL, device VARCHAR(20) NOT NULL,
 browser VARCHAR(30) NOT NULL, referrer VARCHAR(255) NOT NULL,
 country VARCHAR(80) NOT NULL, latency_nanos BIGINT NOT NULL,
 cache_hit BOOLEAN NOT NULL, synthetic BOOLEAN NOT NULL
);
CREATE INDEX clicks_link_time_idx ON clicks(link_id,clicked_at);
CREATE TABLE benchmark_runs (
 id UUID PRIMARY KEY, owner_id UUID NOT NULL REFERENCES app_users(id) ON DELETE CASCADE,
 status VARCHAR(20) NOT NULL, created_at TIMESTAMPTZ NOT NULL,
 completed_at TIMESTAMPTZ, result_json TEXT, error VARCHAR(255)
);
