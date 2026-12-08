# Investigating high HTTP request frequency

Project playbook PLAYBOOK-HTTP-001 · AI Security Log Analyzer · CC BY 4.0

## Purpose and scope

A request-rate alert indicates volume observed at the chosen log source. Application-layer availability problems can stem from expensive requests, queuing or downstream constraints. Review service metrics and capacity alongside volume [STD-OWASP-004], [PAPER-008, denial-of-service survey scope]. Neither a single-source count nor the survey establishes an attack in this deployment.

## Project detection logic

`RULE-HTTP-001` emits MEDIUM at 120 stored `HTTP_REQUEST` events for the same `sourceKey` and `sourceIp` in a fixed, one-minute UTC interval. It has no status-code restriction. The same 4xx row may also be evidence for `RULE-HTTP-002` and is stored only once. `windowStart` denotes the first included instant. Evidence follows event time and ID order and is paginated [PROJECT-RULES], [PROJECT-INGEST], [PROJECT-EVIDENCE].

## Investigation workflow

1. Open Alert Evidence and confirm the source, count and minute. In Log Explorer filter to the same source/IP and event range. Break down status and redacted paths, then inspect adjacent windows and other addresses separately. Adjacent intervals can reveal a burst split by a UTC boundary.
2. Request corroborating service evidence if authorized, such as queue depth, tail latency, error rate, resource use, cache behavior and load balancer attribution. The project captures none of those measurements. Nginx log fields depend on the configured format [STD-NGINX-001].
3. Ask whether a planned launch, health checker, shared reverse proxy, retry storm or cache flush can explain the observed rate. In a synthetic case, 120 rows from `198.51.100.7` are mostly health-check responses and no corroborating service degradation is found.
4. Evaluate whether there is a sustained impact or credible abusive behavior. Document what is known, what is plausibly benign and which measurements are missing.

## Mitigation and limitations

Use approved controls appropriate to measured service load, such as route-specific rate limits and retry/backoff tuning. Validate the effect on legitimate clients before broadening controls. Nginx `limit_req` is a separate configurable rate limiter [STD-NGINX-002]. The demo threshold is not a capacity baseline. Per-IP grouping can mask distributed traffic, fixed windows split bursts, and text replay adds rows [PROJECT-INGEST].

## References

Project source references verified at commit 764deeb14fbaad5f7025be271ce52e11de123dd0.

- [PAPER-008 — High-Speed Network DDoS Attack Detection: A Survey](https://doi.org/10.3390/s23156850)
- [PROJECT-EVIDENCE — Evidence window, status predicate and consistent pagination](https://github.com/disi11usion/ai-security-log-analyzer/blob/764deeb14fbaad5f7025be271ce52e11de123dd0/backend/src/main/java/com/aisecurityloganalyzer/detection/repository/DetectionRepository.java)
- [PROJECT-INGEST — Transaction, window updates and input deduplication](https://github.com/disi11usion/ai-security-log-analyzer/blob/764deeb14fbaad5f7025be271ce52e11de123dd0/backend/src/main/java/com/aisecurityloganalyzer/demo/application/DemoIngestionService.java)
- [PROJECT-RULES — Detection rule thresholds and windows](https://github.com/disi11usion/ai-security-log-analyzer/blob/764deeb14fbaad5f7025be271ce52e11de123dd0/backend/src/main/java/com/aisecurityloganalyzer/detection/model/DetectionRule.java)
- [STD-NGINX-001 — Module ngx_http_log_module](https://nginx.org/en/docs/http/ngx_http_log_module.html)
- [STD-NGINX-002 — Module ngx_http_limit_req_module](https://nginx.org/en/docs/http/ngx_http_limit_req_module.html)
- [STD-OWASP-004 — Denial of Service Cheat Sheet](https://cheatsheetseries.owasp.org/cheatsheets/Denial_of_Service_Cheat_Sheet.html)
