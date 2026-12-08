# High-Speed Network DDoS Attack Detection: A Survey

> Project provenance — PAPER-008. Authors: Rana M. Abdul Haseeb-ur-rehman; Azana Hafizah Mohd Aman; Mohammad Kamrul Hasan; Khairul Akram Zainol Ariffin; Abdallah Namoun; Ali Tufail; Ki-Hyung Kim. Sensors (Basel, Switzerland), 2023. DOI: https://doi.org/10.3390/s23156850. © 2023 by the authors. License: [CC-BY-4.0](https://creativecommons.org/licenses/by/4.0/). Converted from the PMC deposited journal JATS. Original article wording is retained; formatting is adapted, and unavailable or excluded assets are marked. Source: https://pmc.ncbi.nlm.nih.gov/articles/PMC10422513/.

> Part 2 of 2. Section range: Table 4 Article floats · Table 5 Article floats · Table 6 Article floats · Table 7 Article floats · Table 8 Article floats.

**Table 4**

Comparison of DDoS attack Prevention Tools.

| Ref# | Tools | Attacks | Outcome |
| --- | --- | --- | --- |
| [73] | SolarWinds SEM Tool | It is a software to detect and prevent the DDOS attack | SEM’s mechanism for maintaining logs and events that helpful for post-breach investigations and DDoS mitigation. |
| [74] | HULK | It produces single and unclear traffic | It fails to hide identity. It can block traffic via HULK. |
| [75] | Tor’s Hammer | Apache and IIS server | Tors hammer implements a DoS attack using a slow POST attack and HTML posts at a slow rate within the same session (actual rates of random selection is 0.5–3 s). |
| [76] | Slow loris | DDOS attacks on HTTP traffic | To prevention of DDOS attacks, HTTP traffic data sent to the target server. |
| [77] | Low Orbit Ion Cannon (LOIC) | DOS attacks on UDP, TCP, and HTTP traffic | LOIC checks the network stress and malware authors create the virus. |
| [78] | XOIC | DoS attack on Internet Control Message Protocol | In XOIC, this is a tool to block the attack. |

**Table 5**

The studies of DDoS attacks in a high-speed network.

