# MeCoLog: Meta-contrastive learning for cross-system few-shot log-based anomaly detection

> Project provenance — PAPER-015. Authors: Manh Tuan Nguyen; Tuan Phong Tran; Le Dinh Trang Dang; Van Loi Cao. PLOS One, 2026. DOI: https://doi.org/10.1371/journal.pone.0356907. © 2026 Nguyen et al License: [CC-BY-4.0](https://creativecommons.org/licenses/by/4.0/). Converted from the PMC deposited journal JATS. Original article wording is retained; formatting is adapted, and unavailable or excluded assets are marked. Source: https://pmc.ncbi.nlm.nih.gov/articles/PMC13521359/.

> Part 2 of 2. Section range: Experiments · Conclusion · References.

## Experiments

We conduct extensive experiments to evaluate the effectiveness and efficiency of MeCoLog. Our evaluation focuses on the following primary objectives:

- Cross-system Performance Analysis. We evaluate MeCoLog in few-shot cross-system anomaly detection scenarios. This analysis compares our method against state-of-the-art single-system and cross-system baselines, with a specific focus on its ability to capture diverse characteristics in datasets containing multiple distinct attack categories, such as AIT-LDS v2.0.
- Ablation Study. We perform a comprehensive ablation study to quantify the individual contributions of our core design elements: the Hybrid Parameters Embedding, the GKI mechanism and the APCL.
- Sensitivity and Efficiency Evaluation. We investigate the model’s sensitivity to key hyperparameters, specifically the temperature scale `<math id="M82" display="inline" overflow="scroll"><mrow><mi>τ</mi></mrow></math>`. Furthermore, we assess the operational efficiency of MeCoLog by measuring training convergence rates, inference latency, and the total model parameter count to demonstrate its suitability for real-time monitoring.

### Dataset

We evaluate the performance of MeCoLog using four widely recognized benchmark datasets: HDFS [1], BGL [31], Thunderbird [31], and Hadoop [22]. Each dataset comprises raw log lines labeled as either normal or anomalous. We process all datasets through a standardized pipeline of log parsing, template extraction, and sequence construction to ensure a fair and consistent comparison across all evaluated methods. For the HDFS dataset, we employ session-based grouping via BlockID, whereas Hadoop, BGL and Thunderbird are processed using a sliding window approach with a window size and step size both set to 20. Each system is split into training and testing partitions before any cross-domain experiment, with parameter vocabularies fit on the training partition only. All datasets use an 80/20 train/test split. For BGL and Thunderbird, a chronological split is used to preserve temporal ordering. For HDFS and Hadoop, the split is performed randomly at the session/block level. For cross-domain evaluation, MeCoLog meta-trains on the entire source training partition and evaluates exclusively on the target test partition. The few-shot support set at inference is drawn from the target test pool. Source test data and target training data are never used for model optimization.

The preprocessing details and statistics of HDFS, BGL, Hadoop and Thunderbird are summarized in Table 1. Besides sequence statistics, the table reports three structural characteristics: Unique Templates, the number of distinct log event types after parsing; Template Vocab, the number of unique tokens across all templates, reflecting lexical diversity; and Effective Templates, which measures the effective diversity of template usage by accounting for their frequency distribution. Unlike raw template count, this metric better captures structural complexity. Together, these characteristics quantify the structural gap between source and target systems, providing insight into the challenges of cross-system transfer.

**Table 1**

Statistical summary of benchmark datasets.

| Dataset | Total Events | Grouping Strategy | Average Length | Normal Sequences | Abnormal Sequences | Unique Template | Template Vocab | Effective Template |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| HDFS | 11,175,629 | Session | 19.4 | 558,223 | 16,838 | 48 | 117 | 8.5 |
| BGL | 4,713,493 | Sliding | 20.0 | 215,418 | 20,256 | 422 | 740 | 19.0 |
| Thunderbird | 2,101,180 | Sliding | 20.0 | 102,376 | 2,683 | 949 | 5,117 | 89.8 |
| Hadoop | 180,340 | Sliding | 20.0 | 1,213 | 7,804 | 213 | 598 | 31.5 |

To further assess the model’s robustness against diverse failure modes, we evaluate MeCoLog on the AIT Log Data Set v2.0 [32], which aggregates logs from eight different enterprises and covers various cyber-attack categories. In this study, we focus specifically on the access.log files from two enterprises, russellmitchell and santos, to examine the model’s performance in real-world server environments. AIT-LDS v2.0 uses a stratified 65/35 split to ensure that minority attack categories are represented in both partitions.

For sequence construction of AIT-LDS v2.0, we employ a sliding window approach with a window size of 20 and a smaller step size of 4 to ensure high coverage of sequential behaviors. We adopt a hybrid labeling strategy to categorize these sequences: generally, a sequence is labeled according to the majority attack type present within the window. However, to prioritize the detection of critical threats, any sequence containing at least one log line associated with severe attacks, such as webshell upload or privilege escalation, is automatically flagged as an anomaly of that specific type, regardless of the distribution of other labels. The severity override changes the fine-grained label of only 44 of 4,489 windows (0.98%). Crucially, all experiments on this dataset are formulated as binary anomaly detection, meaning each window is ultimately classified as either normal or anomalous. The fine-grained attack-type annotations are used solely for dataset characterization (Table 2) rather than prediction targets. Consequently, the reported metrics are identical under both the hybrid rule and a pure majority-vote rule. This override reflects security monitoring practice, where a window containing a critical event must not be labeled normal by majority, rather than a performance consideration.

**Table 2**

Detailed class distribution of the AIT-LDS v2.0 dataset, sorted by attack frequency.

| Class [rowspan=2] | # Sequences [colspan=2] |  |
| --- | --- | --- |
| Russell-Mitchell | Santos |  |
| Normal | 203 | 403 |
| Attacks: |  |  |
| Dirb | 1,116 | 1,116 |
| Wpscan | 794 | 819 |
| Escalate | 1 | 10 |
| Webshell Upload | 6 | 6 |
| Service Scan | 6 | 5 |
| Webshell Cmd | 2 | 2 |
| Total | 2,128 | 2,361 |

For AIT-LDS v2.0, the support and query partitions are disjoint by construction, with the query set defined as the target test pool excluding the sampled support windows. For all other datasets, the step size equals the window size, so windows are non-overlapping. Combined with the cross-enterprise isolation between source training and target evaluation, no window is shared across the training, support, and query partitions.

During episodic meta-training, especially for multi-attack datasets like AIT-LDS v2.0, each episode is formed by sampling normal sequences and a diverse set of anomalous sequences spanning different attack categories. While the normal prototype (`<math id="M83" display="inline" overflow="scroll"><mrow><msub><mi>μ</mi><mrow><mi>n</mi><mi>o</mi><mi>r</mi><mi>m</mi></mrow></msub></mrow></math>`) is computed to form a compact cluster, the anomalous instances are treated via an asymmetric objective.

