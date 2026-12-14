-- Call only after serializing admissions in a separate statement.
WITH totals AS (
    SELECT count(*) FILTER (WHERE admitted_at>statement_timestamp()-interval '1 minute') AS recent,
        count(*) FILTER (WHERE admitted_at>statement_timestamp()-interval '1 minute'
                        AND actor_id IS NOT DISTINCT FROM CAST(:actor AS uuid)) AS subject_recent,
        count(*) FILTER (WHERE admitted_at>=date_trunc('day',statement_timestamp(),'UTC')) AS today,
        count(*) FILTER (WHERE admitted_at>=date_trunc('day',statement_timestamp(),'UTC')
                        AND actor_id IS NULL) AS automated,
        count(*) FILTER (WHERE admitted_at>=date_trunc('month',statement_timestamp(),'UTC')) AS monthly
    FROM analysis_admission WHERE admitted_at>=least(date_trunc('month',statement_timestamp(),'UTC'),
        statement_timestamp()-interval '1 minute')
)
SELECT CASE WHEN recent>=120 OR subject_recent>=:rate THEN 'RATE_LIMITED'
            WHEN today>=20000 OR monthly>=200000 OR (:automatic AND automated>=:daily) THEN 'BUDGET_DENIED'
            ELSE 'ALLOWED' END FROM totals