| Year | Article | Main Features | Advantages | Weakness |
| --- | --- | --- | --- | --- |
| 2018 | [52] | The author proposed a three-layer module DDOS attack identification, delivery module flow table, and traffic identification | The applied SVM to DDoS traffic identification. | The flow table delivery module is needed to improve. |
| 2018 | [53] | For DDoS mitigation, traffic MoonPol | High-performance packet processors used by policers like DPDK. | The small number of packets that randomly falls into subnets of limited ranges. |
| 2018 | [82] | A non-parametric methodology in the data stream | Statistical based,distance-based detection. | Not optimized to find anomalies. |
| 2018 | [83] | The present Time Path’s performance (XDP) | Just-in-time (JIT), kernel hook. | It is needed to capture the packets at a high data rate. |
| 2019 | [55] | Detection of DDoS attacks at the application layer | Analysis about HTTP DDOS monitoring, detection, mitigation, and prevention. | This study does not consider high-speed networks. |
| 2019 | [84] | The Big-Flow classification model | Network traffic dataset, scalable. | Does not consider the packet drop ratio. |
| 2019 | [85] | Data-driven cyber-security is used for internet traffic analysis | Cybersecurity, network traffic analysis, machine learning (ML), and social scam detection. | Research is required for extensive data networks, domain knowledge of traffic monitoring. |
| 2019 | [86] | To build the rule of DDOS mitigation in smart NICs on offloading the edge server | Smart NICs can help mitigate the network load on congested servers | Smart NICs reduce the effectiveness of server resources. |
| 2020 | [58] | Extended Berkeley packet filter and express data path | Packet filtering | Does not consider the packet drop ratio. |
| 2020 | [59] | DDoS detection schema | Incoming flows, packet symmetry ratio. | Does not consider delay time |
| 2020 | [80] | A VLSTM learning model | Reconstruction loss, classification loss, and divergence loss. | Anomaly detection tasks are still challenging for imbalanced data. |
| 2020 | [81] | Extended Barkley packet filtering (eBPF) and express data path | Network monitoring, network traffic analysis. | Does not deal with big data. |
| 2020 | [87] | Open-source Intrusion Detection System: Snort and Suricata | Speed of packet processing, packet drop ratio, the accurateness of detection. | Does not consider the extensive data on the network. |
| 2020 | [88] | Experiment with a Linux subsystem to track containerized user-space programs | Interpledge, eBPF, Profiling, Tracing. | It is not created for an end-to-end view of a distributed system. |
| 2021 | [64] | To suggest a new malicious classification scheme based on the Long Short-Term Memory (LSTM) model | LSTM, accuracy, throughput. Traffic classification, artificial intelligence, malicious traffic. | Using upcoming learning strategies, the metric selection for LSTM can be made accurately. |
| 2021 | [65] | This article proposed a new Learning Design Discussion Model (LDDM) | Lower false positive and false negative rates. DDoS attacks. | Still improve the detection accuracy on high-speed data 100 Gbps network. |
| 2021 | [79] | To estimate the flow size of encrypted data at multi-Gbps line rates | Deep Packet Inspection, multi-Gbps line, VPN-buffered traffic. | Still improve the detection accuracy on high-speed data 100 Gbps network. |
| 2021 | [89] | Estimate the overall number of unique components or different k-constant items in a flow across various traffic measurement | Filter out duplicates, sample the elements, and store the sampled traffic data in off-chip memory using it on memory. | Cannot detect distributed denial of service attacks and scanners. |
| 2021 | [90] | In this paper, we develop and deploy a full-packet capture in (FPC-NM) systems | Packet reception, data packet storage, and log management. | Up to 40 Gbs, 70 Gbs, and 100 Gbs are not included. |
| 2021 | [91] | To eliminate errors and produce a custom binary for specific network | Code-optimization approaches. | Does not continue the packet processing at 100 Gbps. |
| 2022 | [68] | The algorithm monitors the CPU time used by every connection and the statistical method used for attack detection | System Calls information is container-based on Linux eBPF at the host level. | This algorithm considers only Dos attacks, not DDoS attacks. |
| 2022 | [69] | Signature-based techniques for DDoS mitigation and utilization of Packet generation algorithms (PGA) for attack execution | Full-fledged IDS/IPS solutions like Snort Suricata. | To unlock the full potential of eBPF and XDP (cross-compiling, modularity). |
| 2022 | [92] | NetFPGA SUME approach used for packet filtering and mitigation of volumetric DDOS attack | Packet filtering has been performed in HSN using a single core of CPU. | A 100 Gbit/s data path provides an excellent testing environment. |
| 2022 | [93] | HARNESS schedule and serve as control plane USRs in terms of delay tolerant and delay-sensitive to authenticate H.A. services. | XDP and eBPF use for coherent and optimized end-to-end working. | Does not consider the packet drop ratio. |

**Table 6**

The comparison of irregular traffic pattern detection.

| Article | Detection Technique | Traffic Monitoring | Packet Filtering | NICs | Traffic Flow |
| --- | --- | --- | --- | --- | --- |
| [58] | Kubernetes | Offline | Yes, eBPF/XDP | NA | NA |
| [62] | Kernel JIT/translator | Offline | Yes (eBPF/XDP) | Smart NICs | NA |
| [80] | Vibrational LSTM | Online | No | NA | Long/Short-Term |
| [81] | P4 language | Online | Yes, eBPF/XDP | Smart NICs | NA |
| [84] | Big Flow | Online | No | 10 GB/s | Big flow |
| [87] | Snort, Suricata | Offline | Yes | 100 | Long/Short-Term |
| [88] | PMDA modules | Offline | Yes (BPF) | - | - |
| [94] | hXDP | Online | Yes (eBPF) | 100 Gbps | Big flow |
| [95] | XDP | - | Bpf, eBPF, XDP | - | Long/Short Term |

**Table 7**

Objective function of irregular traffic pattern.

