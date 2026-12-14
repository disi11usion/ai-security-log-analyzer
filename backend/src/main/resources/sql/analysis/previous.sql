SELECT a.group_revision,a.model_version,a.prompt_version,
       a.created_at + :cooldown * interval '1 second' AS eligible_at,
       a.created_at + :cooldown * interval '1 second' > clock_timestamp() AS cooling,
       m.alert_id,m.hit_count
FROM (SELECT * FROM alert_analysis WHERE group_id=:primary
      ORDER BY created_at DESC,id DESC LIMIT 1) a
JOIN analysis_member m ON m.analysis_id=a.id
