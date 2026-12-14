INSERT INTO alert_analysis(alert_id, trigger_kind, policy_version, group_id, group_revision, request_key,
                           evidence_snapshot,evidence_fingerprint,model_version,prompt_version)
VALUES (:primary,'AUTO',:version,:primary,:revision,gen_random_uuid(),
        CAST(:snapshot AS jsonb),:fingerprint,:model,:prompt)
ON CONFLICT (group_id,group_revision,model_version,prompt_version) WHERE trigger_kind='AUTO' DO NOTHING
RETURNING id
