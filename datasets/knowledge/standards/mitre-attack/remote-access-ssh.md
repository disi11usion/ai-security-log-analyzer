# MITRE ATT&CK remote access: SSH and External Remote Services

> Project provenance — STD-ATTACK-003. Source: MITRE ATT&CK Enterprise v20.1 STIX 2.1 data, https://github.com/mitre-attack/attack-stix-data/blob/a8db2f52eb933c9c99060c123e088b3326d3a607/enterprise-attack/enterprise-attack-20.1.json (SHA-256 539a843a7b53ed9749740b2123dddae3726b1a4831841c32aca740b011b910b5). © 2026 The MITRE Corporation. This work is reproduced and distributed with the permission of The MITRE Corporation. MITRE ATT&CK and ATT&CK are registered trademarks of The MITRE Corporation. Licensed under the ATT&CK Terms of Use reproduced in LICENSE.txt in this directory. MITRE prose is reproduced without rewording; headings, reference numbering and link targets were adapted, procedure examples were omitted, and only analytics for Linux, network, container, cloud, identity-provider or pre-compromise platforms are included.

## T1021: Remote Services

- ATT&CK page: https://attack.mitre.org/techniques/T1021
- Tactics: lateral-movement
- Platforms: Linux, macOS, Windows, IaaS, ESXi
- Object version: 1.6 · modified 2026-11-03

### Description

