WITH usage AS (
    SELECT *, reserved_at>=date_trunc('day',statement_timestamp(),'UTC') AS today
    FROM analysis_cloud_call WHERE reserved_at>=date_trunc('month',statement_timestamp(),'UTC')
)
SELECT count(DISTINCT analysis_id) FILTER (WHERE today) AS used,
       coalesce(sum(reserved_neurons) FILTER (WHERE today),0) AS daily,
       coalesce(sum(reserved_neurons),0) AS monthly,
       coalesce(bool_or(today AND state IN ('EXHAUSTED','OVER_LIMIT')),false) AS blocked
FROM usage
