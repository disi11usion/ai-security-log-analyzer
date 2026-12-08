INSERT INTO app_user_role (user_id, role_id)
SELECT :userId, id FROM app_role WHERE code = 'ADMIN'
