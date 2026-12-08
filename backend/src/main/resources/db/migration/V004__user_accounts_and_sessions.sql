CREATE TABLE app_user (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    username varchar(64) NOT NULL UNIQUE,
    password_hash varchar(100) NOT NULL,
    enabled boolean NOT NULL DEFAULT true,
    auth_version bigint NOT NULL DEFAULT 1 CHECK (auth_version > 0)
);

CREATE TABLE app_role (
    id smallint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    code varchar(32) NOT NULL UNIQUE CHECK (code IN ('ADMIN', 'ANALYST'))
);

INSERT INTO app_role (code) VALUES ('ADMIN'), ('ANALYST');

CREATE TABLE app_user_role (
    user_id uuid NOT NULL REFERENCES app_user(id) ON DELETE CASCADE,
    role_id smallint NOT NULL REFERENCES app_role(id),
    PRIMARY KEY (user_id, role_id)
);

CREATE FUNCTION increment_auth_version_on_account_change() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
    IF NEW.enabled IS DISTINCT FROM OLD.enabled OR NEW.password_hash IS DISTINCT FROM OLD.password_hash THEN
        NEW.auth_version := OLD.auth_version + 1;
    END IF;
    RETURN NEW;
END;
$$;

CREATE TRIGGER app_user_auth_version_on_change
    BEFORE UPDATE OF enabled, password_hash ON app_user
    FOR EACH ROW EXECUTE FUNCTION increment_auth_version_on_account_change();

CREATE FUNCTION increment_auth_version_on_role_change() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
    IF TG_OP = 'INSERT' THEN
        UPDATE app_user SET auth_version = auth_version + 1 WHERE id = NEW.user_id;
    ELSIF TG_OP = 'DELETE' THEN
        UPDATE app_user SET auth_version = auth_version + 1 WHERE id = OLD.user_id;
    ELSIF NEW IS DISTINCT FROM OLD THEN
        UPDATE app_user SET auth_version = auth_version + 1 WHERE id IN (OLD.user_id, NEW.user_id);
    END IF;
    RETURN NULL;
END;
$$;

CREATE TRIGGER app_user_auth_version_on_role_change
    AFTER INSERT OR UPDATE OR DELETE ON app_user_role
    FOR EACH ROW EXECUTE FUNCTION increment_auth_version_on_role_change();

CREATE TABLE spring_session (
    primary_id char(36) PRIMARY KEY,
    session_id char(36) NOT NULL UNIQUE,
    creation_time bigint NOT NULL,
    last_access_time bigint NOT NULL,
    max_inactive_interval integer NOT NULL,
    expiry_time bigint NOT NULL,
    principal_name varchar(100)
);

CREATE INDEX spring_session_expiry_idx ON spring_session (expiry_time);
CREATE INDEX spring_session_principal_idx ON spring_session (principal_name);

CREATE TABLE spring_session_attributes (
    session_primary_id char(36) NOT NULL REFERENCES spring_session (primary_id) ON DELETE CASCADE,
    attribute_name varchar(200) NOT NULL,
    attribute_bytes bytea NOT NULL,
    PRIMARY KEY (session_primary_id, attribute_name)
);
