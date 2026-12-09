), ranked AS (
    SELECT id, event_time, http_status,
           row_number() OVER (ORDER BY event_time, id) AS first_rank,
           row_number() OVER (ORDER BY event_time DESC, id DESC) AS last_rank,
           row_number() OVER (PARTITION BY minute, http_status / 100 ORDER BY event_time, id) AS stratum_rank
    FROM scoped
), selected AS (
    SELECT * FROM ranked
    ORDER BY CASE WHEN first_rank = 1 OR last_rank = 1 THEN 0 ELSE 1 END, stratum_rank, event_time, id
    LIMIT :size
)
SELECT id, event_time, http_status FROM selected ORDER BY event_time, id
