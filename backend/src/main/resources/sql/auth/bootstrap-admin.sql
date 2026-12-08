INSERT INTO app_user (username, password_hash)
VALUES (:username, :passwordHash)
ON CONFLICT (username) DO NOTHING
RETURNING id
