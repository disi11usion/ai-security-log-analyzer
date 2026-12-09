WITH scoped AS (
    SELECT e.id, e.event_time, e.http_method, e.http_status,
           floor(extract(epoch FROM (e.event_time - :windowStart)) / 60)::integer AS minute
