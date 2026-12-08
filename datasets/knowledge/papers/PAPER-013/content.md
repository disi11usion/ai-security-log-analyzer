# CLDTLog: System Log Anomaly Detection Method Based on Contrastive Learning and Dual Objective Tasks

> Project provenance — PAPER-013. Authors: Gaoqi Tian; Nurbol Luktarhan; Haojie Wu; Zhaolei Shi. Sensors (Basel, Switzerland), 2023. DOI: https://doi.org/10.3390/s23115042. © 2023 by the authors. License: [CC-BY-4.0](https://creativecommons.org/licenses/by/4.0/). Converted from the PMC deposited journal JATS. Original article wording is retained; formatting is adapted, and unavailable or excluded assets are marked. Source: https://pmc.ncbi.nlm.nih.gov/articles/PMC10255444/.

## Abstract

System logs are a crucial component of system maintainability, as they record the status of the system and essential events for troubleshooting and maintenance when necessary. Therefore, anomaly detection of system logs is crucial. Recent research has focused on extracting semantic information from unstructured log messages for log anomaly detection tasks. Since BERT models work well in natural language processing, this paper proposes an approach called CLDTLog, which introduces contrastive learning and dual-objective tasks in a BERT pre-trained model and performs anomaly detection on system logs through a fully connected layer. This approach does not require log parsing and thus can avoid the uncertainty caused by log parsing. We trained the CLDTLog model on two log datasets (HDFS and BGL) and achieved F1 scores of 0.9971 and 0.9999 on the HDFS and BGL datasets, respectively, which performed better than all known methods. In addition, when using only 1% of the BGL dataset as training data, CLDTLog still achieves an F1 score of 0.9993, showing excellent generalization performance with a significant reduction of the training cost.

**Keywords:** log anomaly detection; contrastive learning; dual objective tasks; bidirectional encoder representation from transformers

## 1. Introduction

One of the critical features of modern large-scale systems is their need for high availability and reliability [1]. Due to modern systems’ increased size and complexity, anomaly detection plays a crucial role in guaranteeing system reliability and stability. Modern systems usually consist of many sensors, devices, and applications, which may be subject to various interference and attacks during operation, resulting in abnormal system behavior. Anomaly detection technology can effectively monitor and identify these abnormal behaviors, helping system operations and maintenance personnel to find and solve problems promptly [2].

For software-intensive systems, console logs are typically generated to record system status and critical events. These logs provide engineers with detailed information about the system status and help them detect anomalies and determine the cause of failures [3]. However, anomaly detection based on log sequences has become increasingly difficult due to the sheer volume of log data and traditional manual analysis methods’ time-consuming and error-prone nature. With the widespread use of machine learning in many areas of society [4], some log anomaly detection methods [5,6,7] have emerged in recent years. These methods still need more information extraction, and their imprecise analysis affects anomaly detection accuracy.

With the advent of the Big Data era, deep learning has widely penetrated various fields [8]. Due to increased data size and complexity, deep learning is a powerful tool for extracting useful information and patterns from giant datasets [9,10]. Therefore, to overcome the limitations of traditional log anomaly detection methods, researchers [11,12,13,14,15,16] are using deep learning methods extensively. Compared with traditional methods, deep learning can better understand the relationship between different logs in a log sequence, thus enabling more accurate anomaly detection. Although deep learning methods have some problems in practice, it is still a hot topic and development direction for current research.

Existing approaches usually require parsing logs to process semi-structured log data. In this process, the parser removes the variable part from the log information and keeps the constant part for obtaining log events. However, Le et al. [2] showed that log parsing errors can affect subsequent anomaly detection tasks and reduce detection accuracy.

Although existing system log detection methods based on log semantics [13,15] have possessed high robustness and detection effectiveness, they still have some limitations. These methods can only obtain limited log semantic information from the log text and cannot fully extract the deeper semantic information embedded in the logs. In addition, the existing methods need more advanced optimization and processing for the feature information extracted from logs, so there is a need to further improve the characterization capability and accuracy of the methods.

Therefore, this study aims to address these challenges and improve the performance and generalization of anomaly detection. To this end, we propose a method called CLDTLog, which combines contrastive learning and dual-objective tasks, and illustrate the effectiveness of CLDTLog in terms of the following five research questions:

(1) How effective is CLDTLog in anomaly detection? We will evaluate the anomaly detection performance of CLDTLog on different datasets and compare it with existing methods to verify its effectiveness. (2) Does contrastive learning have a significant impact on CLDTLog? We will explore the role of contrastive learning techniques in CLDTLog and analyze its improvement and implications for anomaly detection performance. (3) What is the generalization performance of CLDTLog? We will evaluate the dependence of CLDTLog on labeled data by examining its performance when using training datasets of different sizes and verify its generalization ability in real-world applications. (4) How to choose the appropriate hyperparameters to combine the two target tasks? We will explore how to select the proper hyperparameters to balance between the two target tasks to achieve the best anomaly detection performance. (5) How does the log sequence length affect CLDTLog? We will investigate the impact of log sequence length on CLDTLog performance and analyze its performance on data.

By answering these five key questions, we aim to gain a deeper understanding of the strengths, limitations, and applicability of the CLDTLog approach and provide valuable insights for further research and practice in the area of log anomaly detection.

In CLDTlog, firstly, we group all log messages by timestamps or block_id and then use a pre-trained BERT model that has been fine-tuned by contrastive learning and dual-objective tasks to extract semantic vectors of the entire log sequence. These vectors capture the semantic information embedded in the log sequence and the relationship between each log message. Next, we employ a fully connected layer as a classifier with these semantic vectors as input. Our BERT model is fine-tuned to learn contextual information from log sequences and reduce the similarity between normal and abnormal log sequences, which can be effectively used for log-based anomaly detection tasks.

We evaluate the proposed method using two public datasets by answering the above five questions. The experimental results show that CLDTlog can deeply understand the semantics of log data. The method achieves high F1 scores (both close to 1) for anomaly detection, outperforming existing log anomaly detection methods. Our contributions:

1. We propose CLDTLog, which treats log sequences as natural language sequences, fine-tunes the BERT model [17] using the idea of contrastive learning and dual-objective tasks to obtain semantic representations of log sequences, and then uses a fully connected neural network in order to detect anomalies.
2. The contrastive learning we use increases the semantic distance between the semantic features of normal and abnormal log sequences, which makes it easier for the model to distinguish abnormal log sequences from regular log sequences, thus improving the accuracy of abnormality detection.
3. Our proposed method achieves an F1 score of 0.9993 on the BGL dataset using only 1% of the dataset for training, showing powerful generalization performance while reducing the training cost in practical applications.

## 2. Related Work

### 2.1. Log Parsing

The accuracy of log parsing has a relatively significant impact on the performance of log mining [18]. Log parsers may produce inconsistent results depending on the preprocessing steps and parameter sets [19]. Therefore, optimizing the preprocessing step can further improve the accuracy of log parsing [18], although this requires some additional manual work [19], which is also very important. Nedelkoski et al. [20] enhanced the evaluation protocol by adding a new metric to demonstrate the offset between the generated template and the actual log message type. Their proposed Nulog and 12 other log parsers were compared on ten datasets. The experimental results show that NuLog outperforms other log parsers. Other better-performing log parsers include Drain [21], IPLoM [22], AEL [23], and Spell [24]. However, some of these parsers have model parameters that need to be manually tuned, and similarly, some models need to adapt better to the log volume. Therefore, choosing the appropriate log parser and the corresponding parameters for different datasets and application scenarios is important [2].

In recent years, with the emergence of new log types [16], new log events often appear due to the evolution of the software, making the log data unstable. Therefore, Zhang et al. [15] pointed out the need to use some strategies to deal with these unstable log data. Their empirical study of the Microsoft Online Services system showed that up to 30.3% of the logs were changed in the latest version. Thus, handling unstable log data is an important challenge for log mining tasks. In this regard, smarter log preprocessing methods must be developed to improve the accuracy and stability of log parsing.

