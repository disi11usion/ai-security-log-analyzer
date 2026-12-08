# A comprehensive study of machine learning techniques for log-based anomaly detection

> Project provenance — PAPER-004. Authors: Shan Ali; Chaima Boufaied; Domenico Bianculli; Paula Branco; Lionel Briand. Empirical Software Engineering, 2025. DOI: https://doi.org/10.1007/s10664-025-10669-3. © The Author(s) 2025 License: [CC-BY-4.0](https://creativecommons.org/licenses/by/4.0/). Converted from the PMC deposited journal JATS. Original article wording is retained; formatting is adapted, and unavailable or excluded assets are marked. Source: https://pmc.ncbi.nlm.nih.gov/articles/PMC12185583/.

> Part 3 of 4. Section range: Results · Conclusion and Future Work · Back matter · Acknowledgements · Author Contributions · Funding · Data Availability · Declarations.

## Results

### RQ1 - Detection accuracy of supervised traditional and deep ML techniques

#### Detection Accuracy

As shown in Table 9, both supervised traditional (SVM, RF) and deep (LSTM, LogRobust, NeuralLog1 and NeuralLog2) ML techniques show a high detection accuracy (F1-score) when evaluated on the session-based datasets HDFS and Hadoop, with better results on HDFS than Hadoop. On F-dataset, traditional ML techniques by far outperform deep ML techniques with the highest F1-score of 96.58 achieved by RF and the lowest F1-score (0.00) recorded for LogRobust and both versions of NeuralLog (NeuralLog1 and NeuralLog2). The low detection accuracy of the latter techniques is likely due to the small number of anomalous log event sequences in F-dataset relative to the other datasets, which makes it difficult for complex models like the attention-based RNN model (LogRobust) and the Transformer-based model (NeuralLog) to effectively learn the minority class features. We remark that the specificity of all supervised ML techniques is high and similar across session-based datasets except for Hadoop, due to the fact that the majority class of this dataset corresponds to anomalous log event sequences, making it challenging for the different supervised ML techniques to recognize the normal log event sequences.

**Fig. 3**

Impact of window size on the detection accuracy of supervised traditional and deep ML techniques on log message-based datasets

[Project conversion note: media asset not included.]

When evaluated on three log message-based datasets (BGL, Thunderbird, and Spirit), supervised ML techniques yield a high detection accuracy (in terms of F1-score), with slightly better results on Thunderbird and Spirit than BGL. Except for SVM, the remaining supervised ML techniques show a large decrease in F1-score when evaluated on Hades. More specifically, while SVM achieves an F1-score of 93.88, the F1-score of the remaining techniques ranges from 49.26 for NeuralLog2 to 84.00 for NeuralLog1, with 72.73 for RF. The higher F1-score of SVM on the most imbalanced dataset Hades, compared to that of the remaining supervised ML techniques, can be attributed to hyperparameters C, which penalizes the misclassification of the minority class (anomalous log event sequences), and $${\gamma }$$, which makes the decision boundary more flexible to effectively differentiate between normal and anomalous log event sequences.

We remark that all supervised, traditional and deep ML techniques show very high and similar detection accuracy on HDFS, Hadoop, BGL and Thunderbird. This is due to the nature of the datasets, where a recent study (Landauer et al. 2024) shows that simple, non-ML detection techniques, like counting sequence lengths, can also effectively detect log anomalies and achieve high accuracy. This is because log anomalies typically manifest themselves through new log event types, variations in log event frequencies and, to a lesser extent, changes in sequence lengths. Overall, the study suggests that a majority of the anomalies are straightforward to identify and the relation between log anomalies and sequential patterns is less pronounced than expected within these commonly used benchmark datasets.

The specificity (Spec) of all supervised traditional and deep ML techniques is high on all log message-based datasets, as all these datasets contain a high number of normal log event sequences. We also observe that NeuralLog1 outperforms NeuralLog2 in terms of F1-score and Spec on all datasets. This is expected given that NeuralLog (Le and Zhang 2021) is designed to detect log anomalies directly from raw logs rather than from log templates extracted by means of a log parsing technique.

Figure 3 shows the impact of different window sizes on the detection accuracy of supervised traditional and deep ML techniques on log message-based datasets.

- Small window sizes $$ \{10, 15, 20\}$$. As depicted in Table 8, supervised ML techniques yielded their highest detection accuracy (in terms of F1-score) on smaller window sizes across the log message-based datasets. For instance, on Hades, RF and LogRobust obtained their highest detection accuracy with $${ws}=10$$. This may be expected given that small window sizes lead to more sequences to train supervised ML models.
- Large window sizes $$\{50, 100, 150, 200, 250, 300\}$$. All the supervised ML techniques showed a decrease in detection accuracy when evaluated on large window sizes across all the log message-based datasets. The overall decrease in detection accuracy is higher on more imbalanced datasets (Hades, BGL) than on less imbalanced datasets (Thunderbird, Spirit). For instance, on Hades, RF yielded an F1-score that decreased from 72.73 with $${ws}=10$$ to 0.0 with $${ws}=300$$; on Thunderbird, RF shows a detection accuracy ranging from 98.24 with $${ws}=10$$ to 95.67 with $${ws}=300$$. This confirms that larger window sizes often lead to lower detection accuracy (especially on highly imbalanced datasets), indicating potential challenges for the supervised ML techniques in capturing log patterns effectively.

Statistical analysis (see § 5.5.4) yields a p-value of 0.88, suggesting the detection accuracy of the different supervised traditional and deep ML techniques is not significantly different. Therefore accuracy is not a distinguishing factor among techniques on these datasets.

**Fig. 4**

Sensitivity of the detection accuracy of supervised traditional and deep ML techniques on session-based datasets

[Project conversion note: media asset not included.]

#### Sensitivity of Detection Accuracy

As depicted in Fig. 4, the overall sensitivity of RF on the three session-based datasets HDFS, Hadoop and F-dataset (plots in Fig. 4a, b and c, respectively) is far lower than that of the remaining traditional (SVM) and deep (LSTM, LogRobust, NeuralLog1 and NeuralLog2) ML techniques. More in detail, RF shows a detection accuracy ranging from i) 99.27 to 99.33 (avg $$\approx 99.29$$, stdDev $$\approx 0.02$$) on HDFS, ii) 89.07 to 89.47 (avg $$\approx 89.28$$, stdDev $$\approx 0.13$$) on Hadoop and iii) 90.44 to 93.18 (avg $$\approx 92.15$$, stdDev $$\approx 0.83$$) on F-dataset.

In contrast, on HDFS, the detection accuracy of LogRobust ranges from 0.00 to 99.34 (avg $$\approx 65.87$$, stdDev $$\approx 46.58$$), while for NeuralLog1, it ranges from 53.17 to 98.92 (avg $$\approx 89.16$$, stdDev $$\approx 12.26$$). On Hadoop, the detection accuracy of LogRobust ranges from 7.77 to 90.50 (avg $$\approx 76.62$$, stdDev $$\approx 24.28$$), and on the F-dataset, the detection accuracy of SVM ranges from 0.00 to 71.43 (avg $$\approx 22.29$$, stdDev $$\approx 29.70$$). These results show high sensitivity in terms of F1-score across the session-based datasets. LSTM is the only ML technique that shows a high sensitivity to hyperparameter tuning across all the session-based datasets. Its detection accuracy ranges from 4.84 to 98.51 (avg $$\approx 80.17$$, stdDev $$\approx 25.40$$) on HDFS, from 38.96 to 90.50 (avg $$\approx 83.45$$, stdDev $$\approx 14.18$$) on Hadoop and from 0.00 to 67.15 (avg $$\approx 21.50$$, stdDev $$\approx 24.36$$) on F-dataset. Although NeuralLog1 and NeuralLog2 show a very small sensitivity to hyperparameter tuning on Hadoop, their detection accuracy on the F-dataset remains consistently 0 across all hyperparameter settings, indicating that the model is not learning. The same observation applies to LogRobust on the same dataset.

Figure 5 shows the sensitivity of the detection accuracy of supervised traditional and deep ML techniques across different window sizes on log message-based datasets.

