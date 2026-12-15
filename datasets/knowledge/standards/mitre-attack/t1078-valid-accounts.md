# MITRE ATT&CK T1078: Valid Accounts and related sub-techniques

> Project provenance — STD-ATTACK-002. Source: MITRE ATT&CK Enterprise v20.1 STIX 2.1 data, https://github.com/mitre-attack/attack-stix-data/blob/a8db2f52eb933c9c99060c123e088b3326d3a607/enterprise-attack/enterprise-attack-20.1.json (SHA-256 539a843a7b53ed9749740b2123dddae3726b1a4831841c32aca740b011b910b5). © 2026 The MITRE Corporation. This work is reproduced and distributed with the permission of The MITRE Corporation. MITRE ATT&CK and ATT&CK are registered trademarks of The MITRE Corporation. Licensed under the ATT&CK Terms of Use reproduced in LICENSE.txt in this directory. MITRE prose is reproduced without rewording; headings, reference numbering and link targets were adapted, procedure examples were omitted, and only analytics for Linux, network, container, cloud, identity-provider or pre-compromise platforms are included.

## T1078: Valid Accounts

- ATT&CK page: https://attack.mitre.org/techniques/T1078
- Tactics: stealth, persistence, privilege-escalation, initial-access
- Platforms: Containers, ESXi, IaaS, Identity Provider, Linux, macOS, Network Devices, Office Suite, SaaS, Windows
- Object version: 3.0 · modified 2026-05-12

### Description

Adversaries may obtain and abuse credentials of existing accounts as a means of gaining Initial Access, Persistence, Privilege Escalation, or Defense Evasion. Compromised credentials may be used to bypass access controls placed on various resources on systems within the network and may even be used for persistent access to remote systems and externally available services, such as VPNs, Outlook Web Access, network devices, and remote desktop.[1] Compromised credentials may also grant an adversary increased privilege to specific systems or access to restricted areas of the network. Adversaries may choose not to use malware or tools in conjunction with the legitimate access those credentials provide to make it harder to detect their presence.

In some cases, adversaries may abuse inactive accounts: for example, those belonging to individuals who are no longer part of an organization. Using these accounts may allow the adversary to evade detection, as the original account user will not be present to identify any anomalous activity taking place on their account.[2]

The overlap of permissions for local, domain, and cloud accounts across a network of systems is of concern because the adversary may be able to pivot across accounts and systems to reach a high level of access (i.e., domain or enterprise administrator) to bypass access controls set within the enterprise.[3]

### Mitigations

#### M1013: Application Developer Guidance

Ensure that applications do not store sensitive data or credentials insecurely. (e.g. plaintext credentials in code, published credentials in repositories, or credentials in public cloud storage).

#### M1015: Active Directory Configuration

Disable legacy authentication, which does not support MFA, and require the use of modern authentication protocols instead.

#### M1017: User Training

Applications may send push notifications to verify a login as a form of multi-factor authentication (MFA). Train users to only accept valid push notifications and to report suspicious push notifications.

#### M1018: User Account Management

Regularly audit user accounts for activity and deactivate or remove any that are no longer needed.

#### M1026: Privileged Account Management

Audit domain and local accounts as well as their permission levels routinely to look for situations that could allow an adversary to gain wide access by obtaining credentials of a privileged account. [3] [4] These audits should also include if default accounts have been enabled, or if new local accounts are created that have not been authorized. Follow best practices for design and administration of an enterprise network to limit privileged account use across administrative tiers. [5]

#### M1027: Password Policies

Applications and appliances that utilize default username and password should be changed immediately after the installation, and before deployment to a production environment.[6] When possible, applications that use SSH keys should be updated periodically and properly secured.

Policies should minimize (if not eliminate) reuse of passwords between different user accounts, especially employees using the same credentials for personal accounts that may not be defended by enterprise security resources.

#### M1032: Multi-factor Authentication

Implement multi-factor authentication (MFA) across all account types, including default, local, domain, and cloud accounts, to prevent unauthorized access, even if credentials are compromised. MFA provides a critical layer of security by requiring multiple forms of verification beyond just a password. This measure significantly reduces the risk of adversaries abusing valid accounts to gain initial access, escalate privileges, maintain persistence, or evade defenses within your network.

