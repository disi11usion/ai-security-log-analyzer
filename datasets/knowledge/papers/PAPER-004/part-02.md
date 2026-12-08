# A comprehensive study of machine learning techniques for log-based anomaly detection

> Project provenance — PAPER-004. Authors: Shan Ali; Chaima Boufaied; Domenico Bianculli; Paula Branco; Lionel Briand. Empirical Software Engineering, 2025. DOI: https://doi.org/10.1007/s10664-025-10669-3. © The Author(s) 2025 License: [CC-BY-4.0](https://creativecommons.org/licenses/by/4.0/). Converted from the PMC deposited journal JATS. Original article wording is retained; formatting is adapted, and unavailable or excluded assets are marked. Source: https://pmc.ncbi.nlm.nih.gov/articles/PMC12185583/.

> Part 2 of 4. Section range: Empirical Study Design.

## Empirical Study Design

### Research Questions

The goal of our study is to evaluate alternative ML techniques (described in Section 2) when applied to the detection of execution path log anomalies, considering both supervised and semi-supervised, traditional and deep learning techniques. The evaluation is performed based on the four evaluation criteria described in Section 3. We address the following research questions:

- RQ1: How do supervised traditional ML and deep learning techniques compare at detecting execution path log anomalies?
- RQ2: How do supervised traditional ML and deep learning techniques compare in terms of time performance?
- RQ3: How do semi-supervised traditional ML and deep learning techniques compare at detecting execution path log anomalies?
- RQ4: How do semi-supervised traditional ML and deep learning techniques compare in terms of time performance?

These research questions are motivated by the fact that traditional ML techniques are less data hungry and typically less time consuming than deep learning ones when it comes to training the corresponding ML models, and are therefore more practical in many contexts. Therefore, if the loss in detection accuracy is acceptable, assuming there is any, and if the time performance is significantly better than the one recorded for deep ML techniques, traditional ML techniques are preferable. Similarly, given the scarcity of anomalies in many logs, semi-supervised techniques should be considered in certain contexts. Further, a ML technique, regardless of its type (traditional or deep), when evaluated on the same dataset, can show wide variation in detection accuracy or time performance from one hyperparameter setting to another. This motivates us to study the sensitivity of such accuracy and performance to hyperparameter tuning.

### Benchmark Datasets

All of the LAD studies illustrated in Table 1 have been evaluated on at least one of the seven public labeled benchmark datasets (HDFS, Hadoop, BGL, Thunderbird, Spirit, OpenStack and Hades) listed in Column Public Datasets. These benchmark datasets, except for Spirit and Hades, are published in the LogHub dataset collection (He et al. 2020). Most of these datasets are collected from real system executions (HDFS Xu et al. 2009, Hadoop Lin et al. 2016, BGL Oliner and Stearley 2007, Thunderbird Oliner and Stearley 2007, Spirit Oliner and Stearley 2007 and OpenStack Du et al. 2017), whereas one dataset (Hades Lee et al. 2023) is generated from a simulated system. Further, different synthetic versions of the first versions of HDFS, BGL and Thunderbird datasets have been proposed in the context of the empirical evaluation of some of the LAD techniques considered in this study. These versions have been obtained by removing, inserting, or shuffling log events within log event sequences to study the impact of log instability on LAD accuracy. These synthetic datasets are marked with $$\diamond $$ symbol in Column Public Datasets in the table. As seen in Table 1, HDFS and BGL are the most commonly used benchmark datasets across LAD studies. Hades has been only used in one LAD study (Lee et al. 2023) as it has only been released recently.

In this empirical study, we evaluate ML techniques on datasets that are i) suitable for detecting execution path log anomalies (i.e., datasets containing sequences of log messages), ii) labeled, and iii) publicly available. Public benchmark datasets are either labeled at the level of a single log message (BGL, Thunderbird, Spirit, and Hades) or at the level of a session (HDFS, Hadoop, and OpenStack), representing a full system execution. We therefore regroup these datasets into two categories, based on the nature of their original labeling: log message-based or session-based datasets.

Among the seven public benchmark datasets we identified satisfying our requirements, OpenStack is too imbalanced (i.e., anomalies are only injected in four out of 2069 sequences of log event occurrences) and contains a high overlap of 98.5% between normal and anomalous log event sequences (identical sequences) according to findings reported in a recent study (Landauer et al. 2024), and is thus not suitable for our experiments. As an alternative dataset, we used F-dataset (Cotroneo et al. 2019), which was recently reported in the experiments of the Semparser (Huo et al. 2023) technique.

A recent empirical study (Landauer et al. 2024) recommended the ADFA-LD (Australian Defence Force Academy Log Dataset) dataset (Creech and Hu 2013) for evaluating LAD techniques, as its log anomalies are more complex to detect than those in commonly used benchmark datasets (HDFS, Hadoop, BGL and Thunderbird). However, we could not include ADFA-LD in our experiments since only a preprocessed version with numeric identifiers is available, making it unsuitable for our study, where ML techniques (except DeepLog) are fed with semantics encoding of the original log messages (see Section 4). Overall, we evaluated the ML-based LAD techniques on the seven aforementioned datasets.

Since all but one of the datasets are unstructured, we used the Drain (He et al. 2017) log parsing tool to parse them. We chose Drain since it was already used to parse the logs in the Hades dataset (whose log templates are included in the replication package of the corresponding paper Lee et al. 2023); moreover, Drain has shown to fare much better than other log parsing tools (Khan et al. 2022). We configured Drain with i) the default settings (similarity threshold = 0.5 and tree depth = 4), that are commonly adopted in LAD studies (Le and Zhang 2022; Guo et al. 2021; Li et al. 2022), and ii) the default regular expressions5.

In the following, we describe in more detail the datasets we used in our empirical study.

