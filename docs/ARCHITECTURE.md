# DSA Vault — Phase 0: Research, Feasibility & System Architecture

## 1. LeetCode Extraction Feasibility Findings

Empirical verification against `https://leetcode.com/graphql` confirms the following constraints:

1. **Public Profile & Stats (`matchedUser`)**:
   - Accessible without authentication.
   - Returns `username`, `profile`, `submitStatsGlobal.acSubmissionNum` (Easy/Medium/Hard/All counts).
2. **Recent Accepted Submissions (`recentAcSubmissionList`)**:
   - Accessible without authentication, but **capped** (typically the ~15–20 most recent accepted submissions) and **does not include source code, runtime, memory, or language**.
3. **Full Historical Submissions (`submissionList`) & Source Code (`submissionDetails`)**:
   - **Strictly require authentication** (`LEETCODE_SESSION` cookie + `csrftoken` cookie + `x-csrftoken` header).
   - LeetCode is protected by Cloudflare; server-side scraping with user cookies is fragile and violates the security requirement of never transmitting or storing raw LeetCode session cookies or passwords.

### Chosen Extraction Strategy (3-Tier)
1. **Public Profile Verification (Backend)**:
   - Spring Boot queries `https://leetcode.com/graphql` (`matchedUser` + `recentAcSubmissionList`) to verify the profile URL/username, fetch solved counts, and seed recent problems.
2. **Chrome Extension (Manifest V3 — Primary Historical Source Code Extractor)**:
   - Runs in the user's authenticated Chrome browser session on `leetcode.com`.
   - Reads only `csrftoken` (for the `x-csrftoken` header to `leetcode.com/graphql`) and uses `credentials: "include"` so `LEETCODE_SESSION` never leaves the browser.
   - Paginates `submissionList` (and `questionList` for metadata) with rate-limiting/backoff, fetches `submissionDetails(id)` for accepted submissions (prioritizing Java, extensible to Python/C++/JS), and posts normalized batches to DSA Vault's `POST /api/v1/import/extension-batch` endpoint using the user's DSA Vault API token.
3. **File Import Fallback (`JSON` / `CSV` / `ZIP`)**:
   - Users can upload exported submission archives directly on the Import page (`POST /api/v1/import/file`), supporting incremental sync and deduplication.

---

## 2. System Architecture

```
+-----------------------+       HTTPS / JWT        +----------------------------------+
|   Next.js Frontend    | <----------------------> |   Spring Boot 3.4 Backend        |
| (Vercel, App Router)  |                          | (Render, Java 21)                |
+-----------------------+                          |                                  |
                                                   | - AuthController (JWT + API Key) |
+-----------------------+   HTTPS / Vault Token    | - ImportService (Profile/File/   |
|  Chrome Extension MV3 | -----------------------> |   Extension Batch + Progress)    |
| (Browser-side LC auth)|                          | - AiAnalysisService (Gemini API) |
+-----------------------+                          | - RevisionService (Spaced Rep)   |
                                                   | - PdfExportService (OpenPDF)     |
                                                   +----------------+-----------------+
                                                                    |
                                    +-------------------------------+-------------------------------+
                                    |                                                               |
                                    v                                                               v
                     +-----------------------------+                                 +-----------------------------+
                     |  PostgreSQL (Neon / Local)  |                                 |  Google Gemini API          |
                     |  Flyway Migrations          |                                 |  (Configurable model,       |
                     +-----------------------------+                                 |   rate-limited async queue) |
                                                                                     +-----------------------------+
```

---

## 3. Normalized Database Schema (Flyway `V1__init.sql`)

All primary keys are `UUID` (`gen_random_uuid()`). Timestamps use `TIMESTAMPTZ`.

