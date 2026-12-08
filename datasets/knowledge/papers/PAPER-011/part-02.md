# The dashboard says “perfect:” a systematic audit of label-free model monitoring and test-time adaptation under temporal distribution shift in network intrusion detection

> Project provenance — PAPER-011. Authors: Wali Ahmed; Md Azizul Rahaman; Pappu Roy; Parves Alam. Frontiers in Artificial Intelligence, 2026. DOI: https://doi.org/10.3389/frai.2026.1928858. Copyright © 2026 Ahmed, Rahaman, Roy and Alam. License: [CC-BY-4.0](https://creativecommons.org/licenses/by/4.0/). Converted from the PMC deposited journal JATS. Original article wording is retained; formatting is adapted, and unavailable or excluded assets are marked. Source: https://pmc.ncbi.nlm.nih.gov/articles/PMC13689841/.

> Part 2 of 2. Section range: 6 Conclusion · Acknowledgments · Back matter · Data availability statement · Author contributions · Conflict of interest · Generative AI statement · Publisher's note · References.

## 6 Conclusion

We audited sixteen test-time adaptation, correction, and representation variants together with the label-free monitoring stack on a natural one-year distribution shift in network intrusion detection, under a strict protocol in which no target label influences any modeling decision. On the CIC-IDS2017/CSE-CIC-IDS2018 benchmark pair, no evaluated method reliably outperformed the unadapted baseline in both transfer directions; the monitoring layer certified a completely blind model as perfect; two propositions show this inversion is structural for confidence- and agreement-based estimators under the conditions of classifier overconfidence under concept shift; the label-shift assumption is demonstrably violated by this shift family; and the single robust label-free signal was the conformal abstention rate. Feature-space analysis (Section 4.5) confirms that the failure is geometrically specific—affected attack families relocate into the source benign manifold—rather than a uniform degradation, which is the precondition for the monitoring inversion formalized in Propositions 1, 2. These preconditions are not peculiar to this dataset pair. They are present whenever a classifier trained to high source-domain confidence is deployed against traffic whose class-conditional geometry has changed. The magnitude of the failures documented here is benchmark-specific and should be confirmed on additional temporal shift pairs, which our released benchmark and evaluation pipeline are designed to facilitate. These results demonstrate that the evaluated label-free monitoring and adaptation methods are vulnerable to confident collapse on this benchmark. Whether recent TTA methods excluded from this audit (Remark 1) would prove more robust under comparable concept shift is an important open question. Until label-free estimators are hardened against confident collapse, a dashboard that reports perfection under drift should be read as an alarm, not a certificate.

## Acknowledgments

The authors wish to express their sincere gratitude to the Pangea Borderless Education for providing an enriching academic environment that made this work possible. We are especially indebted to Dr. Samuel Kim of the faculty, whose thoughtful mentorship, insightful guidance, and unwavering encouragement have been invaluable throughout the course of this research.

## Footnotes

