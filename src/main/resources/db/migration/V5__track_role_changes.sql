-- Admins may edit user_roles directly. Keep a retryable signal in the same transaction.
ALTER TABLE users ADD COLUMN roles_changed boolean NOT NULL DEFAULT false;
CREATE INDEX users_roles_changed_idx ON users(id) WHERE roles_changed;

CREATE FUNCTION mark_roles_changed() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF TG_OP <> 'DELETE' THEN
        UPDATE users SET roles_changed = true WHERE id = NEW.user_id;
    END IF;
    IF TG_OP = 'DELETE' OR (TG_OP = 'UPDATE' AND OLD.user_id <> NEW.user_id) THEN
        UPDATE users SET roles_changed = true WHERE id = OLD.user_id;
    END IF;
    RETURN NULL;
END;
$$;

CREATE TRIGGER user_role_change
AFTER INSERT OR UPDATE OR DELETE ON user_roles
FOR EACH ROW EXECUTE FUNCTION mark_roles_changed();
