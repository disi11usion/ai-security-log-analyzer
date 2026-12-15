# MITRE ATT&CK T1110: Brute Force and sub-techniques

> Project provenance — STD-ATTACK-001. Source: MITRE ATT&CK Enterprise v20.1 STIX 2.1 data, https://github.com/mitre-attack/attack-stix-data/blob/a8db2f52eb933c9c99060c123e088b3326d3a607/enterprise-attack/enterprise-attack-20.1.json (SHA-256 539a843a7b53ed9749740b2123dddae3726b1a4831841c32aca740b011b910b5). © 2026 The MITRE Corporation. This work is reproduced and distributed with the permission of The MITRE Corporation. MITRE ATT&CK and ATT&CK are registered trademarks of The MITRE Corporation. Licensed under the ATT&CK Terms of Use reproduced in LICENSE.txt in this directory. MITRE prose is reproduced without rewording; headings, reference numbering and link targets were adapted, procedure examples were omitted, and only analytics for Linux, network, container, cloud, identity-provider or pre-compromise platforms are included.

## T1110: Brute Force

- ATT&CK page: https://attack.mitre.org/techniques/T1110
- Tactics: credential-access
- Platforms: Containers, ESXi, IaaS, Identity Provider, Linux, macOS, Network Devices, Office Suite, SaaS, Windows
- Object version: 2.8 · modified 2026-11-03

### Description

Adversaries may use brute force techniques to gain access to accounts when passwords are unknown or when password hashes are obtained.[1] Without knowledge of the password for an account or set of accounts, an adversary may systematically guess the password using a repetitive or iterative mechanism.[2] Brute forcing passwords can take place via interaction with a service that will check the validity of those credentials or offline against previously acquired credential data, such as password hashes.