### 2.2. Log Representation and Anomaly Detection

In recent years, most log-based anomaly detection methods have used log parsers to represent log messages as log events. However, deep learning-based models have become a hot research topic. DeepLog [11], proposed by Du et al., learns the normal execution of the system by predicting the following log event and detects anomalies by comparing the incoming log events with the prediction results of the LSTM (Long Short Term Memory) model. However, the method cannot handle unknown log events. To solve this problem, Zhang et al. [15] combined pre-trained FastText [25] with TF-IDF weights to learn the representation vector of log templates and then they used an attention-based Bi-LSTM (Bi-directional Long Short-Term Memory) model to detect anomalies. Experimental results show that LogRobust can solve the problem of instability of log events and the approach ensures that appropriate log template updates do not cause significant changes to the generated semantic features [26].

LogAnomaly [16] and SwissLog [27] are two different methods for processing log messages. LogAnomaly uses FT-Tree [28] to parse log messages into templates and then encodes them using template2Vec based on Word2Vec [29]. SwissLog, on the other hand, applies a dictionary-based approach to parse log messages and obtain their semantic information.

Due to the limitations of existing methods, the semantics of log messages may not be captured and produce incorrect results. Log2Vec [30] is a method to convert raw log messages into semantic vectors, but it cannot effectively handle some domain-specific words [31] because it utilizes character-level features. In addition, the approach uses a word2vec-based model that ignores the contextual information in the sentences [2,27] and cannot fully understand the semantics of log messages.

To address these limitations, we propose an anomaly detection method called CLDTLog. It fine-tunes the BERT model using contrastive learning and dual-objective tasks to understand the semantics of raw log messages and capture contextual information without using a log parser. Combined with a fully connected neural network, CLDTLog achieves optimal anomaly detection accuracy. In addition, we only use the content part of the log messages from the target system without any auxiliary data, which can further improve the utility.

## 3. Background

### 3.1. BERT

The full name of BERT is Bidirectional Encoder Representations from Transformers, which uses a bidirectional encoder based on the Transformer architecture to learn language knowledge through a large-scale unsupervised pre-training task, which is then fine-tuned by a supervised task to adapt to specific downstream natural language processing tasks. The pre-training tasks for BERT models typically include two approaches: Masked Language Model (MLM) and Next Sentence Prediction (NSP). In the MLM task, the BERT model masks some words in the input text and then predicts what those masked words are. In the NSP task, the BERT model determines whether two input texts are adjacent sentences and predicts whether they are semantically related. Both tasks help the BERT model to learn a more comprehensive and rich linguistic representation.

The BERT model has several advantages:

1. The BERT model employs a bidirectional encoder, which can effectively capture contextual information in the input text.
2. The BERT model learns language knowledge through large-scale unsupervised learning, which can reduce the reliance on large amounts of labeled data.
3. The BERT model is highly scalable and can be applied to various natural language processing tasks, such as text classification, named entity recognition, language generation, etc.
4. The BERT model has achieved state-of-the-art performance on several natural language processing tasks, proving its solid practical value in natural language processing.

Therefore, we use BERT as our feature extractor.

### 3.2. Focal Loss

Focal Loss [32] is a loss function designed for the category imbalance problem. Compared with the traditional cross-entropy loss, Focal Loss improves the recognition ability of the model for hard-to-classify samples by introducing adjustment factors to reduce the loss weight for easy-to-classify samples and enhance the weight of hard-to-classify samples [33]. This loss function has achieved significant optimization results in many practical tasks.

Specifically, Focal loss introduces a modifier `<math id="mm1" overflow="scroll"><mrow><mi>γ</mi></mrow></math>` to adjust the weights of the samples so that the hard-to-classify samples have larger weights and the easy-to-classify samples have smaller weights. The Focal loss is shown in Formula (1). (1)`<math id="mm2" display="block" overflow="scroll"><mrow><mrow><msub><mi>L</mi><mrow><mi>F</mi><mi>L</mi></mrow></msub><mo>=</mo><mo>−</mo><msup><mrow><mo>(</mo><mn>1</mn><mo>−</mo><msub><mi>p</mi><mi>t</mi></msub><mo>)</mo></mrow><mi>γ</mi></msup><mi>l</mi><mi>o</mi><mi>g</mi><mrow><mo>(</mo><msub><mi>p</mi><mi>t</mi></msub><mo>)</mo></mrow></mrow></mrow></math>`

Among them, `<math id="mm3" overflow="scroll"><mrow><msub><mi>p</mi><mi>t</mi></msub></mrow></math>` denotes the confidence level calculated from the model prediction and the actual label, which can be expressed by Formula (2). (2)`<math id="mm4" display="block" overflow="scroll"><mrow><mrow><msub><mi>p</mi><mi>t</mi></msub><mo>=</mo><mfenced separators="" open="{" close=""><mtable><mtr><mtd columnalign="left"><mi>p</mi></mtd><mtd columnalign="left"><mrow><mspace width="4.pt" /><mi>if</mi><mspace width="4.pt" /><mi mathvariant="normal">y</mi><mspace width="4.pt" /><mo>=</mo><mspace width="4.pt" /><mn>1</mn></mrow></mtd></mtr><mtr><mtd columnalign="left"><mrow><mn>1</mn><mo>−</mo><mi>p</mi></mrow></mtd><mtd columnalign="left"><mo> </mo><mi>otherwise</mi></mtd></mtr></mtable></mfenced></mrow></mrow></math>` where p is the probability of the model prediction, and y represents the actual label of the input sample, where 1 indicates a positive class, and 0 indicates a negative class. When `<math id="mm5" overflow="scroll"><mrow><mi>γ</mi></mrow></math>` is 1, the Focal Loss degenerates to the standard cross-entropy loss function.

In text classification, Focal loss can reduce the loss of common categories that are easy to classify, thus improving the classification accuracy of rare categories or complex samples. This is particularly effective for dealing with text data with long-tail distribution [34]. Focal loss can also deal with category imbalance in multi-label text classification tasks. Adjusting the attenuation factor can balance the weights of different categories and thus improve the accuracy for rare categories or complex samples [35].

In our method, the different number of samples in different categories in the datasets may lead to poor recognition of the model for the classes with fewer samples, so we use Focal loss as the first objective task to solve the problem of category imbalance in the datasets.

### 3.3. Triplet Loss

The Triplet loss [36] is a widely used loss function in face recognition tasks. The purpose is to do the differentiation of similar samples from different categories. Therefore, the advantage of Triplet loss is detail differentiation, i.e., when two inputs are similar, Triplet loss can better model the details, which is equivalent to adding a measure of the difference between the two inputs and learning a better representation of the inputs [37].

Specifically, the Triplet loss is defined by constructing triplet data; each triplet data consists of an anchor sample, a positive sample, and a negative sample. The anchor sample and positive sample belong to the same category, while the negative sample belongs to a different category from the anchor sample. Triplet loss tries to make the distance between the anchor sample and the positive sample as small as possible while driving the distance between the anchor sample and the negative sample as large as possible. In addition, to keep the features of the samples from aggregating into a tiny space, it is required that the negative and positive samples should be at least farther apart than the two positive samples.

