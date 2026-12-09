# Distinguishing authentication failure patterns

> Original project investigation notes. Examples are synthetic and the cited publications remain independent reference material.

## Mechanism and observable scope

Password guessing, password spraying and credential stuffing have different evidentiary requirements. A source-address burst groups attempts, while spraying concerns a shared guessing pattern across multiple accounts and stuffing concerns attempted reuse of previously exposed credentials. Label the observable event first. Use an attack hypothesis only after obtaining the telemetry needed to distinguish these patterns. [STD-QA-MITRE-003] [STD-QA-MITRE-004]

SSH is a remote access protocol and is also used for legitimate administration. A remote access session can only be linked to a failure series using authorized identity, destination, time and connection context. A public address can represent several users behind a proxy. [STD-QA-MITRE-SSH]

## Investigation sequence

Preserve the source clock and the affected window. Compare rejected attempts with approved job changes and account events. If the authorized identity provider independently recorded a success, compare the identity and session identifiers under the applicable access rules. Where these logs are missing, retain the conclusion as an authentication anomaly with unknown outcome. Never collect supplied secrets just to classify a pattern.

Apply rate and access controls through the source owner's procedures and independently verify impact on legitimate users. Identity-system throttling and the project's source-based alert threshold address different problems. [STD-QA-NIST-AUTH]

## References

- [STD-QA-MITRE-003] MITRE ATT&CK T1110.003
- [STD-QA-MITRE-004] MITRE ATT&CK T1110.004
- [STD-QA-MITRE-SSH] MITRE ATT&CK T1021.004
- [STD-QA-NIST-AUTH] NIST SP 800-63B-4