Edited by: Vincenzo Gallo (https://loop.frontiersin.org/people/3497799/overview), University of Salerno, Italy

Reviewed by: Aditya Mandloi (https://loop.frontiersin.org/people/3622808/overview), Medi-Caps University, IndiaChaoqun Guo (https://loop.frontiersin.org/people/3625516/overview), Beijing Jiaotong University, China

## Data availability statement

The datasets analysed in this study are publicly available. CIC-IDS2017 and CSE-CIC-IDS2018 can be obtained from the Canadian Institute for Cybersecurity at https://www.unb.ca/cic/datasets/ids-2017.html and https://www.unb.ca/cic/datasets/ids-2018.html. The complete schema-harmonization and evaluation pipeline, together with the per-seed logs, is available at https://doi.org/10.5281/zenodo.22654220. Further inquiries can be directed to the corresponding author.

## Author contributions

WA: Funding acquisition, Formal analysis, Data curation, Writing – review & editing, Conceptualization, Software, Investigation, Writing – original draft. MR: Resources, Software, Formal analysis, Writing – original draft, Visualization, Methodology, Writing – review & editing, Conceptualization. PR: Validation, Writing – review & editing, Data curation, Investigation, Writing – original draft, Formal analysis, Software. PA: Methodology, Visualization, Software, Investigation, Resources, Writing – review & editing, Formal analysis, Writing – original draft, Supervision.

## Conflict of interest

The author(s) declared that this work was conducted in the absence of any commercial or financial relationships that could be construed as a potential conflict of interest.

## Generative AI statement

The author(s) declared that Generative AI was not used in the creation of this manuscript.

Any alternative text (alt text) provided alongside figures in this article has been generated by Frontiers with the support of artificial intelligence and reasonable efforts have been made to ensure accuracy, including review by the authors wherever possible. If you identify any issues, please contact us.

## Publisher's note

All claims expressed in this article are solely those of the authors and do not necessarily represent those of their affiliated organizations, or those of the publisher, the editors and the reviewers. Any product that may be evaluated in this article, or claim that may be made by its manufacturer, is not guaranteed or endorsed by the publisher.

## References

[1] Andresini, G.; Pendlebury, F.; Pierazzi, F.; Loglisci, C.; Appice, A.; Cavallaro, L. (2021). “INSOMNIA: towards concept-drift robustness in network intrusion detection,” in ACM workshop on artificial intelligence and security, 111–122. doi: 10.1145/3474369.3486864

[2] Angelopoulos, A. N.; Bates, S. (2023). Conformal prediction: a gentle introduction. Found. Trends Mach. Learn. 16, 494–591. doi: 10.1561/2200000101

[3] Baek, C.; Jiang, Y.; Raghunathan, A.; Kolter, J. Z. (2022). “Agreement-on-the-line: Predicting the performance of neural networks under distribution shift,” in Advances in neural information processing systems. doi: 10.52202/068431-1401

[4] Boudiaf, M.; Mueller, R.; Ayed, I. B.; Bertinetto, L. (2022). “Parameter-free online test-time adaptation,” in IEEE/CVF conference on computer vision and pattern recognition, 8344–8353. doi: 10.1109/CVPR52688.2022.00816

[5] Garg, S.; Balakrishnan, S.; Lipton, Z. C.; Neyshabur, B.; Sedghi, H. (2022). “Leveraging unlabeled data to predict out-of-distribution performance,” in International conference on learning representations.

[6] Gong, T.; Jeong, J.; Kim, T.; Kim, Y.; Shin, J.; Lee, S.-J. (2022). “NOTE: robust continual test-time adaptation against temporal correlation,” in Advances in neural information processing systems. doi: 10.52202/068431-1976

[7] Guillory, D.; Shankar, V.; Ebrahimi, S.; Darrell, T.; Schmidt, L. (2021). “Predicting with confidence on unseen distributions,” in IEEE/CVF international conference on computer vision, 1134–1144. doi: 10.1109/ICCV48922.2021.00117

[8] Hendrycks, D.; Dietterich, T. (2019). “Benchmarking neural network robustness to common corruptions and perturbations,” in International conference on learning representations.

[9] Hendrycks, D.; Gimpel, K. (2017). “A baseline for detecting misclassified and out-of-distribution examples in neural networks,” in International conference on learning representations.

[10] Jiang, Y.; Nagarajan, V.; Baek, C.; Kolter, J. Z. (2022). “Assessing generalization of SGD via disagreement,” in International conference on learning representations.

[11] Jordaney, R.; Sharad, K.; Dash, S. K.; Wang, Z.; Papini, D.; Nouretdinov, I.; . (2017). “Transcend: detecting concept drift in malware classification models,” in USENIX security symposium, 625–642.

[12] Liang, J.; Hu, D.; Feng, J. (2020). “Do we really need to access the source data? Source hypothesis transfer for unsupervised domain adaptation,” in International conference on machine learning, 6028–6039.

[13] Lipton, Z. C.; Wang, Y.-X.; Smola, A. (2018). “Detecting and correcting for label shift with black box predictors,” in International conference on machine learning, 3122–3130.

[14] Niu, S.; Wu, J.; Zhang, Y.; Chen, Y.; Zheng, S.; Zhao, P.; . (2022). “Efficient test-time model adaptation without forgetting,” in International conference on machine learning, 16888–16905.

[15] Niu, S.; Wu, J.; Zhang, Y.; Wen, Z.; Chen, Y.; Zhao, P.; . (2023). “Towards stable test-time adaptation in dynamic wild world,” in International conference on learning representations.

[16] Pendlebury, F.; Pierazzi, F.; Jordaney, R.; Kinder, J.; Cavallaro, L. (2019). “TESSERACT: eliminating experimental bias in malware classification across space and time,” in USENIX security symposium, 729–746.

[17] Saerens, M.; Latinne, P.; Decaestecker, C. (2002). Adjusting the outputs of a classifier to new a priori probabilities: a simple procedure. Neural Comput. 14, 21–41. doi: 10.1162/08997660275328444611747533

[18] Schneider, S.; Rusak, E.; Eck, L.; Bringmann, O.; Brendel, W.; Bethge, M. (2020). “Improving robustness against common corruptions by covariate shift adaptation,” in Advances in neural information processing systems.

[19] Sharafaldin, I.; Lashkari, A. H.; Ghorbani, A. A. (2018). “Toward generating a new intrusion detection dataset and intrusion traffic characterization,” in International conference on information systems security and privacy, 108–116. doi: 10.5220/0006639801080116

[20] Sun, B.; Feng, J.; Saenko, K. (2016). “Return of frustratingly easy domain adaptation,” in AAAI conference on artificial intelligence, 2058–2065. doi: 10.1609/aaai.v30i1.10306

[21] Tibshirani, R. J.; Barber, R. F.; Candés, E.; Ramdas, A. (2019). “Conformal prediction under covariate shift,” in Advances in neural information processing systems.

[22] Vovk, V.; Gammerman, A.; Shafer, G. (2005). Algorithmic Learning in a Random World. New York: Springer.

[23] Wang, D.; Shelhamer, E.; Liu, S.; Olshausen, B.; Darrell, T. (2021). “Tent: fully test-time adaptation by entropy minimization,” in International conference on learning representations.

[24] Wang, Q.; Fink, O.; Gool, L. V.; Dai, D. (2022). “Continual test-time domain adaptation,” in IEEE/CVF conference on computer vision and pattern recognition, 7201–7211. doi: 10.1109/CVPR52688.2022.00706

[25] Yuan, Y.; Yang, C.; Huang, W.; Tian, X. (2023). “Robust test-time adaptation in dynamic wild world,” in IEEE/CVF conference on computer vision and pattern recognition, 10959–10968. doi: 10.1109/CVPR52729.2023.01528
