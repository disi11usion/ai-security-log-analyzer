# Investigating SSH alerts after access-control changes

Project playbook PLAYBOOK-SSH-003 · AI Security Log Analyzer · CC BY 4.0

## Scope and technical background

Use this playbook when SSH failures increase near an administrative access, key or authentication-policy change. OpenSSH exposes specific controls for access eligibility and authentication methods, including `AllowGroups`, `PermitRootLogin`, `PubkeyAuthentication` and `AuthenticationMethods`. Their effects depend on the installed daemon and active configuration [STD-OPENSSH-001]. Web authentication guidance on monitoring failures and reviewing stronger authentication informs the process, but it is not a literal sshd configuration [STD-OWASP-002].

## Project interpretation

`RULE-SSH-001` counts five or more rejected attempts within a five-minute UTC window for one source and IP. A higher count following a rollout could indicate obsolete automation, legitimate clients losing access, continued unauthorized attempts or replayed text. It is unsafe to infer that a credential or host was compromised from that count [PROJECT-RULES], [PROJECT-INGEST].

## Required evidence and workflow

1. Record the alert window and source in UTC. Compare Log Explorer's failures and successes before and after the approved change. The project does not retain authentication method or identity, so use approved host audit records for that comparison.
2. Confirm the actual target, approved administrative networks, automation owners, and service health. Synthetic example: several scheduled jobs are represented by one bastion address and fail after access groups change. Verify owners and change timestamps before treating this as a false positive.
3. Establish whether intended access still works via an authorized recovery path. Record the change plan, rollback criteria, testing evidence and responsible approver. Do not use the alert alone as a trigger for account or network changes.
4. If approved, limit unnecessary exposure and replace stale access; use organization-approved authentication and maintain an independent recovery path. Verify afterwards that legitimate access and security logging both still work [STD-NIST-002], [STD-OPENSSH-001].

## Risk and caveats

A shared egress address is a weak attribution signal. Prioritize findings affecting privileged identities when corroborated by host or identity evidence. The project records no live configuration, firewall state, keys or session post-authentication activity [PROJECT-MODEL].

## References

Project source references verified at commit 764deeb14fbaad5f7025be271ce52e11de123dd0.

- [PROJECT-INGEST — Transaction, window updates and input deduplication](https://github.com/disi11usion/ai-security-log-analyzer/blob/764deeb14fbaad5f7025be271ce52e11de123dd0/backend/src/main/java/com/aisecurityloganalyzer/demo/application/DemoIngestionService.java)
- [PROJECT-MODEL — Normalized event and available Log Explorer filters](https://github.com/disi11usion/ai-security-log-analyzer/blob/764deeb14fbaad5f7025be271ce52e11de123dd0/backend/src/main/java/com/aisecurityloganalyzer/log/model/SecurityEvent.java)
- [PROJECT-RULES — Detection rule thresholds and windows](https://github.com/disi11usion/ai-security-log-analyzer/blob/764deeb14fbaad5f7025be271ce52e11de123dd0/backend/src/main/java/com/aisecurityloganalyzer/detection/model/DetectionRule.java)
- [STD-NIST-002 — NIST SP 800-61 Rev. 3: Incident Response Recommendations and Considerations for Cybersecurity Risk Management](https://csrc.nist.gov/pubs/sp/800/61/r3/final)
- [STD-OPENSSH-001 — OpenBSD manual: sshd_config](https://man.openbsd.org/sshd_config)
- [STD-OWASP-002 — Authentication Cheat Sheet](https://cheatsheetseries.owasp.org/cheatsheets/Authentication_Cheat_Sheet.html)
