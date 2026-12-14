SELECT a.*, (SELECT count(*) FROM analysis_member m WHERE m.analysis_id=a.id) AS member_count
FROM alert_analysis a WHERE a.id=:id