### Implementation details

Regarding the MeCoLog implementation, we use a parameter-aware Transformer encoder over fixed, precomputed 768-dimensional template embeddings. The architecture employs 1 encoder layer with 8 attention heads, RoPE positional encoding, and a GELU feed-forward sublayer of size 3072. Log-specific attributes are encoded by a type-aware parameter encoder and injected into attention through gated additive key refinement before the softmax layer.

For meta-training, we adopt episodic learning with a default 20-shot per class support set (normal and anomalous) and 10 query samples per class per episode. The APCL objective is optimized with a temperature `<math id="M84" display="inline" overflow="scroll"><mrow><mi>τ</mi><mo>=</mo><mn>0.07</mn></mrow></math>` using Adam (learning rate `<math id="M85" display="inline" overflow="scroll"><mrow><mn>1</mn><mi>e</mi><mo>−</mo><mn>5</mn></mrow></math>`, weight decay 0) for 2000 default episodes. During inference, target domain test samples are scored via prototype-based comparison against the normal and anomalous support prototypes.

Log parsing is executed using Drain (similarity threshold 0.5, depth 4), with frozen template embeddings generated by the SBERT distilbert-base-nli-mean-tokens variant via mean pooling. All reported results are averaged over 5 independent runs. To ensure a fair comparison, the train/test data partition remains fixed under a single seed, while model initialization, episodic sampling, and meta-test support/query partitioning are varied across runs using five distinct seeds applied identically to all baselines. The source code is archived on Zenodo at https://doi.org/10.5281/zenodo.20487208. All experiments are conducted on an Ubuntu 22.04.3 LTS environment equipped with an Intel Xeon Gold 6240 CPU, an NVIDIA Quadro RTX 5000 GPU (16GB VRAM), and GPU Driver version 550.120.

### Baselines

To evaluate the effectiveness of MeCoLog, we compare it against two distinct groups of baseline models, ranging from classical single-system architectures to state-of-the-art cross-system methods.

Single-System Log Anomaly Detection Baselines: These models serve as benchmarks for assessing the fundamental discriminative power of log representations within a single domain:

- DeepLog [5]: A semi-supervised method using LSTMs to model system execution sequences as a language modeling task, flagging unexpected log key transitions.
- LogAnomaly [6]: An extension incorporating Word2Vec semantics to simultaneously capture sequential order and quantitative count-based deviations.
- LogRobust [9]: A supervised Bi-LSTM with attention engineered to handle template instability and noisy labels in real-world logs.

Cross-System and Few-Shot Learning Baselines: These methods explicitly address the challenges of domain shift and label scarcity in target systems:

- LogTransfer [10]: A supervised transfer learning approach that pre-trains an encoder on source data and fine-tunes the classifier on the target system.
- MetaLog [13]: A cross-system framework using a meta-learning strategy over source tasks to enable rapid target adaptation given a few-shot support set.
- LogTAD [12]: An unsupervised domain adaptation method that learns a unified representation space and measures distance from a global normal distribution.
- LogFormer [25]: A pre-training and adapter-based Transformer with character-level parameter encodings, whose two-stage pipeline requires labeled data from both domains.

All baselines utilize their originally designed feature representations and published hyperparameter configurations, as reliable re-tuning is impractical given the strict few-shot budget of the target system. The target few-shot support set (fixed at K = 20 per class, sharing identical query splits with MeCoLog) is applied via each baseline’s native adaptation mechanism. For semi-supervised models (DeepLog, LogAnomaly), which lack mechanisms to train on anomalies, support anomalies are used solely to calibrate the decision threshold. For supervised baselines (LogRobust, LogTransfer), the support samples are integrated into their respective training or fine-tuning procedures to ensure a consistent target-label budget across all evaluated methods.

### Evaluation metrics

Log anomaly detection is inherently class-imbalanced, since anomalous sequences constitute only a small fraction of the total data. Relying solely on accuracy can therefore be misleading. We therefore evaluate MeCoLog using the following comprehensive suite of metrics:

- Precision, Recall, and F1-score: We report the macro-averaged Precision and Recall to assess the model’s accuracy and completeness in identifying anomalies. The F1-score, calculated as the harmonic mean of Precision and Recall, serves as our primary metric for performance comparison.
- ROC-AUC: We include the Area Under the Receiver Operating Characteristic curve to measure the model’s ability to distinguish between normal and anomalous classes across various decision boundaries.

### Results and discussion

We evaluate the cross-system adaptability of MeCoLog through one-to-one (`<math id="M86" display="inline" overflow="scroll"><mrow><mn>1</mn><mo>→</mo><mn>1</mn></mrow></math>`) transfer experiments across all six representative transfer pairs within the BGL, HDFS, Thunderbird and Hadoop benchmark suite. As detailed in Table 3, our evaluation focuses on pairs with shared architectural characteristics. These include the distributed system environments of HDFS `<math id="M87" display="inline" overflow="scroll"><mrow><mo>↔</mo></mrow></math>` Hadoop and the supercomputing contexts of BGL `<math id="M88" display="inline" overflow="scroll"><mrow><mo>↔</mo></mrow></math>` Thunderbird. We also include a heterogeneous mixture pair (HDFS `<math id="M89" display="inline" overflow="scroll"><mrow><mo>↔</mo></mrow></math>` BGL) to test the model’s robustness under significant domain shifts. This structured comparison allows us to assess whether semantic and structural patterns learned from a source system can be effectively projected onto a previously unseen target environment with minimal supervision.

**Table 3**

Cross-system log anomaly detection performance across six one-to-one transfer pairs on four datasets (HDFS, BGL, Thunderbird and Hadoop). Each group reports AUC, Precision, Recall, and F1-score for eight methods under a 20-shot support set.

