-- Pre-Redis logins are never accepted by the Redis validator.
-- Preserve existing rows for a deliberate rollback without keeping an active SQL session store.
DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM login_sessions) THEN
        ALTER TABLE login_sessions RENAME TO retired_login_sessions;
    ELSE
        DROP TABLE login_sessions;
    END IF;
END $$;
