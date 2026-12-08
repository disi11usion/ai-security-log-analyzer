# Impact of log parsing on deep learning-based anomaly detection

> Project provenance — PAPER-005. Authors: Zanis Ali Khan; Donghwan Shin; Domenico Bianculli; Lionel C. Briand. Empirical Software Engineering, 2024. DOI: https://doi.org/10.1007/s10664-024-10533-w. © The Author(s) 2024 License: [CC-BY-4.0](https://creativecommons.org/licenses/by/4.0/). Converted from the PMC deposited journal JATS. Original article wording is retained; formatting is adapted, and unavailable or excluded assets are marked. Source: https://pmc.ncbi.nlm.nih.gov/articles/PMC11330418/.

> Part 2 of 2. Section range: Related Work · Conclusion and Future Work · Back matter · Funding · Data Availability · Declarations · References.

## Related Work

Although individual techniques for log parsing and anomaly detection have been studied for a long time, systematic studies covering several techniques have only recently begun to emerge. For example, the most comprehensive evaluation studies on many log parsing techniques (Zhu et al. 2019; Dai et al. 2020; Khan et al. 2022) were conducted over the last four years. Similarly, the relationship between log parsing and anomaly detection has received little attention until very recently. Below, we summarize the recent studies related to this topic.

Shin et al. (2021) presented the first theoretical study considering the relationship between log parsing and anomaly detection. As described in Section 2.4, they established the concept of ideal log parsing results for anomaly detection. We adopted their theoretical foundation, especially the notion of distinguishability in log parsing results, and empirically showed that distinguishability is indeed essential for anomaly detection. To the best of our knowledge, our work is the first empirical study showing the importance of log parsing distinguishability for anomaly detection.

As explained in Section 3, Le and Zhang (2022) presented an empirical study on factors that could affect anomaly detection accuracy. Although a part of their study investigated the impact of log parsing on anomaly detection accuracy, they investigated four log parsing techniques but did not assess the impact of log parsing accuracy. As a result, they only showed that using different log parsing techniques leads to different anomaly detection accuracy scores. In our study, on the other hand, we explicitly measured log parsing accuracy, collected 160 pairs of log parsing accuracy and anomaly detection accuracy values using different combinations of log parsing and anomaly detection techniques, and showed that there is no strong correlation between log parsing accuracy and anomaly detection accuracy.

During the writing of this paper, Fu et al. (2023) also presented an empirical study on the impact of log parsing on anomaly detection performance. Although their motivation and research questions are close to ours, there are several key differences. First, for measuring log parsing accuracy, they used the manually generated, error-prone oracle templates (Khan et al. 2022) provided with the 2K log messages randomly sampled by Zhu et al. (2019). In other words, only a very small fraction of the logs used for anomaly detection was used to measure log parsing accuracy in their study. In our study, however, the same logs used for anomaly detection are used to measure log parsing accuracy, and the oracle templates are directly extracted from the corresponding source code. Second, they considered only one log parsing accuracy metric (GA), whereas we considered all three log parsing metrics (GA, PA, and TA) since different metrics assess complementary aspects of log parsing (Khan et al. 2022). Third, log parsing distinguishability, which is an essential factor that substantially affects anomaly detection accuracy (as shown in our RQ2), is only considered in our study. Finally, they only considered two deep learning-based anomaly detection techniques (DeepLog and LogRobust), and focused also on more traditional machine learning approaches (such as Principal Component Analysis, clustering, logistic regression, and decision trees). Such differences allow us to report new findings and provide concrete recommendations, as summarized in Section 6.