#### Session-based Datasets

The Hadoop Distributed File System (HDFS) dataset was produced from more than 200 nodes of the Amazon EC2 web service. HDFS contains 11175629 log messages collected from 575061 different labeled blocks representing 558223 normal and 16838 anomalous program executions.

The Hadoop dataset contains logs collected from a computing cluster running two MapReduce jobs (WordCount and PageRank). Different types of failures (e.g., machine shut-down, network disconnection, full hard disk) were injected in the logs. The dataset contains 978 executions; 167 logs are normal and the remaining ones (811 logs) are abnormal.

The F-dataset is a synthesized version of the OpenStack dataset that integrates additional failure tests across three subsystems-Cinder, Nova, and Neutron-by injecting 16 distinct types of API error failures. The dataset contains 1640 executions; 1189 are normal and the remaining ones (451 logs) are abnormal.

Table 3 shows the main characteristics of the three session-based datasets used in our experiments. Column #Temp. indicates the number of unique templates extracted from the original log messages using the Drain tool. Columns #N and #A under #Seq indicate the total number of normal and anomalous log event sequences, respectively. Column IR represents the percentage of log event sequences from the minority class6. Columns Min and Max under #Len denote the minimum and the maximum sequence length, respectively. We therefore observe that the three session-based datasets HDFS, Hadoop, and F-dataset are imbalanced, where normal sequences represent the majority class on HDFS and F-dataset and anomalous sequences represent the majority class on Hadoop. Further, HDFS is more imbalanced than both Hadoop and F-dataset. The percentage of log event sequences from the minority class in the former represents 2.93% of the dataset (16838 anomalous sequences out of a total of 575061 sequences), while the percentages in the other datasets are 17.08% for Hadoop (167 normal sequences out of 978 sequences) and 27.5% for F-dataset (1189 normal sequences out of a total of 1640 sequences).

#### Log message-based Datasets

The BGL dataset contains logs collected from a BlueGene/L supercomputer system at Lawrence Livermore National Labs (LLNL), California. The dataset contains 4747963 labeled log messages among which 348460 log messages are anomalous (the remaining 4399503 log messages are labeled as normal).

The Thunderbird dataset contains logs collected from a supercomputer system at Sandia National Labs (SNL). The dataset contains more than 200000000 log messages labeled by system engineers. In this study, we selected the first ten million7 log messages from the first version of the Thunderbird dataset. It contains 353794 anomalous log messages while the remaining 9646206 are normal.

The Spirit dataset contains aggregated system logs collected from a super computing system at Sandia National Labs. The dataset contains more than 172000000 labeled log messages. In this study, we selected the first five million8 log messages from the first version of the dataset. The selected subset contains 4235110 normal log messages while the remaining 764890 log messages are labeled as anomalous.

The Hades dataset contains logs that were obtained by injecting faults on Apache Spark. It is shared by a recent work (Lee et al. 2023) in which a novel semi-supervised ML technique is proposed for large-scale software systems. The dataset consists of 37.64MB of log files collected over a duration of 95.87 hours. The authors share a structured version of the dataset obtained from Drain. Hades contains 1048575 labeled log messages, among which only 575 log messages are anomalous.

**Table 3**

Characteristics of session-based Benchmark Datasets

| Dataset | # Temp. | #Seq [colspan=3] | #Len [colspan=2] |  |  |  |
| --- | --- | --- | --- | --- | --- | --- |
|  |  | #N | #A | IR | Min | Max |
| HDFS | 48 | 558223 | 16838 | 2.93% | 1 | 297 |
| Hadoop | 340 | 167 | 811 | 17.08% | 5 | 11846 |
| F-dataset | 97 | 1189 | 451 | 27.5% | 35 | 1616 |

Recall that unlike session-based datasets in which sequences are labeled and determined by full executions of a system, log message-based datasets are labeled at the level of individual log messages and do not provide any indication about how to regroup the different log messages into sequences (see Section 2.2). Therefore, a log message grouping (Landauer et al. 2023) step first needs to be applied to such datasets. More in detail, in some studies log messages are grouped using log message-based windows (Huang et al. 2020; Meng et al. 2019; Yang et al. 2021; Liu et al. 2021; Wang et al. 2022; Le and Zhang 2021, 2022) or timestamp-based windows (Qi et al. 2023; Guo et al. 2021; Le and Zhang 2022). Each of these log message-based grouping strategies can be further split into fixed and sliding windows.

### Evaluation Metrics

In the context of (log-based) anomaly detection, we define the standard concepts of True Positive, False Positive, True Negative, and False Negative as follows:

- TP (True Positive)9 is the number of the abnormal sequences of log event occurrences that are correctly detected by the model.
- FP (False Positive) is the number of normal sequences of log event occurrences that are wrongly identified as anomalies by the model.
- TN (True Negative) are normal sequences of log event occurrences that are classified correctly.
- FN (False Negative) is the number of abnormal sequences of log event occurrences that are not detected by the model.

In Table 4, we list the evaluation metrics adopted in the existing studies (already introduced in Section 3) to evaluate the corresponding LAD techniques. Precision (column Prec) indicates the percentage of the correctly detected anomalous sequences of log event occurrences over all the anomalous sequences detected by the model; the corresponding formula is $${Prec}=\frac{{TP}}{{TP}+{FP}}$$. Recall (column Rec) is the percentage of sequences of log event occurrences that are correctly identified as anomalous over all real anomalous sequences in the dataset; it is defined as: $${Rec}=\frac{{TP}}{{TP}+{FN}}$$. The F1-score (column F1) represents the harmonic mean of precision and recall: $${F1}=\frac{2 * {Prec} * {Rec}}{{Prec} + {Rec}}$$. Specificity (column Spec) is the percentage of sequences of log event occurrences that are correctly identified as normal over all real normal sequences in the dataset; it is defined as: $${Spec}=\frac{{TN}}{{TN}+{FP}}$$. Accuracy (column Acc) is defined as: $${Acc}=\frac{{TP} + {TN}}{{TP}+{TN}+{FN}+{FP}}$$. False Positive Rate (column FPR) is defined as: $${FPR}=\frac{{FP}}{{FP}+{TN}}$$. The corresponding formula for the Area Under Curve (column AUC) is : $${AUC}=\frac{{Rec} + (1 - {FPR})}{{2}}$$.

