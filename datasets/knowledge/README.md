# English security knowledge corpus

KB-001A v2.0 provides three importable layers.

| Layer | Independent sources | Import files | Use |
|---|---:|---:|---|
| Academic literature | 16 articles | 28 | Research methods, datasets, evaluation and limitations |
| Standards and technical guidance | 5 OWASP guides | 5 | Defensive practices and documentation |
| KB-003 standards additions | 2 OWASP guides, 5 MITRE ATT&CK technique groups | 7 | Event vocabulary, MFA mitigation, adversary techniques, mitigations and Linux/network analytics mapped to the project rules |
| Project investigation playbooks including QA additions | 10 | 10 | Investigation grounded in the actual project rules and retained evidence |

The full corpus contains **50 UTF-8 Markdown files**, **1,797,558 bytes**, **1,784,890 Unicode code points** and **3,623 measured chunks**. A Java HTTP import on 2026-12-15 verified all offsets, hashes and metadata and published 50 local Mock indexes. The original 41 files contributed 3,138 chunks, the two QA additions contributed 8, and KB-003 contributed 477 across seven files. All entries fit the 256 KiB, 100,000-code-point and 512-chunk limits under the default 800-code-point chunk size and 100-code-point overlap.

The corpus also records 21 linked external references, including NIST, MITRE ATT&CK, Nginx, OpenSSH and RFCs. Those titles are traceable citations rather than import files. Project playbooks cite code at commit `764deeb14fbaad5f7025be271ce52e11de123dd0` and use synthetic scenarios. They are authored teaching material, not peer-reviewed publications or official standards.

## What to import

Use [manifest.json](manifest.json) as the authoritative allowlist. The title, source, license and recommended visibility accompany each entry. Split papers retain their source ID and DOI. Import each listed part as a distinct document title with its part number. The manifest records order, original sections, source download address and SHA-256. File hashes refer to the import bytes; a source-level content hash is the SHA-256 of its files concatenated in manifest order. Original-file hashes refer to the downloaded JATS/OAI or pinned OWASP Markdown bytes, not the converted output.

Do not import this README, bibliography, quality review, licenses, JSON metadata, tools or the [separate evaluation set](../evaluation/knowledge-retrieval/README.md) as knowledge text. There is no automatic corpus seed. The project Knowledge page accepts the manifest files through the existing ADMIN upload workflow. Imports are `CHUNKED` at this stage.

## Validate

From the project root, run the offline check:

```sh
python3 datasets/knowledge/tools/validate_corpus.py
```

To reproduce the HTTP import check, start a packaged backend on a dedicated loopback port against an empty PostgreSQL database with an `auth_test_knowledge_corpus_` prefix. Supply the temporary administrator through the existing `AUTH_TEST_*` variables, and point `psql` at the same test instance. The script checks the JDBC session in that database before uploading.

```sh
python3 backend/scripts/check-knowledge-corpus.py --port 58047 --database auth_test_knowledge_corpus_local
```

Metadata and hashes can be checked offline. Source accuracy, license applicability, author claims and retrieval quality require separate review. [Bibliography](REFERENCES.md) · [Screening and conversion review](QUALITY_REVIEW.md) · [Third-party licenses](THIRD_PARTY_LICENSES.md) · [Citation map](citation-map.json)
