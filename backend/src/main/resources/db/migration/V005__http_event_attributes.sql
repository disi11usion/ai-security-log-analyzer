ALTER TABLE security_event
    ADD COLUMN http_method varchar(32),
    ADD COLUMN request_path varchar(256),
    ADD COLUMN http_status smallint,
    ADD CONSTRAINT security_event_http_fields_check CHECK (
        (event_type = 'HTTP_REQUEST'
            AND http_method IS NOT NULL AND request_path IS NOT NULL
            AND http_status IS NOT NULL AND http_status BETWEEN 100 AND 599)
        OR (event_type <> 'HTTP_REQUEST'
            AND http_method IS NULL AND request_path IS NULL AND http_status IS NULL)
    );