#### M1036: Account Use Policies

Use conditional access policies to block logins from non-compliant devices or from outside defined organization IP ranges.[7]

### Detection strategy DET0560: Detection of Valid Account Abuse Across Platforms

- ATT&CK page: https://attack.mitre.org/detectionstrategies/DET0560

#### AN1544 (Linux)

Detection of valid account misuse through SSH logins, sudo/su abuse, and service account anomalies outside expected patterns.

Log sources:

- Process Creation: `auditd:SYSCALL` — `execve`
- User Account Authentication: `NSM:Connections` — `sshd or PAM logins`

Tunable elements:

- `UserContext`: Identify logins to root or sudoers not aligned with normal usage profiles.
- `HostDensityThreshold`: Number of unique systems a user authenticates to in a time window.
- `LoginMethod`: Trigger on rarely used access methods such as password instead of SSH key.

#### AN1546 (Identity Provider)

Detection of valid account abuse in IdP logs via geographic anomalies, impossible travel, risky sign-ins, and multiple MFA attempts or failures.

Log sources:

- User Account Authentication: `saas:okta` — `Sign-in logs / audit events`

Tunable elements:

- `MFAFailureCount`: Threshold of failed MFA attempts before alerting.
- `RiskScoreThreshold`: Custom threshold based on calculated identity risk.
- `IPGeoVelocity`: Detect impossible travel (logins from two distant geolocations within short time).

#### AN1547 (Containers)

Detection of containerized service accounts or compromised kubeconfigs being used for cluster access from unexpected nodes or IPs.

Log sources:

- User Account Authentication: `kubernetes:audit` — `authentication.k8s.io`

Tunable elements:

- `ServiceAccountScope`: Validate access from expected namespaces only.
- `ClusterIPWhitelist`: Permit kubeconfig usage from a limited set of IPs.

## T1078.001: Default Accounts

- ATT&CK page: https://attack.mitre.org/techniques/T1078/001
- Tactics: stealth, persistence, privilege-escalation, initial-access
- Platforms: Containers, ESXi, IaaS, Identity Provider, Linux, macOS, Network Devices, Office Suite, SaaS, Windows
- Object version: 2.0 · modified 2026-05-12

### Description

Adversaries may obtain and abuse credentials of a default account as a means of gaining Initial Access, Persistence, Privilege Escalation, or Defense Evasion. Default accounts are those that are built-into an OS, such as the Guest or Administrator accounts on Windows systems. Default accounts also include default factory/provider set accounts on other types of systems, software, or devices, including the root user account in AWS, the root user account in ESXi, and the default service account in Kubernetes.[8][9][10]

