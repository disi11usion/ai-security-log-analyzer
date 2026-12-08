# Investigating repeated SSH authentication failures

Project playbook PLAYBOOK-SSH-001 · AI Security Log Analyzer · CC BY 4.0

## Purpose and threat context

Use this playbook to triage a burst of rejected SSH authentication attempts. Password guessing, password spraying and reuse of previously exposed credentials are different hypotheses. The ATT&CK Brute Force technique distinguishes them [STD-MITRE-001]. A frequency alert from this project provides a reason to investigate. It cannot establish the technique, operator or outcome.

## Project detection and evidence

`RULE-SSH-001` emits a HIGH alert when one `sourceKey` (configured log stream) and one normalized `sourceIp` have at least five stored `AUTH_FAILURE` events in a five-minute, UTC-aligned window. `windowStart` is inclusive, the end is exclusive, and `hitCount` is the current number of matching rows. A stored `AUTH_SUCCESS` does not contribute to the count. Failed public-key attempts also count. Treat HIGH as a project prioritization choice [PROJECT-RULES], [PROJECT-SSH], [PROJECT-EVIDENCE].

## Investigation workflow

1. Open **Alert Evidence**, record the source, IP, UTC interval and event IDs, and page through the matches. In **Log Explorer**, filter by the same source and IP. Inspect success and failure separately, including the adjacent windows.
2. Confirm the source maps to the expected host or collector. Compare the timestamp and import metadata with authorized host authentication and identity records. Preserve the distinction between the event time and the time an observer ingested it.
3. Check approved maintenance, bastion/NAT mappings and automation owners. A synthetic example is five failures from `192.0.2.44` after a backup credential rotation. An owner and a deployment record are stronger evidence for that explanation than the address or count alone.
4. Escalate for corroboration if an unexpected successful authentication, privileged operation or unauthorized change aligns with the failure burst. A success from the same IP could belong to a different user behind a shared gateway [STD-MITRE-002].

## Mitigation and limitations

Preserve bounded evidence and coordinate response with the service owner. Investigate automation failures before interrupting a shared access path. If accounts or sessions are credibly affected, follow the approved incident process for restriction, revocation or recovery [STD-NIST-002]. This application retains neither SSH usernames nor session identifiers, so it cannot establish account attribution. Text imports have no stable external event IDs. Reimported text and late arrivals can alter a historical count [PROJECT-SSH], [PROJECT-INGEST].

## References

Project source references verified at commit 764deeb14fbaad5f7025be271ce52e11de123dd0.

- [PROJECT-EVIDENCE — Evidence window, status predicate and consistent pagination](https://github.com/disi11usion/ai-security-log-analyzer/blob/764deeb14fbaad5f7025be271ce52e11de123dd0/backend/src/main/java/com/aisecurityloganalyzer/detection/repository/DetectionRepository.java)
- [PROJECT-INGEST — Transaction, window updates and input deduplication](https://github.com/disi11usion/ai-security-log-analyzer/blob/764deeb14fbaad5f7025be271ce52e11de123dd0/backend/src/main/java/com/aisecurityloganalyzer/demo/application/DemoIngestionService.java)
- [PROJECT-RULES — Detection rule thresholds and windows](https://github.com/disi11usion/ai-security-log-analyzer/blob/764deeb14fbaad5f7025be271ce52e11de123dd0/backend/src/main/java/com/aisecurityloganalyzer/detection/model/DetectionRule.java)
- [PROJECT-SSH — SSH log parser and retained fields](https://github.com/disi11usion/ai-security-log-analyzer/blob/764deeb14fbaad5f7025be271ce52e11de123dd0/backend/src/main/java/com/aisecurityloganalyzer/demo/ingestion/SshTextParser.java)
- [STD-MITRE-001 — MITRE ATT&CK T1110: Brute Force](https://attack.mitre.org/techniques/T1110/)
- [STD-MITRE-002 — MITRE ATT&CK T1078: Valid Accounts](https://attack.mitre.org/techniques/T1078/)
- [STD-NIST-002 — NIST SP 800-61 Rev. 3: Incident Response Recommendations and Considerations for Cybersecurity Risk Management](https://csrc.nist.gov/pubs/sp/800/61/r3/final)