Therefore, it is hoped that Formulas (3) and (4) will hold:(3)`<math id="mm6" display="block" overflow="scroll"><mrow><mrow><mrow><mo>|</mo><mo>|</mo><mi>f</mi></mrow><mrow><mo>(</mo><msubsup><mi>x</mi><mi>i</mi><mi>a</mi></msubsup><mo>)</mo></mrow><mo>−</mo><mi>f</mi><mrow><mo>(</mo><msubsup><mi>x</mi><mi>i</mi><mi>p</mi></msubsup><mo>)</mo></mrow><msubsup><mrow><mo>|</mo><mo>|</mo></mrow><mn>2</mn><mn>2</mn></msubsup><mo>+</mo><mrow><mi>α</mi><mo>&lt;</mo><mo>|</mo><mo>|</mo><mi>f</mi></mrow><mrow><mo>(</mo><msubsup><mi>x</mi><mi>i</mi><mi>a</mi></msubsup><mo>)</mo></mrow><mo>−</mo><mi>f</mi><mrow><mo>(</mo><msubsup><mi>x</mi><mi>i</mi><mi>n</mi></msubsup><mo>)</mo></mrow><msubsup><mrow><mo>|</mo><mo>|</mo></mrow><mn>2</mn><mn>2</mn></msubsup></mrow></mrow></math>` (4)`<math id="mm7" display="block" overflow="scroll"><mrow><mrow><mo>∀</mo><mo>(</mo><mi>f</mi><mrow><mo>(</mo><msubsup><mi>x</mi><mi>i</mi><mi>a</mi></msubsup><mo>)</mo></mrow><mo>,</mo><mi>f</mi><mrow><mo>(</mo><msubsup><mi>x</mi><mi>i</mi><mi>p</mi></msubsup><mo>)</mo></mrow><mo>,</mo><mi>f</mi><mrow><mo>(</mo><msubsup><mi>x</mi><mi>i</mi><mi>n</mi></msubsup><mo>)</mo></mrow><mo>)</mo><mo>∈</mo><mi>T</mi></mrow></mrow></math>`

Among them, `<math id="mm8" overflow="scroll"><mrow><mrow><mi>f</mi><mo>(</mo><msubsup><mi>x</mi><mi>i</mi><mi>a</mi></msubsup><mo>)</mo></mrow></mrow></math>` is the feature representation of the anchor sample, `<math id="mm9" overflow="scroll"><mrow><mrow><mi>f</mi><mo>(</mo><msubsup><mi>x</mi><mi>i</mi><mi>p</mi></msubsup><mo>)</mo></mrow></mrow></math>` is the feature representation of the positive sample, which belongs to the same class as the anchor sample, `<math id="mm10" overflow="scroll"><mrow><mrow><mi>f</mi><mo>(</mo><msubsup><mi>x</mi><mi>i</mi><mi>n</mi></msubsup><mo>)</mo></mrow></mrow></math>` is the feature representation of the negative sample, which belongs to a different class from the anchor sample, `<math id="mm11" overflow="scroll"><mrow><mi>α</mi></mrow></math>` is the boundary threshold (margin), which is used to control the distance between positive and negative samples, T represents the entire feature space. Then, according to Formulas (3) and (4), Triplet Loss is shown in Formula (5). (5)`<math id="mm12" display="block" overflow="scroll"><mrow><mrow><msub><mi>L</mi><mrow><mi>T</mi><mi>L</mi></mrow></msub><mo>=</mo><munderover><mo>∑</mo><mi>i</mi><mi>N</mi></munderover><mrow><mo>(</mo><mo>|</mo><mo>|</mo><mi>f</mi></mrow><mrow><mo>(</mo><msubsup><mi>x</mi><mi>i</mi><mi>a</mi></msubsup><mo>)</mo></mrow><mo>−</mo><mi>f</mi><mrow><mo>(</mo><msubsup><mi>x</mi><mi>i</mi><mi>p</mi></msubsup><mo>)</mo></mrow><msubsup><mrow><mo>|</mo><mo>|</mo></mrow><mn>2</mn><mn>2</mn></msubsup><mo>−</mo><mrow><mo>|</mo><mo>|</mo><mi>f</mi></mrow><mrow><mo>(</mo><msubsup><mi>x</mi><mi>i</mi><mi>a</mi></msubsup><mo>)</mo></mrow><mo>−</mo><mi>f</mi><mrow><mo>(</mo><msubsup><mi>x</mi><mi>i</mi><mi>n</mi></msubsup><mo>)</mo></mrow><msubsup><mrow><mo>|</mo><mo>|</mo></mrow><mn>2</mn><mn>2</mn></msubsup><msub><mrow><mo>+</mo><mi>α</mi><mo>)</mo></mrow><mo>+</mo></msub></mrow></mrow></math>` where `<math id="mm13" overflow="scroll"><mrow><msub><mi>L</mi><mrow><mi>T</mi><mi>L</mi></mrow></msub></mrow></math>` is the overall loss function of Triplet loss, N is the number of sample pairs, and the symbol “+” in the lower right corner of the above equation indicates that the loss is an actual loss when greater than 0; otherwise, the loss is 0.

In face recognition, Triplet loss is used to learn discriminative feature representations of faces. Triplet loss can drive models to learn feature spaces that make the same person’s image features closer and those of different people more dispersed. Such feature representation can improve the accuracy and robustness of face recognition systems [38]. Triplet loss is also widely used to learn matching models in text-matching tasks, such as question-and-answer systems or information retrieval. The performance of tasks such as text similarity computation, sentence matching, and information retrieval can be improved by learning to map matching text pairs to regions in the feature space that are closer together and mapping mismatched text pairs to regions that are farther away [39].

Contrastive learning is a deep learning idea, the core idea of which is to learn to make feature representations more similar between samples of the same category and more different between samples of the different categories. To achieve this goal, we use the Triplet loss to implement contrastive learning as the second objective task to learn high-quality feature representations.

## 4. The Proposed Methodology

### 4.1. Log Preprocessing

Building the model requires first preprocessing the logs into a form of data that can be fed into the model. Therefore, log preprocessing is the first step. For both BGL (BlueGene/L) and HDFS (HDFS distributed file system) datasets, we first partition the original log datasets we collected to obtain the content part of the log messages. Then, the log message content is processed. First, the log message is split into words using the separator as a marker. Then, to avoid the effect of upper and lower case letters on the log message, each upper case letter is converted to lower case. All special characters that are not partitioned characters are removed from the log statement content. These non-characters include operators, punctuation marks, and numbers. This type of token is removed because it usually indicates a variable in the log message and has no information. Figure 1 shows the process of BGL log preprocessing.

For the BGL log dataset, log sequences are obtained by grouping logs according to different window sizes after processing. Figure 2 demonstrates two log sequences consisting of 7 log contents after a window size of 5 and a sliding window of 2. If one message of the log sequences is an abnormal log, then this log sequence is treated as an abnormal log sequence. The label of the HDFS log dataset is determined based on whether the log sequences formed by grouping block_id are abnormal or not. Therefore, the HDFS log dataset is organized by block_id to form log sequences.

### 4.2. Log Sequence Representation

