# Building an evidence-based incident timeline

Project playbook PLAYBOOK-IR-001 · AI Security Log Analyzer · CC BY 4.0

## Purpose

Use this playbook to turn alert observations into a reproducible investigation record. NIST's incident-response profile frames detection, response and recovery as risk-management activities [STD-NIST-002, CSF outcomes Detect, Respond and Recover]. Research on alert correlation distinguishes collection from linking alerts with relevant context [PAPER-002, §4]. The project offers manual evidence review; it does not perform the paper's correlation or prediction.

## Minimum evidence for a case

Record the alert ID, rule code, source key, normalized source IP, window start/end in UTC, observed hit count, UTC time of review and evidence IDs. Add the source system, collection conditions and any authorized independent record references. Separate observation, hypothesis and verified conclusion.

| Entry | Synthetic example |
| --- | --- |
| Observation | Evidence shows five stored SSH failure rows for one source/IP and fixed window. |
| Hypothesis | A maintenance job used an outdated credential. |
| Corroboration | Change record and service owner confirm the timing; host audit is reviewed for other activity. |
| Limitation | Rows contain neither usernames nor session activity. |

## Investigation workflow

1. Open Alert Evidence and page through the returned IDs. Use Log Explorer to inspect adjacent windows and related event types. An evidence request reads one snapshot, while separate pages can reflect newly committed event rows. If counts change, record when each page was observed [PROJECT-EVIDENCE].
2. Compare incompatible sources carefully. Validate timezone assumptions, NAT or proxy attribution and log coverage before joining events. Look for clock skew or missing collection independently. `eventTime` and `ingestedAt` answer different questions [STD-NIST-001, log management infrastructure], [PROJECT-MODEL].
3. Investigate duplicated imports and late historical uploads before attributing a count spike to external behavior. Check independent evidence of unauthorized activity or actual service impact, with an explicit confidence judgment.
4. Follow the approved response process for any containment or recovery. Document responsible people, time, verification criteria and unresolved uncertainties. Remove unnecessary sensitive data from the investigation record [STD-NIST-002], [STD-OWASP-001].

## References

Project source references verified at commit 764deeb14fbaad5f7025be271ce52e11de123dd0.

- [PAPER-002 — Cyber-Attack Prediction Based on Network Intrusion Detection Systems for Alert Correlation Techniques: A Survey](https://doi.org/10.3390/s22041494)
- [PROJECT-EVIDENCE — Evidence window, status predicate and consistent pagination](https://github.com/disi11usion/ai-security-log-analyzer/blob/764deeb14fbaad5f7025be271ce52e11de123dd0/backend/src/main/java/com/aisecurityloganalyzer/detection/repository/DetectionRepository.java)
- [PROJECT-MODEL — Normalized event and available Log Explorer filters](https://github.com/disi11usion/ai-security-log-analyzer/blob/764deeb14fbaad5f7025be271ce52e11de123dd0/backend/src/main/java/com/aisecurityloganalyzer/log/model/SecurityEvent.java)
- [STD-NIST-001 — NIST SP 800-92: Guide to Computer Security Log Management](https://csrc.nist.gov/pubs/sp/800/92/final)
- [STD-NIST-002 — NIST SP 800-61 Rev. 3: Incident Response Recommendations and Considerations for Cybersecurity Risk Management](https://csrc.nist.gov/pubs/sp/800/61/r3/final)
- [STD-OWASP-001 — Logging Cheat Sheet](https://cheatsheetseries.owasp.org/cheatsheets/Logging_Cheat_Sheet.html)
