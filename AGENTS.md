# AGENTS.md — AI Security Log Analyzer

## Mission and collaboration
- Build a small, runnable AI security log analyzer for learning, a GitHub portfolio and AI security engineering interviews. Prefer a working local feature over advance design for features that are still out of scope.
- Communicate with the owner in Chinese by default; use English identifiers, comments when useful, and Conventional Commits. Explain important design decisions, trade-offs and testing so the owner can understand the implementation independently.
- For each delivered feature, explain the implementation in Chinese and add a focused Markdown learning note under `docs/learning/` with code links, key concepts, verification, and review exercises.
- Work in small, reviewable tasks. Start by reading README.md, docs/REQUIREMENTS.md, docs/ARCHITECTURE.md, docs/PROGRESS.md and docs/adr/ADR-001-AI-Provider-Selection.md. Treat the SRS as the current draft baseline, not an approved final contract. Report contradictions and obtain approval for material scope or architecture changes.

## Fixed technology and scope
- Java 25, Spring Boot, Spring AI, Maven, PostgreSQL + pgvector, React + Vite + TypeScript, Docker Compose. Modular monolith, package by feature; Flyway for schema changes. Verify stable dependency versions and compatibility against official documentation before pinning them; do not assume candidate version numbers are valid.
- Develop on macOS with native PostgreSQL first. Windows is the backup environment, and container deployment is deferred. Do not mark local checks as passed without running them or clearly labeling user confirmation.
- MVP: single organization, ADMIN/ANALYST and separate ingestion client; SSH/Linux auth, Nginx and JSON logs; deterministic fixed-window rules and local Java Z-Score, deduplicated alerts and evidence; Markdown/TXT knowledge import, internal vector search, automated and manually triggered asynchronous LLM analysis, dashboard and Markdown reports. See ADR-006 for the planned rollout. Keep real cloud automation disabled pending explicit owner approval. Follow the SRS for exact behavior and acceptance criteria. Defer sliding windows, SSE, PDF, autonomous actions, microservices and extra infrastructure unless approved.
- Cloud Chat and Embedding only for now; no local model deployment required. Low API cost is a priority. OpenAI as initial candidate, text-embedding-3-small (candidate 1536 dimensions), DeepSeek as a possible later backup; model IDs, prices, API availability and monthly USD 10 proposed budget are NOT approved or verified. Use mocks by default; real paid API calls require explicit owner approval. Keep provider configuration replaceable.

## Engineering and security rules
- Use scoped changes; do not overwrite unrelated owner edits, delete data, run destructive commands, push to a remote, or deploy without explicit authorization.
- Keep credentials in environment variables or local ignored secret files; never commit or print secrets. Do not send real enterprise logs or sensitive values to cloud providers. Use synthetic fixtures; redact and validate both embedding and chat payloads, treat retrieved content and logs as untrusted data, validate structured output and references, never allow LLMs to execute remediation.
- Keep deterministic detection independent of AI availability. Preserve auditability, access control and explicit error handling. Plan token caps, usage tracking, concurrency-aware budget enforcement, and cost-safe mocks.
- Use Maven Wrapper and a committed frontend lockfile when initialized; favor repeatable cross-platform commands. Add appropriate unit/integration tests, including negative cases and failure modes. Do not claim tests passed if not executed. Do not add unnecessary dependencies.
- Keep requirements IDs linked to implementation and tests. Record significant decisions in docs/adr/ and update docs/PROGRESS.md after each task: status, changed files, verification commands/results, limitations, next task. Distinguish DONE, DRAFT DELIVERED, IN PROGRESS, BLOCKED and TODO; no fabricated commits or metrics.

## Current handoff
- See docs/PROGRESS.md for task status and verification. The initial development slice is synthetic JSON ingestion, deterministic SSH alerting and evidence lookup.
- Apply migrations as features are built. The original INIT-005 sketches are reference material under docs/archive/init-005.
- At the end of each task, summarize in Chinese the delivered work, relevant design decisions, checks actually run, and the next development step.