| Scenario | Metric | DeepLog | LogAnomaly | LogRobust | LogTAD | MetaLog | LogTransfer | LogFormer | MeCoLog |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| HDFS `<math id="M94" display="inline" overflow="scroll"><mrow><mo>→</mo></mrow></math>` Hadoop [rowspan=4] | AUC | 0.740 | 0.680 | 0.850 | 0.882 | 0.736 | 0.843 | 0.651 | 0.934 |
| Precision | 0.867 | 0.667 | 0.810 | 0.825 | 0.867 | 0.915 | 0.540 | 0.968 |  |
| Recall | 0.879 | 1.000 | 0.790 | 0.880 | 1.000 | 0.824 | 1.000 | 0.901 |  |
| F1 | 0.873 | 0.800 | 0.800 | 0.852 | 0.929 | 0.867 | 0.701 | 0.871 |  |
| Hadoop `<math id="M95" display="inline" overflow="scroll"><mrow><mo>→</mo></mrow></math>` HDFS [rowspan=4] | AUC | 0.815 | 0.815 | 0.879 | 0.785 | 0.890 | 0.861 | 0.873 | 0.890 |
| Precision | 0.903 | 0.903 | 1.000 | 0.720 | 0.854 | 0.816 | 0.741 | 0.840 |  |
| Recall | 0.652 | 0.752 | 0.367 | 0.755 | 0.792 | 0.749 | 1.000 | 1.000 |  |
| F1 | 0.757 | 0.821 | 0.537 | 0.737 | 0.822 | 0.781 | 0.851 | 0.913 |  |
| Thunderbird `<math id="M96" display="inline" overflow="scroll"><mrow><mo>→</mo></mrow></math>` BGL [rowspan=4] | AUC | 0.750 | 0.620 | 0.825 | 0.846 | 0.589 | 0.692 | 0.933 | 0.949 |
| Precision | 0.650 | 0.486 | 0.915 | 0.725 | 0.835 | 0.820 | 0.805 | 0.841 |  |
| Recall | 0.720 | 1.000 | 0.780 | 0.795 | 0.786 | 0.775 | 0.912 | 0.937 |  |
| F1 | 0.683 | 0.654 | 0.842 | 0.758 | 0.810 | 0.797 | 0.855 | 0.886 |  |
| BGL `<math id="M97" display="inline" overflow="scroll"><mrow><mo>→</mo></mrow></math>` Thunderbird [rowspan=4] | AUC | 0.614 | 0.648 | 0.845 | 0.804 | 0.638 | 0.689 | 0.832 | 0.866 |
| Precision | 0.625 | 0.455 | 0.880 | 0.725 | 0.842 | 0.785 | 0.810 | 0.837 |  |
| Recall | 0.794 | 1.000 | 0.750 | 0.795 | 0.761 | 0.694 | 0.798 | 0.928 |  |
| F1 | 0.700 | 0.625 | 0.810 | 0.758 | 0.799 | 0.737 | 0.804 | 0.880 |  |
| HDFS `<math id="M98" display="inline" overflow="scroll"><mrow><mo>→</mo></mrow></math>` BGL [rowspan=4] | AUC | 0.865 | 0.640 | 0.910 | 0.850 | 0.672 | 0.880 | 0.868 | 0.954 |
| Precision | 0.715 | 0.559 | 0.946 | 0.785 | 0.722 | 0.744 | 0.820 | 0.850 |  |
| Recall | 0.899 | 0.910 | 0.730 | 0.812 | 0.823 | 0.767 | 0.950 | 0.934 |  |
| F1 | 0.796 | 0.693 | 0.825 | 0.798 | 0.769 | 0.756 | 0.883 | 0.890 |  |
| BGL `<math id="M99" display="inline" overflow="scroll"><mrow><mo>→</mo></mrow></math>` HDFS [rowspan=4] | AUC | 0.859 | 0.829 | 0.853 | 0.815 | 0.739 | 0.648 | 0.892 | 0.963 |
| Precision | 0.860 | 0.527 | 1.000 | 0.765 | 0.312 | 0.986 | 0.760 | 0.894 |  |
| Recall | 0.699 | 0.681 | 0.367 | 0.720 | 0.208 | 0.515 | 0.867 | 0.767 |  |
| F1 | 0.771 | 0.594 | 0.537 | 0.742 | 0.250 | 0.677 | 0.909 | 0.826 |  |

Table 3 presents the performance of MeCoLog compared to various baselines across six different cross-system transfer pairs. Overall, MeCoLog demonstrates superior adaptability and robustness, consistently achieving the highest F1-score and AUC in the majority of scenarios. In “homogeneous” transfer tasks where systems share similar architectures, such as HDFS `<math id="M90" display="inline" overflow="scroll"><mrow><mo>↔</mo></mrow></math>` Hadoop or BGL `<math id="M91" display="inline" overflow="scroll"><mrow><mo>↔</mo></mrow></math>` Thunderbird, MeCoLog maintains high precision and recall. It often surpasses strong baselines such as MetaLog and LogRobust. This indicates that our model effectively captures the underlying semantic and structural invariants common to similar system types. The HDFS `<math id="M92" display="inline" overflow="scroll"><mrow><mo>→</mo></mrow></math>` BGL and BGL `<math id="M93" display="inline" overflow="scroll"><mrow><mo>→</mo></mrow></math>` HDFS tasks involve significant domain shifts between different system categories. In these tasks, MeCoLog clearly outperforms the other methods in AUC, reaching 0.954 and 0.963 respectively. This confirms that the integration of GKI and APCL allows the model to generalize well even when the target system’s vocabulary and event distributions differ substantially from the source. Fig 7 shows the standard deviation of performance across multiple runs in the HDFS-to-BGL scenario, indicating the stability of the proposed MeCoLog method.

**Fig 7**

Error bar plot for the HDFS-to-BGL transfer scenario.

[Project conversion note: media asset not included.]

In several transfer scenarios, MeCoLog achieves the highest AUC while not leading on F1-score. This stems directly from the inference mechanism: MeCoLog assigns each query to its nearest prototype without any tunable decision threshold. Because anomalies in the target system are diverse and dispersed, some anomalous queries lie far from the anomaly prototype computed from the small support set and are assigned to the normal class. This lowers recall while precision remains high, producing a conservative operating point. AUC, as a threshold-free metric, is unaffected by this fixed operating point and more faithfully captures the model’s discriminative capability across all operating points. It is therefore our primary evaluation criterion.

To assess the risk of negative transfer arising from different logging semantics, we observe that the most prominent pattern is the correlation between cross-system semantic distance and the transfer performance gap. Specifically, when the combined similarity falls below a critical threshold, MetaLog suffers from severe representation collapse, whereas MeCoLog exhibits distance-agnostic robustness. The source domain complexity also shows a clear trend. High source diversity exacerbates embedding space dilution in traditional methods, whereas MeCoLog abstracts it into generalized knowledge. This robustness is attributable to SBERT’s vocabulary-agnostic semantic grounding and CharCNN’s character-level OOV handling. As a result, MeCoLog exhibits no instance of negative transfer across all evaluated pairs.