Wu et al. (2023) recently presented an empirical study on the effectiveness of log representation for machine learning-based anomaly detection. They considered different log representation techniques, such as FastText (Joulin et al. 2016), Word2Vec (Mikolov et al. 2013), TF-IDF (Salton and Buckley 1988) and BERT (Devlin et al. 2018), used to convert textual log data into numerical feature vectors for machine learning algorithms, such as Support Vector Machine, Logistic Regression, Random Forest, CNN, and LSTM. As a part of their study, they investigated the impact of log parsing on anomaly detection when used with different log representation techniques (in particular, FastText and Word2Vec). The empirical results showed that, in general, using log parsing (i.e., Drain (He et al. 2017)) improves the quality of log representations (over raw, unparsed data) and thereby the performance of anomaly detection; they also reported that some models (e.g., CNN and LSTM) are less sensitive to whether the log data is parsed or not, possibly due to the strong feature extraction and representation ability, and can offset the impact of noise generated by log parsing. In addition to these results, they also investigated the impact of additionally refining log parsing results using regular expressions and the impact of using different log parsing techniques. The results showed that refining log parsing results do not significantly increase anomaly detection performance but using different log parsing techniques yields slight variations in anomaly detection performance. However, for these additional investigations, they used only one anomaly detection technique (i.e., Logistic Regression) and two log parsing techniques (i.e., Drain (He et al. 2017) and LogPPT (Le and Zhang 2023)). Furthermore, they did not study the relationship between log parsing accuracy and anomaly detection accuracy. On the contrary, we use 13 log parsing techniques and 5 DL-based anomaly detection techniques to comprehensively investigate the relationship between log parsing accuracy and anomaly detection accuracy.

Table 8 summarizes the key differences between the closely-related previous empirical studies (i.e., Le and Zhang (2022); Fu et al. (2023)) and our work.

## Conclusion and Future Work

In this paper, we reported on a comprehensive empirical study investigating the impact of log parsing on anomaly detection accuracy, using 13 log parsing techniques, five DL-based and two ML-based anomaly detection techniques on three publicly available log datasets. When analyzing log parsing results for anomaly detection, we were surprised not to find any significant relationship between log parsing accuracy and anomaly detection accuracy, regardless of metric used for the former (including GA, PA, and FTA). This implies that, as opposed to common research practice to date, we can no longer select a log parsing technique purely based on its accuracy when used for anomaly detection. Instead, we experimentally confirmed existing theoretical results showing that the distinguishability of log parsing results plays an essential role in achieving accurate anomaly detection. It is therefore highly recommended to consider distinguishability when utilizing log parsing results as input for anomaly detection.

As part of future work, we plan to extend our study with more publicly available datasets and log parsing techniques (Le and Zhang 2023; Tao et al. 2023), which were published during the writing of this paper, to increase the generalizability of our results. We also aim to include state-of-the-art few-shot anomaly detection techniques (Huang et al. 2022; Pang et al. 2021), which require only a limited amount of training data and could be more effective in practice. We also plan to provide a more granular analysis of distinguishability for log parsing results by defining a new metric that assesses the degree of distinguishability. Finally, we plan to assess the performance of anomaly detection techniques that do not require log parsing (Le and Zhang 2021; Mvula et al. 2023; Nedelkoski et al. 2020).

## Footnotes

1Note that a log is different from a log file. In practice, one log file may contain many logs representing the execution flows of different components/sessions. For example, an HDFS (Hadoop Distributed File System) log file contains many logs, distinguished by file block IDs, each representing an independent execution for a specific block.

2We used the implementations from the scikit-learn library Pedregosa et al. (2011).

Part of this work was done while Lionel C. Briand was with the University of Luxembourg

Publisher's NoteSpringer Nature remains neutral with regard to jurisdictional claims in published maps and institutional affiliations.

## Funding

This research was funded in whole, or in part, by the Luxembourg National Research Fund (FNR), grant reference C22/IS/17373407/LOGODOR. Lionel Briand was in part supported by the Canada Research Chair and Discovery Grant programs of the Natural Sciences and Engineering Research Council of Canada (NSERC), and the Science Foundation Ireland grant 13/RC/2094-2. For the purpose of open access, and in fulfillment of the obligations arising from the grant agreement, the authors have applied a Creative Commons Attribution 4.0 International (CC BY 4.0) license to any Author Accepted Manuscript version arising from this submission.

## Data Availability

The replication package of our empirical evaluation (including the Python implementations for log parsing techniques, anomaly detection techniques, helper scripts, and datasets) is available on Figshare Khan et al. (2024).

## Declarations

### Conflict of interest

The authors declare that they have no Conflict of interest.

## References

[1] Ali Abd Al-Hameed, KSpearman’s correlation coefficient in statistical analysisInt J Nonlinear Anal Appl202213132493255Ali Abd Al-Hameed K (2022) Spearman’s correlation coefficient in statistical analysis. Int J Nonlinear Anal Appl 13(1):3249–3255