**Table 4**

Evaluation metrics considered in existing studies

| Study | Prec | Rec | F1 | Acc | Spec | FPR | AUC |
| --- | --- | --- | --- | --- | --- | --- | --- |
| Du et al. (2017) (DeepLog) | $$\checkmark $$ | $$\checkmark $$ | $$\checkmark $$ | $$\times $$ | $$\times $$ | $$\times $$ | $$\times $$ |
| Zhu et al. (2020) (LogNL) | $$\checkmark $$ | $$\checkmark $$ | $$\checkmark $$ | $$\times $$ | $$\times $$ | $$\times $$ | $$\times $$ |
| Xie et al. (2020) (Att-Gru) | $$\checkmark $$ | $$\checkmark $$ | $$\checkmark $$ | $$\checkmark $$ | $$\times $$ | $$\times $$ | $$\times $$ |
| Huang et al. (2020) (HitAnomaly) | $$\checkmark $$ | $$\checkmark $$ | $$\checkmark $$ | $$\times $$ | $$\times $$ | $$\times $$ | $$\times $$ |
| Liu et al. (2021) (LogNads) | $$\checkmark $$ | $$\checkmark $$ | $$\checkmark $$ | $$\checkmark $$ | $$\times $$ | $$\checkmark $$ | $$\checkmark $$ |
| Meng et al. (2019) (LogAnomaly) | $$\checkmark $$ | $$\checkmark $$ | $$\checkmark $$ | $$\times $$ | $$\times $$ | $$\times $$ | $$\times $$ |
| Yang et al. (2021) (PleLog) | $$\checkmark $$ | $$\checkmark $$ | $$\checkmark $$ | $$\times $$ | $$\times $$ | $$\times $$ | $$\times $$ |
| Zhang et al. (2019) (LogRobust) | $$\checkmark $$ | $$\checkmark $$ | $$\checkmark $$ | $$\times $$ | $$\times $$ | $$\times $$ | $$\times $$ |
| Lu et al. (2018) | $$\checkmark $$ | $$\checkmark $$ | $$\checkmark $$ | $$\times $$ | $$\times $$ | $$\times $$ | $$\times $$ |
| Wang et al. (2022) (LightLog) | $$\checkmark $$ | $$\checkmark $$ | $$\checkmark $$ | $$\times $$ | $$\times $$ | $$\times $$ | $$\times $$ |
| Le and Zhang (2021) (NeuralLog) | $$\checkmark $$ | $$\checkmark $$ | $$\checkmark $$ | $$\times $$ | $$\times $$ | $$\times $$ | $$\times $$ |
| Guo et al. (2021) (logBert) | $$\checkmark $$ | $$\checkmark $$ | $$\checkmark $$ | $$\times $$ | $$\times $$ | $$\times $$ | $$\times $$ |
| Qi et al. (2023) (LogEncoder) | $$\checkmark $$ | $$\checkmark $$ | $$\checkmark $$ | $$\times $$ | $$\times $$ | $$\times $$ | $$\times $$ |
| Chen et al. (2022) (EdgeLog) | $$\checkmark $$ | $$\checkmark $$ | $$\checkmark $$ | $$\times $$ | $$\times $$ | $$\times $$ | $$\times $$ |
| Qi et al. (2022) (AdAnomaly) | $$\checkmark $$ | $$\checkmark $$ | $$\checkmark $$ | $$\times $$ | $$\times $$ | $$\times $$ | $$\times $$ |
| Catillo et al. (2022) (AutoLog) | $$\checkmark $$ | $$\checkmark $$ | $$\checkmark $$ | $$\times $$ | $$\times $$ | $$\times $$ | $$\times $$ |
| Zhang et al. (2023) (LayerLog) | $$\checkmark $$ | $$\checkmark $$ | $$\checkmark $$ | $$\times $$ | $$\times $$ | $$\times $$ | $$\times $$ |
| Almodovar et al. (2023) (LogFit) | $$\checkmark $$ | $$\checkmark $$ | $$\checkmark $$ | $$\times $$ | $$\checkmark $$ | $$\times $$ | $$\times $$ |
| Xia et al. (2021) (LogGan) | $$\checkmark $$ | $$\checkmark $$ | $$\checkmark $$ | $$\times $$ | $$\times $$ | $$\times $$ | $$\times $$ |
| Hashemi and Mäntylä (2021) (OneLog) | $$\checkmark $$ | $$\checkmark $$ | $$\checkmark $$ | $$\times $$ | $$\times $$ | $$\times $$ | $$\times $$ |
| Du et al. (2021) (LogAttention) | $$\checkmark $$ | $$\checkmark $$ | $$\checkmark $$ | $$\times $$ | $$\times $$ | $$\times $$ | $$\times $$ |
| Li et al. (2022) (SwissLog) | $$\checkmark $$ | $$\checkmark $$ | $$\checkmark $$ | $$\times $$ | $$\times $$ | $$\times $$ | $$\times $$ |
| Xie et al. (2022) (LogGD) | $$\checkmark $$ | $$\checkmark $$ | $$\checkmark $$ | $$\times $$ | $$\times $$ | $$\times $$ | $$\times $$ |
| Huang et al. (2023) (HilBert) | $$\checkmark $$ | $$\checkmark $$ | $$\checkmark $$ | $$\times $$ | $$\times $$ | $$\times $$ | $$\times $$ |
| Han et al. (2021) (InterpretableSAD) | $$\checkmark $$ | $$\checkmark $$ | $$\checkmark $$ | $$\times $$ | $$\times $$ | $$\times $$ | $$\times $$ |
| Lee et al. (2023) (Hades) | $$\checkmark $$ | $$\checkmark $$ | $$\checkmark $$ | $$\times $$ | $$\times $$ | $$\times $$ | $$\times $$ |
| Chen et al. (2021) | $$\checkmark $$ | $$\checkmark $$ | $$\checkmark $$ | $$\times $$ | $$\times $$ | $$\times $$ | $$\times $$ |
| Le and Zhang (2022) | $$\checkmark $$ | $$\checkmark $$ | $$\checkmark $$ | $$\times $$ | $$\checkmark $$ | $$\times $$ | $$\times $$ |
| Wu et al. (2023) | $$\checkmark $$ | $$\checkmark $$ | $$\checkmark $$ | $$\times $$ | $$\times $$ | $$\times $$ | $$\times $$ |
| Yu et al. (2024) | $$\checkmark $$ | $$\checkmark $$ | $$\checkmark $$ | $$\times $$ | $$\times $$ | $$\times $$ | $$\times $$ |
| Li et al. (2024) (Logs2Graphs) | $$\checkmark $$ | $$\times $$ | $$\times $$ | $$\times $$ | $$\times $$ | $$\times $$ | $$\checkmark $$ |
| Xiao et al. (2024)(ContexLog) | $$\checkmark $$ | $$\checkmark $$ | $$\checkmark $$ | $$\times $$ | $$\times $$ | $$\times $$ | $$\times $$ |
| Guo et al. (2024)(LogFormer) | $$\checkmark $$ | $$\checkmark $$ | $$\checkmark $$ | $$\times $$ | $$\times $$ | $$\times $$ | $$\times $$ |
| Zang et al. (2024) (MLAD) | $$\checkmark $$ | $$\checkmark $$ | $$\checkmark $$ | $$\times $$ | $$\times $$ | $$\times $$ | $$\times $$ |
| Yin et al. (2024) (BTCNLog) | $$\checkmark $$ | $$\checkmark $$ | $$\checkmark $$ | $$\times $$ | $$\checkmark $$ | $$\times $$ | $$\times $$ |
| Lin et al. (2024) (FastLogAD) | $$\checkmark $$ | $$\checkmark $$ | $$\checkmark $$ | $$\times $$ | $$\times $$ | $$\times $$ | $$\times $$ |
| Gong et al. (2024) (LogETA) | $$\checkmark $$ | $$\checkmark $$ | $$\checkmark $$ | $$\times $$ | $$\times $$ | $$\times $$ | $$\checkmark $$ |
| Wang et al. (2024) (LogGT) | $$\checkmark $$ | $$\checkmark $$ | $$\checkmark $$ | $$\times $$ | $$\times $$ | $$\times $$ | $$\checkmark $$ |
| Landauer et al. (2024) | $$\checkmark $$ | $$\checkmark $$ | $$\checkmark $$ | $$\times $$ | $$\checkmark $$ | $$\times $$ | $$\times $$ |
| Yang et al. (2024) (SemPCA) | $$\checkmark $$ | $$\checkmark $$ | $$\checkmark $$ | $$\times $$ | $$\times $$ | $$\times $$ | $$\times $$ |
| Nguyen et al. (2024) (DistilLog) | $$\checkmark $$ | $$\checkmark $$ | $$\checkmark $$ | $$\times $$ | $$\times $$ | $$\times $$ | $$\times $$ |
| Adeba et al. (2024) (SaRLog) | $$\checkmark $$ | $$\checkmark $$ | $$\checkmark $$ | $$\times $$ | $$\times $$ | $$\times $$ | $$\times $$ |