- Small window sizes $$ \{10, 15, 20\}$$. On small window sizes, the supervised ML techniques (except NeuralLog1 and NeuralLog2 on Hades) showed limited sensitivity in terms of detection accuracy to hyperparameter tuning on most of the log message-based datasets, in particular Thunderbird and Spirit. For instance, on Spirit, with $${ws}=10$$, the detection accuracy of RF is far less sensitive (F1-score avg $$\approx 88.93$$, stdDev $$\approx 0.35$$) than that of all the remaining supervised ML techniques. As for deep ML techniques, the F1-score observed for LSTM ranges from 80.71 to 96.52 (avg $$\approx 93.05$$, stdDev $$\approx 3.51$$); NeuralLog2 is the most sensitive deep ML technique showing an F1-score ranging from 39.96 to 99.97 (avg $$\approx 92.24$$, stdDev $$\approx 14.08$$).
- Large window sizes $$ \{50, 100, 150, 200, 250, 300\}$$. The overall detection accuracy of all supervised ML techniques is more sensitive to hyperparameter tuning across most of the log message-based datasets and large window sizes. For instance, the detection accuracy of LogRobust on Spirit (see Fig. 5d) with $${ws}=100$$ ranges from 0.00 to 97.95 (avg $$\approx 70.93$$, stdDev $$\approx 37.50$$); RF is the least sensitive ML technique to hyperparameter tuning (F1-score avg $$\approx 96.19$$, stdDev $$\approx 0.49$$).

Overall, RF is the least sensitive supervised traditional ML technique to hyperparameter tuning in terms of detection accuracy across datasets. One possible reason of the stability of its detection accuracy across different datasets is its decision tree ensemble, which effectively averages out individual tree errors and mitigates overfitting, allowing it to maintain consistent detection accuracy. Except for Hades (see Fig. 5a), on which SVM is the most sensitive supervised ML technique18 and both NeuralLog1 and NeuralLog2 are not learning on larger window sizes, showing a near 0 F1-score across hyperparameter settings19, supervised deep ML techniques are more sensitive to hyperparameter tuning than supervised traditional ML techniques on the remaining datasets (BGL, Thunderbird, and Spirit) across window sizes. LogRobust is particularly sensitive on BGL, Thunderbird, and Spirit, and NeuralLog1 and NeuralLog2 show increased sensitivity on Thunderbird and Spirit.

Statistical analysis (see § 5.5.4) yields a p-value of 0.052, suggesting the sensitivity of detection accuracy across supervised traditional and deep ML techniques is not a distinguishing factor on the seven datasets.

**Fig. 5**

Sensitivity of the detection accuracy of supervised traditional and deep ML techniques on log message-based datasets

[Project conversion note: media asset not included.]

The answer to RQ1 is that the overall detection accuracy (F1-score) of supervised traditional (RF and SVM) and deep (LSTM, LogRobust, NeuralLog1 and NeuralLog2) ML techniques yields similar results on all the benchmark datasets except F-dataset, on which all deep ML models struggle to learn, resulting in poor predictions of log anomalies, whereas traditional ML techniques continue to perform well. In terms of specificity (Spec), all supervised traditional and deep ML techniques show high and similar values across most of the datasets (except for Hadoop), showing that the corresponding models accurately identify normal log event sequences. The low specificity of all supervised ML techniques on Hadoop is explained by the majority class consisting of anomalous log event sequences, making it difficult for these models to recognize the normal log event sequences.

Further, traditional ML techniques (especially RF) show much less sensitivity, in terms of detection accuracy, to hyperparameter tuning, compared to deep learning techniques on most of the datasets. Specifically, RF is the least sensitive on all datasets, followed by SVM which, in spite of being the most sensitive technique on Hades and F-dataset, is less sensitive than deep ML techniques on the remaining datasets, across window sizes. Overall, deep ML techniques are the most sensitive techniques to hyperparameter tuning, with LSTM (followed by NeuralLog1 and NeuralLog2), showing more outliers across datasets.

All the studied traditional and deep ML techniques show their best detection accuracy (F1-score) on window sizes ranging from 10 to 50, across log message-based datasets (Table 8). As expected, we also observed that data imbalance has a negative impact on the detection accuracy of all supervised ML techniques across log message-based datasets: detection accuracy improves from more imbalanced datasets (Hades and BGL) to less imbalanced ones (Thunderbird and Spirit).

### RQ2 - Time performance of supervised traditional and deep ML techniques

#### Time performance

In Table 10, we report the model re-training time20 and the prediction time (rows Re-train. and Pred., respectively) of the supervised traditional and deep ML techniques on session-based (HDFS, Hadoop, F-dataset) and log message-based (Hades, BGL, Thunderbird and Spirit) datasets. One important result is that the overall model re-training time of traditional ML techniques is about one order of magnitude shorter than that of deep learning techniques on all session-based datasets (HDFS, Hadoop and F-dataset).

**Table 10**

Time performance (in seconds) of supervised traditional and deep ML techniques on all datasets

| Dataset [colspan=2] | Metric | Technique [colspan=6] |  |  |  |  |  |  |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
|  |  |  | SVM | RF | LSTM | LogRobust | NeuralLog1 | NeuralLog2 |
| Session | HDFS | Re-train. | 397.64 | 96.01 | 2222.09 | 1135.53 | 57497.17 | 13718.53 |
|  |  | Pred. | 23.88 | 0.89 | 3.01 | 3.53 | 70.10 | 180.64 |
|  | Hadoop | Re-train. | 0.04 | 0.16 | 2.62 | 2.26 | 15.95 | 53.96 |
|  |  | Pred. | 0.01 | 0.01 | 0.33 | 0.01 | 0.62 | 1.54 |
|  | F-dataset | Re-train. | 0.07 | 2.11 | 29.49 | 2.12 | 13.87 | 13.87 |
|  |  | Pred. | 0.03 | 0.01 | 0.49 | 0.01 | 0.48 | 0.48 |
| Log message | Hades | Re-train. | 4.45 | 66.14 | 178.03 | 327.60 | 2479.34 | 1974.00 |
|  |  | Pred. | 0.65 | 0.28 | 0.61 | 0.69 | 13.37 | 12.22 |
|  | BGL | Re-train. | 246.29 | 101.38 | 60.57 | 813.34 | 6377.34 | 8387.62 |
|  |  | Pred. | 14.55 | 0.72 | 1.96 | 2.89 | 95.29 | 87.42 |
|  | Thunderbird | Re-train. | 475.41 | 847.18 | 16135.18 | 856.60 | 25067.90 | 3329.26 |
|  |  | Pred. | 32.60 | 3.61 | 11.71 | 3.38 | 127.37 | 42.21 |
|  | Spirit | Re-train. | 2317.00 | 407.28 | 1416.07 | 1184.84 | 18582.84 | 2138.44 |
|  |  | Pred. | 45.74 | 1.12 | 1.61 | 3.05 | 190.62 | 14.99 |

We further study the impact of different window sizes on the time performance of supervised traditional and deep ML techniques across log message-based datasets.

- Small window sizes $$ \{10, 15, 20\}$$. Supervised traditional ML techniques are faster (in terms of model re-training time) than deep ML techniques on Hades and Thunderbird datasets across small window sizes (see Table 8 for the window sizes associated with the highest detection accuracy and Table 10 for the model re-training time of the six supervised ML techniques considered in this study). For instance, on Hades, with $${ws}=10$$, RF takes $${66.14\,\mathrm{\text {s}}}$$, whereas NeuralLog1 shows the highest model re-training time ($${2479.34\,\mathrm{\text {s}}}$$) among all the supervised ML techniques on the same dataset and window size. On Thunderbird, with $${ws}=10$$, RF takes $${847.18\,\mathrm{\text {s}}}$$ ($$\approx {14\,\mathrm{\text {min}}}$$), whereas LSTM shows a much higher model re-training time of $${16135.18\,\mathrm{\text {s}}}$$ ($$\approx {269\,\mathrm{\text {min}}}$$). On the other hand, although LSTM shows the lowest model re-training time on BGL with $${ws}=15$$ ($${60.57\,\mathrm{\text {s}}}$$), the time taken by RF to re-train the model is relatively close ($${101.38\,\mathrm{\text {s}}}$$). On Spirit, the model re-training time taken by RF ($${407.28\,\mathrm{\text {s}}}$$) is by far lower than the time taken by all the remaining supervised techniques to re-train the corresponding models. Recall that small window sizes lead to more sequences to train the supervised ML models (see Section 6.1.1). This explains the longer model re-training time taken by all the supervised deep ML techniques, when trained on small window sizes.
- Large window sizes $$ \{50, 100, 150, 200, 250, 300\}$$. All the supervised ML techniques show a short model re-training time across the log message-based datasets on large window sizes. For instance, on Thunderbird, with $${ws}=50$$, SVM takes $${475.41\,\mathrm{\text {s}}}$$, whereas re-training the same model takes longer ($${4928.68\,\mathrm{\text {s}}}$$) with $${ws}=10$$. This shows that larger window sizes with fewer log event sequences fed into the ML models lead to shorter re-training time.

