ALTER TABLE login_sessions ADD COLUMN user_id bigint;

UPDATE login_sessions AS session
SET user_id = users.id
FROM users
WHERE session.account_id = users.public_id;

ALTER TABLE login_sessions
    ALTER COLUMN user_id SET NOT NULL,
    ADD FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    DROP COLUMN account_id;

CREATE INDEX login_sessions_user_id_idx ON login_sessions(user_id);

ALTER TABLE users DROP COLUMN public_id;
