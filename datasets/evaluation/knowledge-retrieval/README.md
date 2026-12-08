# Knowledge retrieval evaluation seed set

These 30 scenarios have paired English/Chinese queries. The questions and answer keys are held out of the import manifest. The expectations identify relevant source IDs and human-readable section locators. They are seed judgments to review before running a benchmark; other corroborating sources can be relevant.

Evaluate academic-only, standards-only, playbooks-only and combined runs against the same queries, model and Top-K budgets. Only importable sources are rank targets. When a scenario has no eligible labeled source in a particular layer, record it separately and exclude it from that layer's positive-query denominator. Keep queries with no relevant source as a separate abstention check. For matches, inspect the retrieved section as well as the source ID and deduplicate sibling chunks when computing document-level metrics.

Report Hit@5, Recall@K, MRR, latency and duplicate-result ratio by language and layer. Do not tune on this set and present its metrics as held-out performance. A later RAG evaluation should check citation support, factual consistency, feasibility of recommendations and unsupported conclusions. No retrieval or generation run is recorded here.
