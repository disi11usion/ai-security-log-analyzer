# Investigating a spike in HTTP 4xx responses

Project playbook PLAYBOOK-HTTP-002 · AI Security Log Analyzer · CC BY 4.0

## Technical background

A 4xx code reports that a request was not fulfilled under client-related protocol or policy conditions. 401 concerns authentication credentials, 403 concerns refusal, 404 concerns a representation not found or its existence undisclosed, and 429 denotes too many requests. These are response semantics, not diagnoses of malicious behavior [STD-IETF-001, §15.5], [STD-IETF-003, §4].

## Project detection logic

`RULE-HTTP-002` emits MEDIUM after 20 or more stored `HTTP_REQUEST` rows with status 400–499 inclusive for one source and normalized IP in a five-minute UTC window. Its evidence uses the same source/IP/type/window/status predicate as its count. A 2xx response can help investigation but will not appear in that evidence view [PROJECT-RULES], [PROJECT-EVIDENCE].

## Evidence and workflow

1. Capture `sourceKey`, `sourceIp`, `windowStart`, `hitCount`, and evidence IDs. In Log Explorer, filter by source and time and then partition by status, method and path. Inspect neighboring success responses to understand the baseline.
2. Check which tier generated the response and whether release, routing, authentication, authorization or rate-limit changes align in time. For repeated 404, distinguish normal stale links from unsupported navigation and possible probing. Redacted paths cannot show how many unique original targets were requested.
3. In a synthetic case, an approved older client produces 20 404 rows after a route migration. Confirmation requires client version and change records. If logs show varied failures without owner context, leave the case unconfirmed and gather more evidence.
4. Escalate when independent access-control, account or service evidence suggests an incident. Record the alternative explanations as well as the evidence supporting each classification [STD-NIST-002].

## Mitigation and limits

Coordinate fixes to stale links, authentication handling or client backoff based on the verified cause. Avoid copying tokens, cookies or query strings into reports. This parser keeps status, method and a bounded route label; query strings and fragments are discarded and unknown path content is redacted. Raw referrer and user-agent are not retained [PROJECT-NGINX], [STD-OWASP-001, Data to exclude].

## References

Project source references verified at commit 764deeb14fbaad5f7025be271ce52e11de123dd0.

- [PROJECT-EVIDENCE — Evidence window, status predicate and consistent pagination](https://github.com/disi11usion/ai-security-log-analyzer/blob/764deeb14fbaad5f7025be271ce52e11de123dd0/backend/src/main/java/com/aisecurityloganalyzer/detection/repository/DetectionRepository.java)
- [PROJECT-NGINX — Nginx Combined parser and redaction](https://github.com/disi11usion/ai-security-log-analyzer/blob/764deeb14fbaad5f7025be271ce52e11de123dd0/backend/src/main/java/com/aisecurityloganalyzer/demo/ingestion/NginxCombinedParser.java)
- [PROJECT-RULES — Detection rule thresholds and windows](https://github.com/disi11usion/ai-security-log-analyzer/blob/764deeb14fbaad5f7025be271ce52e11de123dd0/backend/src/main/java/com/aisecurityloganalyzer/detection/model/DetectionRule.java)
- [STD-IETF-001 — RFC 9110: HTTP Semantics](https://www.rfc-editor.org/rfc/rfc9110.html)
- [STD-IETF-003 — RFC 6585: Additional HTTP Status Codes](https://www.rfc-editor.org/rfc/rfc6585.html)
- [STD-NIST-002 — NIST SP 800-61 Rev. 3: Incident Response Recommendations and Considerations for Cybersecurity Risk Management](https://csrc.nist.gov/pubs/sp/800/61/r3/final)
- [STD-OWASP-001 — Logging Cheat Sheet](https://cheatsheetseries.owasp.org/cheatsheets/Logging_Cheat_Sheet.html)
