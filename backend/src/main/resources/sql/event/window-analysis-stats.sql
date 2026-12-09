)
SELECT count(*) AS observed_count, min(event_time) AS first_event, max(event_time) AS last_event,
       ARRAY(SELECT minute::text || '=' || count(*) FROM scoped GROUP BY minute ORDER BY minute) AS minute_counts,
       ARRAY(SELECT http_status::text || '=' || count(*) FROM scoped WHERE http_status IS NOT NULL
             GROUP BY http_status ORDER BY http_status) AS status_counts,
       ARRAY(SELECT http_method || '=' || count(*) FROM scoped WHERE http_method IS NOT NULL
             GROUP BY http_method ORDER BY http_method) AS method_counts
FROM scoped