We indicate whether or not an evaluation metric is used to evaluate the ML techniques in each LAD study, using symbols $$\checkmark $$ and $$\times $$, respectively. As shown in Table 4, most of the studies (41 out of 42) evaluated the different LAD techniques by means of Prec, Rec and F1. This is because most of the log-based datasets (see Section 5.2) are highly imbalanced, with normal log event sequences representing the majority class. This imbalance makes evaluation metrics such as the F1-score, which prioritize the accurate detection of the minority (anomalous log event sequences) class, particularly valuable for assessing the detection accuracy of log anomalies.

In contrast, evaluation metrics such as accuracy (Acc) can be misleading in such contexts, as they are skewed by the majority class and, therefore, unreliable for evaluating LAD techniques (Yao and Shepperd 2021). Similarly, while AUC measures the ability of a model to distinguish between normal and anomalous log event sequences across various thresholds, it does not provide detailed insights into precision or false positive rates-key factors in imbalanced scenarios where the majority class heavily influences the detection accuracy (Hancock et al. 2023). Further, FPR, which quantifies the proportion of normal log event sequences incorrectly classified as anomalous can be problematic in the context of imbalanced log-based datasets. This is because the false positives become obfuscated by the large number of normal log event sequences (the negative class). Since the denominator in the definition of FPR is the size of the negative class (the total number of FP and TN), which is considerably larger in such datasets, even notable changes in the number of false positives may appear negligible. This limitation makes FPR an unsuitable evaluation metric for effectively evaluating LAD techniques in scenarios where minimizing false alarms is critical (Hancock et al. 2023). For these reasons, we adopt Prec, Rec and F1 to assess the detection accuracy of the different ML techniques considered in our study.

