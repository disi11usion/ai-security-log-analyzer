SELECT u.id, u.username, u.password_hash, u.enabled, u.auth_version,
       ARRAY(SELECT r.code
             FROM app_user_role ur JOIN app_role r ON r.id = ur.role_id
             WHERE ur.user_id = u.id ORDER BY r.code) AS roles
FROM app_user u
WHERE u.username = :username
