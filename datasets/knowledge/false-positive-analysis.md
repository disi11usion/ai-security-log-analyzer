# Distinguishing rule matches from false positives

Project playbook PLAYBOOK-QA-001 · AI Security Log Analyzer · CC BY 4.0

## Technical background

A detection rule produces a reproducible observation for the data it received. A false positive depends on the operational event label and independent evidence. Base rates and the relative cost of missed and false alarms matter when choosing an operating point [PAPER-001, §§2 and 5], [PAPER-REF-AXELSSON]. The papers do not validate this project's threshold values.

## Project sources of ambiguity

- Multiple users or services may share a translated address, bastion or HTTP proxy. A normalized IP is an aggregation key, not a user identity.
- Text logs have no external ID in this project. Replaying identical text adds rows. SSH JSON deduplicates explicit IDs within a source; alert upsert maintains one rule/source/IP/window row while updating its count.
- Fixed UTC windows can divide a burst. Late events can reopen the observed historical count because the current ingest flow has no lateness cutoff. Missing logs and redacted targets limit what an analyst can explain [PROJECT-RULES], [PROJECT-INGEST], [PROJECT-NGINX].

## Audit and calibration workflow

1. Verify evidence and count against rule predicate, UTC interval and source coverage. Use Log Explorer to examine neighboring windows and service behavior independently.
2. Sample across time periods, sources, rules and deployment contexts. Record labels as confirmed incident, confirmed benign or insufficient evidence. A synthetic label example is an authorized credential rotation whose delayed client updates are verified using change records and host authentication history.
3. For a proposed threshold change, keep a held-out evaluation set and evaluate alert burden and missed cases. Define the population and unit of analysis before reporting any rate. Do not treat a one-alert sample or an alert-volume reduction as a measured security improvement [PAPER-001].
4. Prefer mitigations tied to verified causes, such as removing import replays or correcting service retry behavior. Monitor for changed evidence coverage after any operational adjustment.

## References

Project source references verified at commit 764deeb14fbaad5f7025be271ce52e11de123dd0.

- [PAPER-001 — Evaluation of Intrusion Detection Systems](https://doi.org/10.6028/jres.108.040)
- [PAPER-REF-AXELSSON — The base-rate fallacy and the difficulty of intrusion detection](https://doi.org/10.1145/357830.357849)
- [PROJECT-INGEST — Transaction, window updates and input deduplication](https://github.com/disi11usion/ai-security-log-analyzer/blob/764deeb14fbaad5f7025be271ce52e11de123dd0/backend/src/main/java/com/aisecurityloganalyzer/demo/application/DemoIngestionService.java)
- [PROJECT-NGINX — Nginx Combined parser and redaction](https://github.com/disi11usion/ai-security-log-analyzer/blob/764deeb14fbaad5f7025be271ce52e11de123dd0/backend/src/main/java/com/aisecurityloganalyzer/demo/ingestion/NginxCombinedParser.java)
- [PROJECT-RULES — Detection rule thresholds and windows](https://github.com/disi11usion/ai-security-log-analyzer/blob/764deeb14fbaad5f7025be271ce52e11de123dd0/backend/src/main/java/com/aisecurityloganalyzer/detection/model/DetectionRule.java)
