SELECT u.id FROM app_user u
WHERE u.id=? AND u.enabled AND u.auth_version=?
  AND EXISTS (SELECT FROM app_user_role ar JOIN app_role r ON r.id=ar.role_id
              WHERE ar.user_id=u.id AND (r.code='ADMIN' OR (NOT ? AND r.code='ANALYST')))
FOR SHARE
