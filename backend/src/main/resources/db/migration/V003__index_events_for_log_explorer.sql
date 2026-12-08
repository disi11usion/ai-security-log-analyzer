CREATE INDEX security_event_time_id_idx
    ON security_event (event_time DESC, id DESC);