Default accounts are not limited to client machines; rather, they also include accounts that are preset for equipment such as network devices and computer applications, whether they are internal, open source, or commercial. Appliances that come preset with a username and password combination pose a serious threat to organizations that do not change it post installation, as they are easy targets for an adversary. Similarly, adversaries may also utilize publicly disclosed or stolen [Private Keys](https://attack.mitre.org/techniques/T1552/004) or credential materials to legitimately connect to remote environments via [Remote Services](https://attack.mitre.org/techniques/T1021).[11]

Default accounts may be created on a system after initial setup by connecting or integrating it with another application. For example, when an ESXi server is connected to a vCenter server, a default privileged account called `vpxuser` is created on the ESXi server. If a threat actor is able to compromise this account’s credentials (for example, via [Exploitation for Credential Access](https://attack.mitre.org/techniques/T1212) on the vCenter host), they will then have access to the ESXi server.[12][13]

### Mitigations

#### M1027: Password Policies

Applications and appliances that utilize default username and password should be changed immediately after the installation, and before deployment to a production environment. [6]

#### M1032: Multi-factor Authentication

Implement multi-factor authentication (MFA) for default accounts whenever possible to prevent unauthorized access, even if credentials for these accounts are compromised. MFA adds an additional layer of security that requires more than just a username and password, making it significantly harder for adversaries to exploit these accounts for initial access or lateral movement.

### Detection strategy DET0465: Detection of Default Account Abuse Across Platforms

- ATT&CK page: https://attack.mitre.org/detectionstrategies/DET0465

#### AN1284 (Linux)

Monitoring for SSH logins from default accounts such as 'root', especially when login is via password and not key-based authentication.

Log sources:

- Logon Session Metadata: `auditd:USER_LOGIN` — `USER_LOGIN`

Tunable elements:

- `SSHMethod`: Environments using passwordless SSH should not have password logins enabled for root or other default accounts.
- `RemoteIPWhitelist`: Logins from jump boxes may be whitelisted depending on environment policies.

#### AN1285 (Identity Provider)

Use of known default service accounts or root-level cloud accounts performing authentication or changes to IAM policy.

Log sources:

- User Account Authentication: `AWS:CloudTrail` — `ConsoleLogin or AssumeRole`

Tunable elements:

- `AccountList`: Organizations may rename or rotate default IAM accounts; detection logic should be updated with any renamed or aliased default identities.
- `GeoLocation`: Authentication attempts from unusual geographic regions should trigger anomaly detection.

#### AN1286 (ESXi)

Abuse of system-generated or default privileged accounts such as 'root' or 'vpxuser' logging into ESXi hosts.

Log sources:

- User Account Authentication: `esxi:auth` — `/var/log/auth.log`

Tunable elements:

- `AccountName`: If 'vpxuser' is replaced or configured differently, detection logic must reflect the change.
- `IPRange`: Legitimate vCenter IP ranges may be whitelisted to avoid false positives.

#### AN1287 (Network Devices)

Login activity from default admin credentials (e.g., 'admin', 'cisco') on routers, firewalls, and switches.

Log sources:

- User Account Authentication: `networkdevice:syslog` — `authentication logs`

Tunable elements:

- `Username`: Default usernames vary by vendor; defenders should adapt logic to their specific appliance list.
- `InterfaceType`: Telnet and HTTP-based access to network devices should be blocked and monitored if enabled.

## T1078.003: Local Accounts

- ATT&CK page: https://attack.mitre.org/techniques/T1078/003
- Tactics: stealth, persistence, privilege-escalation, initial-access
- Platforms: Containers, ESXi, Linux, macOS, Network Devices, Windows
- Object version: 2.0 · modified 2026-05-12

### Description

Adversaries may obtain and abuse credentials of a local account as a means of gaining Initial Access, Persistence, Privilege Escalation, or Defense Evasion. Local accounts are those configured by an organization for use by users, remote support, services, or for administration on a single system or service.

Local Accounts may also be abused to elevate privileges and harvest credentials through [OS Credential Dumping](https://attack.mitre.org/techniques/T1003). Password reuse may allow the abuse of local accounts across a set of machines on a network for the purposes of Privilege Escalation and Lateral Movement.

### Mitigations

#### M1018: User Account Management

Enforce user account management practices for local accounts to limit access and remove inactive or unused accounts. By doing so, you reduce the attack surface available to adversaries and prevent unauthorized access to local systems.

#### M1026: Privileged Account Management

Audit local accounts permission levels routinely to look for situations that could allow an adversary to gain wide access by obtaining credentials of a privileged account. [3] [4] Limit the usage of local administrator accounts to be used for day-to-day operations that may expose them to potential adversaries. 

For example, audit the use of service accounts in Kubernetes, and avoid automatically granting them access to the Kubernetes API if this is not required.[14] Implementing LAPS may also help prevent reuse of local administrator credentials across a domain.[15]

#### M1027: Password Policies

Ensure that local administrator accounts have complex, unique passwords across all systems on the network.

#### M1032: Multi-factor Authentication

Enable multi-factor authentication (MFA) for local accounts to add an extra layer of protection against credential theft and misuse. MFA can be implemented using methods like mobile-based authenticators or hardware tokens, even in environments that do not rely on domain controllers or cloud services. This additional security measure can help reduce the risk of adversaries gaining unauthorized access to local systems and resources.

### Detection strategy DET0407: Detection of Local Account Abuse for Initial Access and Persistence

- ATT&CK page: https://attack.mitre.org/detectionstrategies/DET0407

#### AN1138 (Linux)

Detects interactive or service logins from local accounts outside expected operational context or at anomalous times.

Log sources:

- Logon Session Metadata: `auditd:USER_LOGIN` — `USER_LOGIN`
- User Account Authentication: `linux:auth` — `sshd login`

Tunable elements:

- `TimeWindow`: Define operational hours or expected login times per host.
- `HostRole`: Differentiate expected behavior for server vs. workstation.

## References

1. Adair, S., Lancaster, T., Volexity Threat Research. (2022, June 15). DriftingCloud: Zero-Day Sophos Firewall Exploitation and an Insidious Breach. Retrieved July 1, 2022. https://www.volexity.com/blog/2022/06/15/driftingcloud-zero-day-sophos-firewall-exploitation-and-an-insidious-breach/
2. Cybersecurity and Infrastructure Security Agency. (2022, March 15). Russian State-Sponsored Cyber Actors Gain Network Access by Exploiting Default Multifactor Authentication Protocols and “PrintNightmare” Vulnerability. Retrieved March 16, 2022. https://www.cisa.gov/uscert/ncas/alerts/aa22-074a
3. Microsoft. (2016, April 15). Attractive Accounts for Credential Theft. Retrieved June 3, 2016. https://technet.microsoft.com/en-us/library/dn535501.aspx
4. Microsoft. (2016, April 16). Implementing Least-Privilege Administrative Models. Retrieved June 3, 2016. https://technet.microsoft.com/en-us/library/dn487450.aspx
5. Plett, C., Poggemeyer, L. (12, October 26). Securing Privileged Access Reference Material. Retrieved April 25, 2017. https://docs.microsoft.com/en-us/windows-server/identity/securing-privileged-access/securing-privileged-access-reference-material#a-nameesaebmaesae-administrative-forest-design-approach
6. US-CERT. (n.d.). Risks of Default Passwords on the Internet. Retrieved April 12, 2019. https://www.us-cert.gov/ncas/alerts/TA13-175A
7. Microsoft. (2022, December 14). Conditional Access templates. Retrieved February 21, 2023. https://learn.microsoft.com/en-us/azure/active-directory/conditional-access/concept-conditional-access-policy-common
8. Microsoft. (2018, December 9). Local Accounts. Retrieved February 11, 2019. https://docs.microsoft.com/en-us/windows/security/identity-protection/access-control/local-accounts
9. Amazon. (n.d.). AWS Account Root User. Retrieved April 5, 2021. https://docs.aws.amazon.com/IAM/latest/UserGuide/id_root-user.html
10. Weizman, Y. (2020, April 2). Threat Matrix for Kubernetes. Retrieved March 30, 2021. https://www.microsoft.com/security/blog/2020/04/02/attack-matrix-kubernetes/
11. undefined. (n.d.). Retrieved April 12, 2019. https://github.com/rapid7/metasploit-framework/tree/master/modules/exploits/linux/ssh
12. Alexander Marvi, Brad Slaybaugh, Ron Craft, and Rufus Brown. (2023, June 13). VMware ESXi Zero-Day Used by Chinese Espionage Actor to Perform Privileged Guest Operations on Compromised Hypervisors. Retrieved March 26, 2025. https://cloud.google.com/blog/topics/threat-intelligence/vmware-esxi-zero-day-bypass/
13. Yuval Lazar. (2022, March 29). Mitigating VMware vCenter Information Disclosure. Retrieved March 26, 2025. https://pentera.io/blog/information-disclosure-in-vmware-vcenter/
14. Kubernetes. (2022, February 26). Configure Service Accounts for Pods. Retrieved April 1, 2022. https://kubernetes.io/docs/tasks/configure-pod-container/configure-service-account/
15. Margosis, A.. (2018, December 10). Remote Use of Local Accounts: LAPS Changes Everything. Retrieved March 13, 2020. https://blogs.technet.microsoft.com/secguide/2018/12/10/remote-use-of-local-accounts-laps-changes-everything/

## Project provenance

STD-ATTACK-002 · The MITRE Corporation. © 2026 The MITRE Corporation. This work is reproduced and distributed with the permission of The MITRE Corporation. MITRE ATT&CK and ATT&CK are registered trademarks of The MITRE Corporation. Licensed under the ATT&CK Terms of Use reproduced in LICENSE.txt in this directory.