To further investigate the discriminative power of MeCoLog, we visualize the log sequence representations in the source systems across different training stages and ablation variants using t-SNE. As illustrated in Fig 8, there is a stark contrast between the initial feature distribution and the optimized embedding spaces. Initially (`<math id="M100" display="inline" overflow="scroll"><mrow><msub><mi>a</mi><mn>1</mn></msub><mo>,</mo><msub><mi>b</mi><mn>1</mn></msub><mo>,</mo><msub><mi>c</mi><mn>1</mn></msub></mrow></math>`), normal and anomalous sequences are heavily overlapped, making boundary detection challenging. When trained under the MeCoLog variant without margin (`<math id="M101" display="inline" overflow="scroll"><mrow><msub><mi>a</mi><mn>2</mn></msub><mo>,</mo><msub><mi>b</mi><mn>2</mn></msub><mo>,</mo><msub><mi>c</mi><mn>2</mn></msub></mrow></math>`), the model begins to separate the spaces, yet several hard anomalies remain loosely bound to the normal domain. Under the full APCL formulation (`<math id="M102" display="inline" overflow="scroll"><mrow><msub><mi>a</mi><mn>3</mn></msub><mo>,</mo><msub><mi>b</mi><mn>3</mn></msub><mo>,</mo><msub><mi>c</mi><mn>3</mn></msub></mrow></math>`), these hard anomalies are systematically displaced. This produces a well-separated normal cluster and a cleaner decision boundary. At the same time, the overall dispersion of anomalies is preserved compared to the no-margin version. This optimal separation is particularly pronounced in the Thunderbird dataset (a<sub>3</sub>), where normal logs are compressed into a dense cluster while anomalies are pushed to the periphery. Furthermore, the visualization reveals the intrinsic diversity of abnormal behaviors; instead of forming a single cluster, the anomalies are distributed across multiple sub-regions. This distribution reflects the model’s ability to capture various attack categories and arbitrary system failures without collapsing them into a single representation. It validates the effectiveness of the gated injection and the contrastive loss in preserving semantic richness.

**Fig 8**

Log sequence representation before and after training phase for Thunderbird, HDFS and BGL dataset.

[Project conversion note: media asset not included.]

To quantify this preserved dispersion beyond visual inspection, we measure intra-class dispersion of held-out embeddings using the mean pairwise cosine distance within each class. Under the full APCL, the dispersion among anomalies is 3.3–6.4 times larger than under a symmetric SupCon objective across the three source systems, while inter-class separation is preserved. This confirms that the multi-region structure observed in Fig 8 is not a visualization artifact: APCL avoids homogeneous anomaly compactness while still enabling prototype-based detection.

Table 4 shows the results of different methods when evaluated on the AIT-LDS v2.0 dataset. Overall, MeCoLog demonstrates exceptional performance on the AIT-LDS v2.0 dataset, establishing competitive state-of-the-art performance in cross-enterprise scenarios. Baseline methods often struggle with the diverse attack vectors and varying log distributions between different server environments. In contrast, MeCoLog maintains remarkable stability, with F1-scores and AUC values consistently exceeding 0.98. In the Russell Mitchell `<math id="M103" display="inline" overflow="scroll"><mrow><mo>→</mo></mrow></math>` Santos transfer task, MeCoLog achieves an F1-score of 0.989 and an AUC of 0.996, significantly outperforming competitive baselines such as MetaLog (0.946 F1) and LogRobust (0.901 F1). Similarly, in the reverse scenario (Santos `<math id="M104" display="inline" overflow="scroll"><mrow><mo>→</mo></mrow></math>` Russell Mitchell), the model reaches near-perfect Precision (0.997) and Recall (0.991). The performance gap is most evident when compared to traditional deep learning methods like DeepLog and LogAnomaly, which only manage AUC scores between 0.65 and 0.75. These results indicate that APCL effectively handles the diverse attack composition of the AIT dataset. It successfully distinguishes rare, sophisticated threats, such as webshell uploads and escalations, from high-volume normal server traffic.

**Table 4**

Performance comparison on the AIT-LDS v2.0 dataset across two cross-enterprise transfer scenarios, under the binary anomaly detection formulation.

| Scenario | Metric | DeepLog | LogAnomaly | LogRobust | LogTAD | MetaLog | LogTransfer | LogFormer | MeCoLog |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| Russell Mitchell `<math id="M105" display="inline" overflow="scroll"><mrow><mo>→</mo></mrow></math>` Santos [rowspan=4] | AUC | 0.721 | 0.652 | 0.931 | 0.794 | 0.969 | 0.925 | 0.971 | 0.996 |
| Precision | 0.901 | 0.855 | 0.846 | 0.820 | 0.901 | 0.857 | 0.923 | 0.996 |  |
| Recall | 0.850 | 0.971 | 0.964 | 0.869 | 0.996 | 0.911 | 0.978 | 0.983 |  |
| F1 | 0.875 | 0.909 | 0.901 | 0.844 | 0.946 | 0.883 | 0.950 | 0.989 |  |
| Santos `<math id="M106" display="inline" overflow="scroll"><mrow><mo>→</mo></mrow></math>` Russell Mitchell [rowspan=4] | AUC | 0.736 | 0.754 | 0.901 | 0.812 | 0.946 | 0.879 | 0.955 | 0.981 |
| Precision | 0.948 | 0.939 | 0.928 | 0.791 | 0.997 | 0.817 | 0.889 | 0.997 |  |
| Recall | 0.868 | 0.982 | 0.989 | 0.860 | 0.946 | 0.904 | 0.967 | 0.991 |  |
| F1 | 0.907 | 0.960 | 0.957 | 0.824 | 0.971 | 0.858 | 0.926 | 0.994 |  |

The near-perfect performance on AIT-LDS v2.0 stems from two factors. First, our cross-system evaluation trains and tests on distinct enterprises with completely isolated data partitions, eliminating any risk of data leakage from the sliding-window construction. Second, the task is framed as binary anomaly detection, where the model easily separates normal traffic from highly distinctive scanner signatures. Consequently, the high metrics reflect successful normal-versus-anomaly isolation rather than fine-grained multi-class attack attribution (e.g., identifying Escalate or Webshell Cmd), which remains a direction for future work. Fig 9 confirms this: only 3 false negatives out of 666 anomalies and 2 false positives out of 51 normal sequences are observed across both transfer directions.

**Fig 9**

Binary confusion matrices on AIT-LDS v2.0, from random single run.

[Project conversion note: media asset not included.]

### Few-shot sensitivity

Fig 10 illustrates the sensitivity of MeCoLog to the number of K-shot support samples across two representative cross-system scenarios. Overall, the model exhibits remarkable stability even with an extremely limited supervision budget. In the HDFS `<math id="M107" display="inline" overflow="scroll"><mrow><mo>→</mo></mrow></math>` BGL task, we observe a significant performance leap when increasing K from 10 to 20, where the F1-score stabilizes around 0.89, suggesting that 20 samples provide sufficient structural context for the target system. Similarly, for the Thunderbird `<math id="M108" display="inline" overflow="scroll"><mrow><mo>→</mo></mrow></math>` BGL scenario, the AUC shows a steady upward trend, reaching its peak at K = 50. This sustained high performance across different K values confirms that MeCoLog’s asymmetric contrastive learning effectively leverages few-shot samples to align source-target representations without requiring exhaustive labeling.

**Fig 10**

Sensitivity analysis of the number of K-shot samples. Bars indicate F1-score (left axis) while the line indicates AUC (right axis).

[Project conversion note: media asset not included.]

### Ablation studies