The prediction time computed for most of the supervised traditional and deep learning techniques (except for NeuralLog1 on Thunderbird and Spirit, and both NeuralLog1 and NeuralLog2 on HDFS and BGL) is similar on Hadoop, F-dataset and Hades, with no practically significant differences. More in detail, the prediction time is less than one minute for all the supervised techniques, ranging from $${0.01\,\mathrm{\text {s}}}$$ for SVM, RF and LogRobust on Hadoop dataset to $${45.74\,\mathrm{\text {s}}}$$ for SVM on Spirit dataset. However, the prediction time of NeuralLog2 on HDFS takes $${180.64\,\mathrm{\text {s}}}$$ and that of NeuralLog1 on Spirit takes $${190.62\,\mathrm{\text {s}}}$$. Therefore, prediction time is generally not a distinguishing factor among most of the techniques, except for the transformer-based models (NeuralLog1 and NeuralLog2), which tend to have significantly longer prediction times due to their complex architecture. Indeed, the number of transformer layers ffnS and the number of attention heads attH control the learning ability of the transformer-based model to capture complex patterns and dependencies in log messages (see Section 2).

Statistical analysis (see § 5.5.4) indicate that the time performance of the supervised traditional and deep ML techniques, in terms of model re-training time is not significantly different, showing a p-value of 0.0826. While the prediction time of all the supervised ML techniques is significantly different ($$p-value = 0.047$$), no significant pairwise difference using the post-hoc statistical Dunn’s test is observed (no pair of ML techniques shows a p-value smaller than 0.05).

**Fig. 6**

Sensitivity of the time performance (in seconds) of supervised traditional and deep ML techniques on session-based datasets (The difference in the y-axis scale of the three plots is due to the difference in the training size of the datasets)

[Project conversion note: media asset not included.]

#### Sensitivity of Training Time

As depicted in Fig. 6, the overall model training time of traditional ML techniques (RF and SVM) is much less sensitive to hyperparameter tuning than that of deep ML techniques on the three session-based datasets. For instance, RF takes from $${13.24\,\mathrm{\text {s}}}$$ to $${130.64\,\mathrm{\text {s}}}$$ to train the model (avg $$\approx {71.98\,\mathrm{\text {s}}}$$, stdDev $$\approx {37.43\,\mathrm{\text {s}}}$$) on HDFS (box plot in Fig. 6a) and SVM takes from $${0.029\,\mathrm{\text {s}}}$$ to $${0.092\,\mathrm{\text {s}}}$$ to train the model (avg $$\approx {0.042\,\mathrm{\text {s}}}$$, stdDev $$\approx {0.019\,\mathrm{\text {s}}}$$) on Hadoop (box plot in Fig. 6b).

Regarding deep ML techniques, the model training time of LogRobust is less sensitive to hyperparameter tuning than that of the remaining techniques on all the session-based datasets. For instance, on HDFS, LogRobust takes from $${632.88\,\mathrm{\text {s}}}$$ to $${2334.76\,\mathrm{\text {s}}}$$ (avg $$\approx {1285.13\,\mathrm{\text {s}}}$$, stdDev $$\approx {490.36\,\mathrm{\text {s}}}$$), whereas the model training time of NeuralLog2 ranges from $${7090.97\,\mathrm{\text {s}}}$$ to $${138370.41\,\mathrm{\text {s}}}$$ (avg $$\approx {29868.56\,\mathrm{\text {s}}}$$, stdDev $$\approx {38664.96\,\mathrm{\text {s}}}$$) to train the corresponding models. This is expected, given the complex architecture of transformer-based models.

**Fig. 7**

Sensitivity of the time performance (in seconds) of supervised traditional and deep ML techniques on four log message-based datasets

[Project conversion note: media asset not included.]

Figure 7 shows the sensitivity of training time of supervised traditional and deep ML techniques across different window sizes on log message-based datasets.

- Small window sizes $$ \{10, 15, 20\}$$. The overall model training of RF is less sensitive to hyperparameter tuning (with no outliers) than that of the remaining supervised deep ML techniques across most of the datasets and window sizes. The only exception we observe is on window sizes ranging from 10 to 50 on Hades, in which RF is slightly more sensitive to hyperparameter tuning than SVM. Nevertheless, the difference in model training between RF and SVM on these window sizes is negligible. For instance, on Hades, with $${ws}=10$$, RF takes from $${6.43\,\mathrm{\text {s}}}$$ to $${65.45\,\mathrm{\text {s}}}$$ (avg $$\approx {36.41\,\mathrm{\text {s}}}$$, stdDev $$\approx {19.03\,\mathrm{\text {s}}}$$), whereas SVM takes from $${4.71\,\mathrm{\text {s}}}$$ to $${12.31\,\mathrm{\text {s}}}$$ (avg $$\approx {7.33\,\mathrm{\text {s}}}$$, stdDev $$\approx {2.90\,\mathrm{\text {s}}}$$) to train the corresponding model. The two versions of NeuralLog (NeuralLog1 and NeuralLog2) show the highest sensitivity to hyperparameter tuning on small window sizes on all log message-based datasets with many outliers. For instance, on Hades, with $${ws}=10$$, NeuralLog1 takes from $${516.72\,\mathrm{\text {s}}}$$ to $${2247.86\,\mathrm{\text {s}}}$$ (avg $$\approx {1127.87\,\mathrm{\text {s}}}$$, stdDev $$\approx {516.89\,\mathrm{\text {s}}}$$) to train the corresponding model. On Spirit, on the same window size, the model training time of the latter technique takes from $${2430.81\,\mathrm{\text {s}}}$$ to $${89768.24\,\mathrm{\text {s}}}$$ (avg $$\approx {18852.15\,\mathrm{\text {s}}}$$, stdDev $$\approx {25835.39\,\mathrm{\text {s}}}$$)
- Large window sizes $$ \{50, 100, 150, 200, 250, 300\}$$. Overall, the model training time of all supervised ML techniques is much less sensitive to hyperparameter tuning across large window sizes than that observed on small window sizes. For instance, on BGL, SVM takes from $${7.04\,\mathrm{\text {s}}}$$ to $${38.01\,\mathrm{\text {s}}}$$ (avg $$\approx {14.18\,\mathrm{\text {s}}}$$, stdDev $$\approx {7.02\,\mathrm{\text {s}}}$$) with $${ws}=100$$. This implies that larger window sizes, with fewer log event sequences fed to the ML models, result in a lower sensitivity to hyperparameter tuning of the model training time for all the supervised ML techniques.

Statistical analysis (see § 5.5.4) indicates that the sensitivity of the training time of the different supervised traditional and deep ML techniques across hyperparameter settings is not significantly different (p-value=0.11).

The answer to RQ2 is that, except for the transformer-based ML techniques NeuralLog1 and NeuralLog2, the remaining supervised traditional (RF and SVM) and deep (LSTM and LogRobust) ML techniques show similar model prediction time with no practically significant differences across the different session-based (HDFS , Hadoop and F-dataset) and log message-based (Hades, BGL, Thunderbird and Spirit) datasets.

The model re-training time taken by traditional ML techniques (especially RF) is, however, significantly lower than the time taken by deep ML techniques on most of the datasets, notably HDFS, Hades and Thunderbird.

**Table 11**

Comparison of the detection accuracy of semi-supervised traditional and deep ML techniques on all datasets

| Dataset [colspan=2] | Metric | Technique [colspan=3] |  |  |  |
| --- | --- | --- | --- | --- | --- |
|  |  |  | OC-SVM | DeepLog | Logs2Graphs |
| Session | HDFS | Prec | 46.32 | 93.86 | 95.27 |
|  |  | Rec | 67.94 | 72.19 | 44.88 |
|  |  | F1 | 55.09 | 81.16 | 61.02 |
|  |  | Spec | 89.31 | 96.82 | 99.70 |
|  | Hadoop | Prec | 50.36 | 51.01 | 50.68 |
|  |  | Rec | 86.50 | 90.80 | 92.02 |
|  |  | F1 | 63.66 | 64.54 | 65.36 |
|  |  | Spec | 7.95 | 9.17 | 3.31 |
|  | F-dataset | Prec | 63.04 | 61.90 | 0.00 |
|  |  | Rec | 100.00 | 95.37 | 0.00 |
|  |  | F1 | 77.33 | 75.06 | 0.00 |
|  |  | Spec | 0.00 | 0.00 | 100.00 |
| Log message | Hades | Prec | 89.19 | 66.92 | 99.02 |
|  |  | Rec | 64.71 | 48.85 | 80.16 |
|  |  | F1 | 75.00 | 56.46 | 80.60 |
|  |  | Spec | 99.42 | 99.38 | 100.0 |
|  | BGL | Prec | 43.65 | 70.86 | 96.86 |
|  |  | Rec | 96.80 | 64.70 | 84.35 |
|  |  | F1 | 60.16 | 67.61 | 90.17 |
|  |  | Spec | 42.06 | 90.48 | 92.86 |
|  | Thunderbird | Prec | 74.09 | 76.73 | 87.44 |
|  |  | Rec | 81.95 | 63.11 | 17.22 |
|  |  | F1 | 77.82 | 67.98 | 90.55 |
|  |  | Spec | 13.33 | 42.11 | 96.82 |
|  | Spirit | Prec | 74.15 | 90.89 | 99.87 |
|  |  | Rec | 86.65 | 77.87 | 91.18 |
|  |  | F1 | 79.91 | 83.87 | 95.33 |
|  |  | Spec | 43.73 | 78.57 | 99.71 |