In the log preprocessing phase, we obtain the log sequence, and in the log sequence representation phase, we need to tokenize the sequence using BERT’s word splitter. BERT uses a WordPiece tokenizer [40], which can split words into subwords or characters. The WordPiece tokenizer has the advantage that it can handle unknown words to obtain more accurate semantic information and can reduce the size of the vocabulary. For example, “NameSystemaddStoredBlock” is split into [‘Name’, ‘##System’, ‘##add’, ‘##Stored’, ‘##Block’], where the ‘##’ prefix indicates that the subword is part of a word and not a separate word. Each log sequence is converted into a set of words and subwords. For each subword, we convert it to the corresponding ID according to the vocabulary and then add special tokens, such as [CLS] and [SEP], at the beginning and end of the input sequence to mark the beginning and end of the sentence. Finally, we unify the length of the input sequence to a fixed length by filling it by adding [PAD] tokens at the end of the sequence or truncating the log sequence.

Next, as shown in Figure 3, we take the processed log sequences through token embedding, segment embedding, and positional embedding to obtain the semantic vectors of the log sequences, which are encoded in the log encoding layer. The log encoder uses a transformer-based bidirectional encoding structure consisting of 12 encoders. Each encoder consists of a multi-head attention layer, residual block layer, norm layer, and feedforward layer [41].

### 4.3. CLDTLog

The BERT model has been trained with a large-scale corpus to learn the general features of the language. To further reduce the training time, we only tune the last three encoders of the BERT pre-trained model. This approach not only improves training efficiency but also achieves excellent results. There are two target tasks in our approach.

The purpose of the first task is to reduce the similarity between the semantic features of normal and abnormal log sequences so that the semantic features generated by normal and abnormal log sequences are farther apart in the semantic space [26]. Completing the first task requires us to construct the Triplet loss by obtaining vector representations of anchor samples, positive samples, and negative samples in the output layer of BERT. In a batch, all samples can be used as anchor samples. When selecting an anchor sample, the sample different from the anchor but in the same category can be used as the positive sample. The sample differs from the anchor sample and can be used as the negative sample. The first target task can help CLDTLog improve anomaly detection accuracy.

The second task is to make the actual prediction result close to the desired output. Here, we add a fully connected layer as a classifier after the BERT model, and we use Focal loss as the loss function of the classifier to improve the classification accuracy. The second task is used to reduce the weight of easy-to-classify samples and enhance the importance of hard-to-classify samples by introducing a moderator. This improves the recognition ability of the model for hard-to-classify samples. This loss function has been used in many practical tasks to achieve significant optimization results.

System logs are a crucial component of system maintainability. In CLDTLog, the final loss function is constructed by calculating the weighted sum of Triplet loss and Focal loss to improve the performance and reliability of detection. Specifically, their advantages include the following:

1. Improving the robustness of the model: The first task of CLDTLog helps the model to learn the difference between normal and anomaly log sequences better, thus improving the accuracy and recall of detection.
2. Solving the sample imbalance problem: In system log anomaly detection, the number of normal logs is often much larger than the number of anomaly logs, which leads to the sample imbalance problem. The second objective task of CLDTLog can balance the number of normal and abnormal samples by assigning higher weights to anomalous samples. Likewise, it can alleviate the sample imbalance problem by reducing the consequences of easy-to-classify samples, so the model focuses more on classifying complex samples. Thus, the performance of anomaly detection is improved.
3. Adaptability: CLDTLog can be applied to different types of models and tasks with high adaptability.

In summary, CLDTLog can solve the sample imbalance problem, improve the robustness and reliability of the model, and is highly adaptable.

The training and testing phases of CLDTlog are shown in Figure 4. In the training phase, during the log preprocessing, we first process the log data into log sequences as the input data of our model; during the fine-tuning of the BERT model, for the first task, it is a challenging task to choose the adequate positive sample and negative sample. In finding samples, we find similar samples among samples of the same category but not remarkably similar. We also find different samples among samples of different categories but somewhat similar so that our loss will not be 0. We can also achieve the goal of fast convergence. Then, we select three samples (log sequences) and input them to BERT to obtain log sequence representations to calculate the Triplet loss. The second task is to obtain the classification loss. We only use the anchor samples (log sequences) to input into the same BERT model (sharing parameters with BERT of the first task). Then, we add a linear layer to obtain the classification loss after obtaining the log sequence representation. Since most system logs are normal logs, our dataset is unbalanced, so we use Focal loss to calculate the classification loss. Finally, we use the Triplet loss and the classification loss (Focal loss) weighted sum as the final loss function of CLDTLog to tune the model.

We only use the second task in the testing phase to obtain the final classification results. First, we process the logs into log sequences, then input the log sequences into the fine-tuned BERT model, and input the log sequence representations obtained from the BERT model into the linear classifier to obtain the final prediction results.

## 5. Evaluation

### 5.1. Experimental Settings

#### 5.1.1. Research Questions

In this section, we answer the five research questions posed in the introduction to fully evaluate and analyze the performance and effectiveness of our approach in anomaly detection tasks. These research questions include:

RQ 1: How effective is CLDTLog in anomaly detection?

RQ 2: Does contrast learning have a significant impact on CLDTLog?

RQ 3: What is the generalization performance of CLDTLog?

RQ 4: How to choose the appropriate hyperparameters to combine the two target tasks?

RQ 5: How does the log sequence length affect the CLDTLog?

We will conduct experiments in the order of these research questions and provide detailed experimental designs, method descriptions, and analysis of results to answer these questions and demonstrate the performance and advantages of our method.

#### 5.1.2. Datasets

In this paper, we evaluate the performance of CLDTLog on two public datasets, HDFS and BGL (Blue Gene/L). The HDFS (Hadoop Distributed File System) [42] dataset generated by over 200 Amazon EC2 nodes contains 11,175,629 log messages, which form different log windows (log blocks) based on their block_id, reflecting the execution of a program in the HDFS system. This dataset has 16,838 log windows (2.9%) that indicate system anomalies. In contrast to HDFS, the BGL (Blue Gene/L) [43] dataset, a supercomputing system log dataset collected by Lawrence Livermore National Laboratory (LLNL), contains 4,747,963 log messages [44], of which 348,460 log messages (7.3%) are manually marked as anomalous, while others are marked as normal. Table 1 shows statistics of the data used in the experiments.

#### 5.1.3. Evaluation Indicators

To evaluate the effectiveness of CLDTLog in anomaly detection, we use precision, recall, and F1-score metrics.

TP (True Positives): True cases, where the prediction is positive, and the case is positive.

FP (False Positives): False Positives, predicted to be positive but negative.

FN (False Negatives): False negative cases, predicted to be negative but positive.

Precision: The percentage of correctly detected abnormal log sequences by pattern to all detected anomaly log sequences. The Precision is calculated as shown in Formula (6). (6)`<math id="mm14" display="block" overflow="scroll"><mrow><mrow><mi>P</mi><mi>r</mi><mi>e</mi><mi>c</mi><mi>i</mi><mi>s</mi><mi>i</mi><mi>o</mi><mi>n</mi><mo>=</mo><mfrac><mrow><mi>T</mi><mi>P</mi></mrow><mrow><mi>T</mi><mi>P</mi><mo>+</mo><mi>F</mi><mi>P</mi></mrow></mfrac></mrow></mrow></math>`

Recall: The percentage of log sequences correctly identified as anomalous to all true anomalies. The recall is calculated as shown in Formula (7). (7)`<math id="mm15" display="block" overflow="scroll"><mrow><mrow><mi>R</mi><mi>e</mi><mi>c</mi><mi>a</mi><mi>l</mi><mi>l</mi><mo>=</mo><mfrac><mrow><mi>T</mi><mi>P</mi></mrow><mrow><mi>T</mi><mi>P</mi><mo>+</mo><mi>F</mi><mi>N</mi></mrow></mfrac></mrow></mrow></math>`

F1-score: The summed average of precision and recall. The F1-score is calculated as shown in Formula (8). (8)`<math id="mm16" display="block" overflow="scroll"><mrow><mrow><mi>F</mi><mn>1</mn><mo>-</mo><mi>s</mi><mi>c</mi><mi>o</mi><mi>r</mi><mi>e</mi><mo>=</mo><mfrac><mrow><mn>2</mn><mo>*</mo><mi>P</mi><mi>r</mi><mi>e</mi><mi>c</mi><mi>i</mi><mi>s</mi><mi>i</mi><mi>o</mi><mi>n</mi><mo>*</mo><mi>R</mi><mi>e</mi><mi>c</mi><mi>a</mi><mi>l</mi><mi>l</mi></mrow><mrow><mi>P</mi><mi>r</mi><mi>e</mi><mi>c</mi><mi>i</mi><mi>s</mi><mi>i</mi><mi>o</mi><mi>n</mi><mo>+</mo><mi>R</mi><mi>e</mi><mi>c</mi><mi>a</mi><mi>l</mi><mi>l</mi></mrow></mfrac></mrow></mrow></math>`

### 5.2. RQ1: How Effective Is CLDTLog in Anomaly Detection?

Our research question 1 is to evaluate the effectiveness of CTDTLog on two public log datasets. After preprocessing the raw logs, we found that most of the log messages in both datasets are less than ten characters. For the BGL dataset, the data are labeled according to the log messages. Therefore, we use a single log message for anomaly detection. So, we set the maximum length of the input sequence to 10. To construct log sequences on the HDFS dataset, we associate log messages with the same block_id. Since the dataset is labeled according to the block_id, and most of the log sequences have less than 30 log messages, we set the input sequence length to 300 to ensure that the model can cover most of the log message content.

After that, we separate normal and abnormal log sequences and then extract 80% of the log data from each log sequence as the training set. We divide the log data according to the timestamps of the logs, using the first 80% of the log sequences as the training set and the remaining 20% as the test set. This design ensures that no data leakage occurs.

We compared the results of our proposed approach with seven existing approaches, traditional approaches such as SVM [7], which convert log sequences into log count vectors, and then three different classifiers were used to model the anomaly detection: Approaches that exploit the relationships between logs in a log sequence, such as DeepLog [11], which use an LSTM model to learn sequence relationship between normal logs, which detect anomalies by determining whether to violate the normal log sequence relationship; approaches that exploit semantics such as LogRobust [15] integrate a pre-trained Word2vec model to learn log semantic information, and then, LogRobust uses an attention-based Bi-LSTM to understand and detect anomalies.

Table 2 shows the performance comparison of our seven benchmark models and CLDTLog on the HDFS dataset. From the table, it can be seen that the F1 scores of all methods are 0.94 and above. This is because HDFS is a more stable dataset, and the test set contains a few unknown log templates, so all the proposed methods can obtain high performance on the HDFS log dataset.

However, we can also clearly see the superiority of CLDTLog, as seen from Table 2, that the F1 score distribution of other methods is in the range of 0.94–0.98. At the same time, CLDTLog reaches the optimum in all three evaluation metrics, and they are all extremely close to 1. This illustrates the effectiveness of our contrastive-based learning and dual-objective approach. It also shows that the abnormal log sequences CLDTLog detects are genuine and rarely missed.

The experimental results on the BGL dataset in Table 3 conclude that the Loganomaly, Deeplog, and SVM methods, which perform well on the HDFS dataset, have F1 scores that decrease by 59.6%, 54.3%, and 52.1%, respectively, on the BGL dataset. This is because the BGL dataset is unstable. The SVM method only considers the log count vector, which fails to process unknown log templates and cannot obtain log information, resulting in poor performance. Similarly, Deeplog relies solely on the temporal information of log sequences and cannot achieve good results on the BGL dataset. Although Loganomaly adds positive and negative words based on Deeplog, it still performs poorly on the BGL dataset. Other methods that utilize the semantic information of log sequences can handle unknown log events well and are robust, thus achieving higher performance on the unstable BGL log dataset. Among them, Neurallog also utilizes a pre-trained BERT model as a semantic feature extractor for log sequences and then uses a Transformer-based classifier to classify them, resulting in an F1 score of 0.98. However, it does not adjust the parameters of the BERT model, and the Transformer-based classifier is computationally expensive. Our proposed method, CLDTLog, only adds a linear classifier to the BERT model and trains the model using contrastive learning and a dual-objective task, achieving an F1 score of 0.9999 (≈1) on the BGL dataset. This demonstrates the superiority of CLDTLog over Neurallog and indicates the effectiveness of the proposed approach.

After the experiments, we found that the F1 score of CLDTLog is exceptionally close to 1 on the BGL dataset, which is 0.0028 higher than that on the HDFS dataset. The main reason is that CLDTLog pays more attention to the semantic information of log messages. In the HDFS dataset, most of the log sequences have more than 20 log messages, and if one log message in the log sequence is an anomaly, this log sequence is considered an anomaly. In contrast, one log message in BGL is a log sequence. Therefore, on the BGL dataset, CLDTLog can detect anomalies more accurately compared to the HDFS dataset. This is why CLDTLog can improve the F1 score to 0.9999 on the BGL dataset. In addition, the experimental results in RQ5 also verify this description.

### 5.3. RQ2: Does Contrastive Learning Have a Significant Impact on CLDTLog?

To evaluate the impact of comparative learning on the performance of CLDTLog, we choose the log sequence partitioning method and dataset segmentation method for HDFS and BGL datasets in RQ1 to evaluate CLDTLog and CLDTLog_uncl.

- CLDTlog_uncl: Without contrastive learning, the loss function only uses Focal loss.
- CLDTLog: Contrastive learning is implemented through the Triplet loss function, using the weighted sum of Focal loss and Triplet loss as the loss function.

As seen from Figure 5 and Figure 6, a performance gap exists between CLDTLog_uncl and CLDTLog on the BGL and HDFS datasets, where the CLDTLog method performs significantly better than the CLDTLog_uncl method. This indicates that our proposed method (based on contrastive learning and dual-objective tasks) outperforms the single-task no-contrastive learning method on both datasets in all three metrics. Likewise, it shows that contrastive learning enables the model to reduce the semantic distance between features of similar samples in the feature space and increase the semantic distance between features of different classes of samples in the feature space, making it easier for the model to identify abnormal log sequences.

### 5.4. RQ 3: What Is the Generalization Performance of CLDTLog?

In RQ3, we evaluated the models CLDTLog and CLDTog_uncl on the BGL dataset, using different proportions of training data for evaluation. The statistics of the BGL dataset are shown in Table 4.

In the BGL dataset, except for the training set, the remaining data were used as the test set for model evaluation. As shown in the figure, the solid line indicates the performance of CLDTLog on the three evaluation metrics, and the dashed line indicates the performance of CLDTLog_uncl on the three evaluation metrics. From Figure 7, it can be seen that the performance scores of both models on the three metrics trend upward and have reached high scores as the proportion of training data selected in the BGL dataset increases. However, the two models perform similarly in accuracy, while there is a significant gap in the other two metrics, indicating that comparative learning is effective. It is worth noting that when CLDTLog uses only 1% of the BGL dataset (91.3% of the unknown log templates) as the training set, the F1 score reaches 0.9993, indicating that our model has good generalization performance and can discriminate novel log templates well. In the current situation of high labeling costs, our proposed model has good generalization performance, significantly reducing the cost of training models and having great practical significance.

### 5.5. RQ 4: How to Choose the Appropriate Hyperparameters to Combine the Two Target Tasks?

In this RQ, our goal is to investigate how to combine two target tasks to maximize the performance of CLDTLog. The approach we adopt involves a loss function. As shown in Formula (9). (9)`<math id="mm17" display="block" overflow="scroll"><mrow><mrow><mi>L</mi><mo>=</mo><mi>α</mi><mo>*</mo><msub><mi>L</mi><mrow><mi>T</mi><mi>L</mi></mrow></msub><mo>+</mo><mrow><mo>(</mo><mn>1</mn><mo>−</mo><mi>α</mi><mo>)</mo></mrow><mo>*</mo><msub><mi>L</mi><mrow><mi>F</mi><mi>L</mi></mrow></msub></mrow></mrow></math>`

The `<math id="mm18" overflow="scroll"><mrow><msub><mi>L</mi><mrow><mi>T</mi><mi>L</mi></mrow></msub></mrow></math>` in the above equation is the Triplet loss, and `<math id="mm19" overflow="scroll"><mrow><msub><mi>L</mi><mrow><mi>F</mi><mi>L</mi></mrow></msub></mrow></math>` is the Focal loss.

We used the grid search method to explore the optimal weight `<math id="mm20" overflow="scroll"><mrow><mi>α</mi></mrow></math>` on the BGL dataset. Because CLDTLog reached a high F1 score when using 1% of the BGL dataset as the training set, we used the top 1% of the BGL dataset as the training set and the rest as the test set for the experiments. When `<math id="mm21" overflow="scroll"><mrow><mi>α</mi></mrow></math>` equals 0 represents using only Focal loss, degenerating to CLDTLog_uncl method, `<math id="mm22" overflow="scroll"><mrow><mi>α</mi></mrow></math>` equals 1 means using only Triplet loss for the experiment. According to the experimental results, CLDTLog can hardly learn anything when the `<math id="mm23" overflow="scroll"><mrow><mi>α</mi></mrow></math>` is 1 and the F1 score is only 0.0565. Therefore, this data point can be disregarded when plotting the figure. We analyze the effect of the remaining `<math id="mm24" overflow="scroll"><mrow><mi>α</mi></mrow></math>` values on CLDTLog performance by plotting Figure 8. The figure shows the precision, recall, and F1 score variation with the `<math id="mm25" overflow="scroll"><mrow><mi>α</mi></mrow></math>` value.

The results show that the precision of CLDTLog gradually increases as the `<math id="mm26" overflow="scroll"><mrow><mi>α</mi></mrow></math>` value increases and reaches its highest point. The recall peaks at an `<math id="mm27" overflow="scroll"><mrow><mi>α</mi></mrow></math>` value of 0.2 and fluctuates slightly later. The F1 score, which combines precision and recall, shows a similar trend.

The combined analysis shows that CLDTLog performs best at an alpha value of 0.2, with high precision, recall, and F1 score. Therefore, we recommend choosing this `<math id="mm28" overflow="scroll"><mrow><mi>α</mi></mrow></math>` value for practical applications to obtain the best performance results.

### 5.6. RQ 5: How Does Log Sequence Length Affect CLDTLog?

In the fifth RQ, we only experiment with the BGL dataset. We set the input sequence length of the BERT model (log sequence length of 1) to 10. We truncate the log sequence length when it is larger than the input sequence length, and we fill it when the log sequence length is smaller than the input sequence length. When we change the log sequence length, we increase the input sequence length of the BERT model accordingly so that the model can cover the same size of data. This is done to exclude the effect of truncating too much log content since the input sequence of the BERT pre-trained model is 512 at maximum. Therefore, when the log sequence length is 100, the input sequence can only be set to 512. Table 5 shows the statistics of input sequence length and log sequence length.

It is clear from Figure 9 that the performance of CLDTLog is negatively correlated with the log sequence length. Moreover, when the sequence length is less than or equal to 50, the performance difference of CLDTLog is not significant. However, the performance degrades more at the sequence length of 100, which is influenced by the truncation of too much valid information limited by the maximum length size of the input sequence.

In this research problem, by comparing the performance of CLDTLog with different log sequence lengths, it is found that CLDTLog performs best when the log sequence length is 1. Therefore, CLDTLog with the log sequence length of 1 was selected as the optimal model for evaluation in the above research problem on the BGL dataset.

## 6. Conclusions

This paper proposes a CLDTLog method based on contrastive learning and dual-objective tasks for automatically detecting log anomalies. Compared with previous LSTM and CNN-based methods, CLDTLog can better capture semantic information from raw logs. In addition, by learning semantic relations extracted from log sequences comparatively, CLDTLog increases the difference between normal and abnormal log sequences compared to the BERT pre-trained-based approach, while using a Focal loss objective function to focus optimization targets on hard-to-classify samples, allowing the model to detect abnormalities in log sequences more easily. We evaluate our proposed method on two log datasets. The experimental results show that CLDTLog outperforms existing Syslog-based anomaly detection methods and has strong generalization performance to reduce the cost of data collection and processing. As a result, when faced with increasingly large log files, our CLDTLog can quickly and accurately filter out anomalous logs, identify potential problems or security threats, and take necessary measures promptly. It also avoids the workload of manually checking line by line.

In future research, we will explore using unsupervised methods for anomaly detection in system logs. Although our approach CLDTLog can achieve efficient anomaly detection performance when using limited samples, it still relies on labeled training data. In practical applications, we may face data labeling limitations or cost challenges. Therefore, we will develop more autonomous and unsupervised techniques to reduce the dependence on labeled data and improve the pervasiveness and scalability of anomaly detection. This will help better adapt to various environments and application scenarios and address data labeling issues that may be encountered in practice.

## Footnotes

Disclaimer/Publisher’s Note: The statements, opinions and data contained in all publications are solely those of the individual author(s) and contributor(s) and not of MDPI and/or the editor(s). MDPI and/or the editor(s) disclaim responsibility for any injury to people or property resulting from any ideas, methods, instructions or products referred to in the content.

## Author Contributions

Conceptualization, G.T. and N.L.; methodology, G.T., N.L. and Z.S.; writing—original draft preparation, G.T.; writing—review and editing, G.T. and H.W.; project administration, N.L.; funding acquisition, N.L. All authors read and agreed to the published version of the manuscript.

## Institutional Review Board Statement

Not applicable.

## Informed Consent Statement

Not applicable.

## Data Availability Statement

The data that support the findings of this study are openly available in loghub at https://doi.org/10.5281/zenodo.3227177.

## Conflicts of Interest

The authors declare no conflict of interest.

## References

[1.] Bauer, E.; Adams, R. · Reliability and Availability of Cloud Computing · John Wiley & Sons · Hoboken, NJ, USA · 2012

[2.] Le, V.H.; Zhang, H. · Log-based anomaly detection without log parsing · Proceedings of the 2021 36th IEEE/ACM International Conference on Automated Software Engineering (ASE) · Melbourne, Australia · 15–19 November 2021 · IEEE · Piscataway, NJ, USA · 2021 · 492 · 504

[3.] Kazemzadeh, R.S.; Jacobsen, H.A. · Reliable and highly available distributed publish/subscribe service · Proceedings of the 2009 28th IEEE International Symposium on Reliable Distributed Systems · Niagara Falls, NY, USA · 27–30 September 2009 · IEEE · Piscataway, NJ, USA · 2009 · 41 · 50

[4.] Shinde, P.P.; Shah, S. · A review of machine learning and deep learning applications · Proceedings of the 2018 Fourth International Conference on Computing Communication Control and Automation (ICCUBEA) · Pune, India · 16–18 August 2018 · IEEE · Piscataway, NJ, USA · 2018 · 1 · 6

[5.] Lou, J.G.; Fu, Q.; Yang, S.; Xu, Y.; Li, J. · Mining Invariants from Console Logs for System Problem Detection · Proceedings of the USENIX Annual Technical Conference · Boston, MA, USA · 23–25 June 2010 · 1 · 14

[6.] He, P.; Zhu, J.; He, S.; Li, J.; Lyu, M.R. · Towards automated log parsing for large-scale log data analysis · IEEE Trans. Dependable Secur. Comput. · 2017 · 15 · 931 · 944 · 10.1109/TDSC.2017.2762673

[7.] Liang, Y.; Zhang, Y.; Xiong, H.; Sahoo, R. · Failure prediction in ibm bluegene/l event logs · Proceedings of the Seventh IEEE International Conference on Data Mining (ICDM 2007) · Omaha, NE, USA · 28–30 October 2007 · IEEE · Piscataway, NJ, USA · 2007 · 583 · 588

[8.] Moussa, G.S.; Owais, M. · Pre-trained deep learning for hot-mix asphalt dynamic modulus prediction with laboratory effort reduction · Constr. Build. Mater. · 2020 · 265 · 120239 · 10.1016/j.conbuildmat.2020.120239

[9.] Qiao, L.; Li, X.; Umer, Q.; Guo, P. · Deep learning based software defect prediction · Neurocomputing · 2020 · 385 · 100 · 110 · 10.1016/j.neucom.2019.11.067

[10.] Moussa, G.S.; Owais, M.; Dabbour, E. · Variance-based global sensitivity analysis for rear-end crash investigation using deep learning · Accid. Anal. Prev. · 2022 · 165 · 106514 · 10.1016/j.aap.2021.106514 · 34890920

[11.] Du, M.; Li, F.; Zheng, G.; Srikumar, V. · Deeplog: Anomaly detection and diagnosis from system logs through deep learning · Proceedings of the 2017 ACM SIGSAC Conference on Computer and Communications Security · Dallas, TX, USA · 30 October–3 November 2017 · 1285 · 1298

[12.] Zhang, B.; Zhang, H.; Moscato, P.; Zhang, A. · Anomaly detection via mining numerical workflow relations from logs · Proceedings of the 2020 International Symposium on Reliable Distributed Systems (SRDS) · Shanghai, China · 21–24 September 2020 · IEEE · Piscataway, NJ, USA · 2020 · 195 · 204

[13.] Huang, S.; Liu, Y.; Fung, C.; He, R.; Zhao, Y.; Yang, H.; Luan, Z. · Hitanomaly: Hierarchical transformers for anomaly detection in system log · IEEE Trans. Netw. Serv. Manag. · 2020 · 17 · 2064 · 2076 · 10.1109/TNSM.2020.3034647

[14.] Lu, S.; Wei, X.; Li, Y.; Wang, L. · Detecting anomaly in big data system logs using convolutional neural network · Proceedings of the 2018 IEEE 16th International Conference on Dependable, Autonomic and Secure Computing, 16th International Conference on Pervasive Intelligence and Computing, 4th International Conference on Big Data Intelligence and Computing and Cyber Science and Technology Congress (DASC/PiCom/DataCom/CyberSciTech) · Athens, Greece · 12–15 August 2018 · IEEE · Piscataway, NJ, USA · 2018 · 151 · 158

[15.] Zhang, X.; Xu, Y.; Lin, Q.; Qiao, B.; Zhang, H.; Dang, Y.; Xie, C.; Yang, X.; Cheng, Q.; Li, Z.; · Robust log-based anomaly detection on unstable log data · Proceedings of the 2019 27th ACM Joint Meeting on European Software Engineering Conference and Symposium on the Foundations of Software Engineering · Athens, Greece · 23–28 August 2019 · 807 · 817

[16.] Meng, W.; Liu, Y.; Zhu, Y.; Zhang, S.; Pei, D.; Liu, Y.; Chen, Y.; Zhang, R.; Tao, S.; Sun, P.; · LogAnomaly: Unsupervised detection of sequential and quantitative anomalies in unstructured logs · Proceedings of the IJCAI · Macao, China · 10–16 August 2019 · Volume 19 · 4739 · 4745

[17.] Devlin, J.; Chang, M.W.; Lee, K.; Toutanova, K. · Bert: Pre-training of deep bidirectional transformers for language understanding · arXiv · 2018 · 1810.04805

[18.] He, P.; Zhu, J.; He, S.; Li, J.; Lyu, M.R. · An evaluation study on log parsing and its use in log mining · Proceedings of the 2016 46th Annual IEEE/IFIP International Conference on Dependable Systems and Networks (DSN) · Toulouse, France · 28 June–1 July 2016 · IEEE · Piscataway, NJ, USA · 2016 · 654 · 661

[19.] Zhu, J.; He, S.; Liu, J.; He, P.; Xie, Q.; Zheng, Z.; Lyu, M.R. · Tools and benchmarks for automated log parsing · Proceedings of the 2019 IEEE/ACM 41st International Conference on Software Engineering: Software Engineering in Practice (ICSE-SEIP) · Montreal, QC, Canada · 25–31 May 2019 · IEEE · Piscataway, NJ, USA · 2019 · 121 · 130

[20.] Nedelkoski, S.; Bogatinovski, J.; Acker, A.; Cardoso, J.; Kao, O. · Self-supervised log parsing · Proceedings of the Machine Learning and Knowledge Discovery in Databases: Applied Data Science Track: European Conference, ECML PKDD 2020 · Ghent, Belgium · 14–18 September 2020 · Proceedings, Part IV · Springer · Cham, Switzerland · 2021 · 122 · 138

[21.] He, P.; Zhu, J.; Zheng, Z.; Lyu, M.R. · Drain: An online log parsing approach with fixed depth tree · Proceedings of the 2017 IEEE International Conference on Web Services (ICWS) · Honolulu, HI, USA · 25–30 June 2017 · IEEE · Piscataway, NJ, USA · 2017 · 33 · 40

[22.] Makanju, A.A.; Zincir-Heywood, A.N.; Milios, E.E. · Clustering event logs using iterative partitioning · Proceedings of the 15th ACM SIGKDD International Conference on Knowledge Discovery and Data Mining · Paris, France · 28 June–1 July 2009 · 1255 · 1264

[23.] Jiang, Z.M.; Hassan, A.E.; Flora, P.; Hamann, G. · Abstracting execution logs to execution events for enterprise applications (short paper) · Proceedings of the 2008 the Eighth International Conference on Quality Software · Oxford, UK · 12–13 August 2008 · IEEE · Piscataway, NJ, USA · 2008 · 181 · 186

[24.] Du, M.; Li, F. · Spell: Streaming parsing of system event logs · Proceedings of the 2016 IEEE 16th International Conference on Data Mining (ICDM) · Barcelona, Spain · 12–15 December 2016 · IEEE · Piscataway, NJ, USA · 2016 · 859 · 864

[25.] Joulin, A.; Grave, E.; Bojanowski, P.; Douze, M.; Jégou, H.; Mikolov, T. · Fasttext. zip: Compressing text classification models · arXiv · 2016 · 1612.03651

[26.] Wang, Q.; Zhang, X.; Wang, X.; Cao, Z. · Log Sequence Anomaly Detection Method Based on Contrastive Adversarial Training and Dual Feature Extraction · Entropy · 2021 · 24 · 69 · 10.3390/e24010069 · 35052095 · PMC8774910

[27.] Li, X.; Chen, P.; Jing, L.; He, Z.; Yu, G. · Swisslog: Robust and unified deep learning based log anomaly detection for diverse faults · Proceedings of the 2020 IEEE 31st International Symposium on Software Reliability Engineering (ISSRE) · Coimbra, Portugal · 12–15 October 2020 · IEEE · Piscataway, NJ, USA · 2020 · 92 · 103

[28.] Zhang, S.; Meng, W.; Bu, J.; Yang, S.; Liu, Y.; Pei, D.; Xu, J.; Chen, Y.; Dong, H.; Qu, X.; · Syslog processing for switch failure diagnosis and prediction in datacenter networks · Proceedings of the 2017 IEEE/ACM 25th International Symposium on Quality of Service (IWQoS), Vilanova i la Geltru · Spain · 14–16 June 2017 · IEEE · Piscataway, NJ, USA · 2017 · 1 · 10

[29.] Le, Q.; Mikolov, T. · Distributed representations of sentences and documents · Proceedings of the International Conference on Machine Learning · PMLR, Beijing, China · 21–26 June 2014 · 1188 · 1196

[30.] Meng, W.; Liu, Y.; Huang, Y.; Zhang, S.; Zaiter, F.; Chen, B.; Pei, D. · A semantic-aware representation framework for online log analysis · Proceedings of the 2020 29th International Conference on Computer Communications and Networks (ICCCN) · Honolulu, HI, USA · 3–6 August 2020 · IEEE · Piscataway, NJ, USA · 2020 · 1 · 7

[31.] Sasaki, S.; Suzuki, J.; Inui, K. · Subword-based compact reconstruction of word embeddings · Proceedings of the 2019 Conference of the North American Chapter of the Association for Computational Linguistics: Human Language Technologies, Volume 1 (Long and Short Papers) · Minneapolis, MN, USA · 2–7 June 2019 · 3498 · 3508

[32.] Lin, T.Y.; Goyal, P.; Girshick, R.; He, K.; Dollár, P. · Focal loss for dense object detection · Proceedings of the IEEE International Conference on Computer Vision · Venice, Italy · 22–29 October 2017 · 2980 · 2988

[33.] Zhao, T.; Shen, Z.; Zou, H.; Zhong, P.; Chen, Y. · Unsupervised adversarial domain adaptation based on interpolation image for fish detection in aquaculture · Comput. Electron. Agric. · 2022 · 198 · 107004 · 10.1016/j.compag.2022.107004

[34.] Wu, T.; Huang, Q.; Liu, Z.; Wang, Y.; Lin, D. · Distribution-balanced loss for multi-label classification in long-tailed datasets · Proceedings of the Computer Vision—ECCV 2020: 16th European Conference · Glasgow, UK · 23–28 August 2020 · Proceedings, Part IV 16 · Springer · Berlin/Heidelberg, Germany · 2020 · 162 · 178

[35.] Mulyanto, M.; Faisal, M.; Prakosa, S.W.; Leu, J.S. · Effectiveness of focal loss for minority classification in network intrusion detection systems · Symmetry · 2020 · 13 · 4 · 10.3390/sym13010004

[36.] Hermans, A.; Beyer, L.; Leibe, B. · In defense of the triplet loss for person re-identification · arXiv · 2017 · 1703.07737

[37.] Dong, X.; Shen, J. · Triplet loss in siamese network for object tracking · Proceedings of the European Conference on Computer Vision (ECCV) · Munich, Germany · 8–14 September 2018 · 459 · 474

[38.] Schroff, F.; Kalenichenko, D.; Philbin, J. · Facenet: A unified embedding for face recognition and clustering · Proceedings of the IEEE Conference on Computer Vision and Pattern Recognition · Boston, MA, USA · 7–12 June 2015 · 815 · 823

[39.] Yin, W.; Schütze, H.; Xiang, B.; Zhou, B. · Abcnn: Attention-based convolutional neural network for modeling sentence pairs · Trans. Assoc. Comput. Linguist. · 2016 · 4 · 259 · 272 · 10.1162/tacl_a_00097

[40.] Wu, Y.; Schuster, M.; Chen, Z.; Le, Q.V.; Norouzi, M.; Macherey, W.; Krikun, M.; Cao, Y.; Gao, Q.; Macherey, K.; · Google’s neural machine translation system: Bridging the gap between human and machine translation · arXiv · 2016 · 1609.08144

[41.] Vaswani, A.; Shazeer, N.; Parmar, N.; Uszkoreit, J.; Jones, L.; Gomez, A.N.; Kaiser, Ł.; Polosukhin, I. · Attention is all you need · Proceedings of the 31st Annual Conference onNeural Information Processing Systems · Long Beach, CA, USA · 4–9 December 2017

[42.] Xu, W.; Huang, L.; Fox, A.; Patterson, D.; Jordan, M.I. · Detecting large-scale system problems by mining console logs · Proceedings of the ACM SIGOPS 22nd Symposium on Operating Systems Principles · Big Sky, MT, USA · 11–14 October 2009 · 117 · 132

[43.] He, S.; Zhu, J.; He, P.; Lyu, M.R. · Loghub: A large collection of system log datasets towards automated log analytics · arXiv · 2020 · 2008.06448

[44.] Oliner, A.; Stearley, J. · What supercomputers say: A study of five system logs · Proceedings of the 37th Annual IEEE/IFIP International Conference on Dependable Systems and Networks (DSN’07) · Edinburgh, UK · 25–28 June 2007 · IEEE · Piscataway, NJ, USA · 2007 · 575 · 584

**Figure 1**

Preprocessing of log messages in the BGL dataset.

[Project conversion note: media asset not included.]

**Figure 2**

Process the contents of log messages in the BGL dataset into log sequences.

[Project conversion note: media asset not included.]

**Figure 3**

Obtaining log sequence representations.

[Project conversion note: media asset not included.]

**Figure 4**

Training and testing process of CLDTLog.

[Project conversion note: media asset not included.]

**Figure 5**

Performance comparison of CLDTLog and CLDTLog_uncl on HDFS dataset.

[Project conversion note: media asset not included.]

**Figure 6**

Performance comparison of CLDTLog and CLDTLog_uncl on BGL dataset.

[Project conversion note: media asset not included.]

**Figure 7**

Performance of CLDTLog and CLDTLog_uncl on the BGL dataset with different training ratios selected.

[Project conversion note: media asset not included.]

**Figure 8**

Exploring the optimal hyperparameter `<math id="mm29" overflow="scroll"><mrow><mi>α</mi></mrow></math>` on the BGL dataset.

[Project conversion note: media asset not included.]

**Figure 9**

Effect of different log sequence lengths on CLDTLog in the BGL dataset.

[Project conversion note: media asset not included.]

**Table 1**

Statistics of the data used in the experiments.

| Dataset | Log Event | Grouping | Log Sequence | # Anomaly |
| --- | --- | --- | --- | --- |
| HDFS | 48 | Session | 565,061 | 16,838 (2.9%) |
| BGL [rowspan=6] | 601 [rowspan=6] | 1 log | 4,723,906 | 348,460 (7.3%) |
| 5 logs | 948,782 | 77,480 (8.2%) |  |  |
| 10 logs | 472,391 | 39,760 (8.4%) |  |  |
| 20 logs | 236,196 | 20,633 (8.7%) |  |  |
| 50 logs | 94,879 | 8975 (9.5%) |  |  |
| 100 logs | 47,240 | 4861 (10.3%) |  |  |

**Table 2**

Performance comparison of different methods on HDFS dataset.

| Method | Precision | Recall | F1 Score |
| --- | --- | --- | --- |
| SVM | 0.99 | 0.94 | 0.96 |
| LogAnomaly | 0.90 | 0.99 | 0.94 |
| Deeplog | 0.88 | 1.00 | 0.94 |
| HitAnomaly | 1.00 | 0.97 | 0.98 |
| CNN | 0.97 | 1.00 | 0.98 |
| NeuralLog | 0.96 | 1.00 | 0.98 |
| LogRobust | 0.93 | 1.00 | 0.96 |
| CLDTLog | `<math id="mm30" overflow="scroll"><mrow><mrow><mn mathvariant="bold">0</mn><mo>.</mo><mn mathvariant="bold">9957</mn><mo>≈</mo><mn mathvariant="bold">1</mn></mrow></mrow></math>` | `<math id="mm31" overflow="scroll"><mrow><mrow><mn mathvariant="bold">0</mn><mo>.</mo><mn mathvariant="bold">9985</mn><mo>≈</mo><mn mathvariant="bold">1</mn></mrow></mrow></math>` | `<math id="mm32" overflow="scroll"><mrow><mrow><mn mathvariant="bold">0</mn><mo>.</mo><mn mathvariant="bold">9971</mn><mo>≈</mo><mn mathvariant="bold">1</mn></mrow></mrow></math>` |

**Table 3**

Performance comparison of different methods on BGL dataset.

| Method | Precision | Recall | F1 Score |
| --- | --- | --- | --- |
| SVM | 0.97 | 0.30 | 0.46 |
| LogAnomaly | 0.31 | 0.80 | 0.48 |
| Deeplog | 0.27 | 0.99 | 0.43 |
| HitAnomaly | 0.95 | 0.90 | 0.92 |
| CNN | 0.87 | 0.95 | 0.91 |
| NeuralLog | 0.98 | 0.98 | 0.98 |
| LogRobust | 0.99 | 0.94 | 0.97 |
| CLDTLog | 1.0000 | `<math id="mm33" overflow="scroll"><mrow><mrow><mn mathvariant="bold">0</mn><mo>.</mo><mn mathvariant="bold">9999</mn><mo>≈</mo><mn mathvariant="bold">1</mn></mrow></mrow></math>` | `<math id="mm34" overflow="scroll"><mrow><mrow><mn mathvariant="bold">0</mn><mo>.</mo><mn mathvariant="bold">9999</mn><mo>≈</mo><mn mathvariant="bold">1</mn></mrow></mrow></math>` |

**Table 4**

Statistics of the BGL dataset.

| Train Ratio | Number of Logs | Number of Log Templates |
| --- | --- | --- |
| 1% | 47,239 | 52 |
| 10% | 472,390 | 144 |
| 50% | 2,361,953 | 261 |
| 80% | 3,779,124 | 414 |
| 100% | 4,723,906 | 601 |

**Table 5**

Statistics of input sequence length and log sequence length.

| Log Sequence Length | Input Sequence Length |
| --- | --- |
| 1 | 10 |
| 5 | 50 |
| 10 | 100 |
| 20 | 200 |
| 50 | 500 |
| 100 | 512 |