[2] Backlund H, Hedblom A, Neijman N (2011) A density-based spatial clustering of application with noise. Data Mining TNM033 pp 11–30

[3] Breiman, LRandom forestsMach Learn20014553210.1023/A:1010933404324Breiman L (2001) Random forests. Mach Learn 45:5–32

[4] Chen Z, Liu J, Gu W, Su Y, Lyu MR (2021) Experience report: deep learning-based system log analysis for anomaly detection. arXiv:2107.05908 (http://arxiv.org/abs/2107.05908)

[5] Cho K, van Merriënboer B, Bahdanau D, Bengio Y (2014) On the properties of neural machine translation: Encoder–decoder approaches. In: Proceedings of SSST-8, Eighth Workshop on Syntax, semantics and structure in statistical translation, association for computational linguistics, Doha, Qatar, pp 103–111, 10.3115/v1/W14-4012, https://aclanthology.org/W14-4012

[6] Dai, H; Li, H; Chen, CS; Shang, W; Chen, TLogram: Efficient log parsing using n-gram dictionariesIEEE Trans Softw Eng (TSE)20204887989210.1109/TSE.2020.3007554Dai H, Li H, Chen CS, Shang W, Chen T (2020) Logram: Efficient log parsing using n-gram dictionaries. IEEE Trans Softw Eng (TSE) 48:879–892. 10.1109/TSE.2020.3007554

[7] Devlin J, Chang MW, Lee K, Toutanova K (2018) Bert: Pre-training of deep bidirectional transformers for language understanding. arXiv:1810.04805 (http://arxiv.org/abs/1810.04805)

[8] Du M, Li F (2016) Spell: Streaming parsing of system event logs. In: 2016 IEEE 16th International conference on data mining (ICDM), IEEE, IEEE, Los Alamitos, CA, USA, pp 859–864. 10.1109/CNSM.2015.7367331

[9] Du M, Li F, Zheng G, Srikumar V (2017) Deeplog: Anomaly detection and diagnosis from system logs through deep learning. In: 2017 ACM Conference on computer and communications security (SIGSAC), Association for Computing Machinery, New York, NY, USA, CCS ’17, p 1285–1298. 10.1145/3133956.3134015

[10] Elyasov, ALog-based testing2012 34th International conference on software engineering (ICSE)2012IEEE, Los Alamitos, CA, USAIEEE15911594Elyasov A (2012) Log-based testing. 2012 34th International conference on software engineering (ICSE). IEEE, IEEE, Los Alamitos, CA, USA, pp 1591–1594

[11] Fu Q, Lou JG, Wang Y, Li J (2009) Execution anomaly detection in distributed systems through unstructured log analysis. In: 2009 IEEE international conference on data mining (ICDM), IEEE, IEEE, Los Alamitos, CA, USA, pp 149–158. 10.1109/ICDM.2009.60

[12] Fu, Y; Yan, M; Xu, Z; Xia, X; Zhang, X; Yang, DAn empirical study of the impact of log parsers on the performance of log-based anomaly detectionEmpirical Softw Eng202328113910.1007/s10664-022-10214-6Fu Y, Yan M, Xu Z, Xia X, Zhang X, Yang D (2023) An empirical study of the impact of log parsers on the performance of log-based anomaly detection. Empirical Softw Eng 28(1):1–39

[13] Hamooni H, Debnath B, Xu J, Zhang H, Jiang G, Mueen A (2016) Logmine: Fast pattern recognition for log analytics. In: 25th ACM International on conference on information and knowledge management (CIKM), Association for Computing Machinery, New York, NY, USA, pp 1573–1582. 10.1145/2983323.2983358

[14] He P, Zhu J, Zheng Z, Lyu MR (2017) Drain: An online log parsing approach with fixed depth tree. In: 2017 IEEE International conference on web services (ICWS), IEEE, IEEE, Los Alamitos, CA, USA, pp 33–40. 10.1109/ICWS.2017.13

[15] He S, Zhu J, He P, Lyu MR (2020) Loghub: A large collection of system log datasets towards automated log analytics. arXiv:2008.06448 (http://arxiv.org/abs/2008.06448)https://arxiv.org/pdf/2008.06448.pdf

[16] He S, He P, Chen Z, Yang T, Su Y, Lyu MR (2021) A survey on automated log analysis for reliability engineering. ACM Comput Surv 54(6). 10.1145/3460345

[17] Hearst, MA; Dumais, ST; Osuna, E; Platt, J; Scholkopf, BSupport vector machinesIEEE Intell Syst Appl1998134182810.1109/5254.708428Hearst MA, Dumais ST, Osuna E, Platt J, Scholkopf B (1998) Support vector machines. IEEE Intell Syst Appl 13(4):18–28

[18] Huang, C; Guan, H; Jiang, A; Zhang, Y; Spratling, M; Wang, YFRegistration based few-shot anomaly detectionEuropean conference on computer vision2022Springer, New York, NY, USASpringer303319Huang C, Guan H, Jiang A, Zhang Y, Spratling M, Wang YF (2022) Registration based few-shot anomaly detection. European conference on computer vision. Springer, Springer, New York, NY, USA, pp 303–319

[19] Jeong, S; Jha, AK; Shin, Y; Lee, WJA log-based testing approach for detecting faults caused by incorrect assumptions about the environmentIEICE Trans Inf Syst2020103117017310.1587/transinf.2019EDL8149Jeong S, Jha AK, Shin Y, Lee WJ (2020) A log-based testing approach for detecting faults caused by incorrect assumptions about the environment. IEICE Trans Inf Syst 103(1):170–173

[20] Jia, P; Cai, S; Ooi, BC; Wang, P; Xiong, YRobust and transferable log-based anomaly detectionProceed ACM on Manag Data20231112610.1145/3588918Jia P, Cai S, Ooi BC, Wang P, Xiong Y (2023) Robust and transferable log-based anomaly detection. Proceed ACM on Manag Data 1(1):1–26

[21] Jiang ZM, Hassan AE, Flora P, Hamann G (2008) Abstracting execution logs to execution events for enterprise applications. In: 2008 The Eighth international conference on quality software (QSIC), IEEE, IEEE, Los Alamitos, CA, USA, pp 181–186. 10.1109/QSIC.2008.50

[22] Joulin A, Grave E, Bojanowski P, Douze M, Jégou H, Mikolov T (2016) Fasttext. zip: Compressing text classification models. arXiv:1612.03651 (http://arxiv.org/abs/1612.03651)

[23] Jurafsky D, Martin JH (2019) Vector semantics and embeddings. Speech and language processing pp 1–31

[24] Khan ZA, Shin D, Bianculli D, Briand L (2022) Guidelines for assessing the accuracy of log message template identification techniques. In: Proceedings of the 44th International conference on software engineering (ICSE’22), ACM, ACM, New York, NY, United States, p 1095–1106

[25] Khan ZA, Shin D, Bianculli D, Briand L (2024) Replication package for “impact of log parsing on deep learning-based anomaly detection”. 10.6084/m9.figshare.21995183, https://figshare.com/articles/software/2199518310.1007/s10664-024-10533-wPMC1133041839161930

[26] Le VH, Zhang H (2021) Log-based anomaly detection without log parsing. In: 2021 36th IEEE/ACM International conference on automated software engineering (ASE), IEEE, pp 492–504

[27] Le, VH; Zhang, HLog-based anomaly detection with deep learning: how far are we?2022 IEEE/ACM 44th International conference on software engineering (ICSE)2022ACM, New York, NY, USAIEEE13561367Le VH, Zhang H (2022) Log-based anomaly detection with deep learning: how far are we? 2022 IEEE/ACM 44th International conference on software engineering (ICSE). IEEE, ACM, New York, NY, USA, pp 1356–1367

[28] Le VH, Zhang H (2023) Log parsing with prompt-based few-shot learning. In: International conference on software engineering (ICSE)

[29] Lu, S; Wei, X; Li, Y; Wang, LDetecting anomaly in big data system logs using convolutional neural network2018 IEEE 16th Intl Conf on dependable, autonomic and secure computing, 16th Intl Conf on Pervasive Intelligence and Computing, 4th Intl Conf on Big Data Intelligence and Computing and Cyber Science and Technology Congress (DASC/PiCom/DataCom/CyberSciTech)2018IEEE, Los Alamitos, CA, USAIEEE151158Lu S, Wei X, Li Y, Wang L (2018) Detecting anomaly in big data system logs using convolutional neural network. 2018 IEEE 16th Intl Conf on dependable, autonomic and secure computing, 16th Intl Conf on Pervasive Intelligence and Computing, 4th Intl Conf on Big Data Intelligence and Computing and Cyber Science and Technology Congress (DASC/PiCom/DataCom/CyberSciTech). IEEE, IEEE, Los Alamitos, CA, USA, pp 151–158

[30] Makanju AA, Zincir-Heywood AN, Milios EE (2009) Clustering event logs using iterative partitioning. In: 15th ACM SIGKDD international conference on Knowledge discovery and data mining (SIGKDD), Association for Computing Machinery, New York, NY, USA, pp 1255–1264. 10.1145/1557019.1557154

[31] Meng, W; Liu, Y; Zhu, Y; Zhang, S; Pei, D; Liu, Y; Chen, Y; Zhang, R; Tao, S; Sun, P; Loganomaly: Unsupervised detection of sequential and quantitative anomalies in unstructured logsIJCAI, ACM, New York, NY, USA20191947394745Meng W, Liu Y, Zhu Y, Zhang S, Pei D, Liu Y, Chen Y, Zhang R, Tao S, Sun P et al (2019) Loganomaly: Unsupervised detection of sequential and quantitative anomalies in unstructured logs. IJCAI, ACM, New York, NY, USA 19:4739–4745

[32] Messaoudi S, Panichella A, Bianculli D, Briand L, Sasnauskas R (2018) A search-based approach for accurate identification of log message formats. In: 2018 IEEE/ACM 26th International conference on program comprehension (ICPC), ACM, Association for Computing Machinery, New York, NY, USA, pp 167–16710. 10.1145/3196321.3196340

[33] Mikolov T, Chen K, Corrado G, Dean J (2013) Efficient estimation of word representations in vector space. arXiv:1301.3781 (http://arxiv.org/abs/1301.3781)

[34] Mizutani M (2013) Incremental mining of system log format. In: 2013 IEEE International conference on services computing (SCC), IEEE, IEEE, Los Alamitos, CA, USA, pp 595–602. 10.1109/SCC.2013.73

[35] Mvula PK, Branco P, Jourdan GV, Viktor HL (2023) Heart: Heterogeneous log anomaly detection using robust transformers. In: International Conference on discovery science, Springer, Springer, New York, NY, USA, pp 673–687. 10.1007/978-3-031-45275-8_45

[36] Nagappan M, Vouk MA (2010) Abstracting log lines to log event types for mining software system logs. In: 2010 7th IEEE Working conference on mining software repositories (MSR), IEEE, IEEE, Los Alamitos, CA, USA, pp 114–117.10.1109/MSR.2010.5463281

[37] Nedelkoski S, Bogatinovski J, Acker A, Cardoso J, Kao O (2020) Self-attentive classification-based anomaly detection in unstructured logs. In: 2020 IEEE International conference on data mining (ICDM), IEEE, IEEE, New York, NY, USA, pp 1196–1201. 10.1109/ICDM50108.2020.00148

[38] Oliner, A; Stearley, JWhat supercomputers say: A study of five system logs37th annual IEEE/IFIP international conference on dependable systems and networks (DSN’07), IEEE, IEEE/IFIP International Conference on Dependable Systems and Networks (DSN’07)2007UKEdinburgh575584Oliner A, Stearley J (2007) What supercomputers say: A study of five system logs. 37th annual IEEE/IFIP international conference on dependable systems and networks (DSN’07), IEEE, IEEE/IFIP International Conference on Dependable Systems and Networks (DSN’07). Edinburgh, UK, pp 575–584

[39] Pang G, Ding C, Shen C, Hengel Avd (2021) Explainable deep few-shot anomaly detection with deviation networks. arXiv:2108.00462 (http://arxiv.org/abs/2108.00462)

[40] Pedregosa, F; Varoquaux, G; Gramfort, A; Michel, V; Thirion, B; Grisel, O; Blondel, M; Prettenhofer, P; Weiss, R; Dubourg, V; Scikit-learn: Machine learning in pythonJ Mach Learn Res20111228252830Pedregosa F, Varoquaux G, Gramfort A, Michel V, Thirion B, Grisel O, Blondel M, Prettenhofer P, Weiss R, Dubourg V et al (2011) Scikit-learn: Machine learning in python. J Mach Learn Res 12:2825–2830

[41] Rong G, Xu Y, Gu S, Zhang H, Shao D (2020) Can you capture information as you intend to? a case study on logging practice in industry. In: 2020 IEEE International conference on software maintenance and evolution (ICSME), pp 12–22. 10.1109/ICSME46990.2020.00012

[42] Salton, G; Buckley, CTerm-weighting approaches in automatic text retrievalInf Process & Manag198824551352310.1016/0306-4573(88)90021-0Salton G, Buckley C (1988) Term-weighting approaches in automatic text retrieval. Inf Process & Manag 24(5):513–523

[43] Shima K (2016) Length matters: Clustering system log messages using length of words. arXiv:1611.03213 (http://arxiv.org/abs/1611.03213)

[44] Shin, D; Khan, ZA; Bianculli, D; Briand, LA theoretical framework for understanding the relationship between log parsing and anomaly detectionInternational conference on runtime verification2021Springer, ChamSpringer277287Shin D, Khan ZA, Bianculli D, Briand L (2021) A theoretical framework for understanding the relationship between log parsing and anomaly detection. International conference on runtime verification. Springer, Springer, Cham, pp 277–287

[45] Tang L, Li T, Perng CS (2011) Logsig: Generating system events from raw textual logs. In: 20th ACM international conference on Information and knowledge management (CIKM), ACM, New York, NY, USA, pp 785–794. 10.1145/2063576.2063690

[46] Tao S, Liu Y, Meng W, Wang J, Zhao Y, Su C, Tian W, Zhang M, Yang H, Chen X (2023) Da-parser: A pre-trained domain-aware parsing framework for heterogeneous log analysis. In: 2023 IEEE 47th Annual computers, software, and applications conference (COMPSAC), IEEE, pp 322–327

[47] Vaarandi R (2003) A data clustering algorithm for mining patterns from event logs. In: 3rd IEEE Workshop on IP operations & management (IPOM), IEEE, IEEE, Los Alamitos, CA, USA, pp 119–126. 10.1109/IPOM.2003.1251233

[48] Vaarandi R, Pihelgas M (2015) Logcluster - a data clustering and pattern mining algorithm for event logs. In: 2015 11th International conference on network and service management (CNSM), IEEE, Los Alamitos, CA, USA, pp 1–7. 10.1109/CNSM.2015.7367331

[49] Wilcoxon, FIndividual comparisons by ranking methodsBreakthroughs in statistics1992New York, NY, USASpringer196202Wilcoxon F (1992) Individual comparisons by ranking methods. Breakthroughs in statistics. Springer, New York, NY, USA, pp 196–202

[50] Wu X, Li H, Khomh F (2023) On the effectiveness of log representation for log-based anomaly detection. Empirical Softw Eng

[51] Yang, L; Chen, J; Wang, Z; Wang, W; Jiang, J; Dong, X; Zhang, WSemi-supervised log-based anomaly detection via probabilistic label estimation2021 IEEE/ACM 43rd International conference on software engineering (ICSE)2021IEEE, Madrid, SpainIEEE14481460Yang L, Chen J, Wang Z, Wang W, Jiang J, Dong X, Zhang W (2021) Semi-supervised log-based anomaly detection via probabilistic label estimation. 2021 IEEE/ACM 43rd International conference on software engineering (ICSE). IEEE, IEEE, Madrid, Spain, pp 1448–1460

[52] Zhang X, Xu Y, Lin Q, Qiao B, Zhang H, Dang Y, Xie C, Yang X, Cheng Q, Li Z, et al. (2019) Robust log-based anomaly detection on unstable log data. In: Proceedings of the 2019 27th ACM joint meeting on european software engineering conference and symposium on the foundations of software engineering, The ACM Joint European Software Engineering Conference and Symposium on the Foundations of Software Engineering (ESEC/FSE), Tallin, Estonia, pp 807–817

[53] Zhu J, He S, Liu J, He P, Xie Q, Zheng Z, Lyu MR (2019) Tools and benchmarks for automated log parsing. In: 2019 IEEE/ACM 41st International conference on software engineering: software engineering in practice (ICSE-SEIP), IEEE, IEEE, Los Alamitos, CA, USA, pp 121–130. 10.1109/ICSE-SEIP.2019.00021