Overall, supervised traditional and deep ML techniques generally i) take less time for model training and ii) are less sensitive to hyperparameter tuning when using large window sizes compared to small ones. This trend holds across both more imbalanced datasets like Hades and BGL and less imbalanced ones such as Thunderbird and Spirit. Notably, the model training time of RF shows less sensitivity to hyperparameter tuning on all session-based and log message-based datasets compared to deep ML techniques across window sizes.

### RQ3 - Detection Accuracy of Semi-supervised Traditional and Deep ML Techniques

#### Detection Accuracy

As shown in Table 11, DeepLog far outperforms OC-SVM and Logs2Graphs on HDFS in terms of detection accuracy with a notable difference of 26.07 pp and 20.14 pp (pp = percentage points), respectively. A recent study in log-based datasets (Landauer et al. 2024) shows a high redundancy in log event sequences within HDFS (a total of 575061 sequences can be reduced to 26814 sequences only). So many nearly identical event sequences make the index-based encoding technique DeepLog more effective than semantics-based encoding techniques (OC-SVM and Logs2Graphs) on that dataset. More in detail, index-based encoding preserves the order of log event occurrences within sequences and handles the high redundancy of the dataset, whereas semantics-based encoding struggles to capture the differences in order, leading to reduced detection accuracy.

However, the detection accuracy of the semi-supervised ML techniques is very similar on Hadoop and F-dataset (with a difference in detection accuracy of only 0.88 pp and 2.27 pp, respectively), with the exception of Logs2Graphs on the latter dataset (F1-score=0.00), suggesting that the corresponding ML model is not able to detect anomalous log event sequences on that dataset. In terms of specificity, all the semi-supervised ML techniques show a high value on HDFS, indicating their ability to detect normal log event sequences. They, however, do not perform well on Hadoop and F-dataset. The only exception on F-dataset is for Logs2Graphs (Spec=100.00), which perfectly detects normal log event sequences. According to a recent study (Landauer et al. 2024), there is a high overlap in the Hadoop dataset, in the sense that 83.2% of normal log event sequences contain at least one log event sequence that also appears in anomalous log event sequences. Additionally, 75.5 % of anomalous log event sequences are identical to normal ones. Therefore, this overlap makes it difficult for the semi-supervised ML models to effectively distinguish between normal and anomalous log event sequences, resulting in poor detection accuracy (the F1-score ranges from 63.66 for OC-SVM to 65.36 for Logs2Graphs) and very low specificity values, ranging from 3.31 for Logs2Graphs to 9.17 for DeepLog.

Logs2Graphs far outperforms OC-SVM and DeepLog in terms of F1-score and Spec on all log message-based datasets. This suggests that the GNN-based semi-supervised approach is more effective at detecting log anomalies compared to the traditional OC-SVM and the RNN-based DeepLog, demonstrating a superior ability to differentiate between normal and anomalous log event sequences. For instance, on Thunderbird, Logs2Graphs achieves an F-score of 90.55 and a Spec of 96.82, by far outperforming DeepLog with an F-score of 67.98 and a Spec of 42.11, and OC-SVM with an F-score of 77.82 and a Spec of 13.33. We also observe that the specificity of Logs2Graphs is not impacted by the imbalance ratio (IR, see Table 5). For instance, the highest specificity (Spec=$$100.00\%$$) of the latter is recorded on Hades, with an IR of 0.13% at $$ws=10$$, while its lowest specificity (Spec=$$92.86\%$$) is recorded on BGL, with an IR of 11.38% at $$ws=200$$. Although DeepLog outperforms OC-SVM on the two log message-based datasets BGL and Spirit, the difference in detection accuracy (F1-score) is relatively small when compared to the one observed on HDFS: the difference in F1-score value is 7.45 pp and 3.96 pp on BGL and Spirit respectively. OC-SVM, however, outperforms DeepLog on the remaining two log message-based datasets (Hades and Thunderbird).

Specificity, however, is a distinguishing factor for OC-SVM and DeepLog on log message-based datasets, except for Hades. For instance, the difference in specificity is 28.78 pp on Thunderbird and 48.42 pp on BGL.

Overall, both OC-SVM and DeepLog show a decreasing specificity from more imbalanced (Hades and BGL) to less imbalanced (Thunderbird and Spirit) datasets, given that the imbalance ratio (IR) on the former datasets is much less than that on the latter datasets (see Table 5).

For instance, DeepLog achieves its highest specificity (Spec=$$99.38\%$$) on Hades (the most imbalanced dataset), with an IR of 0.13% at $$ws=10$$, while its lowest specificity (Spec=$$42.11\%$$) is recorded on Thunderbird on $$ws=200$$, with an IR=$$39.81\%$$. Similarly, the highest specificity of OC-SVM is recorded on Hades, with an IR of 1.6% at $$ws=300$$, while its lowest specificity is recorded on Thunderbird, with an IR of 40.19% at $$ws=250$$. This trend in terms of specificity reflects the ability of all traditional (OC-SVM) and deep (DeepLog and Logs2Graphs) semi-supervised ML techniques to better distinguish normal from anomalous log event sequences in datasets with lower IR (Hades and BGL), reflecting that the identification of normal log event sequences decreases with the increase of the imbalance ratio.

**Fig. 8**

Impact of window size on the detection accuracy of semi-supervised traditional and deep ML techniques on log message-based datasets

[Project conversion note: media asset not included.]

The difference in detection accuracy (F1-score) between OC-SVM and DeepLog is higher on the Hades and Thunderbird datasets than on the BGL and Spirit ones, showing a higher ability of DeepLog at detecting anomalous log event sequences on these datasets. More in detail, the difference between the detection accuracy of both semi-supervised ML techniques on Hades is 18.54 pp, whereas it is 9.84 pp on Thunderbird. In terms of specificity, DeepLog shows a better ability at avoiding false positives than OC-SVM on BGL, Thunderbird and Spirit, with a difference in specificity values of 48.42 pp, 28.78 pp and 34.84 pp, respectively.

Figure 8 shows the impact of different window sizes on the detection accuracy of semi-supervised traditional and deep ML techniques on log message-based datasets.

- Small window sizes $$ \{10, 15, 20\}$$. As depicted in Table 8, both deep ML techniques achieve their highest detection accuracy with smaller window sizes on three out of four datasets, with DeepLog showing its highest detection accuracy in terms of F1-score on Hades, BGL and Spirit, and Logs2Graphs on Hades, Thunderbird and Spirit.
- Large window sizes $$\{50, 100, 150, 200, 250, 300\}$$. As shown in Table 8, OC-SVM yields its highest detection accuracy on larger window sizes on three (Hades, BGL and Thunderbird) out of the four log message-based datasets. Overall, large window sizes are deemed more suitable for OC-SVM in detecting execution path log anomalies on log message-based datasets.

To conclude, the detection accuracy of semi-supervised traditional (OC-SVM) and deep ML (DeepLog and Logs2Graphs) techniques varies across different window sizes. Our findings related to DeepLog are consistent with a recent empirical study (Le and Zhang 2022), which also reported similar variations in detection accuracy across different window sizes for semi-supervised deep ML techniques, including DeepLog.

Statistical analysis (see § 5.5.4) yields a p-value of 0.56, suggesting the detection accuracy of semi-supervised traditional and deep ML techniques is not significantly different.

#### Sensitivity of Detection Accuracy

