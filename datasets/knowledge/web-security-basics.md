# Web security signals in project logs

Project playbook PLAYBOOK-WEB-001 · AI Security Log Analyzer · CC BY 4.0

## Technical background

Authentication establishes an identity for an application request; authorization evaluates that identity's access to a specific action or resource. OWASP recommends denying access by default and checking permission on every request [STD-OWASP-005]. An HTTP status alone does not distinguish a legitimate policy rejection from an attempted misuse [STD-IETF-001, §15.5].

## Project scope and evidence

The demo imports supported Nginx Combined rows as `HTTP_REQUEST` events. It stores event time, source address, status, method, source identifier and a redacted path. The Combined format can include referrer and user-agent, but the importer does not retain them. Request bodies, cookies, roles, session identifiers and origin-service policy decisions are absent [STD-NGINX-001], [PROJECT-NGINX], [PROJECT-MODEL].

Both HTTP rules may apply to one window incident narrative. They measure different predicates and may share exact event IDs. Treat a frequency alert and an overlapping 4xx alert as potentially related observations, without counting them as independent confirmation [PROJECT-RULES], [PROJECT-EVIDENCE].

## Investigation and safe response

1. Determine which source received the requests and compare the redacted route, method and status with normal behavior. Review authentication and authorization records in the authoritative system if available.
2. Cross-check a release, timeout or client-tag transition against the first failure. For example, a synthetic client with an outdated form configuration may receive repeated 403 responses while correctly configured clients still succeed.
3. In Log Explorer, corroborate differences using narrow source, UTC time and status filters. Verify against an authorized test account or staging deployment rather than replaying real credentials.
4. If the issue persists, distinguish an incorrect client flow from a verified access-control defect. Coordinate a scoped fix and verify that legitimate access, checks on restricted resources and privacy-safe logging are still correct [STD-OWASP-005], [STD-OWASP-001].

## References

Project source references verified at commit 764deeb14fbaad5f7025be271ce52e11de123dd0.

- [PROJECT-EVIDENCE — Evidence window, status predicate and consistent pagination](https://github.com/disi11usion/ai-security-log-analyzer/blob/764deeb14fbaad5f7025be271ce52e11de123dd0/backend/src/main/java/com/aisecurityloganalyzer/detection/repository/DetectionRepository.java)
- [PROJECT-MODEL — Normalized event and available Log Explorer filters](https://github.com/disi11usion/ai-security-log-analyzer/blob/764deeb14fbaad5f7025be271ce52e11de123dd0/backend/src/main/java/com/aisecurityloganalyzer/log/model/SecurityEvent.java)
- [PROJECT-NGINX — Nginx Combined parser and redaction](https://github.com/disi11usion/ai-security-log-analyzer/blob/764deeb14fbaad5f7025be271ce52e11de123dd0/backend/src/main/java/com/aisecurityloganalyzer/demo/ingestion/NginxCombinedParser.java)
- [PROJECT-RULES — Detection rule thresholds and windows](https://github.com/disi11usion/ai-security-log-analyzer/blob/764deeb14fbaad5f7025be271ce52e11de123dd0/backend/src/main/java/com/aisecurityloganalyzer/detection/model/DetectionRule.java)
- [STD-IETF-001 — RFC 9110: HTTP Semantics](https://www.rfc-editor.org/rfc/rfc9110.html)
- [STD-NGINX-001 — Module ngx_http_log_module](https://nginx.org/en/docs/http/ngx_http_log_module.html)
- [STD-OWASP-001 — Logging Cheat Sheet](https://cheatsheetseries.owasp.org/cheatsheets/Logging_Cheat_Sheet.html)
- [STD-OWASP-005 — Authorization Cheat Sheet](https://cheatsheetseries.owasp.org/cheatsheets/Authorization_Cheat_Sheet.html)
