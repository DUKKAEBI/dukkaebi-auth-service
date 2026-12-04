CREATE TABLE accounts (
    id uuid PRIMARY KEY,
    login_id varchar(20) NOT NULL UNIQUE,
    nickname varchar(48) NOT NULL UNIQUE,
    email varchar(254) NOT NULL UNIQUE,
    password_hash text NOT NULL,
    role varchar(16) NOT NULL CHECK (role IN ('MEMBER', 'ADMIN')),
    consent_at timestamptz NOT NULL,
    reset_digest varchar(64) UNIQUE,
    reset_until timestamptz
);

CREATE TABLE login_sessions (
    id uuid PRIMARY KEY,
    account_id uuid NOT NULL REFERENCES accounts(id) ON DELETE CASCADE,
    refresh_digest varchar(64) NOT NULL UNIQUE,
    expires_at timestamptz NOT NULL
);
CREATE INDEX login_sessions_account ON login_sessions(account_id);

CREATE TABLE email_challenges (
    email varchar(254) PRIMARY KEY,
    code_digest varchar(64),
    proof_digest varchar(64),
    expires_at timestamptz NOT NULL
);