Brute forcing credentials may take place at various points during a breach. For example, adversaries may attempt to brute force access to [Valid Accounts](https://attack.mitre.org/techniques/T1078) within a victim environment leveraging knowledge gathered from other post-compromise behaviors such as [OS Credential Dumping](https://attack.mitre.org/techniques/T1003), [Account Discovery](https://attack.mitre.org/techniques/T1087), or [Password Policy Discovery](https://attack.mitre.org/techniques/T1201). Adversaries may also combine brute forcing activity with behaviors such as [External Remote Services](https://attack.mitre.org/techniques/T1133) as part of Initial Access. 

If an adversary guesses the correct password but fails to log in to a compromised account due to location-based conditional access policies, they may change their infrastructure until they match the victim’s location and therefore bypass those policies.[3]

### Mitigations

#### M1018: User Account Management

Proactively reset accounts that are known to be part of breached credentials either immediately, or after detecting bruteforce attempts.

#### M1027: Password Policies

Refer to NIST guidelines when creating password policies.[4]

#### M1032: Multi-factor Authentication

Use multi-factor authentication. Where possible, also enable multi-factor authentication on externally facing services.

#### M1036: Account Use Policies

Set account lockout policies after a certain number of failed login attempts to prevent passwords from being guessed. Too strict a policy may create a denial of service condition and render environments un-usable, with all accounts used in the brute force being locked-out. Use conditional access policies to block logins from non-compliant devices or from outside defined organization IP ranges.[5] Consider blocking risky authentication requests, such as those originating from anonymizing services/proxies.[6]

### Detection strategy DET0463: Brute Force Authentication Failures with Multi-Platform Log Correlation

- ATT&CK page: https://attack.mitre.org/detectionstrategies/DET0463

#### AN1276 (Linux)

Multiple authentication failures for valid or invalid users followed by success from same IP/user

Log sources:

- User Account Authentication: `auditd:USER_LOGIN` — `USER_AUTH`

Tunable elements:

- `TimeWindow`: Period of brute force activity correlation (e.g., 5 mins)
- `IPWhitelist`: Exclude known monitoring IPs or jump boxes
- `LoginSource`: Filter SSH vs. local logins

#### AN1277 (Identity Provider)

Password spraying or brute force attempts across user pool within short time intervals

Log sources:

- User Account Authentication: `azure:signinlogs` — `Sign-in logs`

Tunable elements:

- `UsernameSprayThreshold`: Max number of accounts targeted from a single IP
- `GeoAnomaly`: Mismatch between user location and request location

## T1110.001: Password Guessing

- ATT&CK page: https://attack.mitre.org/techniques/T1110/001
- Tactics: credential-access
- Platforms: Containers, ESXi, IaaS, Identity Provider, Linux, macOS, Network Devices, Office Suite, SaaS, Windows
- Object version: 1.7 · modified 2026-11-03

### Description

Adversaries with no prior knowledge of legitimate credentials within the system or environment may guess passwords to attempt access to accounts. Without knowledge of the password for an account, an adversary may opt to systematically guess the password using a repetitive or iterative mechanism. An adversary may guess login credentials without prior knowledge of system or environment passwords during an operation by using a list of common passwords. Password guessing may or may not take into account the target's policies on password complexity or use policies that may lock accounts out after a number of failed attempts.

Guessing passwords can be a risky option because it could cause numerous authentication failures and account lockouts, depending on the organization's login failure policies.[7]

Typically, management services over commonly used ports are used when guessing passwords. Commonly targeted services include the following:

* SSH (22/TCP)
* Telnet (23/TCP)
* FTP (21/TCP)
* NetBIOS / SMB / Samba (139/TCP & 445/TCP)
* LDAP (389/TCP)
* Kerberos (88/TCP)
* RDP / Terminal Services (3389/TCP)
* HTTP/HTTP Management Services (80/TCP & 443/TCP)
* MSSQL (1433/TCP)
* Oracle (1521/TCP)
* MySQL (3306/TCP)
* VNC (5900/TCP)
* SNMP (161/UDP and 162/TCP/UDP)

In addition to management services, adversaries may "target single sign-on (SSO) and cloud-based applications utilizing federated authentication protocols," as well as externally facing email applications, such as Office 365.[8] Further, adversaries may abuse network device interfaces (such as `wlanAPI`) to brute force accessible wifi-router(s) via wireless authentication protocols.[9]

In default environments, LDAP and Kerberos connection attempts are less likely to trigger events over SMB, which creates Windows "logon failure" event ID 4625.

### Mitigations

#### M1027: Password Policies

Refer to NIST guidelines when creating password policies. [4]

#### M1032: Multi-factor Authentication

Use multi-factor authentication. Where possible, also enable multi-factor authentication on externally facing services.

#### M1036: Account Use Policies

Set account lockout policies after a certain number of failed login attempts to prevent passwords from being guessed. Too strict a policy may create a denial of service condition and render environments un-usable, with all accounts used in the brute force being locked-out. Use conditional access policies to block logins from non-compliant devices or from outside defined organization IP ranges.[5] Consider blocking risky authentication requests, such as those originating from anonymizing services/proxies.[6]

#### M1051: Update Software

Upgrade management services to the latest supported and compatible version.  Specifically, any version providing increased password complexity or policy enforcement preventing default or weak passwords.

### Detection strategy DET0551: Password Guessing via Multi-Source Authentication Failure Correlation

- ATT&CK page: https://attack.mitre.org/detectionstrategies/DET0551

#### AN1522 (Linux)

Repeated failed SSH login attempts followed by a possible success from the same remote host

Log sources:

- User Account Authentication: `linux:syslog` — `sshd[pid]: Failed password`

Tunable elements:

- `PortScope`: Can be tuned to non-standard ports if SSH is moved from default
- `UserScope`: Filter high-value or restricted users (e.g., root, service)
- `AttemptThreshold`: Number of consecutive failures before flagging (e.g., >5 in 2 minutes)

#### AN1524 (Identity Provider)

Multiple failed sign-in attempts from external sources across many users followed by success from the same IP

Log sources:

- User Account Authentication: `azure:signinlogs` — `Sign-in logs`

Tunable elements:

- `GeoRiskScore`: Elevate anomalies from uncommon geolocations
- `MFAStatus`: Elevate logins missing MFA on high-value accounts

#### AN1525 (Network Devices)

Login attempt failures over SNMP, Telnet, or SSH interface, often reflected in logs or syslog events

Log sources:

- User Account Authentication: `networkdevice:syslog` — `login failed`

Tunable elements:

- `InterfaceType`: Specify monitoring of Telnet/SSH/SNMP for login activity
- `FailedAttemptThreshold`: How many failures in short succession should trigger alerting

## T1110.002: Password Cracking

- ATT&CK page: https://attack.mitre.org/techniques/T1110/002
- Tactics: credential-access
- Platforms: Identity Provider, Linux, macOS, Network Devices, Office Suite, Windows
- Object version: 1.4 · modified 2026-11-04

### Description

Adversaries may use password cracking to attempt to recover usable credentials, such as plaintext passwords, when credential material such as password hashes are obtained. [OS Credential Dumping](https://attack.mitre.org/techniques/T1003) can be used to obtain password hashes, this may only get an adversary so far when [Pass the Hash](https://attack.mitre.org/techniques/T1550/002) is not an option. Further,  adversaries may leverage [Data from Configuration Repository](https://attack.mitre.org/techniques/T1602) in order to obtain hashed credentials for network devices.[10] 

Techniques to systematically guess the passwords used to compute hashes are available, or the adversary may use a pre-computed rainbow table to crack hashes. Cracking hashes is usually done on adversary-controlled systems outside of the target network.[11] The resulting plaintext password resulting from a successfully cracked hash may be used to log into systems, resources, and services to which the account has access.

### Mitigations

#### M1027: Password Policies

Refer to NIST guidelines when creating password policies. [4]

#### M1032: Multi-factor Authentication

Use multi-factor authentication. Where possible, also enable multi-factor authentication on externally facing services.

### Detection strategy DET0105: Post-Credential Dump Password Cracking Detection via Suspicious File Access and Hash Analysis Tools

- ATT&CK page: https://attack.mitre.org/detectionstrategies/DET0105

#### AN0293 (Linux)

Execution of hash cracking binaries or scripts (e.g., john, hashcat) following access to shadow file or dumped hashes

Log sources:

- Process Creation: `auditd:SYSCALL` — `execve`
- File Access: `linux:syslog` — `auth.log or custom tool logs`

Tunable elements:

- `ShadowAccessPattern`: Access to /etc/shadow or known dumped hash files
- `CrackingBinaryPath`: Tool path or name associated with hash cracking
- `CPUUsageThreshold`: Sustained CPU load post-credential dump can be an indicator

#### AN0295 (Identity Provider)

Sudden valid logins from accounts that previously had credentials dumped but had not authenticated successfully in the past; correlated with timeline of suspected hash cracking

Log sources:

- User Account Authentication: `azure:signinlogs` — `Success logs from high-risk accounts`

Tunable elements:

- `PostDumpTimeWindow`: Detection window after credential dumping to watch for successful logins
- `LoginLocationRisk`: Use IP/geolocation risk scoring to flag unusual access

#### AN0296 (Network Devices)

Offline cracking inferred by subsequent successful CLI or web-based authentications into routers or switches from previously dumped accounts

Log sources:

- User Account Authentication: `networkdevice:syslog` — `config access, authentication logs`

Tunable elements:

- `LogonTimeCorrelation`: Window to link credential theft and reuse
- `SourceDeviceTag`: Filters based on where cracking may have occurred externally

## T1110.003: Password Spraying

- ATT&CK page: https://attack.mitre.org/techniques/T1110/003
- Tactics: credential-access
- Platforms: Containers, ESXi, IaaS, Identity Provider, Linux, Network Devices, Office Suite, SaaS, Windows, macOS
- Object version: 1.8 · modified 2026-11-04

### Description

Adversaries may use a single or small list of commonly used passwords against many different accounts to attempt to acquire valid account credentials. Password spraying uses one password (e.g. 'Password01'), or a small list of commonly used passwords, that may match the complexity policy of the domain. Logins are attempted with that password against many different accounts on a network to avoid account lockouts that would normally occur when brute forcing a single account with many passwords.[12]

Typically, management services over commonly used ports are used when password spraying. Commonly targeted services include the following:

* SSH (22/TCP)
* Telnet (23/TCP)
* FTP (21/TCP)
* NetBIOS / SMB / Samba (139/TCP & 445/TCP)
* LDAP (389/TCP)
* Kerberos (88/TCP)
* RDP / Terminal Services (3389/TCP)
* HTTP/HTTP Management Services (80/TCP & 443/TCP)
* MSSQL (1433/TCP)
* Oracle (1521/TCP)
* MySQL (3306/TCP)
* VNC (5900/TCP)

In addition to management services, adversaries may "target single sign-on (SSO) and cloud-based applications utilizing federated authentication protocols," as well as externally facing email applications, such as Office 365.[8]

In order to avoid detection thresholds, adversaries may deliberately throttle password spraying attempts to avoid triggering security alerting. Additionally, adversaries may leverage LDAP and Kerberos authentication attempts, which are less likely to trigger high-visibility events such as Windows "logon failure" event ID 4625 that is commonly triggered by failed SMB connection attempts.[13]

### Mitigations

#### M1027: Password Policies

Refer to NIST guidelines when creating password policies. [4]

#### M1032: Multi-factor Authentication

Use multi-factor authentication. Where possible, also enable multi-factor authentication on externally facing services.

#### M1036: Account Use Policies

Set account lockout policies after a certain number of failed login attempts to prevent passwords from being guessed. Too strict a policy may create a denial of service condition and render environments un-usable, with all accounts used in the brute force being locked-out. Use conditional access policies to block logins from non-compliant devices or from outside defined organization IP ranges.[5] Consider blocking risky authentication requests, such as those originating from anonymizing services/proxies.[6]

### Detection strategy DET0487: Distributed Password Spraying via Authentication Failures Across Multiple Accounts

- ATT&CK page: https://attack.mitre.org/detectionstrategies/DET0487

#### AN1337 (Linux)

Authentication failures across different accounts using a repeated or similar password via SSH or PAM stack within a short window

Log sources:

- User Account Authentication: `linux:syslog` — `Failed password for invalid user`

Tunable elements:

- `PasswordReusePattern`: Repetition or minor variation of the same password across user attempts
- `IPAggregationWindow`: Length of time to observe distributed spray attempts from single source

#### AN1339 (Identity Provider)

Sign-in failures across enterprise SSO applications or SaaS platforms from same IP address using the same password against multiple user identities

Log sources:

- User Account Authentication: `azure:signinlogs` — `Failure Reason + UserPrincipalName`

Tunable elements:

- `GeoIPAnomalyCheck`: Use geolocation mismatches to strengthen signal
- `FailedUserRatio`: Proportion of total user base affected to filter noise

#### AN1340 (Network Devices)

Authentication failure logs on routers/switches showing repeated use of default or common passwords across multiple accounts

Log sources:

- User Account Authentication: `networkdevice:syslog` — `AAA or TACACS authentication failures`

Tunable elements:

- `AuthFailureBurst`: Cluster of failed attempts in short period indicating spray
- `InterfaceFilter`: Limit detection to console/SSH vs web UI interfaces

#### AN1341 (Containers)

Repeated failed authentication attempts to container APIs, control planes, or login shells across many user names using same password

Log sources:

- User Account Authentication: `kubernetes:audit` — `Failed login`

Tunable elements:

- `OrchestrationScope`: Detect spray attempts scoped to single pod vs full cluster
- `ServiceAccountFilter`: Limit detection to non-service accounts to reduce noise

## T1110.004: Credential Stuffing

- ATT&CK page: https://attack.mitre.org/techniques/T1110/004
- Tactics: credential-access
- Platforms: Containers, ESXi, IaaS, Identity Provider, Linux, macOS, Network Devices, Office Suite, SaaS, Windows
- Object version: 1.7 · modified 2026-05-12

### Description

Adversaries may use credentials obtained from breach dumps of unrelated accounts to gain access to target accounts through credential overlap. Occasionally, large numbers of username and password pairs are dumped online when a website or service is compromised and the user account credentials accessed. The information may be useful to an adversary attempting to compromise accounts by taking advantage of the tendency for users to use the same passwords across personal and business accounts.

Credential stuffing is a risky option because it could cause numerous authentication failures and account lockouts, depending on the organization's login failure policies.

Typically, management services over commonly used ports are used when stuffing credentials. Commonly targeted services include the following:

* SSH (22/TCP)
* Telnet (23/TCP)
* FTP (21/TCP)
* NetBIOS / SMB / Samba (139/TCP & 445/TCP)
* LDAP (389/TCP)
* Kerberos (88/TCP)
* RDP / Terminal Services (3389/TCP)
* HTTP/HTTP Management Services (80/TCP & 443/TCP)
* MSSQL (1433/TCP)
* Oracle (1521/TCP)
* MySQL (3306/TCP)
* VNC (5900/TCP)

In addition to management services, adversaries may "target single sign-on (SSO) and cloud-based applications utilizing federated authentication protocols," as well as externally facing email applications, such as Office 365.[8]

### Mitigations

#### M1018: User Account Management

Proactively reset accounts that are known to be part of breached credentials either immediately, or after detecting bruteforce attempts.

#### M1027: Password Policies

Refer to NIST guidelines when creating password policies. [4]

#### M1032: Multi-factor Authentication

Use multi-factor authentication. Where possible, also enable multi-factor authentication on externally facing services.

#### M1036: Account Use Policies

Set account lockout policies after a certain number of failed login attempts to prevent passwords from being guessed. Too strict a policy may create a denial of service condition and render environments un-usable, with all accounts used in the brute force being locked-out. Use conditional access policies to block logins from non-compliant devices or from outside defined organization IP ranges.[5] Consider blocking risky authentication requests, such as those originating from anonymizing services/proxies.[6]

### Detection strategy DET0460: Credential Stuffing Detection via Reused Breached Credentials Across Services

- ATT&CK page: https://attack.mitre.org/detectionstrategies/DET0460

#### AN1263 (Linux)

Rapid login failures across different users from a single IP address, targeting SSH or PAM login with distinct username-password pairs

Log sources:

- User Account Authentication: `linux:syslog` — `SSH failed login`

Tunable elements:

- `LoginFailureRatio`: Ratio of failed logins per unique user attempted
- `AuthServiceFilter`: Restrict detection to certain protocols (e.g., sshd, login, su)

#### AN1265 (Identity Provider)

Same source IP performing multiple authentication attempts using known breached username/password combinations across different identities in Azure AD, Okta, or Duo

Log sources:

- User Account Authentication: `azure:signinlogs` — `status = failure`

Tunable elements:

- `BreachedCredentialSourceMatch`: Optional enrichment using known leaked credentials database
- `SSOServiceScope`: Targeting only federated or hybrid identity auth flows

#### AN1267 (Network Devices)

Router/firewall/syslog logs showing authentication failures with unique usernames and reused credentials from same source IP

Log sources:

- User Account Authentication: `networkdevice:syslog` — `AAA, RADIUS, or TACACS authentication`

Tunable elements:

- `AuthProtocolFilter`: Limit detection to interactive logins rather than SNMP/RPC
- `FailedAuthBurst`: Detection trigger when failure rate exceeds normal profile

#### AN1268 (Containers)

Credential stuffing attempts against Kubernetes API or containerized login shells using stolen or leaked user credentials

Log sources:

- User Account Authentication: `kubernetes:apiserver` — `authentication.k8s.io/v1beta1`

Tunable elements:

- `PodAccessScope`: Detect attempts across multiple pods/namespaces using same IP
- `CredentialSetSize`: Number of username/password pairs used in attack attempt

#### AN1270 (IaaS)

Burst of failed login attempts across VM instances using leaked credential pairs from single IP in public cloud environments

Log sources:

- User Account Authentication: `AWS:CloudTrail` — `eventName=ConsoleLogin | eventType=AwsConsoleSignIn`

Tunable elements:

- `InstanceIDScope`: Define if detection should group logins per host or across cluster
- `IPBehaviorHistory`: Correlate against past IP reputation or behavioral profiles

## References

1. Hacquebord, F., Remorin, L. (2020, December 17). Pawn Storm’s Lack of Sophistication as a Strategy. Retrieved January 13, 2021. https://www.trendmicro.com/en_us/research/20/l/pawn-storm-lack-of-sophistication-as-a-strategy.html
2. Joe Slowik. (2018, October 12). Anatomy of an Attack: Detecting and Defeating CRASHOVERRIDE. Retrieved December 18, 2020. https://www.dragos.com/wp-content/uploads/CRASHOVERRIDE2018.pdf
3. Hayden Evans. (2024, April 4). Health Care Social Engineering Campaign. Retrieved May 22, 2025. https://www.reliaquest.com/blog/health-care-social-engineering-campaign/
4. Grassi, P., et al. (2017, December 1). SP 800-63-3, Digital Identity Guidelines. Retrieved January 16, 2019. https://pages.nist.gov/800-63-3/sp800-63b.html
5. Microsoft. (2022, December 14). Conditional Access templates. Retrieved February 21, 2023. https://learn.microsoft.com/en-us/azure/active-directory/conditional-access/concept-conditional-access-policy-common
6. Moussa Diallo and Brett Winterford. (2024, April 26). How to Block Anonymizing Services using Okta. Retrieved May 28, 2024. https://sec.okta.com/blockanonymizers
7. Cylance. (2014, December). Operation Cleaver. Retrieved September 14, 2017. https://web.archive.org/web/20200302085133/https://www.cylance.com/content/dam/cylance/pages/operation-cleaver/Cylance_Operation_Cleaver_Report.pdf
8. US-CERT. (2018, March 27). TA18-068A Brute Force Attacks Conducted by Cyber Actors. Retrieved October 2, 2019. https://www.us-cert.gov/ncas/alerts/TA18-086A
9. Cybercrime & Digital Threat Team. (2020, February 13). Emotet Now Spreads via Wi-Fi. Retrieved February 16, 2022. https://www.trendmicro.com/vinfo/us/security/news/cybercrime-and-digital-threats/emotet-now-spreads-via-wi-fi
10. US-CERT. (2018, April 20). Alert (TA18-106A) Russian State-Sponsored Cyber Actors Targeting Network Infrastructure Devices. Retrieved October 19, 2020. https://www.us-cert.gov/ncas/alerts/TA18-106A
11. Wikipedia. (n.d.). Password cracking. Retrieved December 23, 2015. https://en.wikipedia.org/wiki/Password_cracking
12. Thyer, J. (2015, October 30). Password Spraying & Other Fun with RPCCLIENT. Retrieved April 25, 2017. http://www.blackhillsinfosec.com/?p=4645
13. Microsoft Threat Intelligence. (2024, October 31). Chinese threat actor Storm-0940 uses credentials from password spray attacks from a covert network. Retrieved June 4, 2025. https://www.microsoft.com/en-us/security/blog/2024/10/31/chinese-threat-actor-storm-0940-uses-credentials-from-password-spray-attacks-from-a-covert-network/

## Project provenance

STD-ATTACK-001 · The MITRE Corporation. © 2026 The MITRE Corporation. This work is reproduced and distributed with the permission of The MITRE Corporation. MITRE ATT&CK and ATT&CK are registered trademarks of The MITRE Corporation. Licensed under the ATT&CK Terms of Use reproduced in LICENSE.txt in this directory.