As depicted in Fig. 9, the detection accuracy of Logs2Graphs is more sensitive to hyperparameter tuning than the remaining semi-supervised ML techniques across all the session-based datasets. For instance, on HDFS (Fig. 9a), the detection accuracy of Logs2Graphs ranges from 0.00 to 72.61 (avg $$\approx 11.43$$, stdDev $$\approx 18.21$$), whereas that of DeepLog ranges from 55.38 to 81.12 (avg $$\approx 68.46$$, stdDev $$\approx 6.65$$) and that of OC-SVM ranges from 5.67 to 31.64 (avg $$\approx 11.92$$, stdDev $$\approx 5.66$$). Although the difference in sensitivity between OC-SVM and DeepLog on HDFS is small (with outliers recorded for OC-SVM), OC-SVM is generally much more sensitive to hyperparameter tuning than DeepLog on both Hadoop and F-dataset. For instance, on Hadoop, the detection accuracy of DeepLog ranges from 36.78 to 79.47 (avg $$\approx 43.86$$, stdDev $$\approx 8.84$$), whereas the detection accuracy computed for OC-SVM ranges from 13.64 to 88.89 (avg $$\approx 66.88$$, stdDev $$\approx 21.15$$).

Figure 10 shows the sensitivity of the detection accuracy of semi-supervised traditional and deep ML techniques across different window sizes on log message-based datasets.

- Small window sizes $$ \{10, 15, 20\}$$. On small window sizes, the detection accuracy of semi-supervised deep ML techniques (notably Logs2Graphs) is more sensitive to hyperparameter tuning on more imbalanced datasets (Hades and BGL) than the less imbalanced ones (Thunderbird and Spirit). For instance, the detection accuracy (in terms of F1-score) of Logs2Graphs on Hades (the most imbalanced dataset) ranges from 0.00 to 96.00 (avg $$\approx 27.72$$, stdDev $$\approx 35.13$$), whereas the detection accuracy of the latter technique ranges from 32.74 to 95.12 (avg $$\approx 87.58$$, stdDev $$\approx 12.13$$) on Spirit (the least imbalanced dataset). In contrast, OC-SVM is less sensitive to hyperparameter tuning on more imbalanced datasets than the less imbalanced ones. For instance, on Hades, the detection accuracy of OC-SVM ranges from 0.27 to 6.50 (avg $$\approx 1.23$$, stdDev $$\approx 1.53$$) with $${ws}=10$$, whereas the detection accuracy of DeepLog ranges from 18.05 to 46.94 (avg $$\approx 34.21$$, stdDev $$\approx 7.29$$) on the same window size. Overall, the results show that data imbalance has an impact on sensitivity in terms of detection accuracy of semi-supervised, traditional and deep ML techniques.
- Large window sizes $$\{50, 100, 150, 200, 250, 300\}$$. The overall detection accuracy of OC-SVM (in terms of F1-score) is more sensitive to hyperparameter tuning than that of the remaining semi-supervised deep ML techniques on large window sizes on Spirit and Hades datasets. For instance, on Spirit, with $${ws}=300$$, the detection accuracy of OC-SVM ranges from 0.00 to 93.76 (avg $$\approx 61.39$$, stdDev $$\approx 32.31$$), whereas the detection accuracy of Logs2Graphs ranges from 0.23 to 68.13 (avg $$\approx 22.69$$, stdDev $$\approx 25.10$$). However, on BGL and Thunderbird, Logs2Graphs shows more sensitivity of detection accuracy to hyperparameter tuning than the remaining semi-supervised techniques. For instance, on BGL, with $${ws}=300$$, the detection accuracy of Logs2Graphs ranges from 0.00 to 85.95 (avg $$\approx 53.83$$, stdDev $$\approx 26.34$$) whereas that of the OC-SVM ranges from 0.00 to 19.84 (avg $$\approx 8.01$$, stdDev $$\approx 5.19$$) and that of DeepLog ranges from 40.18 to 47.94 (avg $$\approx 43.75$$, stdDev $$\approx 2.14$$), indicating that the latter technique is the most suitable semi-supervised ML technique to detect log anomalies on log message-based datasets on larger contexts.

**Fig. 9**

Sensitivity of the detection accuracy of semi-supervised traditional and deep ML techniques on session-based datasets

[Project conversion note: media asset not included.]

**Fig. 10**

Sensitivity of the detection accuracy of semi-supervised traditional and deep ML techniques on log message-based datasets

[Project conversion note: media asset not included.]

The statistical test (see § 5.5.4) indicates that the sensitivity of the detection accuracy of the different semi-supervised ML techniques across hyperparameter settings is significantly different, showing a p-value of 0.006. The results of the post-hoc analysis based on Dunn’s test are shown in Table 12, which includes the pairs of ML techniques (Columns ML.1 and ML.2) that show statistically significant differences in terms of the sensitivity of their detection accuracy to hyperparameter tuning.

**Table 12**

Pairs of ML techniques with significant differences in the sensitivity of the F1-score to hyperparameter tuning

| ML.1 | ML.2 | p-value |
| --- | --- | --- |
| DeepLog | Logs2Graphs | 0.0077 |
| DeepLog | OC-SVM | 0.0476 |

The answer to RQ3 is that all semi-supervised traditional (OC-SVM) and deep (DeepLog and Logs2Graphs) ML techniques do not fare well in terms of detection accuracy. Moreover, the overall detection accuracy of semi-supervised ML techniques and their sensitivity to hyperparameter tuning vary greatly across datasets. We also observe that the detection accuracy of the semi-supervised techniques varies across log message-based datasets with different window sizes: OC-SVM performs better than DeepLog on small window sizes, when evaluated on Thunderbird. Its detection accuracy, however, reaches its maximum on large window sizes on the remaining log message-based datasets. Further, Logs2Graphs outperforms OC-SVM and DeepLog on large window sizes, when evaluated on BGL. Its detection accuracy, however, reaches its maximum on smaller window size on the remaining datasets.

### RQ4 - Time Performance of Semi-supervised Traditional and Deep ML Techniques

#### Time Performance

Table 13 shows that DeepLog performs much better, in terms of model re-training time and prediction time, than OC-SVM and Logs2Graphs on HDFS: it takes $$\approx {40\,\mathrm{\text {min}}}$$ to re-train the corresponding model and 100.23 s to detect log anomalies, whereas OC-SVM and Logs2Graphs take 53896.93 s ($$\approx {15\,\mathrm{\text {h}}}$$) and 65495.75 s ($$\approx {18\,\mathrm{\text {h}}}$$) for the model re-training, and $$\approx {1.7\,\mathrm{\text {h}}}$$ and $$\approx {2\,\mathrm{\text {min}}}$$ for log anomaly prediction, respectively. The faster model re-training time of DeepLog is due to its index-based embedding of log event sequences, in contrast to the 300-dimensional vectors fed to other semi-supervised techniques (see Section 4), resulting in lower-dimensional input. However, DeepLog takes much longer than OC-SVM and Logs2Graphs in terms of model re-training time on Hadoop and F-dataset, respectively. The significantly higher model re-training time observed for DeepLog compared to OC-SVM and Logs2Graphs can be explained by the difference in the number of log event sequences processed during their respective model re-training processes: DeepLog is trained with 130172 and 704474 log event sequences21, whereas OC-SVM and Logs2Graphs are trained with 648 and 951 log event sequences only representing $$80\%$$ of the majority class (see Table 3) on Hadoop and F-dataset, respectively. However, the prediction time of all semi-supervised techniques on Hadoop and F-dataset is very close ($$< {0.01\,\mathrm{\text {s}}}$$ for OC-SVM, 0.24 s for DeepLog and 0.74 s for Logs2Graphs on Hadoop, whereas $$< {0.08\,\mathrm{\text {s}}}$$ for OC-SVM, 13.13 s for DeepLog and 0.21 s for Logs2Graphs on F-dataset).

**Table 13**

Time performance (in seconds) of semi-supervised traditional and deep ML techniques on all datasets

| Dataset [colspan=2] | Metric | Technique [colspan=3] |  |  |  |
| --- | --- | --- | --- | --- | --- |
|  |  |  | OC-SVM | DeepLog | Logs2Graphs |
| Session | HDFS | Re-train. | 53896.93 | 2398.04 | 65495.75 |
|  |  | Pred. | 6180.44 | 100.23 | 122.19 |
|  | Hadoop | Re-train. | 0.01 | 944.49 | 132.99 |
|  |  | Pred. | 0.00 | 0.24 | 0.74 |
|  | F-dataset | Re-train. | 0.05 | 5110.91 | 90.03 |
|  |  | Pred. | 0.07 | 13.13 | 0.21 |
| Log message | Hades | Re-train. | 0.17 | 229.15 | 1170.75 |
|  |  | Pred. | 0.04 | 1.85 | 4.66 |
|  | BGL | Re-train. | 295.87 | 1014.52 | 54.91 |
|  |  | Pred. | 45.20 | 4.56 | 1.05 |
|  | Thunderbird | Re-train. | 100.25 | 742.90 | 1310.45 |
|  |  | Pred. | 108.81 | 60.43 | 65.37 |
|  | Spirit | Re-train. | 24110.32 | 866.07 | 12326.49 |
|  |  | Pred. | 11060.41 | 51.38 | 39.07 |

