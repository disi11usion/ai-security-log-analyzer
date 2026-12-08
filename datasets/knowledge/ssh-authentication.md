# Interpreting SSH authentication records

Project playbook PLAYBOOK-SSH-002 · AI Security Log Analyzer · CC BY 4.0

## Technical background

The SSH user authentication protocol defines separate password and public-key mechanisms. A public-key authentication exchange can involve checking whether a key is acceptable before submitting a signature. Protocol responses include success and failure, and method progression is distinct from subsequent user activity [STD-IETF-002, §§5–8]. Operational OpenSSH logs are another view of that process.

## Project data model

The text importer recognizes supported `sshd` password/public-key messages with `Failed` or `Accepted` outcomes. The normalized types are `AUTH_FAILURE` and `AUTH_SUCCESS`. Traditional syslog timestamps require a year and a time zone, with ambiguous daylight-saving transitions rejected; an ISO timestamp needs its own UTC offset. Stored event time is normalized for UTC comparison. The project does not retain the original message, method, user, target host string or source port as event fields [PROJECT-SSH], [PROJECT-MODEL].

## Evidence and workflow

1. Locate the alert in Alert Evidence. In Log Explorer, query `AUTH_FAILURE` and `AUTH_SUCCESS` for the same source and address around `windowStart`. Remember that an evidence list for the failure rule contains failures only.
2. Compare each normalized event with authorized target-host records using time, source and change context. Group protocol attempts using corroborating connection information if available; a sequence of adjacent rows is insufficient to identify one SSH connection.
3. Verify expected identity and credential lifecycle with authorized records. An approved client might offer an unacceptable key before the intended key, or a service could still have an outdated configuration after rotation. Record the distinction as a hypothesis until confirmed.
4. To evaluate suspected successful misuse, seek session or process audit records and expected administrative work. A successful authentication establishes neither the user's identity beyond the credential nor the commands subsequently run [STD-MITRE-002].

## Handling and limitations

Log successes and failures with appropriate privacy boundaries and verify that changes preserve coverage [STD-OWASP-001, Which events to log]. Keep sensitive identifiers in authorized systems and cite protected evidence by reference in the incident record. `RULE-SSH-001` counts matching stored attempts per source and IP. It does not count unique users, SSH connections or keys [PROJECT-RULES], [PROJECT-EVIDENCE].

## References

Project source references verified at commit 764deeb14fbaad5f7025be271ce52e11de123dd0.

- [PROJECT-EVIDENCE — Evidence window, status predicate and consistent pagination](https://github.com/disi11usion/ai-security-log-analyzer/blob/764deeb14fbaad5f7025be271ce52e11de123dd0/backend/src/main/java/com/aisecurityloganalyzer/detection/repository/DetectionRepository.java)
- [PROJECT-MODEL — Normalized event and available Log Explorer filters](https://github.com/disi11usion/ai-security-log-analyzer/blob/764deeb14fbaad5f7025be271ce52e11de123dd0/backend/src/main/java/com/aisecurityloganalyzer/log/model/SecurityEvent.java)
- [PROJECT-RULES — Detection rule thresholds and windows](https://github.com/disi11usion/ai-security-log-analyzer/blob/764deeb14fbaad5f7025be271ce52e11de123dd0/backend/src/main/java/com/aisecurityloganalyzer/detection/model/DetectionRule.java)
- [PROJECT-SSH — SSH log parser and retained fields](https://github.com/disi11usion/ai-security-log-analyzer/blob/764deeb14fbaad5f7025be271ce52e11de123dd0/backend/src/main/java/com/aisecurityloganalyzer/demo/ingestion/SshTextParser.java)
- [STD-IETF-002 — RFC 4252: The Secure Shell (SSH) Authentication Protocol](https://www.rfc-editor.org/rfc/rfc4252.html)
- [STD-MITRE-002 — MITRE ATT&CK T1078: Valid Accounts](https://attack.mitre.org/techniques/T1078/)
- [STD-OWASP-001 — Logging Cheat Sheet](https://cheatsheetseries.owasp.org/cheatsheets/Logging_Cheat_Sheet.html)
