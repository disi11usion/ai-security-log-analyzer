# Reviewing HTTP traffic and telemetry gaps

> Original project investigation notes. Examples are synthetic and the cited publications remain independent reference material.

## Traffic and impact

Treat request rate, downstream work and service impact as separate observations. An origin can see a burst without a matching edge traffic change when cache hit rates fall. Compare cache decisions, backend request rate and latency in the same window. Explain scheduled traffic, health checks or a release before using the request pattern as evidence of abuse. [STD-QA-CACHING]

A local high-frequency rule groups visible records, so an alert alone does not establish service denial or distributed activity. Consult the responsible operator for independent service and edge observations before escalating. Record mitigation decisions and their effect on legitimate traffic. [STD-QA-CISA-DDOS]

## Coverage and follow-up

Retain source identity and UTC boundaries, distinguish acquisition breaks from observed zero traffic, and audit timestamps across components. The logged events reflect the configured sources and parsing coverage, which can omit activity. Correlate observed facts with independently recorded deployment and availability evidence. [STD-QA-CISA-LOG]

For an unusually large count, inspect whether a baseline is comparable and whether multiple unusual windows or non-normal behavior distort it. An outlier decision should not be used as an incident verdict. Preserve outlier assumptions and examine the original measurements before tuning alert thresholds. [STD-QA-NIST-EDA]

## References

- [STD-QA-CACHING] IETF RFC 9111
- [STD-QA-CISA-DDOS] CISA, FBI and MS-ISAC joint guidance
- [STD-QA-CISA-LOG] Joint guidance on identifying and mitigating living-off-the-land techniques
- [STD-QA-NIST-EDA] NIST Engineering Statistics Handbook