Recall that small window sizes lead to more sequences to train the supervised ML models (see Section 6.1.1). We observe that, on the Hades, BGL and Thunderbird datasets, OC-SVM takes less model re-training time than DeepLog and Logs2Graphs due to the fewer sequences it uses for training, as compared to DeepLog and Logs2Graphs. More in detail, the highest detection accuracy of OC-SVM on Hades, BGL and Thunderbird is associated with larger window sizes (300, 50 and 250, respectively) than DeepLog (10, 10 and 200, respectively) and Logs2Graphs (10, 200 and 15, respectively), leading to fewer sequences fed to OC-SVM than those fed to the remaining semi-supervised ML techniques (see Table 5). Logs2Graphs, however, takes less model re-training time than OC-SVM on BGL due to the fewer sequences used for training with $$ws=200$$.

We further study the impact of different window sizes on the time performance of semi-supervised traditional and deep ML techniques across log message-based datasets.

- Small window sizes $$\{10, 15, 20\}$$. As shown in Table 13, DeepLog and Logs2Graphs show a much higher model re-training time than OC-SVM on Hades. For instance, on Hades, the model re-training time of DeepLog and Logs2Graphs is 229.15 s and 1170.75 s with $${ws}=10$$, whereas OC-SVM takes only 0.17 s with $${ws}=300$$. The longer model re-training time of both semi-supervised deep ML techniques is expected as they achieve their highest detection accuracy with smaller window sizes, resulting in more log event sequences fed to the corresponding ML models (see Table 8 for the window sizes associated with the highest detection accuracy and Table 5 for the number of log event sequences generated across different window sizes). More in detail, on Hades, DeepLog and Logs2Graphs take 83774 sequences in input, generated with $${ws}=10$$, whereas OC-SVM is fed with only 2751 sequences generated with $${ws}=300$$ However, on Spirit, DeepLog outperforms both OC-SVM and Logs2Graphs in terms of model re-training time, since it is fed with much fewer log event sequences (184060, generated with $${ws}=15$$) than OC-SVM and Logs2Graphs, which are fed with 282913 log event sequences, generated with $${ws}=10$$. In terms of prediction time, Logs2Graphs outperforms both OC-SVM and DeepLog on Spirit. For instance, Logs2Graphs takes only 39.07 s with $${ws}=10$$, whereas OC-SVM takes 11060.41 s ($$\approx {3\,\mathrm{\text {h}}}$$) with the same window size and DeepLog takes 51.38 s with $${ws}=15$$. Further, although OC-SVM is quicker (for prediction) than DeepLog and Logs2Graphs on Hades, the difference in prediction time is not significant. This suggests that deep ML techniques (notably Logs2Graphs) are more suitable at predicting log anomalies, especially for small window sizes.
- Large window sizes $$\{50, 100, 150, 200, 250, 300\}$$. On large window sizes, Logs2Graphs is much slower than OC-SVM and DeepLog on Thunderbird. More in detail, Logs2Graphs takes 1310.45 s with $${ws}=15$$, whereas OC-SVM and DeepLog take 742.9 s with $${ws}=200$$ and 100.25 s with $${ws}=250$$, respectively. The shorter model re-training time of OC-SVM and DeepLog is due to the fewer log event sequences fed to the corresponding models on large window sizes.

**Fig. 11**

Sensitivity of the time performance (in seconds) of semi-supervised traditional and deep ML techniques on session-based datasets (The y-scale of the three plots is different due to the different training size of the three datasets)

[Project conversion note: media asset not included.]

Statistical analysis (see § 5.5.4) indicates that the time performance of both semi-supervised traditional and deep ML techniques in terms of model re-training and prediction time is not significantly different, showing a p-value of 0.4437 and 0.9744, respectively.

#### Sensitivity of Training Time

As depicted in Fig. 11a, DeepLog is less sensitive to hyperparameter tuning (with outliers) than OC-SVM and Logs2Graphs on HDFS: its model training time ranges from $${1183.43\,\mathrm{\text {s}}}$$ to $${73879.67\,\mathrm{\text {s}}}$$ (avg $$\approx {20133.51\,\mathrm{\text {s}}}$$, stdDev $$\approx {18286.96\,\mathrm{\text {s}}}$$), whereas OC-SVM takes from $${13157.73\,\mathrm{\text {s}}}$$ to $${113438.99\,\mathrm{\text {s}}}$$ (avg $$\approx {60369.42\,\mathrm{\text {s}}}$$, stdDev $$\approx {25798.33\,\mathrm{\text {s}}}$$) and Logs2Graphs takes from $${1346.73\,\mathrm{\text {s}}}$$ to $${89010.09\,\mathrm{\text {s}}}$$ (avg $$\approx {30675.87\,\mathrm{\text {s}}}$$, stdDev $$\approx {25202.10\,\mathrm{\text {s}}}$$) on the same dataset. However, on Hadoop and F-dataset (Fig. 11b and c, respectively), the time performance of OC-SVM is far less sensitive to hyperparameter tuning than Deeplog and Logs2Graphs, with outliers of the latter techniques on both datasets. For instance, on F-dataset, the model training of OC-SVM ranges from $${0.02\,\mathrm{\text {s}}}$$ to $${0.16\,\mathrm{\text {s}}}$$ (avg $$\approx {0.10\,\mathrm{\text {s}}}$$, stdDev $$\approx {0.04\,\mathrm{\text {s}}}$$), whereas DeepLog takes from $${139.69\,\mathrm{\text {s}}}$$ to $${6050.34\,\mathrm{\text {s}}}$$ (avg $$\approx {1972.07\,\mathrm{\text {s}}}$$, stdDev $$\approx {1665.83\,\mathrm{\text {s}}}$$) and Logs2Graphs takes from $${4.06\,\mathrm{\text {s}}}$$ to $${353.71\,\mathrm{\text {s}}}$$ (avg $$\approx {65.05\,\mathrm{\text {s}}}$$, stdDev $$\approx {74.23\,\mathrm{\text {s}}}$$) for its model training.

Figure 12 shows the sensitivity of training time of semi-supervised traditional and deep ML techniques across different window sizes on log message-based datasets.

- Small window sizes $$ \{10, 15, 20\}$$. Overall, DeepLog shows much less sensitivity in terms of model training time to hyperparameter tuning than OC-SVM and Logs2Graphs, on small window sizes across all the log message-based datasets. For instance, on Hades (see Fig. 12a) with $${ws}=10$$, DeepLog takes from $${12.18\,\mathrm{\text {s}}}$$ to $${618.90\,\mathrm{\text {s}}}$$ (avg $$\approx {184.27\,\mathrm{\text {s}}}$$, stdDev $$\approx {162.77\,\mathrm{\text {s}}}$$) for its model training whereas OC-SVM takes from $${460.82\,\mathrm{\text {s}}}$$ to $${2054.20\,\mathrm{\text {s}}}$$ (avg $$\approx {1498.93\,\mathrm{\text {s}}}$$, stdDev $$\approx {511.85\,\mathrm{\text {s}}}$$), while Logs2Graphs takes from $${193.34\,\mathrm{\text {s}}}$$ to $${10034.02\,\mathrm{\text {s}}}$$ (avg $$\approx {2520.01\,\mathrm{\text {s}}}$$, stdDev $$\approx {2194.36\,\mathrm{\text {s}}}$$) on the same dataset and window size. This indicates that training size has more impact on the sensitivity of OC-SVM and Logs2Graphs to hyperparameter tuning than that of DeepLog in terms of model training time.
- Large window sizes $$\{50, 100, 150, 200, 250, 300\}$$. Overall, all the semi-supervised ML techniques show less sensitive model training time to hyperparameter tuning on large window sizes, ranging from $${ws}=50$$ to $${ws}=300$$ across all log message-based datasets. The model training time of OC-SVM, however, is less sensitive to hyperparameter tuning than that of the remaining semi-supervised techniques. For instance, on Spirit, with $${ws}=150$$, OC-SVM takes from $${10.44\,\mathrm{\text {s}}}$$ to $${61.20\,\mathrm{\text {s}}}$$ (avg $$\approx {38.83\,\mathrm{\text {s}}}$$, stdDev $$\approx {15.07\,\mathrm{\text {s}}}$$), whereas the training time of DeepLog ranges from $${13.52\,\mathrm{\text {s}}}$$ to $${847.51\,\mathrm{\text {s}}}$$ (avg $$\approx {154.71\,\mathrm{\text {s}}}$$, stdDev $$\approx {166.61\,\mathrm{\text {s}}}$$) and Logs2Graphs ranges from $${83.91\,\mathrm{\text {s}}}$$ to $${4523.87\,\mathrm{\text {s}}}$$ (avg $$\approx {1381.98\,\mathrm{\text {s}}}$$, stdDev $$\approx {1281.64\,\mathrm{\text {s}}}$$). Thus, training size affects more significantly the sensitivity of the model training time of DeepLog and Logs2Graphs than OC-SVM.