- `users`: `id`, `email` (unique), `password_hash`, `display_name`, `api_token_hash`, `api_token_prefix`, `preferred_ai_model`, `created_at`, `updated_at`
- `leetcode_profiles`: `id`, `user_id` (FK), `username`, `profile_url`, `total_solved`, `easy_solved`, `medium_solved`, `hard_solved`, `last_synced_at`, `created_at`, `updated_at`, `UNIQUE(user_id, username)`
- `problems`: `id`, `user_id` (FK), `leetcode_id`, `title`, `title_slug`, `url`, `difficulty`, `primary_submission_id` (nullable FK), `revision_status`, `is_bookmarked`, `is_difficult`, `revision_count`, `last_revised_at`, `next_revision_at`, `created_at`, `updated_at`, `UNIQUE(user_id, title_slug)`
- `submissions`: `id`, `problem_id` (FK), `user_id` (FK), `leetcode_submission_id`, `language`, `status`, `runtime`, `memory`, `source_code`, `code_hash`, `submitted_at`, `created_at`, `UNIQUE(user_id, leetcode_submission_id)`
- `code_analyses`: `id`, `submission_id` (FK), `problem_id` (FK), `status` (`PENDING`, `PROCESSING`, `COMPLETED`, `FAILED`, `NEEDS_REVIEW`), `ai_model`, `analysis_version`, `problem_understanding` (JSONB/TEXT), `detected_approach` (JSONB/TEXT), `intuition`, `step_by_step`, `why_it_works`, `brute_force`, `optimized_approach`, `time_complexity`, `space_complexity`, `edge_cases` (JSONB), `code_walkthrough`, `common_mistakes` (JSONB), `revision_summary`, `related_patterns` (JSONB), `error_message`, `analyzed_at`, `created_at`, `updated_at`
- `topics`: `id`, `name` (unique), `slug` (unique), `description`, `when_to_use`, `how_to_recognize`
- `problem_topics`: `problem_id` (FK), `topic_id` (FK), `source` (`AI`, `MANUAL`, `LEETCODE`), `PRIMARY KEY(problem_id, topic_id)`
- `revision_records`: `id`, `problem_id` (FK), `user_id` (FK), `status`, `notes`, `revised_at`
- `personal_notes`: `id`, `problem_id` (FK), `user_id` (FK), `content`, `created_at`, `updated_at`, `UNIQUE(problem_id, user_id)`
- `revision_collections` & `revision_collection_items`: Custom user collections for focused revision.
- `import_jobs` & `import_job_items`: Track profile/extension/file import runs, counts (`problems_discovered`, `submissions_discovered`, `codes_extracted`, `analyses_completed`, `analyses_failed`), resume/retry state.
- `export_jobs`: Track PDF export requests and metadata.

---

## 4. Implementation Plan (Phases 1–7)

1. **Phase 1 — Foundation**: Spring Boot 3.4 project (Java 21 target, Maven Wrapper), PostgreSQL + Flyway `V1__init.sql` + `V2__seed_topics.sql`, Spring Security JWT + API Token auth, Next.js App Router + Tailwind + shadcn-style UI shell with 8 navigation routes & dark/light mode.
2. **Phase 2 — LeetCode Import**: Public GraphQL profile fetcher, Chrome Extension MV3 (`extension/`), JSON/CSV/ZIP file parser, deduplication, primary Java submission selection, real-time import progress polling, import history.
3. **Phase 3 — AI Analysis Engine**: `AiAnalysisProvider` interface + `GeminiAnalysisService` using `RestClient`, structured JSON prompt enforcing code-grounded analysis, async rate-limited worker queue (`@Async` / bounded executor), caching by `code_hash`, retry & regenerate.
4. **Phase 4 — Revision Experience**: All Problems table (search, multi-filter, sort, pagination), Individual Problem Revision page (10 sections, Java syntax-highlighted viewer, submission comparison, editable notes & AI fields, spaced repetition), Topics & Approaches pattern grouping + comparison view, Revision dashboard.
5. **Phase 5 — PDF Generation**: OpenPDF-based streaming/memory-safe PDF generator with Cover Page, clickable Table of Contents / LeetCode links, page numbers, topic/approach/selected/code-only/short-notes modes.
6. **Phase 6 — Analytics & Polish**: Topic distribution charts, pattern frequency, coverage indicators (no false weakness claims), responsive polish, loading/error states.
7. **Phase 7 — Testing & Deployment**: Backend unit/repo/service/controller/PDF tests, frontend build & tests, `render.yaml` / `vercel.json` / `.env.example` / `README.md`.