Further, although specificity is not commonly reported in the literature (it was used in only four studies), we select this evaluation metric because i) it is relevant for assessing the ability of ML models to recognize normal log event sequences (the majority class in most benchmark datasets) and ii) its usage was strongly recommended in a recent empirical study (Le and Zhang 2022), in which deep ML techniques show a low specificity (below 0.5), revealing that the corresponding models perform poorly by classifying many normal log event sequences as anomalies, causing many false alarms.

### Experimental Setup

In this empirical study, as discussed in Section 2, we consider nine alternative ML techniques. Three of them are traditional: SVM, RF (supervised) and OC-SVM (semi-supervised); see Section 2.3. The others are deep learning-based: LogRobust (Zhang et al. 2019), LSTM (Hochreiter and Schmidhuber 1997), NeuralLog (Le and Zhang 2021)10(supervised), DeepLog (Du et al. 2017,) and Logs2Graphs (Li et al. 2024) (semi-supervised); see Section 2.4.

#### Hyperparameter Settings

Each of the nine alternative ML techniques considered in our study requires hyperparameter tuning before models can be trained. In the following, we provide the hyperparameter settings associated with each of the techniques considered in this study.

- SVM. We used the RBF kernel function, set the values of C to {1, 10, 100, 1000} and $$\gamma $$ to {0.0001, 0.001, 0.01, 0.1}. These values of $$\gamma $$ and C are within the range of values that were recommended in a study (Probst et al. 2019) in which hyperparameter tuning was conducted to assess the impact of different hyperparameter settings on the detection accuracy of SVM on 38 datasets. Setting the hyperparameters of SVM to the above values leads to 16 different hyperparameter settings (i.e., combinations of hyperparameter values).
- RF. We set the number of decision trees dTr to values ranging from 10 to 100 in steps of 10 based on the findings reported in the past studies (Oshiro et al. 2012; Probst and Boulesteix 2018) which thoroughly investigated the impact of the number of decision trees on the detection accuracy of RF using a large number of datasets. The findings suggest that RF can achieve the highest detection accuracy using 100 trees. Additionally, considering that computational time (training and prediction time) increases linearly with the number of trees (Probst et al. 2019), we aimed to strike a balance between the detection accuracy and the computational time. Consequently, we opted for dTr values ranging from 10 to 100 in steps of 10. We set the number of features sFeat in a single node of each decision tree to the square root11 of the total number of features (i.e., the total features represent the $${d}=300$$ dimensions of the encoded sequence of log event occurrences as defined in Section 4), leading to 10 hyperparameter settings.
- OC-SVM. We used the RBF kernel function and set the values of $$\nu $$ from 0.1 to 0.9 in steps of 0.1. The selection of $$\nu $$ values aligns with the recommendations from a previous study (Yu and Kang 2019) in which they studied the impact of $$\nu $$ hyperparameter on the performance of OC-SVM, considering different values of $$\nu $$ ranging within the interval bounded by 0.02 and 1 on ten benchmark datasets. For $$\gamma $$ hyperparameter, — similarly to the SVM settings — we selected values in {0.0001, 0.001, 0.01, 0.1}, leading to 36 different hyperparameter settings.
- LSTM, LogRobust, DeepLog, NeuralLog, and Logs2Graphs. To train these deep learning-based techniques12, we set the loss function lF to the binary cross entropy, the optimizer opt to the three commonly used optimizers (adam, rmsprop, and adadelta). According to Perin and Picek (2021), adam and rmsprop are more suitable on small neural networks (e.g., a small number of hidden layers and a small number of neurons), whereas adadelta is more suitable for larger neural networks. Further, another study (Okewu et al. 2019) suggests that the three selected optimizers (adadelta, adam and rmsprop) lead to a high detection accuracy of deep learning ML techniques based on CNN. We therefore selected these three optimizers to conduct our experiments. We set the batch size bS to three different values (32, 64 and 128) specifically in multiples of 32. We remark that a batch size of 32 was recommended as a default value by Bengio (2012). We also set the number of hidden layers hL to 2 and the number of epochs13epN to {10, 50, 100, 150}, leading to 36 different hyperparameter settings for each of these techniques. As LogRobust is defined with an additional hyperparameter nEpStop, we set the latter to 10, as adopted by a previous empirical study (Le and Zhang 2022). For the hyperparameters that are restricted to the definition of transformer-based (attH and ffnS) and GNN-based models (cL, k and embD) and do not apply to RNN-based models, we set the corresponding values to the ones used in the original papers (see Section 2.4).

### Experimental Methodology

In this section, we discuss the experimental methodology we adopted to answer the four research questions. More in detail, we first present the grouping strategy we follow to group log messages in log message-based datasets. We then explain how we perform the hyperparameter tuning and evaluate the different ML techniques across session-based and log message-based datasets.

#### Log message-based Grouping Strategy

Due to the inconsistent use of fixed window sizes across studies and the lack of coverage of all alternative techniques and common benchmark datasets (BGL, Thunderbird and Spirit) in existing studies, we assess the impact of the size of fixed log message-based windows on the detection accuracy of the traditional and deep, supervised and semi-supervised ML techniques, considering nine window sizes (ws) ranging from 10 to 300.

**Table 5**

Characteristics of log message-based Benchmark Datasets