Statistical analysis (see § 5.5.4) shows that sensitivity of the training time of the semi-supervised traditional and deep ML techniques across hyperparameter settings is not significantly different, with a p-value of 0.2.

The answer to RQ4 is that the time performance of semi-supervised traditional and deep ML techniques and the sensitivity of their model training time to hyperparameter tuning greatly vary across datasets. We therefore cannot draw general conclusions with that respect.

More in detail, OC-SVM shows a better performance in terms of i) model re-training time than DeepLog on Hadoop, F-dataset, Hades, BGL and Thunderbird and Logs2Graphs on HDFS, Hadoop, F-dataset, Hades and Thunderbird and ii) prediction time than DeepLog and Logs2Graphs on Hadoop, F-dataset, and Hades. DeepLog, however, is faster than OC-SVM and Logs2Graphs in terms of i) model re-training on HDFS and Spirit and ii) prediction time on HDFS and Thunderbird.

Further, the time performance of OC-SVM is less sensitive to hyperparameter tuning than that of DeepLog and Logs2Graphs on the session-based datasets (Hadoop and F-dataset) and all log message-based datasets (Hades, BGL, Thunderbird and Spirit) with large window sizes, ranging from 50 to 300. In contrast, the model training time of DeepLog is less sensitive to hyperparameter tuning than that of OC-SVM and Logs2Graphs on HDFS and all log message-based datasets on small window sizes, ranging from 10 to 20. Besides, OC-SVM is faster in terms of model re-training than DeepLog and Logs2Graphs on large window sizes, as the former technique is fed with fewer log event sequences. Logs2Graphs, however, is faster at predicting log anomalies than OC-SVM and DeepLog on small window sizes.

**Fig. 12**

Sensitivity of the time performance (in seconds) of semi-supervised traditional and deep ML techniques on log message-based datasets

[Project conversion note: media asset not included.]

### Discussion

#### Findings and Implications

In this empirical study, we have systematically evaluated and compared nine supervised and semi-supervised, traditional and deep ML techniques in terms of detection accuracy, time performance, and sensitivity of their i) detection accuracy and ii) time performance to hyperparameter tuning on seven benchmark datasets. Overall, the answer to the four research questions addressed in this study suggests that more attention should be given to traditional supervised ML techniques when it comes to the detection of execution path log anomalies before considering more complex, deep ML techniques.

Our findings indicate that supervised traditional and deep ML techniques i) perform very closely in terms of detection accuracy and prediction time on most of the benchmark datasets and ii) far outperform semi-supervised ML techniques. Further, supervised traditional ML techniques show less sensitivity to hyperparameter tuning compared to deep ML techniques. Despite the considerable emphasis, across the scientific literature, on deep learning-based ML techniques for addressing the LAD problem, our study shows that traditional ML techniques (notably RF) are competitive with deep learning ones on seven benchmark datasets w.r.t. four evaluation criteria that are relevant in practice. RF is therefore our recommendation to detect execution path log anomalies from a practical standpoint.

Moreover, our findings show that most of the supervised ML techniques yield their highest detection accuracy on small window sizes (10, 15 and 20). This is a rather useful insight as small window sizes enable the earlier detection of anomalies in practice. We also remark that deep semi-supervised ML techniques perform better on small window sizes across most of the log message-based datasets. However, this trend is not applicable to the traditional semi-supervised OC-SVM, which tends to perform better on larger window sizes (from 50 to 300) across most of the datasets. Overall, our findings suggest that for supervised ML techniques, smaller window sizes are recommended as they generate more training sequences, leading to higher detection accuracy due to the data-hungry nature of these models. For semi-supervised techniques, practitioners should adjust the window size based on the model: smaller window sizes work better for deep semi-supervised models, while larger window sizes are more effective for traditional methods like OC-SVM to achieve high detection accuracy.

Further, in terms of the best hyperparameter settings observed for the different ML techniques in our experiments, RF tends to achieve its highest detection accuracy with higher numbers of decision trees ($${dTr} \ge 50$$) across all datasets, indicating that a large number of decision trees is generally required to guarantee a high detection accuracy. For SVM, the best value of hyperparameter C was 1000 across most of the datasets, indicating that a strong regularization parameter is often required to handle the complexity of decision boundaries in log-based anomaly detection datasets. Further, the highest detection accuracy of LSTM is observed on the adam optimizer on six out of the seven datasets, except for BGL, on which the best optimizer was rmsprop. LogRobust showed its highest detection accuracy with the rmsprop optimizer across most datasets, except for BGL and Spirit, where adam was preferred, indicating that the choice of optimizer is dataset-dependent. For the number of epochs (epN), the optimal values ranged from 10 to 150, with most datasets requiring higher values ($${epN}\ge 100$$), suggesting that a sufficient number of epochs is necessary for LogRobust to achieve an optimal detection accuracy across datasets. Similarly, the two versions of NeuralLog (NeuralLog1 and NeuralLog2) showed their highest detection accuracy with higher number of epochs (epN) within the range 100, 150 across most of the datasets, indicating that transformer-based techniques require a large number of epochs to effectively capture the intricate log patterns in log-based data to detect log anomalies. For semi-supervised ML techniques (OC-SVM, DeepLog, and Logs2Graphs), no consistent trends in best hyperparameter settings were observed across datasets. For instance, in OC-SVM, the hyperparameter $$\nu $$ varied greatly across datasets, with values such as 0.2, 0.1, and 0.9, reflecting a wide range of optimal regularization values depending on the dataset.

These findings may guide AIOps engineers in selecting the right ML technique, to find a trade-off between detection accuracy and time performance when addressing the LAD problem. The hyperparameter tuning conducted in this study allows AIOps engineers to assess the suitability of a specific ML technique to detect log anomalies for a specific context and dataset w.r.t. their overall detection accuracy, their time performance (model training time and prediction time) and their sensitivity to hyperparameter tuning. Moreover, AIOps engineers can prioritize the tuning of hyperparameters that have the most significant impact on the detection accuracy and time performance of the model of their choice, thus reducing the required time and computational resources.

#### Threats to Validity

Two types of threats to validity can affect the findings of our study.

Internal threats. We relied on publicly available implementations of DeepLog (wuyifan18 2020), LogRobust (Le and Zhang 2022), NeuralLog (LogIntelligence 2021) and Logs2Graphs (ZhongLIFR 2024). These third-party implementations might be faulty and could introduce bias in the results. To mitigate this, we carefully performed code reviews and used the replication package of the existing empirical study (Le and Zhang 2022). We remark that most of the results reported in LAD studies (Le and Zhang 2022; Liu et al. 2021; Qi et al. 2022; Du et al. 2021; Xie et al. 2022), for most of the ML techniques we used in our work (e.g., DeepLog, LogRobust, SVM, RF), are not reproducible, mostly because hyperparameter settings are not fully shared by these studies. We also note that most of the LAD studies do not share their code, making it more difficult for us to reproduce the same results. This has been also confirmed by Landauer et al. (2024), who studied the characteristics of common benchmark datasets and their impact on the effectiveness of existing ML techniques at detecting execution path log anomalies. The internal validity of our empirical study could also be threatened by the choice of specific window sizes; other window size values could lead to different results in terms of detection accuracy and time performance. To mitigate this, we considered various fixed window sizes, including the ones that have been adopted in existing studies (see Table 2).

Another threat is the choice of different hyperparameter settings for each ML technique, which we had to limit due to the high computational cost (notably the model training time) of our experiments. To mitigate this, we motivated the choice of different hyperparameter settings for each ML technique based on the literature (§ 5.4.1). Different results in terms of detection accuracy and time performance could be obtained with different hyperparameter settings.

