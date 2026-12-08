SELECT EXISTS (
    SELECT 1 FROM app_user WHERE id = :id AND enabled AND auth_version = :version
)