Table 5 illustrates the performance impact of each proposed component within the MeCoLog method across two cross-system transfer scenarios. The Baseline in this table refers to MeCoLog without Parameter Integration, RoPE, or APCL, where the contrastive objective is replaced by a standard Prototypical Network (PN) loss. Overall, the results indicate a consistent performance degradation whenever a core module is removed. This confirms that each component plays a synergistic role in enhancing the model’s robustness and transferability.

**Table 5**

Ablation study: Contribution of each proposed component for MeCoLog.

| Scenario | Method | AUC | Precision | Recall | F1 |
| --- | --- | --- | --- | --- | --- |
| HDFS `<math id="M113" display="inline" overflow="scroll"><mrow><mo>→</mo></mrow></math>` BGL [rowspan=9] | Baseline (PN, no Param, no RoPE) | 0.914 | 0.634 | 0.933 | 0.755 |
| MeCoLog fusion-additive | 0.903 | 0.841 | 0.935 | 0.886 |  |
| MeCoLog fusion-concat | 0.921 | 0.842 | 0.906 | 0.873 |  |
| MeCoLog w/o GKI | 0.920 | 0.839 | 0.934 | 0.884 |  |
| MeCoLog w/o RoPE | 0.921 | 0.659 | 0.933 | 0.772 |  |
| MeCoLog w/ SCL | 0.933 | 0.632 | 0.930 | 0.753 |  |
| MeCoLog w/ APCL (no margin) | 0.935 | 0.637 | 0.932 | 0.757 |  |
| MeCoLog w/ APCL (fixed margin) | 0.935 | 0.701 | 0.932 | 0.800 |  |
| MeCoLog (Full) | 0.954 | 0.850 | 0.934 | 0.890 |  |
| Thunderbird `<math id="M114" display="inline" overflow="scroll"><mrow><mo>→</mo></mrow></math>` BGL [rowspan=9] | Baseline (PN, no Param, no RoPE) | 0.857 | 0.834 | 0.725 | 0.776 |
| MeCoLog fusion-additive | 0.919 | 0.859 | 0.867 | 0.863 |  |
| MeCoLog fusion-concat | 0.926 | 0.857 | 0.885 | 0.871 |  |
| MeCoLog w/o GKI | 0.899 | 0.856 | 0.837 | 0.847 |  |
| MeCoLog w/o RoPE | 0.915 | 0.860 | 0.856 | 0.858 |  |
| MeCoLog w/ SCL | 0.908 | 0.858 | 0.836 | 0.847 |  |
| MeCoLog w/ APCL (no margin) | 0.912 | 0.860 | 0.859 | 0.860 |  |
| MeCoLog w/ APCL (fixed margin) | 0.883 | 0.859 | 0.856 | 0.858 |  |
| MeCoLog (Full) | 0.949 | 0.841 | 0.937 | 0.886 |  |

To further investigate the contribution of the GKI mechanism, we implement two alternative fusion strategies that replace the gated formulation in Eq. (4) while keeping all other components identical.

- Additive fusion: adds the parameter projection directly to the base key without a gate: `<math id="M109" display="block" overflow="scroll"><mrow><mtable><mtr><mtd><msubsup><mi mathvariant="normal">𝐊</mi><mrow><mrow><mi mathvariant="normal">c</mi><mi mathvariant="normal">o</mi><mi mathvariant="normal">n</mi><mi mathvariant="normal">t</mi><mi mathvariant="normal">e</mi><mi mathvariant="normal">n</mi><mi mathvariant="normal">t</mi></mrow></mrow><mi>h</mi></msubsup><mo>=</mo><msub><mi mathvariant="normal">𝐇</mi><mi>T</mi></msub><msubsup><mi mathvariant="normal">𝐖</mi><mi>K</mi><mi>h</mi></msubsup><mo>+</mo><mrow><mi mathvariant="normal">L</mi><mi mathvariant="normal">N</mi></mrow><mo stretchy="false">(</mo><msub><mi mathvariant="normal">𝐇</mi><mi>P</mi></msub><msubsup><mi mathvariant="normal">𝐖</mi><mi>P</mi><mi>h</mi></msubsup><mo stretchy="false">)</mo><mo>.</mo></mtd></mtr></mtable></mrow></math>`(15)
- Concat fusion: concatenates the base key and parameter projection, then applies a learned compression map `<math id="M110" display="inline" overflow="scroll"><mrow><msub><mi mathvariant="normal">𝐖</mi><mi>c</mi></msub><mo>∈</mo><msup><mi mathvariant="normal">ℝ</mi><mrow><msub><mi>d</mi><mrow><mrow><mi mathvariant="normal">m</mi><mi mathvariant="normal">o</mi><mi mathvariant="normal">d</mi><mi mathvariant="normal">e</mi><mi mathvariant="normal">l</mi></mrow></mrow></msub><mo>×</mo><mn>2</mn><msub><mi>d</mi><mrow><mrow><mi mathvariant="normal">m</mi><mi mathvariant="normal">o</mi><mi mathvariant="normal">d</mi><mi mathvariant="normal">e</mi><mi mathvariant="normal">l</mi></mrow></mrow></msub></mrow></msup></mrow></math>` to restore key dimensionality: `<math id="M111" display="block" overflow="scroll"><mrow><mtable><mtr><mtd><msubsup><mi mathvariant="normal">𝐊</mi><mrow><mrow><mi mathvariant="normal">c</mi><mi mathvariant="normal">o</mi><mi mathvariant="normal">n</mi><mi mathvariant="normal">t</mi><mi mathvariant="normal">e</mi><mi mathvariant="normal">n</mi><mi mathvariant="normal">t</mi></mrow></mrow><mi>h</mi></msubsup><mo>=</mo><msub><mi mathvariant="normal">𝐖</mi><mi>c</mi></msub><mspace width="0.167em" /><mo stretchy="false">[</mo><msub><mi mathvariant="normal">𝐇</mi><mi>T</mi></msub><msubsup><mi mathvariant="normal">𝐖</mi><mi>K</mi><mi>h</mi></msubsup><mi>;</mi><mi> </mi><mrow><mi mathvariant="normal">L</mi><mi mathvariant="normal">N</mi></mrow><mo stretchy="false">(</mo><msub><mi mathvariant="normal">𝐇</mi><mi>P</mi></msub><msubsup><mi mathvariant="normal">𝐖</mi><mi>P</mi><mi>h</mi></msubsup><mo stretchy="false">)</mo><mo stretchy="false">]</mo><mo>.</mo></mtd></mtr></mtable></mrow></math>`(16)

Unlike GKI, neither variant can input-dependently attenuate the parameter contribution based on its content.