Further, in this paper, we have not considered ways to enhance the detection accuracy, such as improving data preprocessing. This omission could also impact the detection accuracy and generalizability of the results. While we acknowledge the impact of data preprocessing on the detection accuracy of ML techniques, recent empirical studies (Khan et al. 2024; Wu et al. 2023) suggest that certain preprocessing improvements, such as refining log parsing and log representation techniques, may not significantly enhance the detection accuracy for log-based anomaly detection techniques. For instance, Khan et al. (2024) found no strong correlation between log parsing accuracy and the anomaly detection accuracy, and Wu et al. (2023) showed that semantic-based log representations yielded similar detection accuracy across different techniques.

External threats. The selection of only three semi-supervised and five supervised traditional and deep ML techniques may limit the generalization of our findings. To mitigate this threat, we relied on commonly adopted and diverse supervised and semi-supervised, traditional (§ 2.3) and deep (§ 2.4) ML techniques, including RNN, Transformers and GNN-based learning models from recent studies.

## Conclusion and Future Work

In this large empirical study, we assessed the anomaly detection accuracy and the time performance, in terms of model training and log anomaly prediction, of different semi-supervised and supervised, traditional and deep ML techniques. We further studied the sensitivity of detection accuracy and model training time, for each of these techniques, to hyperparameter tuning across datasets. This is of significant importance for practitioners as using techniques that are less sensitive reduces the effort entailed by applying them.

Our study shows that supervised traditional and deep ML techniques fare similarly in terms of detection accuracy and prediction time on most of the benchmark datasets. Further, as expected, supervised traditional ML techniques far outperform supervised deep learning ones in terms of re-training time. Among the former, Random Forest shows the least sensitivity to hyperparameter tuning regarding its detection accuracy and time performance.

Though they offer advantages when dealing with datasets containing few anomalies, semi-supervised techniques yield significantly worse detection accuracy than supervised ML techniques. The time performance and sensitivity to hyperparameter tuning of semi-supervised traditional and deep ML techniques widely vary across datasets.

The results of this study enable system and AIOps engineers to select the most accurate ML technique for detecting log anomalies, taking into account time performance which has significant practical implications. Though they need to be confirmed with further studies, our results are of practical importance because they suggest—when accounting for accuracy, training and prediction time, and sensitivity to hyperparameter tuning—that supervised, traditional techniques are a better option for log anomaly detection, with a preference for Random Forest. Given the emphasis on the use of deep learning in the research literature, this may come as a surprise.

As part of future directions, we plan to study the impact of different data distributions and model complexity on the detection accuracy and time performance of the different LAD techniques. Further, detecting log anomalies is not sufficient for system engineers as it does not provide them with enough details about the cause(s) of anomalies. This warrants the design of solutions to facilitate the diagnosis of anomalies, which we will address as part of future work.

## Footnotes

1Windows delimited by log messages, where the time elapsed between the timestamp of the first and the last log messages within the window is equal to the window size.

2Fixed window sizes are windows that are determined by a specific number of log messages on a dataset.

3LayerLog (Zhang et al. 2023) adopts two log anomaly detection models, supervised and semi-supervised.

4The choice of $$d=300$$ dimensions to encode word vectors is motivated by a few LAD techniques (LogRobust Zhang et al. 2019, PleLog Yang et al. 2021, and LightLog Wang et al. 2022) which use the same value for d when evaluated on HDFS (one of the datasets considered in our study). For consistency, we adopted the same dimensionality.

5We adopted the regular expressions from Logpai (LOGPAI n.d.) for HDFS and Hadoop datasets. The regular expressions used for the BGL and Thunderbird datasets do not cover as many cases as the ones used in LogBert (Guo et al. 2021) (e.g., IP address, hexadecimals, and warnings). We therefore adopted the regular expressions shared by the latter. As the regular expressions for the Spirit dataset are not shared, we adopted the ones used for Thunderbird as both datasets share the same data structure.

6Anomalous log event sequences represent the minority class across log message-based datasets on all window sizes, except for Spirit on window size 300 and session-based datasets except Hadoop.

7Most of the studies in the literature (Le and Zhang 2022, 2021; Almodovar et al. 2023; Xie et al. 2022; Yu et al. 2024) used the same subset of Thunderbird for their experiments.

8For computation time purpose, we used the same subset from the first version of the Spirit dataset used in the experiments of a recent empirical study (Le and Zhang 2022).

9Note that the positive class in our experiments is always associated with the anomalous log event sequences in every dataset, even when this class is not the minority class in a dataset.

10 NeuralLog was intentionally designed without incorporating any template extraction technique (see Section 2.4). We therefore consider two versions of this ML technique in our experiments: one version (called “NeuralLog1”) that we trained using raw log messages from all the seven datasets (see Section 5.2) and another version (called “NeuralLog2”), where the ML model is fed with the templates extracted by means of Drain; such templates are also fed to the remaining ML techniques for consistency (see Section 5.5).

11The square root of the total number of features is a common practice when applying RF (Bernard et al. 2009; Genuer et al. 2008).

12For DeepLog, we set the top log event candidates, i.e., log events that are likely to occur given a history of previously seen log events, to 9.

13Due to the high computational cost of the experiments conducted in the paper, we set the maximum number of epochs for all the deep learning techniques to 150.

14Recall that the majority class is “normal” for all the datasets, except Spirit on the largest window size ($${ws}=300$$) and Hadoop.

15The validation set is used to determine the hyperparameter settings that lead to the highest detection accuracy for semi-supervised and supervised ML techniques by testing the model on unseen data.

16All the experiments were conducted on cloud computing platforms provided by the Digital Research Alliance of Canada (DRAC n.d.): a) the Narval cluster with a total of 636 NVIDIA A100 GPUs with 8 to 40 GB of memory, b) the Cedar cluster with a total of 1352 NVIDIA P100 Pascal GPUs with 8 to 64 GB of memory, c) the Beluga cluster with a total of 688 NVIDIA NVidia V100SXM2 GPUs with 4 to 16 GB of memory, and d) the Graham cluster with a total of 520 NVIDIA (P100 Pascal, V100 Volta and T4 Turing) GPUs with 8 to 32 GB of memory.

17We computed the time performance metrics (model training, re-training and prediction time) by means of Python time function (Python Software Foundation n.d.).

18The choice of hyperparameter C highly impacts the detection accuracy of SVM, especially when evaluated on a highly imbalanced dataset like Hades: the larger the hyperparameter value, the bigger the misclassification penalty, leading to reduced bias towards the majority class in SVM.

19NeuralLog1 and NeuralLog2 rely on the transformer architecture, which requires large amounts of data. They therefore struggle when the training data is limited, and class imbalance further hinders their ability to differentiate between normal and anomalous log event sequences.

20Re-training refers to training the model again using the best hyperparameter settings. The data used to re-train the model consists of both the training set and the validation set from the training phase.

21The values 130172 and 704474 correspond to the number of sequences obtained by applying a sliding window of size 10 with a step size of 1 on Hadoop and F-dataset, respectively in DeepLog’s implementation (wuyifan18 2020).

Publisher's NoteSpringer Nature remains neutral with regard to jurisdictional claims in published maps and institutional affiliations.

## Acknowledgements

The experiments conducted in this work were enabled by support provided by the Digital Research Alliance of Canada. We thank Nathan Aschbacher for his feedback on earlier drafts of this article.

## Author Contributions

Shan Ali: Conceptualization, Investigation, Data Curation, Formal analysis, Software, Writing - original draft. Chaima Boufaied: Conceptualization, Investigation, Data Curation, Formal analysis, Writing - original draft. Domenico Bianculli: Conceptualization, Supervision, Writing - review & editing. Paula Branco: Conceptualization, Supervision, Writing - review & editing. Lionel Briand: Supervision, Writing - review & editing, Funding acquisition.

## Funding

This work was supported by the Natural Sciences and Research Council of Canada (NSERC) Discovery Grant program, the Canada Research Chairs (CRC) program, the Mitacs Accelerate program, the Ontario Graduate Scholarship (OGS) program, and the Luxembourg National Research Fund (FNR), grant reference C22/IS/17373407/LOGODOR; Lionel Briand was partly funded by the Research Ireland grant 13/RC/2094-2.

For the purpose of open access, and in fulfillment of the obligations arising from the grant agreement, the authors have applied a Creative Commons Attribution 4.0 International (CC BY 4.0) license to any Author Accepted Manuscript version arising from this submission.

## Data Availability

The replication package accompanying this work is available at https://figshare.com/articles/software/LADEmpStudy/22756871?file=50577753. We make available i) the pre-processed datasets, as well as the corresponding pre-processing scripts; ii) the implementations of the different alternative traditional and deep ML techniques considered in this study; and iii) the detailed results.

## Declarations

### Conflicts of Interest

The authors declare that they have no known competing financial interests or personal relationships that could have appeared to influence the work reported in this paper.