Adversaries may use [Valid Accounts](https://attack.mitre.org/techniques/T1078) to log into a service that accepts remote connections, such as telnet, SSH, and VNC. The adversary may then perform actions as the logged-on user.

In an enterprise environment, servers and workstations can be organized into domains. Domains provide centralized identity management, allowing users to log in using one set of credentials across the entire network. If an adversary is able to obtain a set of valid domain credentials, they could log in to many different machines using remote access protocols such as secure shell (SSH) or remote desktop protocol (RDP).[1][2] They could also log in to accessible SaaS or IaaS services, such as those that federate their identities to the domain, or management platforms for internal virtualization environments such as VMware vCenter. 

Legitimate applications (such as [Software Deployment Tools](https://attack.mitre.org/techniques/T1072) and other administrative programs) may utilize [Remote Services](https://attack.mitre.org/techniques/T1021) to access remote hosts. For example, Apple Remote Desktop (ARD) on macOS is native software used for remote management. ARD leverages a blend of protocols, including [VNC](https://attack.mitre.org/techniques/T1021/005) to send the screen and control buffers and [SSH](https://attack.mitre.org/techniques/T1021/004) for secure file transfer.[3][4][5] Adversaries can abuse applications such as ARD to gain remote code execution and perform lateral movement. In versions of macOS prior to 10.14, an adversary can escalate an SSH session to an ARD session which enables an adversary to accept TCC (Transparency, Consent, and Control) prompts without user interaction and gain access to data.[6][7][4]

### Mitigations

#### M1018: User Account Management

Limit the accounts that may use remote services. Limit the permissions for accounts that are at higher risk of compromise; for example, configure SSH so users can only run specific programs.

#### M1027: Password Policies

Do not reuse local administrator account passwords across systems. Ensure password complexity and uniqueness such that the passwords cannot be cracked or guessed.

#### M1032: Multi-factor Authentication

Use multi-factor authentication on remote service logons where possible.

#### M1035: Limit Access to Resource Over Network

Prevent unnecessary remote access to file shares, hypervisors, sensitive systems, etc. Mechanisms to limit access may include use of network concentrators, RDP gateways, etc.[8]

#### M1042: Disable or Remove Feature or Program

If remote services, such as the ability to make direct connections to cloud virtual machines, are not required, disable these connection types where feasible. On ESXi servers, consider enabling lockdown mode, which disables direct access to an ESXi host and requires that the host be managed remotely using vCenter.[9][10]

#### M1047: Audit

Perform audits or scans of systems, permissions, insecure software, insecure configurations, etc. to identify potential weaknesses.

### Detection strategy DET0269: Behavioral Detection Strategy for Remote Service Logins and Post-Access Activity

- ATT&CK page: https://attack.mitre.org/detectionstrategies/DET0269

#### AN0751 (Linux)

SSH session from new source IP followed by interactive shell or privilege escalation (e.g., sudo, su) and outbound lateral connection.

Log sources:

- Logon Session Creation: `linux:syslog` — `sshd: Accepted password/publickey`
- Command Execution: `auditd:SYSCALL` — `execve, USER_CMD`

Tunable elements:

- `SourceIP`: Limit to new/unexpected SSH source IPs
- `CommandList`: Flag suspicious post-SSH command patterns

#### AN0753 (IaaS)

Use of cloud-based bastion or VM console session followed by commands that initiate outbound SSH or RDP sessions from the cloud instance to other environments.

Log sources:

- Logon Session Creation: `AWS:CloudTrail` — `AWS ConsoleLogin, StartSession`
- Network Connection Creation: `AWS:VPCFlowLogs` — `Outbound connections to port 22, 3389`

Tunable elements:

- `SourceAssetTag`: Limit detection to cloud admin/bastion hosts
- `TargetPortList`: Define critical remote service ports to flag

#### AN0754 (ESXi)

vSphere API logins (vimService) or SSH to ESXi host followed by unauthorized shell commands or lateral remote logins from the ESXi host.

Log sources:

- Logon Session Creation: `esxi:vmkernel` — `vim.fault.*, DCUI login, SSH shell`
- Command Execution: `esxi:shell` — `Command execution trace`

Tunable elements:

- `SessionType`: Filter by DCUI, SSH, vSphere API
- `CommandPattern`: Watch for remote access tool invocations (e.g., netcat, ssh)

## T1021.004: SSH

- ATT&CK page: https://attack.mitre.org/techniques/T1021/004
- Tactics: lateral-movement
- Platforms: ESXi, Linux, macOS, Windows
- Object version: 1.4 · modified 2026-11-03

### Description

Adversaries may use [Valid Accounts](https://attack.mitre.org/techniques/T1078) to log into remote machines using Secure Shell (SSH). The adversary may then perform actions as the logged-on user.

SSH is a protocol that allows authorized users to open remote shells on other computers. Many Linux and macOS versions come with SSH installed by default, although typically disabled until the user enables it. On ESXi, SSH can be enabled either directly on the host (e.g., via `vim-cmd hostsvc/enable_ssh`) or via vCenter.[11][12][13] Modern versions of Windows include a built-in SSH server and client.[14] The SSH server can be configured to use standard password authentication or public-private keypairs in lieu of or in addition to a password. In this authentication scenario, the user’s public key must be in a special file on the computer running the server that lists which keypairs are allowed to log in as that user (i.e., [SSH Authorized Keys](https://attack.mitre.org/techniques/T1098/004)).

### Mitigations

#### M1018: User Account Management

Limit which user accounts are allowed to login via SSH.

#### M1032: Multi-factor Authentication

Require multi-factor authentication for SSH connections wherever possible, such as password protected SSH keys.

#### M1042: Disable or Remove Feature or Program

Disable the SSH daemon on systems that do not require it, especially ESXi servers. For macOS, ensure Remote Login is disabled under Sharing Preferences.[15]

### Detection strategy DET0596: Behavioral Detection of Remote SSH Logins Followed by Post-Login Execution

- ATT&CK page: https://attack.mitre.org/detectionstrategies/DET0596

#### AN1638 (Linux)

SSH login from a remote system (via sshd), followed by user context execution of suspicious binaries or privilege escalation behavior.

Log sources:

- Process Creation: `auditd:EXECVE` — `EXECVE`
- Logon Session Creation: `linux:syslog` — `None`
- Network Traffic Flow: `NSM:Flow` — `TCP port 22 traffic`

Tunable elements:

- `TimeWindow`: Defines correlation window from login to first post-SSH process (e.g., 60s)
- `SuspiciousProcessList`: List of binaries considered unusual in SSH context (e.g., nc, base64, bash -i)
- `UsernameFilter`: Accounts of interest for SSH logins (e.g., root, admin)

#### AN1640 (ESXi)

SSH login via hostd or `/var/log/auth.log`, followed by CLI access to host shell or file manipulation in restricted areas.

Log sources:

- Logon Session Metadata: `esxi:auth` — `None`
- Command Execution: `esxi:shell` — `None`
- Network Traffic Flow: `esxi:vmkernel` — `port 22 access`

Tunable elements:

- `AllowedUsers`: Legitimate SSH users to this host
- `TimeWindow`: Correlate SSH login and unauthorized commands or shell access
- `CommandList`: Flag commands like esxcli, rm, chmod post-login

## T1133: External Remote Services

- ATT&CK page: https://attack.mitre.org/techniques/T1133
- Tactics: persistence, initial-access
- Platforms: Containers, Linux, macOS, Windows
- Object version: 2.5 · modified 2026-05-12

### Description

Adversaries may leverage external-facing remote services to initially access and/or persist within a network. Remote services such as VPNs, Citrix, and other access mechanisms allow users to connect to internal enterprise network resources from external locations. There are often remote service gateways that manage connections and credential authentication for these services. Services such as [Windows Remote Management](https://attack.mitre.org/techniques/T1021/006) and [VNC](https://attack.mitre.org/techniques/T1021/005) can also be used externally.[16]

Access to [Valid Accounts](https://attack.mitre.org/techniques/T1078) to use the service is often a requirement, which could be obtained through credential pharming or by obtaining the credentials from users after compromising the enterprise network.[17] Access to remote services may be used as a redundant or persistent access mechanism during an operation.

Access may also be gained through an exposed service that doesn’t require authentication. In containerized environments, this may include an exposed Docker API, Kubernetes API server, kubelet, or web application such as the Kubernetes dashboard.[18][19]

Adversaries may also establish persistence on network by configuring a Tor hidden service on a compromised system. Adversaries may utilize the tool `ShadowLink` to facilitate the installation and configuration of the Tor hidden service. Tor hidden service is then accessible via the Tor network because `ShadowLink` sets up a .onion address on the compromised system. `ShadowLink` may be used to forward any inbound connections to RDP, allowing the adversaries to have remote access.[20] Adversaries may get `ShadowLink` to persist on a system by masquerading it as an MS Defender application.[21]

### Mitigations

#### M1021: Restrict Web-Based Content

Restrict all traffic to and from public Tor nodes. [22]

#### M1030: Network Segmentation

Deny direct remote access to internal systems through the use of network proxies, gateways, and firewalls.

#### M1032: Multi-factor Authentication

Use strong two-factor or multi-factor authentication for remote service accounts to mitigate an adversary's ability to leverage stolen credentials, but be aware of [Multi-Factor Authentication Interception](https://attack.mitre.org/techniques/T1111) techniques for some two-factor authentication implementations.

#### M1035: Limit Access to Resource Over Network

Limit access to remote services through centrally managed concentrators such as VPNs and other managed remote access systems.

#### M1042: Disable or Remove Feature or Program

Disable or block remotely available services that may be unnecessary.

### Detection strategy DET0354: Behavior-chain detection for T1133 External Remote Services across Windows, Linux, macOS, Containers

- ATT&CK page: https://attack.mitre.org/detectionstrategies/DET0354

#### AN1005 (Linux)

Repeated SSH, VPN, or RDP gateway authentication attempts from external IPs → subsequent successful logon → remote shell or lateral movement activity (e.g., scp/sftp).

Log sources:

- Logon Session Metadata: `auditd:SYSCALL` — `ssh logins or execve of remote commands`
- Application Log Content: `NSM:Connections` — `Failed password or accepted password for SSH users`
- Network Connection Creation: `NSM:Flow` — `connection: Inbound connections to SSH or VPN ports`

Tunable elements:

- `KnownSSHClients`: Legitimate IPs or client fingerprints for SSH/VPN.
- `FailedLogonThreshold`: Number of failed SSH logins to trigger alert.
- `TimeWindow`: Correlation window for failed attempts and success.

#### AN1007 (Containers)

Connections to exposed container services (e.g., Docker API, Kubernetes API server) from unauthorized external IPs → abnormal container creation/start → lateral activity within cluster nodes.

Log sources:

- Application Log Content: `ApplicationLog:API` — `Docker/Kubernetes API access from external sources`
- Logon Session Metadata: `kubernetes:audit` — `Unauthorized container creation or kubelet exec logs`
- Network Connection Creation: `NSM:Flow` — `External access to container ports (2375, 6443)`

Tunable elements:

- `AllowedCIDRs`: Approved external IP ranges for container APIs.
- `TimeWindow`: Correlation window for API calls and container starts.

## References

1. SSH.COM. (n.d.). SSH (Secure Shell). Retrieved March 23, 2020. https://www.ssh.com/ssh
2. Microsoft. (n.d.). Remote Desktop Services. Retrieved June 1, 2016. https://technet.microsoft.com/en-us/windowsserver/ee236407.aspx
3. Apple. (n.d.). Use MDM to enable Remote Management in macOS. Retrieved September 23, 2021. https://support.apple.com/en-us/HT209161
4. Apple. (n.d.). Use the kickstart command-line utility in Apple Remote Desktop. Retrieved September 23, 2021. https://support.apple.com/en-us/HT201710
5. Apple. (n.d.). Apple Remote Desktop Administrator Guide Version 3.3. Retrieved October 5, 2021. https://images.apple.com/remotedesktop/pdf/ARD_Admin_Guide_v3.3.pdf
6. Jake Nicastro, Willi Ballenthin. (2019, October 9). Living off the Orchard: Leveraging Apple Remote Desktop for Good and Evil. Retrieved August 16, 2021. https://www.fireeye.com/blog/threat-research/2019/10/leveraging-apple-remote-desktop-for-good-and-evil.html
7. Dan Borges. (2019, July 21). MacOS Red Teaming 206: ARD (Apple Remote Desktop Protocol). Retrieved September 10, 2021. http://lockboxx.blogspot.com/2019/07/macos-red-teaming-206-ard-apple-remote.html
8. Nital Ruzin and Omer Kidron. (2024, May 15). ESXi Ransomware Attacks: Evolution, Impact, and Defense Strategy. Retrieved April 4, 2025. https://www.sygnia.co/blog/esxi-ransomware-attacks/
9. Alex Marvi, Greg Blaum, and Ron Craft. (2023, June 28). Detection, Containment, and Hardening Opportunities for Privileged Guest Operations, Anomalous Behavior, and VMCI Backdoors on Compromised VMware Hosts. Retrieved March 26, 2025. https://cloud.google.com/blog/topics/threat-intelligence/vmware-detection-containment-hardening
10. Broadcom. (2025, February 12). Enabling or disabling Lockdown mode on an ESXi host. Retrieved March 27, 2025. https://knowledge.broadcom.com/external/article/336894/enabling-or-disabling-lockdown-mode-on-a.html
11. Zhongyuan Hau (Aaron), Ren Jie Yow, and Yoav Mazor. (2025, January 21). ESXi Ransomware Attacks: Stealthy Persistence through. Retrieved March 27, 2025. https://www.sygnia.co/blog/esxi-ransomware-ssh-tunneling-defense-strategies/
12. Junestherry Dela Cruz. (2022, January 24). Analysis and Impact of LockBit Ransomware’s First Linux and VMware ESXi Variant. Retrieved March 26, 2025. https://www.trendmicro.com/en_us/research/22/a/analysis-and-Impact-of-lockbit-ransomwares-first-linux-and-vmware-esxi-variant.html
13. Abigail See, Zhongyuan (Aaron) Hau, Ren Jie Yow, Yoav Mazor, Omer Kidron, and Oren Biderman. (2025, February 4). The Anatomy of Abyss Locker Ransomware Attack. Retrieved April 4, 2025. https://www.sygnia.co/blog/abyss-locker-ransomware-attack-analysis/
14. Windows. (2024, May 29). Tutorial: SSH in Windows Terminal. Retrieved September 17, 2026. https://learn.microsoft.com/en-us/windows/terminal/tutorials/ssh
15. Sarah Edwards. (2020, April 30). Analysis of Apple Unified Logs: Quarantine Edition [Entry 6] – Working From Home? Remote Logins. Retrieved August 19, 2021. https://sarah-edwards-xzkc.squarespace.com/blog/2020/4/30/analysis-of-apple-unified-logs-quarantine-edition-entry-6-working-from-home-remote-logins
16. Apple Support. (n.d.). Set up a computer running VNC software for Remote Desktop. Retrieved August 18, 2021. https://support.apple.com/guide/remote-desktop/set-up-a-computer-running-vnc-software-apdbed09830/mac
17. Adair, S. (2015, October 7). Virtual Private Keylogging: Cisco Web VPNs Leveraged for Access and Persistence. Retrieved March 20, 2017. https://www.volexity.com/blog/2015/10/07/virtual-private-keylogging-cisco-web-vpns-leveraged-for-access-and-persistence/
18. Remillano II, A., et al. (2020, June 20). XORDDoS, Kaiji Variants Target Exposed Docker Servers. Retrieved April 5, 2021. https://www.trendmicro.com/en_us/research/20/f/xorddos-kaiji-botnet-malware-variants-target-exposed-docker-servers.html
19. Chen, J. et al. (2021, February 3). Hildegard: New TeamTNT Cryptojacking Malware Targeting Kubernetes. Retrieved April 5, 2021. https://unit42.paloaltonetworks.com/hildegard-malware-teamtnt/
20. Microsoft Threat Intelligence. (2025, February 12). The BadPilot campaign: Seashell Blizzard subgroup conducts multiyear global access operation. Retrieved June 18, 2025. https://www.microsoft.com/en-us/security/blog/2025/02/12/the-badpilot-campaign-seashell-blizzard-subgroup-conducts-multiyear-global-access-operation/?ref=thestack.technology
21. Microsoft Threat Intelligence. (2023, December 7). Russian threat actors dig in, prepare to seize on war fatigue. Retrieved June 18, 2025. https://www.microsoft.com/en-us/security/security-insider/intelligence-reports/russian-threat-actors-dig-in-prepare-to-seize-on-war-fatigue
22. CISA, FBI. (2020, July 1). Defending Against Malicious Cyber Activity Originating from Tor . Retrieved June 20, 2025. https://www.cisa.gov/sites/default/files/publications/AA20-183A_Defending_Against_Malicious_Cyber_Activity_Originating_from_Tor_S508C.pdf

## Project provenance

STD-ATTACK-003 · The MITRE Corporation. © 2026 The MITRE Corporation. This work is reproduced and distributed with the permission of The MITRE Corporation. MITRE ATT&CK and ATT&CK are registered trademarks of The MITRE Corporation. Licensed under the ATT&CK Terms of Use reproduced in LICENSE.txt in this directory.