The removal of RoPE resulted in the most significant drop in F1-score for the HDFS `<math id="M112" display="inline" overflow="scroll"><mrow><mo>→</mo></mrow></math>` BGL task (falling from 0.890 to 0.772). This trend suggests that capturing relative temporal dependencies is important for distinguishing anomalous patterns in long-sequence distributed logs. Furthermore, the exclusion of Parameter Integration (w/o Parameter Integration) led to a noticeable decline in Precision, highlighting the importance of dynamic parameters in disambiguating log messages that represent different operational states.

To further disentangle the contribution of APCL, we evaluate two degraded variants of the loss function. MeCoLog w/ APCL (no margin) retains the APCL objective but removes the margin term for anomaly samples. MeCoLog w/ APCL (fixed margin) preserves the asymmetric contrastive structure but substitutes the adaptive margin with a fixed scalar. This removes the model’s ability to adjust decision boundaries based on inter-class distance. The performance gap between these variants and the full model confirms that both the contrastive asymmetry and the adaptive margin mechanism are necessary. Finally, replacing our contrastive strategy with SCL led to a decrease in AUC across both scenarios. This validates that MeCoLog’s asymmetric optimization maintains high discriminative power.

The fusion ablation results confirm that GKI outperforms both alternatives across both transfer scenarios. On HDFS`<math id="M115" display="inline" overflow="scroll"><mrow><mo>→</mo></mrow></math>`BGL, additive fusion achieves an F1 of 0.886 and concat fusion achieves 0.873, both below the full model (0.890). On Thunderbird`<math id="M116" display="inline" overflow="scroll"><mrow><mo>→</mo></mrow></math>`BGL, the same ordering holds (0.863 and 0.871 versus 0.886). The performance difference between additive fusion and GKI is modest in absolute terms but consistent across scenarios. This suggests that the content-dependent gate is the primary source of GKI’s contribution rather than the mere presence of a parameter pathway. Additive fusion always injects the full parameter signal regardless of its quality, whereas GKI can selectively suppress noisy embeddings such as those derived from IP addresses or hexadecimal identifiers on a per-event basis.

### Hyperparameter sensitivity

In this section, we evaluate the impact of the temperature hyperparameter `<math id="M117" display="inline" overflow="scroll"><mrow><mi>τ</mi></mrow></math>` on the model’s discriminative performance. The temperature parameter plays a critical role in contrastive learning by controlling the “hardness” of the distribution over negative samples. We conduct a grid sweep with `<math id="M118" display="inline" overflow="scroll"><mrow><mi>τ</mi><mo>∈</mo><mo stretchy="false">{</mo><mn>0.05</mn><mo>,</mo><mn>0.1</mn><mo>,</mo><mn>0.2</mn><mo>,</mo><mn>0.5</mn><mo stretchy="false">}</mo></mrow></math>` across two representative cross-system transfer pairs: HDFS `<math id="M119" display="inline" overflow="scroll"><mrow><mo>→</mo></mrow></math>` BGL and Thunderbird `<math id="M120" display="inline" overflow="scroll"><mrow><mo>→</mo></mrow></math>` BGL. The results are illustrated in Fig 11.

**Fig 11**

Effect of the temperature parameter on AUC and F1 score under two cross-system scenarios.

[Project conversion note: media asset not included.]

As shown in the figure, both the F1-score and AUC exhibit a high sensitivity to the choice of `<math id="M121" display="inline" overflow="scroll"><mrow><mi>τ</mi></mrow></math>`. We observe that lower temperature values (`<math id="M122" display="inline" overflow="scroll"><mrow><mi>τ</mi><mo>≤</mo><mn>0.1</mn></mrow></math>`) yield the best results, with performance peaking at approximately `<math id="M123" display="inline" overflow="scroll"><mrow><mi>τ</mi><mo>=</mo><mn>0.05</mn></mrow></math>`. Specifically, in the HDFS `<math id="M124" display="inline" overflow="scroll"><mrow><mo>→</mo></mrow></math>` BGL scenario, the F1-score reaches its maximum of 0.886 at `<math id="M125" display="inline" overflow="scroll"><mrow><mi>τ</mi><mo>=</mo><mn>0.1</mn></mrow></math>`, while the AUC remains robust at 0.946. However, as `<math id="M126" display="inline" overflow="scroll"><mrow><mi>τ</mi></mrow></math>` increases beyond 0.2, there is a sharp decline in detection accuracy, particularly in the F1-score which drops significantly to approximately 0.75–0.77 at `<math id="M127" display="inline" overflow="scroll"><mrow><mi>τ</mi><mo>=</mo><mn>0.5</mn></mrow></math>`.

This trend can be explained by the fact that a smaller temperature encourages the model to focus more on the most difficult negative samples (hard negatives), leading to a more compact and well-separated representation space. Conversely, a larger `<math id="M128" display="inline" overflow="scroll"><mrow><mi>τ</mi></mrow></math>` tends to smooth the similarity distribution, causing the model to treat all samples equally and losing its ability to distinguish subtle anomalies from normal operational patterns. These findings suggest that a sharper contrastive distribution is essential for maintaining high precision in cross-system anomaly detection tasks.

### Efficiency analysis

The theoretical complexity of MeCoLog remains competitive with standard Transformer architectures while incorporating rich, multi-modal log context. The Hybrid Parameter Integration layer operates with a complexity of `<math id="M129" display="inline" overflow="scroll"><mrow><mi>O</mi><mo stretchy="false">(</mo><mi>L</mi><mo>·</mo><mi>M</mi><mo>·</mo><msub><mi>d</mi><mi>c</mi></msub><mo stretchy="false">)</mo></mrow></math>`, where L is the sequence length, M is the number of parameters per log, and `<math id="M130" display="inline" overflow="scroll"><mrow><msub><mi>d</mi><mi>c</mi></msub></mrow></math>` represents the character-level convolutional filter operations. Since M is typically a small constant, this stage scales linearly with the input size. The core Gated Transformer Encoder maintains the `<math id="M131" display="inline" overflow="scroll"><mrow><mi>O</mi><mo stretchy="false">(</mo><msup><mi>L</mi><mn>2</mn></msup><mo>·</mo><mi>d</mi><mo stretchy="false">)</mo></mrow></math>` complexity of self-attention. The Gated Key Injection mechanism uses element-wise operations and linear projections, which do not alter the model’s asymptotic growth. Finally, the Prototypical Inference phase is highly efficient. It requires only a single forward pass to generate embeddings and an `<math id="M132" display="inline" overflow="scroll"><mrow><mi>O</mi><mo stretchy="false">(</mo><mi>K</mi><mo>·</mo><mi>d</mi><mo stretchy="false">)</mo></mrow></math>` operation to compute the normal prototype from a support set of size K. Consequently, MeCoLog achieves superior detection capabilities without introducing the quadratic bottlenecks often associated with heavy cross-attention or fine-tuning procedures.