| Data. | #Temp. | Seq. | Window Size [colspan=9] |  |  |  |  |  |  |  |  |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
|  |  |  | 10 | 15 | 20 | 50 | 100 | 150 | 200 | 250 | 300 |
| Hades | 117 | #N | 104718 | 69776 | 52314 | 20887 | 10410 | 6921 | 5184 | 4132 | 3439 |
|  |  | #A | 139 | 128 | 114 | 84 | 75 | 69 | 58 | 62 | 56 |
|  |  | IR | 0.13% | 0.18% | 0.22% | 0.40% | 0.72% | 0.99% | 1.11% | 1.48% | 1.60% |
| BGL | 1425 | #N | 432326 | 287671 | 215418 | 85465 | 42310 | 28004 | 20885 | 16621 | 13775 |
|  |  | #A | 39023 | 26561 | 20256 | 8804 | 4824 | 3419 | 2682 | 2232 | 1936 |
|  |  | IR | 8.28% | 8.45% | 8.59% | 9.34% | 10.23% | 10.88% | 11.38% | 11.84% | 12.32% |
| Thunderbird | 4265 | #N | 832313 | 525125 | 377278 | 129342 | 61737 | 40501 | 30096 | 23925 | 19829 |
|  |  | #A | 167686 | 141541 | 122721 | 70657 | 38262 | 26165 | 19903 | 16074 | 13504 |
|  |  | IR | 16.77% | 21.23% | 24.54% | 35.33% | 38.26% | 39.25% | 39.81% | 40.19% | 40.51% |
| Spirit | 15487 | #N | 353642 | 230075 | 169976 | 64611 | 30270 | 18987 | 13399 | 10153 | 8131 |
|  |  | #A | 146356 | 103257 | 80023 | 35388 | 19729 | 14346 | 11600 | 9846 | 8535 |
|  |  | IR | 29.27% | 30.98% | 32.01% | 35.39% | 39.46% | 43.04% | 46.40% | 49.23% | 48.79% |

Table 5 describes the characteristics of the four log message-based datasets based on the nine window sizes we considered in our study (Column Window size). For each dataset, we indicate: the number of unique templates extracted from the original log messages (Column #Temp.); the total number of normal and anomalous sequences (Column #N and Column #A under Seq., respectively); the percentage of log event sequences from the minority class (Column IR under Seq.) computed for each window size in the different log message-based datasets. As shown in Table 5, log message-based datasets become less imbalanced with the increase of window size. In other words, the percentage of log event sequences from the minority class (Column IR) increases from small to large window sizes, across datasets. For instance, we observe that Hades is the most imbalanced dataset, in which the percentage of log event sequences from the minority class varies between 0.13% on $${ws}=10$$ and 1.60% on $${ws}=300$$. Spirit is one of the two less imbalanced log message-based datasets. The percentage of log event sequences from the minority class ranges between 29.27% and 49.23% on $${ws}=10$$ and $${ws}=250$$, respectively.

#### Hyperparameter Tuning Phase

Table 6 summarizes the strategy we followed to divide the benchmark datasets so as to enable training. Symbol $$C_1$$ denotes the majority class in each dataset, whereas $$C_2$$ denotes the minority class14. Column Learning indicates the learning type, semi-supervised or supervised. We divided each dataset used in our experiments into training, validation15, and testing sets and assigned different proportions for these sets depending on the learning type of each technique as follows:

- Semi-supervised. Models are trained on 70% of the majority class, validated on 10% of each class and tested on the remaining set (20% $$C_1$$ and 90% $$C_2$$).
- Supervised. Models are trained on 70% of each class, validated on 10% of each class, and tested on the remaining set (20% $$C_1$$ and 20% $$C_2$$).

**Table 6**

Set up of benchmark datasets

| Learning | Training | Validation | Test |
| --- | --- | --- | --- |
| Semi-supervised | 70% $$C_1$$ | 10% $$C_1$$ | 20% $$C_1$$ |
|  |  | 10% $$C_2$$ | 90% $$C_2$$ |
| Supervised | 70% $$C_1$$ | 10% $$C_1$$ | 20% $$C_1$$ |
|  | 70% $$C_2$$ | 10% $$C_2$$ | 20% $$C_2$$ |

$$C_1$$ ($$C_2$$) is the majority (minority) class in each dataset

It is typically challenging to specify what hyperparameter values to use for a specific ML technique, on a particular dataset. Therefore, for each learning algorithm, we carried out hyperparameter tuning, using a grid search (Bergstra and Bengio 2012), which is one of the commonly used strategies.

To perform our experiments and answer all the research questions (see Section 5.1), we first trained the different ML techniques with features extracted from the seven benchmark datasets used in this study (see Section 5.2). We then test the different ML models on these datasets, considering different combinations of hyperparameter settings per technique (see Section 5.4.1). At the end of this step, we collected i) the different F1-score values and ii) the different training time values from both supervised and semi-supervised techniques to study their sensitivity to hyperparameter tuning.

For each hyperparameter setting, we trained the ML technique on the training set and validated it on the validation set. To avoid biased results and assess the stability of the detection accuracy of each technique, we repeated this process (training and validation) five times, computed precision, recall, F1-score, and Specificity, and recorded the computational time needed for the training phase (training time and validation time) for each iteration; we reported the average values from the five iterations.

Given that there are 16, 10 and 36 hyperparameter settings for the traditional techniques considered in this study (respectively, SVM, RF and OC-SVM) and 36 hyperparameter settings for each of the five deep learning techniques (LSTM, DeepLog, LogRobust, both versions of NeuralLog, and Logs2Graphs), the total number of hyperparameter settings considered in this study during hyperparameter tuning is 278. Concurrently executing16 each algorithm five times for all the 278 hyperparameter settings i) on three session-based datasets leads to $$5 \times {278} \times 3 = {4170}$$ executions and ii) on four log message-based datasets with nine different window sizes leads to $$ 5 \times {278} \times 4 \times 9 = {{50040}}$$ executions. The total number of executions is therefore set to 4170 + 50040 = 54210, leading to 1933 days ($$\approx $$ 5.30 years) of computation time.

We collected the average F1-score for each hyperparameter setting of a ML technique, across datasets, to analyze its sensitivity in terms of detection accuracy. Similarly, we collected the average computational time needed for the training phase for each hyperparameter setting to assess the time performance sensitivity of each technique, considering each dataset separately.

