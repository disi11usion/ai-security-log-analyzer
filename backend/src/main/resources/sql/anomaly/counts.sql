SELECT count(*),count(*) FILTER (WHERE event_type='AUTH_FAILURE'),
       count(*) FILTER (WHERE event_type='HTTP_REQUEST'),
       count(*) FILTER (WHERE event_type='HTTP_REQUEST' AND http_status BETWEEN 400 AND 499)
FROM security_event WHERE source_id=? AND event_time>=? AND event_time<? AND detection_status='COUNTED'