As shown in Table 6, all methods are measured under identical hardware and batch size (batch size = 1, sequence length = 20) on the same machine. For MeCoLog, the reported Inference Latency corresponds to the forward pass of the parameter-integrated Transformer encoder, including the CharCNN parameter branch. Parameter values are instance-specific and must be encoded at inference time. It excludes SBERT template encoding. SBERT is precomputed and cached as a frozen, shared feature extractor, and its output depends only on the log template rather than the specific instance.

**Table 6**

Efficiency comparison of MeCoLog and baselines on the AIT-LDS cross-system scenarios. Each range reports Russellmitchell`<math id="M133" display="inline" overflow="scroll"><mrow><mrow><mrow><mo mathvariant="bold">→</mo></mrow></mrow></mrow></math>`Santos and Santos`<math id="M134" display="inline" overflow="scroll"><mrow><mrow><mrow><mo mathvariant="bold">→</mo></mrow></mrow></mrow></math>`Russellmitchell. GPU memory is the peak CUDA reserved memory unless otherwise stated. GPU throughput is the batched model-only throughput measured under identical hardware.

| Model | Training Time (s) | Inference Latency (s) | GPU Throughput (win/s) | GPU Memory (GB) | Parameters |
| --- | --- | --- | --- | --- | --- |
| MeCoLog | 0.980–1.010 | 0.860–1.210 | 1766 | 0.865 | 8.34M |
| MeCoLog w/o GKI | 0.730–0.820 | 0.760–0.850 | 2033–2037 | 0.865 | 7.09M |
| MeCoLog w/o RoPE | 0.830–0.950 | 0.860–0.930 | 1765–1768 | 0.865 | 8.34M |
| DeepLog | 6.550–6.670 | 0.730–0.830 | 949–965 | 0.328 | 0.23M |
| LogAnomaly | 6.380–6.460 | 0.740–0.840 | 942–947 | 0.326 | 0.41M |
| LogRobust | 7.000–7.130 | 0.056–0.061 | 12632–12957 | 0.959 | 0.56M |
| MetaLog | 0.890–0.980 | 0.810–0.890 | 862–904 | 0.200 | 0.42M |
| LogTransfer | 0.830–0.910 | 0.820–0.870 | 879–1008 | 0.100–0.200 | 0.29M |
| LogFormer | 23.360–39.210 | 0.950–1.040 | 2321–2327 | 0.137 | 7.32M |
| LogTAD | 7.480–12.780 | 0.042–0.048 | 14688–18738 | 0.525 | 0.36M |

MeCoLog demonstrates a favorable balance between effectiveness and computational cost. Its training time is substantially lower than most conventional and transformer-based baselines and remains comparable to other meta-learning approaches. Although MeCoLog does not achieve the lowest inference latency, its runtime remains practical given its superior detection performance. In terms of GPU memory, MeCoLog requires a moderate amount of resources. Its ablation variants exhibit identical memory consumption, which indicates that Parameter Integration and RoPE introduce negligible overhead. The higher inference latency relative to lightweight baselines such as LogRobust (0.056–0.061s) is directly attributable to model capacity. MeCoLog’s 8.34M parameters, driven by the GKI mechanism, the CharCNN parameter encoder, and multi-head attention, provide richer representational capacity at the cost of higher per-sample latency. This remains practical for log monitoring deployments, which are not typically sub-millisecond latency-critical. Overall, despite having the largest parameter count among the evaluated methods, MeCoLog maintains efficient training and inference characteristics while providing strong cross-system generalization capability.

The throughput column contextualizes the per-sample latency. Under batched operation, MeCoLog sustains approximately 1,800 windows per second, within the same order of magnitude as LogFormer (approximately 2,300 win/s). LogFormer’s slightly higher throughput reflects the absence of the parameter encoder and GKI path. This corresponds to over 150 million windows per day on a single GPU. The batch-1 latency in the Inference Latency column therefore does not constrain realistic monitoring deployments.

## Conclusion

In this paper, we presented MeCoLog, a meta-contrastive learning method for few-shot cross-system log anomaly detection. By integrating a Hybrid Parameter Embedding layer with a Gated Key Injection mechanism, MeCoLog effectively captures the rich contextual semantics of log messages. Furthermore, the Asymmetric Prototypical Contrastive Learning (APCL) objective enables the model to align representations across disparate domains using only a handful of target samples, significantly reducing the manual labeling burden. Extensive experiments across various real-world datasets (including HDFS, BGL, Thunderbird, and AIT-LDS v2.0) demonstrate that MeCoLog consistently outperforms state-of-the-art baselines in cross-system transfer tasks, maintaining high robustness and efficiency under extreme few-shot constraints.

Despite these strengths, MeCoLog requires at least a few labeled target anomalies during adaptation and assumes source training systems have sufficient anomaly coverage. Additionally, our evaluation relies on standard benchmarks that may not fully capture the complexity of modern infrastructures. For future work, we plan to extend MeCoLog into a multi-source meta-training framework and develop a zero-anomaly adaptation variant via one-class classification fallback. We also aim to support online stream learning for real-time log shifts, evaluate the model on modern cloud and microservice environments, and explore the integration of Large Language Models (LLMs) to enhance the semantic understanding of rare failure modes.

## References

[1] Xu W, Huang L, Fox A, Patterson D, Jordan MI. Detecting large-scale system problems by mining console logs. In: Proceedings of the ACM SIGOPS 22nd symposium on Operating systems principles, 2009. 117–32. 10.1145/1629575.1629587

[2] He S, Zhu J, He P, Lyu MR. Experience Report: System Log Analysis for Anomaly Detection. In: 2016 IEEE 27th International Symposium on Software Reliability Engineering (ISSRE), 2016. 207–18. 10.1109/issre.2016.21

[3] LandauerM, OnderS, SkopikF, WurzenbergerM. Deep learning for anomaly detection in log data: A survey. Machine Learning with Applications. 2023;12:100470. doi: 10.1016/j.mlwa.2023.100470

[4] ZhangH, ZhouY, XuH, ShiJ, LinX, GaoY. Anomaly detection in virtual machine logs against irrelevant attribute interference. PLoS One. 2025;20(1):e0315897. doi: 10.1371/journal.pone.031589739774385PMC11706483

[5] Du M, Li F, Zheng G, Srikumar V. Deeplog: Anomaly detection and diagnosis from system logs through deep learning. In: Proceedings of the 2017 ACM SIGSAC conference on computer and communications security, 2017. 1285–98.

[6] Meng W, Liu Y, Zhu Y, Zhang S, Pei D, Liu Y. Loganomaly: Unsupervised detection of sequential and quantitative anomalies in unstructured logs. In: Ijcai, 2019. 4739–45.

[7] He P, Zhu J, Zheng Z, Lyu MR. Drain: An Online Log Parsing Approach with Fixed Depth Tree. In: 2017 IEEE International Conference on Web Services (ICWS), 2017. 33–40. 10.1109/icws.2017.13