##### Best Hyperparameter Settings

Table 7 shows the hyperparameter settings that led to the highest detection accuracy on the validation set for each ML technique, on each benchmark dataset. Recall that unlike session-based datasets (HDFS, Hadoop, and F-dataset), log message-based datasets (Hades, BGL, Thunderbird and Spirit) are labeled at the level of individual log messages. After extracting log events from the raw log messages, we generated sequences of log event occurrences from such datasets using nine fixed window sizes (see Section 5.5.1). We therefore evaluated each ML technique on all window sizes and reported the results associated with the one which yields the highest detection accuracy in terms of F1-score.

**Table 7**

Best Hyperparameter Settings

| Technique | Hyper. | Dataset [colspan=7] |  |  |  |  |  |  |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
|  |  | HDFS | Hadoop | F-dataset | Hades | BGL | Thunderbird | Spirit |
| SVM | C | 1 | 1000 | 1000 | 1000 | 1000 | 10 | 1000 |
|  | $$\gamma $$ | 0.1 | 0.0001 | 0.1 | 0.001 | 0.001 | 0.1 | 0.01 |
| RF | dTr | 60 | 50 | 100 | 80 | 80 | 80 | 100 |
| LSTM | opt | adam | adam | adam | adam | rmsprop | adam | adam |
|  | epN | 150 | 10 | 150 | 100 | 10 | 150 | 100 |
|  | bS | 64 | 32 | 32 | 64 | 128 | 32 | 32 |
| LogRobust | opt | rmsprop | rmsprop | rmsprop | rmsprop | adam | rmsprop | adam |
|  | epN | 100 | 150 | 150 | 100 | 100 | 10 | 100 |
|  | bS | 64 | 128 | 128 | 32 | 128 | 64 | 64 |
| NeuralLog1 | opt | adadelta | rmsprop | rmsprop | adam | adam | rmsprop | adam |
|  | epN | 150 | 150 | 150 | 150 | 150 | 150 | 100 |
|  | bS | 32 | 128 | 128 | 128 | 128 | 32 | 128 |
| NeuralLog2 | opt | rmsprop | rmsprop | rmsprop | adam | rmsprop | rmsprop | adam |
|  | epN | 50 | 150 | 150 | 100 | 100 | 100 | 50 |
|  | bS | 128 | 128 | 128 | 64 | 128 | 64 | 128 |
| OC-SVM | $$\nu $$ | 0.2 | 0.1 | 0.3 | 0.1 | 0.1 | 0.9 | 0.4 |
|  | $$\gamma $$ | 0.0001 | 0.01 | 0.0001 | 0.1 | 0.1 | 0.0001 | 0.1 |
| DeepLog | opt | rmsprop | rmsprop | rmsprop | adam | adam | rmsprop | adam |
|  | epN | 10 | 150 | 100 | 50 | 100 | 150 | 150 |
|  | bS | 64 | 32 | 32 | 32 | 64 | 32 | 64 |
| Logs2Graphs | opt | rmsprop | rmsprop | adam | adadelta | adadelta | rmsprop | adadelta |
|  | epN | 100 | 150 | 150 | 50 | 50 | 10 | 150 |
|  | bS | 32 | 128 | 128 | 64 | 32 | 32 | 128 |

#### Testing Phase

We selected the best hyperparameter setting for each ML technique on each dataset obtained from the previous step to i) re-train the different ML models on the training and validation sets and ii) evaluate them on the test set. We repeated the process five times for each ML technique, on each dataset, and then computed precision, recall, and F1-score, as well as re-train time and test time per iteration17. We finally computed and reported the average F1-score and the average re-train time from the five iterations associated with the best hyperparameter setting for each ML technique, evaluated on each dataset, to reflect the best possible detection accuracy and time performance of that technique. More in details, each of the nine ML techniques was concurrently executed five times for the best hyperparameter setting on each of i) the three session-based datasets (HDFS , Hadoop and F-dataset), leading to $${9} \times 5 \times {3} = {135}$$ executions and ii) the four log message-based datasets (BGL, Thunderbird, Spirit and Hades) with nine window sizes leading to $${9} \times 5 \times 4 {\times 9} = {{1620}}$$ executions. The total number of executions during the testing phase is therefore set to $${135}+ {{1620}} = {{1755}}$$ leading to 96 days ($$\approx $$ three months) of computation time.

We remark that research questions RQ1 and RQ2 are both dedicated to supervised ML techniques, whereas RQ3 and RQ4 concern semi-supervised ones. We therefore used the same hyperparameter settings for RQ1 and RQ2. Similarly, RQ3 and RQ4 share the same settings.

#### Statistical Analysis of the Results

To assess the significance of the difference among the semi-supervised and supervised, traditional and deep ML techniques used in this study, we applied the non-parametric statistical Kruskal-Wallis test (Kruskal 1952) on the results obtained from answering our research questions. We selected the Kruskal-Wallis test because it is i) suitable for non-normally distributed data and ii) commonly used to evaluate the performance of ML techniques on multiple datasets. This test was chosen as it does not require assumptions about the underlying data distribution, making it particularly well-suited for comparing multiple independent groups, especially when dealing with datasets of varying sizes and distributions.