| Objective Functions | Description | References |
| --- | --- | --- |
| End to End time | This one path direction calculated as time from source to destination. | [99] |
| Packet drop | Packet drops or packet loss can occur during network traffic congestion, hardware problems, and software viruses. | [100] |
| Packet processing speed | The rate of data flow is across the network. | [101] |
| Detection accuracy | Detection accuracy implies the agreement between the actual and detection values. | [102] |
| Scalability | Scalability is a system, model, or function characteristic to elaborate the ability to manage the work. | [103] |
| Delay time | Calculating the time duration of a packet transferring from source to destination. | [104] |

**Table 8**

High-speed network issues.

| Year [rowspan=2] | Reference [rowspan=2] | DDOS Attack [rowspan=2] | Network Issues [colspan=7] |  |  |  |  |  |  |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| Data Processing | Traffic Monitoring | Packet Filtering | Traffic Flow | Packet Drop | Response Time | Packet Size |  |  |  |
| 2018 [rowspan=5] | [4] | Application, volume base [rowspan=5] | ✔ | ✔ | ✗ | ✔ | ✗ | ✔ | ✗ |
| [7] | ✔ | ✔ | ✔ | ✔ | ✗ | ✔ | ✔ |  |  |
| [52] | ✔ | ✔ | ✔ | ✔ | ✗ | ✗ | ✗ |  |  |
| [53] | ✔ | ✗ | ✔ | ✔ | ✔ | ✗ | ✔ |  |  |
| [54] | ✗ | ✔ | ✗ | ✔ | ✗ | ✗ | ✗ |  |  |
| 2019 [rowspan=3] | [55] | Application layer [rowspan=3] | ✔ | ✔ | ✗ | ✔ | ✗ | ✔ | ✔ |
| [56] | ✗ | ✔ | ✔ | ✔ | ✗ | ✔ | ✔ |  |  |
| [50] | ✔ | ✔ | ✗ | ✔ | ✗ | ✗ | ✔ |  |  |
| 2020 [rowspan=6] | [57] | Application layer [rowspan=6] | ✗ | ✔ | ✔ | ✔ | ✗ | ✔ | ✗ |
| [58] | ✔ | ✔ | ✔ | ✔ | ✗ | ✗ | ✗ |  |  |
| [45] | ✗ | ✔ | ✗ | ✔ | ✗ | ✗ | ✗ |  |  |
| [59] | ✔ | ✔ | ✔ | ✔ | ✗ | ✔ | ✗ |  |  |
| [60] | ✔ | ✔ | ✔ | ✔ | ✔ | ✔ | ✔ |  |  |
| [61] | ✔ | ✔ | ✗ | ✗ | ✗ | ✔ | ✗ |  |  |
| 2021 [rowspan=7] | [51] | Application, transport layer [rowspan=7] | ✔ | ✔ | ✗ | ✔ | ✗ | ✔ | ✔ |
| [62] | ✔ | ✔ | ✗ | ✗ | ✗ | ✔ | ✗ |  |  |
| [63] | ✔ | ✔ | ✔ | ✗ | ✗ | ✔ | ✗ |  |  |
| [64] | ✔ | ✔ | ✔ | ✔ | ✗ | ✔ | ✗ |  |  |
| [65] | ✔ | ✔ | ✔ | ✔ | ✗ | ✔ | ✔ |  |  |
| [66] | ✗ | ✗ | ✗ | ✔ | ✗ | ✔ | ✔ |  |  |
| [67] | ✔ | ✗ | ✔ | ✔ | ✔ | ✔ | ✔ |  |  |
| 2022 [rowspan=5] | [12] | Application layer [rowspan=5] | ✔ | ✗ | ✗ | ✔ | ✔ | ✔ | ✔ |
| [16] | ✔ | ✔ | ✔ | ✔ | ✔ | ✔ | ✔ |  |  |
| [17] | ✔ | ✔ | ✔ | ✔ | ✔ | ✔ | ✔ |  |  |
| [18] | ✗ | ✔ | ✔ | ✔ | ✔ | ✔ | ✗ |  |  |
| [69] | ✔ | ✔ | ✔ | ✗ | ✔ | ✔ | ✗ |  |  |