[8] Guo H, Yuan S, Wu X. LogBERT: Log Anomaly Detection via BERT. In: 2021 International Joint Conference on Neural Networks (IJCNN), 2021. 1–8. 10.1109/ijcnn52387.2021.9534113

[9] Zhang X, Xu Y, Lin Q, Qiao B, Zhang H, Dang Y, et al. Robust log-based anomaly detection on unstable log data. In: Proceedings of the 2019 27th ACM Joint Meeting on European Software Engineering Conference and Symposium on the Foundations of Software Engineering, 2019. 807–17. 10.1145/3338906.3338931

[10] Chen R, Zhang S, Li D, Zhang Y, Guo F, Meng W, et al. LogTransfer: Cross-System Log Anomaly Detection for Software Systems with Transfer Learning. In: 2020 IEEE 31st International Symposium on Software Reliability Engineering (ISSRE), 2020. 37–47. 10.1109/issre5003.2020.00013

[11] WangP, ZhangX, CaoZ, XuW, LiW. LogGT: Cross-system log anomaly detection via heterogeneous graph feature and transfer learning. Expert Systems with Applications. 2024;251:124082. doi: 10.1016/j.eswa.2024.124082

[12] Han X, Yuan S. Unsupervised Cross-system Log Anomaly Detection via Domain Adaptation. In: Proceedings of the 30th ACM International Conference on Information & Knowledge Management, 2021. 3068–72. 10.1145/3459637.3482209

[13] Zhang C, Jia T, Shen G, Zhu P, Li Y. MetaLog: Generalizable Cross-System Anomaly Detection from Logs with Meta-Learning. In: Proceedings of the IEEE/ACM 46th International Conference on Software Engineering, 2024. 1–12. 10.1145/3597503.3639205

[14] Chen T, Kornblith S, Norouzi M, Hinton G. In: International conference on machine learning, 2020. 1597–607.

[15] YoshiharaK, TakahashiK. A simple method for unsupervised anomaly detection: An application to Web time series data. PLoS One. 2022;17(1):e0262463. doi: 10.1371/journal.pone.026246335015791PMC8752013

[16] Le V-H, Zhang H. Log-based Anomaly Detection Without Log Parsing. In: 2021 36th IEEE/ACM International Conference on Automated Software Engineering (ASE), 2021. 492–504. 10.1109/ase51524.2021.9678773

[17] Yang L, Chen J, Wang Z, Wang W, Jiang J, Dong X, et al. PLELog: Semi-Supervised Log-Based Anomaly Detection via Probabilistic Label Estimation. In: 2021 IEEE/ACM 43rd International Conference on Software Engineering: Companion Proceedings (ICSE-Companion), 2021. 230–1. 10.1109/icse-companion52605.2021.00106

[18] SuJ, AhmedM, LuY, PanS, BoW, LiuY. RoFormer: Enhanced transformer with Rotary Position Embedding. Neurocomputing. 2024;568:127063. doi: 10.1016/j.neucom.2023.127063

[19] Zhao N, Wang H, Li Z, Peng X, Wang G, Pan Z, et al. An empirical investigation of practical log anomaly detection for online service systems. In: Proceedings of the 29th ACM Joint Meeting on European Software Engineering Conference and Symposium on the Foundations of Software Engineering, 2021. 1404–15. 10.1145/3468264.3473933

[20] Du M, Li F. Spell: Streaming Parsing of System Event Logs. In: 2016 IEEE 16th International Conference on Data Mining (ICDM), 2016. 859–64. 10.1109/icdm.2016.0103

[21] Liu Y, Zhang X, He S, Zhang H, Li L, Kang Y, et al. UniParser: A Unified Log Parser for Heterogeneous Log Data. In: Proceedings of the ACM Web Conference 2022, 2022. 1893–901. 10.1145/3485447.3511993

[22] Lin Q, Zhang H, Lou J-G, Zhang Y, Chen X. Log clustering based problem identification for online service systems. In: Proceedings of the 38th International Conference on Software Engineering Companion, 2016. 102–11. 10.1145/2889160.2889232

[23] HuangS, LiuY, FungC, HeR, ZhaoY, YangH, et al. HitAnomaly: Hierarchical Transformers for Anomaly Detection in System Log. IEEE Trans Netw Serv Manage. 2020;17(4):2064–76. doi: 10.1109/tnsm.2020.3034647

[24] ChaiX, ZhangH, ZhangJ, SunY, DasSK. Log Sequence Anomaly Detection Based on Template and Parameter Parsing via BERT. IEEE Trans Dependable and Secure Comput. 2025;22(2):1150–67. doi: 10.1109/tdsc.2024.3428538

[25] GuoH, YangJ, LiuJ, BaiJ, WangB, LiZ, et al. LogFormer: A Pre-train and Tuning Pipeline for Log Anomaly Detection. AAAI. 2024;38(1):135–43. doi: 10.1609/aaai.v38i1.27764

[26] Reimers N, Gurevych I. Sentence-BERT: Sentence Embeddings using Siamese BERT-Networks. In: Proceedings of the 2019 Conference on Empirical Methods in Natural Language Processing and the 9th International Joint Conference on Natural Language Processing (EMNLP-IJCNLP), 2019. 3980–90. 10.18653/v1/d19-1410

[27] KhoslaP, TeterwakP, WangC, SarnaA, TianY, IsolaP. Supervised contrastive learning. Advances in Neural Information Processing Systems. 2020;33:18661–73.

[28] SnellJ, SwerskyK, ZemelR. Prototypical networks for few-shot learning. Advances in Neural Information Processing Systems. 2017;30.

[29] VinyalsO, BlundellC, LillicrapT, KavukcuogluK, WierstraD. Matching Networks for One Shot Learning.Advances in Neural Information Processing Systems. vol. 29. Curran Associates, Inc.; 2016. Available from: https://proceedings.neurips.cc/paper_files/paper/2016/file/90e1357833654983612fb05e3ec9148c-Paper.pdf

[30] ChengL, ZhangS, ZhangH, LiuQ, DiB, NiyatoD, et al. Large-Small Model Collaboration in Mobile Edge Networks With Heterogeneous Computational Resources. IEEE J Sel Areas Commun. 2026;44:2733–49. doi: 10.1109/jsac.2025.3644295

[31] Oliner A, Stearley J. What Supercomputers Say: A Study of Five System Logs. In: 37th Annual IEEE/IFIP International Conference on Dependable Systems and Networks (DSN’07), 2007. 575–84. 10.1109/dsn.2007.103

[32] LandauerM, SkopikF, FrankM, HotwagnerW, WurzenbergerM, RauberA. Maintainable Log Datasets for Evaluation of Intrusion Detection Systems. IEEE Trans Dependable and Secure Comput. 2023;20(4):3466–82. doi: 10.1109/tdsc.2022.3201582