More in detail, we conducted five statistical tests, each associated with one of the evaluation criteria: a) detection accuracy, b) sensitivity of the detection accuracy to hyperparameter tuning, c1) time performance - re-training time; c2) time performance - prediction time, and d) the sensitivity of the time performance (training time) to hyperparameter tuning. We provided as input (score) to these tests i) the highest F1-score for each ML technique on each dataset; ii) the range of F1-score (i.e., the difference between the minimum and maximum F1-score) across hyperparameter settings from the sensitivity analysis; iii) the model re-training time and iv) the prediction time (both associated with the best F1-score reported for each ML technique on each dataset); v) the range of the training time (i.e., the difference between the minimum and maximum training time) across hyperparameter settings from the sensitivity analysis. More in detail, we performed the five statistical tests on the detection accuracy (in terms of F1-score) and the time performance of nine alternative ML techniques (see Sections 2.3 and 2.4) across seven datasets (see Section 5.2), leading to a sample size of 9 $$\times 7$$ = 63. For each of the five statistical tests, we set the null hypothesis to: “There is no significant difference among ML techniques across datasets”. We considered a confidence level of $$95\%$$, setting the significance level value to 0.05. We then calculated the test statistic and the corresponding p-value. We rejected the null hypothesis when the p-value was below that selected significance level ($$\text {p-value} < 0.05$$).

Further, we conducted a post-hoc analysis on the results associated with each of the evaluation criteria in which the null hypothesis was rejected. To do so, we applied the non-parametric pairwise post-hoc statistical Dunn’s test (Dunn 1964) to compare all the different pairs of ML techniques in terms of the sensitivity of the F1-score to hyperparameter tuning.

**Table 8**

Window sizes associated with the highest detection accuracy for supervised and semi-supervised, traditional and deep ML techniques

| Learning Type | Technique | Log message-based dataset [colspan=4] |  |  |  |
| --- | --- | --- | --- | --- | --- |
|  |  | Hades | BGL | Thunderbird | Spirit |
| Supervised | SVM | 15 | 15 | 50 | 20 |
|  | RF | 10 | 15 | 10 | 15 |
|  | LSTM | 15 | 15 | 10 | 20 |
|  | LogRobust | 10 | 10 | 20 | 10 |
|  | NeuralLog1 | 10 | 15 | 15 | 10 |
|  | NeuralLog2 | 10 | 15 | 15 | 50 |
| Semi-supervised | OC-SVM | 300 | 50 | 250 | 10 |
|  | DeepLog | 10 | 10 | 200 | 15 |
|  | Logs2Graphs | 10 | 200 | 15 | 10 |

**Table 9**

Comparison of the detection accuracy of supervised traditional and deep ML techniques on all datasets

| Dataset [colspan=2] | Metric | Technique [colspan=6] |  |  |  |  |  |  |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
|  |  |  | SVM | RF | LSTM | LogRobust | NeuralLog1 | NeuralLog2 |
| Session | HDFS | Prec | 99.20 | 99.64 | 98.41 | 100.00 | 99.32 | 99.64 |
|  |  | Rec | 99.91 | 99.91 | 98.69 | 99.48 | 97.34 | 92.56 |
|  |  | F1 | 99.56 | 99.78 | 98.53 | 99.74 | 98.31 | 95.60 |
|  |  | Spec | 99.98 | 99.99 | 99.95 | 100.00 | 100.00 | 100.00 |
|  | Hadoop | Prec | 82.74 | 82.87 | 82.74 | 82.74 | 83.33 | 83.33 |
|  |  | Rec | 100.00 | 97.91 | 100.00 | 100.00 | 100.00 | 100.00 |
|  |  | F1 | 90.56 | 89.76 | 90.56 | 90.56 | 90.91 | 90.91 |
|  |  | Spec | 0.00 | 2.94 | 0.00 | 0.00 | 0.00 | 0.00 |
|  | F-dataset | Prec | 98.68 | 93.97 | 100.00 | 0.00 | 0.00 | 0.00 |
|  |  | Rec | 82.42 | 99.34 | 61.76 | 0.00 | 0.00 | 0.00 |
|  |  | F1 | 89.82 | 96.58 | 76.25 | 0.00 | 0.00 | 0.00 |
|  |  | Spec | 99.58 | 97.56 | 100.00 | 99.50 | 100.00 | 100.00 |
| Log message | Hades | Prec | 100.00 | 100.00 | 95.05 | 95.00 | 100.00 | 60.00 |
|  |  | Rec | 88.46 | 57.14 | 73.85 | 53.57 | 73.33 | 42.86 |
|  |  | F1 | 93.88 | 72.73 | 83.11 | 68.50 | 84.00 | 49.26 |
|  |  | Spec | 100.00 | 100.00 | 99.99 | 100.00 | 100.00 | 100.00 |
|  | BGL | Prec | 97.52 | 93.29 | 97.49 | 99.79 | 99.97 | 99.66 |
|  |  | Rec | 92.38 | 78.96 | 84.27 | 95.50 | 99.91 | 98.76 |
|  |  | F1 | 94.88 | 85.46 | 90.39 | 97.59 | 99.94 | 99.21 |
|  |  | Spec | 99.78 | 99.46 | 99.80 | 99.98 | 100.00 | 99.97 |
|  | Thunderbird | Prec | 99.99 | 99.49 | 99.38 | 99.98 | 99.98 | 99.99 |
|  |  | Rec | 98.22 | 97.01 | 98.55 | 99.84 | 99.97 | 99.96 |
|  |  | F1 | 99.10 | 98.24 | 98.96 | 99.91 | 99.98 | 99.97 |
|  |  | Spec | 99.99 | 99.90 | 99.88 | 99.99 | 100.00 | 100.00 |
|  | Spirit | Prec | 97.87 | 98.60 | 97.98 | 100.00 | 99.98 | 99.96 |
|  |  | Rec | 97.53 | 85.33 | 93.31 | 95.76 | 99.97 | 99.77 |
|  |  | F1 | 97.70 | 91.49 | 95.57 | 97.83 | 99.98 | 99.86 |
|  |  | Spec | 99.00 | 99.46 | 99.08 | 100.00 | 100.00 | 99.98 |
