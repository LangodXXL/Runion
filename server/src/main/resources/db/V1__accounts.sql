CREATE TABLE app_user (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    username VARCHAR(64) NOT NULL UNIQUE,
    salt BYTEA NOT NULL,
    password_hash BYTEA NOT NULL
);

CREATE TABLE user_session (
    token_hash BYTEA PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES app_user(id),
    expires_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE contact (
    sender BIGINT NOT NULL REFERENCES app_user(id),
    recipient BIGINT NOT NULL REFERENCES app_user(id),
    accepted BOOLEAN NOT NULL DEFAULT FALSE,
    CHECK (sender <> recipient)
);
CREATE UNIQUE INDEX contact_pair ON contact (LEAST(sender, recipient), GREATEST(sender, recipient));
