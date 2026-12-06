BEGIN;

ALTER TABLE users
  ADD COLUMN IF NOT EXISTS username text,
  ADD COLUMN IF NOT EXISTS username_normalized text,
  ADD COLUMN IF NOT EXISTS password_hash text,
  ADD COLUMN IF NOT EXISTS role text NOT NULL DEFAULT 'USER',
  ADD COLUMN IF NOT EXISTS last_login_at timestamptz;

DO $$
BEGIN
  IF NOT EXISTS (
    SELECT 1 FROM pg_constraint WHERE conname = 'ck_users_role'
  ) THEN
    ALTER TABLE users
      ADD CONSTRAINT ck_users_role CHECK (role IN ('USER', 'ADMIN'));
  END IF;
END
$$;

CREATE UNIQUE INDEX IF NOT EXISTS uq_users_username_normalized
  ON users (username_normalized)
  WHERE username_normalized IS NOT NULL;

CREATE TABLE IF NOT EXISTS user_sessions (
  id text PRIMARY KEY,
  user_id text NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  token_hash char(64) NOT NULL,
  created_at timestamptz NOT NULL DEFAULT now(),
  revoked_at timestamptz,
  revocation_reason text,
  CONSTRAINT ck_user_sessions_id_prefix CHECK (id LIKE 'ses\_%' ESCAPE '\'),
  CONSTRAINT ck_user_sessions_token_hash CHECK (token_hash ~ '^[0-9a-f]{64}$'),
  CONSTRAINT ck_user_sessions_revocation_reason CHECK (
    revocation_reason IS NULL OR
    revocation_reason IN ('REPLACED', 'LOGGED_OUT', 'INVALID')
  ),
  CONSTRAINT ck_user_sessions_revocation_time CHECK (
    (revoked_at IS NULL AND revocation_reason IS NULL) OR
    (revoked_at IS NOT NULL AND revocation_reason IS NOT NULL)
  ),
  CONSTRAINT uq_user_sessions_token_hash UNIQUE (token_hash)
);

CREATE UNIQUE INDEX IF NOT EXISTS uq_user_sessions_active
  ON user_sessions (user_id)
  WHERE revoked_at IS NULL;

CREATE INDEX IF NOT EXISTS idx_user_sessions_user_created
  ON user_sessions (user_id, created_at DESC);

CREATE TABLE IF NOT EXISTS exploration_centers (
  id text PRIMARY KEY,
  user_id text NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  client_id text NOT NULL,
  latitude double precision NOT NULL,
  longitude double precision NOT NULL,
  accuracy_meters double precision NOT NULL,
  observed_at timestamptz NOT NULL,
  sync_seq bigint GENERATED ALWAYS AS IDENTITY UNIQUE NOT NULL,
  created_at timestamptz NOT NULL DEFAULT now(),
  CONSTRAINT ck_exploration_centers_id_prefix CHECK (id LIKE 'expc\_%' ESCAPE '\'),
  CONSTRAINT ck_exploration_centers_client_id CHECK (client_id LIKE 'exp\_%' ESCAPE '\'),
  CONSTRAINT ck_exploration_centers_latitude CHECK (latitude BETWEEN -90 AND 90),
  CONSTRAINT ck_exploration_centers_longitude CHECK (longitude BETWEEN -180 AND 180),
  CONSTRAINT ck_exploration_centers_accuracy CHECK (
    accuracy_meters >= 0 AND accuracy_meters <= 50
  ),
  CONSTRAINT uq_exploration_centers_user_client UNIQUE (user_id, client_id)
);

CREATE INDEX IF NOT EXISTS idx_exploration_centers_user_sync
  ON exploration_centers (user_id, sync_seq);

CREATE OR REPLACE FUNCTION register_account(
  p_user_id text,
  p_username text,
  p_username_normalized text,
  p_password_hash text,
  p_session_id text,
  p_token_hash text
)
RETURNS jsonb
LANGUAGE plpgsql
AS $$
DECLARE
  v_issued_at timestamptz := now();
BEGIN
  INSERT INTO users (
    id,
    display_name,
    username,
    username_normalized,
    password_hash,
    role,
    last_login_at
  ) VALUES (
    p_user_id,
    p_username,
    p_username,
    p_username_normalized,
    p_password_hash,
    'USER',
    v_issued_at
  );

  INSERT INTO user_sessions (
    id,
    user_id,
    token_hash,
    created_at
  ) VALUES (
    p_session_id,
    p_user_id,
    p_token_hash,
    v_issued_at
  );

  RETURN jsonb_build_object(
    'user', jsonb_build_object(
      'id', p_user_id,
      'username', p_username,
      'role', 'USER'
    ),
    'session', jsonb_build_object(
      'id', p_session_id,
      'issuedAt', v_issued_at
    )
  );
END;
$$;

CREATE OR REPLACE FUNCTION replace_account_session(
  p_user_id text,
  p_session_id text,
  p_token_hash text
)
RETURNS jsonb
LANGUAGE plpgsql
AS $$
DECLARE
  v_issued_at timestamptz := now();
BEGIN
  PERFORM 1
  FROM users
  WHERE id = p_user_id
  FOR UPDATE;

  IF NOT FOUND THEN
    RAISE EXCEPTION 'ACCOUNT_NOT_FOUND';
  END IF;

  UPDATE user_sessions
  SET
    revoked_at = v_issued_at,
    revocation_reason = 'REPLACED'
  WHERE user_id = p_user_id
    AND revoked_at IS NULL;

  INSERT INTO user_sessions (
    id,
    user_id,
    token_hash,
    created_at
  ) VALUES (
    p_session_id,
    p_user_id,
    p_token_hash,
    v_issued_at
  );

  UPDATE users
  SET last_login_at = v_issued_at
  WHERE id = p_user_id;

  RETURN jsonb_build_object(
    'session', jsonb_build_object(
      'id', p_session_id,
      'issuedAt', v_issued_at
    )
  );
END;
$$;

CREATE OR REPLACE FUNCTION logout_account_session(
  p_token_hash text
)
RETURNS jsonb
LANGUAGE plpgsql
AS $$
DECLARE
  v_session user_sessions%ROWTYPE;
BEGIN
  SELECT *
  INTO v_session
  FROM user_sessions
  WHERE token_hash = p_token_hash
  FOR UPDATE;

  IF NOT FOUND THEN
    RETURN jsonb_build_object('status', 'INVALID');
  END IF;

  IF v_session.revoked_at IS NULL THEN
    UPDATE user_sessions
    SET
      revoked_at = now(),
      revocation_reason = 'LOGGED_OUT'
    WHERE id = v_session.id;
    RETURN jsonb_build_object('status', 'ACTIVE');
  END IF;

  IF v_session.revocation_reason = 'LOGGED_OUT' THEN
    RETURN jsonb_build_object('status', 'LOGGED_OUT');
  END IF;

  IF v_session.revocation_reason = 'REPLACED' THEN
    RETURN jsonb_build_object('status', 'REPLACED');
  END IF;

  RETURN jsonb_build_object('status', 'INVALID');
END;
$$;

COMMIT;
